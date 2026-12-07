package com.example

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.webkit.ValueCallback
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.browser.BrowserViewModel
import com.example.browser.HydraScreen
import com.example.browser.PendingDownloadRequest
import com.example.data.DownloadEntity
import com.example.data.UrlUtils
import com.example.data.VpnConfigEntity
import com.example.download.HydraDownloadService
import com.example.ui.browser.BrowserScreen
import com.example.ui.browser.DownloadConfirmDialog
import com.example.ui.browser.ManageHomePinsScreen
import com.example.ui.browser.PinWebpageDialog
import com.example.ui.screens.DownloadsScreen
import com.example.ui.screens.ExtensionsScreen
import com.example.ui.screens.LibraryScreen
import com.example.ui.screens.ProfileSwitcherSheet
import com.example.ui.screens.SettingsScreen
import com.example.ui.screens.TabsScreen
import com.example.ui.screens.VpnScreen
import com.example.ui.theme.AppThemeMode
import com.example.ui.theme.HydraBrowserTheme
import java.io.File

class MainActivity : ComponentActivity() {

    private val viewModel: BrowserViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        handleIncomingIntent(intent)

        setContent {
            val settings by viewModel.settings.collectAsStateWithLifecycle()
            val currentScreen by viewModel.currentScreen.collectAsStateWithLifecycle()
            val profiles by viewModel.profiles.collectAsStateWithLifecycle()
            val activeProfile by viewModel.activeProfile.collectAsStateWithLifecycle()
            val activeProfileId by viewModel.activeProfileId.collectAsStateWithLifecycle()
            val tabs by viewModel.tabs.collectAsStateWithLifecycle()
            val activeTabId by viewModel.activeTabId.collectAsStateWithLifecycle()
            val tabGroups by viewModel.tabGroups.collectAsStateWithLifecycle()
            val recentlyClosed by viewModel.recentlyClosedTabs.collectAsStateWithLifecycle()
            val homePins by viewModel.homePins.collectAsStateWithLifecycle()
            val bookmarks by viewModel.bookmarks.collectAsStateWithLifecycle()
            val history by viewModel.history.collectAsStateWithLifecycle()
            val mostVisited by viewModel.mostVisited.collectAsStateWithLifecycle()
            val downloads by viewModel.downloads.collectAsStateWithLifecycle()
            val userscripts by viewModel.userscripts.collectAsStateWithLifecycle()
            val vpnConfigs by viewModel.vpnConfigs.collectAsStateWithLifecycle()
            val vpnUiState by viewModel.vpnUiState.collectAsStateWithLifecycle()
            val findState by viewModel.findState.collectAsStateWithLifecycle()
            val pinDialogState by viewModel.pinDialogState.collectAsStateWithLifecycle()
            val pendingDownloadConfirm by viewModel.pendingDownloadConfirm.collectAsStateWithLifecycle()
            val sessionBlockedAds by viewModel.sessionBlockedAds.collectAsStateWithLifecycle()

            var showProfileSheet by remember { mutableStateOf(false) }
            var pendingPermissionDownload by remember { mutableStateOf<PendingDownloadRequest?>(null) }
            var pendingVpnConfigToConnect by remember { mutableStateOf<VpnConfigEntity?>(null) }
            var activeFileChooserCallback by remember { mutableStateOf<ValueCallback<Array<Uri>>?>(null) }

            // Storage permission launcher (only needed on SDK < 29; API 29-35 uses MediaStore with zero storage permissions)
            val legacyStoragePermLauncher = rememberLauncherForActivityResult(
                ActivityResultContracts.RequestPermission()
            ) { granted ->
                val req = pendingPermissionDownload
                pendingPermissionDownload = null
                if (req != null) {
                    if (!granted) {
                        Toast.makeText(
                            this,
                            "Storage permission denied — saving into app downloads folder",
                            Toast.LENGTH_SHORT
                        ).show()
                    }
                    viewModel.confirmAndEnqueueDownload(req)
                }
            }

            // Notification permission launcher for Android 13-15 (API 33-35) foreground download progress
            val notifPermLauncher = rememberLauncherForActivityResult(
                ActivityResultContracts.RequestPermission()
            ) { _ ->
                // Download proceeds regardless of notification permission
            }

            // WireGuard VpnService permission launcher
            val vpnPermissionLauncher = rememberLauncherForActivityResult(
                ActivityResultContracts.StartActivityForResult()
            ) { result ->
                val cfg = pendingVpnConfigToConnect
                pendingVpnConfigToConnect = null
                if (result.resultCode == Activity.RESULT_OK && cfg != null) {
                    viewModel.connectVpn(cfg)
                } else {
                    Toast.makeText(this, "VPN permission denied", Toast.LENGTH_SHORT).show()
                }
            }

            // Import WireGuard .conf via Storage Access Framework (zero permissions)
            val importConfLauncher = rememberLauncherForActivityResult(
                ActivityResultContracts.OpenDocument()
            ) { uri ->
                if (uri != null) {
                    try {
                        val content = contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
                        if (!content.isNullOrBlank()) {
                            val name = uri.lastPathSegment?.substringAfterLast("/")?.removeSuffix(".conf") ?: "Imported Tunnel"
                            val err = viewModel.saveVpnConfig(null, name, content)
                            if (err != null) {
                                Toast.makeText(this, err, Toast.LENGTH_LONG).show()
                            }
                        }
                    } catch (e: Throwable) {
                        Toast.makeText(this, "Failed to read .conf file: ${e.localizedMessage}", Toast.LENGTH_LONG).show()
                    }
                }
            }

            // WebView file upload chooser
            val fileChooserLauncher = rememberLauncherForActivityResult(
                ActivityResultContracts.StartActivityForResult()
            ) { result ->
                val cb = activeFileChooserCallback
                activeFileChooserCallback = null
                val uris = if (result.resultCode == Activity.RESULT_OK && result.data?.data != null) {
                    arrayOf(result.data!!.data!!)
                } else {
                    null
                }
                cb?.onReceiveValue(uris)
            }

            // Observe toasts
            LaunchedEffect(Unit) {
                viewModel.toastEvents.collect { msg ->
                    Toast.makeText(this@MainActivity, msg, Toast.LENGTH_SHORT).show()
                }
            }

            // Observe download permission requests (handles SDK < 29 vs Android 10-15 cleanly)
            LaunchedEffect(Unit) {
                viewModel.storagePermissionRequests.collect { request ->
                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        if (ContextCompat.checkSelfPermission(
                                this@MainActivity,
                                Manifest.permission.POST_NOTIFICATIONS
                            ) != PackageManager.PERMISSION_GRANTED
                        ) {
                            notifPermLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                        }
                    }

                    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
                        val hasWrite = ContextCompat.checkSelfPermission(
                            this@MainActivity,
                            Manifest.permission.WRITE_EXTERNAL_STORAGE
                        ) == PackageManager.PERMISSION_GRANTED
                        if (!hasWrite) {
                            pendingPermissionDownload = request
                            legacyStoragePermLauncher.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
                            return@collect
                        }
                    }

                    viewModel.confirmAndEnqueueDownload(request)
                }
            }

            // Observe WebView file chooser requests
            LaunchedEffect(Unit) {
                viewModel.fileChooserRequests.collect { (callback, params) ->
                    activeFileChooserCallback?.onReceiveValue(null)
                    activeFileChooserCallback = callback
                    try {
                        fileChooserLauncher.launch(params.createIntent())
                    } catch (_: Throwable) {
                        activeFileChooserCallback?.onReceiveValue(null)
                        activeFileChooserCallback = null
                    }
                }
            }

            val activeTab = remember(tabs, activeTabId) {
                tabs.firstOrNull { it.id == activeTabId } ?: tabs.firstOrNull()
            }
            val isKillSwitchBlocking = viewModel.vpnManager.isKillSwitchBlocking(settings.vpnKillSwitch)

            // Handle system back on browser screen to navigate back in WebView history
            BackHandler(enabled = currentScreen == HydraScreen.BROWSER && activeTab?.canGoBack == true) {
                viewModel.goBackInActiveTab()
            }

            HydraBrowserTheme(themeMode = settings.themeMode) {
                when (currentScreen) {
                    HydraScreen.BROWSER -> {
                        val isPinned = remember(activeTab?.url, homePins) {
                            viewModel.isUrlPinned(activeTab?.url)
                        }
                        val isBookmarked = remember(activeTab?.url, bookmarks) {
                            viewModel.isUrlBookmarked(activeTab?.url)
                        }
                        BrowserScreen(
                            activeTab = activeTab,
                            tabCount = tabs.size,
                            settings = settings,
                            activeProfile = activeProfile,
                            vpnUiState = vpnUiState,
                            isKillSwitchBlocking = isKillSwitchBlocking,
                            blockedAdsCount = sessionBlockedAds,
                            homePins = homePins,
                            mostVisited = mostVisited,
                            bookmarks = bookmarks,
                            findState = findState,
                            isCurrentPagePinned = isPinned,
                            isCurrentPageBookmarked = isBookmarked,
                            webViewPool = viewModel.webViewPool,
                            webViewCallbacks = viewModel.webViewCallbacks,
                            onSubmitUrl = viewModel::loadInputInActiveTab,
                            onOpenUrl = { url ->
                                activeTab?.let { viewModel.loadUrlInTab(it.id, url) }
                                    ?: viewModel.openNewTab(url)
                            },
                            onBack = { viewModel.goBackInActiveTab() },
                            onForward = viewModel::goForwardInActiveTab,
                            onHome = viewModel::goHomeInActiveTab,
                            onReloadOrStop = viewModel::reloadOrStopActiveTab,
                            onOpenNewTab = { incognito -> viewModel.openBlankNewTabPage(incognito) },
                            onNavigate = viewModel::navigateTo,
                            onOpenProfilesSheet = { showProfileSheet = true },
                            onTogglePinCurrentPage = viewModel::togglePinCurrentPage,
                            onOpenPinDialog = viewModel::openPinDialogForCurrentPage,
                            onEditPin = { pin ->
                                viewModel.openPinDialog(
                                    editingPinId = pin.id,
                                    initialTitle = pin.title,
                                    initialUrl = pin.url
                                )
                            },
                            onDeletePin = viewModel::deleteHomePin,
                            onToggleBookmark = viewModel::toggleBookmarkCurrentPage,
                            onToggleDesktopMode = viewModel::toggleDesktopModeForActiveTab,
                            onOpenFindInPage = viewModel::openFindInPage,
                            onUpdateFindQuery = viewModel::updateFindQuery,
                            onFindNext = viewModel::findNext,
                            onCloseFindInPage = viewModel::closeFindInPage,
                            onShareCurrentPage = { shareActivePage(activeTab?.title, activeTab?.url) },
                            onSaveCurrentPageAsPdf = {
                                val tab = activeTab
                                if (tab != null && !UrlUtils.isNewTabUrl(tab.url)) {
                                    val started = viewModel.webViewPool.saveAsPdf(this, tab.id, tab.title)
                                    if (!started) {
                                        Toast.makeText(this, "Page is not ready to export as PDF", Toast.LENGTH_SHORT).show()
                                    }
                                }
                            },
                            onToggleAdBlock = { viewModel.setAdBlockEnabled(!settings.adBlockEnabled) },
                            onToggleUserscripts = { viewModel.setUserscriptsEnabled(!settings.userscriptsEnabled) },
                            onToggleAppTheme = {
                                val next = if (settings.themeMode == AppThemeMode.DARK) AppThemeMode.LIGHT else AppThemeMode.DARK
                                viewModel.setThemeMode(next)
                            },
                            onDisableKillSwitch = { viewModel.setVpnKillSwitch(false) }
                        )
                    }

                    HydraScreen.TABS -> {
                        TabsScreen(
                            tabs = tabs,
                            activeTabId = activeTabId,
                            tabGroups = tabGroups,
                            recentlyClosed = recentlyClosed,
                            onBack = { viewModel.navigateTo(HydraScreen.BROWSER) },
                            onSelectTab = { id ->
                                viewModel.selectTab(id)
                                viewModel.navigateTo(HydraScreen.BROWSER)
                            },
                            onNewTab = { incognito -> viewModel.openBlankNewTabPage(incognito) },
                            onDuplicateTab = viewModel::duplicateTab,
                            onCloseTab = viewModel::closeTab,
                            onCloseAllIncognito = viewModel::closeAllIncognitoTabs,
                            onCreateGroup = viewModel::createTabGroup,
                            onRenameGroup = viewModel::renameTabGroup,
                            onToggleGroupCollapse = viewModel::toggleGroupCollapsed,
                            onDeleteGroup = viewModel::deleteTabGroup,
                            onAssignTabToGroup = viewModel::assignTabToGroup,
                            onReopenRecentlyClosed = viewModel::reopenRecentlyClosed,
                            onClearRecentlyClosed = viewModel::clearRecentlyClosed
                        )
                    }

                    HydraScreen.LIBRARY -> {
                        LibraryScreen(
                            profileName = activeProfile?.name ?: "Personal",
                            bookmarks = bookmarks,
                            history = history,
                            onBack = { viewModel.navigateTo(HydraScreen.BROWSER) },
                            onOpenUrl = { url ->
                                activeTab?.let { viewModel.loadUrlInTab(it.id, url) }
                                    ?: viewModel.openNewTab(url)
                            },
                            onSaveBookmark = viewModel::addOrUpdateBookmark,
                            onDeleteBookmark = viewModel::deleteBookmark,
                            onDeleteHistoryItem = viewModel::deleteHistoryItem,
                            onClearHistory = viewModel::clearHistory
                        )
                    }

                    HydraScreen.DOWNLOADS -> {
                        DownloadsScreen(
                            downloads = downloads,
                            onBack = { viewModel.navigateTo(HydraScreen.BROWSER) },
                            onStartDirectDownload = viewModel::startDirectUrlDownload,
                            onOpenDownload = { openDownloadedFile(it) },
                            onShareDownload = { shareDownloadedFile(it) },
                            onRetryDownload = viewModel::retryDownload,
                            onCancelDownload = viewModel::cancelDownload,
                            onDeleteDownload = viewModel::deleteDownloadRecord,
                            onClearFinished = viewModel::clearFinishedDownloads
                        )
                    }

                    HydraScreen.VPN -> {
                        VpnScreen(
                            vpnUiState = vpnUiState,
                            settings = settings,
                            configs = vpnConfigs,
                            onBack = { viewModel.navigateTo(HydraScreen.BROWSER) },
                            onRequestConnect = { cfg ->
                                val prepareIntent = viewModel.vpnManager.prepareVpnPermission()
                                if (prepareIntent != null) {
                                    pendingVpnConfigToConnect = cfg
                                    vpnPermissionLauncher.launch(prepareIntent)
                                } else {
                                    viewModel.connectVpn(cfg)
                                }
                            },
                            onDisconnect = viewModel::disconnectVpn,
                            onSelectConfig = viewModel::selectActiveVpnConfig,
                            onSaveConfig = viewModel::saveVpnConfig,
                            onDeleteConfig = viewModel::deleteVpnConfig,
                            onImportConfFile = { importConfLauncher.launch(arrayOf("*/*")) },
                            onToggleAutoConnect = viewModel::setVpnAutoConnect,
                            onToggleKillSwitch = viewModel::setVpnKillSwitch
                        )
                    }

                    HydraScreen.EXTENSIONS -> {
                        ExtensionsScreen(
                            masterEnabled = settings.userscriptsEnabled,
                            userscripts = userscripts,
                            onBack = { viewModel.navigateTo(HydraScreen.BROWSER) },
                            onToggleMaster = viewModel::setUserscriptsEnabled,
                            onToggleScript = viewModel::toggleUserscript,
                            onSaveScript = viewModel::saveUserscript,
                            onDeleteScript = viewModel::deleteUserscript
                        )
                    }

                    HydraScreen.MANAGE_HOME_PINS -> {
                        ManageHomePinsScreen(
                            pins = homePins,
                            onBack = { viewModel.navigateTo(HydraScreen.BROWSER) },
                            onAddPin = { viewModel.openPinDialog(editingPinId = null, initialTitle = "", initialUrl = "") },
                            onOpenUrl = { url ->
                                activeTab?.let { viewModel.loadUrlInTab(it.id, url) }
                                    ?: viewModel.openNewTab(url)
                            },
                            onEditPin = { pin ->
                                viewModel.openPinDialog(
                                    editingPinId = pin.id,
                                    initialTitle = pin.title,
                                    initialUrl = pin.url
                                )
                            },
                            onMovePin = viewModel::reorderHomePin,
                            onDeletePin = viewModel::deleteHomePin
                        )
                    }

                    HydraScreen.SETTINGS -> {
                        SettingsScreen(
                            settings = settings,
                            onBack = { viewModel.navigateTo(HydraScreen.BROWSER) },
                            onThemeModeChange = viewModel::setThemeMode,
                            onSearchEngineChange = viewModel::setSearchEngine,
                            onHomePageChange = viewModel::setHomePageUrl,
                            onDarkWebsitesChange = viewModel::setDarkWebsites,
                            onBlockPopupsChange = viewModel::setBlockPopups,
                            onJavascriptChange = viewModel::setJavascriptEnabled,
                            onBlockThirdPartyCookiesChange = viewModel::setBlockThirdPartyCookies,
                            onDesktopModeDefaultChange = viewModel::setDesktopModeDefault,
                            onPullToRefreshChange = viewModel::setPullToRefresh,
                            onTextZoomChange = viewModel::setTextZoom,
                            onAskBeforeDownloadChange = viewModel::setAskBeforeDownload,
                            onAdBlockChange = viewModel::setAdBlockEnabled,
                            onUserscriptsChange = viewModel::setUserscriptsEnabled,
                            onOpenVpn = { viewModel.navigateTo(HydraScreen.VPN) },
                            onOpenExtensions = { viewModel.navigateTo(HydraScreen.EXTENSIONS) },
                            onOpenManagePins = { viewModel.navigateTo(HydraScreen.MANAGE_HOME_PINS) }
                        )
                    }
                }

                // Shared Modals & Sheets
                if (showProfileSheet) {
                    ProfileSwitcherSheet(
                        profiles = profiles,
                        activeProfileId = activeProfileId,
                        onDismiss = { showProfileSheet = false },
                        onSelectProfile = viewModel::switchProfile,
                        onCreateProfile = viewModel::createProfile,
                        onUpdateProfile = viewModel::updateProfile,
                        onDeleteProfile = viewModel::deleteProfile
                    )
                }

                PinWebpageDialog(
                    state = pinDialogState,
                    onDismiss = viewModel::dismissPinDialog,
                    onSave = viewModel::savePinFromDialog
                )

                DownloadConfirmDialog(
                    request = pendingDownloadConfirm,
                    onDismiss = viewModel::dismissDownloadConfirmDialog,
                    onConfirm = { req, customName ->
                        viewModel.requestStartDownload(req.copy(suggestedFileName = customName))
                    }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIncomingIntent(intent)
    }

    private fun handleIncomingIntent(intent: Intent?) {
        if (intent == null) return
        when (intent.action) {
            HydraDownloadService.ACTION_OPEN_DOWNLOADS -> {
                viewModel.navigateTo(HydraScreen.DOWNLOADS)
            }
            Intent.ACTION_VIEW -> {
                val url = intent.dataString
                if (!url.isNullOrBlank()) {
                    viewModel.openNewTab(url = url, isIncognito = false, switchToTab = true)
                }
            }
        }
    }

    private fun shareActivePage(title: String?, url: String?) {
        if (UrlUtils.isNewTabUrl(url)) {
            Toast.makeText(this, "Open a webpage to share", Toast.LENGTH_SHORT).show()
            return
        }
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, title.orEmpty())
            putExtra(Intent.EXTRA_TEXT, url.orEmpty())
        }
        startActivity(Intent.createChooser(shareIntent, "Share page"))
    }

    private fun resolveDownloadUri(item: DownloadEntity): Uri? {
        if (!item.contentUri.isNullOrBlank()) {
            return Uri.parse(item.contentUri)
        }
        if (!item.filePath.isNullOrBlank()) {
            val file = File(item.filePath)
            if (file.exists()) {
                return FileProvider.getUriForFile(this, "${BuildConfig.APPLICATION_ID}.fileprovider", file)
            }
        }
        return null
    }

    private fun openDownloadedFile(item: DownloadEntity) {
        val uri = resolveDownloadUri(item)
        if (uri == null) {
            Toast.makeText(this, "File could not be located in Downloads/SecureBrowser", Toast.LENGTH_SHORT).show()
            return
        }
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, item.mimeType.ifBlank { "*/*" })
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        try {
            startActivity(Intent.createChooser(intent, "Open ${item.fileName}"))
        } catch (_: Throwable) {
            Toast.makeText(this, "No app found to open ${item.fileName}", Toast.LENGTH_SHORT).show()
        }
    }

    private fun shareDownloadedFile(item: DownloadEntity) {
        val uri = resolveDownloadUri(item)
        if (uri == null) {
            Toast.makeText(this, "File could not be located to share", Toast.LENGTH_SHORT).show()
            return
        }
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = item.mimeType.ifBlank { "*/*" }
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        try {
            startActivity(Intent.createChooser(intent, "Share ${item.fileName}"))
        } catch (_: Throwable) {
            Toast.makeText(this, "Unable to share ${item.fileName}", Toast.LENGTH_SHORT).show()
        }
    }
}
