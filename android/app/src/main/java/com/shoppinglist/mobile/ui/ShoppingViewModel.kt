package com.shoppinglist.mobile.ui

import android.app.Application
import android.os.Build
import android.util.Base64
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.shoppinglist.mobile.BuildConfig
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import com.shoppinglist.mobile.data.ApiClient
import com.shoppinglist.mobile.data.ActivityLogDto
import com.shoppinglist.mobile.data.AuthRequest
import com.shoppinglist.mobile.data.isDisabledAccount
import com.shoppinglist.mobile.data.ItemCreate
import com.shoppinglist.mobile.data.ItemUpdate
import com.shoppinglist.mobile.data.ListCreate
import com.shoppinglist.mobile.data.ListMemberDto
import com.shoppinglist.mobile.data.ListUpdate
import com.shoppinglist.mobile.data.ShareRequest
import com.shoppinglist.mobile.data.ShoppingItemDto
import com.shoppinglist.mobile.data.ShoppingListDto
import com.shoppinglist.mobile.data.local.AppPreferences
import com.shoppinglist.mobile.data.local.OfflineQueueStorage
import com.shoppinglist.mobile.data.local.ProductCatalogStorage
import com.shoppinglist.mobile.data.local.ServerSettings
import com.shoppinglist.mobile.data.local.TokenStorage
import com.shoppinglist.mobile.data.local.normalizeCatalogProducts
import com.shoppinglist.mobile.data.repository.DiagnosticsRepository
import com.shoppinglist.mobile.domain.model.DiagnosticsCheckResult
import com.shoppinglist.mobile.domain.model.DiagnosticsInfo
import kotlinx.coroutines.Job
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import retrofit2.HttpException
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import java.io.IOException
import java.util.UUID

data class ShoppingUiState(
    val token: String? = null,
    val serverUrl: String = "",
    val useTestServer: Boolean = false,
    val customServerUrl: String = "",
    val email: String = "",
    val password: String = "",
    val lists: List<ShoppingListDto> = emptyList(),
    val selectedMembers: List<ListMemberDto> = emptyList(),
    val selectedActivity: List<ActivityLogDto> = emptyList(),
    val inviteUrl: String = "",
    val pendingInviteToken: String? = null,
    val productCatalog: List<String> = emptyList(),
    val themeMode: String = "system",
    val mergeDuplicateItems: Boolean = false,
    val selectedListId: Int? = null,
    val defaultListId: Int? = null,
    val pendingOperationCount: Int = 0,
    val canUndoDelete: Boolean = false,
    val isOffline: Boolean = false,
    val lastSuccessfulSync: String? = null,
    val lastSyncAttemptAt: String? = null,
    val lastSyncError: String? = null,
    val conflicts: List<SyncConflict> = emptyList(),
    val diagnosticsCheckResult: DiagnosticsCheckResult? = null,
    val isCheckingDiagnostics: Boolean = false,
    val message: String? = null,
    val isLoading: Boolean = false
)

data class SyncConflict(
    val clientOperationId: String,
    val itemName: String,
    val localDescription: String,
    val serverDescription: String,
    val canSendLocal: Boolean = true
)

internal fun ShoppingUiState.clearedForServerChange(): ShoppingUiState {
    return copy(
        token = null,
        password = "",
        lists = emptyList(),
        selectedMembers = emptyList(),
        selectedActivity = emptyList(),
        inviteUrl = "",
        pendingInviteToken = null,
        selectedListId = null,
        defaultListId = null,
        pendingOperationCount = 0,
        canUndoDelete = false,
        isOffline = false,
        lastSuccessfulSync = null,
        lastSyncAttemptAt = null,
        lastSyncError = null,
        conflicts = emptyList(),
        diagnosticsCheckResult = null,
        isCheckingDiagnostics = false,
        message = null
    )
}

internal data class PendingOperation(
    val type: String,
    val clientOperationId: String? = null,
    val listId: Int? = null,
    val itemId: Int? = null,
    val tempId: String? = null,
    val name: String? = null,
    val quantity: String? = null,
    val isChecked: Boolean? = null,
    val baseUpdatedAt: String? = null
)

private data class DeletedItemSnapshot(
    val listId: Int,
    val item: ShoppingItemDto
)

private fun cachedSessionKey(serverUrl: String, token: String): String? {
    val userId = runCatching {
        val payload = Base64.decode(token.split('.')[1], Base64.URL_SAFE)
        Gson().fromJson(payload.decodeToString(), Map::class.java)["sub"] as? String
    }.getOrNull()?.takeIf { it.isNotBlank() } ?: return null
    val url = serverUrl.toHttpUrlOrNull() ?: return null
    return "${url.toString().trimEnd('/')}|$userId"
}

internal fun isRetryableSyncError(error: Throwable): Boolean {
    return error is IOException || (error is HttpException &&
        (error.code() in setOf(408, 425, 429) || error.code() in 500..599))
}

internal fun isRejectedQueueOperation(error: Throwable): Boolean {
    return error is IllegalArgumentException || (error is HttpException && error.code() in setOf(400, 404, 409, 410, 422))
}

internal suspend fun replayQueue(
    operations: List<PendingOperation>,
    isPending: (PendingOperation) -> Boolean,
    findConflict: (PendingOperation) -> SyncConflict?,
    send: suspend (PendingOperation) -> Unit,
    rejected: (PendingOperation, Exception) -> SyncConflict,
    acknowledge: (PendingOperation) -> Unit
): List<SyncConflict> {
    val conflicts = mutableListOf<SyncConflict>()
    val blockedLists = mutableSetOf<Int>()
    val updatedItems = mutableSetOf<Int>()
    for (operation in operations) {
        if (!isPending(operation) || operation.listId in blockedLists) continue
        val conflict = if (operation.itemId in updatedItems) null else findConflict(operation)
        if (conflict != null) {
            conflicts += conflict
            operation.listId?.let { blockedLists += it }
            continue
        }
        try {
            send(operation)
        } catch (error: Exception) {
            if (!isRejectedQueueOperation(error)) throw error
            if (!(operation.type == "delete_item" && error is HttpException && error.code() == 404)) {
                conflicts += rejected(operation, error)
                operation.listId?.let { blockedLists += it }
                continue
            }
        }
        operation.itemId?.let { updatedItems += it }
        acknowledge(operation)
    }
    return conflicts
}

