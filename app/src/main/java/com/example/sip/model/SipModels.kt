package com.example.sip.model

import com.example.core.common.SipRegistrationState
import com.example.core.common.SipTransport

enum class SipCodec(
    val sdpName: String,
    val payloadType: Int,
    val clockRate: Int,
    val supportedInNativeEngine: Boolean,
    val note: String
) {
    PCMU("PCMU", 0, 8000, true, "G.711 μ-law (universal compatibility)"),
    PCMA("PCMA", 8, 8000, true, "G.711 A-law (universal compatibility)"),
    OPUS("opus", 111, 48000, false, "Advertised; requires native libopus/PJSIP build for media"),
    G722("G722", 9, 8000, false, "Advertised; requires native PJSIP/libg722 for media"),
    GSM("GSM", 3, 8000, false, "Advertised; requires native GSM codec"),
    G729("G729", 18, 8000, false, "License-dependent; not bundled");

    companion object {
        fun fromCsv(csv: String): List<SipCodec> {
            return csv.split(',')
                .mapNotNull { token -> entries.firstOrNull { it.name.equals(token.trim(), true) } }
                .ifEmpty { listOf(PCMU, PCMA) }
        }
    }
}

data class SipAccountRuntimeStatus(
    val accountId: Long,
    val state: SipRegistrationState = SipRegistrationState.DISCONNECTED,
    val statusCode: Int? = null,
    val statusReason: String? = null,
    val lastError: String? = null,
    val lastRegisteredAt: Long? = null,
    val latencyMs: Long? = null,
    val publicIp: String? = null,
    val publicPort: Int? = null,
    val transport: SipTransport = SipTransport.UDP
)

data class SipServerDiagnostics(
    val server: String,
    val port: Int,
    val transport: SipTransport,
    val reachable: Boolean,
    val dnsResolvedIp: String?,
    val rttMs: Long?,
    val stunMappedAddress: String?,
    val error: String?,
    val checkedAt: Long = System.currentTimeMillis()
)

data class SipCredentials(
    val accountId: Long,
    val accountName: String,
    val username: String,
    val password: String,
    val authUsername: String,
    val displayName: String,
    val domain: String,
    val proxy: String,
    val outboundProxy: String,
    val port: Int,
    val transport: SipTransport,
    val registrationExpirySec: Int,
    val keepAliveIntervalSec: Int,
    val stunServer: String,
    val codecs: List<SipCodec>,
    val srtpEnabled: Boolean,
    val callerIdOverride: String
)
