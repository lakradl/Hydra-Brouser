package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.ui.theme.AppThemeMode
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.hydraSettingsDataStore: DataStore<Preferences> by preferencesDataStore(name = "hydra_browser_settings")

data class BrowserSettings(
    val themeMode: AppThemeMode = AppThemeMode.SYSTEM,
    val searchEngine: SearchEngine = SearchEngine.DUCKDUCKGO,
    val homePageUrl: String = "",
    val darkWebsites: Boolean = false,
    val blockPopups: Boolean = true,
    val javascriptEnabled: Boolean = true,
    val blockThirdPartyCookies: Boolean = true,
    val desktopModeDefault: Boolean = false,
    val pullToRefresh: Boolean = true,
    val textZoom: Int = 100,
    val askBeforeDownload: Boolean = false,
    val adBlockEnabled: Boolean = true,
    val userscriptsEnabled: Boolean = true,
    val activeProfileId: Long = 1L,
    val vpnAutoConnect: Boolean = false,
    val vpnKillSwitch: Boolean = false,
    val activeVpnConfigId: Long = -1L
)

class BrowserSettingsStore(private val context: Context) {

    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val SEARCH_ENGINE = stringPreferencesKey("search_engine")
        val HOME_PAGE_URL = stringPreferencesKey("home_page_url")
        val DARK_WEBSITES = booleanPreferencesKey("dark_websites")
        val BLOCK_POPUPS = booleanPreferencesKey("block_popups")
        val JAVASCRIPT_ENABLED = booleanPreferencesKey("javascript_enabled")
        val BLOCK_THIRD_PARTY_COOKIES = booleanPreferencesKey("block_third_party_cookies")
        val DESKTOP_MODE_DEFAULT = booleanPreferencesKey("desktop_mode_default")
        val PULL_TO_REFRESH = booleanPreferencesKey("pull_to_refresh")
        val TEXT_ZOOM = intPreferencesKey("text_zoom")
        val ASK_BEFORE_DOWNLOAD = booleanPreferencesKey("ask_before_download")
        val AD_BLOCK_ENABLED = booleanPreferencesKey("ad_block_enabled")
        val USERSCRIPTS_ENABLED = booleanPreferencesKey("userscripts_enabled")
        val ACTIVE_PROFILE_ID = longPreferencesKey("active_profile_id")
        val VPN_AUTO_CONNECT = booleanPreferencesKey("vpn_auto_connect")
        val VPN_KILL_SWITCH = booleanPreferencesKey("vpn_kill_switch")
        val ACTIVE_VPN_CONFIG_ID = longPreferencesKey("active_vpn_config_id")
    }

    val settingsFlow: Flow<BrowserSettings> = context.hydraSettingsDataStore.data.map { prefs ->
        BrowserSettings(
            themeMode = AppThemeMode.fromKey(prefs[Keys.THEME_MODE]),
            searchEngine = SearchEngine.fromKey(prefs[Keys.SEARCH_ENGINE]),
            homePageUrl = prefs[Keys.HOME_PAGE_URL] ?: "",
            darkWebsites = prefs[Keys.DARK_WEBSITES] ?: false,
            blockPopups = prefs[Keys.BLOCK_POPUPS] ?: true,
            javascriptEnabled = prefs[Keys.JAVASCRIPT_ENABLED] ?: true,
            blockThirdPartyCookies = prefs[Keys.BLOCK_THIRD_PARTY_COOKIES] ?: true,
            desktopModeDefault = prefs[Keys.DESKTOP_MODE_DEFAULT] ?: false,
            pullToRefresh = prefs[Keys.PULL_TO_REFRESH] ?: true,
            textZoom = (prefs[Keys.TEXT_ZOOM] ?: 100).coerceIn(50, 200),
            askBeforeDownload = prefs[Keys.ASK_BEFORE_DOWNLOAD] ?: false,
            adBlockEnabled = prefs[Keys.AD_BLOCK_ENABLED] ?: true,
            userscriptsEnabled = prefs[Keys.USERSCRIPTS_ENABLED] ?: true,
            activeProfileId = prefs[Keys.ACTIVE_PROFILE_ID] ?: 1L,
            vpnAutoConnect = prefs[Keys.VPN_AUTO_CONNECT] ?: false,
            vpnKillSwitch = prefs[Keys.VPN_KILL_SWITCH] ?: false,
            activeVpnConfigId = prefs[Keys.ACTIVE_VPN_CONFIG_ID] ?: -1L
        )
    }

    suspend fun setThemeMode(mode: AppThemeMode) = edit { it[Keys.THEME_MODE] = mode.key }
    suspend fun setSearchEngine(engine: SearchEngine) = edit { it[Keys.SEARCH_ENGINE] = engine.key }
    suspend fun setHomePageUrl(url: String) = edit { it[Keys.HOME_PAGE_URL] = url.trim() }
    suspend fun setDarkWebsites(enabled: Boolean) = edit { it[Keys.DARK_WEBSITES] = enabled }
    suspend fun setBlockPopups(enabled: Boolean) = edit { it[Keys.BLOCK_POPUPS] = enabled }
    suspend fun setJavascriptEnabled(enabled: Boolean) = edit { it[Keys.JAVASCRIPT_ENABLED] = enabled }
    suspend fun setBlockThirdPartyCookies(enabled: Boolean) = edit { it[Keys.BLOCK_THIRD_PARTY_COOKIES] = enabled }
    suspend fun setDesktopModeDefault(enabled: Boolean) = edit { it[Keys.DESKTOP_MODE_DEFAULT] = enabled }
    suspend fun setPullToRefresh(enabled: Boolean) = edit { it[Keys.PULL_TO_REFRESH] = enabled }
    suspend fun setTextZoom(zoom: Int) = edit { it[Keys.TEXT_ZOOM] = zoom.coerceIn(50, 200) }
    suspend fun setAskBeforeDownload(enabled: Boolean) = edit { it[Keys.ASK_BEFORE_DOWNLOAD] = enabled }
    suspend fun setAdBlockEnabled(enabled: Boolean) = edit { it[Keys.AD_BLOCK_ENABLED] = enabled }
    suspend fun setUserscriptsEnabled(enabled: Boolean) = edit { it[Keys.USERSCRIPTS_ENABLED] = enabled }
    suspend fun setActiveProfileId(id: Long) = edit { it[Keys.ACTIVE_PROFILE_ID] = id }
    suspend fun setVpnAutoConnect(enabled: Boolean) = edit { it[Keys.VPN_AUTO_CONNECT] = enabled }
    suspend fun setVpnKillSwitch(enabled: Boolean) = edit { it[Keys.VPN_KILL_SWITCH] = enabled }
    suspend fun setActiveVpnConfigId(id: Long) = edit { it[Keys.ACTIVE_VPN_CONFIG_ID] = id }

    private suspend fun edit(block: (androidx.datastore.preferences.core.MutablePreferences) -> Unit) {
        context.hydraSettingsDataStore.edit(block)
    }
}
