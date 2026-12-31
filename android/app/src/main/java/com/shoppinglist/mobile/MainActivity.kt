package com.shoppinglist.mobile

import androidx.compose.foundation.combinedClickable
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.text.input.KeyboardType

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast
import androidx.core.content.FileProvider
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.lifecycle.lifecycleScope
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.Image
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.DragIndicator
import androidx.compose.material3.VerticalDivider
import androidx.compose.ui.res.painterResource
import androidx.compose.foundation.clickable
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Switch
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.activity.compose.BackHandler
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyListState
import com.shoppinglist.mobile.ui.ShoppingWidget
import com.shoppinglist.mobile.ui.orderedItems
import com.shoppinglist.mobile.ui.frequentProducts
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.automirrored.filled.Undo
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CleaningServices
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.People
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.annotation.DrawableRes
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.ShoppingCart
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.DirectionsCar
import androidx.compose.material.icons.filled.LocalCafe
import androidx.compose.material.icons.filled.ExitToApp
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import com.shoppinglist.mobile.ui.sessionUserId
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Storefront
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.ui.draw.clip
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.runtime.SideEffect
import androidx.core.view.WindowCompat
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.SettingsBrightness

import androidx.compose.foundation.layout.heightIn
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.shoppinglist.mobile.BuildConfig
import com.shoppinglist.mobile.data.repository.ApkUpdateDownload
import com.shoppinglist.mobile.data.repository.UpdateRepository
import com.shoppinglist.mobile.domain.model.AppUpdateInfo
import com.shoppinglist.mobile.domain.model.DiagnosticsEndpointStatus
import com.shoppinglist.mobile.domain.model.DiagnosticsInfo
import com.shoppinglist.mobile.ui.ShoppingUiState
import com.shoppinglist.mobile.ui.ShoppingViewModel
import com.shoppinglist.mobile.ui.SyncConflict
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File

class MainActivity : ComponentActivity() {
    private val viewModel get() = (application as SyncApplication).shopping

    override fun onStart() {
        super.onStart()
        viewModel.foreground()
    }

    override fun onStop() {
        viewModel.background()
        super.onStop()
    }
    private val updateRepository by lazy { UpdateRepository(applicationContext) }
    private val apkDownload by lazy { ApkUpdateDownload(applicationContext) }
    private var startupUpdate by mutableStateOf<AppUpdateInfo?>(null)
    private var pendingApkName: String? = null
    private var downloadingUpdate by mutableStateOf(false)
    private var updateFailure by mutableStateOf<Pair<String, String>?>(null)
    private var updateDownloadUrl: String? = null
    private val installPermission = registerForActivityResult(ActivityResultContracts.StartActivityForResult()) {
        val apk = pendingApkName?.let { File(apkDownload.directory, it) }
        pendingApkName = null
        if (apk != null) {
            if (packageManager.canRequestPackageInstalls()) {
                openInstaller(apk)
            } else {
                showInstallError("Для установки разрешите обновление из «Списка покупок» в настройках Android.")
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        pendingApkName = savedInstanceState?.getString("pendingApkName")
        updateDownloadUrl = savedInstanceState?.getString("updateDownloadUrl")
        handleInviteIntent(intent)
        if (savedInstanceState == null) {
            if (intent.action == ShoppingWidget.OPEN) viewModel.openWidgetList()
            lifecycleScope.launch { startupUpdate = updateRepository.checkForUpdate() }
        }
        setContent {
            val state by viewModel.state.collectAsState()
            val useDarkTheme = when (state.themeMode) {
                "dark" -> true
                "light" -> false
                else -> isSystemInDarkTheme()
            }
            val colors = when {
                state.deviceColors && android.os.Build.VERSION.SDK_INT >= 31 ->
                    if (useDarkTheme) dynamicDarkColorScheme(this) else dynamicLightColorScheme(this)
                useDarkTheme -> darkColorScheme(primary = Color(0xFFFF895D), onPrimary = Color(0xFF21140F),
                    background = Color(0xFF151516), surface = Color(0xFF232325), surfaceContainer = Color(0xFF303033),
                    onSurfaceVariant = Color(0xFFCCC8C6), tertiary = Color(0xFF96DDB8))
                else -> lightColorScheme(primary = Color(0xFF5441CB), background = Color(0xFFF7F6FE),
                    surface = Color.White, surfaceContainer = Color(0xFFE8E6F4),
                    onSurface = Color(0xFF232139), onSurfaceVariant = Color(0xFF514D64), tertiary = Color(0xFF006B56))
            }
            SideEffect {
                WindowCompat.getInsetsController(window, window.decorView).apply {
                    isAppearanceLightStatusBars = !useDarkTheme
                    isAppearanceLightNavigationBars = !useDarkTheme
                }
                if (android.os.Build.VERSION.SDK_INT < 35) {
                    window.statusBarColor = colors.surface.toArgb()
                    window.navigationBarColor = colors.surface.toArgb()
                }
            }
            MaterialTheme(
                colorScheme = colors,
                shapes = MaterialTheme.shapes.copy(extraSmall = RoundedCornerShape(12.dp))
            ) {
                Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    if (state.restoringSession) {
                        androidx.compose.foundation.layout.Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            androidx.compose.material3.CircularProgressIndicator()
                        }
                    } else if (state.token == null) {
                        LoginScreen(
                            state,
                            viewModel::setServerUrl,
                            viewModel::setUseTestServer,
                            viewModel::setEmail,
                            viewModel::setPassword,
                            viewModel::login
                        )
                    } else {
                        ShoppingScreen(
                            state,
                            viewModel::sync,
                            viewModel::selectList,
                            viewModel::setDefaultList,
                            viewModel::createList,
                            viewModel::createItem,
                            viewModel::toggleItem,
                            viewModel::deleteItem,
                            viewModel::shareList,
                            viewModel::loadMembers,
                            viewModel::loadActivity,
                            viewModel::moveItem,
                            viewModel::resetOrder,
                            viewModel::clearListActivity,
                            viewModel::renameList,
                            viewModel::copyList,
                            viewModel::deleteList,
                            viewModel::clearSelectedList,
                            viewModel::clearPurchasedItems,
                            viewModel::restorePurchasedItems,
                            viewModel::updateItem,
                            viewModel::undoDeleteItem,
                            viewModel::createInviteLink,
                            viewModel::clearInviteUrl,
                            viewModel::addCatalogProduct,
                            viewModel::removeCatalogProduct,
                            viewModel::saveThemeMode,
                            viewModel::saveDeviceColors,
                            viewModel::setMergeDuplicateItems,
                            viewModel::keepServerConflict,
                            viewModel::sendLocalConflict,
                            viewModel::logoutForServerChange,
                            viewModel::logout,
                            viewModel::checkDiagnostics,
                            viewModel::retrySyncFromDiagnostics,
                            viewModel::currentDiagnosticsInfo,
                            viewModel::clearLocalCacheFromDiagnostics,
                            updateRepository,
                            startupUpdate,
                            { update -> startupUpdate = null; update?.let { updateRepository.dismissUpdate(it.latestVersion) } },
                            downloadingUpdate,
                            ::downloadUpdate
                        )
                    }
                }
                updateFailure?.let { (message, downloadUrl) ->
                    AlertDialog(
                        onDismissRequest = { updateFailure = null },
                        title = { Text("Обновление приложения") },
                        text = { Text(message) },
                        confirmButton = {
                            TextButton(onClick = {
                                updateFailure = null
                                try {
                                    startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(downloadUrl)))
                                } catch (_: android.content.ActivityNotFoundException) {
                                    Toast.makeText(this, "Не удалось открыть браузер", Toast.LENGTH_SHORT).show()
                                }
                            }) { Text("Скачать в браузере") }
                        },
                        dismissButton = { TextButton(onClick = { updateFailure = null }) { Text("Закрыть") } }
                    )
                }
            }
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putString("pendingApkName", pendingApkName)
        outState.putString("updateDownloadUrl", updateDownloadUrl)
        super.onSaveInstanceState(outState)
    }

    private fun downloadUpdate(update: AppUpdateInfo) {
        if (downloadingUpdate || pendingApkName != null) return
        updateDownloadUrl = update.apkDownloadUrl
        downloadingUpdate = true
        lifecycleScope.launch {
            try {
                val apk = apkDownload.download(update)
                if (packageManager.canRequestPackageInstalls()) {
                    openInstaller(apk)
                } else {
                    pendingApkName = apk.name
                    installPermission.launch(
                        Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.fromParts("package", packageName, null))
                    )
                }
            } catch (error: CancellationException) {
                throw error
            } catch (error: java.io.IOException) {
                showInstallError(error.message ?: "Не удалось скачать обновление")
            } catch (_: Exception) {
                pendingApkName = null
                showInstallError("Не удалось открыть настройки установки")
            } finally {
                downloadingUpdate = false
            }
        }
    }

    private fun openInstaller(apk: File) {
        if (!apk.isFile) {
            showInstallError("Скачанный APK недоступен. Скачайте обновление заново.")
            return
        }
        try {
            val uri = FileProvider.getUriForFile(this, "$packageName.fileprovider", apk)
            startActivity(
                Intent(Intent.ACTION_VIEW)
                    .setDataAndType(uri, "application/vnd.android.package-archive")
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            )
        } catch (_: Exception) {
            showInstallError("Не удалось открыть установщик Android")
        }
    }

    private fun showInstallError(message: String) {
        val url = updateDownloadUrl
        if (url != null) updateFailure = message to url
        else Toast.makeText(this, message, Toast.LENGTH_LONG).show()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleInviteIntent(intent)
        if (intent.action == ShoppingWidget.OPEN) viewModel.openWidgetList()
    }

    private fun handleInviteIntent(intent: Intent?) {
        val data = intent?.data ?: return
        if (data.scheme == "shoppinglist" && data.host == "join") {
            val token = data.pathSegments.firstOrNull()
            if (!token.isNullOrBlank()) {
                viewModel.acceptInvite(token)
            }
        }
    }
}

