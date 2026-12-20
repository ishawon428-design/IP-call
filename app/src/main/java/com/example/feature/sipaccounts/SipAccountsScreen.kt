package com.example.feature.sipaccounts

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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.core.common.BalanceAuthType
import com.example.core.common.SipRegistrationState
import com.example.core.common.SipTransport
import com.example.core.database.SipAccountEntity
import com.example.sip.model.SipAccountRuntimeStatus
import com.example.ui.components.EmptyStateView
import com.example.ui.components.StatusDotBadge
import com.example.ui.components.sipStatusColor
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.StatusAmber
import com.example.ui.theme.StatusGreen
import com.example.ui.theme.StatusRed
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SipAccountsScreen(
    accounts: List<SipAccountEntity>,
    statuses: Map<Long, SipAccountRuntimeStatus>,
    testRegResult: SipAccountRuntimeStatus?,
    onBack: () -> Unit,
    onToggleEnabled: (SipAccountEntity, Boolean) -> Unit,
    onSetDefault: (SipAccountEntity) -> Unit,
    onReconnect: (SipAccountEntity) -> Unit,
    onTestRegistration: (SipAccountEntity) -> Unit,
    onDelete: (SipAccountEntity) -> Unit,
    onSaveAccount: (
        existing: SipAccountEntity?,
        accountName: String,
        providerName: String,
        username: String,
        plainPassword: String,
        serverDomain: String,
        sipProxy: String,
        outboundProxy: String,
        port: Int,
        transport: String,
        authUsername: String,
        displayName: String,
        regExpirySec: Int,
        stunServer: String,
        turnServer: String,
        turnUsername: String,
        plainTurnPassword: String,
        codecCsv: String,
        srtpEnabled: Boolean,
        callerIdOverride: String,
        enabled: Boolean,
        priority: Int,
        isDefault: Boolean,
        balanceApiUrl: String,
        balanceHttpMethod: String,
        balanceAuthType: String,
        balanceApiHeaderName: String,
        plainBalanceToken: String,
        balanceAuthUsername: String,
        balanceJsonPath: String,
        balanceCurrencyPath: String,
        balanceCreditPath: String,
        balanceRechargeUrl: String,
        balanceUssdCode: String,
        balanceRefreshIntervalSec: Int
    ) -> Unit
) {
    BackHandler(onBack = onBack)
    var editingAccount by remember { mutableStateOf<SipAccountEntity?>(null) }
    var showEditor by remember { mutableStateOf(false) }
    val fmt = remember { SimpleDateFormat("MMM d, HH:mm:ss", Locale.getDefault()) }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text("SIP Accounts") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back")
                    }
                }
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = {
                    editingAccount = null
                    showEditor = true
                },
                modifier = Modifier.testTag("add_sip_account_fab")
            ) {
                Icon(Icons.Rounded.Add, "Add SIP account")
            }
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            contentPadding = PaddingValues(bottom = 88.dp)
        ) {
            item {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f)
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(Icons.Rounded.Security, null, tint = MaterialTheme.colorScheme.primary)
                        Text(
                            "Credentials are encrypted in Android Keystore. TLS strictly verifies server certificates. Status shows Registered only after real SIP 200 OK.",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }

            if (accounts.isEmpty()) {
                item {
                    EmptyStateView(
                        icon = Icons.Rounded.CloudDone,
                        title = "No SIP accounts yet",
                        subtitle = "Configure any standards-compliant SIP provider (Asterisk, FreePBX, VoIP.ms, Telnyx, Callcentric, etc.).",
                        actionLabel = "Add First Account",
                        onAction = {
                            editingAccount = null
                            showEditor = true
                        }
                    )
                }
            }

            items(accounts, key = { it.id }) { acct ->
                val runtime = statuses[acct.id]
                val state = when {
                    !acct.enabled -> SipRegistrationState.DISABLED
                    else -> runtime?.state ?: SipRegistrationState.DISCONNECTED
                }
                val lastSuccess = runtime?.lastRegisteredAt ?: acct.lastRegSuccessAt
                val errMsg = runtime?.lastError ?: if (state == SipRegistrationState.FAILED) acct.lastRegError else null

                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(acct.accountName, style = MaterialTheme.typography.titleMedium)
                                    if (acct.isDefault) {
                                        Icon(Icons.Rounded.Star, "Default", tint = StatusAmber, modifier = Modifier.size(16.dp))
                                    }
                                }
                                Text(
                                    "${acct.username}@${acct.serverDomain}:${acct.port} (${acct.transport})",
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            Switch(
                                checked = acct.enabled,
                                onCheckedChange = { onToggleEnabled(acct, it) }
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            StatusDotBadge(label = state.label, color = sipStatusColor(state))
                            val lat = runtime?.latencyMs ?: acct.lastRegLatencyMs
                            if (lat != null) {
                                Text(
                                    "RTT ${lat}ms",
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono),
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }

                        if (!errMsg.isNullOrBlank()) {
                            Text(errMsg, style = MaterialTheme.typography.labelSmall, color = StatusRed)
                        }
                        if (lastSuccess != null) {
                            Text(
                                "Last 200 OK: ${fmt.format(Date(lastSuccess))}",
                                style = MaterialTheme.typography.labelSmall,
                                color = StatusGreen
                            )
                        }
                        if (testRegResult != null && testRegResult.accountId == acct.id) {
                            Text(
                                "Test: ${testRegResult.state.label}${testRegResult.lastError?.let { " — $it" }.orEmpty()}",
                                style = MaterialTheme.typography.labelSmall,
                                color = sipStatusColor(testRegResult.state)
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = { onTestRegistration(acct) },
                                modifier = Modifier.weight(1f)
                            ) {
                                Text("Test")
                            }
                            OutlinedButton(
                                onClick = { onReconnect(acct) },
                                modifier = Modifier.weight(1f)
                            ) {
                                Icon(Icons.Rounded.Refresh, null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Sync")
                            }
                            IconButton(onClick = { onSetDefault(acct) }) {
                                Icon(Icons.Rounded.Star, "Set default", tint = if (acct.isDefault) StatusAmber else MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            IconButton(onClick = {
                                editingAccount = acct
                                showEditor = true
                            }) {
                                Icon(Icons.Rounded.Edit, "Edit")
                            }
                            IconButton(onClick = { onDelete(acct) }) {
                                Icon(Icons.Rounded.Delete, "Delete", tint = StatusRed)
                            }
                        }
                    }
                }
            }
        }
    }

    if (showEditor) {
        SipAccountEditorSheet(
            existing = editingAccount,
            onDismiss = { showEditor = false },
            onSave = {
                onSaveAccount(
                    editingAccount,
                    it.accountName, it.providerName, it.username, it.password, it.serverDomain,
                    it.sipProxy, it.outboundProxy, it.port, it.transport, it.authUsername,
                    it.displayName, it.regExpiry, it.stunServer, it.turnServer, it.turnUsername,
                    it.turnPassword, it.codecCsv, it.srtp, it.callerId, it.enabled, it.priority,
                    it.isDefault, it.balanceApiUrl, it.balanceMethod, it.balanceAuthType,
                    it.balanceHeaderName, it.balanceToken, it.balanceAuthUser, it.balanceJsonPath,
                    it.balanceCurrencyPath, it.balanceCreditPath, it.balanceRechargeUrl,
                    it.balanceUssdCode, it.balanceRefreshSec
                )
                showEditor = false
            }
        )
    }
}

