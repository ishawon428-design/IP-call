package com.example.telecom

import android.content.Intent
import android.os.Build
import android.telecom.Call
import android.telecom.CallAudioState
import android.telecom.InCallService
import com.example.core.common.ActiveCallPhase
import com.example.core.common.ActiveCallSession
import com.example.core.common.ActiveCallSummary
import com.example.core.common.AudioRoute
import com.example.core.common.CallSourceType
import com.example.core.security.SecureLogger
import com.example.feature.incall.InCallActivity
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Genuine Android Telecom InCallService.
 * When the user grants IP CALL the Default Dialer role (RoleManager.ROLE_DIALER),
 * Android binds this service for all incoming and outgoing cellular SIM calls.
 */
class IpCallInCallService : InCallService() {

    private val activeCalls = mutableListOf<Call>()

    private val callCallback = object : Call.Callback() {
        override fun onStateChanged(call: Call, state: Int) {
            super.onStateChanged(call, state)
            syncStateToBridge()
            if (state == Call.STATE_DISCONNECTED) {
                activeCalls.remove(call)
                call.unregisterCallback(this)
                syncStateToBridge()
            }
        }

        override fun onDetailsChanged(call: Call, details: Call.Details) {
            super.onDetailsChanged(call, details)
            syncStateToBridge()
        }
    }

    override fun onBind(intent: Intent?): android.os.IBinder? {
        instance = this
        return super.onBind(intent)
    }

    override fun onUnbind(intent: Intent?): Boolean {
        instance = null
        activeCalls.clear()
        _currentSession.value = null
        return super.onUnbind(intent)
    }