@Composable
private fun LoginScreen(
    state: ShoppingUiState,
    onServerUrl: (String) -> Unit,
    onUseTestServer: (Boolean) -> Unit,
    onEmail: (String) -> Unit,
    onPassword: (String) -> Unit,
    onLogin: (Boolean) -> Unit
) {
    val scroll = rememberScrollState()
    val keyboard = LocalSoftwareKeyboardController.current
    var passwordFocused by remember { mutableStateOf(false) }
    LaunchedEffect(passwordFocused, scroll.maxValue) {
        if (passwordFocused && scroll.maxValue != Int.MAX_VALUE) scroll.scrollTo(scroll.maxValue)
    }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .imePadding()
            .verticalScroll(scroll)
            .padding(20.dp),
        verticalArrangement = Arrangement.Center
    ) {
        if (LocalConfiguration.current.screenHeightDp / LocalDensity.current.fontScale >= 560) {
            GroceryBag(Modifier.background(badgeColors.first(), MaterialTheme.shapes.extraLarge).padding(5.dp).size(74.dp))
            Spacer(Modifier.height(16.dp))
        }
        Text("Список покупок", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
        Text("Войдите или создайте аккаунт", color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(24.dp))
        OutlinedTextField(
            state.customServerUrl,
            {
                onServerUrl(it)
            },
            label = { Text("Адрес сервера") },
            placeholder = { Text("https://shopping.example.com") },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            enabled = !state.useTestServer
        )
        Spacer(Modifier.height(8.dp))
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .clickable {
                    val checked = !state.useTestServer
                    onUseTestServer(checked)
                }
        ) {
            Checkbox(
                checked = state.useTestServer,
                onCheckedChange = { checked ->
                    onUseTestServer(checked)
                }
            )
            Text("Использовать тестовый сервер")
        }
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(state.email, onEmail, label = { Text("Email") }, modifier = Modifier.fillMaxWidth(), singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email, imeAction = ImeAction.Next))
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(
            state.password,
            onPassword,
            label = { Text("Пароль") },
            visualTransformation = PasswordVisualTransformation(),
            modifier = Modifier.fillMaxWidth().onFocusChanged { passwordFocused = it.isFocused },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = {
                keyboard?.hide()
                if (!state.isLoading) onLogin(false)
            }),
            singleLine = true
        )
        Spacer(Modifier.height(16.dp))
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(modifier = Modifier.fillMaxWidth(), onClick = { onLogin(false) }, enabled = !state.isLoading) { Text("Войти") }
            OutlinedButton(modifier = Modifier.fillMaxWidth(), onClick = { onLogin(true) }, enabled = !state.isLoading,
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp)) { Text("Регистрация") }
        }
        state.message?.let {
            Spacer(Modifier.height(12.dp))
            Text(it, color = MaterialTheme.colorScheme.error)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun ShoppingScreen(
    state: ShoppingUiState,
    onSync: () -> Unit,
    onSelectList: (Int) -> Unit,
    onSetDefaultList: (Int) -> Unit,
    onCreateList: (String) -> Unit,
    onCreateItem: (String, String, Boolean) -> Unit,
    onToggleItem: (Int, Boolean) -> Unit,
    onDeleteItem: (Int) -> Unit,
    onShareList: (String) -> Unit,
    onLoadMembers: () -> Unit,
    onLoadActivity: () -> Unit,
    onMove: (Int, Int, Int) -> Unit,
    onResetOrder: () -> Unit,
    onClearActivity: () -> Unit,
    onRenameList: (Int, String) -> Unit,
    onCopyList: (Int) -> Unit,
    onDeleteList: (Int) -> Unit,
    onClearList: () -> Unit,
    onClearPurchased: () -> Unit,
    onRestorePurchased: () -> Unit,
    onUpdateItem: (Int, String, String) -> Unit,
    onUndoDeleteItem: () -> Unit,
    onCreateInviteLink: () -> Unit,
    onClearInviteUrl: () -> Unit,
    onAddCatalogProduct: (String) -> Unit,
    onRemoveCatalogProduct: (String) -> Unit,
    onSaveThemeMode: (String) -> Unit,
    onDeviceColors: (Boolean) -> Unit,
    onMergeDuplicateItems: (Boolean) -> Unit,
    onKeepServerConflict: (String) -> Unit,
    onSendLocalConflict: (String) -> Unit,
    onChangeServer: () -> Unit,
    onLogout: () -> Unit,
    onCheckDiagnostics: () -> Unit,
    onRetrySync: () -> Unit,
    onDiagnosticsInfo: () -> DiagnosticsInfo,
    onClearLocalCache: () -> Unit,
    updateRepository: UpdateRepository,
    appUpdateInfo: AppUpdateInfo?,
    onHideUpdate: (AppUpdateInfo?) -> Unit,
    downloadingUpdate: Boolean,
    onDownloadUpdate: (AppUpdateInfo) -> Unit
) {
    val userId = remember(state.token) { state.token?.let(::sessionUserId) }
    val account = "${state.serverUrl}|$userId"
    val drafts = rememberSaveableStateHolder()
    val itemNameFocusRequester = remember { FocusRequester() }
    val keyboardController = LocalSoftwareKeyboardController.current
    var menuOpen by remember(state.widgetOpenCount) { mutableStateOf(false) }
    var listMenuOpen by remember(state.widgetOpenCount) { mutableStateOf(false) }
    var createListDialogOpen by remember { mutableStateOf(false) }
    var selectListDialogOpen by remember(state.widgetOpenCount) { mutableStateOf(false) }
    var shareDialogOpen by remember { mutableStateOf(false) }
    var membersDialogOpen by remember(state.widgetOpenCount) { mutableStateOf(false) }
    var activityDialogOpen by remember(state.selectedListId, state.widgetOpenCount) { mutableStateOf(false) }
    var clearActivityDialogOpen by remember { mutableStateOf(false) }
    var renameId by remember { mutableStateOf<Int?>(null) }
    var deleteId by remember { mutableStateOf<Int?>(null) }
    var clearDialogOpen by remember { mutableStateOf(false) }
    var clearPurchasedDialogOpen by remember { mutableStateOf(false) }
    var inviteDialogOpen by remember { mutableStateOf(false) }
    var catalogDialogOpen by remember(state.widgetOpenCount) { mutableStateOf(false) }
    var settingsDialogOpen by remember(state.widgetOpenCount) { mutableStateOf(false) }
    var diagnosticsDialogOpen by remember(state.widgetOpenCount) { mutableStateOf(false) }
    var aboutDialogOpen by remember(state.widgetOpenCount) { mutableStateOf(false) }
    var editingItem by remember { mutableStateOf<com.shoppinglist.mobile.data.ShoppingItemDto?>(null) }
    val context = LocalContext.current
    val selectedList = state.lists.firstOrNull { it.id == state.selectedListId }
    val styles = remember(account) { ListStyles(context, account) }
    val preferences = remember { context.getSharedPreferences("display", android.content.Context.MODE_PRIVATE) }
    val listKey = "$account|${selectedList?.id}"
    val groupKey = "departments|$listKey"
    var grouped by remember(groupKey) { mutableStateOf(preferences.getBoolean(groupKey, true)) }
    var ordering by remember(listKey) { mutableStateOf(false) }
    var cleaning by remember(listKey) { mutableStateOf(false) }
    val overrides = remember(listKey) { mutableStateMapOf<String, String>() }
    fun departmentKey(name: String) = "dept|$listKey|${name.trim().lowercase()}"
    fun department(name: String): String {
        val key = departmentKey(name)
        return overrides[key] ?: preferences.getString(key, null) ?: suggestedDepartment(name)
    }
    val syncWarning = state.isOffline || state.pendingOperationCount > 0
    var compact by remember { mutableStateOf(preferences.getBoolean("compact", false)) }
    var adding by rememberSaveable(listKey) { mutableStateOf(false) }
    var shopping by rememberSaveable(listKey) { mutableStateOf(false) }
    var importing by rememberSaveable(listKey) { mutableStateOf(false) }
    var pasted by rememberSaveable(listKey) { mutableStateOf("") }
    val screen = androidx.compose.ui.platform.LocalView.current
    androidx.compose.runtime.DisposableEffect(screen, shopping, settingsDialogOpen) {
        val previous = screen.keepScreenOn
        if (shopping && !settingsDialogOpen) screen.keepScreenOn = true
        onDispose { screen.keepScreenOn = previous }
    }
    BackHandler(enabled = adding && !settingsDialogOpen) { adding = false }
    val folded = remember(listKey) { mutableStateMapOf<String, Boolean>() }
    val navigation = rememberCoroutineScope()
    val dark = MaterialTheme.colorScheme.background.luminance() < 0.5f
    fun showGroups(value: Boolean) {
        grouped = value
        ordering = false
        preferences.edit().putBoolean(groupKey, value).apply()
    }
    fun changeView(small: Boolean) {
        compact = small
        ordering = false
        preferences.edit().putBoolean("compact", small).apply()
    }
    var collapse by remember { mutableStateOf(preferences.getBoolean("collapse", true)) }
    val colorIndex = selectedList?.let { styles[it.id].color } ?: 0
    val accent by animateColorAsState(
        if (colorIndex == 0) MaterialTheme.colorScheme.primary else if (MaterialTheme.colorScheme.surface.luminance() < 0.5f) badgeColors[colorIndex] else strongColors[colorIndex],
        label = "list accent")
    var frequentOpen by remember(selectedList?.id, state.widgetOpenCount) { mutableStateOf(false) }
    val visibleItems = remember(selectedList?.items, state.manualOrder) {
        orderedItems(selectedList?.items.orEmpty(), state.manualOrder)
    }
    val scroll = androidx.compose.runtime.key(selectedList?.id) { rememberLazyListState() }
    val entrance = remember(selectedList?.id) { Animatable(0f) }
    LaunchedEffect(entrance) { entrance.animateTo(1f, tween(190)) }
    val reorder = rememberReorderableLazyListState(scroll) { from, to ->
        if (selectedList != null && from.key is Int && to.key is Int) {
            onMove(selectedList.id, from.key as Int, to.key as Int)
        }
    }
    val activeItems = remember(visibleItems) { visibleItems.filterNot { it.is_checked } }
    val purchasedItems = remember(visibleItems) { visibleItems.filter { it.is_checked } }
    val route = grouped && !ordering
    val groups = activeItems.groupBy { if (route) department(it.name) else "" }
    val stops = departments.filter { it in groups }
    val firstGroupIndex = if (appUpdateInfo == null) 2 else 3
    val headers = mutableListOf<Int>()
    var position = firstGroupIndex
    for (title in stops) {
        headers.add(position++)
        if (folded[title] != true) position += groups.getValue(title).size
    }
    fun nextDepartment() {
        val first = scroll.firstVisibleItemIndex
        val target = headers.indexOfFirst { it > maxOf(first, firstGroupIndex) }
        val index = if (scroll.canScrollForward && target >= 0) target else 0
        folded[stops[index]] = false
        navigation.launch { scroll.animateScrollToItem(if (index == 0) 0 else headers[index]) }
    }
    LaunchedEffect(route, compact, ordering) { scroll.scrollToItem(0) }

    LaunchedEffect(appUpdateInfo?.latestVersion) {
        if (appUpdateInfo != null) {
            delay(10_000)
            onHideUpdate(null)
        }
    }

    var expansion by rememberSaveable(selectedList?.id, collapse) { mutableStateOf<Boolean?>(null) }
    val expanded = expansion ?: (!collapse || activeItems.isEmpty())
    val arrow by animateFloatAsState(if (expanded) 180f else 0f, label = "purchased")
    val total = visibleItems.size
    val done = purchasedItems.size
    val progress by animateFloatAsState(done.toFloat() / total.coerceAtLeast(1), label = "progress")
    if (diagnosticsDialogOpen) {
        DiagnosticsDialog(
            state = state,
            diagnosticsInfo = onDiagnosticsInfo(),
            onDismiss = { diagnosticsDialogOpen = false },
            onCheck = onCheckDiagnostics,
            onRetrySync = onRetrySync,
            onClearLocalCache = onClearLocalCache
        )
    }
    if (settingsDialogOpen) {
        SettingsScreen(
            compact = compact,
            collapse = collapse,
            onCompact = ::changeView,
            onCollapse = { collapse = it; preferences.edit().putBoolean("collapse", it).apply() },
            serverUrl = state.serverUrl,
            useTestServer = state.useTestServer,
            themeMode = state.themeMode,
            deviceColors = state.deviceColors,
            onDeviceColors = onDeviceColors,
            onDismiss = { settingsDialogOpen = false },
            onSaveThemeMode = onSaveThemeMode,
            onOpenDiagnostics = { diagnosticsDialogOpen = true },
            onChangeServer = {
                onChangeServer()
                settingsDialogOpen = false
            },
            onLogout = {
                onLogout()
                settingsDialogOpen = false
            }
        )
        return
    }

    Scaffold(
        bottomBar = {
            Surface(color = MaterialTheme.colorScheme.background) {
                Column(Modifier.fillMaxWidth().navigationBarsPadding().imePadding().padding(horizontal = 14.dp, vertical = 6.dp)) {
                    if (syncWarning) {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Text(listOfNotNull(if (state.isOffline) "Нет связи" else null,
                                if (state.pendingOperationCount > 0) "К отправке: ${state.pendingOperationCount}" else null
                            ).joinToString(" · "), Modifier.weight(1f), style = MaterialTheme.typography.labelLarge)
                            TextButton(onClick = onRetrySync, enabled = !state.isLoading) { Text("Повторить") }
                        }
                    }
                    if (state.canUndoDelete) DeletedItemUndoCard(onUndo = onUndoDeleteItem)
                    if (selectedList != null) {
                        drafts.SaveableStateProvider("$account|${selectedList.id}") {
                            var itemName by rememberSaveable { mutableStateOf("") }
                            var quantity by rememberSaveable { mutableStateOf("") }
                            if (adding) {
                                LaunchedEffect(Unit) { itemNameFocusRequester.requestFocus(); keyboardController?.show() }
                                ItemCreateCard(
                                    accent = accent,
                                    itemName = itemName,
                                    quantity = quantity,
                                    catalog = state.productCatalog,
                                    onItemName = { itemName = it },
                                    onQuantity = { quantity = it },
                                    onPickSuggestion = { itemName = it },
                                    onAdd = {
                                        val normalizedItemName = itemName.trim()
                                        if (normalizedItemName.isNotBlank()) {
                                            val (product, amount) = parseEntry(normalizedItemName, quantity)
                                            if (product.inputLength() > 180 || amount.inputLength() > 80) return@ItemCreateCard
                                            onCreateItem(product, amount, state.mergeDuplicateItems)
                                            itemName = ""
                                            quantity = ""
                                            itemNameFocusRequester.requestFocus()
                                            keyboardController?.show()
                                        }
                                    },
                                    focusRequester = itemNameFocusRequester,
                                    onClear = {
                                        itemName = ""
                                        itemNameFocusRequester.requestFocus()
                                        keyboardController?.show()
                                    }
                                )
                            }
                        }
                    }
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        IconButton({ listMenuOpen = true }, enabled = selectedList != null) {
                            Icon(Icons.Default.Settings, "Управление списком")
                        }
                        val advance = route && stops.size > 1 && !adding && scroll.canScrollForward
                        Button(onClick = {
                            when {
                                selectedList == null -> selectListDialogOpen = true
                                adding -> { keyboardController?.hide(); adding = false }
                                advance -> nextDepartment()
                                else -> adding = true
                            }
                        }, modifier = Modifier.weight(1f).heightIn(min = 52.dp), shape = RoundedCornerShape(18.dp),
                            colors = androidx.compose.material3.ButtonDefaults.buttonColors(
                                containerColor = accent, contentColor = if (accent.luminance() > 0.18f) Color.Black else Color.White)) {
                            Icon(when { adding -> Icons.Default.Check; advance -> Icons.Default.ChevronRight; else -> Icons.Default.Add }, null)
                            Text(when {
                                selectedList == null -> "Мои списки"
                                adding -> "Готово"
                                advance -> "Дальше"
                                else -> "Добавить товар"
                            }, Modifier.padding(start = 6.dp), fontWeight = FontWeight.Bold)
                        }
                        if (advance) IconButton({ adding = true }) { Icon(Icons.Default.Add, "Добавить товар") }
                        else IconButton({ frequentOpen = true; onLoadActivity() }, enabled = selectedList != null) {
                            Icon(Icons.Default.Star, "Часто покупаемые")
                        }
                    }
                }
            }
        }
    ) { innerPadding ->
        LazyColumn(state = scroll,
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .graphicsLayer {
                    alpha = entrance.value
                    translationY = (1f - entrance.value) * 10.dp.toPx()
                },
            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)
        ) {
            item {
                val ink = if (dark) Color(0xFFFAF9F5) else Color(0xFF201D14)
                Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(24.dp))
                    .background(if (dark) Color(0xFF262627) else Color(0xFFFFDA46))
                    .padding(start = 16.dp, end = 6.dp, top = 4.dp, bottom = 10.dp)) {
                    androidx.compose.runtime.CompositionLocalProvider(androidx.compose.material3.LocalContentColor provides ink) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Row(Modifier.weight(1f).heightIn(min = 48.dp).clickable { selectListDialogOpen = true },
                                verticalAlignment = Alignment.CenterVertically) {
                                Icon(badgeIcons[selectedList?.let { styles[it.id].icon } ?: 0], null, Modifier.size(22.dp), tint = ink)
                                Text("Мои списки", Modifier.padding(horizontal = 6.dp), color = ink, fontWeight = FontWeight.Bold)
                                Icon(Icons.Default.ExpandMore, null, Modifier.size(18.dp), tint = ink)
                            }
                            IconButton(onClick = onSync, enabled = !state.isLoading) { Icon(Icons.Default.Refresh, "Обновить") }
                            IconButton(onClick = { menuOpen = true }) { Icon(Icons.Default.MoreVert, "Меню") }
                        }
                        Row(Modifier.fillMaxWidth().clickable { selectListDialogOpen = true },
                            verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(selectedList?.name ?: "Покупки", maxLines = 2, overflow = TextOverflow.Ellipsis,
                                    style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.ExtraBold)
                                if (shopping || total > 0) Text(if (shopping) "В магазине · осталось ${activeItems.size}" else "Куплено $done из $total", Modifier.padding(top = 5.dp),
                                    style = MaterialTheme.typography.labelLarge, color = if (dark) accent else ink)
                            }
                            Box(Modifier.width(116.dp).height(88.dp)) {
                                Image(painterResource(R.drawable.food_bread), null, Modifier.align(Alignment.TopEnd).size(84.dp))
                                Image(painterResource(R.drawable.food_apple), null, Modifier.align(Alignment.BottomStart).size(64.dp))
                                Image(painterResource(R.drawable.food_cheese), null, Modifier.align(Alignment.BottomEnd).size(62.dp))
                            }
                        }
                    }
                    if (total > 0) LinearProgressIndicator(progress = { progress }, color = if (dark) accent else ink,
                        trackColor = ink.copy(alpha = 0.15f), modifier = Modifier.fillMaxWidth().padding(end = 10.dp, top = 6.dp)
                            .height(4.dp), drawStopIndicator = {})
                }
            }
            appUpdateInfo?.let { updateInfo ->
                item {
                    UpdateBanner(
                        updateInfo = updateInfo,
                        downloading = downloadingUpdate,
                        onDownload = { onDownloadUpdate(updateInfo) },
                        onDismiss = {
                            onHideUpdate(updateInfo)
                        }
                    )
                }
            }

            if (selectedList != null) {
                if (activeItems.isNotEmpty()) {
                    item {
                        if (ordering) TextButton(onClick = { ordering = false }) { Text("Готово") }
                        else Row(Modifier.fillMaxWidth().padding(vertical = 10.dp).clip(RoundedCornerShape(16.dp))
                            .background(MaterialTheme.colorScheme.surfaceContainer).padding(4.dp)) {
                            listOf("По отделам", "Все товары").forEachIndexed { index, label ->
                                val chosen = grouped == (index == 0)
                                Box(Modifier.weight(1f).clip(RoundedCornerShape(12.dp))
                                    .background(if (chosen) MaterialTheme.colorScheme.surface else Color.Transparent)
                                    .clickable(role = Role.Tab) { showGroups(index == 0) }.heightIn(min = 44.dp),
                                    contentAlignment = Alignment.Center) {
                                    Text(label, fontWeight = if (chosen) FontWeight.Bold else FontWeight.Normal)
                                }
                            }
                        }
                    }
                    (if (route) stops else listOf("")).forEach { title ->
                        val products = groups.getValue(title)
                        val tint = if (route) sectionColor(title, dark) else null
                        if (tint != null) {
                            val closed = folded[title] == true
                            item(key = "header:$title") {
                                val bottom = if (closed) 20.dp else 0.dp
                                Row(Modifier.fillMaxWidth().padding(bottom = if (closed) 10.dp else 0.dp)
                                    .clip(RoundedCornerShape(20.dp, 20.dp, bottom, bottom)).background(tint)
                                    .clickable { folded[title] = !closed }.heightIn(min = 48.dp).padding(horizontal = 16.dp),
                                    verticalAlignment = Alignment.CenterVertically) {
                                    Text(title, Modifier.weight(1f), fontWeight = FontWeight.Bold)
                                    Text(products.size.toString(), Modifier.padding(horizontal = 8.dp))
                                    Icon(if (closed) Icons.Default.ExpandMore else Icons.Default.ExpandLess,
                                        if (closed) "Развернуть" else "Свернуть")
                                }
                            }
                            if (closed) return@forEach
                        }
                        items(products, key = { it.id }) { item ->
                            ReorderableItem(reorder, key = item.id) { dragging ->
                                val last = item == products.last()
                                val gap = when {
                                    route && last -> 10.dp
                                    !route && !compact && !ordering -> 8.dp
                                    else -> 0.dp
                                }
                                ShoppingItemRow(modifier = Modifier.padding(bottom = gap),
                                    departmentColor = tint, compact = compact || ordering, accent = accent,
                                    item = item, first = item == products.first(), last = item == products.last(),
                                    handle = if (!route && products.size > 1) Modifier.longPressDraggableHandle() else null,
                                    move = if (ordering) { step ->
                                        products.getOrNull(products.indexOf(item) + step)?.let { onMove(selectedList.id, item.id, it.id) }
                                    } else null,
                                    dragging = dragging, onToggleItem = onToggleItem, onDeleteItem = onDeleteItem,
                                    onEditItem = { editingItem = it })
                            }
                        }
                    }
                }

                if (shopping && activeItems.isEmpty() && purchasedItems.isNotEmpty()) {
                    item { TextButton(onClick = { shopping = false; expansion = true }) { Text("Всё куплено · показать покупки") } }
                }
                if (!shopping && purchasedItems.isNotEmpty()) {
                    item {
                        Row(Modifier.fillMaxWidth().clickable { expansion = !expanded },
                            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                            ProductHeading("Куплено", done, MaterialTheme.colorScheme.onSurfaceVariant)
                            Icon(Icons.Default.ExpandMore, if (expanded) "Свернуть" else "Развернуть",
                                modifier = Modifier.graphicsLayer { rotationZ = arrow }, tint = accent)
                        }
                    }
                    if (expanded) items(purchasedItems, key = { it.id }) { item ->
                        ShoppingItemRow(modifier = Modifier.animateItem().padding(bottom = if (compact) 0.dp else 9.dp), compact = compact, accent = accent,
                            item = item, first = item == purchasedItems.first(), last = item == purchasedItems.last(),
                            onToggleItem = onToggleItem,
                            onDeleteItem = onDeleteItem,
                            onEditItem = { editingItem = it }
                        )
                    }
                }

                if (selectedList.items.isEmpty()) {
                    item { EmptyStateCard("Список пуст", "Добавьте первый товар") }
                }

                if (!syncWarning && state.lastSuccessfulSync != null) {
                    item {
                        SyncStatusCard(
                            isOffline = state.isOffline,
                            pendingOperationCount = state.pendingOperationCount,
                            lastSuccessfulSync = state.lastSuccessfulSync
                        )
                    }
                }
            } else {
                item {
                    ElevatedCard {
                        Column(modifier = Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("У вас пока нет списков", style = MaterialTheme.typography.titleMedium)
                            Button(onClick = { createListDialogOpen = true }) { Text("Создать список") }
                        }
                    }
                }
            }

            state.message?.takeUnless { syncWarning && it in listOf("Нет связи с сервером", "Сервер временно недоступен") }?.let {
                item {
                    Text(it, color = MaterialTheme.colorScheme.primary)
                }
            }
        }
    }

    ListDropdownMenu(
        expanded = listMenuOpen,
        manual = state.manualOrder.isNotEmpty(),
        onResetOrder = { listMenuOpen = false; onResetOrder() },
        grouped = grouped,
        onGroup = {
            showGroups(!grouped)
            listMenuOpen = false
        },
        onOrder = if (activeItems.size > 1) ({
            ordering = true
            listMenuOpen = false
        }) else null,
        cleaning = cleaning, onCleaning = { cleaning = !cleaning },
        onDismiss = { listMenuOpen = false },
        enabled = selectedList != null,
        mergeDuplicateItems = state.mergeDuplicateItems,
        onMergeDuplicateItems = onMergeDuplicateItems,
        onMembers = {
            listMenuOpen = false
            onLoadMembers()
            membersDialogOpen = true
        },
        onActivity = {
            listMenuOpen = false
            onLoadActivity()
            activityDialogOpen = true
        },
        onClearActivity = {
            listMenuOpen = false
            clearActivityDialogOpen = true
        },
        onClear = {
            listMenuOpen = false
            clearDialogOpen = true
        },
        onClearPurchased = {
            listMenuOpen = false
            clearPurchasedDialogOpen = true
        },
        onRestorePurchased = {
            listMenuOpen = false
            onRestorePurchased()
        },
        onShareByEmail = {
            listMenuOpen = false
            shareDialogOpen = true
        },
        onInvite = {
            listMenuOpen = false
            onCreateInviteLink()
            inviteDialogOpen = true
        }
    )
    if (importing) {
        val entries = remember(pasted) { parseBatch(pasted) }
        val valid = entries.size in 1..50 && entries.all { (name, amount) ->
            name.inputLength() in 1..180 && amount.inputLength() <= 80
        }
        AlertDialog(
            onDismissRequest = { importing = false },
            title = { Text("Добавить списком") },
            text = {
                Column(Modifier.verticalScroll(rememberScrollState())) {
                    OutlinedTextField(pasted, { pasted = it }, minLines = 3, maxLines = 6,
                        placeholder = { Text("Молоко 2 л\nСыр 300 г\nХлеб") },
                        label = { Text("По одному товару на строку") },
                        shape = RoundedCornerShape(16.dp))
                    if (entries.isNotEmpty() && !valid) {
                        Text(if (entries.size > 50) "За раз можно добавить до 50 товаров" else "Слишком длинное название или количество",
                            color = MaterialTheme.colorScheme.error)
                    }
                    if (valid) entries.forEach { (name, amount) ->
                        Row(Modifier.fillMaxWidth().padding(top = 8.dp)) {
                            Text(name, Modifier.weight(1f))
                            Text(amount, color = MaterialTheme.colorScheme.primary)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(enabled = valid, onClick = {
                    entries.forEach { (name, amount) -> onCreateItem(name, amount, state.mergeDuplicateItems) }
                    pasted = ""
                    importing = false
                }) { Text(if (valid) "Добавить: ${entries.size}" else "Добавить") }
            },
            dismissButton = { TextButton(onClick = { importing = false; pasted = "" }) { Text("Отмена") } }
        )
    }
    ActionSheet(menuOpen, { menuOpen = false }, "Меню") {
        if (selectedList != null) {
            MenuAction(Icons.Default.ShoppingCart, if (shopping) "Выйти из режима магазина" else "Режим магазина") {
                menuOpen = false
                shopping = !shopping
            }
            MenuAction(Icons.Default.Add, "Добавить списком") {
                menuOpen = false
                importing = true
            }
        }
        MenuAction(Icons.Default.Storefront, "Справочник товаров") {
            menuOpen = false
            catalogDialogOpen = true
        }
        MenuAction(Icons.Default.Settings, "Настройки") {
            menuOpen = false
            settingsDialogOpen = true
        }
        MenuAction(Icons.Default.Info, "О приложении") {
            menuOpen = false
            aboutDialogOpen = true
        }
    }

    if (createListDialogOpen) {
        CreateListDialog(
            onDismiss = { createListDialogOpen = false },
            onCreate = {
                onCreateList(it)
                createListDialogOpen = false
            }
        )
    }

    if (selectListDialogOpen) {
        SelectListDialog(
            lists = state.lists,
            selectedListId = state.selectedListId,
            userId = userId,
            styles = styles,
            defaultListId = state.defaultListId,
            onDismiss = { selectListDialogOpen = false },
            onCreate = { selectListDialogOpen = false; createListDialogOpen = true },
            onRename = { selectListDialogOpen = false; renameId = it },
            onDelete = { selectListDialogOpen = false; deleteId = it },
            onCopy = { selectListDialogOpen = false; onCopyList(it) },
            onSelect = {
                onSelectList(it)
                selectListDialogOpen = false
            },
            onSetDefault = onSetDefaultList
        )
    }

    if (shareDialogOpen && selectedList != null) {
        ShareDialog(
            onDismiss = { shareDialogOpen = false },
            onShare = {
                onShareList(it)
                shareDialogOpen = false
            }
        )
    }

    if (membersDialogOpen) {
        MembersDialog(
            members = state.selectedMembers,
            onDismiss = { membersDialogOpen = false }
        )
    }

    if (frequentOpen && selectedList != null) {
        ActionSheet(true, { frequentOpen = false }, "Часто покупаемые") {
            val products = remember(state.selectedActivity, selectedList.id) {
                frequentProducts(state.selectedActivity, selectedList.id)
            }
            when {
                state.historyLoading -> CircularProgressIndicator()
                state.historyError != null -> TextButton(onClick = onLoadActivity) { Text("Не удалось загрузить. Повторить") }
                products.isEmpty() -> Text("В истории этого списка пока нет покупок.", Modifier.padding(16.dp))
                else -> products.forEach { product ->
                    val present = activeItems.any { it.name.trim().equals(product.name, ignoreCase = true) }
                    DropdownMenuItem(
                        text = {
                            Column {
                                Text(product.name)
                                Text(if (present) "Уже в списке" else "Куплено: ${product.count}",
                                    style = MaterialTheme.typography.labelMedium)
                            }
                        },
                        trailingIcon = { Icon(if (present) Icons.Default.Check else Icons.Default.Add, null) },
                        enabled = !present,
                        onClick = {
                            val purchased = purchasedItems.firstOrNull { it.name.trim().equals(product.name, true) }
                            if (purchased != null) onToggleItem(purchased.id, false)
                            else onCreateItem(product.name, "", state.mergeDuplicateItems)
                        }
                    )
                }
            }
        }
    }

    if (activityDialogOpen) {
        ActivityDialog(
            events = state.selectedActivity,
            loading = state.historyLoading,
            failed = state.historyError != null,
            onRetry = onLoadActivity,
            onDismiss = { activityDialogOpen = false }
        )
    }

    state.lists.firstOrNull { it.id == renameId }?.let { target ->
        RenameListDialog(
            currentName = target.name,
            onDismiss = { renameId = null },
            onSave = {
                onRenameList(target.id, it)
                renameId = null
            }
        )
    }

    state.lists.firstOrNull { it.id == deleteId }?.let { target ->
        ConfirmDeleteDialog(
            listName = target.name,
            owner = target.owner_id == userId,
            onDismiss = { deleteId = null },
            onDelete = {
                onDeleteList(target.id)
                deleteId = null
            }
        )
    }

    if (clearDialogOpen && selectedList != null) {
        ConfirmClearDialog(
            listName = selectedList.name,
            onDismiss = { clearDialogOpen = false },
            onClear = {
                onClearList()
                clearDialogOpen = false
            }
        )
    }

    if (clearPurchasedDialogOpen && selectedList != null) {
        ConfirmClearPurchasedDialog(
            listName = selectedList.name,
            onDismiss = { clearPurchasedDialogOpen = false },
            onClear = {
                onClearPurchased()
                clearPurchasedDialogOpen = false
            }
        )
    }

    if (clearActivityDialogOpen && selectedList != null) {
        ConfirmClearActivityDialog(
            listName = selectedList.name,
            onDismiss = { clearActivityDialogOpen = false },
            onClear = {
                onClearActivity()
                clearActivityDialogOpen = false
            }
        )
    }

    editingItem?.let { item ->
        EditItemDialog(
            itemName = item.name,
            initialDepartment = if (grouped) department(item.name) else null,
            quantity = item.quantity,
            onDismiss = { editingItem = null },
            onDelete = { editingItem = null; onDeleteItem(item.id) },
            onSave = { name, nextQuantity, section ->
                if (section != null && section != department(name)) {
                    val key = departmentKey(name)
                    overrides[key] = section
                    preferences.edit().putString(key, section).apply()
                }
                if (name != item.name || nextQuantity != item.quantity) onUpdateItem(item.id, name, nextQuantity)
                editingItem = null
            }
        )
    }

    if (inviteDialogOpen) {
        InviteLinkDialog(
            inviteUrl = state.inviteUrl,
            onDismiss = {
                inviteDialogOpen = false
                onClearInviteUrl()
            }
        )
    }




    if (state.conflicts.isNotEmpty()) {
        SyncConflictDialog(
            conflicts = state.conflicts,
            onKeepServer = onKeepServerConflict,
            onSendLocal = onSendLocalConflict
        )
    }

    if (aboutDialogOpen) {
        AboutDialog(
            updateRepository = updateRepository,
            downloading = downloadingUpdate,
            onDownload = onDownloadUpdate,
            onDismiss = { aboutDialogOpen = false }
        )
    }

    if (catalogDialogOpen) {
        CatalogDialog(
            catalog = state.productCatalog,
            onDismiss = { catalogDialogOpen = false },
            onAdd = onAddCatalogProduct,
            onRemove = onRemoveCatalogProduct
        )
    }
}

@Composable
private fun UpdateBanner(
    updateInfo: AppUpdateInfo,
    downloading: Boolean,
    onDownload: () -> Unit,
    onDismiss: () -> Unit
) {
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)) {
        Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp, top = 4.dp, bottom = 8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "Новая версия ${updateInfo.latestVersion}",
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f)
                )
                IconButton(onClick = onDismiss) {
                    Icon(Icons.Default.Close, "Скрыть уведомление об обновлении")
                }
            }
            if (downloading) {
                Row(Modifier.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                    Text("Скачиваем…", style = MaterialTheme.typography.bodyMedium)
                }
            } else {
                Button(onClick = onDownload) { Text("Скачать") }
            }
        }
    }
}

