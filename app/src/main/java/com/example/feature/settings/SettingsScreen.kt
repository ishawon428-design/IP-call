package com.example.feature.settings

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.NetworkCheck
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.example.BuildConfig
import com.example.core.common.CallMethod
import com.example.core.common.NetworkStatus
import com.example.core.common.PhoneNumberHelper
import com.example.core.common.ThemePreference
import com.example.core.database.BlockedNumberEntity
import com.example.core.database.RecordingEntity
import com.example.core.database.SipAccountEntity
import com.example.core.datastore.UserSettings
import com.example.core.permissions.PermissionSnapshot
import com.example.sip.model.SipServerDiagnostics
import com.example.ui.components.EmptyStateView
import com.example.ui.components.StatusDotBadge
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.StatusGreen
import com.example.ui.theme.StatusRed
import kotlinx.coroutines.launch

enum class SettingsSubPage {
    MAIN, DIAGNOSTICS, RECORDINGS, BLOCKED, PRIVACY
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    settings: UserSettings,
    sipAccounts: List<SipAccountEntity>,
    networkStatus: NetworkStatus,
    permissions: PermissionSnapshot,
    isDefaultDialer: Boolean,
    diagnostics: SipServerDiagnostics?,
    diagnosticsBusy: Boolean,
    recordings: List<RecordingEntity>,
    playingRecordingId: Long?,
    blockedNumbers: List<BlockedNumberEntity>,
    initialSubPage: SettingsSubPage = SettingsSubPage.MAIN,
    onOpenSipAccounts: () -> Unit,
    onOpenBalance: () -> Unit,
    onRequestDefaultDialer: () -> Unit,
    onRequestPermissions: () -> Unit,
    onRunDiagnostics: (SipAccountEntity?) -> Unit,
    onUpdateTheme: (ThemePreference) -> Unit,
    onUpdateDefaultCallMethod: (String) -> Unit,
    onUpdateBool: (String, Boolean) -> Unit,
    onUpdateString: (String, String) -> Unit,
    onTogglePlayRecording: (RecordingEntity) -> Unit,
    onDeleteRecording: (RecordingEntity) -> Unit,
    onBlockNumber: (String) -> Unit,
    onUnblockNumber: (String) -> Unit,
    onExportEncryptedBackup: suspend (String) -> Result<String>
) {
    var subPage by remember(initialSubPage) { mutableStateOf(initialSubPage) }
    var showBackupDialog by remember { mutableStateOf(false) }
    var showAboutDialog by remember { mutableStateOf(false) }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    if (subPage != SettingsSubPage.MAIN) {
        BackHandler { subPage = SettingsSubPage.MAIN }
    }

    when (subPage) {
        SettingsSubPage.DIAGNOSTICS -> {
            Scaffold(
                topBar = {
                    TopAppBar(
                        title = { Text("Network & Audio Diagnostics") },
                        navigationIcon = {
                            IconButton(onClick = { subPage = SettingsSubPage.MAIN }) {
                                Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back")
                            }
                        }
                    )
                }
            ) { pad ->
                LazyColumn(
                    modifier = Modifier.fillMaxSize().padding(pad).padding(horizontal = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    contentPadding = PaddingValues(bottom = 28.dp)
                ) {
                    item {
                        Surface(shape = RoundedCornerShape(18.dp), color = MaterialTheme.colorScheme.surfaceContainer, modifier = Modifier.fillMaxWidth()) {
                            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text("Device Network", style = MaterialTheme.typography.titleMedium)
                                Text("Type: ${networkStatus.networkType}", style = MaterialTheme.typography.bodyMedium)
                                Text("Internet validated: ${if (networkStatus.hasInternet) "Yes" else "No"}", style = MaterialTheme.typography.bodyMedium)
                                Text("Metered: ${if (networkStatus.isMetered) "Yes" else "No"}", style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                    }
                    item {
                        Button(
                            onClick = { onRunDiagnostics(sipAccounts.firstOrNull { it.isDefault } ?: sipAccounts.firstOrNull()) },
                            enabled = !diagnosticsBusy,
                            modifier = Modifier.fillMaxWidth().height(50.dp)
                        ) {
                            if (diagnosticsBusy) CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                            else {
                                Icon(Icons.Rounded.NetworkCheck, null)
                                Spacer(Modifier.width(8.dp))
                                Text("Run STUN, DNS & SIP OPTIONS Test")
                            }
                        }
                    }
                    diagnostics?.let { d ->
                        item {
                            Surface(shape = RoundedCornerShape(18.dp), color = MaterialTheme.colorScheme.surfaceContainer, modifier = Modifier.fillMaxWidth()) {
                                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                                        Text("${d.server}:${d.port}", style = MaterialTheme.typography.titleMedium.copy(fontFamily = JetBrainsMono))
                                        StatusDotBadge(if (d.reachable) "Reachable" else "Unreachable", if (d.reachable) StatusGreen else StatusRed)
                                    }
                                    Text("Transport: ${d.transport.label}", style = MaterialTheme.typography.bodyMedium)
                                    Text("DNS IP: ${d.dnsResolvedIp ?: "Failed"}", style = MaterialTheme.typography.bodyMedium.copy(fontFamily = JetBrainsMono))
                                    Text("STUN Mapped: ${d.stunMappedAddress ?: "Unavailable"}", style = MaterialTheme.typography.bodyMedium.copy(fontFamily = JetBrainsMono))
                                    Text("RTT Latency: ${d.rttMs?.let { "${it}ms" } ?: "—"}", style = MaterialTheme.typography.bodyMedium.copy(fontFamily = JetBrainsMono))
                                    d.error?.let { Text(it, color = StatusRed, style = MaterialTheme.typography.labelSmall) }
                                }
                            }
                        }
                    }
                    item {
                        Surface(shape = RoundedCornerShape(18.dp), color = MaterialTheme.colorScheme.surfaceContainer, modifier = Modifier.fillMaxWidth()) {
                            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text("Audio Processing (VoIP)", style = MaterialTheme.typography.titleMedium)
                                SwitchSettingRow("Echo Cancellation (AEC)", settings.echoCancellation) { onUpdateBool("echo_cancel", it) }
                                SwitchSettingRow("Noise Suppression (NS)", settings.noiseSuppression) { onUpdateBool("noise_suppress", it) }
                                SwitchSettingRow("Automatic Gain Control (AGC)", settings.autoGainControl) { onUpdateBool("auto_gain", it) }
                            }
                        }
                    }
                }
            }
            return
        }

        SettingsSubPage.RECORDINGS -> {
            Scaffold(
                topBar = {
                    TopAppBar(
                        title = { Text("Encrypted Recordings") },
                        navigationIcon = {
                            IconButton(onClick = { subPage = SettingsSubPage.MAIN }) {
                                Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back")
                            }
                        }
                    )
                }
            ) { pad ->
                LazyColumn(
                    modifier = Modifier.fillMaxSize().padding(pad).padding(horizontal = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(bottom = 28.dp)
                ) {
                    item {
                        Surface(shape = RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f)) {
                            Text(
                                "Android OS restricts universal audio capture on cellular SIM calls. VoIP SIP call recordings require explicit consent and are encrypted with Android Keystore AES-256-GCM.",
                                style = MaterialTheme.typography.labelSmall,
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                    }
                    if (recordings.isEmpty()) {
                        item {
                            EmptyStateView(
                                icon = Icons.Rounded.RecordVoiceOver,
                                title = "No recordings saved",
                                subtitle = "Start a VoIP SIP call and tap Record after confirming participant consent."
                            )
                        }
                    }
                    items(recordings, key = { it.id }) { rec ->
                        val isPlaying = playingRecordingId == rec.id
                        Surface(shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surfaceContainer, modifier = Modifier.fillMaxWidth()) {
                            Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                IconButton(onClick = { onTogglePlayRecording(rec) }) {
                                    Icon(if (isPlaying) Icons.Rounded.Stop else Icons.Rounded.PlayArrow, "Play", tint = MaterialTheme.colorScheme.primary)
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(rec.title, style = MaterialTheme.typography.titleMedium)
                                    Text(
                                        "${rec.sourceLabel} • ${PhoneNumberHelper.formatDuration(rec.durationSec)} • AES-256",
                                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                IconButton(onClick = { onDeleteRecording(rec) }) {
                                    Icon(Icons.Rounded.Delete, "Delete", tint = StatusRed)
                                }
                            }
                        }
                    }
                }
            }
            return
        }

        SettingsSubPage.BLOCKED -> {
            var newBlock by remember { mutableStateOf("") }
            Scaffold(
                topBar = {
                    TopAppBar(
                        title = { Text("Blocked Numbers") },
                        navigationIcon = {
                            IconButton(onClick = { subPage = SettingsSubPage.MAIN }) {
                                Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back")
                            }
                        }
                    )
                }
            ) { pad ->
                Column(modifier = Modifier.fillMaxSize().padding(pad).padding(horizontal = 16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(newBlock, { newBlock = it }, label = { Text("Number to block") }, singleLine = true, modifier = Modifier.weight(1f))
                        Button(onClick = {
                            if (newBlock.isNotBlank()) {
                                onBlockNumber(newBlock)
                                newBlock = ""
                            }
                        }) { Text("Block") }
                    }
                    Spacer(Modifier.height(14.dp))
                    if (blockedNumbers.isEmpty()) {
                        EmptyStateView(Icons.Rounded.Block, "No blocked numbers", "Blocked callers are rejected from dialing inside IP CALL.")
                    } else {
                        LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            items(blockedNumbers, key = { it.normalizedNumber }) { entry ->
                                Surface(shape = RoundedCornerShape(14.dp), color = MaterialTheme.colorScheme.surfaceContainer, modifier = Modifier.fillMaxWidth()) {
                                    Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(entry.originalNumber, style = MaterialTheme.typography.titleMedium.copy(fontFamily = JetBrainsMono))
                                            Text(entry.reason, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                        TextButton(onClick = { onUnblockNumber(entry.normalizedNumber) }) { Text("Unblock") }
                                    }
                                }
                            }
                        }
                    }
                }
            }
            return
        }

        SettingsSubPage.PRIVACY -> {
            Scaffold(
                topBar = {
                    TopAppBar(
                        title = { Text("Privacy & Permissions") },
                        navigationIcon = {
                            IconButton(onClick = { subPage = SettingsSubPage.MAIN }) {
                                Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back")
                            }
                        }
                    )
                }
            ) { pad ->
                LazyColumn(
                    modifier = Modifier.fillMaxSize().padding(pad).padding(horizontal = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(bottom = 28.dp)
                ) {
                    item {
                        Surface(shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surfaceContainer, modifier = Modifier.fillMaxWidth()) {
                            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text("Local-First Security Policy", style = MaterialTheme.typography.titleMedium)
                                Text(
                                    "IP CALL never uploads contacts, call logs, or SIP credentials to external servers. SIP passwords and API tokens are encrypted with hardware-backed Android Keystore AES-256-GCM, excluded from cloud backups, and never logged. TLS certificates are strictly validated.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                    item {
                        Surface(shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surfaceContainer, modifier = Modifier.fillMaxWidth()) {
                            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text("Runtime Permissions", style = MaterialTheme.typography.titleMedium)
                                PermRow("Phone State / Dual SIM", permissions.phoneState)
                                PermRow("Direct Calling (CALL_PHONE)", permissions.callPhone)
                                PermRow("Contacts", permissions.contacts)
                                PermRow("Call Log History", permissions.callLog)
                                PermRow("Microphone (VoIP)", permissions.microphone)
                                PermRow("Notifications", permissions.notifications)
                                PermRow("Bluetooth Audio", permissions.bluetoothConnect)
                                PermRow("Unrestricted Battery", permissions.batteryOptimizationIgnored)
                                Spacer(Modifier.height(6.dp))
                                Button(onClick = onRequestPermissions, modifier = Modifier.fillMaxWidth()) {
                                    Text("Request Core Permissions")
                                }
                                OutlinedButton(
                                    onClick = {
                                        val intent = Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                                            data = Uri.fromParts("package", context.packageName, null)
                                        }
                                        context.startActivity(intent)
                                    },
                                    modifier = Modifier.fillMaxWidth()
                                ) { Text("Open Android App Settings") }
                            }
                        }
                    }
                }
            }
            return
        }

        SettingsSubPage.MAIN -> Unit
    }

    // MAIN Settings Hub
    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp)
            .testTag("settings_screen"),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        contentPadding = PaddingValues(top = 10.dp, bottom = 32.dp)
    ) {
        item { Text("Settings", style = MaterialTheme.typography.headlineLarge) }

        // SIP & Balance Quick Navigation
        item {
            SettingsGroup("SIP & VoIP Telephony") {
                SettingsNavRow(Icons.Rounded.CloudDone, "SIP Accounts", "${sipAccounts.size} account(s) configured", onClick = onOpenSipAccounts, testTag = "settings_sip_accounts")
                SettingsNavRow(Icons.Rounded.AccountBalanceWallet, "SIP Balance & Usage", "Provider API, USSD & call stats", onClick = onOpenBalance, testTag = "settings_balance")
                SettingsNavRow(Icons.Rounded.NetworkCheck, "Network & Audio Diagnostics", "${networkStatus.networkType} • STUN & RTT test", onClick = { subPage = SettingsSubPage.DIAGNOSTICS })
            }
        }

        // Default Dialer & Battery Optimization
        item {
            SettingsGroup("System Integration") {
                SettingsNavRow(
                    icon = Icons.Rounded.PhoneAndroid,
                    title = "Default Dialer Role",
                    subtitle = if (isDefaultDialer) "IP CALL is your default Phone app" else "Tap to handle cellular SIM calls inside IP CALL",
                    onClick = onRequestDefaultDialer
                )
                SettingsNavRow(
                    icon = Icons.Rounded.BatteryChargingFull,
                    title = "Battery Optimization",
                    subtitle = if (permissions.batteryOptimizationIgnored) "Unrestricted (recommended for SIP)" else "Tap to exempt IP CALL for background reliability",
                    onClick = {
                        val intent = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
                        runCatching { context.startActivity(intent) }
                    }
                )
            }
        }

        // General & Calling
        item {
            SettingsGroup("General & Calling") {
                Text("Theme", style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(horizontal = 4.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ThemePreference.entries.forEach { t ->
                        FilterChip(
                            selected = settings.themePreference == t,
                            onClick = { onUpdateTheme(t) },
                            label = { Text(t.label) }
                        )
                    }
                }
                Spacer(Modifier.height(4.dp))
                Text("Default Calling Route", style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(horizontal = 4.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(
                        CallMethod.KEY_ASK to "Ask",
                        CallMethod.KEY_SIM_1 to "SIM 1",
                        CallMethod.KEY_SIM_2 to "SIM 2"
                    ).forEach { (key, label) ->
                        FilterChip(
                            selected = settings.defaultCallMethodKey == key,
                            onClick = { onUpdateDefaultCallMethod(key) },
                            label = { Text(label) }
                        )
                    }
                }
                SwitchSettingRow("Keypad Vibration", settings.vibrationEnabled) { onUpdateBool("vibration", it) }
                SwitchSettingRow("Call Waiting", settings.callWaitingEnabled) { onUpdateBool("call_waiting", it) }
                SwitchSettingRow("Do Not Disturb (DND)", settings.dndEnabled) { onUpdateBool("dnd", it) }
                SwitchSettingRow("Auto-Redial on Failure", settings.autoRedial) { onUpdateBool("auto_redial", it) }
                SwitchSettingRow("SIP Registration Notification", settings.showSipRegNotification) { onUpdateBool("sip_reg_notif", it) }
            }
        }

        // Privacy, Recordings, Backup & About
        item {
            SettingsGroup("Security, Privacy & Data") {
                SwitchSettingRow("Biometric App Lock", settings.biometricLockEnabled) { onUpdateBool("biometric_lock", it) }
                SettingsNavRow(Icons.Rounded.RecordVoiceOver, "Call Recordings", "${recordings.size} encrypted VoIP recording(s)", onClick = { subPage = SettingsSubPage.RECORDINGS })
                SettingsNavRow(Icons.Rounded.Block, "Blocked Numbers", "${blockedNumbers.size} blocked", onClick = { subPage = SettingsSubPage.BLOCKED })
                SettingsNavRow(Icons.Rounded.Lock, "Encrypted Backup", "Export PBKDF2 + AES-256 JSON", onClick = { showBackupDialog = true })
                SettingsNavRow(Icons.Rounded.Security, "Permissions & Privacy Policy", "Inspect all permissions", onClick = { subPage = SettingsSubPage.PRIVACY })
                SettingsNavRow(Icons.Rounded.Info, "About IP CALL", "Version ${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})", onClick = { showAboutDialog = true })
            }
        }
    }

    if (showBackupDialog) {
        var pass by remember { mutableStateOf("") }
        var status by remember { mutableStateOf<String?>(null) }
        AlertDialog(
            onDismissRequest = { showBackupDialog = false },
            title = { Text("Export Encrypted Backup") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Account metadata (excluding plaintext passwords) is encrypted with your passphrase via PBKDF2WithHmacSHA256 + AES-256-GCM.", style = MaterialTheme.typography.bodyMedium)
                    OutlinedTextField(pass, { pass = it }, label = { Text("Passphrase (min 6 chars)") }, visualTransformation = PasswordVisualTransformation(), singleLine = true)
                    status?.let { Text(it, style = MaterialTheme.typography.labelSmall, color = StatusRed) }
                }
            },
            confirmButton = {
                Button(onClick = {
                    scope.launch {
                        onExportEncryptedBackup(pass).onSuccess { blob ->
                            val intent = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_SUBJECT, "IP CALL Encrypted Backup")
                                putExtra(Intent.EXTRA_TEXT, blob)
                            }
                            context.startActivity(Intent.createChooser(intent, "Share Encrypted Backup"))
                            showBackupDialog = false
                        }.onFailure { status = it.message }
                    }
                }) { Text("Encrypt & Share") }
            },
            dismissButton = { TextButton(onClick = { showBackupDialog = false }) { Text("Cancel") } }
        )
    }

    if (showAboutDialog) {
        AlertDialog(
            onDismissRequest = { showAboutDialog = false },
            title = { Text("About IP CALL") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("IP CALL v${BuildConfig.VERSION_NAME} (Build ${BuildConfig.VERSION_CODE})", style = MaterialTheme.typography.titleMedium)
                    Text("Package: ${BuildConfig.APPLICATION_ID}", style = MaterialTheme.typography.bodyMedium.copy(fontFamily = JetBrainsMono))
                    Text("Native Kotlin + Jetpack Compose + Material 3 + Android Telecom + RFC 3261 SIP Engine + Room + DataStore + Android Keystore AES-256-GCM.", style = MaterialTheme.typography.bodyMedium)
                    Text("Open-source licenses: AndroidX, Jetpack Compose, Kotlin Coroutines, OkHttp, Retrofit, Moshi, Coil.", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            },
            confirmButton = { Button(onClick = { showAboutDialog = false }) { Text("Close") } }
        )
    }
}

@Composable
private fun SettingsGroup(title: String, content: @Composable () -> Unit) {
    Surface(
        shape = RoundedCornerShape(20.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(title, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp))
            content()
        }
    }
}

@Composable
private fun SettingsNavRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    testTag: String = ""
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 6.dp, vertical = 10.dp)
            .let { if (testTag.isNotEmpty()) it.testTag(testTag) else it },
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(22.dp))
        Spacer(Modifier.width(14.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(subtitle, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Icon(Icons.Rounded.ChevronRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun SwitchSettingRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 6.dp, vertical = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
private fun PermRow(label: String, granted: Boolean) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = MaterialTheme.typography.bodyMedium)
        StatusDotBadge(if (granted) "Granted" else "Missing", if (granted) StatusGreen else StatusRed)
    }
}