class ShoppingViewModel(application: Application) : AndroidViewModel(application) {
    private val gson = Gson()
    private val tokenStorage = TokenStorage(application)
    private val appPreferences = AppPreferences(application, gson)
    private val offlineQueueStorage = OfflineQueueStorage(application)
    private val productCatalogStorage = ProductCatalogStorage(application)
    private val diagnosticsRepository = DiagnosticsRepository()
    private val defaultProducts = listOf(
        "Хлеб",
        "Молоко",
        "Сыр",
        "Яйца",
        "Масло",
        "Курица",
        "Говядина",
        "Рыба",
        "Картофель",
        "Морковь",
        "Лук",
        "Помидоры",
        "Огурцы",
        "Яблоки",
        "Бананы",
        "Рис",
        "Макароны",
        "Сахар",
        "Соль",
        "Чай",
        "Кофе"
    )
    private var pendingOperations = loadPendingOperations()
    private val syncMutex = Mutex()
    private var localListsRevision = 0L
    private var lastDeletedItem: DeletedItemSnapshot? = null
    private var undoDeleteJob: Job? = null
    private var shouldPreferDefaultList = true
    private val initialToken = tokenStorage.loadToken()
    private val initialServerSettings = appPreferences.loadServerSettings()
    private val _state = MutableStateFlow(
        ShoppingUiState(
            token = initialToken,
            serverUrl = initialServerSettings.effectiveServerUrl,
            useTestServer = initialServerSettings.useTestServer,
            customServerUrl = initialServerSettings.customServerUrl,
            lists = appPreferences.loadCachedLists(),
            productCatalog = productCatalogStorage.load(defaultProducts),
            themeMode = appPreferences.themeMode,
            mergeDuplicateItems = appPreferences.mergeDuplicateItems,
            selectedListId = appPreferences.selectedListId,
            defaultListId = appPreferences.defaultListId,
            pendingOperationCount = pendingOperations.size,
            lastSuccessfulSync = appPreferences.lastSuccessfulSync,
            lastSyncAttemptAt = appPreferences.lastSyncAttemptAt,
            lastSyncError = appPreferences.lastSyncError
        )
    )
    val state: StateFlow<ShoppingUiState> = _state.asStateFlow()

    init {
        if (appPreferences.cachedSessionKey == null) {
            initialToken?.let { appPreferences.cachedSessionKey = cachedSessionKey(initialServerSettings.effectiveServerUrl, it) }
        }
        if (_state.value.token != null) {
            sync()
        }
    }

    fun setServerUrl(value: String) {
        val updatedSettings = ServerSettings(
            useTestServer = _state.value.useTestServer,
            customServerUrl = value
        )
        appPreferences.saveServerSettings(updatedSettings)
        update {
            copy(
                serverUrl = updatedSettings.effectiveServerUrl,
                customServerUrl = updatedSettings.customServerUrl
            )
        }
    }

    fun setUseTestServer(value: Boolean) {
        val current = _state.value
        val updatedSettings = ServerSettings(
            useTestServer = value,
            customServerUrl = current.customServerUrl
        )
        appPreferences.saveServerSettings(updatedSettings)
        update { copy(useTestServer = value, serverUrl = updatedSettings.effectiveServerUrl) }
    }
    fun setEmail(value: String) = update { copy(email = value) }
    fun setPassword(value: String) = update { copy(password = value) }

    fun login(register: Boolean = false) = viewModelScope.launch {
        if (_state.value.isLoading || _state.value.token != null) return@launch
        runRequest {
            val current = _state.value
            val api = api()
            val response = if (register) {
                api.register(AuthRequest(current.email, current.password))
            } else {
                api.login(AuthRequest(current.email, current.password))
            }
            val key = cachedSessionKey(current.serverUrl, response.access_token)
            if (key == null || key != appPreferences.cachedSessionKey) {
                clearCachedAccount()
                update { clearedForServerChange().copy(pendingInviteToken = current.pendingInviteToken) }
            }
            appPreferences.cachedSessionKey = key
            tokenStorage.replaceSession(response.access_token, response.refresh_token)
            saveServerSettings(current.useTestServer, current.customServerUrl, current.serverUrl)
            update { copy(token = response.access_token, password = "", message = null, isOffline = false) }
            sync()
            _state.value.pendingInviteToken?.let { acceptInvite(it) }
        }
    }

    fun sync() { requestSync() }

    private fun requestSync(
        reportedError: String? = null,
        selectCreatedList: Int? = null
    ) = viewModelScope.launch {
        val session = tokenStorage.sessionVersion
        syncMutex.withLock {
            if (session == tokenStorage.sessionVersion && _state.value.token != null) syncOnce(reportedError, selectCreatedList)
        }
    }

    private suspend fun syncOnce(reportedError: String?, selectCreatedList: Int?) {
        val token = _state.value.token ?: return
        val session = tokenStorage.sessionVersion
        markSyncAttempt()
        runRequest(
            onFailure = { error ->
                val message = userFriendlyError(error)
                appPreferences.lastSyncError = message
                update { copy(lastSyncError = message) }
            }
        ) {
            val api = api()
            val conflicts = replayPendingOperations(api, token, session)
            if (session != tokenStorage.sessionVersion) return@runRequest
            val revision = localListsRevision
            val response = api.sync("Bearer $token")
            if (session != tokenStorage.sessionVersion) return@runRequest
            if (revision != localListsRevision) {
                requestSync(reportedError, selectCreatedList)
                return@runRequest
            }
            val pendingListIds = pendingOperations.mapNotNull { it.listId }.toSet()
            val localLists = _state.value.lists.associateBy { it.id }
            val lists = response.lists.map { serverList ->
                if (serverList.id in pendingListIds) localLists[serverList.id] ?: serverList else serverList
            }
            val nextSelected = selectCreatedList?.takeIf { id -> lists.any { it.id == id } } ?: chooseStartupListId(
                lists = lists,
                selectedListId = _state.value.selectedListId,
                defaultListId = _state.value.defaultListId,
                preferDefaultList = shouldPreferDefaultList
            )
            val nextDefault = response.lists.firstOrNull { it.id == _state.value.defaultListId }?.id
            cacheLists(lists)
            val syncedAt = localTimestamp()
            appPreferences.lastSuccessfulSync = syncedAt
            val syncError = if (conflicts.isNotEmpty()) "Есть неподтверждённые изменения" else reportedError
            appPreferences.lastSyncError = syncError
            _state.value = _state.value.copy(
                token = tokenStorage.loadToken() ?: token,
                lists = lists,
                selectedListId = nextSelected,
                defaultListId = nextDefault,
                pendingOperationCount = pendingOperations.size,
                isOffline = false,
                conflicts = conflicts.filter { conflict -> pendingOperations.any { it.clientOperationId == conflict.clientOperationId } },
                lastSuccessfulSync = syncedAt,
                lastSyncError = syncError,
                message = reportedError
            )
            saveSelectedListId(nextSelected)
            saveDefaultListId(nextDefault)
            shouldPreferDefaultList = false
        }
    }

