package com.example.feature.balance

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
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
import androidx.compose.material.icons.rounded.OpenInBrowser
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.common.CallDirection
import com.example.core.common.PhoneNumberHelper
import com.example.core.common.SipRegistrationState
import com.example.core.database.CallRecordEntity
import com.example.core.database.SipAccountEntity
import com.example.data.remote.BalanceProvider
import com.example.sip.model.SipAccountRuntimeStatus
import com.example.ui.components.EmptyStateView
import com.example.ui.components.StatusDotBadge
import com.example.ui.components.sipStatusColor
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.SkyAccent
import com.example.ui.theme.StatusRed
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BalanceScreen(
    accounts: List<SipAccountEntity>,
    statuses: Map<Long, SipAccountRuntimeStatus>,
    allRecords: List<CallRecordEntity>,
    busyIds: Set<Long>,
    onBack: () -> Unit,
    onRefreshBalance: (SipAccountEntity) -> Unit,
    onOpenSipAccounts: () -> Unit
) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current
    val fmt = remember { SimpleDateFormat("MMM d, HH:mm", Locale.getDefault()) }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text("SIP Balance & Usage") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back")
                    }
                }
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            contentPadding = PaddingValues(bottom = 32.dp)
        ) {
            if (accounts.isEmpty()) {
                item {
                    EmptyStateView(
                        icon = Icons.Rounded.AccountBalanceWallet,
                        title = "No SIP accounts",
                        subtitle = "Add a SIP account and optionally link its HTTPS balance API or USSD code.",
                        actionLabel = "Configure SIP Accounts",
                        onAction = onOpenSipAccounts
                    )
                }
            }

            items(accounts, key = { it.id }) { acct ->
                val state = if (!acct.enabled) SipRegistrationState.DISABLED
                else statuses[acct.id]?.state ?: SipRegistrationState.DISCONNECTED
                val acctRecords = allRecords.filter { it.sipAccountId == acct.id }
                val totalSec = acctRecords.sumOf { it.durationSec }
                val inSec = acctRecords.filter { it.direction == CallDirection.INCOMING.name }.sumOf { it.durationSec }
                val outSec = acctRecords.filter { it.direction == CallDirection.OUTGOING.name }.sumOf { it.durationSec }
                val isBusy = acct.id in busyIds

                Surface(
                    shape = RoundedCornerShape(22.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column {
                                Text(acct.accountName, style = MaterialTheme.typography.titleLarge)
                                Text(
                                    acct.providerName.ifBlank { acct.serverDomain },
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = SkyAccent
                                )
                                Text(
                                    acct.username,
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            StatusDotBadge(label = state.label, color = sipStatusColor(state))
                        }

                        if (acct.lastBalanceAmount != null) {
                            Text(
                                text = PhoneNumberHelper.formatCurrency(
                                    acct.lastBalanceAmount,
                                    acct.lastBalanceCurrency ?: "USD"
                                ),
                                style = MaterialTheme.typography.displayLarge.copy(
                                    fontFamily = JetBrainsMono,
                                    fontSize = 32.sp
                                )
                            )
                        } else if (!acct.lastBalanceRemainingCredit.isNullOrBlank()) {
                            Text(
                                text = acct.lastBalanceRemainingCredit,
                                style = MaterialTheme.typography.headlineMedium.copy(fontFamily = JetBrainsMono)
                            )
                        } else {
                            Text(
                                text = acct.lastBalanceError ?: BalanceProvider.UNAVAILABLE_MESSAGE,
                                style = MaterialTheme.typography.bodyMedium,
                                color = if (acct.lastBalanceError != null && acct.balanceApiUrl.isNotBlank()) StatusRed
                                else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        acct.lastBalanceUpdatedAt?.let { ts ->
                            Text(
                                "Last updated: ${fmt.format(Date(ts))}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        // Real Usage Stats from local Room records
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceContainerHigh,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(12.dp),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                StatColumn("Total", PhoneNumberHelper.formatDuration(totalSec))
                                StatColumn("Incoming", PhoneNumberHelper.formatDuration(inSec))
                                StatColumn("Outgoing", PhoneNumberHelper.formatDuration(outSec))
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = { onRefreshBalance(acct) },
                                enabled = !isBusy,
                                modifier = Modifier.weight(1f)
                            ) {
                                if (isBusy) {
                                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                                } else {
                                    Icon(Icons.Rounded.Refresh, null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Refresh Balance")
                                }
                            }
                            if (acct.balanceRechargeUrl.startsWith("https://", true)) {
                                OutlinedButton(onClick = {
                                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(acct.balanceRechargeUrl)))
                                }) {
                                    Icon(Icons.Rounded.OpenInBrowser, "Recharge", modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StatColumn(label: String, value: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.titleMedium.copy(fontFamily = JetBrainsMono))
    }
}
