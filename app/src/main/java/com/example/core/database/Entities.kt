package com.example.core.database

import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * Local-first SIP account record. All passwords and API tokens are stored
 * encrypted via [com.example.core.security.CredentialCipher] (Android Keystore AES-256-GCM).
 */
@Entity(tableName = "sip_accounts")
data class SipAccountEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val accountName: String,
    val providerName: String = "",
    val username: String,
    val encryptedPassword: String,
    val serverDomain: String,
    val sipProxy: String = "",
    val outboundProxy: String = "",
    val port: Int = 5060,
    val transport: String = "UDP", // UDP, TCP, TLS
    val authUsername: String = "",
    val displayName: String = "",
    val registrationExpirySec: Int = 300,
    val keepAliveIntervalSec: Int = 25,
    val stunServer: String = "stun.l.google.com:19302",
    val turnServer: String = "",
    val turnUsername: String = "",
    val encryptedTurnPassword: String = "",
    val codecPreferencesCsv: String = "PCMU,PCMA,G722,GSM,OPUS",
    val srtpEnabled: Boolean = false,
    val callerIdOverride: String = "",
    val enabled: Boolean = true,
    val priority: Int = 1,
    val isDefault: Boolean = false,
    // Balance Provider Integration
    val balanceApiUrl: String = "",
    val balanceHttpMethod: String = "GET",
    val balanceAuthType: String = "NONE", // NONE, BEARER_TOKEN, BASIC_AUTH, API_KEY_HEADER, QUERY_PARAM, USSD
    val balanceApiHeaderName: String = "X-API-Key",
    val encryptedBalanceApiToken: String = "",
    val balanceAuthUsername: String = "",
    val balanceJsonPath: String = "balance",
    val balanceCurrencyPath: String = "currency",
    val balanceCreditPath: String = "",
    val balanceRechargeUrl: String = "",
    val balanceUssdCode: String = "",
    val balanceRefreshIntervalSec: Int = 300,
    val lastBalanceAmount: Double? = null,
    val lastBalanceCurrency: String? = null,
    val lastBalanceRemainingCredit: String? = null,
    val lastBalanceUpdatedAt: Long? = null,
    val lastBalanceError: String? = null,
    // Live-persisted registration metadata (never fakes "Registered")
    val lastRegStatus: String = "DISCONNECTED",
    val lastRegError: String? = null,
    val lastRegSuccessAt: Long? = null,
    val lastRegLatencyMs: Long? = null,
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "call_records")
data class CallRecordEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val origin: String = "APP_OWNED", // APP_OWNED or SYSTEM_LOG
    val displayName: String,
    val number: String,
    val direction: String, // INCOMING, OUTGOING, MISSED, REJECTED
    val sourceType: String, // SIM_1, SIM_2, SIP
    val sourceLabel: String,
    val sipAccountId: Long? = null,
    val timestamp: Long = System.currentTimeMillis(),
    val durationSec: Long = 0,
    val result: String = "Completed",
    val callCharge: Double? = null,
    val currency: String? = null,
    val remoteUri: String? = null,
    val negotiatedCodec: String? = null
)

@Entity(tableName = "contact_preferences")
data class ContactPreferenceEntity(
    @PrimaryKey val lookupKey: String,
    val phoneNumber: String,
    val displayName: String,
    val defaultCallMethodKey: String? = null,
    val speedDialSlot: Int? = null,
    val groupName: String = "",
    val customRingtoneUri: String? = null,
    val isFavoriteOverride: Boolean = false
)

@Entity(tableName = "blocked_numbers")
data class BlockedNumberEntity(
    @PrimaryKey val normalizedNumber: String,
    val originalNumber: String,
    val reason: String = "Blocked by user",
    val createdAt: Long = System.currentTimeMillis()
)

@Entity(tableName = "recordings")
data class RecordingEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val fileName: String,
    val contactName: String,
    val phoneNumber: String,
    val sourceLabel: String,
    val timestamp: Long = System.currentTimeMillis(),
    val durationSec: Long = 0,
    val sizeBytes: Long = 0,
    val isEncrypted: Boolean = true,
    val ivBase64: String = ""
)