    fun retrySyncFromDiagnostics() {
        if (_state.value.token == null) {
            val message = "Требуется вход"
            appPreferences.lastSyncError = message
            update { copy(lastSyncError = message, message = message) }
            return
        }
        sync()
    }

    fun keepServerConflict(clientOperationId: String) {
        pendingOperations = pendingOperations.filterNot { it.clientOperationId == clientOperationId }
        savePendingOperations()
        update {
            copy(
                conflicts = conflicts.filterNot { it.clientOperationId == clientOperationId },
                pendingOperationCount = pendingOperations.size,
                lastSyncError = null,
                message = "Оставлена версия с сервера"
            )
        }
        sync()
    }

    fun sendLocalConflict(clientOperationId: String) {
        if (_state.value.conflicts.none { it.clientOperationId == clientOperationId && it.canSendLocal }) return
        pendingOperations = pendingOperations.map {
            if (it.clientOperationId == clientOperationId) it.copy(baseUpdatedAt = null) else it
        }
        savePendingOperations()
        update {
            copy(
                conflicts = conflicts.filterNot { it.clientOperationId == clientOperationId },
                pendingOperationCount = pendingOperations.size,
                message = "Отправляем вашу версию"
            )
        }
        sync()
    }

    fun checkDiagnostics() = viewModelScope.launch {
        update { copy(isCheckingDiagnostics = true, message = null) }
        val result = runCatching { diagnosticsRepository.check(_state.value.serverUrl) }
            .getOrElse {
                DiagnosticsCheckResult()
            }
        update { copy(diagnosticsCheckResult = result, isCheckingDiagnostics = false) }
    }

    fun currentDiagnosticsInfo(): DiagnosticsInfo {
        val current = _state.value
        return DiagnosticsInfo(
            appVersion = BuildConfig.VERSION_NAME,
            versionCode = BuildConfig.VERSION_CODE,
            packageName = getApplication<Application>().packageName,
            androidVersion = Build.VERSION.RELEASE.orEmpty(),
            themeMode = current.themeMode,
            serverUrl = current.serverUrl,
            serverType = if (current.useTestServer) "test" else "custom",
            lastSyncSuccessAt = current.lastSuccessfulSync,
            lastSyncAttemptAt = current.lastSyncAttemptAt,
            lastSyncError = current.lastSyncError,
            pendingOperationsCount = pendingOperations.size,
            syncStatus = current.syncStatusText(),
            checkResult = current.diagnosticsCheckResult
        )
    }

    fun clearLocalCacheFromDiagnostics() {
        appPreferences.clearCachedSession()
        update {
            copy(
                lists = emptyList(),
                selectedListId = null,
                lastSuccessfulSync = null,
                lastSyncAttemptAt = null,
                lastSyncError = null,
                diagnosticsCheckResult = null,
                message = "Локальный кэш очищен"
            )
        }
    }

    fun createList(name: String) = viewModelScope.launch {
        val token = _state.value.token ?: return@launch
        val normalizedName = name.trim()
        if (!validateInput(normalizedName, 120, "Название списка")) return@launch
        val operationId = newOperationId()
        val tempId = nextTempId().toString()
        val session = tokenStorage.sessionVersion
        runRequest(onFailure = { error ->
            if (isRetryableSyncError(error) || (error is HttpException && error.code() == 401)) {
                enqueue(PendingOperation("create_list", clientOperationId = operationId, tempId = tempId, name = normalizedName))
            }
        }) {
            val created = api().createList(
                authorization = "Bearer $token",
                clientOperationId = operationId,
                request = ListCreate(normalizedName, client_operation_id = operationId, temp_id = tempId)
            )
            if (session == tokenStorage.sessionVersion) requestSync(selectCreatedList = created.id)
        }
    }

    fun createItem(name: String, quantity: String, mergeDuplicate: Boolean) = viewModelScope.launch {
        val token = _state.value.token ?: return@launch
        val listId = _state.value.selectedListId ?: return@launch
        val normalizedName = normalizeFastInput(name) ?: return@launch
        val normalizedQuantity = quantity.trim()
        if (!validateInput(normalizedName, 180, "Товар") ||
            !validateInput(normalizedQuantity, 80, "Количество", allowEmpty = true)) return@launch
        addCatalogProduct(normalizedName)
        if (mergeDuplicate) {
            val existingItem = _state.value.lists
                .firstOrNull { it.id == listId }
                ?.items
                ?.firstOrNull { it.name.equals(normalizedName, ignoreCase = true) }
            if (existingItem != null) {
                mergeIntoExistingItem(token, listId, existingItem, normalizedQuantity)
                return@launch
            }
        }
        val tempItem = ShoppingItemDto(nextTempId(), normalizedName, normalizedQuantity, false, localTimestamp())
        val operationId = newOperationId()
        applyLocalItem(listId, tempItem)
        runOnlineThenSync(
            online = {
                api().createItem(
                    authorization = "Bearer $token",
                    clientOperationId = operationId,
                    listId = listId,
                    request = ItemCreate(
                        name = normalizedName,
                        quantity = normalizedQuantity,
                        is_checked = false,
                        client_operation_id = operationId,
                        temp_id = tempItem.id.toString()
                    )
                )
            },
            offline = {
                enqueue(PendingOperation("create_item", clientOperationId = operationId, listId = listId, itemId = tempItem.id, tempId = tempItem.id.toString(), name = normalizedName, quantity = normalizedQuantity, isChecked = false))
                setOfflineMessage("Товар сохранён на телефоне и отправится при синхронизации")
            }
        )
    }

