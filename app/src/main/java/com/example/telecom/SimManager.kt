package com.example.telecom

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.os.Build
import android.telecom.PhoneAccountHandle
import android.telecom.TelecomManager
import android.telephony.SubscriptionManager
import android.telephony.TelephonyManager
import com.example.core.common.SimCardInfo
import com.example.core.permissions.PermissionHelper
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Detects real active SIM cards (SIM 1 & SIM 2), carrier names, slot indices,
 * phone numbers (when Android grants permission), and matching Telecom PhoneAccountHandles.
 */
class SimManager(private val context: Context) {

    private val subscriptionManager =
        context.getSystemService(Context.TELEPHONY_SUBSCRIPTION_SERVICE) as? SubscriptionManager
    private val telecomManager =
        context.getSystemService(Context.TELECOM_SERVICE) as? TelecomManager
    private val telephonyManager =
        context.getSystemService(Context.TELEPHONY_SERVICE) as? TelephonyManager

    private val _simCards = MutableStateFlow<List<SimCardInfo>>(emptyList())
    val simCards: StateFlow<List<SimCardInfo>> = _simCards.asStateFlow()

    @SuppressLint("MissingPermission")
    fun refresh() {
        val result = mutableListOf<SimCardInfo>()
        val hasPhoneState = PermissionHelper.granted(context, Manifest.permission.READ_PHONE_STATE)
        val hasPhoneNumbers = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            PermissionHelper.granted(context, Manifest.permission.READ_PHONE_NUMBERS)
        } else hasPhoneState

        val accounts: List<PhoneAccountHandle> = if (hasPhoneState) {
            runCatching { telecomManager?.callCapablePhoneAccounts.orEmpty() }.getOrDefault(emptyList())
        } else emptyList()

        val subMgr = subscriptionManager
        if (hasPhoneState && subMgr != null) {
            val activeSubs = runCatching {
                subMgr.activeSubscriptionInfoList.orEmpty()
            }.getOrDefault(emptyList())

            for (sub in activeSubs.sortedBy { it.simSlotIndex }) {
                val number = if (hasPhoneNumbers) {
                    runCatching {
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            subMgr.getPhoneNumber(sub.subscriptionId).takeIf { it.isNotBlank() }
                        } else {
                            @Suppress("DEPRECATION")
                            sub.number?.takeIf { it.isNotBlank() }
                        }
                    }.getOrNull()
                } else null

                val matchingHandle = accounts.firstOrNull { handle ->
                    handle.id.contains(sub.subscriptionId.toString()) ||
                        (sub.iccId != null && sub.iccId.isNotBlank() && handle.id.contains(sub.iccId))
                } ?: accounts.getOrNull(sub.simSlotIndex)

                result.add(
                    SimCardInfo(
                        slotIndex = sub.simSlotIndex,
                        subscriptionId = sub.subscriptionId,
                        carrierName = sub.carrierName?.toString().orEmpty().ifBlank { "Carrier" },
                        displayName = sub.displayName?.toString().orEmpty()
                            .ifBlank { "SIM ${sub.simSlotIndex + 1}" },
                        phoneNumber = number,
                        countryIso = sub.countryIso?.uppercase().orEmpty(),
                        isRoaming = sub.dataRoaming == SubscriptionManager.DATA_ROAMING_ENABLE,
                        isAvailable = true,
                        phoneAccountHandleId = matchingHandle?.id
                    )
                )
            }
        } else if (telephonyManager != null && telephonyManager.simState == TelephonyManager.SIM_STATE_READY) {
            val carrier = telephonyManager.networkOperatorName.orEmpty().ifBlank { "Cellular" }
            result.add(
                SimCardInfo(
                    slotIndex = 0,
                    subscriptionId = -1,
                    carrierName = carrier,
                    displayName = "SIM 1",
                    phoneNumber = null,
                    countryIso = telephonyManager.networkCountryIso.orEmpty().uppercase(),
                    isRoaming = telephonyManager.isNetworkRoaming,
                    isAvailable = true,
                    phoneAccountHandleId = accounts.getOrNull(0)?.id
                )
            )
        }

        _simCards.value = result
    }

    @SuppressLint("MissingPermission")
    fun getPhoneAccountHandleForSlot(slotIndex: Int, subscriptionId: Int): PhoneAccountHandle? {
        if (!PermissionHelper.granted(context, Manifest.permission.READ_PHONE_STATE)) return null
        val accounts = runCatching { telecomManager?.callCapablePhoneAccounts.orEmpty() }
            .getOrDefault(emptyList())
        if (accounts.isEmpty()) return null
        return accounts.firstOrNull { subscriptionId > 0 && it.id.contains(subscriptionId.toString()) }
            ?: accounts.getOrNull(slotIndex)
    }

    @SuppressLint("MissingPermission")
    fun sendUssdRequest(
        subscriptionId: Int,
        ussdCode: String,
        onResponse: (Result<String>) -> Unit
    ) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) {
            onResponse(Result.failure(UnsupportedOperationException("USSD API requires Android 8.0+")))
            return
        }
        if (!PermissionHelper.granted(context, Manifest.permission.CALL_PHONE)) {
            onResponse(Result.failure(SecurityException("CALL_PHONE permission is required for USSD")))
            return
        }
        val tm = telephonyManager ?: run {
            onResponse(Result.failure(IllegalStateException("Telephony unavailable")))
            return
        }
        val scoped = if (subscriptionId > 0) tm.createForSubscriptionId(subscriptionId) else tm
        scoped.sendUssdRequest(
            ussdCode,
            object : TelephonyManager.UssdResponseCallback() {
                override fun onReceiveUssdResponse(
                    telephonyManager: TelephonyManager?,
                    request: String?,
                    response: CharSequence?
                ) {
                    onResponse(Result.success(response?.toString().orEmpty()))
                }

                override fun onReceiveUssdResponseFailed(
                    telephonyManager: TelephonyManager?,
                    request: String?,
                    failureCode: Int
                ) {
                    onResponse(Result.failure(IllegalStateException("Carrier USSD failed (code $failureCode)")))
                }
            },
            null
        )
    }
}
