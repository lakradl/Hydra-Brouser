package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.FileOpen
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.VpnKey
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.BrowserSettings
import com.example.data.UrlUtils
import com.example.data.VpnConfigEntity
import com.example.ui.theme.HydraTheme
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.vpn.VpnConnectionState
import com.example.vpn.VpnUiState
import com.example.vpn.WireGuardVpnManager

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun VpnScreen(
    vpnUiState: VpnUiState,
    settings: BrowserSettings,
    configs: List<VpnConfigEntity>,
    onBack: () -> Unit,
    onRequestConnect: (VpnConfigEntity) -> Unit,
    onDisconnect: () -> Unit,
    onSelectConfig: (Long) -> Unit,
    onSaveConfig: (Long?, String, String) -> String?,
    onDeleteConfig: (Long) -> Unit,
    onImportConfFile: () -> Unit,
    onToggleAutoConnect: (Boolean) -> Unit,
    onToggleKillSwitch: (Boolean) -> Unit
) {
    BackHandler(onBack = onBack)
    val extended = HydraTheme.extendedColors
    var showConfigEditor by remember { mutableStateOf(false) }
    var editingConfig by remember { mutableStateOf<VpnConfigEntity?>(null) }

    val selectedConfig = remember(configs, settings.activeVpnConfigId) {
        configs.firstOrNull { it.id == settings.activeVpnConfigId } ?: configs.firstOrNull()
    }
    val isConnected = vpnUiState.state == VpnConnectionState.CONNECTED
    val isConnecting = vpnUiState.state == VpnConnectionState.CONNECTING

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("WireGuard VPN") },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("vpn_back_button")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    IconButton(onClick = onImportConfFile, modifier = Modifier.testTag("vpn_import_conf_button")) {
                        Icon(Icons.Default.FileOpen, contentDescription = "Import .conf file")
                    }
                    IconButton(onClick = {
                        editingConfig = null
                        showConfigEditor = true
                    }, modifier = Modifier.testTag("vpn_add_config_button")) {
                        Icon(Icons.Default.Add, contentDescription = "Add WireGuard tunnel")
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
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Connection status hero card
            item {
                Card(
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = when {
                            isConnected -> extended.successContainer
                            settings.vpnKillSwitch -> extended.warningContainer
                            else -> MaterialTheme.colorScheme.surface
                        }
                    ),
                    border = BorderStroke(
                        1.5.dp,
                        when {
                            isConnected -> extended.success
                            settings.vpnKillSwitch -> extended.warning
                            else -> MaterialTheme.colorScheme.outlineVariant
                        }
                    )
                ) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(20.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(64.dp)
                                .clip(CircleShape)
                                .background(
                                    if (isConnected) extended.success.copy(alpha = 0.2f)
                                    else MaterialTheme.colorScheme.primaryContainer
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.VpnKey,
                                contentDescription = null,
                                tint = if (isConnected) extended.onSuccessContainer else MaterialTheme.colorScheme.onPrimaryContainer,
                                modifier = Modifier.size(32.dp)
                            )
                        }

                        Text(
                            text = when (vpnUiState.state) {
                                VpnConnectionState.CONNECTED -> "Connected • ${vpnUiState.activeConfigName ?: "Tunnel"}"
                                VpnConnectionState.CONNECTING -> "Connecting WireGuard GoBackend…"
                                VpnConnectionState.ERROR -> "Connection Failed"
                                VpnConnectionState.DISCONNECTED -> if (settings.vpnKillSwitch) {
                                    "Disconnected • Kill Switch Blocking"
                                } else "Disconnected"
                            },
                            style = MaterialTheme.typography.titleLarge
                        )

                        if (isConnected) {
                            Text(
                                text = "Rx ${UrlUtils.formatBytes(vpnUiState.rxBytes)}  •  Tx ${UrlUtils.formatBytes(vpnUiState.txBytes)}",
                                style = MaterialTheme.typography.labelLarge
                            )
                        } else if (!vpnUiState.lastError.isNullOrBlank()) {
                            Text(
                                text = vpnUiState.lastError,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error
                            )
                        } else {
                            Text(
                                text = selectedConfig?.let { "Ready: ${it.name} (${it.endpoint.ifBlank { "Custom peer" }})" }
                                    ?: "Import a WireGuard .conf file or add a tunnel below.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        Spacer(Modifier.height(4.dp))

                        Button(
                            onClick = {
                                if (isConnected || isConnecting) {
                                    onDisconnect()
                                } else if (selectedConfig != null) {
                                    onRequestConnect(selectedConfig)
                                } else {
                                    showConfigEditor = true
                                }
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (isConnected) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("vpn_connect_toggle_button")
                        ) {
                            Icon(Icons.Default.PowerSettingsNew, contentDescription = null)
                            Spacer(Modifier.width(8.dp))
                            Text(
                                when {
                                    isConnected -> "Disconnect VPN"
                                    isConnecting -> "Cancel"
                                    selectedConfig != null -> "Connect ${selectedConfig.name}"
                                    else -> "Add WireGuard Tunnel"
                                }
                            )
                        }
                    }
                }
            }

            // Auto-connect & Kill Switch controls
            item {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Auto-connect on startup", style = MaterialTheme.typography.titleSmall)
                                Text(
                                    "Automatically bring up your selected WireGuard tunnel when Hydra Browser starts.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = settings.vpnAutoConnect,
                                onCheckedChange = onToggleAutoConnect,
                                modifier = Modifier.testTag("vpn_autoconnect_switch")
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Icon(Icons.Default.Shield, null, tint = extended.warning, modifier = Modifier.size(16.dp))
                                    Text("Kill Switch", style = MaterialTheme.typography.titleSmall)
                                }
                                Text(
                                    "Blocks all browser navigation and file downloads whenever the WireGuard tunnel is down.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Switch(
                                checked = settings.vpnKillSwitch,
                                onCheckedChange = onToggleKillSwitch,
                                modifier = Modifier.testTag("vpn_killswitch_switch")
                            )
                        }
                    }
                }
            }

            // Tunnel configs section header
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Saved WireGuard Tunnels", style = MaterialTheme.typography.titleMedium)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedButton(onClick = onImportConfFile) {
                            Text("Import .conf")
                        }
                        TextButton(onClick = {
                            editingConfig = null
                            showConfigEditor = true
                        }) {
                            Text("+ New")
                        }
                    }
                }
            }

            if (configs.isEmpty()) {
                item {
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "No WireGuard tunnels saved yet. Tap 'Import .conf' to load a standard WireGuard configuration file, or tap '+ New' to create one manually.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                }
            } else {
                items(configs, key = { it.id }) { cfg ->
                    val isSelected = selectedConfig?.id == cfg.id
                    Card(
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
                        border = BorderStroke(
                            if (isSelected) 1.5.dp else 1.dp,
                            if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSelectConfig(cfg.id) }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = isSelected,
                                onClick = { onSelectConfig(cfg.id) }
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(cfg.name, style = MaterialTheme.typography.titleSmall)
                                Text(
                                    text = cfg.endpoint.ifBlank { "WireGuard Peer" },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            IconButton(onClick = {
                                editingConfig = cfg
                                showConfigEditor = true
                            }) {
                                Icon(Icons.Default.Edit, contentDescription = "Edit config")
                            }
                            IconButton(onClick = { onDeleteConfig(cfg.id) }) {
                                Icon(Icons.Default.DeleteOutline, contentDescription = "Delete config", tint = MaterialTheme.colorScheme.error)
                            }
                        }
                    }
                }
            }
        }
    }

    if (showConfigEditor) {
        WireGuardConfigEditorDialog(
            existing = editingConfig,
            onDismiss = {
                showConfigEditor = false
                editingConfig = null
            },
            onSave = { id, name, text ->
                val err = onSaveConfig(id, name, text)
                if (err == null) {
                    showConfigEditor = false
                    editingConfig = null
                }
                err
            }
        )
    }
}