    fun toggleItem(itemId: Int, checked: Boolean) = viewModelScope.launch {
        val token = _state.value.token ?: return@launch
        val listId = findListIdForItem(itemId) ?: return@launch
        val baseUpdatedAt = findItemSnapshot(itemId)?.item?.updated_at
        applyLocalItemUpdate(itemId, isChecked = checked)
        if (itemId < 0) {
            updateQueuedCreatedItem(itemId, isChecked = checked)
            return@launch
        }
        val operationId = newOperationId()
        runOnlineThenSync(
            online = {
                api().updateItem(
                    authorization = "Bearer $token",
                    clientOperationId = operationId,
                    itemId = itemId,
                    request = ItemUpdate(is_checked = checked)
                )
            },
            offline = {
                enqueue(PendingOperation("update_item", clientOperationId = operationId, listId = listId, itemId = itemId, isChecked = checked, baseUpdatedAt = baseUpdatedAt))
                setOfflineMessage("Изменение сохранено и отправится при синхронизации")
            }
        )
    }

    private fun mergeIntoExistingItem(token: String, listId: Int, existingItem: ShoppingItemDto, quantity: String) {
        val nextQuantity = mergeQuantities(existingItem.quantity, quantity)
        if (!validateInput(nextQuantity, 80, "Количество", allowEmpty = true)) return
        val operationId = newOperationId()
        applyLocalItemUpdate(existingItem.id, quantity = nextQuantity, isChecked = false)
        if (existingItem.id < 0) {
            updateQueuedCreatedItem(existingItem.id, quantity = nextQuantity, isChecked = false)
            return
        }
        viewModelScope.launch {
            runOnlineThenSync(
                online = {
                    api().updateItem(
                        authorization = "Bearer $token",
                        clientOperationId = operationId,
                        itemId = existingItem.id,
                        request = ItemUpdate(quantity = nextQuantity, is_checked = false)
                    )
                },
                offline = {
                    enqueue(
                        PendingOperation(
                            "update_item",
                            clientOperationId = operationId,
                            listId = listId,
                            itemId = existingItem.id,
                            quantity = nextQuantity,
                            isChecked = false,
                            baseUpdatedAt = existingItem.updated_at
                        )
                    )
                    setOfflineMessage("Количество будет обновлено при синхронизации")
                }
            )
        }
    }

    fun shareList(email: String) = viewModelScope.launch {
        val token = _state.value.token ?: return@launch
        val listId = _state.value.selectedListId ?: return@launch
        runRequest {
            api().shareList("Bearer $token", listId, ShareRequest(email))
            _state.value = _state.value.copy(message = "Список открыт для $email")
        }
    }

    fun loadMembers() = viewModelScope.launch {
        val token = _state.value.token ?: return@launch
        val listId = _state.value.selectedListId ?: return@launch
        runRequest {
            val response = api().listMembers("Bearer $token", listId)
            _state.value = _state.value.copy(selectedMembers = response.members)
        }
    }

    fun loadActivity() = viewModelScope.launch {
        val token = _state.value.token ?: return@launch
        val listId = _state.value.selectedListId ?: return@launch
        runRequest {
            val response = api().listActivity("Bearer $token", listId)
            _state.value = _state.value.copy(selectedActivity = response.events, isOffline = false)
        }
    }

    fun clearListActivity() = viewModelScope.launch {
        val token = _state.value.token ?: return@launch
        val listId = _state.value.selectedListId ?: return@launch
        runRequest {
            api().clearListActivity("Bearer $token", listId)
            _state.value = _state.value.copy(selectedActivity = emptyList(), isOffline = false, message = "История списка очищена")
        }
    }

    fun renameSelectedList(name: String) = viewModelScope.launch {
        val token = _state.value.token ?: return@launch
        val listId = _state.value.selectedListId ?: return@launch
        if (!validateInput(name, 120, "Название списка")) return@launch
        updateLists { lists -> lists.map { if (it.id == listId) it.copy(name = name, updated_at = localTimestamp()) else it } }
        val operationId = newOperationId()
        runOnlineThenSync(
            online = {
                api().updateList(
                    authorization = "Bearer $token",
                    clientOperationId = operationId,
                    listId = listId,
                    request = ListUpdate(name)
                )
            },
            offline = {
                enqueue(PendingOperation("rename_list", clientOperationId = operationId, listId = listId, name = name))
                setOfflineMessage("Переименование отправится при синхронизации")
            }
        )
    }

    fun copySelectedList() = viewModelScope.launch {
        val token = _state.value.token ?: return@launch
        val listId = _state.value.selectedListId ?: return@launch
        runRequest {
            api().copyList("Bearer $token", listId)
            sync()
        }
    }

    fun deleteSelectedList() = viewModelScope.launch {
        val token = _state.value.token ?: return@launch
        val listId = _state.value.selectedListId ?: return@launch
        val operationId = newOperationId()
        runOnlineThenSync(
            online = {
                api().deleteList("Bearer $token", operationId, listId)
                _state.value = _state.value.copy(selectedListId = null)
            },
            offline = { setOfflineMessage("Удаление списка доступно после подключения к серверу") }
        )
    }

    fun clearSelectedList() = viewModelScope.launch {
        val token = _state.value.token ?: return@launch
        val listId = _state.value.selectedListId ?: return@launch
        updateLists { lists -> lists.map { if (it.id == listId) it.copy(items = emptyList(), updated_at = localTimestamp()) else it } }
        val operationId = newOperationId()
        runOnlineThenSync(
            online = { api().clearList("Bearer $token", operationId, listId) },
            offline = {
                enqueue(PendingOperation("clear_list", clientOperationId = operationId, listId = listId))
                setOfflineMessage("Очистка списка отправится при синхронизации")
            }
        )
    }

