package com.example.feature.dialer

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Backspace
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.SimCard
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.core.common.CallMethod
import com.example.core.common.ContactInfo
import com.example.core.common.PhoneNumberHelper
import com.example.core.common.SimCardInfo
import com.example.core.common.SipRegistrationState
import com.example.core.database.SipAccountEntity
import com.example.sip.model.SipAccountRuntimeStatus
import com.example.ui.components.AvatarCircle
import com.example.ui.components.CallingMethodPickerSheet
import com.example.ui.components.StatusDotBadge
import com.example.ui.components.sipStatusColor
import com.example.ui.theme.CallAnswerGreen
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.SkyAccent
import com.example.ui.theme.StatusGreen
import com.example.ui.theme.StatusRed

@OptIn(ExperimentalFoundationApi::class, ExperimentalMaterial3Api::class)
@Composable
fun KeypadScreen(
    dialInput: String,
    onDialInputChange: (String) -> Unit,
    contacts: List<ContactInfo>,
    simCards: List<SimCardInfo>,
    sipAccounts: List<SipAccountEntity>,
    sipStatuses: Map<Long, SipAccountRuntimeStatus>,
    defaultMethodKey: String,
    vibrationEnabled: Boolean,
    onPlaceCall: (String, CallMethod, String?) -> Unit
) {
    val haptic = LocalHapticFeedback.current
    val clipboard = LocalClipboardManager.current
    var showCountrySheet by remember { mutableStateOf(false) }
    var showRouteSheet by remember { mutableStateOf(false) }
    var selectedOverrideMethod by remember { mutableStateOf<CallMethod?>(null) }

    val statusMap = sipStatuses.mapValues { it.value.state }
    val errorMap = sipStatuses.mapValues { it.value.lastError }

    val isEmergency = dialInput.isNotBlank() && PhoneNumberHelper.isEmergencyNumber(dialInput)

    val t9Matches = remember(dialInput, contacts) {
        if (dialInput.length < 2) emptyList()
        else contacts.filter { c ->
            c.phoneNumbers.any { PhoneNumberHelper.matchesT9(c.displayName, it.number, dialInput) }
        }.take(4)
    }

    fun resolveDefaultMethod(): CallMethod {
        selectedOverrideMethod?.let { return it }
        return when {
            defaultMethodKey.startsWith("SIM:1") -> {
                val sim = simCards.firstOrNull { it.slotIndex == 1 }
                CallMethod.Sim(1, sim?.subscriptionId ?: -1, "SIM 2")
            }
            defaultMethodKey.startsWith("SIM:0") -> {
                val sim = simCards.firstOrNull { it.slotIndex == 0 }
                CallMethod.Sim(0, sim?.subscriptionId ?: -1, "SIM 1")
            }
            defaultMethodKey.startsWith("SIP:") -> {
                val id = defaultMethodKey.removePrefix("SIP:").toLongOrNull()
                val acct = sipAccounts.firstOrNull { it.id == id }
                if (acct != null && statusMap[acct.id] == SipRegistrationState.REGISTERED) {
                    CallMethod.Sip(acct.id, acct.accountName)
                } else CallMethod.AskEveryTime
            }
            else -> CallMethod.AskEveryTime
        }
    }

    val activeMethod = resolveDefaultMethod()
    val activeMethodLabel = when (activeMethod) {
        is CallMethod.Sim -> activeMethod.label
        is CallMethod.Sip -> activeMethod.accountName
        CallMethod.AskEveryTime -> "Ask every time"
    }

    fun triggerCall(number: String, name: String? = null) {
        val cleaned = number.trim()
        if (cleaned.isEmpty()) return
        if (PhoneNumberHelper.isEmergencyNumber(cleaned)) {
            onPlaceCall(cleaned, CallMethod.Sim(0, -1, "Emergency"), "Emergency")
            return
        }
        val method = resolveDefaultMethod()
        if (method is CallMethod.AskEveryTime) {
            onDialInputChange(cleaned)
            showRouteSheet = true
        } else {
            onPlaceCall(cleaned, method, name)
        }
    }

    val keys = listOf(
        listOf("1" to " ", "2" to "ABC", "3" to "DEF"),
        listOf("4" to "GHI", "5" to "JKL", "6" to "MNO"),
        listOf("7" to "PQRS", "8" to "TUV", "9" to "WXYZ"),
        listOf("*" to "", "0" to "+", "#" to "")
    )

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(horizontal = 16.dp, vertical = 10.dp)
            .testTag("keypad_screen"),
        verticalArrangement = Arrangement.SpaceBetween
    ) {
        // Top Utility Row & T9 Suggestions
        Column(modifier = Modifier.weight(1f)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = RoundedCornerShape(50),
                    color = MaterialTheme.colorScheme.surfaceContainer,
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .clickable { showCountrySheet = true }
                        .testTag("country_code_button")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(Icons.Rounded.Public, "Country code", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
                        Text("Country Code", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurface)
                    }
                }
                IconButton(
                    onClick = {
                        val pasted = clipboard.getText()?.text.orEmpty()
                        if (pasted.isNotBlank()) onDialInputChange(PhoneNumberHelper.normalize(pasted))
                    },
                    modifier = Modifier.testTag("paste_number_button")
                ) {
                    Icon(Icons.Rounded.ContentPaste, "Paste number", tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }

            if (t9Matches.isNotEmpty()) {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(t9Matches, key = { it.lookupKey }) { contact ->
                        val num = contact.phoneNumbers.firstOrNull()?.number.orEmpty()
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .clickable { triggerCall(num, contact.displayName) }
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                AvatarCircle(name = contact.displayName, photoUri = contact.photoUri, size = 34.dp)
                                Spacer(Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = contact.displayName,
                                        style = MaterialTheme.typography.titleMedium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = num,
                                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono),
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                                Icon(Icons.Rounded.Call, "Call", tint = StatusGreen, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }
        }

        // Entered Number Display
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            if (isEmergency) {
                StatusDotBadge(label = "Emergency • Native Telephony", color = StatusRed)
                Spacer(Modifier.height(6.dp))
            }
            Text(
                text = if (dialInput.isEmpty()) "Enter number" else PhoneNumberHelper.formatDisplay(dialInput),
                style = MaterialTheme.typography.displayLarge.copy(
                    fontFamily = JetBrainsMono,
                    fontSize = if (dialInput.length > 12) 24.sp else 34.sp
                ),
                color = if (dialInput.isEmpty()) MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                else MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.Center,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("dialer_display")
            )
            Spacer(Modifier.height(10.dp))

            // Calling Method Selector Pill
            Surface(
                shape = RoundedCornerShape(50),
                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                modifier = Modifier
                    .border(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.5f), RoundedCornerShape(50))
                    .clip(RoundedCornerShape(50))
                    .clickable { showRouteSheet = true }
                    .testTag("calling_method_selector")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = if (activeMethod is CallMethod.Sim) Icons.Rounded.SimCard else Icons.Rounded.Call,
                        contentDescription = null,
                        tint = when (activeMethod) {
                            is CallMethod.Sip -> sipStatusColor(SipRegistrationState.REGISTERED)
                            is CallMethod.Sim -> SkyAccent
                            CallMethod.AskEveryTime -> ElectricBlue
                        },
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = "Route: $activeMethodLabel",
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }

        // Dial Pad Grid
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            for (row in keys) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    for ((digit, letters) in row) {
                        DialKeyButton(
                            digit = digit,
                            letters = letters,
                            onClick = {
                                if (vibrationEnabled) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                onDialInputChange(dialInput + digit)
                            },
                            onLongClick = if (digit == "0") {
                                {
                                    if (vibrationEnabled) haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                    onDialInputChange("$dialInput+")
                                }
                            } else null,
                            modifier = Modifier.testTag("dial_key_$digit")
                        )
                    }
                }
            }
        }

        // Bottom Call Action Row
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 6.dp, bottom = 10.dp),
            horizontalArrangement = Arrangement.SpaceEvenly,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Spacer(modifier = Modifier.size(64.dp))
            Box(
                modifier = Modifier
                    .size(72.dp)
                    .clip(CircleShape)
                    .background(
                        Brush.linearGradient(
                            if (isEmergency) listOf(StatusRed, Color(0xFFB91C1C))
                            else listOf(CallAnswerGreen, Color(0xFF15803D))
                        )
                    )
                    .clickable { triggerCall(dialInput) }
                    .testTag("call_button"),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Call,
                    contentDescription = "Call",
                    tint = Color.White,
                    modifier = Modifier.size(32.dp)
                )
            }
            Box(
                modifier = Modifier
                    .size(64.dp)
                    .clip(CircleShape)
                    .combinedClickable(
                        onClick = {
                            if (dialInput.isNotEmpty()) onDialInputChange(dialInput.dropLast(1))
                        },
                        onLongClick = {
                            if (vibrationEnabled) haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            onDialInputChange("")
                        }
                    )
                    .testTag("backspace_button"),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.Backspace,
                    contentDescription = "Delete digit",
                    tint = if (dialInput.isEmpty()) MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f)
                    else MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.size(24.dp)
                )
            }
        }
    }

    if (showRouteSheet) {
        CallingMethodPickerSheet(
            targetNumber = dialInput.ifBlank { "Select default calling route" },
            simCards = simCards,
            sipAccounts = sipAccounts,
            sipStatuses = statusMap,
            sipErrors = errorMap,
            onSelect = { method ->
                selectedOverrideMethod = method
                if (dialInput.isNotBlank()) {
                    onPlaceCall(dialInput, method, null)
                }
            },
            onDismiss = { showRouteSheet = false }
        )
    }

    if (showCountrySheet) {
        ModalBottomSheet(
            onDismissRequest = { showCountrySheet = false },
            containerColor = MaterialTheme.colorScheme.surface
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 24.dp)
            ) {
                Text("Select Country Code", style = MaterialTheme.typography.headlineMedium)
                Spacer(Modifier.height(12.dp))
                LazyColumn(
                    modifier = Modifier.height(340.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(PhoneNumberHelper.commonCountryCodes) { cc ->
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surfaceContainer,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .clickable {
                                    onDialInputChange(cc.dialCode + dialInput.removePrefix("+"))
                                    showCountrySheet = false
                                }
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("${cc.iso}  ${cc.name}", style = MaterialTheme.typography.bodyLarge)
                                Text(
                                    cc.dialCode,
                                    style = MaterialTheme.typography.titleMedium.copy(fontFamily = JetBrainsMono),
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun DialKeyButton(
    digit: String,
    letters: String,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)?,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surfaceContainer,
        modifier = modifier
            .size(width = 88.dp, height = 66.dp)
            .clip(RoundedCornerShape(33.dp))
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Text(
                text = digit,
                style = MaterialTheme.typography.headlineLarge.copy(
                    fontFamily = JetBrainsMono,
                    fontWeight = FontWeight.Medium,
                    fontSize = 26.sp
                ),
                color = MaterialTheme.colorScheme.onSurface
            )
            if (letters.isNotBlank()) {
                Text(
                    text = letters,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 9.sp,
                        letterSpacing = 1.sp
                    ),
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
