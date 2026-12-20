package com.example.sip.engine

import com.example.core.common.ActiveCallSession
import com.example.sip.model.SipAccountRuntimeStatus
import com.example.sip.model.SipCredentials
import com.example.sip.model.SipServerDiagnostics
import kotlinx.coroutines.flow.StateFlow

/**
 * Modular SIP engine abstraction so the built-in RFC 3261 Kotlin SIP engine
 * or a custom NDK PJSIP/PJSUA2 bridge can be plugged in without modifying the UI.
 */
interface SipEngine {
    val accountStatuses: StateFlow<Map<Long, SipAccountRuntimeStatus>>
    val activeCall: StateFlow<ActiveCallSession?>
    val callEndedEvents: StateFlow<SipCallEndedEvent?>

    fun registerAccount(credentials: SipCredentials)
    fun unregisterAccount(accountId: Long)
    fun reRegisterAll(accounts: List<SipCredentials>)
    fun shutdown()

    suspend fun testRegistration(credentials: SipCredentials): SipAccountRuntimeStatus
    suspend fun runDiagnostics(credentials: SipCredentials): SipServerDiagnostics

    fun makeCall(credentials: SipCredentials, destination: String, displayName: String? = null): Result<String>
    fun answerIncomingCall()
    fun rejectIncomingCall()
    fun hangUp()
    fun setMute(muted: Boolean)
    fun toggleHold()
    fun sendDtmf(digit: Char)
    fun blindTransfer(targetUriOrNumber: String): Result<Unit>
    fun attendedTransfer(targetUriOrNumber: String): Result<Unit>
    fun setAudioProcessing(aec: Boolean, ns: Boolean, agc: Boolean)
    fun attachRecordingCallback(callback: ((ByteArray) -> Unit)?)
}

data class SipCallEndedEvent(
    val id: Long = System.currentTimeMillis(),
    val accountId: Long,
    val accountName: String,
    val remoteName: String,
    val remoteNumberOrUri: String,
    val isIncoming: Boolean,
    val wasAnswered: Boolean,
    val wasRejected: Boolean,
    val durationSec: Long,
    val result: String,
    val negotiatedCodec: String?
)
