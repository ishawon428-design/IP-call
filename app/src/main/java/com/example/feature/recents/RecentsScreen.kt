package com.example.feature.recents

import android.content.Intent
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.CallMade
import androidx.compose.material.icons.automirrored.rounded.CallMissed
import androidx.compose.material.icons.automirrored.rounded.CallReceived
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.core.common.CallDirection
import com.example.core.common.CallRecordOrigin
import com.example.core.common.CallSourceType
import com.example.core.common.PhoneNumberHelper
import com.example.core.database.CallRecordEntity
import com.example.ui.components.AvatarCircle
import com.example.ui.components.EmptyStateView
import com.example.ui.components.StatusDotBadge
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.SkyAccent
import com.example.ui.theme.StatusGreen
import com.example.ui.theme.StatusRed
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun RecentsScreen(
    records: List<CallRecordEntity>,
    onRedial: (String, String) -> Unit,
    onDeleteRecord: (CallRecordEntity) -> Unit,
    onClearAppRecords: () -> Unit,
    onExportCsv: suspend () -> String
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var search by remember { mutableStateOf("") }
    var filter by remember { mutableStateOf("All") }

    val filters = listOf("All", "Incoming", "Outgoing", "Missed", "Rejected", "SIP", "SIM 1", "SIM 2")

    val filtered = remember(records, search, filter) {
        records.filter { r ->
            val matchFilter = when (filter) {
                "Incoming" -> r.direction == CallDirection.INCOMING.name
                "Outgoing" -> r.direction == CallDirection.OUTGOING.name
                "Missed" -> r.direction == CallDirection.MISSED.name
                "Rejected" -> r.direction == CallDirection.REJECTED.name
                "SIP" -> r.sourceType == CallSourceType.SIP.name
                "SIM 1" -> r.sourceType == CallSourceType.SIM_1.name
                "SIM 2" -> r.sourceType == CallSourceType.SIM_2.name
                else -> true
            }
            val matchSearch = search.isBlank() ||
                r.displayName.contains(search, true) ||
                r.number.contains(search, true) ||
                r.sourceLabel.contains(search, true)
            matchFilter && matchSearch
        }
    }

    val timeFmt = remember { SimpleDateFormat("MMM d • HH:mm", Locale.getDefault()) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp)
            .testTag("recents_screen")
    ) {
        Spacer(Modifier.height(10.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text("Recents", style = MaterialTheme.typography.headlineLarge)
            Row {
                IconButton(
                    onClick = {
                        scope.launch {
                            val csv = onExportCsv()
                            val intent = Intent(Intent.ACTION_SEND).apply {
                                type = "text/csv"
                                putExtra(Intent.EXTRA_SUBJECT, "IP CALL Records")
                                putExtra(Intent.EXTRA_TEXT, csv)
                            }
                            context.startActivity(Intent.createChooser(intent, "Export IP CALL records"))
                        }
                    },
                    modifier = Modifier.testTag("export_call_records_button")
                ) {
                    Icon(Icons.Rounded.FileDownload, "Export app-owned CSV", tint = MaterialTheme.colorScheme.primary)
                }
                IconButton(
                    onClick = onClearAppRecords,
                    modifier = Modifier.testTag("clear_call_records_button")
                ) {
                    Icon(Icons.Rounded.DeleteSweep, "Clear IP CALL records", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }

        Spacer(Modifier.height(10.dp))
        OutlinedTextField(
            value = search,
            onValueChange = { search = it },
            placeholder = { Text("Search name, number, SIP account") },
            leadingIcon = { Icon(Icons.Rounded.Search, null) },
            singleLine = true,
            shape = RoundedCornerShape(16.dp),
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(10.dp))

        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(filters) { tab ->
                FilterChip(
                    selected = filter == tab,
                    onClick = { filter = tab },
                    label = { Text(tab) }
                )
            }
        }
        Spacer(Modifier.height(10.dp))

        if (filtered.isEmpty()) {
            EmptyStateView(
                icon = Icons.Rounded.History,
                title = "No call records",
                subtitle = "Calls placed or received via SIM or SIP appear here. App-owned records are clearly distinguished from Android system call logs."
            )
        } else {
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(bottom = 24.dp)
            ) {
                items(filtered, key = { "${it.origin}_${it.id}" }) { record ->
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
                    val isAppOwned = record.origin == CallRecordOrigin.APP_OWNED.name
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .clickable { onRedial(record.number, record.displayName) }
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            AvatarCircle(name = record.displayName, size = 44.dp, accent = dirColor)
                            Spacer(Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = record.displayName,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = if (record.direction == CallDirection.MISSED.name) StatusRed
                                        else MaterialTheme.colorScheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false)
                                    )
                                    StatusDotBadge(
                                        label = if (isAppOwned) "IP CALL" else "System Log",
                                        color = if (isAppOwned) SkyAccent else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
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
                                    if (record.durationSec > 0) {
                                        Text(
                                            text = PhoneNumberHelper.formatDuration(record.durationSec),
                                            style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono),
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                }
                            }
                            if (isAppOwned) {
                                IconButton(onClick = { onDeleteRecord(record) }) {
                                    Icon(Icons.Rounded.Delete, "Delete record", tint = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.size(18.dp))
                                }
                            }
                            IconButton(onClick = { onRedial(record.number, record.displayName) }) {
                                Icon(Icons.Rounded.Call, "Redial", tint = MaterialTheme.colorScheme.primary)
                            }
                        }
                    }
                }
            }
        }
    }
}
