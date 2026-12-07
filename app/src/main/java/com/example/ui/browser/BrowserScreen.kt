package com.example.ui.browser

import android.view.ViewGroup
import android.widget.FrameLayout
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.BookmarkBorder
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.DarkMode
import androidx.compose.material.icons.filled.DesktopWindows
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.FindInPage
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.LightMode
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.VpnKey
import androidx.compose.material.icons.outlined.CollectionsBookmark
import androidx.compose.material.icons.outlined.PushPin
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.browser.BrowserTabState
import com.example.browser.FindInPageState
import com.example.browser.HydraScreen
import com.example.browser.HydraWebViewPool
import com.example.browser.WebViewEventCallbacks
import com.example.data.BookmarkEntity
import com.example.data.BrowserSettings
import com.example.data.HistoryEntity
import com.example.data.HomePinEntity
import com.example.data.ProfileEntity
import com.example.data.UrlUtils
import com.example.ui.theme.AppThemeMode
import com.example.ui.theme.HydraTheme
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.ProfileColorToken
import com.example.vpn.VpnConnectionState
import com.example.vpn.VpnUiState

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun BrowserScreen(
    activeTab: BrowserTabState?,
    tabCount: Int,
    settings: BrowserSettings,
    activeProfile: ProfileEntity?,
    vpnUiState: VpnUiState,
    isKillSwitchBlocking: Boolean,
    blockedAdsCount: Int,
    homePins: List<HomePinEntity>,
    mostVisited: List<HistoryEntity>,
    bookmarks: List<BookmarkEntity>,
    findState: FindInPageState,
    isCurrentPagePinned: Boolean,
    isCurrentPageBookmarked: Boolean,
    webViewPool: HydraWebViewPool,
    webViewCallbacks: WebViewEventCallbacks,
    onSubmitUrl: (String) -> Unit,
    onOpenUrl: (String) -> Unit,
    onBack: () -> Unit,
    onForward: () -> Unit,
    onHome: () -> Unit,
    onReloadOrStop: () -> Unit,
    onOpenNewTab: (Boolean) -> Unit,
    onNavigate: (HydraScreen) -> Unit,
    onOpenProfilesSheet: () -> Unit,
    onTogglePinCurrentPage: () -> Unit,
    onOpenPinDialog: () -> Unit,
    onEditPin: (HomePinEntity) -> Unit,
    onDeletePin: (Long) -> Unit,
    onToggleBookmark: () -> Unit,
    onToggleDesktopMode: () -> Unit,
    onOpenFindInPage: () -> Unit,
    onUpdateFindQuery: (String) -> Unit,
    onFindNext: (Boolean) -> Unit,
    onCloseFindInPage: () -> Unit,
    onShareCurrentPage: () -> Unit,
    onSaveCurrentPageAsPdf: () -> Unit,
    onToggleAdBlock: () -> Unit,
    onToggleUserscripts: () -> Unit,
    onToggleAppTheme: () -> Unit,
    onDisableKillSwitch: () -> Unit
) {
    val extended = HydraTheme.extendedColors
    val isDark = extended.isDark
    val isIncognito = activeTab?.isIncognito == true
    val isWebpageOpen = activeTab != null && !UrlUtils.isNewTabUrl(activeTab.url)

    var showMenuSheet by remember { mutableStateOf(false) }
    var isAddressBarFocused by remember { mutableStateOf(false) }
    var addressText by remember(activeTab?.id, activeTab?.url) {
        mutableStateOf(
            if (activeTab == null || UrlUtils.isNewTabUrl(activeTab.url)) "" else activeTab.url
        )
    }
    val focusManager = LocalFocusManager.current

    LaunchedEffect(activeTab?.url, isAddressBarFocused) {
        if (!isAddressBarFocused) {
            addressText = if (activeTab == null || UrlUtils.isNewTabUrl(activeTab.url)) {
                ""
            } else {
                activeTab.url
            }
        }
    }

    val topBarContainer = if (isIncognito) extended.incognitoBar else MaterialTheme.colorScheme.surface
    val topBarContent = if (isIncognito) extended.incognitoOnBar else MaterialTheme.colorScheme.onSurface
    val profileColor = ProfileColorToken.fromKey(activeProfile?.colorKey).resolve(isDark)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
    ) {
        // Top Omnibox / Address Bar
        Surface(
            color = topBarContainer,
            contentColor = topBarContent,
            tonalElevation = 2.dp
        ) {
            Column(modifier = Modifier.statusBarsPadding()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    // Profile or Incognito avatar button
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(
                                if (isIncognito) MaterialTheme.colorScheme.tertiary.copy(alpha = 0.25f)
                                else profileColor.copy(alpha = 0.18f)
                            )
                            .clickable { onOpenProfilesSheet() }
                            .testTag("omnibox_profile_button"),
                        contentAlignment = Alignment.Center
                    ) {
                        if (isIncognito) {
                            Icon(
                                imageVector = Icons.Outlined.VisibilityOff,
                                contentDescription = "Private mode",
                                tint = extended.incognitoOnBar,
                                modifier = Modifier.size(18.dp)
                            )
                        } else {
                            Text(
                                text = activeProfile?.name?.firstOrNull()?.uppercase() ?: "H",
                                style = MaterialTheme.typography.titleSmall,
                                color = profileColor
                            )
                        }
                    }

                    // Address input pill
                    Surface(
                        shape = RoundedCornerShape(24.dp),
                        color = if (isIncognito) {
                            MaterialTheme.colorScheme.surface.copy(alpha = 0.16f)
                        } else {
                            MaterialTheme.colorScheme.surfaceVariant
                        },
                        border = if (isAddressBarFocused) {
                            BorderStroke(1.5.dp, MaterialTheme.colorScheme.primary)
                        } else null,
                        modifier = Modifier
                            .weight(1f)
                            .height(42.dp)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(horizontal = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = when {
                                    !isWebpageOpen -> Icons.Default.Search
                                    UrlUtils.isSecureUrl(activeTab.url) -> Icons.Default.Lock
                                    else -> Icons.Default.Public
                                },
                                contentDescription = null,
                                tint = when {
                                    isWebpageOpen && UrlUtils.isSecureUrl(activeTab.url) -> extended.success
                                    isIncognito -> extended.incognitoOnBar.copy(alpha = 0.8f)
                                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                                },
                                modifier = Modifier.size(16.dp)
                            )

                            Box(modifier = Modifier.weight(1f)) {
                                if (addressText.isEmpty()) {
                                    Text(
                                        text = "Search or enter address",
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = if (isIncognito) {
                                            extended.incognitoOnBar.copy(alpha = 0.65f)
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        },
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                BasicTextField(
                                    value = if (isAddressBarFocused) addressText else (
                                        if (isWebpageOpen) UrlUtils.extractHost(activeTab.url) else ""
                                        ),
                                    onValueChange = { addressText = it },
                                    singleLine = true,
                                    textStyle = TextStyle(
                                        fontFamily = if (isAddressBarFocused) JetBrainsMonoFontFamily else MaterialTheme.typography.bodyMedium.fontFamily,
                                        fontSize = 14.sp,
                                        color = topBarContent
                                    ),
                                    cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go),
                                    keyboardActions = KeyboardActions(
                                        onGo = {
                                            if (addressText.isNotBlank()) {
                                                onSubmitUrl(addressText)
                                                focusManager.clearFocus()
                                            }
                                        }
                                    ),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .onFocusChanged { fs ->
                                            isAddressBarFocused = fs.isFocused
                                            if (fs.isFocused && isWebpageOpen) {
                                                addressText = activeTab.url
                                            }
                                        }
                                        .testTag("omnibox_url_input")
                                )
                            }

                            if (isAddressBarFocused && addressText.isNotEmpty()) {
                                IconButton(
                                    onClick = { addressText = "" },
                                    modifier = Modifier.size(28.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Close,
                                        contentDescription = "Clear address",
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                            } else if (isWebpageOpen) {
                                IconButton(
                                    onClick = onReloadOrStop,
                                    modifier = Modifier
                                        .size(28.dp)
                                        .testTag("omnibox_reload_button")
                                ) {
                                    Icon(
                                        imageVector = if (activeTab.isLoading) Icons.Default.Close else Icons.Default.Refresh,
                                        contentDescription = if (activeTab.isLoading) "Stop loading" else "Reload",
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }

                    // VPN status icon
                    IconButton(
                        onClick = { onNavigate(HydraScreen.VPN) },
                        modifier = Modifier
                            .size(40.dp)
                            .testTag("omnibox_vpn_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.VpnKey,
                            contentDescription = "WireGuard VPN",
                            tint = when {
                                isKillSwitchBlocking -> extended.warning
                                vpnUiState.state == VpnConnectionState.CONNECTED -> extended.success
                                else -> topBarContent.copy(alpha = 0.72f)
                            },
                            modifier = Modifier.size(20.dp)
                        )
                    }

                    // Menu button
                    IconButton(
                        onClick = { showMenuSheet = true },
                        modifier = Modifier
                            .size(40.dp)
                            .testTag("browser_menu_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.MoreVert,
                            contentDescription = "Browser menu",
                            tint = topBarContent
                        )
                    }
                }

                // Loading progress indicator
                if (activeTab != null && isWebpageOpen && activeTab.isLoading) {
                    LinearProgressIndicator(
                        progress = { (activeTab.progress.coerceIn(5, 100)) / 100f },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(2.5.dp),
                        color = MaterialTheme.colorScheme.primary,
                        trackColor = MaterialTheme.colorScheme.surfaceVariant
                    )
                } else {
                    HorizontalDivider(
                        thickness = 0.5.dp,
                        color = MaterialTheme.colorScheme.outlineVariant
                    )
                }
            }
        }

        // Find in page bar
        AnimatedVisibility(visible = findState.isVisible && isWebpageOpen) {
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainer,
                tonalElevation = 3.dp
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.FindInPage,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                    BasicTextField(
                        value = findState.query,
                        onValueChange = onUpdateFindQuery,
                        singleLine = true,
                        textStyle = MaterialTheme.typography.bodyMedium.copy(
                            color = MaterialTheme.colorScheme.onSurface
                        ),
                        cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("find_in_page_input")
                    )
                    Text(
                        text = if (findState.totalMatches > 0) {
                            "${findState.activeOrdinal + 1}/${findState.totalMatches}"
                        } else {
                            "0/0"
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    IconButton(onClick = { onFindNext(false) }, modifier = Modifier.size(36.dp)) {
                        Icon(Icons.Default.KeyboardArrowUp, contentDescription = "Previous match")
                    }
                    IconButton(onClick = { onFindNext(true) }, modifier = Modifier.size(36.dp)) {
                        Icon(Icons.Default.KeyboardArrowDown, contentDescription = "Next match")
                    }
                    IconButton(onClick = onCloseFindInPage, modifier = Modifier.size(36.dp)) {
                        Icon(Icons.Default.Close, contentDescription = "Close find")
                    }
                }
            }
        }

        // Main Content Viewport (New Tab Page vs Live WebView vs VPN Kill Switch Screen)
        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            when {
                activeTab == null || !isWebpageOpen -> {
                    NewTabPage(
                        isIncognito = isIncognito,
                        settings = settings,
                        activeProfile = activeProfile,
                        vpnUiState = vpnUiState,
                        blockedAdsCount = blockedAdsCount,
                        homePins = homePins,
                        mostVisited = mostVisited,
                        bookmarks = bookmarks,
                        onSearchSubmit = onSubmitUrl,
                        onOpenUrl = onOpenUrl,
                        onOpenPinDialog = onOpenPinDialog,
                        onManagePins = { onNavigate(HydraScreen.MANAGE_HOME_PINS) },
                        onEditPin = onEditPin,
                        onDeletePin = onDeletePin,
                        onOpenVpn = { onNavigate(HydraScreen.VPN) },
                        onOpenLibrary = { onNavigate(HydraScreen.LIBRARY) },
                        onOpenProfiles = onOpenProfilesSheet
                    )
                }

                isKillSwitchBlocking -> {
                    KillSwitchBlockedView(
                        onOpenVpn = { onNavigate(HydraScreen.VPN) },
                        onDisableKillSwitch = onDisableKillSwitch
                    )
                }

                else -> {
                    val webContent: @Composable () -> Unit = {
                        Box(modifier = Modifier.fillMaxSize()) {
                            AndroidView(
                                factory = { ctx ->
                                    FrameLayout(ctx).apply {
                                        layoutParams = ViewGroup.LayoutParams(
                                            ViewGroup.LayoutParams.MATCH_PARENT,
                                            ViewGroup.LayoutParams.MATCH_PARENT
                                        )
                                    }
                                },
                                update = { container ->
                                    val wv = webViewPool.getOrCreate(activeTab, webViewCallbacks)
                                    if (wv.parent !== container) {
                                        (wv.parent as? ViewGroup)?.removeView(wv)
                                        container.removeAllViews()
                                        container.addView(
                                            wv,
                                            FrameLayout.LayoutParams(
                                                ViewGroup.LayoutParams.MATCH_PARENT,
                                                ViewGroup.LayoutParams.MATCH_PARENT
                                            )
                                        )
                                    }
                                },
                                modifier = Modifier.fillMaxSize()
                            )

                            // Inline page error banner if loading failed
                            val err = activeTab.pageError
                            if (!err.isNullOrBlank()) {
                                Surface(
                                    color = MaterialTheme.colorScheme.errorContainer,
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier
                                        .align(Alignment.BottomCenter)
                                        .fillMaxWidth()
                                        .padding(12.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Text(
                                            text = err,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onErrorContainer,
                                            modifier = Modifier.weight(1f)
                                        )
                                        TextButton(onClick = onReloadOrStop) {
                                            Text("Retry")
                                        }
                                    }
                                }
                            }
                        }
                    }

                    if (settings.pullToRefresh) {
                        PullToRefreshBox(
                            isRefreshing = activeTab.isLoading && activeTab.progress < 90,
                            onRefresh = onReloadOrStop,
                            modifier = Modifier.fillMaxSize()
                        ) {
                            webContent()
                        }
                    } else {
                        webContent()
                    }
                }
            }
        }

        // Bottom Browser Navigation Bar (safe for gesture pill & 3-button nav)
        Surface(
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 4.dp
        ) {
            Column(modifier = Modifier.navigationBarsPadding()) {
                HorizontalDivider(thickness = 0.5.dp, color = MaterialTheme.colorScheme.outlineVariant)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp)
                        .padding(horizontal = 8.dp),
                    horizontalArrangement = Arrangement.SpaceAround,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    IconButton(
                        onClick = onBack,
                        enabled = activeTab?.canGoBack == true,
                        modifier = Modifier.testTag("nav_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Back"
                        )
                    }
                    IconButton(
                        onClick = onForward,
                        enabled = activeTab?.canGoForward == true,
                        modifier = Modifier.testTag("nav_forward_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                            contentDescription = "Forward"
                        )
                    }
                    IconButton(
                        onClick = onHome,
                        modifier = Modifier.testTag("nav_home_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Home,
                            contentDescription = "Home"
                        )
                    }
                    // Tab count button
                    IconButton(
                        onClick = { onNavigate(HydraScreen.TABS) },
                        modifier = Modifier.testTag("nav_tabs_button")
                    ) {
                        Surface(
                            shape = RoundedCornerShape(7.dp),
                            border = BorderStroke(1.8.dp, MaterialTheme.colorScheme.onSurface),
                            color = MaterialTheme.colorScheme.surface,
                            modifier = Modifier.size(24.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = if (tabCount > 99) ":D" else tabCount.toString(),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                    IconButton(
                        onClick = { onNavigate(HydraScreen.DOWNLOADS) },
                        modifier = Modifier.testTag("nav_downloads_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Download,
                            contentDescription = "Downloads"
                        )
                    }
                }
            }
        }
    }

    // Browser Menu Bottom Sheet
    if (showMenuSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showMenuSheet = false },
            sheetState = sheetState,
            containerColor = MaterialTheme.colorScheme.surface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .padding(bottom = 24.dp)
            ) {
                // Top quick action icon row
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    QuickMenuCircleAction(
                        icon = if (isCurrentPageBookmarked) Icons.Default.Bookmark else Icons.Default.BookmarkBorder,
                        label = if (isCurrentPageBookmarked) "Bookmarked" else "Bookmark",
                        active = isCurrentPageBookmarked,
                        onClick = {
                            showMenuSheet = false
                            onToggleBookmark()
                        }
                    )
                    QuickMenuCircleAction(
                        icon = if (isCurrentPagePinned) Icons.Default.PushPin else Icons.Outlined.PushPin,
                        label = if (isCurrentPagePinned) "Unpin" else "Pin",
                        active = isCurrentPagePinned,
                        onClick = {
                            showMenuSheet = false
                            onTogglePinCurrentPage()
                        }
                    )
                    QuickMenuCircleAction(
                        icon = Icons.Default.Share,
                        label = "Share",
                        active = false,
                        onClick = {
                            showMenuSheet = false
                            onShareCurrentPage()
                        }
                    )
                    QuickMenuCircleAction(
                        icon = if (isDark) Icons.Default.LightMode else Icons.Default.DarkMode,
                        label = if (isDark) "Light UI" else "Dark UI",
                        active = settings.themeMode == AppThemeMode.DARK,
                        onClick = {
                            onToggleAppTheme()
                        }
                    )
                }

                Spacer(Modifier.height(10.dp))

                // Quick feature toggle chips
                FlowRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    FilterChip(
                        selected = settings.adBlockEnabled,
                        onClick = onToggleAdBlock,
                        label = { Text("Ad-block ($blockedAdsCount)") },
                        leadingIcon = { Icon(Icons.Default.Shield, null, Modifier.size(16.dp)) },
                        modifier = Modifier.testTag("menu_adblock_chip")
                    )
                    FilterChip(
                        selected = settings.userscriptsEnabled,
                        onClick = onToggleUserscripts,
                        label = { Text("Userscripts") },
                        leadingIcon = { Icon(Icons.Default.Code, null, Modifier.size(16.dp)) },
                        modifier = Modifier.testTag("menu_userscripts_chip")
                    )
                    FilterChip(
                        selected = activeTab?.isDesktopMode == true,
                        onClick = {
                            showMenuSheet = false
                            onToggleDesktopMode()
                        },
                        label = { Text("Desktop site") },
                        leadingIcon = { Icon(Icons.Default.DesktopWindows, null, Modifier.size(16.dp)) },
                        modifier = Modifier.testTag("menu_desktop_chip")
                    )
                }

                Spacer(Modifier.height(8.dp))
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                // MUST FIX 2: Explicit Pin to home / Unpin from home on any open webpage
                if (isWebpageOpen) {
                    MenuSheetRow(
                        icon = if (isCurrentPagePinned) Icons.Default.PushPin else Icons.Outlined.PushPin,
                        title = if (isCurrentPagePinned) "Unpin from home" else "Pin to home",
                        subtitle = if (isCurrentPagePinned) {
                            "Remove this page from shared home pins"
                        } else {
                            "Pin immediately to home in all accounts"
                        },
                        tag = "menu_pin_toggle_item",
                        onClick = {
                            showMenuSheet = false
                            onTogglePinCurrentPage()
                        }
                    )
                }

                MenuSheetRow(
                    icon = Icons.Default.Add,
                    title = "Pin webpage…",
                    subtitle = if (isWebpageOpen) "Customize title & address before pinning" else "Add any website to shared home pins",
                    tag = "menu_pin_dialog_item",
                    onClick = {
                        showMenuSheet = false
                        onOpenPinDialog()
                    }
                )
                MenuSheetRow(
                    icon = Icons.Default.Tune,
                    title = "Manage home pins",
                    subtitle = "${homePins.size} shared pinned website(s)",
                    tag = "menu_manage_pins_item",
                    onClick = {
                        showMenuSheet = false
                        onNavigate(HydraScreen.MANAGE_HOME_PINS)
                    }
                )

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                MenuSheetRow(
                    icon = Icons.Default.Add,
                    title = "New tab",
                    tag = "menu_new_tab_item",
                    onClick = {
                        showMenuSheet = false
                        onOpenNewTab(false)
                    }
                )
                MenuSheetRow(
                    icon = Icons.Outlined.VisibilityOff,
                    title = "New private incognito tab",
                    tag = "menu_new_incognito_item",
                    onClick = {
                        showMenuSheet = false
                        onOpenNewTab(true)
                    }
                )

                if (isWebpageOpen) {
                    MenuSheetRow(
                        icon = Icons.Default.FindInPage,
                        title = "Find in page",
                        tag = "menu_find_in_page_item",
                        onClick = {
                            showMenuSheet = false
                            onOpenFindInPage()
                        }
                    )
                    MenuSheetRow(
                        icon = Icons.Default.PictureAsPdf,
                        title = "Save as PDF",
                        tag = "menu_save_pdf_item",
                        onClick = {
                            showMenuSheet = false
                            onSaveCurrentPageAsPdf()
                        }
                    )
                }

                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                MenuSheetRow(
                    icon = Icons.Outlined.CollectionsBookmark,
                    title = "Bookmarks & History",
                    tag = "menu_library_item",
                    onClick = {
                        showMenuSheet = false
                        onNavigate(HydraScreen.LIBRARY)
                    }
                )
                MenuSheetRow(
                    icon = Icons.Default.Download,
                    title = "Downloads",
                    subtitle = "Downloads/SecureBrowser",
                    tag = "menu_downloads_item",
                    onClick = {
                        showMenuSheet = false
                        onNavigate(HydraScreen.DOWNLOADS)
                    }
                )
                MenuSheetRow(
                    icon = Icons.Default.VpnKey,
                    title = "WireGuard VPN",
                    subtitle = when (vpnUiState.state) {
                        VpnConnectionState.CONNECTED -> "Connected • ${vpnUiState.activeConfigName.orEmpty()}"
                        VpnConnectionState.CONNECTING -> "Connecting…"
                        else -> if (settings.vpnKillSwitch) "Disconnected (Kill switch armed)" else "Disconnected"
                    },
                    tag = "menu_vpn_item",
                    onClick = {
                        showMenuSheet = false
                        onNavigate(HydraScreen.VPN)
                    }
                )
                MenuSheetRow(
                    icon = Icons.Default.Code,
                    title = "Userscript extensions",
                    tag = "menu_extensions_item",
                    onClick = {
                        showMenuSheet = false
                        onNavigate(HydraScreen.EXTENSIONS)
                    }
                )
                MenuSheetRow(
                    icon = Icons.Default.Person,
                    title = "Switch profile",
                    subtitle = "Active: ${activeProfile?.name ?: "Personal"}",
                    tag = "menu_profiles_item",
                    onClick = {
                        showMenuSheet = false
                        onOpenProfilesSheet()
                    }
                )
                MenuSheetRow(
                    icon = Icons.Default.Settings,
                    title = "Settings",
                    tag = "menu_settings_item",
                    onClick = {
                        showMenuSheet = false
                        onNavigate(HydraScreen.SETTINGS)
                    }
                )
            }
        }
    }
}