    fun clearPurchasedItems() = viewModelScope.launch {
        val token = _state.value.token ?: return@launch
        val listId = _state.value.selectedListId ?: return@launch
        updateLists { lists ->
            lists.map { list ->
                if (list.id == listId) list.copy(items = list.items.filterNot { it.is_checked }, updated_at = localTimestamp()) else list
            }
        }
        val operationId = newOperationId()
        runOnlineThenSync(
            online = { api().clearCheckedItems("Bearer $token", operationId, listId) },
            offline = {
                enqueue(PendingOperation("clear_checked", clientOperationId = operationId, listId = listId))
                setOfflineMessage("Очистка купленных отправится при синхронизации")
            }
        )
    }

    fun restorePurchasedItems() = viewModelScope.launch {
        val token = _state.value.token ?: return@launch
        val listId = _state.value.selectedListId ?: return@launch
        updateLists { lists ->
            lists.map { list ->
                if (list.id == listId) {
                    list.copy(items = list.items.map { it.copy(is_checked = false, updated_at = localTimestamp()) }, updated_at = localTimestamp())
                } else {
                    list
                }
            }
        }
        val operationId = newOperationId()
        runOnlineThenSync(
            online = { api().restoreCheckedItems("Bearer $token", operationId, listId) },
            offline = {
                enqueue(PendingOperation("restore_checked", clientOperationId = operationId, listId = listId))
                setOfflineMessage("Купленные товары будут возвращены при синхронизации")
            }
        )
    }

    fun updateItem(itemId: Int, name: String, quantity: String) = viewModelScope.launch {
        val token = _state.value.token ?: return@launch
        if (!validateInput(name, 180, "Товар") ||
            !validateInput(quantity, 80, "Количество", allowEmpty = true)) return@launch
        val listId = findListIdForItem(itemId) ?: return@launch
        val baseUpdatedAt = findItemSnapshot(itemId)?.item?.updated_at
        applyLocalItemUpdate(itemId, name = name, quantity = quantity)
        if (itemId < 0) {
            updateQueuedCreatedItem(itemId, name = name, quantity = quantity)
            return@launch
        }
        val operationId = newOperationId()
        runOnlineThenSync(
            online = {
                api().updateItem(
                    authorization = "Bearer $token",
                    clientOperationId = operationId,
                    itemId = itemId,
                    request = ItemUpdate(name = name, quantity = quantity)
                )
            },
            offline = {
                enqueue(PendingOperation("update_item", clientOperationId = operationId, listId = listId, itemId = itemId, name = name, quantity = quantity, baseUpdatedAt = baseUpdatedAt))
                setOfflineMessage("Изменение товара отправится при синхронизации")
            }
        )
    }

    fun deleteItem(itemId: Int) = viewModelScope.launch {
        val token = _state.value.token ?: return@launch
        val snapshot = findItemSnapshot(itemId) ?: return@launch
        lastDeletedItem = snapshot
        removeLocalItem(itemId)
        if (itemId < 0) {
            pendingOperations = pendingOperations.filterNot { it.itemId == itemId }
            savePendingOperations()
            showUndoDelete(message = "Товар удалён", updatePendingCount = true)
            return@launch
        }
        val operationId = newOperationId()
        runOnlineThenSync(
            online = { api().deleteItem("Bearer $token", operationId, itemId) },
            offline = {
                enqueue(PendingOperation("delete_item", clientOperationId = operationId, listId = snapshot.listId, itemId = itemId, baseUpdatedAt = snapshot.item.updated_at))
                showUndoDelete(message = "Товар удалён. Изменение отправится при синхронизации")
            },
            keepUndo = true
        )
    }

    fun undoDeleteItem() = viewModelScope.launch {
        val deleted = lastDeletedItem ?: return@launch
        val token = _state.value.token ?: return@launch
        undoDeleteJob?.cancel()
        lastDeletedItem = null
        applyLocalItem(deleted.listId, deleted.item.copy(updated_at = localTimestamp()))
        pendingOperations = pendingOperations.filterNot { it.type == "delete_item" && it.itemId == deleted.item.id }
        savePendingOperations()
        if (deleted.item.id < 0) {
            enqueue(
                PendingOperation(
                    "create_item",
                    clientOperationId = newOperationId(),
                    listId = deleted.listId,
                    itemId = deleted.item.id,
                    tempId = deleted.item.id.toString(),
                    name = deleted.item.name,
                    quantity = deleted.item.quantity,
                    isChecked = deleted.item.is_checked
                )
            )
            update { copy(canUndoDelete = false, message = "Удаление отменено") }
            return@launch
        }
        val restoreOperationId = newOperationId()
        val restoreTempId = nextTempId()
        runOnlineThenSync(
            online = {
                api().createItem(
                    authorization = "Bearer $token",
                    clientOperationId = restoreOperationId,
                    listId = deleted.listId,
                    request = ItemCreate(
                        name = deleted.item.name,
                        quantity = deleted.item.quantity,
                        is_checked = deleted.item.is_checked,
                        client_operation_id = restoreOperationId,
                        temp_id = restoreTempId.toString()
                    )
                )
            },
            offline = {
                enqueue(
                    PendingOperation(
                        "create_item",
                        clientOperationId = restoreOperationId,
                        listId = deleted.listId,
                        itemId = restoreTempId,
                        tempId = restoreTempId.toString(),
                        name = deleted.item.name,
                        quantity = deleted.item.quantity,
                        isChecked = deleted.item.is_checked
                    )
                )
                update { copy(canUndoDelete = false, message = "Удаление отменено. Товар восстановится при синхронизации") }
            }
        )
    }

    fun createInviteLink() = viewModelScope.launch {
        val token = _state.value.token ?: return@launch
        val listId = _state.value.selectedListId ?: return@launch
        runRequest {
            val invite = api().createInvite("Bearer $token", listId)
            _state.value = _state.value.copy(inviteUrl = invite.url, message = "Ссылка приглашения создана")
        }
    }

    fun acceptInvite(token: String) = viewModelScope.launch {
        val authToken = _state.value.token
        if (authToken == null) {
            _state.value = _state.value.copy(pendingInviteToken = token, message = "Войдите, чтобы присоединиться к списку")
            return@launch
        }
        runRequest {
            api().acceptInvite("Bearer $authToken", token)
            _state.value = _state.value.copy(pendingInviteToken = null, message = "Вы присоединились к списку")
            sync()
        }
    }

