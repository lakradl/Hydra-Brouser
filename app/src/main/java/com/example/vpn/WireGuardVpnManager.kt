package com.example.vpn

import android.content.Context
import android.content.Intent
import android.util.Log
import com.example.data.VpnConfigEntity
import com.wireguard.android.backend.GoBackend
import com.wireguard.android.backend.Tunnel
import com.wireguard.config.Config
import com.wireguard.crypto.KeyPair
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.ByteArrayInputStream
import java.nio.charset.StandardCharsets

enum class VpnConnectionState {
    DISCONNECTED,
    CONNECTING,
    CONNECTED,
    ERROR
}

data class VpnUiState(
    val state: VpnConnectionState = VpnConnectionState.DISCONNECTED,
    val activeConfigId: Long? = null,
    val activeConfigName: String? = null,
    val activeEndpoint: String? = null,
    val rxBytes: Long = 0L,
    val txBytes: Long = 0L,
    val lastError: String? = null
)

class WireGuardVpnManager(
    private val context: Context,
    private val appScope: CoroutineScope
) {
    private val _uiState = MutableStateFlow(VpnUiState())
    val uiState: StateFlow<VpnUiState> = _uiState.asStateFlow()

    @Volatile
    private var backendInstance: GoBackend? = null
    private var statsJob: Job? = null

    private val tunnel: Tunnel = object : Tunnel {
        override fun getName(): String = "hydra_wg0"

        override fun onStateChange(newState: Tunnel.State) {
            val mapped = when (newState) {
                Tunnel.State.UP -> VpnConnectionState.CONNECTED
                Tunnel.State.DOWN -> VpnConnectionState.DISCONNECTED
                Tunnel.State.TOGGLE -> VpnConnectionState.CONNECTING
            }
            _uiState.update { current ->
                current.copy(
                    state = mapped,
                    lastError = if (mapped == VpnConnectionState.CONNECTED) null else current.lastError
                )
            }
            if (mapped == VpnConnectionState.CONNECTED) {
                startStatsPolling()
            } else {
                stopStatsPolling()
            }
        }
    }

    private fun getOrCreateBackend(): GoBackend {
        return backendInstance ?: synchronized(this) {
            backendInstance ?: GoBackend(context.applicationContext).also {
                backendInstance = it
            }
        }
    }

    fun isVpnConnected(): Boolean = _uiState.value.state == VpnConnectionState.CONNECTED

    /**
     * When kill switch is enabled, blocks browser & download traffic unless VPN tunnel is UP.
     */
    fun isKillSwitchBlocking(killSwitchEnabled: Boolean): Boolean {
        return killSwitchEnabled && _uiState.value.state != VpnConnectionState.CONNECTED
    }

    fun prepareVpnPermission(): Intent? {
        return try {
            GoBackend.VpnService.prepare(context)
        } catch (e: Throwable) {
            Log.e(TAG, "VpnService.prepare failed: ${e.message}", e)
            null
        }
    }

    suspend fun connect(configEntity: VpnConfigEntity): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val parsedConfig = parseConfig(configEntity.configText)
            val endpoint = extractEndpoint(configEntity.configText)
            _uiState.update {
                it.copy(
                    state = VpnConnectionState.CONNECTING,
                    activeConfigId = configEntity.id,
                    activeConfigName = configEntity.name,
                    activeEndpoint = endpoint,
                    lastError = null
                )
            }
            val backend = getOrCreateBackend()
            backend.setState(tunnel, Tunnel.State.UP, parsedConfig)
            _uiState.update {
                it.copy(
                    state = VpnConnectionState.CONNECTED,
                    activeConfigId = configEntity.id,
                    activeConfigName = configEntity.name,
                    activeEndpoint = endpoint,
                    lastError = null
                )
            }
            startStatsPolling()
            Result.success(Unit)
        } catch (e: Throwable) {
            val msg = e.localizedMessage ?: e.javaClass.simpleName
            Log.e(TAG, "WireGuard connect failed: $msg", e)
            _uiState.update {
                it.copy(
                    state = VpnConnectionState.ERROR,
                    lastError = "WireGuard VPN error: $msg"
                )
            }
            Result.failure(e)
        }
    }

    suspend fun disconnect(): Result<Unit> = withContext(Dispatchers.IO) {
        stopStatsPolling()
        try {
            backendInstance?.setState(tunnel, Tunnel.State.DOWN, null)
            _uiState.update {
                it.copy(
                    state = VpnConnectionState.DISCONNECTED,
                    rxBytes = 0L,
                    txBytes = 0L,
                    lastError = null
                )
            }
            Result.success(Unit)
        } catch (e: Throwable) {
            val msg = e.localizedMessage ?: "Failed to stop WireGuard tunnel"
            _uiState.update {
                it.copy(
                    state = VpnConnectionState.DISCONNECTED,
                    lastError = msg
                )
            }
            Result.failure(e)
        }
    }

    fun validateConfig(configText: String): Result<String> {
        return try {
            parseConfig(configText)
            Result.success(extractEndpoint(configText))
        } catch (e: Throwable) {
            Result.failure(IllegalArgumentException(e.localizedMessage ?: "Invalid WireGuard configuration"))
        }
    }

    private fun parseConfig(configText: String): Config {
        val normalized = configText.trim()
        require(normalized.isNotEmpty()) { "WireGuard configuration is empty" }
        val inputStream = ByteArrayInputStream(normalized.toByteArray(StandardCharsets.UTF_8))
        return Config.parse(inputStream)
    }

    private fun startStatsPolling() {
        statsJob?.cancel()
        statsJob = appScope.launch(Dispatchers.IO) {
            while (isActive && _uiState.value.state == VpnConnectionState.CONNECTED) {
                try {
                    val stats = backendInstance?.getStatistics(tunnel)
                    if (stats != null) {
                        _uiState.update {
                            it.copy(
                                rxBytes = stats.totalRx(),
                                txBytes = stats.totalTx()
                            )
                        }
                    }
                } catch (_: Throwable) {
                }
                delay(1500L)
            }
        }
    }

    private fun stopStatsPolling() {
        statsJob?.cancel()
        statsJob = null
    }

    companion object {
        private const val TAG = "WireGuardVpnManager"

        fun generateKeyPair(): Pair<String, String> {
            val pair = KeyPair()
            return pair.privateKey.toBase64() to pair.publicKey.toBase64()
        }

        fun extractEndpoint(configText: String): String {
            val line = configText.lineSequence()
                .map { it.trim() }
                .firstOrNull { it.startsWith("Endpoint", ignoreCase = true) && it.contains("=") }
            return line?.substringAfter("=")?.trim().orEmpty()
        }

        fun buildConfigText(
            privateKey: String,
            address: String,
            dns: String,
            publicKey: String,
            presharedKey: String,
            endpoint: String,
            allowedIps: String,
            persistentKeepalive: String
        ): String {
            return buildString {
                appendLine("[Interface]")
                appendLine("PrivateKey = ${privateKey.trim()}")
                appendLine("Address = ${address.trim().ifEmpty { "10.0.0.2/32" }}")
                if (dns.isNotBlank()) {
                    appendLine("DNS = ${dns.trim()}")
                }
                appendLine()
                appendLine("[Peer]")
                appendLine("PublicKey = ${publicKey.trim()}")
                if (presharedKey.isNotBlank()) {
                    appendLine("PresharedKey = ${presharedKey.trim()}")
                }
                if (endpoint.isNotBlank()) {
                    appendLine("Endpoint = ${endpoint.trim()}")
                }
                appendLine("AllowedIPs = ${allowedIps.trim().ifEmpty { "0.0.0.0/0, ::/0" }}")
                if (persistentKeepalive.isNotBlank()) {
                    appendLine("PersistentKeepalive = ${persistentKeepalive.trim()}")
                }
            }.trim()
        }
    }
}
