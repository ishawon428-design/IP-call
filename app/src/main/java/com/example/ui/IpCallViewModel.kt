package com.example.ui

import android.app.Application
import android.content.Intent
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.IpCallApplication
import com.example.core.common.BalanceAuthType
import com.example.core.common.CallDirection
import com.example.core.common.CallMethod
import com.example.core.common.CallRecordOrigin
import com.example.core.common.CallSourceType
import com.example.core.common.ContactInfo
import com.example.core.common.PhoneNumberHelper
import com.example.core.common.SipRegistrationState
import com.example.core.common.ThemePreference
import com.example.core.database.BlockedNumberEntity
import com.example.core.database.CallRecordEntity
import com.example.core.database.ContactPreferenceEntity
import com.example.core.database.RecordingEntity
import com.example.core.database.SipAccountEntity
import com.example.core.datastore.UserSettings
import com.example.core.permissions.PermissionHelper
import com.example.core.permissions.PermissionSnapshot
import com.example.core.security.CredentialCipher
import com.example.feature.incall.InCallActivity
import com.example.sip.model.SipAccountRuntimeStatus
import com.example.sip.model.SipServerDiagnostics
import com.example.sip.service.SipForegroundService
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class IpCallViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as IpCallApplication
    private val sipDao = app.database.sipAccountDao()
    private val callDao = app.database.callRecordDao()
    private val contactPrefDao = app.database.contactPreferenceDao()
    private val blockedDao = app.database.blockedNumberDao()
    private val recordingDao = app.database.recordingDao()

    val settings: StateFlow<UserSettings> = app.preferences.settingsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), UserSettings())

    val networkStatus = app.networkMonitor.status
    val simCards = app.simManager.simCards
    val sipStatuses: StateFlow<Map<Long, SipAccountRuntimeStatus>> = app.sipEngine.accountStatuses
    val activeSipCall = app.sipEngine.activeCall

    val sipAccounts: StateFlow<List<SipAccountEntity>> = sipDao.observeAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val blockedNumbers: StateFlow<List<BlockedNumberEntity>> = blockedDao.observeAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val recordings: StateFlow<List<RecordingEntity>> = recordingDao.observeAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val contactPrefs: StateFlow<List<ContactPreferenceEntity>> = contactPrefDao.observeAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _deviceContacts = MutableStateFlow<List<ContactInfo>>(emptyList())
    val contacts: StateFlow<List<ContactInfo>> = combine(_deviceContacts, contactPrefs) { list, prefs ->
        val prefMap = prefs.associateBy { it.lookupKey }
        list.map { c ->
            val p = prefMap[c.lookupKey]
            if (p != null) {
                c.copy(
                    isFavorite = c.isFavorite || p.isFavoriteOverride,
                    speedDialSlot = p.speedDialSlot,
                    defaultCallMethodKey = p.defaultCallMethodKey,
                    customRingtoneUri = p.customRingtoneUri,
                    groups = if (p.groupName.isNotBlank()) listOf(p.groupName) else c.groups
                )
            } else c
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _systemCallLog = MutableStateFlow<List<CallRecordEntity>>(emptyList())
    val allCallRecords: StateFlow<List<CallRecordEntity>> =
        combine(callDao.observeAll(), _systemCallLog) { appRecords, sysRecords ->
            (appRecords + sysRecords).sortedByDescending { it.timestamp }
        }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _permissions = MutableStateFlow(PermissionHelper.snapshot(app))
    val permissions: StateFlow<PermissionSnapshot> = _permissions.asStateFlow()

    private val _statusBanner = MutableStateFlow<String?>(null)
    val statusBanner: StateFlow<String?> = _statusBanner.asStateFlow()

    private val _diagnostics = MutableStateFlow<SipServerDiagnostics?>(null)
    val diagnostics: StateFlow<SipServerDiagnostics?> = _diagnostics.asStateFlow()

    private val _diagnosticsBusy = MutableStateFlow(false)
    val diagnosticsBusy: StateFlow<Boolean> = _diagnosticsBusy.asStateFlow()

    private val _testRegResult = MutableStateFlow<SipAccountRuntimeStatus?>(null)
    val testRegResult: StateFlow<SipAccountRuntimeStatus?> = _testRegResult.asStateFlow()

    private val _balanceBusyIds = MutableStateFlow<Set<Long>>(emptySet())
    val balanceBusyIds: StateFlow<Set<Long>> = _balanceBusyIds.asStateFlow()

    private val _playingRecordingId = MutableStateFlow<Long?>(null)
    val playingRecordingId: StateFlow<Long?> = _playingRecordingId.asStateFlow()

    private val _dialerInput = MutableStateFlow("")
    val dialerInput: StateFlow<String> = _dialerInput.asStateFlow()

    init {
        refreshSystemData()
    }

    fun setDialerInput(value: String) {
        _dialerInput.value = value
    }

    fun clearBanner() {
        _statusBanner.value = null
    }

    fun postMessage(message: String) {
        _statusBanner.value = message
    }

    fun refreshSystemData() {
        _permissions.value = PermissionHelper.snapshot(app)
        app.simManager.refresh()
        app.networkMonitor.refresh()
        viewModelScope.launch {
            _deviceContacts.value = app.contactsRepo.loadContacts()
            _systemCallLog.value = app.callLogRepo.readSystemCallLog()
        }
    }

    fun isDefaultDialer(): Boolean = app.telecomRouter.isDefaultDialer()
    fun buildDefaultDialerIntent(): Intent? = app.telecomRouter.buildRequestDefaultDialerIntent()

    fun getSipState(account: SipAccountEntity): SipRegistrationState {
        if (!account.enabled) return SipRegistrationState.DISABLED
        return sipStatuses.value[account.id]?.state ?: SipRegistrationState.DISCONNECTED
    }

    fun placeCall(numberOrUri: String, method: CallMethod, displayName: String? = null) {
        val cleaned = numberOrUri.trim()
        if (cleaned.isEmpty()) {
            _statusBanner.value = "Enter a phone number or SIP URI"
            return
        }
        viewModelScope.launch {
            if (blockedDao.isBlocked(PhoneNumberHelper.normalize(cleaned))) {
                _statusBanner.value = "This number is in your Blocked list"
                return@launch
            }
            val resolvedName = displayName?.takeIf { it.isNotBlank() }
                ?: contacts.value.firstOrNull { c ->
                    c.phoneNumbers.any {
                        PhoneNumberHelper.normalize(it.number) == PhoneNumberHelper.normalize(cleaned)
                    }
                }?.displayName ?: cleaned

            when (method) {
                is CallMethod.Sim -> {
                    val res = app.telecomRouter.placeSimCall(cleaned, method.slotIndex, method.subscriptionId)
                    res.onSuccess { msg ->
                        _statusBanner.value = msg
                        callDao.insert(
                            CallRecordEntity(
                                origin = CallRecordOrigin.APP_OWNED.name,
                                displayName = resolvedName,
                                number = cleaned,
                                direction = CallDirection.OUTGOING.name,
                                sourceType = if (method.slotIndex == 1) CallSourceType.SIM_2.name else CallSourceType.SIM_1.name,
                                sourceLabel = method.label,
                                timestamp = System.currentTimeMillis(),
                                durationSec = 0,
                                result = "Dialed via ${method.label}"
                            )
                        )
                    }.onFailure { err ->
                        _statusBanner.value = err.message ?: "Could not place SIM call"
                    }
                }
                is CallMethod.Sip -> {
                    val creds = app.getCredentialsById(method.accountId)
                    if (creds == null) {
                        _statusBanner.value = "SIP account not found"
                        return@launch
                    }
                    val res = app.sipEngine.makeCall(creds, cleaned, resolvedName)
                    res.onSuccess {
                        val intent = Intent(app, InCallActivity::class.java).apply {
                            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                        }
                        app.startActivity(intent)
                    }.onFailure { err ->
                        _statusBanner.value = err.message ?: "SIP account is not registered"
                    }
                }
                CallMethod.AskEveryTime -> Unit
            }
        }
    }

    // --- SIP Account CRUD & Registration ---
    fun saveSipAccount(
        existing: SipAccountEntity?,
        accountName: String,
        providerName: String,
        username: String,
        plainPassword: String,
        serverDomain: String,
        sipProxy: String,
        outboundProxy: String,
        port: Int,
        transport: String,
        authUsername: String,
        displayName: String,
        regExpirySec: Int,
        stunServer: String,
        turnServer: String,
        turnUsername: String,
        plainTurnPassword: String,
        codecCsv: String,
        srtpEnabled: Boolean,
        callerIdOverride: String,
        enabled: Boolean,
        priority: Int,
        isDefault: Boolean,
        balanceApiUrl: String,
        balanceHttpMethod: String,
        balanceAuthType: String,
        balanceApiHeaderName: String,
        plainBalanceToken: String,
        balanceAuthUsername: String,
        balanceJsonPath: String,
        balanceCurrencyPath: String,
        balanceCreditPath: String,
        balanceRechargeUrl: String,
        balanceUssdCode: String,
        balanceRefreshIntervalSec: Int
    ) {
        viewModelScope.launch {
            val encPw = if (plainPassword.isNotBlank()) CredentialCipher.encrypt(plainPassword)
            else existing?.encryptedPassword.orEmpty()
            val encTurnPw = if (plainTurnPassword.isNotBlank()) CredentialCipher.encrypt(plainTurnPassword)
            else existing?.encryptedTurnPassword.orEmpty()
            val encToken = if (plainBalanceToken.isNotBlank()) CredentialCipher.encrypt(plainBalanceToken)
            else existing?.encryptedBalanceApiToken.orEmpty()

            val entity = (existing ?: SipAccountEntity(
                accountName = accountName,
                username = username,
                encryptedPassword = encPw,
                serverDomain = serverDomain
            )).copy(
                accountName = accountName.trim(),
                providerName = providerName.trim(),
                username = username.trim(),
                encryptedPassword = encPw,
                serverDomain = serverDomain.trim(),
                sipProxy = sipProxy.trim(),
                outboundProxy = outboundProxy.trim(),
                port = port.coerceIn(1, 65535),
                transport = transport,
                authUsername = authUsername.trim(),
                displayName = displayName.trim(),
                registrationExpirySec = regExpirySec.coerceIn(60, 3600),
                stunServer = stunServer.trim(),
                turnServer = turnServer.trim(),
                turnUsername = turnUsername.trim(),
                encryptedTurnPassword = encTurnPw,
                codecPreferencesCsv = codecCsv,
                srtpEnabled = srtpEnabled,
                callerIdOverride = callerIdOverride.trim(),
                enabled = enabled,
                priority = priority.coerceIn(1, 99),
                isDefault = isDefault,
                balanceApiUrl = balanceApiUrl.trim(),
                balanceHttpMethod = balanceHttpMethod,
                balanceAuthType = balanceAuthType,
                balanceApiHeaderName = balanceApiHeaderName.trim(),
                encryptedBalanceApiToken = encToken,
                balanceAuthUsername = balanceAuthUsername.trim(),
                balanceJsonPath = balanceJsonPath.trim().ifBlank { "balance" },
                balanceCurrencyPath = balanceCurrencyPath.trim().ifBlank { "currency" },
                balanceCreditPath = balanceCreditPath.trim(),
                balanceRechargeUrl = balanceRechargeUrl.trim(),
                balanceUssdCode = balanceUssdCode.trim(),
                balanceRefreshIntervalSec = balanceRefreshIntervalSec.coerceIn(60, 86400)
            )
            val savedId = sipDao.insert(entity)
            if (isDefault) sipDao.setDefaultAccount(savedId)

            if (enabled) {
                SipForegroundService.start(app)
                app.getCredentialsById(savedId)?.let { app.sipEngine.registerAccount(it) }
            } else {
                app.sipEngine.unregisterAccount(savedId)
            }
            _statusBanner.value = "Saved ${entity.accountName}"
        }
    }

    fun toggleSipAccountEnabled(account: SipAccountEntity, enabled: Boolean) {
        viewModelScope.launch {
            sipDao.update(account.copy(enabled = enabled))
            if (enabled) {
                SipForegroundService.start(app)
                app.getCredentialsById(account.id)?.let { app.sipEngine.registerAccount(it) }
            } else {
                app.sipEngine.unregisterAccount(account.id)
            }
        }
    }

    fun setDefaultSipAccount(account: SipAccountEntity) {
        viewModelScope.launch {
            sipDao.setDefaultAccount(account.id)
            app.preferences.updateDefaultSipAccount(account.id)
            _statusBanner.value = "${account.accountName} set as default SIP account"
        }
    }

    fun deleteSipAccount(account: SipAccountEntity) {
        viewModelScope.launch {
            app.sipEngine.unregisterAccount(account.id)
            sipDao.delete(account)
            _statusBanner.value = "Deleted ${account.accountName}"
        }
    }

    fun reconnectSipAccount(account: SipAccountEntity) {
        viewModelScope.launch {
            if (!account.enabled) {
                _statusBanner.value = "Enable ${account.accountName} first"
                return@launch
            }
            SipForegroundService.start(app)
            app.getCredentialsById(account.id)?.let { app.sipEngine.registerAccount(it) }
        }
    }

    fun testSipAccount(account: SipAccountEntity) {
        viewModelScope.launch {
            _testRegResult.value = SipAccountRuntimeStatus(account.id, SipRegistrationState.CONNECTING)
            val creds = app.getCredentialsById(account.id) ?: return@launch
            val result = app.sipEngine.testRegistration(creds)
            _testRegResult.value = result
            _statusBanner.value = when (result.state) {
                SipRegistrationState.REGISTERED -> "SIP 200 OK (${result.latencyMs ?: 0} ms)"
                else -> result.lastError ?: "Registration failed"
            }
        }
    }

    fun clearTestRegResult() {
        _testRegResult.value = null
    }

    fun runDiagnostics(account: SipAccountEntity?) {
        viewModelScope.launch {
            _diagnosticsBusy.value = true
            try {
                if (account == null) {
                    val stun = com.example.sip.protocol.StunClient.discoverMappedAddress("stun.l.google.com:19302")
                    _diagnostics.value = SipServerDiagnostics(
                        server = "stun.l.google.com",
                        port = 19302,
                        transport = com.example.core.common.SipTransport.UDP,
                        reachable = stun != null,
                        dnsResolvedIp = stun?.publicIp,
                        rttMs = stun?.rttMs,
                        stunMappedAddress = stun?.let { "${it.publicIp}:${it.publicPort}" },
                        error = if (stun == null) "STUN server unreachable" else null
                    )
                } else {
                    val creds = app.getCredentialsById(account.id) ?: return@launch
                    _diagnostics.value = app.sipEngine.runDiagnostics(creds)
                }
            } finally {
                _diagnosticsBusy.value = false
            }
        }
    }

    // --- Balance Provider ---
    fun refreshBalance(account: SipAccountEntity) {
        viewModelScope.launch {
            val authType = runCatching { BalanceAuthType.valueOf(account.balanceAuthType) }
                .getOrDefault(BalanceAuthType.NONE)
            if (authType == BalanceAuthType.USSD) {
                val code = account.balanceUssdCode.ifBlank { "*124#" }
                val subId = simCards.value.firstOrNull()?.subscriptionId ?: -1
                app.simManager.sendUssdRequest(subId, code) { res ->
                    viewModelScope.launch {
                        res.onSuccess { text ->
                            sipDao.updateBalance(account.id, null, null, text, System.currentTimeMillis(), null)
                            _statusBanner.value = "USSD: $text"
                        }.onFailure { err ->
                            sipDao.updateBalance(account.id, null, null, null, System.currentTimeMillis(), err.message)
                            _statusBanner.value = err.message ?: "USSD failed"
                        }
                    }
                }
                return@launch
            }

            _balanceBusyIds.value = _balanceBusyIds.value + account.id
            try {
                val res = app.balanceProvider.fetchBalance(account)
                sipDao.updateBalance(
                    id = account.id,
                    amount = res.amount,
                    currency = res.currency,
                    credit = res.remainingCreditText,
                    updatedAt = System.currentTimeMillis(),
                    error = res.error
                )
                if (res.error != null) _statusBanner.value = res.error
                else _statusBanner.value = "Balance updated for ${account.accountName}"
            } finally {
                _balanceBusyIds.value = _balanceBusyIds.value - account.id
            }
        }
    }

    // --- Contacts & Call Log ---
    fun addContact(name: String, number: String) {
        viewModelScope.launch {
            app.contactsRepo.addContact(name, number)
                .onSuccess {
                    refreshSystemData()
                    _statusBanner.value = "Contact added"
                }
                .onFailure { _statusBanner.value = it.message ?: "Unable to add contact" }
        }
    }

    fun deleteContact(lookupKey: String) {
        viewModelScope.launch {
            app.contactsRepo.deleteContact(lookupKey)
                .onSuccess {
                    refreshSystemData()
                    _statusBanner.value = "Contact deleted"
                }
                .onFailure { _statusBanner.value = it.message ?: "Unable to delete contact" }
        }
    }

    fun toggleFavorite(contact: ContactInfo) {
        viewModelScope.launch {
            val newVal = !contact.isFavorite
            app.contactsRepo.setFavorite(contact.id, newVal)
            val existing = contactPrefDao.getByLookupKey(contact.lookupKey)
            contactPrefDao.upsert(
                (existing ?: ContactPreferenceEntity(
                    lookupKey = contact.lookupKey,
                    phoneNumber = contact.phoneNumbers.firstOrNull()?.number.orEmpty(),
                    displayName = contact.displayName
                )).copy(isFavoriteOverride = newVal)
            )
            refreshSystemData()
        }
    }

    fun saveContactPreference(
        contact: ContactInfo,
        defaultCallMethodKey: String?,
        speedDialSlot: Int?,
        groupName: String
    ) {
        viewModelScope.launch {
            val existing = contactPrefDao.getByLookupKey(contact.lookupKey)
            contactPrefDao.upsert(
                (existing ?: ContactPreferenceEntity(
                    lookupKey = contact.lookupKey,
                    phoneNumber = contact.phoneNumbers.firstOrNull()?.number.orEmpty(),
                    displayName = contact.displayName
                )).copy(
                    defaultCallMethodKey = defaultCallMethodKey,
                    speedDialSlot = speedDialSlot,
                    groupName = groupName
                )
            )
            _statusBanner.value = "Saved preferences for ${contact.displayName}"
        }
    }

    fun deleteAppCallRecord(record: CallRecordEntity) {
        if (record.origin != CallRecordOrigin.APP_OWNED.name) {
            _statusBanner.value = "System call-log records must be managed in Android Phone settings"
            return
        }
        viewModelScope.launch { callDao.deleteById(record.id) }
    }

    fun clearAppCallHistory() {
        viewModelScope.launch {
            callDao.clearAppOwned()
            _statusBanner.value = "Cleared IP CALL call records"
        }
    }

    suspend fun exportAppCallRecordsCsv(): String {
        val records = callDao.getAppOwnedRecords()
        return app.callLogRepo.exportAppRecordsToCsv(records)
    }

    // --- Blocked Numbers ---
    fun blockNumber(number: String, reason: String = "Blocked by user") {
        val norm = PhoneNumberHelper.normalize(number)
        if (norm.isBlank()) return
        viewModelScope.launch {
            blockedDao.insert(BlockedNumberEntity(norm, number.trim(), reason))
            _statusBanner.value = "Blocked $number"
        }
    }

    fun unblockNumber(normalized: String) {
        viewModelScope.launch { blockedDao.delete(normalized) }
    }

    // --- Recordings ---
    fun togglePlayRecording(rec: RecordingEntity) {
        if (_playingRecordingId.value == rec.id) {
            app.recordingManager.stopPlayback()
            _playingRecordingId.value = null
        } else {
            _playingRecordingId.value = rec.id
            app.recordingManager.playRecording(rec) {
                viewModelScope.launch { _playingRecordingId.value = null }
            }
        }
    }

    fun renameRecording(id: Long, newTitle: String) {
        viewModelScope.launch { recordingDao.rename(id, newTitle.trim()) }
    }

    fun deleteRecording(rec: RecordingEntity) {
        viewModelScope.launch {
            app.recordingManager.stopPlayback()
            app.recordingManager.deleteFile(rec.fileName)
            recordingDao.deleteById(rec.id)
        }
    }

    // --- Preferences ---
    fun updateTheme(theme: ThemePreference) = viewModelScope.launch { app.preferences.updateTheme(theme) }
    fun updateDefaultCallMethod(key: String) = viewModelScope.launch { app.preferences.updateDefaultCallMethod(key) }
    fun updateDefaultSimSlot(slot: Int) = viewModelScope.launch { app.preferences.updateDefaultSimSlot(slot) }
    fun updateBoolPref(key: String, value: Boolean) = viewModelScope.launch { app.preferences.updateBoolean(key, value) }
    fun updateIntPref(key: String, value: Int) = viewModelScope.launch { app.preferences.updateInt(key, value) }
    fun updateStringPref(key: String, value: String) = viewModelScope.launch { app.preferences.updateString(key, value) }

    // --- Encrypted Backup / Restore ---
    suspend fun exportEncryptedBackup(passphrase: String): Result<String> = runCatching {
        require(passphrase.length >= 6) { "Passphrase must be at least 6 characters" }
        val json = org.json.JSONObject().apply {
            put("version", 1)
            put("exportedAt", System.currentTimeMillis())
            val accts = org.json.JSONArray()
            sipDao.getAll().forEach { a ->
                accts.put(org.json.JSONObject().apply {
                    put("accountName", a.accountName)
                    put("providerName", a.providerName)
                    put("username", a.username)
                    put("serverDomain", a.serverDomain)
                    put("port", a.port)
                    put("transport", a.transport)
                    put("displayName", a.displayName)
                    put("stunServer", a.stunServer)
                    put("balanceApiUrl", a.balanceApiUrl)
                })
            }
            put("sipAccounts", accts)
        }.toString()
        CredentialCipher.encryptWithPassphrase(json, passphrase)
    }

    fun getAccountCallStats(accountId: Long) = Triple(
        callDao.observeTotalDurationForAccount(accountId),
        callDao.observeIncomingDurationForAccount(accountId),
        callDao.observeOutgoingDurationForAccount(accountId)
    )
}
