package com.example

import android.content.Intent
import android.hardware.biometrics.BiometricPrompt
import android.os.Build
import android.os.Bundle
import android.os.CancellationSignal
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Contacts
import androidx.compose.material.icons.outlined.Dialpad
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.rounded.Contacts
import androidx.compose.material.icons.rounded.Dialpad
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.PhoneInTalk
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.core.common.CallMethod
import com.example.core.common.PhoneNumberHelper
import com.example.core.permissions.PermissionHelper
import com.example.feature.balance.BalanceScreen
import com.example.feature.contacts.ContactsScreen
import com.example.feature.dialer.KeypadScreen
import com.example.feature.home.HomeScreen
import com.example.feature.incall.InCallActivity
import com.example.feature.recents.RecentsScreen
import com.example.feature.settings.SettingsScreen
import com.example.feature.settings.SettingsSubPage
import com.example.feature.sipaccounts.SipAccountsScreen
import com.example.telecom.IpCallInCallService
import com.example.ui.IpCallViewModel
import com.example.ui.components.CallingMethodPickerSheet
import com.example.ui.theme.CallAnswerGreen
import com.example.ui.theme.IpCallTheme

private enum class MainTab(
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
) {
    HOME("Home", Icons.Rounded.Home, Icons.Outlined.Home, "nav_home"),
    CONTACTS("Contacts", Icons.Rounded.Contacts, Icons.Outlined.Contacts, "nav_contacts"),
    RECENTS("Recents", Icons.Rounded.History, Icons.Outlined.History, "nav_recents"),
    KEYPAD("Keypad", Icons.Rounded.Dialpad, Icons.Outlined.Dialpad, "nav_keypad"),
    SETTINGS("Settings", Icons.Rounded.Settings, Icons.Outlined.Settings, "nav_settings")
}

private enum class OverlayScreen {
    NONE, SIP_ACCOUNTS, BALANCE
}

class MainActivity : ComponentActivity() {

    private var pendingDialUri by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        pendingDialUri = extractDialNumber(intent)

