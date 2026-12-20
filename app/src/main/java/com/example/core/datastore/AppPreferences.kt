package com.example.core.datastore

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.core.common.CallMethod
import com.example.core.common.ThemePreference
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.ipCallDataStore: DataStore<Preferences> by preferencesDataStore(name = "ipcall_prefs")

data class UserSettings(
    val defaultCallMethodKey: String = CallMethod.KEY_ASK,
    val defaultSimSlot: Int = 0,
    val defaultSipAccountId: Long = -1L,
    val themePreference: ThemePreference = ThemePreference.DARK_NAVY,
    val vibrationEnabled: Boolean = true,
    val confirmBeforeCall: Boolean = false,
    val autoRedial: Boolean = false,
    val callWaitingEnabled: Boolean = true,
    val dtmfToneEnabled: Boolean = true,
    val internationalPrefix: String = "+",
    val dndEnabled: Boolean = false,
    val autoAnswerEnabled: Boolean = false,
    val autoAnswerDelaySec: Int = 3,
    val callDurationAlertMin: Int = 0, // 0 = off
    val showSipRegNotification: Boolean = true,
    val biometricLockEnabled: Boolean = false,
    val balanceRefreshIntervalMin: Int = 15,
    val echoCancellation: Boolean = true,
    val noiseSuppression: Boolean = true,
    val autoGainControl: Boolean = true,
    val recordingConsentAccepted: Boolean = false,
    val privacyPolicyAccepted: Boolean = false,
    val pushGatewayUrl: String = "",
    val languageCode: String = "en",
    val selectedCountryIso: String = "US",
    val customRingtoneUri: String = ""
)

class AppPreferences(private val context: Context) {

    private object Keys {
        val DEFAULT_CALL_METHOD = stringPreferencesKey("default_call_method")
        val DEFAULT_SIM_SLOT = intPreferencesKey("default_sim_slot")
        val DEFAULT_SIP_ID = stringPreferencesKey("default_sip_id")
        val THEME = stringPreferencesKey("theme_preference")
        val VIBRATION = booleanPreferencesKey("vibration_enabled")
        val CONFIRM_CALL = booleanPreferencesKey("confirm_before_call")
        val AUTO_REDIAL = booleanPreferencesKey("auto_redial")
        val CALL_WAITING = booleanPreferencesKey("call_waiting")
        val DTMF_TONE = booleanPreferencesKey("dtmf_tone")
        val INTL_PREFIX = stringPreferencesKey("intl_prefix")
        val DND = booleanPreferencesKey("dnd_enabled")
        val AUTO_ANSWER = booleanPreferencesKey("auto_answer")
        val AUTO_ANSWER_DELAY = intPreferencesKey("auto_answer_delay_sec")
        val DURATION_ALERT_MIN = intPreferencesKey("duration_alert_min")
        val SIP_REG_NOTIF = booleanPreferencesKey("sip_reg_notification")
        val BIOMETRIC_LOCK = booleanPreferencesKey("biometric_lock")
        val BALANCE_REFRESH_MIN = intPreferencesKey("balance_refresh_min")
        val ECHO_CANCEL = booleanPreferencesKey("echo_cancellation")
        val NOISE_SUPPRESS = booleanPreferencesKey("noise_suppression")
        val AUTO_GAIN = booleanPreferencesKey("auto_gain_control")
        val RECORDING_CONSENT = booleanPreferencesKey("recording_consent")
        val PRIVACY_ACCEPTED = booleanPreferencesKey("privacy_accepted")
        val PUSH_GATEWAY = stringPreferencesKey("push_gateway_url")
        val LANGUAGE = stringPreferencesKey("language_code")
        val COUNTRY_ISO = stringPreferencesKey("country_iso")
        val RINGTONE_URI = stringPreferencesKey("custom_ringtone_uri")
    }