@Composable
private fun GroceryBag(modifier: Modifier = Modifier.size(94.dp)) {
    Image(painterResource(R.drawable.grocery_bag), contentDescription = null, modifier = modifier)
}

@Composable
private fun MenuAction(icon: ImageVector, label: String, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().clip(MaterialTheme.shapes.large)
        .clickable(role = Role.Button, onClick = onClick).padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, Modifier.background(MaterialTheme.colorScheme.primaryContainer, CircleShape)
            .padding(11.dp).size(22.dp), tint = MaterialTheme.colorScheme.onPrimaryContainer)
        Text(label, Modifier.weight(1f).padding(horizontal = 14.dp), style = MaterialTheme.typography.titleMedium)
        Icon(Icons.Default.ChevronRight, null, tint = MaterialTheme.colorScheme.outline)
    }
}


@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ActionSheet(open: Boolean, dismiss: () -> Unit, title: String, content: @Composable ColumnScope.() -> Unit) {
    if (!open) return
    ModalBottomSheet(onDismissRequest = dismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
        Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 8.dp)) {
            Text(title, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, modifier = Modifier.padding(start = 16.dp, bottom = 12.dp))
            content()
        }
    }
}

@Composable
private fun ProductHeading(title: String, count: Int, tint: Color) {
    Row(Modifier.padding(start = 4.dp, top = 18.dp, bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        Text(count.toString(), color = tint, style = MaterialTheme.typography.labelLarge,
            modifier = Modifier.background(tint.copy(alpha = 0.12f), CircleShape).padding(horizontal = 9.dp, vertical = 2.dp))
    }
}

@Composable
private fun ListSectionHeader(title: String, color: Color = MaterialTheme.colorScheme.primary) {
    Text(
        text = title,
        style = MaterialTheme.typography.labelLarge,
        color = color,
        modifier = Modifier.padding(start = 4.dp, top = 8.dp, bottom = 2.dp)
    )
}

@Composable
private fun SyncConflictDialog(
    conflicts: List<SyncConflict>,
    onKeepServer: (String) -> Unit,
    onSendLocal: (String) -> Unit
) {
    val conflict = conflicts.first()
    AlertDialog(
        onDismissRequest = {},
        title = { Text(if (conflict.canSendLocal) "Конфликт изменений" else "Изменение не отправлено") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (conflict.canSendLocal) Text("Этот товар изменён на двух телефонах.")
                DiagnosticsLine("Позиция", conflict.itemName)
                DiagnosticsLine("На этом телефоне", conflict.localDescription)
                DiagnosticsLine("На сервере", conflict.serverDescription)
                if (conflicts.size > 1) {
                    Text("Осталось конфликтов: ${conflicts.size}", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        },
        confirmButton = {
            if (conflict.canSendLocal) {
                Button(onClick = { onSendLocal(conflict.clientOperationId) }) { Text("Отправить моё") }
            } else {
                Button(onClick = { onKeepServer(conflict.clientOperationId) }) { Text("Убрать из очереди") }
            }
        },
        dismissButton = {
            if (conflict.canSendLocal) {
                TextButton(onClick = { onKeepServer(conflict.clientOperationId) }) { Text("Оставить сервер") }
            }
        }
    )
}

@Composable
private fun EmptyStateCard(title: String, subtitle: String) {
    Column(Modifier.fillMaxWidth().padding(vertical = 48.dp), horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Icon(Icons.Default.ShoppingCart, null, tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.background(MaterialTheme.colorScheme.surfaceContainer, CircleShape).padding(18.dp).size(32.dp))
        Text(title, style = MaterialTheme.typography.titleLarge)
        Text(subtitle, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun DeletedItemUndoCard(onUndo: () -> Unit) {
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp)
        ) {
            Text(
                "Товар удалён",
                color = MaterialTheme.colorScheme.onSecondaryContainer,
                modifier = Modifier.weight(1f)
            )
            TextButton(onClick = onUndo) {
                Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = null)
                Text("Отменить", modifier = Modifier.padding(start = 6.dp))
            }
        }
    }
}

@Composable
private fun SyncStatusCard(
    isOffline: Boolean,
    pendingOperationCount: Int,
    lastSuccessfulSync: String?
) {
    val label = when {
        pendingOperationCount > 0 -> "В очереди: $pendingOperationCount"
        isOffline -> "Нет связи"
        else -> "Синхронизировано"
    }
    Row(Modifier.fillMaxWidth().padding(vertical = 12.dp),
        horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
        Icon(if (isOffline || pendingOperationCount > 0) Icons.Default.Refresh else Icons.Default.CheckCircle,
            null, Modifier.size(16.dp), tint = if (isOffline) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.tertiary)
        Text(label + (lastSuccessfulSync?.let { " · " + formatDateTime(it).substringAfterLast(" ") } ?: ""),
            Modifier.padding(start = 6.dp), style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

private val departmentTints = mapOf(
    "Овощи и фрукты" to (Color(0xFFD7F3DF) to Color(0xFF203C32)),
    "Молочное и яйца" to (Color(0xFFE3E1FF) to Color(0xFF37334F)),
    "Мясо и рыба" to (Color(0xFFFFDFE5) to Color(0xFF4A3038)),
    "Бакалея и хлеб" to (Color(0xFFFFE4CD) to Color(0xFF493528)),
    "Напитки" to (Color(0xFFD7EBFF) to Color(0xFF263B50)),
    "Для дома" to (Color(0xFFFFF1BE) to Color(0xFF403C25))
)

private fun sectionColor(title: String, dark: Boolean): Color {
    val colors = departmentTints[title]
    return if (dark) colors?.second ?: Color(0xFF303033) else colors?.first ?: Color(0xFFE9E7EF)
}

@Composable
private fun ShoppingItemRow(
    modifier: Modifier,
    item: com.shoppinglist.mobile.data.ShoppingItemDto,
    first: Boolean,
    last: Boolean,
    compact: Boolean,
    accent: Color,
    departmentColor: Color? = null,
    handle: Modifier? = null,
    dragging: Boolean = false,
    move: ((Int) -> Unit)? = null,
    onToggleItem: (Int, Boolean) -> Unit,
    onDeleteItem: (Int) -> Unit,
    onEditItem: (com.shoppinglist.mobile.data.ShoppingItemDto) -> Unit
) {
    val swipe = rememberSwipeToDismissBoxState(
        positionalThreshold = { it * 0.4f },
        confirmValueChange = { value ->
            if (value == SwipeToDismissBoxValue.EndToStart) onDeleteItem(item.id)
            // The queue owns deletion and undo. Never persist a dismissed row.
            false
        }
    )
    val tint by animateColorAsState(
        if (item.is_checked) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.outline,
        label = "check"
    )
    val top = if (first) 22.dp else 0.dp
    val bottom = if (last) 22.dp else 0.dp
    val shape = if (departmentColor != null) RoundedCornerShape(0.dp, 0.dp, bottom, bottom)
        else if (!compact) RoundedCornerShape(18.dp) else RoundedCornerShape(top, top, bottom, bottom)
    SwipeToDismissBox(state = swipe, modifier = modifier.clip(shape), enableDismissFromStartToEnd = false,
        backgroundContent = {
            Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.errorContainer).padding(end = 16.dp),
                contentAlignment = Alignment.CenterEnd) {
                Icon(Icons.Default.Delete, null, tint = MaterialTheme.colorScheme.onErrorContainer)
            }
        }) {
        Column(Modifier.fillMaxWidth().then(handle ?: Modifier).background(departmentColor ?: MaterialTheme.colorScheme.surface)
            .background(if (dragging) accent.copy(alpha = 0.16f) else Color.Transparent)) {
            if (departmentColor != null) {
                HorizontalDivider(Modifier.padding(horizontal = 14.dp), color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.1f))
                Row(Modifier.fillMaxWidth().heightIn(min = if (compact) 50.dp else 64.dp).padding(start = 14.dp, end = 4.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Row(Modifier.weight(1f).clickable(onClickLabel = "Изменить товар") { onEditItem(item) }
                        .heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
                        val art = productArt(item.name)
                        val size = if (compact) 30.dp else 40.dp
                        if (art != null) Image(painterResource(art), null, Modifier.size(size))
                        else Icon(Icons.Default.Storefront, null, Modifier.size(size).padding(4.dp))
                        Text(item.name, Modifier.weight(1f).padding(horizontal = 10.dp, vertical = 6.dp),
                            style = if (compact) MaterialTheme.typography.titleMedium else MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.SemiBold)
                        if (item.quantity.isNotBlank()) Text(item.quantity, Modifier.widthIn(max = 80.dp),
                            style = MaterialTheme.typography.bodyMedium)
                    }
                    Box(Modifier.size(48.dp).toggleable(false, role = Role.Checkbox,
                        onValueChange = { onToggleItem(item.id, true) }).semantics { contentDescription = item.name },
                        contentAlignment = Alignment.Center) {
                        Icon(Icons.Default.RadioButtonUnchecked, null, Modifier.size(if (compact) 24.dp else 30.dp))
                    }
                }
            } else if (!compact) {
                Row(Modifier.fillMaxWidth().heightIn(min = 84.dp).padding(horizontal = 12.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f).clickable(onClickLabel = "Изменить товар") { onEditItem(item) }
                        .padding(horizontal = 6.dp, vertical = 14.dp)) {
                        Text(item.name, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold,
                            textDecoration = if (item.is_checked) TextDecoration.LineThrough else null)
                        if (item.quantity.isNotBlank()) Text(item.quantity, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Box(Modifier.size(60.dp).toggleable(item.is_checked, role = Role.Checkbox,
                        onValueChange = { onToggleItem(item.id, it) }).semantics { contentDescription = item.name },
                        contentAlignment = Alignment.Center) {
                        Icon(if (item.is_checked) Icons.Default.CheckCircle else Icons.Default.RadioButtonUnchecked,
                            null, Modifier.size(36.dp), tint = accent)
                    }
                }
            } else Row(Modifier.padding(start = 4.dp, end = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                if (move != null) {
                    Icon(Icons.Default.DragIndicator, "Перетащить", Modifier.size(48.dp).padding(12.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant)
                } else Box(Modifier.size(48.dp).toggleable(value = item.is_checked, role = Role.Checkbox,
                    onValueChange = { onToggleItem(item.id, it) }).semantics { contentDescription = item.name },
                    contentAlignment = Alignment.Center) {
                    Icon(if (item.is_checked) Icons.Default.CheckCircle else Icons.Default.RadioButtonUnchecked,
                        null, Modifier.size(24.dp), tint = tint)
                }
                Row(Modifier.weight(1f).clickable(onClickLabel = "Изменить товар") { onEditItem(item) }.padding(vertical = 6.dp, horizontal = 2.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    Text(item.name, modifier = Modifier.weight(1f), style = MaterialTheme.typography.titleMedium,
                        color = if (item.is_checked) MaterialTheme.colorScheme.onSurface.copy(alpha = 0.65f) else MaterialTheme.colorScheme.onSurface,
                        textDecoration = if (item.is_checked) TextDecoration.LineThrough else TextDecoration.None)
                    if (move == null && item.quantity.isNotBlank()) {
                        Text(item.quantity, modifier = Modifier.padding(start = 8.dp)
                            .widthIn(max = (LocalConfiguration.current.screenWidthDp * 0.34f).dp)
                            .background(if (item.is_checked) MaterialTheme.colorScheme.surfaceContainer else accent.copy(alpha = 0.11f), RoundedCornerShape(12.dp))
                            .padding(horizontal = 8.dp, vertical = 4.dp),
                            style = MaterialTheme.typography.labelLarge, color = if (item.is_checked) MaterialTheme.colorScheme.onSurfaceVariant else accent)
                    }
                }
                if (move != null) {
                    IconButton(enabled = !first, onClick = { move(-1) }) { Icon(Icons.Default.ExpandLess, "Выше") }
                    IconButton(enabled = !last, onClick = { move(1) }) { Icon(Icons.Default.ExpandMore, "Ниже") }
                }
            }
            if (departmentColor == null && compact && !last) HorizontalDivider(Modifier.padding(start = 54.dp, end = 16.dp),
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.42f))
        }
    }
}

@Composable
private fun ItemCreateCard(
    accent: Color,

    itemName: String,
    quantity: String,
    catalog: List<String>,
    onItemName: (String) -> Unit,
    onQuantity: (String) -> Unit,
    onPickSuggestion: (String) -> Unit,
    onAdd: () -> Unit,
    focusRequester: FocusRequester,
    onClear: () -> Unit
) {
    val (product, amount) = remember(itemName, quantity) { parseEntry(itemName, quantity) }
    val tooLong = product.inputLength() > 180 || amount.inputLength() > 80
    val suggestions = remember(itemName, catalog) {
        val query = itemName.trim()
        if (query.length < 2) {
            emptyList()
        } else {
            catalog
                .filter { it.contains(query, ignoreCase = true) && !it.equals(query, ignoreCase = true) }
                .take(5)
        }
    }

    val fieldColors = TextFieldDefaults.colors(
        focusedIndicatorColor = Color.Transparent, unfocusedIndicatorColor = Color.Transparent,
        focusedContainerColor = Color.Transparent,
        unfocusedContainerColor = Color.Transparent, cursorColor = accent
    )
    val narrow = LocalConfiguration.current.screenWidthDp / LocalDensity.current.fontScale < 360
    val clearIcon: (@Composable () -> Unit)? = when {
        itemName.isEmpty() || narrow -> null
        else -> ({ IconButton(onClick = onClear) { Icon(Icons.Default.Close, "Очистить поле") } })
    }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surfaceContainer, RoundedCornerShape(22.dp))
            .padding(end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            TextField(
                itemName,
                onItemName,
                shape = RoundedCornerShape(16.dp), colors = fieldColors,
                placeholder = { Text("Товар", maxLines = 1) },
                modifier = Modifier
                    .weight(1f)
                    .focusRequester(focusRequester),
                singleLine = true,
                trailingIcon = clearIcon,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { onAdd() })
            )
            VerticalDivider(Modifier.height(24.dp), color = MaterialTheme.colorScheme.outlineVariant)
            TextField(
                shape = RoundedCornerShape(16.dp), colors = fieldColors,
                value = quantity,
                onValueChange = onQuantity,
                placeholder = { Text(if (narrow) "Кол." else "Кол-во", maxLines = 1) },
                modifier = Modifier
                    .width(if (narrow) 86.dp else 98.dp).semantics { contentDescription = "Количество" },
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { onAdd() })
            )
            val ink = if (accent.luminance() > 0.45f) Color(0xFF211C29) else Color.White
            FilledIconButton(onClick = onAdd, enabled = product.isNotBlank() && !tooLong, modifier = Modifier.size(48.dp),
                colors = IconButtonDefaults.filledIconButtonColors(containerColor = accent, contentColor = ink,
                    disabledContainerColor = accent.copy(alpha = 0.18f), disabledContentColor = accent)) {
                Icon(Icons.Default.Add, contentDescription = "Добавить товар")
            }
        }
        if (tooLong) {
            Text(if (product.inputLength() > 180) "Название: не более 180 символов" else "Количество: не более 80 символов",
                color = MaterialTheme.colorScheme.error)
        } else if (suggestions.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text("Подсказки", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                    items(suggestions) { suggestion ->
                        AssistChip(onClick = { onPickSuggestion(suggestion) }, label = { Text(suggestion) })
                    }
                }
            }
        }
    }
}

@Composable
private fun ListDropdownMenu(
    expanded: Boolean,
    enabled: Boolean,
    onDismiss: () -> Unit,
    mergeDuplicateItems: Boolean,
    onMergeDuplicateItems: (Boolean) -> Unit,
    onMembers: () -> Unit,
    onActivity: () -> Unit,
    manual: Boolean,
    onResetOrder: () -> Unit,
    grouped: Boolean,
    onGroup: () -> Unit,
    onOrder: (() -> Unit)?,
    cleaning: Boolean,
    onCleaning: () -> Unit,
    onClearActivity: () -> Unit,
    onClear: () -> Unit,
    onClearPurchased: () -> Unit,
    onRestorePurchased: () -> Unit,
    onShareByEmail: () -> Unit,
    onInvite: () -> Unit
) {
    ActionSheet(expanded, onDismiss, "Управление") {
        ListSectionHeader("Товары")
        DropdownMenuItem(text = { Text("По отделам") }, onClick = onGroup,
            leadingIcon = { Checkbox(checked = grouped, onCheckedChange = null) })
        if (onOrder != null) DropdownMenuItem(text = { Text("Порядок товаров") },
            leadingIcon = { Icon(Icons.Default.ExpandLess, null) }, onClick = onOrder)
        if (manual) DropdownMenuItem(text = { Text("Сбросить порядок товаров") },
            leadingIcon = { Icon(Icons.Default.Refresh, null) }, onClick = onResetOrder)
        DropdownMenuItem(
            text = { Text("Объединять одинаковые товары") },
            leadingIcon = {
                Checkbox(
                    checked = mergeDuplicateItems,
                    onCheckedChange = null
                )
            },
            enabled = enabled,
            onClick = { onMergeDuplicateItems(!mergeDuplicateItems) }
        )
        DropdownMenuItem(
            text = { Text("Вернуть купленные") },
            leadingIcon = { Icon(Icons.AutoMirrored.Filled.Undo, contentDescription = null) },
            enabled = enabled,
            onClick = onRestorePurchased
        )

        HorizontalDivider()
        ListSectionHeader("Совместный доступ")
        DropdownMenuItem(
            text = { Text("Участники") },
            leadingIcon = { Icon(Icons.Default.People, contentDescription = null) },
            enabled = enabled,
            onClick = onMembers
        )
        DropdownMenuItem(
            text = { Text("Открыть по email") },
            leadingIcon = { Icon(Icons.Default.Share, contentDescription = null) },
            enabled = enabled,
            onClick = onShareByEmail
        )
        DropdownMenuItem(
            text = { Text("Ссылка-приглашение") },
            leadingIcon = { Icon(Icons.Default.Link, contentDescription = null) },
            enabled = enabled,
            onClick = onInvite
        )
        HorizontalDivider()
        ListSectionHeader("История")
        DropdownMenuItem(
            text = { Text("История покупок") },
            leadingIcon = { Icon(Icons.Default.History, contentDescription = null) },
            enabled = enabled,
            onClick = onActivity
        )
        HorizontalDivider()
        DropdownMenuItem(text = { Text("Очистка", color = MaterialTheme.colorScheme.error) },
            trailingIcon = { Icon(if (cleaning) Icons.Default.ExpandLess else Icons.Default.ExpandMore, null) },
            onClick = onCleaning)
        if (cleaning) {
            DropdownMenuItem(
                text = { Text("Очистить купленные", color = MaterialTheme.colorScheme.error) },
                leadingIcon = { Icon(Icons.Default.CheckCircle, null, tint = MaterialTheme.colorScheme.error) },
                enabled = enabled,
                onClick = onClearPurchased
            )
            DropdownMenuItem(
                text = { Text("Очистить все товары", color = MaterialTheme.colorScheme.error) },
                leadingIcon = { Icon(Icons.Default.CleaningServices, null, tint = MaterialTheme.colorScheme.error) },
                enabled = enabled,
                onClick = onClear
            )
            DropdownMenuItem(
                text = { Text("Очистить историю", color = MaterialTheme.colorScheme.error) },
                leadingIcon = { Icon(Icons.Default.Delete, null, tint = MaterialTheme.colorScheme.error) },
                enabled = enabled,
                onClick = onClearActivity
            )
        }
    }
}

@Composable
private fun CreateListDialog(onDismiss: () -> Unit, onCreate: (String) -> Unit) {
    var name by remember { mutableStateOf("") }
    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(Unit) {
        focusRequester.requestFocus()
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Новый список") },
        text = {
            OutlinedTextField(
                name,
                { name = it },
                label = { Text("Название списка") },
                isError = name.inputLength() > 120,
                supportingText = if (name.inputLength() > 120) ({ Text("Не более 120 символов") }) else null,
                modifier = Modifier
                    .fillMaxWidth()
                    .focusRequester(focusRequester),
                singleLine = true,
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = {
                    val normalizedName = name.trim()
                    if (normalizedName.inputLength() in 1..120) onCreate(normalizedName)
                })
            )
        },
        confirmButton = {
            Button(onClick = { onCreate(name.trim()) }, enabled = name.inputLength() in 1..120) {
                Text("Создать")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Отмена") }
        }
    )
}

private val badgeIcons = listOf(Icons.Default.ShoppingCart, Icons.Default.Home, Icons.Default.DirectionsCar,
    Icons.Default.Favorite, Icons.Default.LocalCafe, Icons.Default.Storefront)
private val badgeNames = listOf("Покупки", "Дом", "Поездка", "Избранное", "Кафе", "Магазин")
private val strongColors = listOf(Color(0xFF6851AC), Color(0xFF006D5B), Color(0xFF945200),
    Color(0xFFAB3559), Color(0xFF14649A), Color(0xFF456C1D))
private val badgeColors = listOf(Color(0xFFD9CCFF), Color(0xFFA0EAD8), Color(0xFFFFDAA2),
    Color(0xFFFFC5D3), Color(0xFFB5DFFF), Color(0xFFD1EEA6))
private val colorNames = listOf("Сиреневый", "Мятный", "Персиковый", "Розовый", "Голубой", "Зелёный")
private data class ListStyle(val icon: Int, val color: Int)

private class ListStyles(context: android.content.Context, private val account: String) {
    private val prefs = context.getSharedPreferences("list_styles", android.content.Context.MODE_PRIVATE)
    private val changed = androidx.compose.runtime.mutableStateMapOf<Int, ListStyle>()

    operator fun get(id: Int): ListStyle = changed[id] ?: ListStyle(
        prefs.getInt("$account|$id|icon", 0), prefs.getInt("$account|$id|color", 0))

    operator fun set(id: Int, style: ListStyle) {
        changed[id] = style
        prefs.edit().putInt("$account|$id|icon", style.icon).putInt("$account|$id|color", style.color).apply()
    }
}

@Composable
private fun ListBadge(style: ListStyle) {
    Box(Modifier.padding(start = 4.dp, end = 12.dp).size(46.dp).background(badgeColors[style.color], MaterialTheme.shapes.large),
        contentAlignment = Alignment.Center) {
        Icon(badgeIcons[style.icon], null, tint = Color(0xFF282335))
    }
}

@Composable
private fun StylePicker(style: ListStyle, onChange: (ListStyle) -> Unit) {
    LazyRow {
        items(badgeIcons.size) { i ->
            IconButton(onClick = { onChange(style.copy(icon = i)) },
                modifier = Modifier.background(if (i == style.icon) MaterialTheme.colorScheme.primaryContainer else Color.Transparent, CircleShape)) {
                Icon(badgeIcons[i], badgeNames[i])
            }
        }
    }
    LazyRow {
        items(badgeColors.size) { i ->
            IconButton(onClick = { onChange(style.copy(color = i)) },
                modifier = Modifier.semantics { contentDescription = colorNames[i] }) {
                Box(Modifier.size(32.dp).background(badgeColors[i], CircleShape), contentAlignment = Alignment.Center) {
                    if (i == style.color) Icon(Icons.Default.Check, null, tint = Color.Black)
                }
            }
        }
    }
}

@Composable
private fun SelectListDialog(
    lists: List<com.shoppinglist.mobile.data.ShoppingListDto>,
    selectedListId: Int?,
    defaultListId: Int?,
    userId: Int?,
    styles: ListStyles,
    onDismiss: () -> Unit,
    onCreate: () -> Unit,
    onRename: (Int) -> Unit,
    onCopy: (Int) -> Unit,
    onDelete: (Int) -> Unit,
    onSelect: (Int) -> Unit,
    onSetDefault: (Int) -> Unit
) {
    var query by remember { mutableStateOf("") }
    val filteredLists = remember(lists, query) {
        val normalizedQuery = query.trim()
        if (normalizedQuery.isBlank()) {
            lists
        } else {
            lists.filter { it.name.contains(normalizedQuery, ignoreCase = true) }
        }
    }
    var managing by remember(query) { mutableStateOf<Int?>(null) }
    ActionSheet(true, onDismiss, "Списки") {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(onClick = onCreate, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Default.Add, null)
                Text("Новый список")
            }
            if (lists.size > 5) {
                OutlinedTextField(
                    query,
                    { query = it },
                    label = { Text("Поиск списка") },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )
            }
            filteredLists.forEach { list ->
                val selected = list.id == selectedListId
                val open = managing == list.id
                Surface(shape = MaterialTheme.shapes.medium,
                    color = if (selected) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface) {
                    Column {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            ListBadge(styles[list.id])
                            Column(Modifier.weight(1f).clickable { onSelect(list.id) }.padding(vertical = 14.dp)) {
                                Text(list.name, style = MaterialTheme.typography.titleMedium)
                                Text("Куплено ${list.items.count { it.is_checked }} из ${list.items.size}",
                                    style = MaterialTheme.typography.bodySmall)
                            }
                            if (list.id == defaultListId) Icon(Icons.Default.Star, "Основной список", Modifier.size(18.dp))
                            if (selected) Icon(Icons.Default.CheckCircle, "Открыт", Modifier.padding(start = 6.dp).size(18.dp))
                            IconButton(onClick = { managing = if (open) null else list.id }) {
                                Icon(if (open) Icons.Default.ExpandLess else Icons.Default.MoreVert, "Управление: ${list.name}")
                            }
                        }
                        if (open) {
                            HorizontalDivider()
                            StylePicker(styles[list.id]) { styles[list.id] = it }
                            DropdownMenuItem(text = { Text("Переименовать") }, leadingIcon = { Icon(Icons.Default.Edit, null) },
                                onClick = { onRename(list.id) })
                            DropdownMenuItem(text = { Text("Скопировать") }, leadingIcon = { Icon(Icons.Default.ContentCopy, null) },
                                onClick = { onCopy(list.id) })
                            if (list.id != defaultListId) DropdownMenuItem(text = { Text("Сделать основным") },
                                leadingIcon = { Icon(Icons.Default.Star, null) }, onClick = { onSetDefault(list.id); managing = null })
                            if (userId != null) {
                                val owner = userId == list.owner_id
                                DropdownMenuItem(text = { Text(if (owner) "Удалить для всех" else "Покинуть список",
                                    color = MaterialTheme.colorScheme.error) },
                                    leadingIcon = { Icon(if (owner) Icons.Default.Delete else Icons.Default.ExitToApp,
                                        null, tint = MaterialTheme.colorScheme.error) }, onClick = { onDelete(list.id) })
                            }
                        }
                    }
                }
            }
            if (filteredLists.isEmpty()) Text("Списки не найдены", color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun ShareDialog(onDismiss: () -> Unit, onShare: (String) -> Unit) {
    var email by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Открыть доступ") },
        text = {
            OutlinedTextField(
                email,
                { email = it },
                label = { Text("Email пользователя") },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true
            )
        },
        confirmButton = {
            Button(onClick = { if (email.isNotBlank()) onShare(email.trim()) }) {
                Text("Открыть")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Отмена") }
        }
    )
}

@Composable
private fun MembersDialog(members: List<com.shoppinglist.mobile.data.ListMemberDto>, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Участники списка") },
        text = {
            if (members.isEmpty()) {
                Text("Загрузка участников...")
            } else {
                LazyColumn(modifier = Modifier.height(260.dp)) {
                    items(members) { member ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(member.email, style = MaterialTheme.typography.bodyLarge)
                                if (member.is_owner) {
                                    Text("Владелец", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = onDismiss) { Text("Закрыть") }
        }
    )
}

@Composable
private fun ActivityDialog(
    events: List<com.shoppinglist.mobile.data.ActivityLogDto>,
    loading: Boolean,
    failed: Boolean,
    onRetry: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("История списка") },
        text = {
            if (loading) {
                CircularProgressIndicator()
            } else if (failed) {
                TextButton(onClick = onRetry) { Text("Не удалось загрузить. Повторить") }
            } else if (events.isEmpty()) {
                Text("История пока пуста.")
            } else {
                LazyColumn(modifier = Modifier.height(360.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(events) { event ->
                        Column {
                            Text(activityTitle(event), style = MaterialTheme.typography.bodyLarge)
                            Text(
                                listOfNotNull(event.user_email, formatDateTime(event.created_at)).joinToString(" · "),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            if (event.details.isNotBlank()) {
                                Text(
                                    event.details,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            HorizontalDivider(modifier = Modifier.padding(top = 8.dp))
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = onDismiss) { Text("Закрыть") }
        }
    )
}

private fun activityTitle(event: com.shoppinglist.mobile.data.ActivityLogDto): String {
    val itemName = event.item_name.ifBlank { "товар" }
    return when (event.action) {
        "list_created" -> "Создан список"
        "list_renamed" -> "Список переименован"
        "list_deleted" -> "Список удалён"
        "list_left" -> "Пользователь вышел из списка"
        "list_cleared" -> "Список очищен"
        "checked_items_cleared" -> "Купленные товары очищены"
        "checked_items_restored" -> "Купленные товары возвращены"
        "list_copied" -> "Список скопирован"
        "list_shared" -> "Открыт доступ к списку"
        "invite_created" -> "Создана ссылка-приглашение"
        "invite_accepted" -> "Принято приглашение"
        "item_created" -> "Добавлен товар: $itemName"
        "item_updated" -> "Изменён товар: $itemName"
        "item_checked" -> "Куплено: $itemName"
        "item_unchecked" -> "Возвращено к покупке: $itemName"
        "item_deleted" -> "Удалён товар: $itemName"
        else -> event.action
    }
}

private fun formatDateTime(value: String): String {
    return runCatching {
        val instant = runCatching { java.time.Instant.parse(value) }.getOrElse {
            java.time.LocalDateTime.parse(value).toInstant(java.time.ZoneOffset.UTC)
        }
        val formatter = java.time.format.DateTimeFormatter.ofPattern("dd.MM.yyyy HH:mm")
            .withZone(java.time.ZoneId.systemDefault())
        formatter.format(instant)
    }.getOrDefault(value)
}

@Composable
private fun RenameListDialog(currentName: String, onDismiss: () -> Unit, onSave: (String) -> Unit) {
    var name by remember(currentName) { mutableStateOf(currentName) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Переименовать список") },
        text = {
            OutlinedTextField(
                name,
                { name = it },
                label = { Text("Название списка") },
                isError = name.inputLength() > 120,
                supportingText = if (name.inputLength() > 120) ({ Text("Не более 120 символов") }) else null,
                modifier = Modifier.fillMaxWidth(),
                singleLine = true
            )
        },
        confirmButton = {
            Button(onClick = { onSave(name.trim()) }, enabled = name.inputLength() in 1..120) {
                Text("Сохранить")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Отмена") }
        }
    )
}

@Composable
private fun ConfirmDeleteDialog(listName: String, owner: Boolean, onDismiss: () -> Unit, onDelete: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (owner) "Удалить «$listName»?" else "Покинуть «$listName»?") },
        text = { Text(if (owner) "Список и товары будут удалены у всех участников." else "Вы потеряете доступ. У остальных участников список останется.") },
        confirmButton = {
            Button(onClick = onDelete) { Text(if (owner) "Удалить для всех" else "Покинуть список") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Отмена") }
        }
    )
}

@Composable
private fun ConfirmClearDialog(listName: String, onDismiss: () -> Unit, onClear: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Очистить список?") },
        text = { Text("Все позиции из списка «$listName» будут удалены.") },
        confirmButton = {
            Button(onClick = onClear) { Text("Очистить") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Отмена") }
        }
    )
}

@Composable
private fun ConfirmClearPurchasedDialog(listName: String, onDismiss: () -> Unit, onClear: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Очистить купленные?") },
        text = { Text("Все отмеченные как купленные позиции из списка «$listName» будут удалены.") },
        confirmButton = {
            Button(onClick = onClear) { Text("Очистить") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Отмена") }
        }
    )
}

@Composable
private fun ConfirmClearActivityDialog(listName: String, onDismiss: () -> Unit, onClear: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Очистить историю?") },
        text = { Text("История действий списка «$listName» будет удалена. Сами товары и список останутся без изменений.") },
        confirmButton = {
            Button(onClick = onClear) { Text("Очистить") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Отмена") }
        }
    )
}

@Composable
private fun EditItemDialog(
    itemName: String,
    initialDepartment: String?,
    quantity: String,
    onDelete: () -> Unit,
    onDismiss: () -> Unit,
    onSave: (String, String, String?) -> Unit
) {
    var name by remember(itemName) { mutableStateOf(itemName) }
    var section by remember { mutableStateOf(initialDepartment) }
    var choosing by remember { mutableStateOf(false) }
    var nextQuantity by remember(quantity) { mutableStateOf(quantity) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Редактировать товар") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    name,
                    { name = it },
                    label = { Text("Товар") },
                    isError = name.inputLength() > 180,
                    supportingText = if (name.inputLength() > 180) ({ Text("Не более 180 символов") }) else null,
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )
                OutlinedTextField(
                    nextQuantity,
                    { nextQuantity = it },
                    label = { Text("Количество") },
                    isError = nextQuantity.inputLength() > 80,
                    supportingText = if (nextQuantity.inputLength() > 80) ({ Text("Не более 80 символов") }) else null,
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )
                if (section != null) Box {
                    TextButton(onClick = { choosing = true }) { Text("Отдел: $section"); Icon(Icons.Default.ExpandMore, null) }
                    androidx.compose.material3.DropdownMenu(expanded = choosing, onDismissRequest = { choosing = false }) {
                        departments.forEach { title ->
                            DropdownMenuItem(text = { Text(title) }, onClick = { section = title; choosing = false })
                        }
                    }
                }
                TextButton(onClick = onDelete) { Text("Удалить товар", color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = {
            Button(onClick = { onSave(name.trim(), nextQuantity.trim(), section) },
                enabled = name.inputLength() in 1..180 && nextQuantity.inputLength() <= 80) {
                Text("Сохранить")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Отмена") }
        }
    )
}

@Composable
private fun InviteLinkDialog(inviteUrl: String, onDismiss: () -> Unit) {
    val context = LocalContext.current
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Ссылка-приглашение") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Отправьте ссылку пользователю. После входа в приложение он автоматически присоединится к списку.")
                if (inviteUrl.isBlank()) {
                    Text("Создание ссылки...")
                } else {
                    OutlinedTextField(
                        inviteUrl,
                        {},
                        label = { Text("Ссылка") },
                        modifier = Modifier.fillMaxWidth(),
                        readOnly = true
                    )
                    OutlinedButton(
                        onClick = {
                            val sendIntent = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_TEXT, inviteUrl)
                            }
                            context.startActivity(Intent.createChooser(sendIntent, "Отправить ссылку"))
                        }
                    ) {
                        Text("Отправить...")
                    }
                }
            }
        },
        confirmButton = {
            Button(
                enabled = inviteUrl.isNotBlank(),
                onClick = {
                    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    clipboard.setPrimaryClip(ClipData.newPlainText("Ссылка на список покупок", inviteUrl))
                    onDismiss()
                }
            ) {
                Text("Скопировать")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Закрыть") }
        }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SettingsScreen(
    compact: Boolean,
    collapse: Boolean,
    onCompact: (Boolean) -> Unit,
    onCollapse: (Boolean) -> Unit,
    serverUrl: String,
    useTestServer: Boolean,
    themeMode: String,
    deviceColors: Boolean,
    onDeviceColors: (Boolean) -> Unit,
    onDismiss: () -> Unit,
    onSaveThemeMode: (String) -> Unit,
    onOpenDiagnostics: () -> Unit,
    onChangeServer: () -> Unit,
    onLogout: () -> Unit
) {
    var confirmServerChange by remember { mutableStateOf(false) }
    val serverMode = if (useTestServer) "Тестовый сервер" else "Пользовательский сервер"
    BackHandler(onBack = onDismiss)
    Surface(Modifier.fillMaxSize()) {
        Column(Modifier.statusBarsPadding().navigationBarsPadding()) {
            Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onDismiss) { Icon(Icons.AutoMirrored.Filled.ArrowBack, "Назад") }
                Text("Настройки", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
            }
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp)) {
                ListSectionHeader("Плотность товаров")
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
                    listOf("Компактно", "Комфортно").forEachIndexed { index, label ->
                        SegmentedButton(selected = compact == (index == 0), onClick = { onCompact(index == 0) },
                            shape = SegmentedButtonDefaults.itemShape(index, 2), icon = {}) { Text(label) }
                    }
                }
                Row(Modifier.fillMaxWidth().toggleable(collapse, role = Role.Switch, onValueChange = onCollapse)
                    .padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("Сворачивать «Куплено» при открытии списка", modifier = Modifier.weight(1f).padding(end = 12.dp))
                    Switch(checked = collapse, onCheckedChange = null)
                }
                HorizontalDivider()
                ListSectionHeader("Оформление")
                val available = LocalConfiguration.current.screenWidthDp / LocalDensity.current.fontScale
                val themes = listOf(
                    Triple("system", "Как в системе", Icons.Default.SettingsBrightness),
                    Triple("light", "Светлая", Icons.Default.LightMode),
                    Triple("dark", "Тёмная", Icons.Default.DarkMode)
                )
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
                    themes.forEachIndexed { index, (mode, label, icon) ->
                        SegmentedButton(selected = themeMode == mode, onClick = { onSaveThemeMode(mode) },
                            shape = SegmentedButtonDefaults.itemShape(index, themes.size), icon = {}) {
                            if (available < 330) Icon(icon, contentDescription = label)
                            else Text(if (index == 0 && available < 440) "Система" else label, maxLines = 1)
                        }
                    }
                }
                if (android.os.Build.VERSION.SDK_INT >= 31) {
                    Row(Modifier.fillMaxWidth().toggleable(deviceColors, role = Role.Switch, onValueChange = onDeviceColors)
                        .padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("Цвета устройства", modifier = Modifier.weight(1f).padding(end = 12.dp))
                        Switch(checked = deviceColors, onCheckedChange = null)
                    }
                }
                HorizontalDivider()
                val context = LocalContext.current
                val manager = remember(context) { android.appwidget.AppWidgetManager.getInstance(context) }
                if (manager.isRequestPinAppWidgetSupported) {
                    DropdownMenuItem(text = { Text("Добавить виджет") },
                        leadingIcon = { Icon(Icons.Default.Home, null) },
                        onClick = {
                            onDismiss()
                            if (!manager.requestPinAppWidget(android.content.ComponentName(context, ShoppingWidget::class.java), null, null)) {
                                Toast.makeText(context, "Добавьте виджет через меню рабочего стола", Toast.LENGTH_LONG).show()
                            }
                        })
                }
                ListSectionHeader("Подключение")
                Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Cloud, null)
                    Column(Modifier.padding(start = 12.dp)) {
                        Text(serverMode, style = MaterialTheme.typography.labelLarge)
                        Text(serverUrl.ifBlank { "не задан" }, style = MaterialTheme.typography.bodyMedium)
                    }
                }
                DropdownMenuItem(text = { Text("Сменить сервер") }, leadingIcon = { Icon(Icons.Default.Refresh, null) }, onClick = { confirmServerChange = true })
                DropdownMenuItem(text = { Text("Диагностика") }, leadingIcon = { Icon(Icons.Default.Info, null) }, onClick = onOpenDiagnostics)
                HorizontalDivider()
                DropdownMenuItem(text = { Text("Выйти из аккаунта", color = MaterialTheme.colorScheme.error) },
                    leadingIcon = { Icon(Icons.AutoMirrored.Filled.Logout, null) }, onClick = onLogout)
            }
        }
    }

    if (confirmServerChange) {
        AlertDialog(
            onDismissRequest = { confirmServerChange = false },
            title = { Text("Сменить сервер") },
            text = {
                Text("Смена сервера завершит текущую сессию. Аккаунт на текущем сервере не переносится автоматически. Продолжить?")
            },
            confirmButton = {
                Button(onClick = onChangeServer) {
                    Text("Выйти и сменить сервер")
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmServerChange = false }) {
                    Text("Отмена")
                }
            }
        )
    }
}

