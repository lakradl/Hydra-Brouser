package com.example.browser

import android.app.Application
import android.net.Uri
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.HydraApplication
import com.example.data.BookmarkEntity
import com.example.data.BrowserSettings
import com.example.data.DownloadEntity
import com.example.data.HistoryEntity
import com.example.data.HomePinEntity
import com.example.data.ProfileEntity
import com.example.data.RecentlyClosedTabEntity
import com.example.data.SavedTabEntity
import com.example.data.SearchEngine
import com.example.data.TabGroupEntity
import com.example.data.UrlUtils
import com.example.data.UserscriptEntity
import com.example.data.VpnConfigEntity
import com.example.ui.theme.AppThemeMode
import com.example.vpn.VpnUiState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.UUID

enum class HydraScreen {
    BROWSER,
    TABS,
    LIBRARY,
    DOWNLOADS,
    SETTINGS,
    VPN,
    EXTENSIONS,
    MANAGE_HOME_PINS
}

data class FindInPageState(
    val isVisible: Boolean = false,
    val query: String = "",
    val activeOrdinal: Int = 0,
    val totalMatches: Int = 0
)

data class PinDialogState(
    val isVisible: Boolean = false,
    val editingPinId: Long? = null,
    val initialTitle: String = "",
    val initialUrl: String = ""
)