    val settingsFlow: Flow<UserSettings> = context.ipCallDataStore.data.map { prefs ->
        val themeStr = prefs[Keys.THEME] ?: ThemePreference.DARK_NAVY.name
        val theme = runCatching { ThemePreference.valueOf(themeStr) }
            .getOrDefault(ThemePreference.DARK_NAVY)
        UserSettings(
            defaultCallMethodKey = prefs[Keys.DEFAULT_CALL_METHOD] ?: CallMethod.KEY_ASK,
            defaultSimSlot = prefs[Keys.DEFAULT_SIM_SLOT] ?: 0,
            defaultSipAccountId = prefs[Keys.DEFAULT_SIP_ID]?.toLongOrNull() ?: -1L,
            themePreference = theme,
            vibrationEnabled = prefs[Keys.VIBRATION] ?: true,
            confirmBeforeCall = prefs[Keys.CONFIRM_CALL] ?: false,
            autoRedial = prefs[Keys.AUTO_REDIAL] ?: false,
            callWaitingEnabled = prefs[Keys.CALL_WAITING] ?: true,
            dtmfToneEnabled = prefs[Keys.DTMF_TONE] ?: true,
            internationalPrefix = prefs[Keys.INTL_PREFIX] ?: "+",
            dndEnabled = prefs[Keys.DND] ?: false,
            autoAnswerEnabled = prefs[Keys.AUTO_ANSWER] ?: false,
            autoAnswerDelaySec = prefs[Keys.AUTO_ANSWER_DELAY] ?: 3,
            callDurationAlertMin = prefs[Keys.DURATION_ALERT_MIN] ?: 0,
            showSipRegNotification = prefs[Keys.SIP_REG_NOTIF] ?: true,
            biometricLockEnabled = prefs[Keys.BIOMETRIC_LOCK] ?: false,
            balanceRefreshIntervalMin = prefs[Keys.BALANCE_REFRESH_MIN] ?: 15,
            echoCancellation = prefs[Keys.ECHO_CANCEL] ?: true,
            noiseSuppression = prefs[Keys.NOISE_SUPPRESS] ?: true,
            autoGainControl = prefs[Keys.AUTO_GAIN] ?: true,
            recordingConsentAccepted = prefs[Keys.RECORDING_CONSENT] ?: false,
            privacyPolicyAccepted = prefs[Keys.PRIVACY_ACCEPTED] ?: false,
            pushGatewayUrl = prefs[Keys.PUSH_GATEWAY] ?: "",
            languageCode = prefs[Keys.LANGUAGE] ?: "en",
            selectedCountryIso = prefs[Keys.COUNTRY_ISO] ?: "US",
            customRingtoneUri = prefs[Keys.RINGTONE_URI] ?: ""
        )
    }

    suspend fun updateDefaultCallMethod(key: String) {
        context.ipCallDataStore.edit { it[Keys.DEFAULT_CALL_METHOD] = key }
    }

    suspend fun updateDefaultSimSlot(slot: Int) {
        context.ipCallDataStore.edit { it[Keys.DEFAULT_SIM_SLOT] = slot }
    }

    suspend fun updateDefaultSipAccount(id: Long) {
        context.ipCallDataStore.edit { it[Keys.DEFAULT_SIP_ID] = id.toString() }
    }

    suspend fun updateTheme(theme: ThemePreference) {
        context.ipCallDataStore.edit { it[Keys.THEME] = theme.name }
    }

    suspend fun updateBoolean(key: String, value: Boolean) {
        context.ipCallDataStore.edit { prefs ->
            when (key) {
                "vibration" -> prefs[Keys.VIBRATION] = value
                "confirm_call" -> prefs[Keys.CONFIRM_CALL] = value
                "auto_redial" -> prefs[Keys.AUTO_REDIAL] = value
                "call_waiting" -> prefs[Keys.CALL_WAITING] = value
                "dtmf_tone" -> prefs[Keys.DTMF_TONE] = value
                "dnd" -> prefs[Keys.DND] = value
                "auto_answer" -> prefs[Keys.AUTO_ANSWER] = value
                "sip_reg_notif" -> prefs[Keys.SIP_REG_NOTIF] = value
                "biometric_lock" -> prefs[Keys.BIOMETRIC_LOCK] = value
                "echo_cancel" -> prefs[Keys.ECHO_CANCEL] = value
                "noise_suppress" -> prefs[Keys.NOISE_SUPPRESS] = value
                "auto_gain" -> prefs[Keys.AUTO_GAIN] = value
                "recording_consent" -> prefs[Keys.RECORDING_CONSENT] = value
                "privacy_accepted" -> prefs[Keys.PRIVACY_ACCEPTED] = value
            }
        }
    }

    suspend fun updateInt(key: String, value: Int) {
        context.ipCallDataStore.edit { prefs ->
            when (key) {
                "auto_answer_delay" -> prefs[Keys.AUTO_ANSWER_DELAY] = value
                "duration_alert_min" -> prefs[Keys.DURATION_ALERT_MIN] = value
                "balance_refresh_min" -> prefs[Keys.BALANCE_REFRESH_MIN] = value
            }
        }
    }

    suspend fun updateString(key: String, value: String) {
        context.ipCallDataStore.edit { prefs ->
            when (key) {
                "intl_prefix" -> prefs[Keys.INTL_PREFIX] = value
                "push_gateway" -> prefs[Keys.PUSH_GATEWAY] = value
                "language" -> prefs[Keys.LANGUAGE] = value
                "country_iso" -> prefs[Keys.COUNTRY_ISO] = value
                "ringtone_uri" -> prefs[Keys.RINGTONE_URI] = value
            }
        }
    }
}