    fun clearInviteUrl() = update { copy(inviteUrl = "") }

    fun addCatalogProduct(name: String) {
        val normalizedName = name.trim()
        if (normalizedName.isBlank()) return
        val catalog = _state.value.productCatalog
        if (catalog.any { it.equals(normalizedName, ignoreCase = true) }) return
        saveProductCatalog((catalog + normalizedName).sortedWith(String.CASE_INSENSITIVE_ORDER))
    }

    fun removeCatalogProduct(name: String) {
        saveProductCatalog(_state.value.productCatalog.filterNot { it == name })
    }

    fun selectList(listId: Int) {
        saveSelectedListId(listId)
        update { copy(selectedListId = listId, selectedMembers = emptyList(), selectedActivity = emptyList(), inviteUrl = "") }
    }

    fun setDefaultList(listId: Int) {
        saveDefaultListId(listId)
        update { copy(defaultListId = listId, message = "Основной список выбран") }
    }

    fun saveThemeMode(themeMode: String) {
        val safeThemeMode = if (themeMode in listOf("system", "light", "dark")) themeMode else "system"
        appPreferences.themeMode = safeThemeMode
        update { copy(themeMode = safeThemeMode) }
    }

    fun setMergeDuplicateItems(value: Boolean) {
        appPreferences.mergeDuplicateItems = value
        update { copy(mergeDuplicateItems = value) }
    }

    fun logout() {
        tokenStorage.clearToken()
        undoDeleteJob?.cancel()
        lastDeletedItem = null
        shouldPreferDefaultList = true
        update {
            copy(
                token = null,
                password = "",
                lists = emptyList(),
                selectedMembers = emptyList(),
                selectedActivity = emptyList(),
                inviteUrl = "",
                pendingInviteToken = null,
                selectedListId = null,
                canUndoDelete = false,
                message = null
            )
        }
    }

    fun logoutForServerChange() {
        tokenStorage.clearToken()
        clearCachedAccount()
        update { clearedForServerChange() }
    }

    private fun clearCachedAccount() {
        undoDeleteJob?.cancel()
        lastDeletedItem = null
        shouldPreferDefaultList = true
        pendingOperations = emptyList()
        offlineQueueStorage.clear()
        appPreferences.clearCachedSession()
        appPreferences.cachedSessionKey = null
    }

    private fun validateInput(value: String, max: Int, field: String, allowEmpty: Boolean = false): Boolean {
        if ((allowEmpty || value.isNotBlank()) && value.codePointCount(0, value.length) <= max) return true
        update { copy(message = "$field: допустимо ${if (allowEmpty) "до $max" else "от 1 до $max"} символов") }
        return false
    }

    private suspend fun runOnlineThenSync(
        online: suspend () -> Unit,
        offline: () -> Unit,
        keepUndo: Boolean = false
    ) {
        val session = tokenStorage.sessionVersion
        _state.value = _state.value.copy(isLoading = true, message = null)
        try {
            online()
            if (session != tokenStorage.sessionVersion) return
            sync()
            if (!keepUndo) {
                undoDeleteJob?.cancel()
                lastDeletedItem = null
            }
            _state.value = _state.value.copy(canUndoDelete = keepUndo && lastDeletedItem != null)
            if (keepUndo && lastDeletedItem != null) {
                startUndoDeleteTimer()
            }
        } catch (error: Exception) {
            if (error is CancellationException) throw error
            if (session != tokenStorage.sessionVersion) return
            val authFailure = isAuthenticationFailure(error)
            if (authFailure || isRetryableSyncError(error)) offline()
            if (authFailure) {
                expireSession()
            } else {
                val retryable = isRetryableSyncError(error)
                update { copy(isOffline = retryable, message = if (retryable) message else userFriendlyError(error)) }
                if (!retryable) requestSync(reportedError = userFriendlyError(error))
            }
        } finally {
            _state.value = _state.value.copy(isLoading = false, pendingOperationCount = pendingOperations.size)
        }
    }

    private fun saveServerSettings(useTestServer: Boolean, customServerUrl: String, serverUrl: String): String {
        val settings = ServerSettings(
            useTestServer = useTestServer,
            customServerUrl = if (useTestServer) customServerUrl else serverUrl
        )
        appPreferences.saveServerSettings(settings)
        return settings.effectiveServerUrl
    }

    private suspend fun runRequest(onFailure: ((Exception) -> Unit)? = null, block: suspend () -> Unit) {
        val session = tokenStorage.sessionVersion
        _state.value = _state.value.copy(isLoading = true, message = null)
        try {
            block()
        } catch (error: Exception) {
            if (error is CancellationException) throw error
            if (session != tokenStorage.sessionVersion) return
            val authFailure = isAuthenticationFailure(error)
            onFailure?.invoke(error)
            if (authFailure) {
                expireSession()
            } else {
                _state.value = _state.value.copy(message = userFriendlyError(error), isOffline = isRetryableSyncError(error))
            }
        } finally {
            _state.value = _state.value.copy(isLoading = false, pendingOperationCount = pendingOperations.size)
        }
    }

    private fun markSyncAttempt() {
        val attemptedAt = localTimestamp()
        appPreferences.lastSyncAttemptAt = attemptedAt
        update { copy(lastSyncAttemptAt = attemptedAt) }
    }

    private fun ShoppingUiState.syncStatusText(): String {
        return when {
            token == null -> "Требуется повторный вход"
            pendingOperationCount > 0 -> "Ожидают отправки $pendingOperationCount действий"
            isOffline -> "Сервер недоступен"
            else -> "Синхронизировано"
        }
    }

    private fun userFriendlyError(error: Throwable): String {
        return when {
            error is HttpException -> when (error.code()) {
                401 -> "Неверный email или пароль"
                403 -> "Действие недоступно для этого аккаунта"
                404 -> "Список или товар недоступен"
                422 -> "Сервер отклонил введённые данные"
                else -> "Ошибка сервера (HTTP ${error.code()})"
            }
            error.message == "Укажите адрес сервера" -> "Укажите адрес сервера"
            error.message?.contains("Expected URL scheme", ignoreCase = true) == true -> "Проверьте адрес сервера"
            else -> error.message ?: "Ошибка"
        }
    }