@Composable
private fun QuickMenuCircleAction(
    icon: ImageVector,
    label: String,
    active: Boolean,
    onClick: () -> Unit
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(4.dp),
        modifier = Modifier
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 6.dp)
    ) {
        Box(
            modifier = Modifier
                .size(44.dp)
                .clip(CircleShape)
                .background(
                    if (active) MaterialTheme.colorScheme.primaryContainer
                    else MaterialTheme.colorScheme.surfaceContainerHigh
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = label,
                tint = if (active) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.size(20.dp)
            )
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}

@Composable
private fun MenuSheetRow(
    icon: ImageVector,
    title: String,
    subtitle: String? = null,
    tag: String,
    onClick: () -> Unit
) {
    ListItem(
        headlineContent = { Text(title, style = MaterialTheme.typography.bodyLarge) },
        supportingContent = subtitle?.let { { Text(it, style = MaterialTheme.typography.bodySmall) } },
        leadingContent = {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary
            )
        },
        colors = ListItemDefaults.colors(containerColor = MaterialTheme.colorScheme.surface),
        modifier = Modifier
            .clickable(onClick = onClick)
            .testTag(tag)
    )
}

@Composable
private fun KillSwitchBlockedView(
    onOpenVpn: () -> Unit,
    onDisableKillSwitch: () -> Unit
) {
    val extended = HydraTheme.extendedColors
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(28.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(64.dp)
                    .clip(CircleShape)
                    .background(extended.warningContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.VpnKey,
                    contentDescription = null,
                    tint = extended.onWarningContainer,
                    modifier = Modifier.size(32.dp)
                )
            }
            Text(
                text = "VPN Kill Switch Active",
                style = MaterialTheme.typography.headlineSmall
            )
            Text(
                text = "All browser network traffic and downloads are blocked because the WireGuard VPN tunnel is disconnected while Kill Switch is enabled.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(6.dp))
            Button(onClick = onOpenVpn) {
                Text("Open WireGuard VPN")
            }
            OutlinedButton(onClick = onDisableKillSwitch) {
                Text("Disable Kill Switch")
            }
        }
    }
}