@Composable
private fun DiagnosticsDialog(
    state: ShoppingUiState,
    diagnosticsInfo: DiagnosticsInfo,
    onDismiss: () -> Unit,
    onCheck: () -> Unit,
    onRetrySync: () -> Unit,
    onClearLocalCache: () -> Unit
) {
    val context = LocalContext.current
    var confirmClearCache by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Диагностика") },
        text = {
            LazyColumn(
                modifier = Modifier.height(520.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                item {
                    DiagnosticsSection("Сервер") {
                        DiagnosticsLine("Адрес", diagnosticsInfo.serverUrl.ifBlank { "не задан" })
                        DiagnosticsLine(
                            "Тип",
                            if (state.useTestServer) "тестовый" else "пользовательский"
                        )
                    }
                }
                item {
                    DiagnosticsSection("Состояние") {
                        val check = diagnosticsInfo.checkResult
                        DiagnosticsEndpointLine(check?.live ?: DiagnosticsEndpointStatus("health/live", "не проверено"))
                        DiagnosticsEndpointLine(check?.ready ?: DiagnosticsEndpointStatus("health/ready", "не проверено"))
                        DiagnosticsEndpointLine(check?.serverConfig ?: DiagnosticsEndpointStatus("server-config", "не проверено"))
                        DiagnosticsLine("Версия backend", check?.backendVersion ?: "нет данных")
                        check?.serverAppName?.takeIf { it.isNotBlank() }?.let {
                            DiagnosticsLine("Название сервера", it)
                        }
                        check?.setupCompleted?.let {
                            DiagnosticsLine("Первичная настройка", if (it) "завершена" else "не завершена")
                        }
                        check?.allowRegistration?.let {
                            DiagnosticsLine("Регистрация", if (it) "разрешена" else "отключена")
                        }
                    }
                }
                item {
                    DiagnosticsSection("Синхронизация") {
                        DiagnosticsLine("Состояние", diagnosticsInfo.syncStatus)
                        DiagnosticsLine("Последняя успешная", diagnosticsInfo.lastSyncSuccessAt?.let(::formatDateTime) ?: "нет данных")
                        DiagnosticsLine("Последняя попытка", diagnosticsInfo.lastSyncAttemptAt?.let(::formatDateTime) ?: "нет данных")
                        DiagnosticsLine("Ожидают отправки", diagnosticsInfo.pendingOperationsCount.toString())
                        DiagnosticsLine("Последняя ошибка", diagnosticsInfo.lastSyncError ?: "нет")
                    }
                }
                item {
                    DiagnosticsSection("Приложение") {
                        DiagnosticsLine("Версия", diagnosticsInfo.appVersion)
                        DiagnosticsLine("Код версии", diagnosticsInfo.versionCode.toString())
                        DiagnosticsLine("Пакет", diagnosticsInfo.packageName)
                        DiagnosticsLine("Android", diagnosticsInfo.androidVersion.ifBlank { "нет данных" })
                        DiagnosticsLine("Тема", diagnosticsInfo.themeMode)
                    }
                }
                item {
                    DiagnosticsSection("Действия") {
                        Button(
                            onClick = onCheck,
                            enabled = !state.isCheckingDiagnostics,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(if (state.isCheckingDiagnostics) "Проверка..." else "Проверить подключение")
                        }
                        OutlinedButton(onClick = onRetrySync, modifier = Modifier.fillMaxWidth()) {
                            Text("Повторить синхронизацию")
                        }
                        OutlinedButton(
                            onClick = {
                                val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                                clipboard.setPrimaryClip(
                                    ClipData.newPlainText("Диагностика списка покупок", diagnosticsInfo.toSafeReport())
                                )
                                Toast.makeText(context, "Диагностика скопирована", Toast.LENGTH_SHORT).show()
                            },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text("Скопировать диагностику")
                        }
                        OutlinedButton(onClick = { confirmClearCache = true }, modifier = Modifier.fillMaxWidth(),
                            enabled = state.pendingOperationCount == 0 && !state.isLoading) {
                            Text("Очистить локальный кэш")
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = onDismiss) {
                Text("Закрыть")
            }
        }
    )

    if (confirmClearCache) {
        AlertDialog(
            onDismissRequest = { confirmClearCache = false },
            title = { Text("Очистить локальный кэш?") },
            text = {
                Text("Приложение удалит локальные копии списков и заново загрузит их с сервера. Без связи списки временно будут недоступны.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        onClearLocalCache()
                        confirmClearCache = false
                    }
                ) {
                    Text("Очистить")
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmClearCache = false }) {
                    Text("Отмена")
                }
            }
        )
    }
}

@Composable
private fun DiagnosticsSection(title: String, content: @Composable ColumnScope.() -> Unit) {
    ElevatedCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            content()
        }
    }
}

