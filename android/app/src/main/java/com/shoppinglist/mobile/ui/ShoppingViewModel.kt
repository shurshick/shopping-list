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
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.isActive
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.filterNot
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import retrofit2.HttpException
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import java.io.IOException
import java.util.UUID

data class ShoppingUiState(
    val restoringSession: Boolean = false,
    val token: String? = null,
    val serverUrl: String = "",
    val useTestServer: Boolean = false,
    val customServerUrl: String = "",
    val email: String = "",
    val password: String = "",
    val lists: List<ShoppingListDto> = emptyList(),
    val selectedMembers: List<ListMemberDto> = emptyList(),
    val selectedActivity: List<ActivityLogDto> = emptyList(),
    val manualOrder: List<Int> = emptyList(),
    val widgetOpenCount: Int = 0,
    val historyError: String? = null,
    val historyLoading: Boolean = false,
    val inviteUrl: String = "",
    val pendingInviteToken: String? = null,
    val productCatalog: List<String> = emptyList(),
    val themeMode: String = "system",
    val deviceColors: Boolean = false,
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
    val item: ShoppingItemDto,
    val operationId: String? = null,
    val position: Int = 0
)

internal fun sessionUserId(token: String): Int? = runCatching {
    val payload = Base64.decode(token.split('.')[1], Base64.URL_SAFE)
    (Gson().fromJson(payload.decodeToString(), Map::class.java)["sub"] as? String)?.toIntOrNull()
}.getOrNull()