@OptIn(ExperimentalCoroutinesApi::class)
class BrowserViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as HydraApplication
    private val db = app.database
    val settingsStore = app.settingsStore
    val cookieStore = app.profileCookieStore
    val vpnManager = app.vpnManager
    val downloadCoordinator = app.downloadCoordinator
    val webViewPool = HydraWebViewPool(app.applicationContext, cookieStore, vpnManager)

    private val _currentScreen = MutableStateFlow(HydraScreen.BROWSER)
    val currentScreen: StateFlow<HydraScreen> = _currentScreen.asStateFlow()

    val settings: StateFlow<BrowserSettings> = settingsStore.settingsFlow
        .stateIn(viewModelScope, SharingStarted.Eagerly, BrowserSettings())

    val profiles: StateFlow<List<ProfileEntity>> = db.profileDao().observeAll()
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val activeProfileId: StateFlow<Long> = settings.map { it.activeProfileId }
        .stateIn(viewModelScope, SharingStarted.Eagerly, 1L)

    val activeProfile: StateFlow<ProfileEntity?> = activeProfileId.flatMapLatest { pid ->
        profiles.map { list -> list.firstOrNull { it.id == pid } ?: list.firstOrNull() }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    /**
     * SHARED Home Pins across ALL profiles and ALL tabs. Never filtered by profileId!
     */
    val homePins: StateFlow<List<HomePinEntity>> = db.homePinDao().observeAllPins()
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val bookmarks: StateFlow<List<BookmarkEntity>> = activeProfileId.flatMapLatest { pid ->
        db.bookmarkDao().observeBookmarks(pid)
    }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val history: StateFlow<List<HistoryEntity>> = activeProfileId.flatMapLatest { pid ->
        db.historyDao().observeHistory(pid)
    }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val mostVisited: StateFlow<List<HistoryEntity>> = activeProfileId.flatMapLatest { pid ->
        db.historyDao().observeMostVisited(pid)
    }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val tabGroups: StateFlow<List<TabGroupEntity>> = activeProfileId.flatMapLatest { pid ->
        db.tabDao().observeGroupsForProfile(pid)
    }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val recentlyClosedTabs: StateFlow<List<RecentlyClosedTabEntity>> = activeProfileId.flatMapLatest { pid ->
        db.tabDao().observeRecentlyClosed(pid)
    }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val userscripts: StateFlow<List<UserscriptEntity>> = db.userscriptDao().observeAll()
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val downloads: StateFlow<List<DownloadEntity>> = db.downloadDao().observeAll()
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val vpnConfigs: StateFlow<List<VpnConfigEntity>> = db.vpnConfigDao().observeAll()
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    val vpnUiState: StateFlow<VpnUiState> = vpnManager.uiState

    private val _tabs = MutableStateFlow<List<BrowserTabState>>(emptyList())
    val tabs: StateFlow<List<BrowserTabState>> = _tabs.asStateFlow()

    private val _activeTabId = MutableStateFlow<String?>(null)
    val activeTabId: StateFlow<String?> = _activeTabId.asStateFlow()

    private val _findState = MutableStateFlow(FindInPageState())
    val findState: StateFlow<FindInPageState> = _findState.asStateFlow()

    private val _pinDialogState = MutableStateFlow(PinDialogState())
    val pinDialogState: StateFlow<PinDialogState> = _pinDialogState.asStateFlow()

    private val _pendingDownloadConfirm = MutableStateFlow<PendingDownloadRequest?>(null)
    val pendingDownloadConfirm: StateFlow<PendingDownloadRequest?> = _pendingDownloadConfirm.asStateFlow()

    private val _sessionBlockedAds = MutableStateFlow(0)
    val sessionBlockedAds: StateFlow<Int> = _sessionBlockedAds.asStateFlow()

    private val _toastEvents = MutableSharedFlow<String>(extraBufferCapacity = 16)
    val toastEvents: SharedFlow<String> = _toastEvents.asSharedFlow()

    private val _storagePermissionRequests = MutableSharedFlow<PendingDownloadRequest>(extraBufferCapacity = 4)
    val storagePermissionRequests: SharedFlow<PendingDownloadRequest> = _storagePermissionRequests.asSharedFlow()

    private val _fileChooserRequests = MutableSharedFlow<Pair<ValueCallback<Array<Uri>>, WebChromeClient.FileChooserParams>>(extraBufferCapacity = 2)
    val fileChooserRequests: SharedFlow<Pair<ValueCallback<Array<Uri>>, WebChromeClient.FileChooserParams>> = _fileChooserRequests.asSharedFlow()

    val webViewCallbacks: WebViewEventCallbacks = object : WebViewEventCallbacks {
        override fun onPageStarted(tabId: String, url: String) {
            updateTab(tabId) {
                it.copy(
                    url = url,
                    isLoading = true,
                    progress = 15,
                    pageError = null
                )
            }
        }

        override fun onPageFinished(
            tabId: String,
            url: String,
            title: String,
            canGoBack: Boolean,
            canGoForward: Boolean
        ) {
            var finishedTab: BrowserTabState? = null
            updateTab(tabId) {
                val updated = it.copy(
                    url = url,
                    title = title.ifBlank { UrlUtils.extractHost(url) },
                    isLoading = false,
                    progress = 100,
                    canGoBack = canGoBack,
                    canGoForward = canGoForward
                )
                finishedTab = updated
                updated
            }
            finishedTab?.let { tab ->
                if (!tab.isIncognito) {
                    persistTab(tab)
                    recordHistoryVisit(tab.profileId, tab.title, tab.url)
                }
            }
        }

        override fun onTitleReceived(tabId: String, title: String) {
            updateTab(tabId) { it.copy(title = title) }
        }

        override fun onProgressChanged(tabId: String, progress: Int) {
            updateTab(tabId) { it.copy(progress = progress, isLoading = progress < 100) }
        }

        override fun onPageError(tabId: String, description: String) {
            updateTab(tabId) { it.copy(isLoading = false, progress = 100, pageError = description) }
        }

        override fun onAdBlocked(tabId: String) {
            _sessionBlockedAds.value = AdBlockerEngine.getBlockedCount()
            updateTab(tabId) { it.copy(blockedAdsOnPage = it.blockedAdsOnPage + 1) }
        }

        override fun onDownloadTriggered(request: PendingDownloadRequest) {
            if (settings.value.askBeforeDownload) {
                _pendingDownloadConfirm.value = request
            } else {
                requestStartDownload(request)
            }
        }

        override fun onOpenNewTabRequested(url: String, isIncognito: Boolean) {
            openNewTab(url = url, isIncognito = isIncognito)
        }

        override fun onFileChooserRequested(
            callback: ValueCallback<Array<Uri>>,
            params: WebChromeClient.FileChooserParams
        ) {
            _fileChooserRequests.tryEmit(callback to params)
        }

        override fun onFindMatchesUpdated(activeOrdinal: Int, totalMatches: Int) {
            _findState.update { it.copy(activeOrdinal = activeOrdinal, totalMatches = totalMatches) }
        }

        override fun currentSettings(): BrowserSettings = settings.value

        override fun enabledUserscripts(): List<UserscriptEntity> =
            userscripts.value.filter { it.isEnabled }

        override fun onToastMessage(message: String) {
            emitToast(message)
        }
    }

    init {
        viewModelScope.launch {
            downloadCoordinator.notices.collect { notice ->
                emitToast(notice)
            }
        }

        viewModelScope.launch {
            // Ensure default profiles exist and restore active profile's saved tabs
            com.example.data.HydraSeedDefaults.ensureDefaults(db)
            val allProfiles = db.profileDao().getAll()
            val storedPid = settings.value.activeProfileId
            val validPid = if (allProfiles.any { it.id == storedPid }) storedPid else (allProfiles.firstOrNull()?.id ?: 1L)
            if (validPid != storedPid) {
                settingsStore.setActiveProfileId(validPid)
            }
            loadProfileTabsAndCookies(validPid)
        }

        viewModelScope.launch {
            settings.collect { latest ->
                withContext(Dispatchers.Main) {
                    webViewPool.applySettingsToAll(latest) { tabId ->
                        _tabs.value.firstOrNull { it.id == tabId }
                    }
                }
            }
        }
    }

    fun emitToast(message: String) {
        _toastEvents.tryEmit(message)
    }

    fun navigateTo(screen: HydraScreen) {
        _currentScreen.value = screen
    }

    fun activeTab(): BrowserTabState? {
        val currentId = _activeTabId.value
        return _tabs.value.firstOrNull { it.id == currentId } ?: _tabs.value.firstOrNull()
    }

    // -------------------------------------------------------------------------
    // Profile Switching & Management (with separate cookie isolation)
    // -------------------------------------------------------------------------

    private suspend fun loadProfileTabsAndCookies(profileId: Long) {
        val saved = withContext(Dispatchers.IO) {
            db.tabDao().getTabsForProfile(profileId)
        }
        val restoredTabs = if (saved.isNotEmpty()) {
            saved.map { s ->
                BrowserTabState(
                    id = s.id,
                    profileId = s.profileId,
                    title = s.title,
                    url = s.url,
                    isIncognito = false,
                    groupId = s.groupId,
                    isDesktopMode = s.isDesktopMode
                )
            }
        } else {
            val startUrl = settings.value.homePageUrl.takeIf { it.isNotBlank() } ?: UrlUtils.NEW_TAB_URL
            val fresh = BrowserTabState(
                id = UUID.randomUUID().toString(),
                profileId = profileId,
                title = if (UrlUtils.isNewTabUrl(startUrl)) "New Tab" else UrlUtils.extractHost(startUrl),
                url = startUrl,
                isDesktopMode = settings.value.desktopModeDefault
            )
            persistTab(fresh)
            listOf(fresh)
        }

        // Preserve any open incognito tabs in memory while swapping profile tabs
        val existingIncognito = _tabs.value.filter { it.isIncognito }
        _tabs.value = restoredTabs + existingIncognito
        val firstTab = restoredTabs.first()
        _activeTabId.value = firstTab.id
        cookieStore.switchProfileContext(profileId, targetIncognito = false)
    }

    fun switchProfile(profileId: Long) {
        if (profileId == activeProfileId.value) return
        viewModelScope.launch {
            // Destroy non-incognito WebViews from previous profile so next profile loads with its clean cookie store
            val prevNormalIds = _tabs.value.filter { !it.isIncognito }.map { it.id }
            withContext(Dispatchers.Main) {
                prevNormalIds.forEach { webViewPool.destroyTab(it) }
            }
            settingsStore.setActiveProfileId(profileId)
            loadProfileTabsAndCookies(profileId)
            val profileName = profiles.value.firstOrNull { it.id == profileId }?.name ?: "Profile"
            emitToast("Switched to $profileName")
        }
    }

    fun createProfile(name: String, colorKey: String) {
        val clean = name.trim()
        if (clean.isEmpty()) return
        viewModelScope.launch {
            val newId = withContext(Dispatchers.IO) {
                db.profileDao().insert(ProfileEntity(name = clean, colorKey = colorKey, isDefault = false))
            }
            switchProfile(newId)
        }
    }

    fun updateProfile(profile: ProfileEntity, newName: String, newColorKey: String) {
        val clean = newName.trim()
        if (clean.isEmpty()) return
        viewModelScope.launch(Dispatchers.IO) {
            db.profileDao().update(profile.copy(name = clean, colorKey = newColorKey))
        }
    }

    fun deleteProfile(profile: ProfileEntity) {
        if (profile.isDefault) {
            emitToast("Default profile cannot be deleted")
            return
        }
        viewModelScope.launch {
            val fallbackId = profiles.value.firstOrNull { it.isDefault }?.id ?: 1L
            if (activeProfileId.value == profile.id) {
                switchProfile(fallbackId)
            }
            withContext(Dispatchers.IO) {
                db.tabDao().deleteTabsForProfile(profile.id)
                db.tabDao().clearRecentlyClosed(profile.id)
                db.historyDao().clearForProfile(profile.id)
                db.profileDao().deleteNonDefault(profile.id)
                cookieStore.deleteProfileData(profile.id)
            }
            emitToast("Deleted profile ${profile.name}")
        }
    }

    // -------------------------------------------------------------------------
    // Tabs, Tab Groups, Duplicate, Recently Closed, Incognito
    // -------------------------------------------------------------------------

    fun openNewTab(
        url: String = UrlUtils.NEW_TAB_URL,
        isIncognito: Boolean = false,
        groupId: Long? = null,
        switchToTab: Boolean = true
    ) {
        val pid = activeProfileId.value
        val resolvedUrl = if (url == UrlUtils.NEW_TAB_URL && !isIncognito && settings.value.homePageUrl.isNotBlank()) {
            UrlUtils.resolveInputToUrl(settings.value.homePageUrl, settings.value.searchEngine)
        } else {
            url
        }
        val newTab = BrowserTabState(
            id = UUID.randomUUID().toString(),
            profileId = pid,
            title = when {
                isIncognito && UrlUtils.isNewTabUrl(resolvedUrl) -> "Private Tab"
                UrlUtils.isNewTabUrl(resolvedUrl) -> "New Tab"
                else -> UrlUtils.extractHost(resolvedUrl)
            },
            url = resolvedUrl,
            isIncognito = isIncognito,
            groupId = if (isIncognito) null else groupId,
            isDesktopMode = settings.value.desktopModeDefault
        )
        _tabs.update { it + newTab }
        if (!isIncognito) {
            persistTab(newTab)
        }
        if (switchToTab) {
            selectTab(newTab.id)
            _currentScreen.value = HydraScreen.BROWSER
        }
    }

    fun openBlankNewTabPage(isIncognito: Boolean = false) {
        openNewTab(url = UrlUtils.NEW_TAB_URL, isIncognito = isIncognito, switchToTab = true)
    }

    fun selectTab(tabId: String) {
        val target = _tabs.value.firstOrNull { it.id == tabId } ?: return
        _activeTabId.value = tabId
        _findState.value = FindInPageState()
        viewModelScope.launch {
            cookieStore.switchProfileContext(target.profileId, target.isIncognito)
        }
    }

    fun duplicateTab(tabId: String) {
        val source = _tabs.value.firstOrNull { it.id == tabId } ?: return
        openNewTab(
            url = source.url,
            isIncognito = source.isIncognito,
            groupId = source.groupId,
            switchToTab = true
        )
        emitToast("Tab duplicated")
    }

    fun closeTab(tabId: String) {
        val currentList = _tabs.value
        val target = currentList.firstOrNull { it.id == tabId } ?: return
        val wasIncognito = target.isIncognito

        webViewPool.destroyTab(tabId)
        val remaining = currentList.filterNot { it.id == tabId }

        if (!wasIncognito) {
            viewModelScope.launch(Dispatchers.IO) {
                db.tabDao().deleteTab(tabId)
                if (!UrlUtils.isNewTabUrl(target.url)) {
                    db.tabDao().insertRecentlyClosed(
                        RecentlyClosedTabEntity(
                            profileId = target.profileId,
                            title = target.title,
                            url = target.url
                        )
                    )
                }
            }
        } else if (remaining.none { it.isIncognito }) {
            viewModelScope.launch {
                cookieStore.clearIncognitoSession()
            }
        }

        if (remaining.isEmpty()) {
            _tabs.value = emptyList()
            openBlankNewTabPage(isIncognito = false)
        } else {
            _tabs.value = remaining
            if (_activeTabId.value == tabId) {
                val next = remaining.last()
                selectTab(next.id)
            }
        }
    }

    fun closeAllIncognitoTabs() {
        val incognitoIds = _tabs.value.filter { it.isIncognito }.map { it.id }
        incognitoIds.forEach { webViewPool.destroyTab(it) }
        val remaining = _tabs.value.filterNot { it.isIncognito }
        viewModelScope.launch {
            cookieStore.clearIncognitoSession()
        }
        if (remaining.isEmpty()) {
            _tabs.value = emptyList()
            openBlankNewTabPage(isIncognito = false)
        } else {
            _tabs.value = remaining
            if (remaining.none { it.id == _activeTabId.value }) {
                selectTab(remaining.last().id)
            }
        }
        emitToast("Closed private tabs and cleared session")
    }

    fun reopenRecentlyClosed(item: RecentlyClosedTabEntity) {
        viewModelScope.launch(Dispatchers.IO) {
            db.tabDao().deleteRecentlyClosed(item.id)
        }
        openNewTab(url = item.url, isIncognito = false, switchToTab = true)
    }

    fun clearRecentlyClosed() {
        viewModelScope.launch(Dispatchers.IO) {
            db.tabDao().clearRecentlyClosed(activeProfileId.value)
        }
    }

    fun createTabGroup(name: String, colorKey: String, assignTabId: String? = null) {
        val clean = name.trim()
        if (clean.isEmpty()) return
        viewModelScope.launch {
            val groupId = withContext(Dispatchers.IO) {
                db.tabDao().insertGroup(
                    TabGroupEntity(
                        profileId = activeProfileId.value,
                        name = clean,
                        colorKey = colorKey
                    )
                )
            }
            if (assignTabId != null) {
                assignTabToGroup(assignTabId, groupId)
            }
        }
    }

    fun renameTabGroup(group: TabGroupEntity, newName: String, newColorKey: String) {
        val clean = newName.trim()
        if (clean.isEmpty()) return
        viewModelScope.launch(Dispatchers.IO) {
            db.tabDao().updateGroup(group.copy(name = clean, colorKey = newColorKey))
        }
    }

    fun toggleGroupCollapsed(group: TabGroupEntity) {
        viewModelScope.launch(Dispatchers.IO) {
            db.tabDao().updateGroup(group.copy(isCollapsed = !group.isCollapsed))
        }
    }

    fun deleteTabGroup(groupId: Long) {
        _tabs.update { list -> list.map { if (it.groupId == groupId) it.copy(groupId = null) else it } }
        viewModelScope.launch(Dispatchers.IO) {
            db.tabDao().ungroupTabsInGroup(groupId)
            db.tabDao().deleteGroup(groupId)
        }
    }

    fun assignTabToGroup(tabId: String, groupId: Long?) {
        var updatedTab: BrowserTabState? = null
        updateTab(tabId) {
            val u = it.copy(groupId = if (it.isIncognito) null else groupId)
            updatedTab = u
            u
        }
        updatedTab?.let { if (!it.isIncognito) persistTab(it) }
    }

    // -------------------------------------------------------------------------
    // Navigation & Page Actions
    // -------------------------------------------------------------------------

    fun loadInputInActiveTab(rawInput: String) {
        val tab = activeTab() ?: return
        val resolved = UrlUtils.resolveInputToUrl(rawInput, settings.value.searchEngine)
        loadUrlInTab(tab.id, resolved)
    }

    fun loadUrlInTab(tabId: String, url: String) {
        val normalized = if (UrlUtils.isNewTabUrl(url)) UrlUtils.NEW_TAB_URL else url
        var updatedTab: BrowserTabState? = null
        updateTab(tabId) {
            val u = it.copy(
                url = normalized,
                title = if (UrlUtils.isNewTabUrl(normalized)) {
                    if (it.isIncognito) "Private Tab" else "New Tab"
                } else UrlUtils.extractHost(normalized),
                pageError = null,
                blockedAdsOnPage = 0
            )
            updatedTab = u
            u
        }
        updatedTab?.let { if (!it.isIncognito) persistTab(it) }

        if (UrlUtils.isNewTabUrl(normalized)) {
            webViewPool.destroyTab(tabId)
        } else {
            val wv = webViewPool.get(tabId)
            wv?.loadUrl(normalized)
        }
        _currentScreen.value = HydraScreen.BROWSER
    }

    fun goHomeInActiveTab() {
        val tab = activeTab() ?: return
        val customHome = settings.value.homePageUrl
        if (customHome.isNotBlank() && !tab.isIncognito) {
            loadUrlInTab(tab.id, UrlUtils.resolveInputToUrl(customHome, settings.value.searchEngine))
        } else {
            loadUrlInTab(tab.id, UrlUtils.NEW_TAB_URL)
        }
    }

    fun goBackInActiveTab(): Boolean {
        val tab = activeTab() ?: return false
        val wv = webViewPool.get(tab.id)
        if (wv != null && wv.canGoBack()) {
            wv.goBack()
            return true
        }
        return false
    }

    fun goForwardInActiveTab() {
        val tab = activeTab() ?: return
        webViewPool.get(tab.id)?.let { if (it.canGoForward()) it.goForward() }
    }

    fun reloadOrStopActiveTab() {
        val tab = activeTab() ?: return
        val wv = webViewPool.get(tab.id) ?: return
        if (tab.isLoading) {
            wv.stopLoading()
            updateTab(tab.id) { it.copy(isLoading = false, progress = 100) }
        } else {
            updateTab(tab.id) { it.copy(pageError = null) }
            wv.reload()
        }
    }

    fun toggleDesktopModeForActiveTab() {
        val tab = activeTab() ?: return
        val nextMode = !tab.isDesktopMode
        var updatedTab: BrowserTabState? = null
        updateTab(tab.id) {
            val u = it.copy(isDesktopMode = nextMode)
            updatedTab = u
            u
        }
        updatedTab?.let { if (!it.isIncognito) persistTab(it) }
        webViewPool.get(tab.id)?.let { wv ->
            webViewPool.applySettings(wv, settings.value, nextMode, tab.isIncognito)
            if (!UrlUtils.isNewTabUrl(tab.url)) {
                wv.reload()
            }
        }
        emitToast(if (nextMode) "Desktop site enabled" else "Mobile site enabled")
    }

    // Find in page
    fun openFindInPage() {
        _findState.value = FindInPageState(isVisible = true)
    }

    fun updateFindQuery(query: String) {
        _findState.update { it.copy(query = query) }
        val tab = activeTab() ?: return
        val wv = webViewPool.get(tab.id) ?: return
        if (query.isEmpty()) {
            wv.clearMatches()
            _findState.update { it.copy(activeOrdinal = 0, totalMatches = 0) }
        } else {
            wv.findAllAsync(query)
        }
    }

    fun findNext(forward: Boolean) {
        val tab = activeTab() ?: return
        webViewPool.get(tab.id)?.findNext(forward)
    }

    fun closeFindInPage() {
        val tab = activeTab()
        if (tab != null) {
            webViewPool.get(tab.id)?.clearMatches()
        }
        _findState.value = FindInPageState()
    }

    // -------------------------------------------------------------------------
    // MUST FIX 2: Shared Home Pins (home_pins across ALL profiles & tabs!)
    // -------------------------------------------------------------------------

    fun isUrlPinned(url: String?): Boolean {
        if (UrlUtils.isNewTabUrl(url)) return false
        val canonical = UrlUtils.canonicalUrlKey(url!!)
        return homePins.value.any { it.canonicalUrl == canonical }
    }

    fun togglePinCurrentPage() {
        val tab = activeTab() ?: return
        if (UrlUtils.isNewTabUrl(tab.url)) {
            openPinDialog(initialTitle = "", initialUrl = "")
            return
        }
        if (isUrlPinned(tab.url)) {
            unpinByUrl(tab.url)
        } else {
            pinPageImmediately(title = tab.title, rawUrl = tab.url)
        }
    }

    fun pinPageImmediately(title: String, rawUrl: String) {
        val normalizedUrl = UrlUtils.normalizePinUrl(rawUrl)
        if (normalizedUrl.isBlank()) return
        val canonical = UrlUtils.canonicalUrlKey(normalizedUrl)
        val resolvedTitle = title.trim().ifBlank { UrlUtils.deriveTitleFromUrl(normalizedUrl) }

        viewModelScope.launch(Dispatchers.IO) {
            val existing = db.homePinDao().findByCanonicalUrl(canonical)
            if (existing != null) {
                db.homePinDao().update(existing.copy(title = resolvedTitle, url = normalizedUrl))
            } else {
                val nextPos = db.homePinDao().getMaxPosition() + 1
                db.homePinDao().upsert(
                    HomePinEntity(
                        title = resolvedTitle,
                        url = normalizedUrl,
                        canonicalUrl = canonical,
                        position = nextPos
                    )
                )
            }
            emitToast("Pinned to home in all accounts")
        }
    }

    fun unpinByUrl(url: String) {
        val canonical = UrlUtils.canonicalUrlKey(url)
        viewModelScope.launch(Dispatchers.IO) {
            db.homePinDao().deleteByCanonicalUrl(canonical)
            emitToast("Unpinned from home")
        }
    }

    fun deleteHomePin(pinId: Long) {
        viewModelScope.launch(Dispatchers.IO) {
            db.homePinDao().deleteById(pinId)
            emitToast("Unpinned from home")
        }
    }

    fun openPinDialogForCurrentPage() {
        val tab = activeTab()
        val hasRealPage = tab != null && !UrlUtils.isNewTabUrl(tab.url)
        _pinDialogState.value = PinDialogState(
            isVisible = true,
            editingPinId = null,
            initialTitle = if (hasRealPage) tab.title else "",
            initialUrl = if (hasRealPage) tab.url else ""
        )
    }

    fun openPinDialog(editingPinId: Long? = null, initialTitle: String = "", initialUrl: String = "") {
        _pinDialogState.value = PinDialogState(
            isVisible = true,
            editingPinId = editingPinId,
            initialTitle = initialTitle,
            initialUrl = initialUrl
        )
    }

    fun dismissPinDialog() {
        _pinDialogState.value = PinDialogState()
    }

    /**
     * Explicitly takes titleInput (optional) and addressInput (website URL).
     * NEVER passes titleInput as URL!
     */
    fun savePinFromDialog(editingPinId: Long?, titleInput: String, addressInput: String): String? {
        val cleanAddress = addressInput.trim()
        if (cleanAddress.isEmpty()) {
            return "Please enter a website address"
        }
        val normalizedUrl = UrlUtils.normalizePinUrl(cleanAddress)
        val canonical = UrlUtils.canonicalUrlKey(normalizedUrl)
        val resolvedTitle = titleInput.trim().ifBlank { UrlUtils.deriveTitleFromUrl(normalizedUrl) }

        viewModelScope.launch(Dispatchers.IO) {
            if (editingPinId != null) {
                val all = db.homePinDao().getAllPins()
                val target = all.firstOrNull { it.id == editingPinId }
                if (target != null) {
                    // Delete potential duplicate canonical collision before update
                    all.firstOrNull { it.canonicalUrl == canonical && it.id != editingPinId }?.let {
                        db.homePinDao().deleteById(it.id)
                    }
                    db.homePinDao().update(
                        target.copy(
                            title = resolvedTitle,
                            url = normalizedUrl,
                            canonicalUrl = canonical
                        )
                    )
                    emitToast("Updated home pin")
                }
            } else {
                val existing = db.homePinDao().findByCanonicalUrl(canonical)
                if (existing != null) {
                    db.homePinDao().update(existing.copy(title = resolvedTitle, url = normalizedUrl))
                } else {
                    val nextPos = db.homePinDao().getMaxPosition() + 1
                    db.homePinDao().upsert(
                        HomePinEntity(
                            title = resolvedTitle,
                            url = normalizedUrl,
                            canonicalUrl = canonical,
                            position = nextPos
                        )
                    )
                }
                emitToast("Pinned to home in all accounts")
            }
        }
        dismissPinDialog()
        return null
    }

    fun reorderHomePin(pinId: Long, moveUp: Boolean) {
        val list = homePins.value.toMutableList()
        val index = list.indexOfFirst { it.id == pinId }
        if (index == -1) return
        val targetIndex = if (moveUp) index - 1 else index + 1
        if (targetIndex !in list.indices) return
        val item = list.removeAt(index)
        list.add(targetIndex, item)
        val reindexed = list.mapIndexed { pos, pin -> pin.copy(position = pos) }
        viewModelScope.launch(Dispatchers.IO) {
            db.homePinDao().updateAll(reindexed)
        }
    }

    // -------------------------------------------------------------------------
    // Bookmarks & History
    // -------------------------------------------------------------------------

    fun isUrlBookmarked(url: String?): Boolean {
        if (UrlUtils.isNewTabUrl(url)) return false
        return bookmarks.value.any { it.url == url }
    }

    fun toggleBookmarkCurrentPage() {
        val tab = activeTab() ?: return
        if (UrlUtils.isNewTabUrl(tab.url)) {
            emitToast("Open a webpage to bookmark it")
            return
        }
        val pid = activeProfileId.value
        viewModelScope.launch(Dispatchers.IO) {
            val existing = db.bookmarkDao().findByUrl(pid, tab.url)
            if (existing != null) {
                db.bookmarkDao().deleteById(existing.id)
                emitToast("Removed from bookmarks")
            } else {
                db.bookmarkDao().upsert(
                    BookmarkEntity(
                        profileId = pid,
                        title = tab.title.ifBlank { UrlUtils.deriveTitleFromUrl(tab.url) },
                        url = tab.url
                    )
                )
                emitToast("Saved to bookmarks")
            }
        }
    }

    fun addOrUpdateBookmark(id: Long?, title: String, rawUrl: String, folder: String = "General") {
        val url = UrlUtils.normalizePinUrl(rawUrl)
        if (url.isBlank()) return
        val resolvedTitle = title.trim().ifBlank { UrlUtils.deriveTitleFromUrl(url) }
        val pid = activeProfileId.value
        viewModelScope.launch(Dispatchers.IO) {
            if (id != null) {
                db.bookmarkDao().update(
                    BookmarkEntity(
                        id = id,
                        profileId = pid,
                        title = resolvedTitle,
                        url = url,
                        folder = folder.ifBlank { "General" }
                    )
                )
            } else {
                db.bookmarkDao().upsert(
                    BookmarkEntity(
                        profileId = pid,
                        title = resolvedTitle,
                        url = url,
                        folder = folder.ifBlank { "General" }
                    )
                )
            }
        }
    }

    fun deleteBookmark(id: Long) {
        viewModelScope.launch(Dispatchers.IO) { db.bookmarkDao().deleteById(id) }
    }

    private fun recordHistoryVisit(profileId: Long, title: String, url: String) {
        if (UrlUtils.isNewTabUrl(url)) return
        viewModelScope.launch(Dispatchers.IO) {
            val existing = db.historyDao().findByUrl(profileId, url)
            if (existing != null) {
                db.historyDao().upsert(
                    existing.copy(
                        title = title.ifBlank { existing.title },
                        visitCount = existing.visitCount + 1,
                        lastVisitedAt = System.currentTimeMillis()
                    )
                )
            } else {
                db.historyDao().upsert(
                    HistoryEntity(
                        profileId = profileId,
                        title = title.ifBlank { UrlUtils.extractHost(url) },
                        url = url,
                        visitCount = 1,
                        lastVisitedAt = System.currentTimeMillis()
                    )
                )
            }
        }
    }

    fun deleteHistoryItem(id: Long) {
        viewModelScope.launch(Dispatchers.IO) { db.historyDao().deleteById(id) }
    }

    fun clearHistory() {
        viewModelScope.launch(Dispatchers.IO) {
            db.historyDao().clearForProfile(activeProfileId.value)
            emitToast("Browsing history cleared")
        }
    }

    // -------------------------------------------------------------------------
    // MUST FIX 1: Downloads Management
    // -------------------------------------------------------------------------

    fun requestStartDownload(request: PendingDownloadRequest) {
        // On SDK < 29, MainActivity checks WRITE_EXTERNAL_STORAGE first and calls confirmAndEnqueueDownload
        _storagePermissionRequests.tryEmit(request)
    }

    fun dismissDownloadConfirmDialog() {
        _pendingDownloadConfirm.value = null
    }

    fun confirmAndEnqueueDownload(request: PendingDownloadRequest, customFileName: String? = null) {
        _pendingDownloadConfirm.value = null
        viewModelScope.launch(Dispatchers.IO) {
            val finalName = customFileName?.trim()?.takeIf { it.isNotBlank() } ?: request.suggestedFileName
            downloadCoordinator.enqueueDownload(
                url = request.url,
                suggestedFileName = finalName,
                contentDisposition = request.contentDisposition,
                mimeType = request.mimeType,
                contentLength = request.contentLength,
                userAgent = request.userAgent,
                cookies = request.cookies,
                referer = request.referer
            )
            emitToast("Downloading $finalName…")
        }
    }

    fun startDirectUrlDownload(rawUrl: String, customFileName: String = "") {
        val normalized = UrlUtils.normalizePinUrl(rawUrl)
        if (normalized.isBlank()) return
        val name = customFileName.trim().ifBlank {
            com.example.download.DownloadFilenameUtils.resolveFileName(normalized, null, null)
        }
        requestStartDownload(
            PendingDownloadRequest(
                url = normalized,
                suggestedFileName = name,
                contentDisposition = null,
                mimeType = null,
                contentLength = -1L,
                userAgent = HydraWebViewPool.MOBILE_USER_AGENT,
                cookies = "",
                referer = ""
            )
        )
    }

    fun retryDownload(downloadId: Long) {
        viewModelScope.launch(Dispatchers.IO) {
            downloadCoordinator.retryDownload(downloadId)
            emitToast("Retrying download…")
        }
    }

    fun cancelDownload(downloadId: Long) {
        viewModelScope.launch(Dispatchers.IO) {
            downloadCoordinator.cancelDownload(downloadId)
        }
    }

    fun deleteDownloadRecord(downloadId: Long) {
        viewModelScope.launch(Dispatchers.IO) {
            db.downloadDao().deleteById(downloadId)
        }
    }

    fun clearFinishedDownloads() {
        viewModelScope.launch(Dispatchers.IO) {
            db.downloadDao().clearFinished()
        }
    }

    // -------------------------------------------------------------------------
    // Userscripts
    // -------------------------------------------------------------------------

    fun toggleUserscript(script: UserscriptEntity) {
        viewModelScope.launch(Dispatchers.IO) {
            db.userscriptDao().update(script.copy(isEnabled = !script.isEnabled, updatedAt = System.currentTimeMillis()))
        }
    }

    fun saveUserscript(id: Long?, name: String, description: String, matchPattern: String, code: String) {
        val cleanName = name.trim()
        if (cleanName.isEmpty() || code.isBlank()) return
        viewModelScope.launch(Dispatchers.IO) {
            val entity = UserscriptEntity(
                id = id ?: 0L,
                name = cleanName,
                description = description.trim(),
                matchPattern = matchPattern.trim().ifBlank { "*" },
                code = code,
                isEnabled = true,
                isBuiltIn = false,
                updatedAt = System.currentTimeMillis()
            )
            if (id != null && id > 0L) {
                db.userscriptDao().update(entity)
            } else {
                db.userscriptDao().upsert(entity)
            }
            emitToast("Saved userscript $cleanName")
        }
    }

    fun deleteUserscript(id: Long) {
        viewModelScope.launch(Dispatchers.IO) {
            db.userscriptDao().deleteById(id)
        }
    }

    // -------------------------------------------------------------------------
    // WireGuard VPN
    // -------------------------------------------------------------------------

    fun saveVpnConfig(id: Long?, name: String, configText: String): String? {
        val cleanName = name.trim()
        if (cleanName.isEmpty()) return "Enter a tunnel name"
        val validation = vpnManager.validateConfig(configText)
        if (validation.isFailure) {
            return validation.exceptionOrNull()?.localizedMessage ?: "Invalid WireGuard config"
        }
        val endpoint = validation.getOrDefault("")
        viewModelScope.launch(Dispatchers.IO) {
            val savedId = db.vpnConfigDao().upsert(
                VpnConfigEntity(
                    id = id ?: 0L,
                    name = cleanName,
                    configText = configText.trim(),
                    endpoint = endpoint
                )
            )
            if (settings.value.activeVpnConfigId <= 0L) {
                settingsStore.setActiveVpnConfigId(savedId)
            }
            emitToast("Saved WireGuard config $cleanName")
        }
        return null
    }

    fun selectActiveVpnConfig(configId: Long) {
        viewModelScope.launch { settingsStore.setActiveVpnConfigId(configId) }
    }

    fun deleteVpnConfig(configId: Long) {
        viewModelScope.launch(Dispatchers.IO) {
            if (vpnUiState.value.activeConfigId == configId && vpnManager.isVpnConnected()) {
                vpnManager.disconnect()
            }
            db.vpnConfigDao().deleteById(configId)
        }
    }

    fun connectVpn(config: VpnConfigEntity) {
        viewModelScope.launch {
            settingsStore.setActiveVpnConfigId(config.id)
            val result = vpnManager.connect(config)
            if (result.isSuccess) {
                emitToast("WireGuard VPN connected (${config.name})")
            } else {
                emitToast("VPN failed: ${result.exceptionOrNull()?.localizedMessage ?: "Unknown error"}")
            }
        }
    }

    fun disconnectVpn() {
        viewModelScope.launch {
            vpnManager.disconnect()
            emitToast("WireGuard VPN disconnected")
        }
    }

    // -------------------------------------------------------------------------
    // Settings Mutators
    // -------------------------------------------------------------------------

    fun setThemeMode(mode: AppThemeMode) = viewModelScope.launch { settingsStore.setThemeMode(mode) }
    fun setSearchEngine(engine: SearchEngine) = viewModelScope.launch { settingsStore.setSearchEngine(engine) }
    fun setHomePageUrl(url: String) = viewModelScope.launch { settingsStore.setHomePageUrl(url) }
    fun setDarkWebsites(enabled: Boolean) = viewModelScope.launch {
        settingsStore.setDarkWebsites(enabled)
        activeTab()?.id?.let { id ->
            webViewPool.get(id)?.let { UserscriptEngine.applyDarkWebsiteFallbackCss(it, enabled) }
        }
    }
    fun setBlockPopups(enabled: Boolean) = viewModelScope.launch { settingsStore.setBlockPopups(enabled) }
    fun setJavascriptEnabled(enabled: Boolean) = viewModelScope.launch { settingsStore.setJavascriptEnabled(enabled) }
    fun setBlockThirdPartyCookies(enabled: Boolean) = viewModelScope.launch { settingsStore.setBlockThirdPartyCookies(enabled) }
    fun setDesktopModeDefault(enabled: Boolean) = viewModelScope.launch { settingsStore.setDesktopModeDefault(enabled) }
    fun setPullToRefresh(enabled: Boolean) = viewModelScope.launch { settingsStore.setPullToRefresh(enabled) }
    fun setTextZoom(zoom: Int) = viewModelScope.launch { settingsStore.setTextZoom(zoom) }
    fun setAskBeforeDownload(enabled: Boolean) = viewModelScope.launch { settingsStore.setAskBeforeDownload(enabled) }
    fun setAdBlockEnabled(enabled: Boolean) = viewModelScope.launch { settingsStore.setAdBlockEnabled(enabled) }
    fun setUserscriptsEnabled(enabled: Boolean) = viewModelScope.launch { settingsStore.setUserscriptsEnabled(enabled) }
    fun setVpnAutoConnect(enabled: Boolean) = viewModelScope.launch { settingsStore.setVpnAutoConnect(enabled) }
    fun setVpnKillSwitch(enabled: Boolean) = viewModelScope.launch { settingsStore.setVpnKillSwitch(enabled) }

    // -------------------------------------------------------------------------
    // Helpers
    // -------------------------------------------------------------------------

    private fun updateTab(tabId: String, transform: (BrowserTabState) -> BrowserTabState) {
        _tabs.update { list -> list.map { if (it.id == tabId) transform(it) else it } }
    }

    private fun persistTab(tab: BrowserTabState) {
        if (tab.isIncognito) return
        val position = _tabs.value.filterNot { it.isIncognito }.indexOfFirst { it.id == tab.id }.coerceAtLeast(0)
        viewModelScope.launch(Dispatchers.IO) {
            db.tabDao().upsertTab(
                SavedTabEntity(
                    id = tab.id,
                    profileId = tab.profileId,
                    title = tab.title,
                    url = tab.url,
                    groupId = tab.groupId,
                    isDesktopMode = tab.isDesktopMode,
                    position = position,
                    lastAccessedAt = System.currentTimeMillis()
                )
            )
        }
    }

    override fun onCleared() {
        webViewPool.destroyAll()
        super.onCleared()
    }
}
