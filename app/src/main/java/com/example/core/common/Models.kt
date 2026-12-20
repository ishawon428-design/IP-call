package com.example.core.common

/**
 * Represents the user's chosen outgoing calling route.
 */
sealed class CallMethod {
    data class Sim(val slotIndex: Int, val subscriptionId: Int, val label: String) : CallMethod()
    data class Sip(val accountId: Long, val accountName: String) : CallMethod()
    data object AskEveryTime : CallMethod()

    fun storageKey(): String = when (this) {
        is Sim -> "SIM:$slotIndex:$subscriptionId"
        is Sip -> "SIP:$accountId"
        AskEveryTime -> "ASK"
    }

    companion object {
        const val KEY_ASK = "ASK"
        const val KEY_SIM_1 = "SIM:0"
        const val KEY_SIM_2 = "SIM:1"
    }
}

enum class SipRegistrationState(val label: String) {
    REGISTERED("Registered"),
    CONNECTING("Connecting"),
    DISCONNECTED("Disconnected"),
    FAILED("Registration failed"),
    DISABLED("Disabled")
}

enum class SipTransport(val label: String, val defaultPort: Int) {
    UDP("UDP", 5060),
    TCP("TCP", 5060),
    TLS("TLS", 5061)
}

enum class BalanceAuthType(val label: String) {
    NONE("No Auth"),
    BEARER_TOKEN("Bearer Token"),
    BASIC_AUTH("Basic Auth"),
    API_KEY_HEADER("API Key Header"),
    QUERY_PARAM("API Key Query Param"),
    USSD("SIM USSD Code")
}

enum class CallDirection {
    INCOMING,
    OUTGOING,
    MISSED,
    REJECTED
}

enum class CallRecordOrigin {
    APP_OWNED,
    SYSTEM_LOG
}

enum class CallSourceType {
    SIM_1,
    SIM_2,
    SIP
}

enum class ThemePreference(val label: String) {
    DARK_NAVY("Dark Navy"),
    LIGHT("Light"),
    SYSTEM("Follow System")
}

enum class AudioRoute(val label: String) {
    EARPIECE("Earpiece"),
    SPEAKER("Speaker"),
    BLUETOOTH("Bluetooth"),
    WIRED_HEADSET("Headset")
}

data class SimCardInfo(
    val slotIndex: Int, // 0 for SIM 1, 1 for SIM 2
    val subscriptionId: Int,
    val carrierName: String,
    val displayName: String,
    val phoneNumber: String?,
    val countryIso: String,
    val isRoaming: Boolean,
    val isAvailable: Boolean,
    val phoneAccountHandleId: String? = null
)

data class ContactInfo(
    val id: Long,
    val lookupKey: String,
    val displayName: String,
    val photoUri: String?,
    val phoneNumbers: List<ContactNumber>,
    val isFavorite: Boolean,
    val groups: List<String> = emptyList(),
    val speedDialSlot: Int? = null,
    val defaultCallMethodKey: String? = null,
    val customRingtoneUri: String? = null
)

data class ContactNumber(
    val number: String,
    val label: String
)

data class NetworkStatus(
    val isConnected: Boolean = false,
    val hasInternet: Boolean = false,
    val isWifi: Boolean = false,
    val isCellular: Boolean = false,
    val isEthernet: Boolean = false,
    val networkType: String = "Offline",
    val signalStrengthLevel: Int = 0, // 0..4
    val isMetered: Boolean = false
)

enum class ActiveCallPhase {
    IDLE,
    OUTGOING_DIALING,
    OUTGOING_RINGING,
    INCOMING_RINGING,
    CONNECTING,
    ACTIVE,
    ON_HOLD,
    TRANSFERRING,
    ENDED
}

data class ActiveCallSession(
    val callId: String,
    val remoteName: String,
    val remoteNumberOrUri: String,
    val photoUri: String? = null,
    val sourceType: CallSourceType,
    val sourceLabel: String,
    val sipAccountId: Long? = null,
    val isIncoming: Boolean,
    val phase: ActiveCallPhase,
    val startTimeMillis: Long = System.currentTimeMillis(),
    val connectedTimeMillis: Long? = null,
    val isMuted: Boolean = false,
    val isOnHold: Boolean = false,
    val isRecording: Boolean = false,
    val audioRoute: AudioRoute = AudioRoute.EARPIECE,
    val availableRoutes: List<AudioRoute> = listOf(AudioRoute.EARPIECE, AudioRoute.SPEAKER),
    val negotiatedCodec: String? = null,
    val rttMs: Long? = null,
    val jitterMs: Double? = null,
    val packetLossPct: Double? = null,
    val supportsTransfer: Boolean = false,
    val supportsMerge: Boolean = false,
    val supportsSwap: Boolean = false,
    val secondaryCall: ActiveCallSummary? = null,
    val statusMessage: String? = null
)

data class ActiveCallSummary(
    val callId: String,
    val remoteName: String,
    val remoteNumberOrUri: String,
    val isOnHold: Boolean
)