internal fun cachedSessionKey(serverUrl: String, token: String): String? {
    val userId = sessionUserId(token) ?: return null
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

internal fun List<PendingOperation>.readyForReplay(undoId: String?): List<PendingOperation> {
    if (undoId == null) return this
    val held = firstOrNull { it.clientOperationId == undoId } ?: return this
    val index = indexOf(held)
    return filterIndexed { i, op -> i < index || op.listId != held.listId }
}

internal fun List<PendingOperation>.afterItemAck(sent: PendingOperation, item: ShoppingItemDto) =
    filterNot { it == sent }.map {
        if (it.listId == sent.listId && it.itemId == sent.itemId)
            it.copy(itemId = item.id, baseUpdatedAt = item.updated_at)
        else it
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
        if (operation.listId in blockedLists) continue
        if (!isPending(operation)) {
            // An earlier response may have remapped a temporary ID. Replay the new snapshot in order.
            operation.listId?.let { blockedLists += it }
            continue
        }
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
    private var pendingOperations = emptyList<PendingOperation>()
    private val syncMutex = Mutex()
    private var batch: Job? = null
    private var historyRequest: Job? = null
    private var snapshot = emptyList<ShoppingListDto>()
    private var versions = emptyMap<Int, String>()
    private var legacyServer = false
    private var localListsRevision = 0L
    private var lastDeletedItem: DeletedItemSnapshot? = null
    private var undoDeleteJob: Job? = null
    private var shouldPreferDefaultList = true
    private val _state = MutableStateFlow(ShoppingUiState(restoringSession = true))
    val state: StateFlow<ShoppingUiState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            state.filterNot { it.restoringSession }.map { ui ->
                val list = ui.lists.firstOrNull { it.id == ui.selectedListId }
                Triple(ui.token != null, list, ui.manualOrder)
            }.distinctUntilChanged().collect { (signedIn, list, order) ->
                ShoppingWidget.render(getApplication(), signedIn, list, order)
            }
        }
    }

    private fun loadInitialState(): ShoppingUiState {
        appPreferences.migrateTheme()
        val initialToken = tokenStorage.loadToken()
        val initialServerSettings = appPreferences.loadServerSettings()
        if (appPreferences.cachedSessionKey == null) {
            initialToken?.let { appPreferences.cachedSessionKey = cachedSessionKey(initialServerSettings.effectiveServerUrl, it) }
        }
        return ShoppingUiState(
            token = initialToken,
            serverUrl = initialServerSettings.effectiveServerUrl,
            useTestServer = initialServerSettings.useTestServer,
            customServerUrl = initialServerSettings.customServerUrl,
            lists = appPreferences.loadCachedLists(),
            productCatalog = productCatalogStorage.load(defaultProducts),
            themeMode = appPreferences.themeMode,
            deviceColors = appPreferences.deviceColors,
            mergeDuplicateItems = appPreferences.mergeDuplicateItems,
            selectedListId = appPreferences.selectedListId,
            manualOrder = appPreferences.order(appPreferences.selectedListId),
            defaultListId = appPreferences.defaultListId,
            lastSuccessfulSync = appPreferences.lastSuccessfulSync,
            lastSyncAttemptAt = appPreferences.lastSyncAttemptAt,
            lastSyncError = appPreferences.lastSyncError
        )
    }

    private val restoreSession = viewModelScope.launch {
        val (initial, queue) = withContext(Dispatchers.IO) { loadInitialState() to loadPendingOperations() }
        pendingOperations = queue
        _state.value = initial.copy(pendingOperationCount = queue.size)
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

    fun sync() {
        batch?.cancel()
        requestSync()
    }

    private val connectivity = application.getSystemService(android.net.ConnectivityManager::class.java)
    private var lastNetwork: android.net.Network? = null
    private val networkListener = object : android.net.ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: android.net.Network) {
            viewModelScope.launch {
                if (network != lastNetwork && (lastNetwork != null || _state.value.isOffline)) sync()
                lastNetwork = network
            }
        }
    }

    init {
        connectivity.registerDefaultNetworkCallback(networkListener)
    }

    private var live: Job? = null
    private var streamCall: retrofit2.Call<okhttp3.ResponseBody>? = null

    fun background() {
        live?.cancel()
        streamCall?.cancel()
        streamCall = null
    }

    fun foreground() {
        background()
        live = viewModelScope.launch {
            restoreSession.join()
            state.map { it.token }.distinctUntilChanged().onEach { streamCall?.cancel() }.collectLatest { token ->
                if (token == null) return@collectLatest
                var refresh: Job? = null
                val client = ApiClient.create(_state.value.serverUrl, tokenStorage, stream = true)
                var retry = 2000L
                while (isActive) {
                    val call = client.events("Bearer $token")
                    streamCall = call
                    try {
                        val response = withContext(Dispatchers.IO) { call.execute() }
                        if (!response.isSuccessful) {
                            response.errorBody()?.close()
                            if (response.code() in listOf(401, 403, 404, 405)) break
                        } else response.body()?.use { body ->
                            val source = body.source()
                            while (isActive) {
                                val line = withContext(Dispatchers.IO) { source.readUtf8Line() } ?: break
                                if (line == "data: sync") {
                                    retry = 2000L
                                    refresh?.cancel()
                                    refresh = launch {
                                        delay(400)
                                        if (_state.value.token == token && pendingOperations.isEmpty()) requestSync()
                                    }
                                }
                            }
                        }
                    } catch (_: java.io.IOException) {
                        // The normal sync path handles offline state and retries.
                    }
                    delay(retry)
                    retry = (retry * 2).coerceAtMost(60000L)
                }
            }
        }
        viewModelScope.launch {
            restoreSession.join()
            if (pendingOperations.isNotEmpty() && _state.value.token != null) scheduleDelivery()
            if (!syncMutex.isLocked) sync()
        }
    }

    private fun scheduleDelivery() = com.shoppinglist.mobile.QueueWorker.schedule(getApplication())

    suspend fun sendInBackground(): Boolean {
        restoreSession.join()
        return syncMutex.withLock {
            if (pendingOperations.isEmpty() || _state.value.token == null) return@withLock false
            syncOnce(null, null)
            pendingOperations.isNotEmpty() && _state.value.token != null &&
                (_state.value.isOffline || _state.value.conflicts.isEmpty())
        }
    }

    private suspend fun fetchLists(api: com.shoppinglist.mobile.data.ShoppingApi, token: String, session: Long): List<ShoppingListDto> {
        val auth = "Bearer $token"
        if (!legacyServer) {
            try {
                val delta = api.delta(auth, versions)
                if (session != tokenStorage.sessionVersion) return emptyList()
                // Never use optimistic UI edits as the base for conflict detection.
                snapshot = delta.merge(snapshot)
                versions = delta.versions
                return snapshot
            } catch (e: HttpException) {
                if (e.code() !in listOf(404, 405)) throw e
                if (session != tokenStorage.sessionVersion) return emptyList()
                legacyServer = true
            }
        }
        return api.sync(auth).lists
    }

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
            val serverLists = fetchLists(api, token, session)
            if (session != tokenStorage.sessionVersion) return@runRequest
            if (revision != localListsRevision) {
                requestSync(reportedError, selectCreatedList)
                return@runRequest
            }
            val pendingListIds = pendingOperations.mapNotNull { it.listId }.toSet()
            val localLists = _state.value.lists.associateBy { it.id }
            val lists = serverLists.map { serverList ->
                if (serverList.id in pendingListIds) localLists[serverList.id] ?: serverList else serverList
            }
            val nextSelected = selectCreatedList?.takeIf { id -> lists.any { it.id == id } } ?: chooseStartupListId(
                lists = lists,
                selectedListId = _state.value.selectedListId,
                defaultListId = _state.value.defaultListId,
                preferDefaultList = shouldPreferDefaultList
            )
            val nextDefault = serverLists.firstOrNull { it.id == _state.value.defaultListId }?.id
            if (lists != _state.value.lists) cacheLists(lists)
            val syncedAt = localTimestamp()
            appPreferences.lastSuccessfulSync = syncedAt
            val syncError = if (conflicts.isNotEmpty()) "Есть неподтверждённые изменения" else reportedError
            appPreferences.lastSyncError = syncError
            _state.value = _state.value.copy(
                token = tokenStorage.loadToken() ?: token,
                lists = lists,
                selectedListId = nextSelected,
                manualOrder = appPreferences.order(nextSelected),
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
        if (pendingOperations.isNotEmpty() || syncMutex.isLocked) return
        val selected = _state.value.selectedListId
        val primary = _state.value.defaultListId
        appPreferences.clearCachedSession()
        saveSelectedListId(selected)
        saveDefaultListId(primary)
        snapshot = emptyList()
        versions = emptyMap()
        update {
            copy(
                lists = emptyList(),
                lastSuccessfulSync = null,
                lastSyncAttemptAt = null,
                lastSyncError = null,
                diagnosticsCheckResult = null,
                message = "Локальный кэш очищен"
            )
        }
        sync()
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
        if (_state.value.token == null) return@launch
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
                mergeIntoExistingItem(existingItem, normalizedQuantity)
                return@launch
            }
        }
        val tempItem = ShoppingItemDto(nextTempId(), normalizedName, normalizedQuantity, false, localTimestamp())
        applyLocalItem(listId, tempItem)
        submit(PendingOperation("create_item", listId = listId, itemId = tempItem.id,
            tempId = tempItem.id.toString(), name = normalizedName, quantity = normalizedQuantity, isChecked = false))
    }

    fun toggleItem(itemId: Int, checked: Boolean) {
        changeItem(itemId, checked = checked)
    }

    private fun mergeIntoExistingItem(existingItem: ShoppingItemDto, quantity: String) {
        val nextQuantity = mergeQuantities(existingItem.quantity, quantity)
        if (!validateInput(nextQuantity, 80, "Количество", allowEmpty = true)) return
        changeItem(existingItem.id, quantity = nextQuantity, checked = false)
    }

    private fun changeItem(itemId: Int, name: String? = null, quantity: String? = null, checked: Boolean? = null) {
        if (_state.value.token == null) return
        val snapshot = findItemSnapshot(itemId) ?: return
        applyLocalItemUpdate(itemId, name, quantity, checked)
        submit(PendingOperation("update_item", listId = snapshot.listId, itemId = itemId,
            name = name, quantity = quantity, isChecked = checked, baseUpdatedAt = snapshot.item.updated_at))
    }

    private fun submit(operation: PendingOperation) {
        enqueue(operation)
        batch?.cancel()
        batch = viewModelScope.launch {
            delay(600)
            requestSync()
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

    fun loadActivity() {
        val token = _state.value.token ?: return
        val listId = _state.value.selectedListId ?: return
        val session = tokenStorage.sessionVersion
        fun current() = session == tokenStorage.sessionVersion && _state.value.selectedListId == listId
        historyRequest?.cancel()
        historyRequest = viewModelScope.launch {
            update { copy(selectedActivity = emptyList(), historyError = null, historyLoading = true) }
            try {
                val response = api().listActivity("Bearer $token", listId)
                if (current()) update { copy(selectedActivity = response.events, historyLoading = false) }
            } catch (error: Exception) {
                if (error is CancellationException) throw error
                if (!current()) return@launch
                update { copy(historyError = userFriendlyError(error), historyLoading = false) }
                if (isAuthenticationFailure(error)) expireSession()
            }
        }
    }

    fun clearListActivity() = viewModelScope.launch {
        val token = _state.value.token ?: return@launch
        val listId = _state.value.selectedListId ?: return@launch
        val session = tokenStorage.sessionVersion
        runRequest {
            api().clearListActivity("Bearer $token", listId)
            if (session != tokenStorage.sessionVersion || _state.value.selectedListId != listId) return@runRequest
            historyRequest?.cancel()
            update { copy(selectedActivity = emptyList(), historyLoading = false, historyError = null,
                isOffline = false, message = "История списка очищена") }
        }
    }

    fun renameList(listId: Int, name: String) = viewModelScope.launch {
        if (_state.value.token == null) return@launch
        if (!validateInput(name, 120, "Название списка")) return@launch
        updateLists { lists -> lists.map { if (it.id == listId) it.copy(name = name, updated_at = localTimestamp()) else it } }
        submit(PendingOperation("rename_list", listId = listId, name = name))
    }

    fun copyList(listId: Int) = viewModelScope.launch {
        val token = _state.value.token ?: return@launch
        runRequest {
            api().copyList("Bearer $token", listId)
            sync()
        }
    }

    fun deleteList(listId: Int) = viewModelScope.launch {
        val token = _state.value.token ?: return@launch
        val operationId = newOperationId()
        runOnlineThenSync(
            online = {
                api().deleteList("Bearer $token", operationId, listId)
            },
            offline = { setOfflineMessage("Удаление списка доступно после подключения к серверу") }
        )
    }

    fun clearSelectedList() = viewModelScope.launch {
        if (_state.value.token == null) return@launch
        val listId = _state.value.selectedListId ?: return@launch
        updateLists { lists -> lists.map { if (it.id == listId) it.copy(items = emptyList(), updated_at = localTimestamp()) else it } }
        submit(PendingOperation("clear_list", listId = listId))
    }

    fun clearPurchasedItems() = viewModelScope.launch {
        if (_state.value.token == null) return@launch
        val listId = _state.value.selectedListId ?: return@launch
        updateLists { lists ->
            lists.map { list ->
                if (list.id == listId) list.copy(items = list.items.filterNot { it.is_checked }, updated_at = localTimestamp()) else list
            }
        }
        submit(PendingOperation("clear_checked", listId = listId))
    }

    fun restorePurchasedItems() = viewModelScope.launch {
        if (_state.value.token == null) return@launch
        val listId = _state.value.selectedListId ?: return@launch
        updateLists { lists ->
            lists.map { list ->
                if (list.id == listId) {
                    list.copy(items = list.items.map { it.copy(is_checked = false) }, updated_at = localTimestamp())
                } else {
                    list
                }
            }
        }
        submit(PendingOperation("restore_checked", listId = listId))
    }

    fun updateItem(itemId: Int, name: String, quantity: String) = viewModelScope.launch {
        if (_state.value.token == null) return@launch
        if (!validateInput(name, 180, "Товар") ||
            !validateInput(quantity, 80, "Количество", allowEmpty = true)) return@launch
        changeItem(itemId, name = name, quantity = quantity)
    }

    fun deleteItem(itemId: Int) {
        if (_state.value.token == null) return
        val snapshot = findItemSnapshot(itemId) ?: return
        val operationId = newOperationId()
        undoDeleteJob?.cancel()
        lastDeletedItem = snapshot.copy(operationId = operationId)
        enqueue(PendingOperation("delete_item", operationId, snapshot.listId, itemId,
            baseUpdatedAt = snapshot.item.updated_at))
        removeLocalItem(itemId)
        update { copy(canUndoDelete = true, message = null) }
        undoDeleteJob = viewModelScope.launch {
            delay(5000)
            lastDeletedItem = null
            update { copy(canUndoDelete = false) }
            sync()
        }
    }

    fun undoDeleteItem() {
        val deleted = lastDeletedItem ?: return
        undoDeleteJob?.cancel()
        lastDeletedItem = null
        pendingOperations = pendingOperations.filterNot { it.clientOperationId == deleted.operationId }
        savePendingOperations()
        updateLists { lists ->
            lists.map { list ->
                if (list.id != deleted.listId) list else list.copy(items = list.items.toMutableList().apply {
                    add(deleted.position.coerceAtMost(size), deleted.item)
                })
            }
        }
        update { copy(canUndoDelete = false, pendingOperationCount = pendingOperations.size, message = null) }
        sync()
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
        restoreSession.join()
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

    fun moveItem(listId: Int, from: Int, to: Int) {
        val ui = _state.value
        if (ui.selectedListId != listId) return
        val list = ui.lists.firstOrNull { it.id == listId } ?: return
        val order = moveProduct(list.items, ui.manualOrder, from, to)
        if (order != ui.manualOrder) {
            appPreferences.saveOrder(listId, order)
            update { copy(manualOrder = order) }
        }
    }

    fun resetOrder() {
        val id = _state.value.selectedListId ?: return
        appPreferences.saveOrder(id, emptyList())
        update { copy(manualOrder = emptyList()) }
    }

    fun openWidgetList() = viewModelScope.launch {
        restoreSession.join()
        val id = appPreferences.selectedListId ?: return@launch
        if (_state.value.token != null && _state.value.lists.any { it.id == id }) {
            selectList(id)
            update { copy(widgetOpenCount = widgetOpenCount + 1) }
        }
    }

    fun selectList(listId: Int) {
        shouldPreferDefaultList = false
        saveSelectedListId(listId)
        update { copy(selectedListId = listId, manualOrder = appPreferences.order(listId), selectedMembers = emptyList(), selectedActivity = emptyList(), inviteUrl = "") }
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

    fun saveDeviceColors(enabled: Boolean) {
        appPreferences.deviceColors = enabled
        update { copy(deviceColors = enabled) }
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
        versions = emptyMap()
        snapshot = emptyList()
        legacyServer = false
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
        offline: () -> Unit
    ) {
        val session = tokenStorage.sessionVersion
        _state.value = _state.value.copy(isLoading = true, message = null)
        try {
            online()
            if (session != tokenStorage.sessionVersion) return
            sync()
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
            error is IOException -> "Нет связи с сервером"
            isRetryableSyncError(error) -> "Сервер временно недоступен"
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
        val ready = operations.readyForReplay(lastDeletedItem?.operationId)
        if (ready.isEmpty()) return emptyList()
        val serverItems = if (ready.none { it.baseUpdatedAt != null }) emptyMap() else fetchLists(api, token, session)
            .flatMap { it.items }
            .associateBy { it.id }
        if (session != tokenStorage.sessionVersion) return emptyList()
        return replayQueue(
            operations = ready,
            isPending = { tokenStorage.sessionVersion == session && it in pendingOperations },
            findConflict = { it.findConflict(serverItems[it.itemId]) },
            send = { sendQueuedOperation(api, token, it, session) },
            rejected = { operation, error ->
                SyncConflict(
                    clientOperationId = operation.operationId(),
                    itemName = operation.name ?: serverItems[operation.itemId]?.name ?: "Список покупок",
                    localDescription = describeLocalChange(operation),
                    serverDescription = if (error is HttpException && error.code() == 409)
                        "Товар изменён на другом устройстве" else userFriendlyError(error),
                    canSendLocal = error is HttpException && error.code() == 409 && operation.baseUpdatedAt != null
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
        operation: PendingOperation,
        session: Long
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
                val created = api.createItem(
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
                if (session == tokenStorage.sessionVersion) acknowledgeItem(operation, created)
            }
            "update_item" -> {
                val itemId = requireNotNull(operation.itemId)
                val updated = api.updateItem(
                    authorization = "Bearer $token",
                    clientOperationId = operation.operationId(),
                    itemId = itemId,
                    request = ItemUpdate(name = operation.name, quantity = operation.quantity, is_checked = operation.isChecked),
                    baseUpdatedAt = operation.baseUpdatedAt
                )
                if (session == tokenStorage.sessionVersion) acknowledgeItem(operation, updated)
            }
            "delete_item" -> {
                val itemId = requireNotNull(operation.itemId)
                api.deleteItem("Bearer $token", operation.operationId(), itemId, operation.baseUpdatedAt)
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
        scheduleDelivery()
        _state.value = _state.value.copy(pendingOperationCount = pendingOperations.size)
    }

    private fun acknowledgeItem(operation: PendingOperation, item: ShoppingItemDto) {
        pendingOperations = pendingOperations.afterItemAck(operation, item)
        val listId = operation.listId
        if (listId != null && operation.itemId != item.id) {
            val order = appPreferences.order(listId)
            if (operation.itemId in order) {
                val rebound = order.map { if (it == operation.itemId) item.id else it }
                appPreferences.saveOrder(listId, rebound)
                if (_state.value.selectedListId == listId) update { copy(manualOrder = rebound) }
            }
        }
        fun ShoppingItemDto.rebind() = if (id == operation.itemId)
            copy(id = item.id, updated_at = item.updated_at) else this
        lastDeletedItem = lastDeletedItem?.let { it.copy(item = it.item.rebind()) }
        updateLists { lists ->
            lists.map { list ->
                if (list.id == operation.listId) list.copy(items = list.items.map { it.rebind() }) else list
            }
        }
        if (pendingOperations.any { it.itemId == item.id && it.clientOperationId != lastDeletedItem?.operationId }) sync()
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
                                is_checked = isChecked ?: item.is_checked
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

    private fun findItemSnapshot(itemId: Int): DeletedItemSnapshot? {
        for (list in _state.value.lists) {
            val item = list.items.firstOrNull { it.id == itemId }
            if (item != null) return DeletedItemSnapshot(list.id, item, position = list.items.indexOf(item))
        }
        return null
    }

    private fun setOfflineMessage(message: String) {
        update { copy(message = message) }
    }

    private fun update(block: ShoppingUiState.() -> ShoppingUiState) {
        _state.value = _state.value.block()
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
        if (type == "update_item" && (name == null || name == currentServerItem.name) &&
            (quantity == null || quantity == currentServerItem.quantity) &&
            (isChecked == null || isChecked == currentServerItem.is_checked)) return null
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
