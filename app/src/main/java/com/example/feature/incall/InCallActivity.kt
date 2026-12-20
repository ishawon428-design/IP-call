package com.example.feature.incall

import android.content.Context
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BluetoothAudio
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.CallEnd
import androidx.compose.material.icons.rounded.CallMerge
import androidx.compose.material.icons.rounded.Dialpad
import androidx.compose.material.icons.rounded.FiberManualRecord
import androidx.compose.material.icons.rounded.HeadsetMic
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.MicOff
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PhoneForwarded
import androidx.compose.material.icons.rounded.PhoneInTalk
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SwapCalls
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.IpCallApplication
import com.example.core.common.ActiveCallPhase
import com.example.core.common.ActiveCallSession
import com.example.core.common.AudioRoute
import com.example.core.common.CallSourceType
import com.example.core.common.PhoneNumberHelper
import com.example.telecom.IpCallInCallService
import com.example.ui.components.AvatarCircle
import com.example.ui.components.StatusDotBadge
import com.example.ui.theme.CallAnswerGreen
import com.example.ui.theme.CallEndRed
import com.example.ui.theme.DeepBlueContainer
import com.example.ui.theme.ElectricBlue
import com.example.ui.theme.IpCallTheme
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.NavyBackground
import com.example.ui.theme.SkyAccent
import com.example.ui.theme.StatusAmber
import com.example.ui.theme.StatusGreen
import com.example.ui.theme.StatusRed
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class InCallActivity : ComponentActivity() {

    private lateinit var audioManager: AudioManager

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        audioManager = getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val app = application as IpCallApplication

        setContent {
            val prefs by app.preferences.settingsFlow.collectAsState(initial = com.example.core.datastore.UserSettings())
            val sipCall by app.sipEngine.activeCall.collectAsState()
            val telecomCall by IpCallInCallService.currentSession.collectAsState()
            val activeSession = sipCall ?: telecomCall
            val isSip = sipCall != null

            LaunchedEffect(activeSession) {
                if (activeSession == null) {
                    delay(600)
                    if (app.sipEngine.activeCall.value == null && IpCallInCallService.currentSession.value == null) {
                        finish()
                    }
                }
            }

            IpCallTheme(preference = prefs.themePreference) {
                if (activeSession != null) {
                    InCallScreen(
                        session = activeSession,
                        isSip = isSip,
                        recordingConsentAccepted = prefs.recordingConsentAccepted,
                        onAnswer = {
                            if (isSip) app.sipEngine.answerIncomingCall()
                            else IpCallInCallService.instance?.answerCurrentCall()
                        },
                        onRejectOrHangup = {
                            if (isSip) {
                                if (activeSession.phase == ActiveCallPhase.INCOMING_RINGING) app.sipEngine.rejectIncomingCall()
                                else app.sipEngine.hangUp()
                            } else {
                                IpCallInCallService.instance?.rejectOrDisconnectCurrentCall()
                            }
                        },
                        onToggleMute = {
                            val next = !activeSession.isMuted
                            if (isSip) app.sipEngine.setMute(next)
                            else IpCallInCallService.instance?.setMutedState(next)
                        },
                        onToggleHold = {
                            if (isSip) app.sipEngine.toggleHold()
                            else IpCallInCallService.instance?.toggleHold()
                        },
                        onSelectRoute = { route ->
                            if (isSip) applySipAudioRoute(route)
                            else IpCallInCallService.instance?.selectAudioRoute(route)
                        },
                        onSendDtmf = { digit ->
                            if (isSip) app.sipEngine.sendDtmf(digit)
                            else IpCallInCallService.instance?.sendDtmf(digit)
                        },
                        onTransfer = { target ->
                            if (isSip) app.sipEngine.blindTransfer(target)
                        },
                        onMerge = {
                            if (!isSip) IpCallInCallService.instance?.mergeCalls()
                        },
                        onSwap = {
                            if (!isSip) IpCallInCallService.instance?.swapCalls()
                        },
                        onToggleRecording = {
                            if (isSip) {
                                if (app.recordingManager.isRecording()) {
                                    app.sipEngine.attachRecordingCallback(null)
                                    val rec = app.recordingManager.stopAndSave()
                                    if (rec != null) {
                                        app.appScope.launch { app.database.recordingDao().insert(rec) }
                                    }
                                } else {
                                    app.recordingManager.startVoipRecording(
                                        activeSession.remoteName,
                                        activeSession.remoteNumberOrUri,
                                        activeSession.sourceLabel
                                    )
                                    app.sipEngine.attachRecordingCallback { pcm ->
                                        app.recordingManager.appendPcmFrame(pcm)
                                    }
                                }
                            }
                        },
                        onAcceptRecordingConsent = {
                            app.appScope.launch { app.preferences.updateBoolean("recording_consent", true) }
                        },
                        isRecordingNow = app.recordingManager.isRecording()
                    )
                } else {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(NavyBackground),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("Call ended", style = MaterialTheme.typography.headlineMedium, color = Color.White)
                    }
                }
            }
        }
    }

    private fun applySipAudioRoute(route: AudioRoute) {
        audioManager.mode = AudioManager.MODE_IN_COMMUNICATION
        when (route) {
            AudioRoute.SPEAKER -> {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    val speaker = audioManager.availableCommunicationDevices
                        .firstOrNull { it.type == AudioDeviceInfo.TYPE_BUILTIN_SPEAKER }
                    if (speaker != null) audioManager.setCommunicationDevice(speaker)
                } else {
                    @Suppress("DEPRECATION")
                    audioManager.isSpeakerphoneOn = true
                }
            }
            AudioRoute.BLUETOOTH -> {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    val bt = audioManager.availableCommunicationDevices
                        .firstOrNull { it.type == AudioDeviceInfo.TYPE_BLUETOOTH_SCO || it.type == AudioDeviceInfo.TYPE_BLE_HEADSET }
                    if (bt != null) audioManager.setCommunicationDevice(bt)
                } else {
                    @Suppress("DEPRECATION")
                    audioManager.isSpeakerphoneOn = false
                    @Suppress("DEPRECATION")
                    audioManager.startBluetoothSco()
                }
            }
            AudioRoute.EARPIECE, AudioRoute.WIRED_HEADSET -> {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    audioManager.clearCommunicationDevice()
                } else {
                    @Suppress("DEPRECATION")
                    audioManager.isSpeakerphoneOn = false
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun InCallScreen(
    session: ActiveCallSession,
    isSip: Boolean,
    recordingConsentAccepted: Boolean,
    isRecordingNow: Boolean,
    onAnswer: () -> Unit,
    onRejectOrHangup: () -> Unit,
    onToggleMute: () -> Unit,
    onToggleHold: () -> Unit,
    onSelectRoute: (AudioRoute) -> Unit,
    onSendDtmf: (Char) -> Unit,
    onTransfer: (String) -> Unit,
    onMerge: () -> Unit,
    onSwap: () -> Unit,
    onToggleRecording: () -> Unit,
    onAcceptRecordingConsent: () -> Unit
) {
    var elapsedSec by remember(session.connectedTimeMillis) { mutableLongStateOf(0L) }
    var currentRoute by remember(session.audioRoute) { mutableStateOf(session.audioRoute) }
    var showDtmfSheet by remember { mutableStateOf(false) }
    var showTransferDialog by remember { mutableStateOf(false) }
    var showCellularRecNotice by remember { mutableStateOf(false) }
    var showConsentDialog by remember { mutableStateOf(false) }

    LaunchedEffect(session.phase, session.connectedTimeMillis) {
        val base = session.connectedTimeMillis
        while (base != null && (session.phase == ActiveCallPhase.ACTIVE || session.phase == ActiveCallPhase.ON_HOLD)) {
            elapsedSec = ((System.currentTimeMillis() - base) / 1000L).coerceAtLeast(0L)
            delay(1000)
        }
    }

    val statusText = when (session.phase) {
        ActiveCallPhase.OUTGOING_DIALING -> session.statusMessage ?: "Dialing..."
        ActiveCallPhase.OUTGOING_RINGING -> "Ringing..."
        ActiveCallPhase.INCOMING_RINGING -> "Incoming call"
        ActiveCallPhase.CONNECTING -> "Connecting..."
        ActiveCallPhase.ACTIVE -> PhoneNumberHelper.formatDuration(elapsedSec)
        ActiveCallPhase.ON_HOLD -> "On Hold • ${PhoneNumberHelper.formatDuration(elapsedSec)}"
        ActiveCallPhase.TRANSFERRING -> session.statusMessage ?: "Transferring..."
        ActiveCallPhase.ENDED -> "Call Ended"
        ActiveCallPhase.IDLE -> ""
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(listOf(DeepBlueContainer, NavyBackground, Color(0xFF04070D)))
            )
            .windowInsetsPadding(WindowInsets.safeDrawing)
            .padding(horizontal = 24.dp, vertical = 20.dp)
            .testTag("incall_screen")
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // Top Source & Quality Badge
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    StatusDotBadge(
                        label = session.sourceLabel,
                        color = if (session.sourceType == CallSourceType.SIP) SkyAccent else StatusGreen
                    )
                    if (!session.negotiatedCodec.isNullOrBlank()) {
                        StatusDotBadge(label = session.negotiatedCodec, color = ElectricBlue)
                    }
                    if (isRecordingNow) {
                        StatusDotBadge(label = "REC", color = StatusRed)
                    }
                }
                if (isSip && session.phase == ActiveCallPhase.ACTIVE) {
                    Spacer(Modifier.height(8.dp))
                    val rttText = session.rttMs?.let { "${it}ms RTT" } ?: "Measuring RTT"
                    val jitterText = session.jitterMs?.let { String.format("%.1fms jitter", it) }.orEmpty()
                    val lossText = session.packetLossPct?.let { String.format("%.1f%% loss", it) }.orEmpty()
                    Text(
                        text = listOf(rttText, jitterText, lossText).filter { it.isNotBlank() }.joinToString(" • "),
                        style = MaterialTheme.typography.labelSmall.copy(fontFamily = JetBrainsMono),
                        color = Color(0xFF94A3B8)
                    )
                }
            }

            // Caller Identity
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                AvatarCircle(name = session.remoteName, photoUri = session.photoUri, size = 112.dp, accent = ElectricBlue)
                Spacer(Modifier.height(22.dp))
                Text(
                    text = session.remoteName,
                    style = MaterialTheme.typography.displayLarge.copy(fontSize = 30.sp),
                    color = Color.White
                )
                Spacer(Modifier.height(6.dp))
                Text(
                    text = session.remoteNumberOrUri,
                    style = MaterialTheme.typography.bodyLarge.copy(fontFamily = JetBrainsMono),
                    color = Color(0xFF94A3B8)
                )
                Spacer(Modifier.height(10.dp))
                Text(
                    text = statusText,
                    style = MaterialTheme.typography.headlineMedium.copy(
                        fontFamily = if (session.phase == ActiveCallPhase.ACTIVE) JetBrainsMono else MaterialTheme.typography.headlineMedium.fontFamily
                    ),
                    color = when (session.phase) {
                        ActiveCallPhase.ACTIVE -> StatusGreen
                        ActiveCallPhase.ON_HOLD -> StatusAmber
                        else -> SkyAccent
                    }
                )
            }

            // Controls Area
            if (session.phase == ActiveCallPhase.INCOMING_RINGING) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 24.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(
                            modifier = Modifier
                                .size(76.dp)
                                .clip(CircleShape)
                                .background(CallEndRed)
                                .clickable(onClick = onRejectOrHangup)
                                .testTag("incall_reject_button"),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Rounded.CallEnd, "Reject", tint = Color.White, modifier = Modifier.size(34.dp))
                        }
                        Spacer(Modifier.height(8.dp))
                        Text("Reject", color = Color.White, style = MaterialTheme.typography.labelLarge)
                    }
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(
                            modifier = Modifier
                                .size(76.dp)
                                .clip(CircleShape)
                                .background(CallAnswerGreen)
                                .clickable(onClick = onAnswer)
                                .testTag("incall_answer_button"),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Rounded.Call, "Answer", tint = Color.White, modifier = Modifier.size(34.dp))
                        }
                        Spacer(Modifier.height(8.dp))
                        Text("Answer", color = Color.White, style = MaterialTheme.typography.labelLarge)
                    }
                }
            } else {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(18.dp)
                ) {
                    // Row 1: Mute, Keypad, Speaker
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        InCallControlButton(
                            icon = if (session.isMuted) Icons.Rounded.MicOff else Icons.Rounded.Mic,
                            label = "Mute",
                            active = session.isMuted,
                            onClick = onToggleMute,
                            testTag = "incall_mute"
                        )
                        InCallControlButton(
                            icon = Icons.Rounded.Dialpad,
                            label = "Keypad",
                            active = false,
                            onClick = { showDtmfSheet = true },
                            testTag = "incall_keypad"
                        )
                        InCallControlButton(
                            icon = Icons.Rounded.VolumeUp,
                            label = "Speaker",
                            active = currentRoute == AudioRoute.SPEAKER,
                            onClick = {
                                val next = if (currentRoute == AudioRoute.SPEAKER) AudioRoute.EARPIECE else AudioRoute.SPEAKER
                                currentRoute = next
                                onSelectRoute(next)
                            },
                            testTag = "incall_speaker"
                        )
                    }

                    // Row 2: Hold, Bluetooth, Record / Transfer
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        InCallControlButton(
                            icon = if (session.isOnHold) Icons.Rounded.PlayArrow else Icons.Rounded.Pause,
                            label = if (session.isOnHold) "Resume" else "Hold",
                            active = session.isOnHold,
                            onClick = onToggleHold,
                            testTag = "incall_hold"
                        )
                        InCallControlButton(
                            icon = Icons.Rounded.BluetoothAudio,
                            label = "Bluetooth",
                            active = currentRoute == AudioRoute.BLUETOOTH,
                            onClick = {
                                val next = if (currentRoute == AudioRoute.BLUETOOTH) AudioRoute.EARPIECE else AudioRoute.BLUETOOTH
                                currentRoute = next
                                onSelectRoute(next)
                            },
                            testTag = "incall_bluetooth"
                        )
                        if (session.supportsTransfer) {
                            InCallControlButton(
                                icon = Icons.Rounded.PhoneForwarded,
                                label = "Transfer",
                                active = false,
                                onClick = { showTransferDialog = true },
                                testTag = "incall_transfer"
                            )
                        } else if (session.supportsSwap) {
                            InCallControlButton(
                                icon = Icons.Rounded.SwapCalls,
                                label = "Swap",
                                active = false,
                                onClick = onSwap,
                                testTag = "incall_swap"
                            )
                        } else {
                            InCallControlButton(
                                icon = Icons.Rounded.HeadsetMic,
                                label = "Earpiece",
                                active = currentRoute == AudioRoute.EARPIECE,
                                onClick = {
                                    currentRoute = AudioRoute.EARPIECE
                                    onSelectRoute(AudioRoute.EARPIECE)
                                },
                                testTag = "incall_earpiece"
                            )
                        }
                    }

                    // Row 3: Optional Record / Merge
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceEvenly
                    ) {
                        InCallControlButton(
                            icon = Icons.Rounded.FiberManualRecord,
                            label = if (isRecordingNow) "Stop Rec" else "Record",
                            active = isRecordingNow,
                            activeColor = StatusRed,
                            onClick = {
                                if (!isSip) {
                                    showCellularRecNotice = true
                                } else if (!recordingConsentAccepted && !isRecordingNow) {
                                    showConsentDialog = true
                                } else {
                                    onToggleRecording()
                                }
                            },
                            testTag = "incall_record"
                        )
                        if (session.supportsMerge) {
                            InCallControlButton(
                                icon = Icons.Rounded.CallMerge,
                                label = "Merge",
                                active = false,
                                onClick = onMerge,
                                testTag = "incall_merge"
                            )
                        }
                    }

                    Spacer(Modifier.height(6.dp))
                    Box(
                        modifier = Modifier
                            .size(76.dp)
                            .clip(CircleShape)
                            .background(CallEndRed)
                            .clickable(onClick = onRejectOrHangup)
                            .testTag("incall_end_button"),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(Icons.Rounded.CallEnd, "End Call", tint = Color.White, modifier = Modifier.size(34.dp))
                    }
                }
            }
        }
    }

    if (showDtmfSheet) {
        ModalBottomSheet(onDismissRequest = { showDtmfSheet = false }) {
            var sentDigits by remember { mutableStateOf("") }
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 24.dp)
                    .padding(bottom = 28.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = sentDigits.ifEmpty { "DTMF Keypad" },
                    style = MaterialTheme.typography.headlineMedium.copy(fontFamily = JetBrainsMono)
                )
                listOf(
                    listOf('1', '2', '3'),
                    listOf('4', '5', '6'),
                    listOf('7', '8', '9'),
                    listOf('*', '0', '#')
                ).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                        row.forEach { d ->
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.colorScheme.surfaceContainerHigh,
                                modifier = Modifier
                                    .size(64.dp)
                                    .clip(CircleShape)
                                    .clickable {
                                        sentDigits += d
                                        onSendDtmf(d)
                                    }
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        d.toString(),
                                        style = MaterialTheme.typography.headlineMedium.copy(fontFamily = JetBrainsMono)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showTransferDialog) {
        var target by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showTransferDialog = false },
            title = { Text("Transfer SIP Call (REFER)") },
            text = {
                OutlinedTextField(
                    value = target,
                    onValueChange = { target = it },
                    label = { Text("Extension, number, or SIP URI") },
                    singleLine = true
                )
            },
            confirmButton = {
                Button(onClick = {
                    if (target.isNotBlank()) {
                        onTransfer(target.trim())
                        showTransferDialog = false
                    }
                }) { Text("Transfer") }
            },
            dismissButton = {
                TextButton(onClick = { showTransferDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (showCellularRecNotice) {
        AlertDialog(
            onDismissRequest = { showCellularRecNotice = false },
            title = { Text("Cellular Call Recording Unavailable") },
            text = {
                Text(
                    "Android restricts third-party apps from capturing cellular SIM call audio. " +
                        "Local encrypted recording is supported on SIP/VoIP calls where legally permitted and with participant consent."
                )
            },
            confirmButton = {
                Button(onClick = { showCellularRecNotice = false }) { Text("Understood") }
            }
        )
    }

    if (showConsentDialog) {
        AlertDialog(
            onDismissRequest = { showConsentDialog = false },
            title = { Text("Call Recording Consent") },
            text = {
                Text(
                    "Ensure you have legal consent from all call participants before recording. " +
                        "VoIP recordings are stored locally using Android Keystore AES-256-GCM encryption."
                )
            },
            confirmButton = {
                Button(onClick = {
                    onAcceptRecordingConsent()
                    onToggleRecording()
                    showConsentDialog = false
                }) { Text("I Have Consent • Record") }
            },
            dismissButton = {
                TextButton(onClick = { showConsentDialog = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun InCallControlButton(
    icon: ImageVector,
    label: String,
    active: Boolean,
    activeColor: Color = ElectricBlue,
    onClick: () -> Unit,
    testTag: String
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            modifier = Modifier
                .size(62.dp)
                .clip(CircleShape)
                .background(if (active) activeColor else Color.White.copy(alpha = 0.12f))
                .border(1.dp, Color.White.copy(alpha = if (active) 0.35f else 0.12f), CircleShape)
                .clickable(onClick = onClick)
                .testTag(testTag),
            contentAlignment = Alignment.Center
        ) {
            Icon(icon, contentDescription = label, tint = Color.White, modifier = Modifier.size(26.dp))
        }
        Spacer(Modifier.height(6.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = Color(0xFFD6E3F8),
            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Normal
        )
    }
}
