package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.BrowserSettings
import com.example.data.SearchEngine
import com.example.ui.theme.AppThemeMode
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    settings: BrowserSettings,
    onBack: () -> Unit,
    onThemeModeChange: (AppThemeMode) -> Unit,
    onSearchEngineChange: (SearchEngine) -> Unit,
    onHomePageChange: (String) -> Unit,
    onDarkWebsitesChange: (Boolean) -> Unit,
    onBlockPopupsChange: (Boolean) -> Unit,
    onJavascriptChange: (Boolean) -> Unit,
    onBlockThirdPartyCookiesChange: (Boolean) -> Unit,
    onDesktopModeDefaultChange: (Boolean) -> Unit,
    onPullToRefreshChange: (Boolean) -> Unit,
    onTextZoomChange: (Int) -> Unit,
    onAskBeforeDownloadChange: (Boolean) -> Unit,
    onAdBlockChange: (Boolean) -> Unit,
    onUserscriptsChange: (Boolean) -> Unit,
    onOpenVpn: () -> Unit,
    onOpenExtensions: () -> Unit,
    onOpenManagePins: () -> Unit
) {
    BackHandler(onBack = onBack)
    var showSearchEngineDialog by remember { mutableStateOf(false) }
    var showHomePageDialog by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Settings") },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("settings_back_button")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.surface)
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .padding(innerPadding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Appearance & Theme (MUST FIX 3)
            item {
                SettingsSectionCard(title = "Appearance & Theme") {
                    Column(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text("App theme", style = MaterialTheme.typography.titleSmall)
                        Text(
                            "Applies a consistent light or dark theme across the entire browser UI.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                            AppThemeMode.entries.forEachIndexed { index, mode ->
                                SegmentedButton(
                                    selected = settings.themeMode == mode,
                                    onClick = { onThemeModeChange(mode) },
                                    shape = SegmentedButtonDefaults.itemShape(index, AppThemeMode.entries.size),
                                    modifier = Modifier.testTag("theme_mode_${mode.key}")
                                ) {
                                    Text(mode.label.substringBefore(" "))
                                }
                            }
                        }
                    }

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    SettingsSwitchRow(
                        title = "Dark websites",
                        subtitle = "Apply algorithmic darkening to web page content",
                        checked = settings.darkWebsites,
                        tag = "setting_dark_websites",
                        onCheckedChange = onDarkWebsitesChange
                    )

                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

                    Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("Text zoom", style = MaterialTheme.typography.titleSmall)
                            Text(
                                "${settings.textZoom}%",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        Slider(
                            value = settings.textZoom.toFloat(),
                            onValueChange = { onTextZoomChange((it / 10f).roundToInt() * 10) },
                            valueRange = 50f..200f,
                            steps = 14,
                            modifier = Modifier.testTag("setting_text_zoom_slider")
                        )
                    }
                }
            }

            // General & Browsing
            item {
                SettingsSectionCard(title = "Browsing") {
                    SettingsNavRow(
                        title = "Search engine",
                        subtitle = settings.searchEngine.displayName,
                        tag = "setting_search_engine",
                        onClick = { showSearchEngineDialog = true }
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    SettingsNavRow(
                        title = "Home page",
                        subtitle = settings.homePageUrl.ifBlank { "Hydra New Tab Page" },
                        tag = "setting_home_page",
                        onClick = { showHomePageDialog = true }
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    SettingsNavRow(
                        title = "Manage home pins",
                        subtitle = "Edit shared pinned websites shown across all profiles",
                        tag = "setting_manage_pins",
                        onClick = onOpenManagePins
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    SettingsSwitchRow(
                        title = "Desktop mode by default",
                        subtitle = "Request desktop versions of websites for new tabs",
                        checked = settings.desktopModeDefault,
                        tag = "setting_desktop_mode",
                        onCheckedChange = onDesktopModeDefaultChange
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    SettingsSwitchRow(
                        title = "Pull-to-refresh",
                        subtitle = "Swipe down on webpages to reload",
                        checked = settings.pullToRefresh,
                        tag = "setting_pull_to_refresh",
                        onCheckedChange = onPullToRefreshChange
                    )
                }
            }

            // Privacy, Security & Shield
            item {
                SettingsSectionCard(title = "Privacy & Security") {
                    SettingsSwitchRow(
                        title = "Ad-blocking",
                        subtitle = "Block ad networks, trackers, and analytics scripts",
                        checked = settings.adBlockEnabled,
                        tag = "setting_ad_block",
                        onCheckedChange = onAdBlockChange
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    SettingsSwitchRow(
                        title = "Userscript extensions",
                        subtitle = "Run enabled JavaScript extensions on matching pages",
                        checked = settings.userscriptsEnabled,
                        tag = "setting_userscripts",
                        onCheckedChange = onUserscriptsChange
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    SettingsSwitchRow(
                        title = "Block popups",
                        subtitle = "Prevent websites from opening unrequested popup windows",
                        checked = settings.blockPopups,
                        tag = "setting_block_popups",
                        onCheckedChange = onBlockPopupsChange
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    SettingsSwitchRow(
                        title = "JavaScript",
                        subtitle = "Allow websites to run JavaScript",
                        checked = settings.javascriptEnabled,
                        tag = "setting_javascript",
                        onCheckedChange = onJavascriptChange
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    SettingsSwitchRow(
                        title = "Block third-party cookies",
                        subtitle = "Restrict cross-site tracking cookies in WebView",
                        checked = settings.blockThirdPartyCookies,
                        tag = "setting_third_party_cookies",
                        onCheckedChange = onBlockThirdPartyCookiesChange
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    SettingsNavRow(
                        title = "WireGuard VPN",
                        subtitle = "Manage tunnels, auto-connect & kill switch",
                        tag = "setting_vpn",
                        onClick = onOpenVpn
                    )
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    SettingsNavRow(
                        title = "Manage userscripts",
                        subtitle = "Add, edit, or toggle individual scripts",
                        tag = "setting_manage_extensions",
                        onClick = onOpenExtensions
                    )
                }
            }

            // Downloads
            item {
                SettingsSectionCard(title = "Downloads") {
                    SettingsSwitchRow(
                        title = "Ask before download",
                        subtitle = "Confirm file name before saving to Downloads/SecureBrowser",
                        checked = settings.askBeforeDownload,
                        tag = "setting_ask_before_download",
                        onCheckedChange = onAskBeforeDownloadChange
                    )
                }
            }

            // About
            item {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text("Hydra Browser v2.4", style = MaterialTheme.typography.titleSmall)
                        Text(
                            "Package: ${com.example.BuildConfig.APPLICATION_ID} • Android System WebView • WireGuard GoBackend",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Spacer(Modifier.height(24.dp))
            }
        }
    }

    if (showSearchEngineDialog) {
        AlertDialog(
            onDismissRequest = { showSearchEngineDialog = false },
            title = { Text("Default search engine") },
            text = {
                Column {
                    SearchEngine.entries.forEach { engine ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    onSearchEngineChange(engine)
                                    showSearchEngineDialog = false
                                }
                                .padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = settings.searchEngine == engine,
                                onClick = {
                                    onSearchEngineChange(engine)
                                    showSearchEngineDialog = false
                                }
                            )
                            Text(engine.displayName, style = MaterialTheme.typography.bodyLarge)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showSearchEngineDialog = false }) { Text("Close") }
            }
        )
    }

    if (showHomePageDialog) {
        var homeUrl by remember(settings.homePageUrl) { mutableStateOf(settings.homePageUrl) }
        AlertDialog(
            onDismissRequest = { showHomePageDialog = false },
            title = { Text("Home page") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Leave blank to use Hydra's New Tab Page with shared Pinned websites.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = homeUrl,
                        onValueChange = { homeUrl = it },
                        label = { Text("Custom home URL (optional)") },
                        placeholder = { Text("https://example.com") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(onClick = {
                    onHomePageChange(homeUrl)
                    showHomePageDialog = false
                }) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = {
                    onHomePageChange("")
                    showHomePageDialog = false
                }) { Text("Use New Tab") }
            }
        )
    }
}

@Composable
private fun SettingsSectionCard(
    title: String,
    content: @Composable () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            text = title,
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary,
            modifier = Modifier.padding(start = 6.dp)
        )
        Card(
            shape = RoundedCornerShape(16.dp),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth()
        ) {
            content()
        }
    }
}

@Composable
private fun SettingsSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    tag: String,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.testTag(tag)
        )
    }
}

@Composable
private fun SettingsNavRow(
    title: String,
    subtitle: String,
    tag: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 13.dp)
            .testTag(tag),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Icon(
            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