        setContent {
            val vm: IpCallViewModel = viewModel()
            val settings by vm.settings.collectAsStateWithLifecycle()
            val networkStatus by vm.networkStatus.collectAsStateWithLifecycle()
            val simCards by vm.simCards.collectAsStateWithLifecycle()
            val sipAccounts by vm.sipAccounts.collectAsStateWithLifecycle()
            val sipStatuses by vm.sipStatuses.collectAsStateWithLifecycle()
            val contacts by vm.contacts.collectAsStateWithLifecycle()
            val records by vm.allCallRecords.collectAsStateWithLifecycle()
            val permissions by vm.permissions.collectAsStateWithLifecycle()
            val banner by vm.statusBanner.collectAsStateWithLifecycle()
            val diagnostics by vm.diagnostics.collectAsStateWithLifecycle()
            val diagnosticsBusy by vm.diagnosticsBusy.collectAsStateWithLifecycle()
            val testRegResult by vm.testRegResult.collectAsStateWithLifecycle()
            val balanceBusyIds by vm.balanceBusyIds.collectAsStateWithLifecycle()
            val recordings by vm.recordings.collectAsStateWithLifecycle()
            val playingRecordingId by vm.playingRecordingId.collectAsStateWithLifecycle()
            val blockedNumbers by vm.blockedNumbers.collectAsStateWithLifecycle()
            val dialInput by vm.dialerInput.collectAsStateWithLifecycle()
            val activeSipCall by vm.activeSipCall.collectAsStateWithLifecycle()
            val activeTelecomCall by IpCallInCallService.currentSession.collectAsStateWithLifecycle()

            var currentTab by rememberSaveable { mutableStateOf(MainTab.HOME) }
            var overlay by rememberSaveable { mutableStateOf(OverlayScreen.NONE) }
            var settingsInitialPage by remember { mutableStateOf(SettingsSubPage.MAIN) }
            var quickCallTarget by remember { mutableStateOf<Pair<String, String?>?>(null) }
            var unlocked by remember { mutableStateOf(false) }

            val snackbarHostState = remember { SnackbarHostState() }

            val permissionLauncher = rememberLauncherForActivityResult(
                ActivityResultContracts.RequestMultiplePermissions()
            ) {
                vm.refreshSystemData()
            }

            val defaultDialerLauncher = rememberLauncherForActivityResult(
                ActivityResultContracts.StartActivityForResult()
            ) {
                vm.refreshSystemData()
            }

            LaunchedEffect(pendingDialUri) {
                pendingDialUri?.let { num ->
                    vm.setDialerInput(num)
                    currentTab = MainTab.KEYPAD
                    pendingDialUri = null
                }
            }

            LaunchedEffect(banner) {
                banner?.let {
                    snackbarHostState.showSnackbar(it)
                    vm.clearBanner()
                }
            }

            IpCallTheme(preference = settings.themePreference) {
                // Optional Biometric Lock Gate
                if (settings.biometricLockEnabled && !unlocked && Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    BiometricLockGate(
                        onUnlockRequested = {
                            val prompt = BiometricPrompt.Builder(this)
                                .setTitle("Unlock IP CALL")
                                .setSubtitle("Authenticate to access calls and SIP accounts")
                                .setNegativeButton("Cancel", ContextCompat.getMainExecutor(this)) { _, _ -> }
                                .build()
                            prompt.authenticate(
                                CancellationSignal(),
                                ContextCompat.getMainExecutor(this),
                                object : BiometricPrompt.AuthenticationCallback() {
                                    override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult?) {
                                        unlocked = true
                                    }
                                }
                            )
                        }
                    )
                    return@IpCallTheme
                }

                when (overlay) {
                    OverlayScreen.SIP_ACCOUNTS -> {
                        SipAccountsScreen(
                            accounts = sipAccounts,
                            statuses = sipStatuses,
                            testRegResult = testRegResult,
                            onBack = {
                                vm.clearTestRegResult()
                                overlay = OverlayScreen.NONE
                            },
                            onToggleEnabled = vm::toggleSipAccountEnabled,
                            onSetDefault = vm::setDefaultSipAccount,
                            onReconnect = vm::reconnectSipAccount,
                            onTestRegistration = vm::testSipAccount,
                            onDelete = vm::deleteSipAccount,
                            onSaveAccount = vm::saveSipAccount
                        )
                    }

                    OverlayScreen.BALANCE -> {
                        BalanceScreen(
                            accounts = sipAccounts,
                            statuses = sipStatuses,
                            allRecords = records,
                            busyIds = balanceBusyIds,
                            onBack = { overlay = OverlayScreen.NONE },
                            onRefreshBalance = vm::refreshBalance,
                            onOpenSipAccounts = { overlay = OverlayScreen.SIP_ACCOUNTS }
                        )
                    }

                    OverlayScreen.NONE -> {
                        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
                            val useRail = maxWidth >= 600.dp

                            Scaffold(
                                containerColor = MaterialTheme.colorScheme.background,
                                contentWindowInsets = WindowInsets.safeDrawing,
                                snackbarHost = { SnackbarHost(snackbarHostState) },
                                bottomBar = {
                                    if (!useRail) {
                                        NavigationBar(
                                            containerColor = MaterialTheme.colorScheme.surface,
                                            tonalElevation = 0.dp,
                                            windowInsets = WindowInsets.navigationBars
                                        ) {
                                            MainTab.entries.forEach { tab ->
                                                val selected = currentTab == tab
                                                NavigationBarItem(
                                                    selected = selected,
                                                    onClick = {
                                                        settingsInitialPage = SettingsSubPage.MAIN
                                                        currentTab = tab
                                                    },
                                                    icon = {
                                                        Icon(
                                                            if (selected) tab.selectedIcon else tab.unselectedIcon,
                                                            contentDescription = tab.label
                                                        )
                                                    },
                                                    label = {
                                                        Text(tab.label, style = MaterialTheme.typography.labelSmall, maxLines = 1)
                                                    },
                                                    colors = NavigationBarItemDefaults.colors(
                                                        selectedIconColor = MaterialTheme.colorScheme.primary,
                                                        selectedTextColor = MaterialTheme.colorScheme.primary,
                                                        indicatorColor = MaterialTheme.colorScheme.primaryContainer
                                                    ),
                                                    modifier = Modifier.testTag(tab.testTag)
                                                )
                                            }
                                        }
                                    }
                                }
                            ) { innerPadding ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxSize()
                                        .padding(innerPadding)
                                ) {
                                    if (useRail) {
                                        NavigationRail(
                                            containerColor = MaterialTheme.colorScheme.surface,
                                            modifier = Modifier.fillMaxHeight()
                                        ) {
                                            MainTab.entries.forEach { tab ->
                                                val selected = currentTab == tab
                                                NavigationRailItem(
                                                    selected = selected,
                                                    onClick = {
                                                        settingsInitialPage = SettingsSubPage.MAIN
                                                        currentTab = tab
                                                    },
                                                    icon = {
                                                        Icon(
                                                            if (selected) tab.selectedIcon else tab.unselectedIcon,
                                                            contentDescription = tab.label
                                                        )
                                                    },
                                                    label = { Text(tab.label) },
                                                    modifier = Modifier.testTag(tab.testTag)
                                                )
                                            }
                                        }
                                    }

                                    Column(modifier = Modifier.weight(1f).fillMaxHeight()) {
                                        // Return-to-active-call banner
                                        val active = activeSipCall ?: activeTelecomCall
                                        if (active != null) {
                                            Surface(
                                                color = CallAnswerGreen,
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .clickable {
                                                        startActivity(Intent(this@MainActivity, InCallActivity::class.java))
                                                    }
                                            ) {
                                                Row(
                                                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                                                    verticalAlignment = Alignment.CenterVertically,
                                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                                ) {
                                                    Icon(Icons.Rounded.PhoneInTalk, null, tint = Color.White, modifier = Modifier.size(18.dp))
                                                    Text(
                                                        "Tap to return to call • ${active.remoteName} (${active.sourceLabel})",
                                                        color = Color.White,
                                                        style = MaterialTheme.typography.labelLarge
                                                    )
                                                }
                                            }
                                        }

                                        Box(modifier = Modifier.weight(1f)) {
                                            when (currentTab) {
                                                MainTab.HOME -> HomeScreen(
                                                    sipAccounts = sipAccounts,
                                                    sipStatuses = sipStatuses,
                                                    simCards = simCards,
                                                    networkStatus = networkStatus,
                                                    favorites = contacts.filter { it.isFavorite },
                                                    recentCalls = records,
                                                    onOpenSipAccounts = { overlay = OverlayScreen.SIP_ACCOUNTS },
                                                    onOpenBalance = { overlay = OverlayScreen.BALANCE },
                                                    onOpenDiagnostics = {
                                                        settingsInitialPage = SettingsSubPage.DIAGNOSTICS
                                                        currentTab = MainTab.SETTINGS
                                                    },
                                                    onOpenRecents = { currentTab = MainTab.RECENTS },
                                                    onOpenKeypad = { currentTab = MainTab.KEYPAD },
                                                    onRefreshBalance = vm::refreshBalance,
                                                    onQuickCall = { num, name -> quickCallTarget = num to name },
                                                    onRefreshSystem = vm::refreshSystemData
                                                )

                                                MainTab.CONTACTS -> ContactsScreen(
                                                    contacts = contacts,
                                                    hasContactsPermission = permissions.contacts,
                                                    onRequestPermission = {
                                                        permissionLauncher.launch(PermissionHelper.coreCallingPermissions())
                                                    },
                                                    onAddContact = vm::addContact,
                                                    onDeleteContact = vm::deleteContact,
                                                    onToggleFavorite = vm::toggleFavorite,
                                                    onBlockNumber = vm::blockNumber,
                                                    onCallNumber = { num, name -> quickCallTarget = num to name },
                                                    onSaveContactPrefs = vm::saveContactPreference
                                                )

                                                MainTab.RECENTS -> RecentsScreen(
                                                    records = records,
                                                    onRedial = { num, name -> quickCallTarget = num to name },
                                                    onDeleteRecord = vm::deleteAppCallRecord,
                                                    onClearAppRecords = vm::clearAppCallHistory,
                                                    onExportCsv = vm::exportAppCallRecordsCsv
                                                )

                                                MainTab.KEYPAD -> KeypadScreen(
                                                    dialInput = dialInput,
                                                    onDialInputChange = vm::setDialerInput,
                                                    contacts = contacts,
                                                    simCards = simCards,
                                                    sipAccounts = sipAccounts,
                                                    sipStatuses = sipStatuses,
                                                    defaultMethodKey = settings.defaultCallMethodKey,
                                                    vibrationEnabled = settings.vibrationEnabled,
                                                    onPlaceCall = vm::placeCall
                                                )

                                                MainTab.SETTINGS -> SettingsScreen(
                                                    settings = settings,
                                                    sipAccounts = sipAccounts,
                                                    networkStatus = networkStatus,
                                                    permissions = permissions,
                                                    isDefaultDialer = vm.isDefaultDialer(),
                                                    diagnostics = diagnostics,
                                                    diagnosticsBusy = diagnosticsBusy,
                                                    recordings = recordings,
                                                    playingRecordingId = playingRecordingId,
                                                    blockedNumbers = blockedNumbers,
                                                    initialSubPage = settingsInitialPage,
                                                    onOpenSipAccounts = { overlay = OverlayScreen.SIP_ACCOUNTS },
                                                    onOpenBalance = { overlay = OverlayScreen.BALANCE },
                                                    onRequestDefaultDialer = {
                                                        val intent = vm.buildDefaultDialerIntent()
                                                        if (intent != null) defaultDialerLauncher.launch(intent)
                                                        else vm.postMessage("Default Dialer role unavailable on this device")
                                                    },
                                                    onRequestPermissions = {
                                                        permissionLauncher.launch(PermissionHelper.coreCallingPermissions())
                                                    },
                                                    onRunDiagnostics = vm::runDiagnostics,
                                                    onUpdateTheme = vm::updateTheme,
                                                    onUpdateDefaultCallMethod = vm::updateDefaultCallMethod,
                                                    onUpdateBool = vm::updateBoolPref,
                                                    onUpdateString = vm::updateStringPref,
                                                    onTogglePlayRecording = vm::togglePlayRecording,
                                                    onDeleteRecording = vm::deleteRecording,
                                                    onBlockNumber = vm::blockNumber,
                                                    onUnblockNumber = vm::unblockNumber,
                                                    onExportEncryptedBackup = vm::exportEncryptedBackup
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                quickCallTarget?.let { (number, name) ->
                    CallingMethodPickerSheet(
                        targetNumber = name?.let { "$it ($number)" } ?: number,
                        simCards = simCards,
                        sipAccounts = sipAccounts,
                        sipStatuses = sipStatuses.mapValues { it.value.state },
                        sipErrors = sipStatuses.mapValues { it.value.lastError },
                        onSelect = { method ->
                            vm.placeCall(number, method, name)
                            quickCallTarget = null
                        },
                        onDismiss = { quickCallTarget = null }
                    )
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        pendingDialUri = extractDialNumber(intent)
    }

    private fun extractDialNumber(intent: Intent?): String? {
        val data = intent?.data ?: return null
        return when (data.scheme?.lowercase()) {
            "tel" -> PhoneNumberHelper.normalize(data.schemeSpecificPart.orEmpty()).takeIf { it.isNotBlank() }
            "sip" -> data.schemeSpecificPart?.takeIf { it.isNotBlank() }
            else -> null
        }
    }
}

@Composable
private fun BiometricLockGate(onUnlockRequested: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            Icons.Rounded.Fingerprint,
            contentDescription = "Biometric Lock",
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(72.dp)
        )
        Spacer(Modifier.height(16.dp))
        Text("IP CALL Locked", style = MaterialTheme.typography.headlineLarge)
        Spacer(Modifier.height(8.dp))
        Text(
            "Verify your identity to access your calling dashboard and encrypted SIP accounts.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(24.dp))
        Button(onClick = onUnlockRequested, modifier = Modifier.height(50.dp)) {
            Text("Unlock with Biometrics")
        }
    }
}