@Composable
private fun DiagnosticsLine(label: String, value: String) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun DiagnosticsEndpointLine(status: DiagnosticsEndpointStatus) {
    val suffix = status.details.takeIf { it.isNotBlank() }?.let { ": $it" }.orEmpty()
    DiagnosticsLine(status.name, "${status.status}$suffix")
}

@Composable
private fun AboutDialog(
    updateRepository: UpdateRepository,
    downloading: Boolean,
    onDownload: (AppUpdateInfo) -> Unit,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val projectUrl = "https://github.com/shurshick/shopping-list"
    var updateStatus by remember { mutableStateOf("") }
    var updateInfo by remember { mutableStateOf<AppUpdateInfo?>(null) }
    var isCheckingUpdate by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("О приложении") },
        text = {
            Column(modifier = Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Список покупок", style = MaterialTheme.typography.titleMedium)
                Text("Версия ${BuildConfig.VERSION_NAME}")
                Text("© 2026 Александр Коваленко")
                Text("shurshick@bk.ru")
                OutlinedTextField(
                    projectUrl,
                    {},
                    label = { Text("Проект") },
                    modifier = Modifier.fillMaxWidth(),
                    readOnly = true
                )
                OutlinedButton(
                    onClick = {
                        scope.launch {
                            isCheckingUpdate = true
                            updateStatus = "Проверяем обновление..."
                            updateInfo = null
                            val result = updateRepository.checkForUpdate(manual = true)
                            isCheckingUpdate = false
                            if (result == null) {
                                updateStatus = ""
                            } else {
                                updateStatus = "Доступна новая версия ${result.latestVersion}."
                                updateInfo = result
                            }
                        }
                    },
                    enabled = !isCheckingUpdate && !downloading,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(if (isCheckingUpdate) "Проверка..." else "Проверить обновление")
                }
                if (updateStatus.isNotBlank()) {
                    Text(updateStatus, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                updateInfo?.let { update ->
                    Button(
                        onClick = { onDownload(update) },
                        enabled = !downloading,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(if (downloading) "Скачиваем обновление…" else "Скачать обновление")
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(projectUrl)))
                }
            ) {
                Text("Открыть проект")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Закрыть") }
        }
    )
}