    private fun isAuthenticationFailure(error: Throwable): Boolean {
        if (_state.value.token == null || error !is HttpException) return false
        return error.code() == 401 ||
            (error.code() == 403 && isDisabledAccount(runCatching { error.response()?.errorBody()?.string() }.getOrNull()))
    }

    private fun expireSession() {
        val message = "Срок входа истёк. Войдите снова — данные и очередь изменений сохранены."
        tokenStorage.clearToken()
        appPreferences.lastSyncError = message
        update {
            copy(
                token = null,
                password = "",
                isOffline = false,
                lastSyncError = message,
                message = message
            )
        }
    }

    private suspend fun replayPendingOperations(
        api: com.shoppinglist.mobile.data.ShoppingApi,
        token: String,
        session: Long
    ): List<SyncConflict> {
        val operations = pendingOperations.map { it.withOperationId() }
        if (operations.isEmpty()) return emptyList()
        if (operations != pendingOperations) {
            pendingOperations = operations
            savePendingOperations()
        }
        val serverItems = api.sync("Bearer $token")
            .lists
            .flatMap { it.items }
            .associateBy { it.id }
        return replayQueue(
            operations = operations,
            isPending = { tokenStorage.sessionVersion == session && it in pendingOperations },
            findConflict = { it.findConflict(serverItems[it.itemId]) },
            send = { sendQueuedOperation(api, token, it) },
            rejected = { operation, error ->
                SyncConflict(
                    clientOperationId = operation.operationId(),
                    itemName = operation.name ?: serverItems[operation.itemId]?.name ?: "Список покупок",
                    localDescription = describeLocalChange(operation),
                    serverDescription = userFriendlyError(error),
                    canSendLocal = false
                )
            },
            acknowledge = { operation ->
                if (tokenStorage.sessionVersion == session) {
                    pendingOperations = pendingOperations.filterNot { it == operation }
                    savePendingOperations()
                }
            }
        )
    }

    private suspend fun sendQueuedOperation(
        api: com.shoppinglist.mobile.data.ShoppingApi,
        token: String,
        operation: PendingOperation
    ) {
        when (operation.type) {
            "create_list" -> {
                api.createList(
                    authorization = "Bearer $token",
                    clientOperationId = operation.operationId(),
                    request = ListCreate(
                        name = operation.name.orEmpty(),
                        client_operation_id = operation.operationId(),
                        temp_id = operation.tempId ?: operation.itemId?.toString()
                    )
                )
            }
            "create_item" -> {
                val listId = requireNotNull(operation.listId)
                api.createItem(
                    authorization = "Bearer $token",
                    clientOperationId = operation.operationId(),
                    listId = listId,
                    request = ItemCreate(
                        name = operation.name.orEmpty(),
                        quantity = operation.quantity.orEmpty(),
                        is_checked = operation.isChecked == true,
                        client_operation_id = operation.operationId(),
                        temp_id = operation.tempId ?: operation.itemId?.toString()
                    )
                )
            }
            "update_item" -> {
                val itemId = requireNotNull(operation.itemId)
                api.updateItem(
                    authorization = "Bearer $token",
                    clientOperationId = operation.operationId(),
                    itemId = itemId,
                    request = ItemUpdate(name = operation.name, quantity = operation.quantity, is_checked = operation.isChecked)
                )
            }
            "delete_item" -> {
                val itemId = requireNotNull(operation.itemId)
                api.deleteItem("Bearer $token", operation.operationId(), itemId)
            }
            "clear_list" -> {
                val listId = requireNotNull(operation.listId)
                api.clearList("Bearer $token", operation.operationId(), listId)
            }
            "clear_checked" -> {
                val listId = requireNotNull(operation.listId)
                api.clearCheckedItems("Bearer $token", operation.operationId(), listId)
            }
            "restore_checked" -> {
                val listId = requireNotNull(operation.listId)
                api.restoreCheckedItems("Bearer $token", operation.operationId(), listId)
            }
            "rename_list" -> {
                val listId = requireNotNull(operation.listId)
                api.updateList(
                    authorization = "Bearer $token",
                    clientOperationId = operation.operationId(),
                    listId = listId,
                    request = ListUpdate(operation.name.orEmpty())
                )
            }
            else -> throw IllegalArgumentException("Неизвестное действие")
        }
    }

    private fun enqueue(operation: PendingOperation) {
        pendingOperations = pendingOperations + operation.withOperationId()
        savePendingOperations()
        _state.value = _state.value.copy(pendingOperationCount = pendingOperations.size)
    }

    private fun updateQueuedCreatedItem(itemId: Int, name: String? = null, quantity: String? = null, isChecked: Boolean? = null) {
        pendingOperations = pendingOperations.map {
            if (it.type == "create_item" && it.itemId == itemId) {
                it.copy(
                    name = name ?: it.name,
                    quantity = quantity ?: it.quantity,
                    isChecked = isChecked ?: it.isChecked
                )
            } else {
                it
            }
        }
        savePendingOperations()
        update { copy(pendingOperationCount = pendingOperations.size) }
    }

    private fun applyLocalItem(listId: Int, item: ShoppingItemDto) {
        updateLists { lists ->
            lists.map { list ->
                if (list.id == listId) {
                    list.copy(items = (list.items.filterNot { it.id == item.id } + item), updated_at = localTimestamp())
                } else {
                    list
                }
            }
        }
    }

    private fun applyLocalItemUpdate(itemId: Int, name: String? = null, quantity: String? = null, isChecked: Boolean? = null) {
        updateLists { lists ->
            lists.map { list ->
                list.copy(
                    items = list.items.map { item ->
                        if (item.id == itemId) {
                            item.copy(
                                name = name ?: item.name,
                                quantity = quantity ?: item.quantity,
                                is_checked = isChecked ?: item.is_checked,
                                updated_at = localTimestamp()
                            )
                        } else {
                            item
                        }
                    }
                )
            }
        }
    }

    private fun removeLocalItem(itemId: Int) {
        updateLists { lists ->
            lists.map { list -> list.copy(items = list.items.filterNot { it.id == itemId }, updated_at = localTimestamp()) }
        }
    }