@Composable
private fun WireGuardConfigEditorDialog(
    existing: VpnConfigEntity?,
    onDismiss: () -> Unit,
    onSave: (Long?, String, String) -> String?
) {
    var mode by remember { mutableIntStateOf(if (existing != null) 1 else 0) } // 0=Form, 1=Raw .conf
    var name by remember(existing) { mutableStateOf(existing?.name.orEmpty()) }
    var rawText by remember(existing) { mutableStateOf(existing?.configText.orEmpty()) }
    var privateKey by remember { mutableStateOf("") }
    var generatedPublicKey by remember { mutableStateOf("") }
    var address by remember { mutableStateOf("10.0.0.2/32") }
    var dns by remember { mutableStateOf("1.1.1.1") }
    var peerPublicKey by remember { mutableStateOf("") }
    var presharedKey by remember { mutableStateOf("") }
    var endpoint by remember { mutableStateOf("") }
    var allowedIps by remember { mutableStateOf("0.0.0.0/0, ::/0") }
    var keepalive by remember { mutableStateOf("25") }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (existing == null) "Add WireGuard Tunnel" else "Edit Tunnel") },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it; errorMsg = null },
                    label = { Text("Tunnel name") },
                    placeholder = { Text("e.g. Zurich Home") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    listOf("Guided Form", "Raw .conf").forEachIndexed { i, label ->
                        SegmentedButton(
                            selected = mode == i,
                            onClick = { mode = i; errorMsg = null },
                            shape = SegmentedButtonDefaults.itemShape(i, 2)
                        ) {
                            Text(label)
                        }
                    }
                }

                if (mode == 0) {
                    OutlinedButton(
                        onClick = {
                            val (priv, pub) = WireGuardVpnManager.generateKeyPair()
                            privateKey = priv
                            generatedPublicKey = pub
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.Key, null, Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Generate WireGuard Keypair")
                    }
                    if (generatedPublicKey.isNotBlank()) {
                        Text(
                            text = "Your Public Key: $generatedPublicKey",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    OutlinedTextField(value = privateKey, onValueChange = { privateKey = it }, label = { Text("Interface PrivateKey") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = address, onValueChange = { address = it }, label = { Text("Interface Address") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = dns, onValueChange = { dns = it }, label = { Text("DNS (optional)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = peerPublicKey, onValueChange = { peerPublicKey = it }, label = { Text("Peer PublicKey") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = presharedKey, onValueChange = { presharedKey = it }, label = { Text("PresharedKey (optional)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = endpoint, onValueChange = { endpoint = it }, label = { Text("Endpoint (host:port)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = allowedIps, onValueChange = { allowedIps = it }, label = { Text("AllowedIPs") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = keepalive, onValueChange = { keepalive = it }, label = { Text("PersistentKeepalive") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                } else {
                    OutlinedTextField(
                        value = rawText,
                        onValueChange = { rawText = it; errorMsg = null },
                        label = { Text("WireGuard .conf contents") },
                        textStyle = TextStyle(fontFamily = JetBrainsMonoFontFamily, fontSize = 12.sp),
                        minLines = 8,
                        maxLines = 14,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                errorMsg?.let { err ->
                    Text(err, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
                }
            }
        },
        confirmButton = {
            Button(onClick = {
                val finalConf = if (mode == 0) {
                    WireGuardVpnManager.buildConfigText(
                        privateKey = privateKey,
                        address = address,
                        dns = dns,
                        publicKey = peerPublicKey,
                        presharedKey = presharedKey,
                        endpoint = endpoint,
                        allowedIps = allowedIps,
                        persistentKeepalive = keepalive
                    )
                } else {
                    rawText
                }
                errorMsg = onSave(existing?.id, name, finalConf)
            }) {
                Text("Save")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}