private data class SipEditorFormState(
    val accountName: String,
    val providerName: String,
    val username: String,
    val password: String,
    val serverDomain: String,
    val sipProxy: String,
    val outboundProxy: String,
    val port: Int,
    val transport: String,
    val authUsername: String,
    val displayName: String,
    val regExpiry: Int,
    val stunServer: String,
    val turnServer: String,
    val turnUsername: String,
    val turnPassword: String,
    val codecCsv: String,
    val srtp: Boolean,
    val callerId: String,
    val enabled: Boolean,
    val priority: Int,
    val isDefault: Boolean,
    val balanceApiUrl: String,
    val balanceMethod: String,
    val balanceAuthType: String,
    val balanceHeaderName: String,
    val balanceToken: String,
    val balanceAuthUser: String,
    val balanceJsonPath: String,
    val balanceCurrencyPath: String,
    val balanceCreditPath: String,
    val balanceRechargeUrl: String,
    val balanceUssdCode: String,
    val balanceRefreshSec: Int
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun SipAccountEditorSheet(
    existing: SipAccountEntity?,
    onDismiss: () -> Unit,
    onSave: (SipEditorFormState) -> Unit
) {
    var accountName by remember { mutableStateOf(existing?.accountName ?: "") }
    var providerName by remember { mutableStateOf(existing?.providerName ?: "") }
    var username by remember { mutableStateOf(existing?.username ?: "") }
    var password by remember { mutableStateOf("") }
    var serverDomain by remember { mutableStateOf(existing?.serverDomain ?: "") }
    var sipProxy by remember { mutableStateOf(existing?.sipProxy ?: "") }
    var outboundProxy by remember { mutableStateOf(existing?.outboundProxy ?: "") }
    var transport by remember { mutableStateOf(existing?.transport ?: SipTransport.UDP.name) }
    var portText by remember { mutableStateOf((existing?.port ?: 5060).toString()) }
    var authUsername by remember { mutableStateOf(existing?.authUsername ?: "") }
    var displayName by remember { mutableStateOf(existing?.displayName ?: "") }
    var regExpiryText by remember { mutableStateOf((existing?.registrationExpirySec ?: 300).toString()) }
    var stunServer by remember { mutableStateOf(existing?.stunServer ?: "stun.l.google.com:19302") }
    var turnServer by remember { mutableStateOf(existing?.turnServer ?: "") }
    var turnUsername by remember { mutableStateOf(existing?.turnUsername ?: "") }
    var turnPassword by remember { mutableStateOf("") }
    var codecCsv by remember { mutableStateOf(existing?.codecPreferencesCsv ?: "PCMU,PCMA,OPUS,G722") }
    var srtp by remember { mutableStateOf(existing?.srtpEnabled ?: false) }
    var callerId by remember { mutableStateOf(existing?.callerIdOverride ?: "") }
    var enabled by remember { mutableStateOf(existing?.enabled ?: true) }
    var isDefault by remember { mutableStateOf(existing?.isDefault ?: true) }
    // Balance API
    var balanceApiUrl by remember { mutableStateOf(existing?.balanceApiUrl ?: "") }
    var balanceAuthType by remember { mutableStateOf(existing?.balanceAuthType ?: BalanceAuthType.NONE.name) }
    var balanceHeaderName by remember { mutableStateOf(existing?.balanceApiHeaderName ?: "X-API-Key") }
    var balanceToken by remember { mutableStateOf("") }
    var balanceAuthUser by remember { mutableStateOf(existing?.balanceAuthUsername ?: "") }
    var balanceJsonPath by remember { mutableStateOf(existing?.balanceJsonPath ?: "balance") }
    var balanceCurrencyPath by remember { mutableStateOf(existing?.balanceCurrencyPath ?: "currency") }
    var balanceCreditPath by remember { mutableStateOf(existing?.balanceCreditPath ?: "") }
    var balanceRechargeUrl by remember { mutableStateOf(existing?.balanceRechargeUrl ?: "") }
    var balanceUssdCode by remember { mutableStateOf(existing?.balanceUssdCode ?: "") }

    ModalBottomSheet(onDismissRequest = onDismiss, containerColor = MaterialTheme.colorScheme.surface) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(if (existing == null) "Add SIP Account" else "Edit SIP Account", style = MaterialTheme.typography.headlineMedium)

            OutlinedTextField(accountName, { accountName = it }, label = { Text("Account Name (e.g. Office PBX)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(providerName, { providerName = it }, label = { Text("Provider Name (optional)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(username, { username = it }, label = { Text("SIP Username / Extension") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(
                value = password,
                onValueChange = { password = it },
                label = { Text(if (existing == null) "SIP Password" else "SIP Password (leave blank to keep)") },
                visualTransformation = PasswordVisualTransformation(),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            OutlinedTextField(serverDomain, { serverDomain = it }, label = { Text("SIP Server / Domain") }, singleLine = true, modifier = Modifier.fillMaxWidth())

            Text("Transport Protocol", style = MaterialTheme.typography.labelLarge)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                SipTransport.entries.forEach { t ->
                    FilterChip(
                        selected = transport == t.name,
                        onClick = {
                            transport = t.name
                            portText = t.defaultPort.toString()
                        },
                        label = { Text(t.label) }
                    )
                }
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(portText, { portText = it.filter(Char::isDigit) }, label = { Text("Port") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true, modifier = Modifier.weight(1f))
                OutlinedTextField(regExpiryText, { regExpiryText = it.filter(Char::isDigit) }, label = { Text("Expiry (s)") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), singleLine = true, modifier = Modifier.weight(1f))
            }
            OutlinedTextField(sipProxy, { sipProxy = it }, label = { Text("SIP Proxy (optional)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(outboundProxy, { outboundProxy = it }, label = { Text("Outbound Proxy (optional)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(authUsername, { authUsername = it }, label = { Text("Auth Username (optional)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(displayName, { displayName = it }, label = { Text("Display Name (optional)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(callerId, { callerId = it }, label = { Text("Caller ID Override (optional)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(stunServer, { stunServer = it }, label = { Text("STUN Server (host:port)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(turnServer, { turnServer = it }, label = { Text("TURN Server (optional)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(codecCsv, { codecCsv = it }, label = { Text("Codec Preferences (CSV)") }, singleLine = true, modifier = Modifier.fillMaxWidth())

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("Prefer SRTP Media Encryption")
                Switch(srtp, { srtp = it })
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("Enable Account")
                Switch(enabled, { enabled = it })
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("Set as Default SIP Account")
                Switch(isDefault, { isDefault = it })
            }

            Spacer(Modifier.height(6.dp))
            Text("Balance Provider API (HTTPS, Optional)", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
            Text(
                "Leave blank if your provider has no balance API. IP CALL never invents fake balances.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            OutlinedTextField(balanceApiUrl, { balanceApiUrl = it }, label = { Text("HTTPS Balance Endpoint URL") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(BalanceAuthType.NONE, BalanceAuthType.BEARER_TOKEN, BalanceAuthType.BASIC_AUTH, BalanceAuthType.API_KEY_HEADER).forEach { a ->
                    FilterChip(
                        selected = balanceAuthType == a.name,
                        onClick = { balanceAuthType = a.name },
                        label = { Text(a.name.take(6)) }
                    )
                }
            }
            if (balanceAuthType != BalanceAuthType.NONE.name && balanceAuthType != BalanceAuthType.USSD.name) {
                OutlinedTextField(
                    value = balanceToken,
                    onValueChange = { balanceToken = it },
                    label = { Text("API Token / Secret (encrypted)") },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
            if (balanceAuthType == BalanceAuthType.API_KEY_HEADER.name) {
                OutlinedTextField(balanceHeaderName, { balanceHeaderName = it }, label = { Text("Header Name") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            }
            if (balanceAuthType == BalanceAuthType.BASIC_AUTH.name) {
                OutlinedTextField(balanceAuthUser, { balanceAuthUser = it }, label = { Text("API Username") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(balanceJsonPath, { balanceJsonPath = it }, label = { Text("Balance JSON Path") }, singleLine = true, modifier = Modifier.weight(1f))
                OutlinedTextField(balanceCurrencyPath, { balanceCurrencyPath = it }, label = { Text("Currency Path") }, singleLine = true, modifier = Modifier.weight(1f))
            }
            OutlinedTextField(balanceCreditPath, { balanceCreditPath = it }, label = { Text("Remaining Credit Path (optional)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(balanceRechargeUrl, { balanceRechargeUrl = it }, label = { Text("Recharge Portal URL (optional)") }, singleLine = true, modifier = Modifier.fillMaxWidth())
            OutlinedTextField(balanceUssdCode, { balanceUssdCode = it }, label = { Text("SIM USSD Code (optional, e.g. *124#)") }, singleLine = true, modifier = Modifier.fillMaxWidth())

            Spacer(Modifier.height(8.dp))
            Button(
                onClick = {
                    if (accountName.isBlank() || username.isBlank() || serverDomain.isBlank()) return@Button
                    onSave(
                        SipEditorFormState(
                            accountName, providerName, username, password, serverDomain, sipProxy, outboundProxy,
                            portText.toIntOrNull() ?: 5060, transport, authUsername, displayName,
                            regExpiryText.toIntOrNull() ?: 300, stunServer, turnServer, turnUsername, turnPassword,
                            codecCsv, srtp, callerId, enabled, existing?.priority ?: 1, isDefault,
                            balanceApiUrl, "GET", balanceAuthType, balanceHeaderName, balanceToken,
                            balanceAuthUser, balanceJsonPath, balanceCurrencyPath, balanceCreditPath,
                            balanceRechargeUrl, balanceUssdCode, existing?.balanceRefreshIntervalSec ?: 300
                        )
                    )
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
                    .testTag("save_sip_account_button")
            ) {
                Text("Save & Connect")
            }
        }
    }
}
