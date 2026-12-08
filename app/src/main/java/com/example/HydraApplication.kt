package com.example

import android.app.Application
import com.example.data.BrowserSettingsStore
import com.example.data.HydraDatabase
import com.example.data.HydraSeedDefaults
import com.example.data.ProfileCookieStore
import com.example.download.DownloadEngine
import com.example.download.HydraDownloadCoordinator
import com.example.vpn.WireGuardVpnManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class HydraApplication : Application() {

    val appScope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    lateinit var database: HydraDatabase
        private set
    lateinit var settingsStore: BrowserSettingsStore
        private set
    lateinit var profileCookieStore: ProfileCookieStore
        private set
    lateinit var vpnManager: WireGuardVpnManager
        private set
    lateinit var downloadEngine: DownloadEngine
        private set
    lateinit var downloadCoordinator: HydraDownloadCoordinator
        private set

    override fun onCreate() {
        super.onCreate()
        ensureWebViewCacheDirs()
        database = HydraDatabase.getInstance(this)
        settingsStore = BrowserSettingsStore(this)
        profileCookieStore = ProfileCookieStore(this)
        vpnManager = WireGuardVpnManager(this, appScope)
        downloadEngine = DownloadEngine(
            context = this,
            downloadDao = database.downloadDao(),
            vpnManager = vpnManager,
            settingsStore = settingsStore
        )
        downloadCoordinator = HydraDownloadCoordinator(
            context = this,
            downloadDao = database.downloadDao(),
            engine = downloadEngine,
            appScope = appScope
        )

        appScope.launch(Dispatchers.IO) {
            HydraSeedDefaults.ensureDefaults(database)
            downloadCoordinator.resumePendingOnStartup()

            // WireGuard VPN Auto-Connect on launch if permission already granted
            val settings = settingsStore.settingsFlow.first()
            if (settings.vpnAutoConnect && settings.activeVpnConfigId > 0L) {
                val prepareIntent = vpnManager.prepareVpnPermission()
                if (prepareIntent == null) {
                    val config = database.vpnConfigDao().getById(settings.activeVpnConfigId)
                    if (config != null) {
                        vpnManager.connect(config)
                    }
                }
            }
        }
    }

    private fun ensureWebViewCacheDirs() {
        try {
            val base = java.io.File(cacheDir, "WebView/Default/HTTP Cache/Code Cache")
            java.io.File(base, "wasm").mkdirs()
            java.io.File(base, "js").mkdirs()
        } catch (_: Throwable) {
        }
    }
}
