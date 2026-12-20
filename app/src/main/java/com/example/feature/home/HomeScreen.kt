package com.example.feature.home

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.CallMade
import androidx.compose.material.icons.automirrored.rounded.CallMissed
import androidx.compose.material.icons.automirrored.rounded.CallReceived
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.CellTower
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Dialpad
import androidx.compose.material.icons.rounded.NetworkCheck
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.SimCard
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.common.CallDirection
import com.example.core.common.ContactInfo
import com.example.core.common.NetworkStatus
import com.example.core.common.PhoneNumberHelper
import com.example.core.common.SimCardInfo
import com.example.core.common.SipRegistrationState
import com.example.core.database.CallRecordEntity
import com.example.core.database.SipAccountEntity
import com.example.data.remote.BalanceProvider
import com.example.sip.model.SipAccountRuntimeStatus
import com.example.ui.components.AvatarCircle
import com.example.ui.components.EmptyStateView
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusDotBadge
import com.example.ui.components.sipStatusColor
import com.example.ui.theme.DeepBlueContainer
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.NavySurfaceElevated
import com.example.ui.theme.SkyAccent
import com.example.ui.theme.StatusAmber
import com.example.ui.theme.StatusGreen
import com.example.ui.theme.StatusRed
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun HomeScreen(
    sipAccounts: List<SipAccountEntity>,
    sipStatuses: Map<Long, SipAccountRuntimeStatus>,
    simCards: List<SimCardInfo>,
    networkStatus: NetworkStatus,
    favorites: List<ContactInfo>,
    recentCalls: List<CallRecordEntity>,
    onOpenSipAccounts: () -> Unit,
    onOpenBalance: () -> Unit,
    onOpenDiagnostics: () -> Unit,
    onOpenRecents: () -> Unit,
    onOpenKeypad: () -> Unit,
    onRefreshBalance: (SipAccountEntity) -> Unit,
    onQuickCall: (String, String?) -> Unit,
    onRefreshSystem: () -> Unit
) {
    val primarySip = sipAccounts.firstOrNull { it.isDefault } ?: sipAccounts.firstOrNull()
    val primaryStatus = primarySip?.let { acct ->
        if (!acct.enabled) SipRegistrationState.DISABLED
        else sipStatuses[acct.id]?.state ?: SipRegistrationState.DISCONNECTED
    } ?: SipRegistrationState.DISCONNECTED
    val missedCount = recentCalls.count { it.direction == CallDirection.MISSED.name }
    val primaryLatency = primarySip?.let { sipStatuses[it.id]?.latencyMs }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("home_screen"),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        // Top Branding Bar
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(RoundedCornerShape(12.dp))
                            .background(
                                Brush.linearGradient(listOf(ElectricBlue, SkyAccent))
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Call,
                            contentDescription = "IP CALL",
                            tint = Color.White,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    Column {
                        Text(
                            text = "IP CALL",
                            style = MaterialTheme.typography.headlineMedium.copy(
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 0.8.sp
                            ),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Dual SIM & SIP Telephony",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
                Row {
                    IconButton(
                        onClick = onRefreshSystem,
                        modifier = Modifier.testTag("home_refresh_button")
                    ) {
                        Icon(Icons.Rounded.Refresh, "Refresh status", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    IconButton(
                        onClick = onOpenSipAccounts,
                        modifier = Modifier.testTag("home_sip_manage_button")
                    ) {
                        Icon(Icons.Rounded.Settings, "Manage SIP accounts", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }

        // SIP Status + Balance Hero Card
        item {
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = Color.Transparent,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(24.dp))
                    .background(
                        Brush.linearGradient(
                            listOf(
                                DeepBlueContainer,
                                NavySurfaceElevated
                            )
                        )
                    )
                    .border(
                        1.dp,
                        Brush.linearGradient(
                            listOf(ElectricBlue.copy(alpha = 0.45f), Color.Transparent)
                        ),
                        RoundedCornerShape(24.dp)
                    )
                    .clickable(onClick = if (primarySip != null) onOpenBalance else onOpenSipAccounts)
                    .testTag("home_sip_hero_card")
            ) {
                Column(modifier = Modifier.padding(18.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        StatusDotBadge(
                            label = if (primarySip == null) "No SIP Account" else primaryStatus.label,
                            color = if (primarySip == null) StatusRed else sipStatusColor(primaryStatus)
                        )
                        if (primaryLatency != null && primaryStatus == SipRegistrationState.REGISTERED) {
                            Text(
                                text = "$primaryLatency ms",
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono),
                                color = StatusGreen
                            )
                        } else if (primarySip != null) {
                            Text(
                                text = primarySip.transport,
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono),
                                color = SkyAccent
                            )
                        }
                    }

                    Spacer(Modifier.height(14.dp))

                    if (primarySip == null) {
                        Text(
                            text = "Connect your SIP provider",
                            style = MaterialTheme.typography.titleLarge,
                            color = Color.White
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "Add up to multiple VoIP accounts with UDP, TCP, or strict TLS and real balance API integration.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color(0xFFB8C7E0)
                        )
                        Spacer(Modifier.height(14.dp))
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            modifier = Modifier
                                .clip(RoundedCornerShape(12.dp))
                                .background(ElectricBlue)
                                .clickable(onClick = onOpenSipAccounts)
                                .padding(horizontal = 14.dp, vertical = 10.dp)
                                .testTag("home_add_sip_cta")
                        ) {
                            Icon(Icons.Rounded.Add, null, tint = Color.White, modifier = Modifier.size(18.dp))
                            Text("Add SIP Account", style = MaterialTheme.typography.labelLarge, color = Color.White)
                        }
                    } else {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.Bottom
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = primarySip.accountName,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = SkyAccent
                                )
                                Text(
                                    text = "${primarySip.username}@${primarySip.serverDomain}",
                                    style = MaterialTheme.typography.bodyMedium.copy(fontFamily = JetBrainsMono),
                                    color = Color(0xFFD6E3F8),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(Modifier.height(10.dp))
                                val balanceText = when {
                                    primarySip.lastBalanceAmount != null -> PhoneNumberHelper.formatCurrency(
                                        primarySip.lastBalanceAmount,
                                        primarySip.lastBalanceCurrency ?: "USD"
                                    )
                                    !primarySip.lastBalanceRemainingCredit.isNullOrBlank() -> primarySip.lastBalanceRemainingCredit
                                    else -> null
                                }
                                if (balanceText != null) {
                                    Text(
                                        text = balanceText,
                                        style = MaterialTheme.typography.displayLarge.copy(
                                            fontFamily = JetBrainsMono,
                                            fontSize = 30.sp
                                        ),
                                        color = Color.White
                                    )
                                    Text(
                                        text = "Provider balance",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color(0xFF94A3B8)
                                    )
                                } else {
                                    Text(
                                        text = BalanceProvider.UNAVAILABLE_MESSAGE,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = Color(0xFFB8C7E0)
                                    )
                                }
                            }
                            IconButton(
                                onClick = { onRefreshBalance(primarySip) },
                                modifier = Modifier.testTag("home_balance_refresh")
                            ) {
                                Icon(Icons.Rounded.AccountBalanceWallet, "Refresh balance", tint = SkyAccent)
                            }
                        }

                        val err = sipStatuses[primarySip.id]?.lastError
                        if (primaryStatus == SipRegistrationState.FAILED && !err.isNullOrBlank()) {
                            Spacer(Modifier.height(8.dp))
                            Text(
                                text = err,
                                style = MaterialTheme.typography.labelSmall,
                                color = StatusRed,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }

        // Network Connectivity & Quality Strip
        item {
            Surface(
                shape = RoundedCornerShape(18.dp),
                color = MaterialTheme.colorScheme.surfaceContainer,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(18.dp))
                    .clickable(onClick = onOpenDiagnostics)
                    .testTag("home_network_card")
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    val netColor = when {
                        !networkStatus.isConnected -> StatusRed
                        networkStatus.hasInternet -> StatusGreen
                        else -> StatusAmber
                    }
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(netColor.copy(alpha = 0.14f)),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = when {
                                !networkStatus.isConnected -> Icons.Rounded.WifiOff
                                networkStatus.isWifi -> Icons.Rounded.Wifi
                                else -> Icons.Rounded.CellTower
                            },
                            contentDescription = "Network",
                            tint = netColor,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "${networkStatus.networkType} • ${if (networkStatus.hasInternet) "Online" else "No internet"}",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = if (primaryLatency != null) "SIP RTT ${primaryLatency}ms • Tap for diagnostics"
                            else "Tap for STUN, DNS & SIP reachability test",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Icon(Icons.Rounded.NetworkCheck, null, tint = MaterialTheme.colorScheme.primary)
                }
            }
        }

        // Missed Call Alert Banner
        if (missedCount > 0) {
            item {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = StatusRed.copy(alpha = 0.12f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .border(1.dp, StatusRed.copy(alpha = 0.35f), RoundedCornerShape(16.dp))
                        .clip(RoundedCornerShape(16.dp))
                        .clickable(onClick = onOpenRecents)
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.AutoMirrored.Rounded.CallMissed, null, tint = StatusRed)
                        Spacer(Modifier.width(10.dp))
                        Text(
                            text = "$missedCount missed call${if (missedCount > 1) "s" else ""} in history",
                            style = MaterialTheme.typography.titleMedium,
                            color = StatusRed,
                            modifier = Modifier.weight(1f)
                        )
                        Icon(Icons.Rounded.ChevronRight, null, tint = StatusRed)
                    }
                }
            }
        }

        // Dual SIM Cards Status
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                for (slot in 0..1) {
                    val sim = simCards.firstOrNull { it.slotIndex == slot }
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        modifier = Modifier
                            .weight(1f)
                            .border(
                                1.dp,
                                MaterialTheme.colorScheme.outline.copy(alpha = 0.4f),
                                RoundedCornerShape(18.dp)
                            )
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    Icons.Rounded.SimCard,
                                    contentDescription = "SIM ${slot + 1}",
                                    tint = if (sim != null) StatusGreen else MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = if (sim != null) "ACTIVE" else "EMPTY",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (sim != null) StatusGreen else MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Spacer(Modifier.height(8.dp))
                            Text(
                                text = "SIM ${slot + 1}",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = sim?.carrierName ?: "Not detected",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            if (!sim?.phoneNumber.isNullOrBlank()) {
                                Text(
                                    text = sim!!.phoneNumber!!,
                                    style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono),
                                    color = MaterialTheme.colorScheme.primary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }

        // Quick Actions Strip
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                QuickActionTile(
                    icon = Icons.Rounded.Dialpad,
                    label = "Keypad",
                    onClick = onOpenKeypad,
                    modifier = Modifier.weight(1f),
                    testTag = "quick_action_keypad"
                )
                QuickActionTile(
                    icon = Icons.Rounded.Speed,
                    label = "SIP Accounts",
                    onClick = onOpenSipAccounts,
                    modifier = Modifier.weight(1f),
                    testTag = "quick_action_sip"
                )
                QuickActionTile(
                    icon = Icons.Rounded.AccountBalanceWallet,
                    label = "Balance",
                    onClick = onOpenBalance,
                    modifier = Modifier.weight(1f),
                    testTag = "quick_action_balance"
                )
            }
        }

        // Favorites Strip
        if (favorites.isNotEmpty()) {
            item {
                SectionHeader(title = "Favorites")
                Spacer(Modifier.height(6.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(favorites.take(10), key = { it.lookupKey }) { contact ->
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier
                                .width(72.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .clickable {
                                    contact.phoneNumbers.firstOrNull()?.number?.let { num ->
                                        onQuickCall(num, contact.displayName)
                                    }
                                }
                                .padding(vertical = 6.dp)
                        ) {
                            AvatarCircle(name = contact.displayName, photoUri = contact.photoUri, size = 50.dp)
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = contact.displayName.substringBefore(' '),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }

        // Recent Calls Preview
        item {
            SectionHeader(
                title = "Recent Calls",
                actionLabel = if (recentCalls.isNotEmpty()) "View all" else null,
                onAction = onOpenRecents
            )
        }

        if (recentCalls.isEmpty()) {
            item {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    EmptyStateView(
                        icon = Icons.Rounded.Call,
                        title = "No calls yet",
                        subtitle = "Make a cellular SIM call or connect a SIP account to see call history here.",
                        actionLabel = "Open Keypad",
                        onAction = onOpenKeypad
                    )
                }
            }
        } else {
            items(recentCalls.take(5), key = { "${it.origin}_${it.id}" }) { record ->
                RecentPreviewRow(
                    record = record,
                    onClick = { onQuickCall(record.number, record.displayName) }
                )
            }
        }

        item { Spacer(Modifier.height(12.dp)) }
    }
}

@Composable
private fun QuickActionTile(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    testTag: String
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .testTag(testTag)
    ) {
        Column(
            modifier = Modifier.padding(vertical = 14.dp, horizontal = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(icon, contentDescription = label, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(22.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun RecentPreviewRow(
    record: CallRecordEntity,
    onClick: () -> Unit
) {
    val timeFmt = SimpleDateFormat("MMM d, HH:mm", Locale.getDefault())
    val dirIcon = when (record.direction) {
        CallDirection.INCOMING.name -> Icons.AutoMirrored.Rounded.CallReceived
        CallDirection.OUTGOING.name -> Icons.AutoMirrored.Rounded.CallMade
        else -> Icons.AutoMirrored.Rounded.CallMissed
    }
    val dirColor = when (record.direction) {
        CallDirection.MISSED.name, CallDirection.REJECTED.name -> StatusRed
        CallDirection.OUTGOING.name -> SkyAccent
        else -> StatusGreen
    }
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            AvatarCircle(name = record.displayName, size = 42.dp, accent = dirColor)
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = record.displayName,
                    style = MaterialTheme.typography.titleMedium,
                    color = if (record.direction == CallDirection.MISSED.name) StatusRed else MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(dirIcon, null, tint = dirColor, modifier = Modifier.size(14.dp))
                    Text(
                        text = "${record.sourceLabel} • ${timeFmt.format(Date(record.timestamp))}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Icon(Icons.Rounded.Call, "Call back", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
        }
    }
}
