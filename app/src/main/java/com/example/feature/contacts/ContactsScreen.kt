package com.example.feature.contacts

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
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.Contacts
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.StarOutline
import androidx.compose.material3.AlertDialog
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
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.core.common.ContactInfo
import com.example.ui.components.AvatarCircle
import com.example.ui.components.EmptyStateView
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.StatusAmber
import com.example.ui.theme.StatusRed

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ContactsScreen(
    contacts: List<ContactInfo>,
    hasContactsPermission: Boolean,
    onRequestPermission: () -> Unit,
    onAddContact: (String, String) -> Unit,
    onDeleteContact: (String) -> Unit,
    onToggleFavorite: (ContactInfo) -> Unit,
    onBlockNumber: (String) -> Unit,
    onCallNumber: (String, String) -> Unit,
    onSaveContactPrefs: (ContactInfo, String?, Int?, String) -> Unit
) {
    var search by remember { mutableStateOf("") }
    var filter by remember { mutableStateOf("All") }
    var showAddDialog by remember { mutableStateOf(false) }
    var selectedContact by remember { mutableStateOf<ContactInfo?>(null) }

    val filtered = remember(contacts, search, filter) {
        contacts.filter { c ->
            val matchFilter = when (filter) {
                "Favorites" -> c.isFavorite
                "Speed Dial" -> c.speedDialSlot != null
                else -> true
            }
            val matchSearch = search.isBlank() ||
                c.displayName.contains(search, true) ||
                c.phoneNumbers.any { it.number.contains(search, true) }
            matchFilter && matchSearch
        }
    }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        floatingActionButton = {
            if (hasContactsPermission) {
                FloatingActionButton(
                    onClick = { showAddDialog = true },
                    containerColor = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.testTag("add_contact_fab")
                ) {
                    Icon(Icons.Rounded.Add, "Add contact")
                }
            }
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(horizontal = 16.dp)
                .testTag("contacts_screen")
        ) {
            Spacer(Modifier.height(10.dp))
            Text("Contacts", style = MaterialTheme.typography.headlineLarge)
            Spacer(Modifier.height(12.dp))

            OutlinedTextField(
                value = search,
                onValueChange = { search = it },
                placeholder = { Text("Search name or number") },
                leadingIcon = { Icon(Icons.Rounded.Search, null) },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("contacts_search_input")
            )

            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("All", "Favorites", "Speed Dial").forEach { tab ->
                    FilterChip(
                        selected = filter == tab,
                        onClick = { filter = tab },
                        label = { Text(tab) }
                    )
                }
            }
            Spacer(Modifier.height(8.dp))

            if (!hasContactsPermission) {
                EmptyStateView(
                    icon = Icons.Rounded.Contacts,
                    title = "Contacts access needed",
                    subtitle = "Grant Contacts permission so IP CALL can display names, photos, and favorites when you dial.",
                    actionLabel = "Grant Permission",
                    onAction = onRequestPermission
                )
            } else if (filtered.isEmpty()) {
                EmptyStateView(
                    icon = Icons.Rounded.Contacts,
                    title = "No matching contacts",
                    subtitle = "Try another search term or tap + to add a new contact."
                )
            } else {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    contentPadding = PaddingValues(bottom = 88.dp)
                ) {
                    items(filtered, key = { it.lookupKey }) { contact ->
                        val primaryNum = contact.phoneNumbers.firstOrNull()?.number.orEmpty()
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(16.dp))
                                .clickable { selectedContact = contact }
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                AvatarCircle(name = contact.displayName, photoUri = contact.photoUri, size = 44.dp)
                                Spacer(Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = contact.displayName,
                                        style = MaterialTheme.typography.titleMedium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = primaryNum.ifBlank { "No number" },
                                        style = MaterialTheme.typography.bodyMedium.copy(fontFamily = JetBrainsMono),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                if (contact.isFavorite) {
                                    Icon(Icons.Rounded.Star, "Favorite", tint = StatusAmber, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                }
                                IconButton(
                                    onClick = { if (primaryNum.isNotBlank()) onCallNumber(primaryNum, contact.displayName) }
                                ) {
                                    Icon(Icons.Rounded.Call, "Call ${contact.displayName}", tint = MaterialTheme.colorScheme.primary)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAddDialog) {
        var name by remember { mutableStateOf("") }
        var number by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showAddDialog = false },
            title = { Text("New Contact") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text("Full name") },
                        singleLine = true
                    )
                    OutlinedTextField(
                        value = number,
                        onValueChange = { number = it },
                        label = { Text("Phone or SIP URI") },
                        singleLine = true
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (name.isNotBlank() && number.isNotBlank()) {
                            onAddContact(name, number)
                            showAddDialog = false
                        }
                    }
                ) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { showAddDialog = false }) { Text("Cancel") }
            }
        )
    }

    selectedContact?.let { contact ->
        var groupText by remember(contact.lookupKey) { mutableStateOf(contact.groups.firstOrNull().orEmpty()) }
        var speedText by remember(contact.lookupKey) { mutableStateOf(contact.speedDialSlot?.toString().orEmpty()) }
        ModalBottomSheet(
            onDismissRequest = { selectedContact = null },
            containerColor = MaterialTheme.colorScheme.surface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    AvatarCircle(name = contact.displayName, photoUri = contact.photoUri, size = 56.dp)
                    Spacer(Modifier.width(14.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(contact.displayName, style = MaterialTheme.typography.headlineMedium)
                        Text("${contact.phoneNumbers.size} number(s)", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    IconButton(onClick = { onToggleFavorite(contact) }) {
                        Icon(
                            if (contact.isFavorite) Icons.Rounded.Star else Icons.Rounded.StarOutline,
                            "Toggle favorite",
                            tint = StatusAmber
                        )
                    }
                }

                contact.phoneNumbers.forEach { entry ->
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceContainer,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .clickable {
                                onCallNumber(entry.number, contact.displayName)
                                selectedContact = null
                            }
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(entry.number, style = MaterialTheme.typography.titleMedium.copy(fontFamily = JetBrainsMono))
                                Text(entry.label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Icon(Icons.Rounded.Call, "Call", tint = MaterialTheme.colorScheme.primary)
                        }
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = groupText,
                        onValueChange = { groupText = it },
                        label = { Text("Group") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = speedText,
                        onValueChange = { speedText = it.filter { ch -> ch.isDigit() }.take(1) },
                        label = { Text("Speed #1-9") },
                        singleLine = true,
                        modifier = Modifier.width(110.dp)
                    )
                }

                Button(
                    onClick = {
                        onSaveContactPrefs(contact, contact.defaultCallMethodKey, speedText.toIntOrNull(), groupText)
                        selectedContact = null
                    },
                    modifier = Modifier.fillMaxWidth()
                ) { Text("Save Contact Options") }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            contact.phoneNumbers.firstOrNull()?.number?.let(onBlockNumber)
                            selectedContact = null
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Rounded.Block, null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Block")
                    }
                    OutlinedButton(
                        onClick = {
                            onDeleteContact(contact.lookupKey)
                            selectedContact = null
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Rounded.Delete, null, tint = StatusRed, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Delete", color = StatusRed)
                    }
                }
            }
        }
    }
}