    override fun onCallAdded(call: Call) {
        super.onCallAdded(call)
        SecureLogger.i("InCallService", "Telecom call added")
        activeCalls.add(call)
        call.registerCallback(callCallback)
        syncStateToBridge()

        val launchIntent = Intent(this, InCallActivity::class.java).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        }
        runCatching { startActivity(launchIntent) }
    }

    override fun onCallRemoved(call: Call) {
        super.onCallRemoved(call)
        call.unregisterCallback(callCallback)
        activeCalls.remove(call)
        syncStateToBridge()
    }

    @Deprecated("Deprecated in API 34 in favor of onCallEndpointChanged; retained for broad compatibility")
    override fun onCallAudioStateChanged(audioState: CallAudioState?) {
        super.onCallAudioStateChanged(audioState)
        syncStateToBridge()
    }

    fun answerCurrentCall() {
        primaryCall()?.answer(android.telecom.VideoProfile.STATE_AUDIO_ONLY)
    }

    fun rejectOrDisconnectCurrentCall() {
        val call = primaryCall() ?: return
        if (call.state == Call.STATE_RINGING) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                call.reject(Call.REJECT_REASON_DECLINED)
            } else {
                @Suppress("DEPRECATION")
                call.reject(false, null)
            }
        } else {
            call.disconnect()
        }
    }

    fun toggleHold() {
        val call = primaryCall() ?: return
        if (call.state == Call.STATE_HOLDING) call.unhold() else call.hold()
    }

    fun setMutedState(muted: Boolean) {
        setMuted(muted)
        syncStateToBridge()
    }

    fun selectAudioRoute(route: AudioRoute) {
        val mask = when (route) {
            AudioRoute.EARPIECE -> CallAudioState.ROUTE_EARPIECE
            AudioRoute.SPEAKER -> CallAudioState.ROUTE_SPEAKER
            AudioRoute.BLUETOOTH -> CallAudioState.ROUTE_BLUETOOTH
            AudioRoute.WIRED_HEADSET -> CallAudioState.ROUTE_WIRED_HEADSET
        }
        @Suppress("DEPRECATION")
        setAudioRoute(mask)
        syncStateToBridge()
    }

    fun sendDtmf(digit: Char) {
        val call = primaryCall() ?: return
        call.playDtmfTone(digit)
        android.os.Handler(mainLooper).postDelayed({ call.stopDtmfTone() }, 180L)
    }

    fun mergeCalls() {
        if (activeCalls.size >= 2) {
            activeCalls[0].conference(activeCalls[1])
        }
    }

    fun swapCalls() {
        if (activeCalls.size >= 2) {
            val held = activeCalls.firstOrNull { it.state == Call.STATE_HOLDING }
            val active = activeCalls.firstOrNull { it.state == Call.STATE_ACTIVE }
            active?.hold()
            held?.unhold()
        }
    }

    private fun primaryCall(): Call? {
        return activeCalls.firstOrNull { it.state == Call.STATE_RINGING }
            ?: activeCalls.firstOrNull { it.state == Call.STATE_ACTIVE }
            ?: activeCalls.firstOrNull { it.state == Call.STATE_DIALING }
            ?: activeCalls.firstOrNull()
    }

    private fun syncStateToBridge() {
        val call = primaryCall()
        if (call == null) {
            _currentSession.value = null
            return
        }
        val details = call.details
        val handle = details.handle?.schemeSpecificPart.orEmpty()
        val callerName = details.callerDisplayName?.takeIf { it.isNotBlank() } ?: handle.ifBlank { "Unknown" }
        val accountId = details.accountHandle?.id.orEmpty()
        val sourceType = if (accountId.contains("2") || accountId.endsWith(":1")) {
            CallSourceType.SIM_2
        } else CallSourceType.SIM_1
        val sourceLabel = if (sourceType == CallSourceType.SIM_2) "SIM 2" else "SIM 1"

        val phase = when (call.state) {
            Call.STATE_RINGING -> ActiveCallPhase.INCOMING_RINGING
            Call.STATE_DIALING -> ActiveCallPhase.OUTGOING_DIALING
            Call.STATE_CONNECTING -> ActiveCallPhase.CONNECTING
            Call.STATE_ACTIVE -> ActiveCallPhase.ACTIVE
            Call.STATE_HOLDING -> ActiveCallPhase.ON_HOLD
            Call.STATE_DISCONNECTED -> ActiveCallPhase.ENDED
            else -> ActiveCallPhase.CONNECTING
        }

        @Suppress("DEPRECATION")
        val audioState = callAudioState
        val route = when (audioState?.route) {
            CallAudioState.ROUTE_SPEAKER -> AudioRoute.SPEAKER
            CallAudioState.ROUTE_BLUETOOTH -> AudioRoute.BLUETOOTH
            CallAudioState.ROUTE_WIRED_HEADSET -> AudioRoute.WIRED_HEADSET
            else -> AudioRoute.EARPIECE
        }
        val available = mutableListOf<AudioRoute>()
        val mask = audioState?.supportedRouteMask ?: (CallAudioState.ROUTE_EARPIECE or CallAudioState.ROUTE_SPEAKER)
        if (mask and CallAudioState.ROUTE_EARPIECE != 0) available.add(AudioRoute.EARPIECE)
        if (mask and CallAudioState.ROUTE_SPEAKER != 0) available.add(AudioRoute.SPEAKER)
        if (mask and CallAudioState.ROUTE_BLUETOOTH != 0) available.add(AudioRoute.BLUETOOTH)
        if (mask and CallAudioState.ROUTE_WIRED_HEADSET != 0) available.add(AudioRoute.WIRED_HEADSET)

        val secondary = activeCalls.firstOrNull { it != call }?.let { other ->
            val num = other.details.handle?.schemeSpecificPart.orEmpty()
            ActiveCallSummary(
                callId = other.details.handle?.toString() ?: other.hashCode().toString(),
                remoteName = other.details.callerDisplayName?.takeIf { it.isNotBlank() } ?: num,
                remoteNumberOrUri = num,
                isOnHold = other.state == Call.STATE_HOLDING
            )
        }

        val connectedMs = if (details.connectTimeMillis > 0L) details.connectTimeMillis else null

        _currentSession.value = ActiveCallSession(
            callId = "telecom_${call.hashCode()}",
            remoteName = callerName,
            remoteNumberOrUri = handle,
            sourceType = sourceType,
            sourceLabel = sourceLabel,
            isIncoming = details.callDirection == Call.Details.DIRECTION_INCOMING,
            phase = phase,
            connectedTimeMillis = connectedMs,
            isMuted = audioState?.isMuted ?: false,
            isOnHold = phase == ActiveCallPhase.ON_HOLD,
            audioRoute = route,
            availableRoutes = available.ifEmpty { listOf(AudioRoute.EARPIECE, AudioRoute.SPEAKER) },
            supportsTransfer = false,
            supportsMerge = activeCalls.size >= 2,
            supportsSwap = activeCalls.size >= 2
        ).copy(secondaryCall = secondary)
    }

    companion object {
        @Volatile
        var instance: IpCallInCallService? = null
            private set

        private val _currentSession = MutableStateFlow<ActiveCallSession?>(null)
        val currentSession: StateFlow<ActiveCallSession?> = _currentSession.asStateFlow()
    }
}
