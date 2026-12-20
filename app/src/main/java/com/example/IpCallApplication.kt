package com.example

import android.app.Application
import com.example.audio.CallRecordingManager
import com.example.core.common.CallDirection
import com.example.core.common.CallRecordOrigin
import com.example.core.common.CallSourceType
import com.example.core.common.SipRegistrationState
import com.example.core.common.SipTransport
import com.example.core.database.CallRecordEntity
import com.example.core.database.IpCallDatabase
import com.example.core.database.SipAccountEntity
import com.example.core.datastore.AppPreferences
import com.example.core.network.NetworkMonitor
import com.example.core.security.CredentialCipher
import com.example.data.local.DeviceCallLogRepository
import com.example.data.local.DeviceContactsRepository
import com.example.data.remote.BalanceProvider
import com.example.sip.engine.NativeKotlinSipEngine
import com.example.sip.engine.SipEngine
import com.example.sip.model.SipCodec
import com.example.sip.model.SipCredentials
import com.example.sip.service.SipForegroundService
import com.example.telecom.SimManager
import com.example.telecom.TelecomCallRouter
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class IpCallApplication : Application() {

    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    lateinit var database: IpCallDatabase
        private set
    lateinit var preferences: AppPreferences
        private set
    lateinit var networkMonitor: NetworkMonitor
        private set
    lateinit var simManager: SimManager
        private set
    lateinit var telecomRouter: TelecomCallRouter
        private set
    lateinit var sipEngine: SipEngine
        private set
    lateinit var balanceProvider: BalanceProvider
        private set
    lateinit var contactsRepo: DeviceContactsRepository
        private set
    lateinit var callLogRepo: DeviceCallLogRepository
        private set
    lateinit var recordingManager: CallRecordingManager
        private set

    override fun onCreate() {
        super.onCreate()
        database = IpCallDatabase.getInstance(this)
        preferences = AppPreferences(this)
        networkMonitor = NetworkMonitor(this).also { it.start() }
        simManager = SimManager(this).also { it.refresh() }
        telecomRouter = TelecomCallRouter(this, simManager)
        sipEngine = NativeKotlinSipEngine()
        balanceProvider = BalanceProvider()
        contactsRepo = DeviceContactsRepository(this)
        callLogRepo = DeviceCallLogRepository(this)
        recordingManager = CallRecordingManager(this)

        SipForegroundService.createChannels(this)
        observeSipStatePersistence()
        observeCallEndedEvents()
        observeNetworkTransitions()
        observeAudioPrefs()
        bootEnabledSipAccounts()
    }

    private fun bootEnabledSipAccounts() {
        appScope.launch {
            val enabled = database.sipAccountDao().getAll().filter { it.enabled }
            if (enabled.isNotEmpty()) {
                SipForegroundService.start(this@IpCallApplication)
                enabled.forEach { entity ->
                    sipEngine.registerAccount(entity.toCredentials())
                }
            }
        }
    }

    private fun observeSipStatePersistence() {
        appScope.launch {
            sipEngine.accountStatuses.collect { map ->
                map.values.forEach { status ->
                    database.sipAccountDao().updateRegistrationStatus(
                        id = status.accountId,
                        status = status.state.name,
                        error = status.lastError,
                        successAt = if (status.state == SipRegistrationState.REGISTERED) {
                            status.lastRegisteredAt
                        } else null,
                        latencyMs = status.latencyMs
                    )
                }
            }
        }
    }

    private fun observeCallEndedEvents() {
        appScope.launch {
            sipEngine.callEndedEvents.collect { event ->
                event ?: return@collect
                val direction = when {
                    event.wasRejected -> CallDirection.REJECTED
                    event.isIncoming && !event.wasAnswered -> CallDirection.MISSED
                    event.isIncoming -> CallDirection.INCOMING
                    else -> CallDirection.OUTGOING
                }
                database.callRecordDao().insert(
                    CallRecordEntity(
                        origin = CallRecordOrigin.APP_OWNED.name,
                        displayName = event.remoteName,
                        number = event.remoteNumberOrUri,
                        direction = direction.name,
                        sourceType = CallSourceType.SIP.name,
                        sourceLabel = event.accountName,
                        sipAccountId = event.accountId,
                        timestamp = System.currentTimeMillis(),
                        durationSec = event.durationSec,
                        result = event.result,
                        remoteUri = event.remoteNumberOrUri,
                        negotiatedCodec = event.negotiatedCodec
                    )
                )
                if (direction == CallDirection.MISSED) {
                    SipForegroundService.postMissedCallNotification(
                        this@IpCallApplication,
                        event.remoteName,
                        event.accountName
                    )
                }
                if (recordingManager.isRecording()) {
                    sipEngine.attachRecordingCallback(null)
                    recordingManager.stopAndSave()?.let { rec ->
                        database.recordingDao().insert(rec)
                    }
                }
            }
        }
    }

    private fun observeNetworkTransitions() {
        appScope.launch {
            networkMonitor.networkChangedEvents
                .drop(1)
                .distinctUntilChanged()
                .collect {
                    if (networkMonitor.status.value.isConnected) {
                        val enabled = database.sipAccountDao().getAll().filter { it.enabled }
                        if (enabled.isNotEmpty()) {
                            sipEngine.reRegisterAll(enabled.map { it.toCredentials() })
                        }
                    }
                }
        }
    }

    private fun observeAudioPrefs() {
        appScope.launch {
            preferences.settingsFlow.collect { s ->
                sipEngine.setAudioProcessing(s.echoCancellation, s.noiseSuppression, s.autoGainControl)
            }
        }
    }

    fun SipAccountEntity.toCredentials(): SipCredentials {
        val decryptedPw = runCatching { CredentialCipher.decrypt(encryptedPassword) }.getOrDefault("")
        val transportEnum = runCatching { SipTransport.valueOf(transport) }.getOrDefault(SipTransport.UDP)
        return SipCredentials(
            accountId = id,
            accountName = accountName,
            username = username,
            password = decryptedPw,
            authUsername = authUsername,
            displayName = displayName,
            domain = serverDomain,
            proxy = sipProxy,
            outboundProxy = outboundProxy,
            port = port,
            transport = transportEnum,
            registrationExpirySec = registrationExpirySec,
            keepAliveIntervalSec = keepAliveIntervalSec,
            stunServer = stunServer,
            codecs = SipCodec.fromCsv(codecPreferencesCsv),
            srtpEnabled = srtpEnabled,
            callerIdOverride = callerIdOverride
        )
    }

    suspend fun getCredentialsById(accountId: Long): SipCredentials? {
        return database.sipAccountDao().getById(accountId)?.toCredentials()
    }
}