@Composable
private fun CatalogDialog(
    catalog: List<String>,
    onDismiss: () -> Unit,
    onAdd: (String) -> Unit,
    onRemove: (String) -> Unit
) {
    var productName by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = MaterialTheme.colorScheme.surface,
        title = { Text("Справочник товаров") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    OutlinedTextField(
                        productName,
                        { productName = it },
                        label = { Text("Название товара") },
                        modifier = Modifier.weight(1f),
                        singleLine = true
                    )
                    IconButton(onClick = {
                        if (productName.isNotBlank()) {
                            onAdd(productName)
                            productName = ""
                        }
                    }) {
                        Icon(Icons.Default.Add, contentDescription = "Добавить в справочник")
                    }
                }
                HorizontalDivider()
                LazyColumn(modifier = Modifier.height(320.dp)) {
                    items(catalog) { product ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            val art = productArt(product)
                            if (art != null) Image(painterResource(art), null, Modifier.size(44.dp))
                            else Icon(Icons.Default.Storefront, null, Modifier.size(44.dp).padding(9.dp),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant)
                            Spacer(Modifier.width(10.dp))
                            Text(product, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                            IconButton(onClick = { onRemove(product) }) {
                                Icon(Icons.Default.Delete, contentDescription = "Удалить")
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(onClick = onDismiss) { Text("Готово") }
        }
    )
}