    private fun updateLists(transform: (List<ShoppingListDto>) -> List<ShoppingListDto>) {
        localListsRevision++
        val lists = transform(_state.value.lists)
        cacheLists(lists)
        _state.value = _state.value.copy(lists = lists)
    }

    private fun findListIdForItem(itemId: Int): Int? {
        return _state.value.lists.firstOrNull { list -> list.items.any { it.id == itemId } }?.id
    }

    private fun findItemSnapshot(itemId: Int): DeletedItemSnapshot? {
        for (list in _state.value.lists) {
            val item = list.items.firstOrNull { it.id == itemId }
            if (item != null) return DeletedItemSnapshot(list.id, item)
        }
        return null
    }

    private fun setOfflineMessage(message: String) {
        update { copy(message = message) }
    }

    private fun update(block: ShoppingUiState.() -> ShoppingUiState) {
        _state.value = _state.value.block()
    }

    private fun showUndoDelete(message: String, updatePendingCount: Boolean = false) {
        update {
            copy(
                canUndoDelete = true,
                pendingOperationCount = if (updatePendingCount) pendingOperations.size else pendingOperationCount,
                message = message
            )
        }
        startUndoDeleteTimer()
    }

    private fun startUndoDeleteTimer() {
        undoDeleteJob?.cancel()
        undoDeleteJob = viewModelScope.launch {
            delay(5000)
            lastDeletedItem = null
            update { copy(canUndoDelete = false) }
        }
    }

    private fun api() = ApiClient.create(_state.value.serverUrl, tokenStorage)

    private fun localTimestamp(): String = java.time.Instant.now().toString()

    private fun newOperationId(): String = UUID.randomUUID().toString()

    private fun PendingOperation.withOperationId(): PendingOperation {
        return if (clientOperationId.isNullOrBlank()) copy(clientOperationId = newOperationId()) else this
    }

    private fun PendingOperation.operationId(): String = clientOperationId ?: newOperationId()

    private fun nextTempId(): Int {
        return appPreferences.nextTempId()
    }

    private fun cacheLists(lists: List<ShoppingListDto>) {
        appPreferences.cacheLists(lists)
    }

    private fun loadPendingOperations(): List<PendingOperation> {
        val stored = offlineQueueStorage.loadJson() ?: return emptyList()
        return runCatching {
            val type = object : TypeToken<List<PendingOperation>>() {}.type
            gson.fromJson<List<PendingOperation>>(stored, type)
        }.getOrDefault(emptyList())
    }

    private fun savePendingOperations() {
        offlineQueueStorage.saveJson(gson.toJson(pendingOperations))
    }

    private fun saveSelectedListId(listId: Int?) {
        appPreferences.selectedListId = listId
    }

    private fun saveDefaultListId(listId: Int?) {
        appPreferences.defaultListId = listId
    }

    private fun saveProductCatalog(catalog: List<String>) {
        val cleanedCatalog = normalizeCatalogProducts(catalog)
        productCatalogStorage.save(cleanedCatalog)
        _state.value = _state.value.copy(productCatalog = cleanedCatalog)
    }

    private fun PendingOperation.findConflict(serverItem: ShoppingItemDto?): SyncConflict? {
        if (type !in listOf("update_item", "delete_item")) return null
        val base = baseUpdatedAt?.takeIf { it.isNotBlank() } ?: return null
        val currentServerItem = serverItem ?: return null
        if (currentServerItem.updated_at == base) return null
        return SyncConflict(
            clientOperationId = operationId(),
            itemName = name ?: currentServerItem.name,
            localDescription = describeLocalChange(this),
            serverDescription = describeItem(currentServerItem)
        )
    }
}

internal fun normalizeFastInput(value: String): String? {
    return value.trim().takeIf { it.isNotBlank() }
}

internal fun mergeQuantities(current: String, added: String): String {
    val first = current.trim()
    val second = added.trim()
    if (first.isBlank()) return second
    if (second.isBlank()) return first
    val firstNumber = first.toDoubleOrNull()
    val secondNumber = second.toDoubleOrNull()
    if (firstNumber != null && secondNumber != null) {
        return formatQuantityNumber(firstNumber + secondNumber)
    }
    val firstPart = splitQuantity(first)
    val secondPart = splitQuantity(second)
    if (firstPart != null && secondPart != null && firstPart.second.equals(secondPart.second, ignoreCase = true)) {
        return "${formatQuantityNumber(firstPart.first + secondPart.first)} ${firstPart.second}".trim()
    }
    return "$first + $second"
}

private fun splitQuantity(value: String): Pair<Double, String>? {
    val match = Regex("""^(\d+(?:[.,]\d+)?)\s*(.*)$""").find(value) ?: return null
    val amount = match.groupValues[1].replace(',', '.').toDoubleOrNull() ?: return null
    val unit = match.groupValues[2].trim()
    if (unit.isBlank()) return null
    return amount to unit
}

private fun formatQuantityNumber(value: Double): String {
    return if (value % 1.0 == 0.0) value.toInt().toString() else value.toString().trimEnd('0').trimEnd('.')
}

private fun describeLocalChange(operation: PendingOperation): String {
    if (operation.type == "delete_item") return "Удалить товар"
    val parts = buildList {
        operation.name?.takeIf { it.isNotBlank() }?.let { add(it) }
        operation.quantity?.takeIf { it.isNotBlank() }?.let { add(it) }
        operation.isChecked?.let { add(if (it) "куплено" else "купить") }
    }
    return parts.joinToString(", ").ifBlank { "Изменение на телефоне" }
}

private fun describeItem(item: ShoppingItemDto): String {
    return buildList {
        add(item.name)
        item.quantity.takeIf { it.isNotBlank() }?.let { add(it) }
        add(if (item.is_checked) "куплено" else "купить")
    }.joinToString(", ")
}

internal fun chooseStartupListId(
    lists: List<ShoppingListDto>,
    selectedListId: Int?,
    defaultListId: Int?,
    preferDefaultList: Boolean
): Int? {
    val preferredListId = if (preferDefaultList) defaultListId else selectedListId
    val fallbackListId = if (preferDefaultList) selectedListId else defaultListId
    return lists.firstOrNull { it.id == preferredListId }?.id
        ?: lists.firstOrNull { it.id == fallbackListId }?.id
        ?: lists.firstOrNull()?.id
}
