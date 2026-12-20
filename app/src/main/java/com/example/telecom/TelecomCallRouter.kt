package com.example.telecom

import android.Manifest
import android.annotation.SuppressLint
import android.app.role.RoleManager
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.telecom.TelecomManager
import com.example.core.common.PhoneNumberHelper
import com.example.core.permissions.PermissionHelper
import com.example.core.security.SecureLogger

/**
 * Places real SIM cellular calls through Android Telecom / Telephony frameworks.
 * Always routes emergency numbers through Android's native emergency dialer.
 */
class TelecomCallRouter(
    private val context: Context,
    private val simManager: SimManager
) {
    private val telecomManager =
        context.getSystemService(Context.TELECOM_SERVICE) as? TelecomManager

    fun isDefaultDialer(): Boolean {
        return telecomManager?.defaultDialerPackage == context.packageName
    }

    fun buildRequestDefaultDialerIntent(): Intent? {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val roleManager = context.getSystemService(Context.ROLE_SERVICE) as? RoleManager
            if (roleManager != null && roleManager.isRoleAvailable(RoleManager.ROLE_DIALER)) {
                roleManager.createRequestRoleIntent(RoleManager.ROLE_DIALER)
            } else null
        } else {
            @Suppress("DEPRECATION")
            Intent(TelecomManager.ACTION_CHANGE_DEFAULT_DIALER).apply {
                putExtra(TelecomManager.EXTRA_CHANGE_DEFAULT_DIALER_PACKAGE_NAME, context.packageName)
            }
        }
    }

    @SuppressLint("MissingPermission")
    fun placeSimCall(
        rawNumber: String,
        slotIndex: Int,
        subscriptionId: Int
    ): Result<String> {
        val number = PhoneNumberHelper.normalize(rawNumber)
        if (number.isBlank()) {
            return Result.failure(IllegalArgumentException("Enter a valid phone number"))
        }

        // Emergency numbers must always route through Android's native telephony dialer
        if (PhoneNumberHelper.isEmergencyNumber(number)) {
            val emergencyIntent = Intent(Intent.ACTION_DIAL, Uri.fromParts("tel", number, null)).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            return runCatching {
                context.startActivity(emergencyIntent)
                "Emergency call routed to Android native telephony"
            }
        }

        val hasCallPermission = PermissionHelper.granted(context, Manifest.permission.CALL_PHONE)
        val uri = Uri.fromParts("tel", number, null)

        val tm = telecomManager
        if (hasCallPermission && tm != null) {
            val handle = simManager.getPhoneAccountHandleForSlot(slotIndex, subscriptionId)
            val extras = Bundle().apply {
                if (handle != null) {
                    putParcelable(TelecomManager.EXTRA_PHONE_ACCOUNT_HANDLE, handle)
                }
            }
            return runCatching {
                tm.placeCall(uri, extras)
                SecureLogger.i("TelecomCallRouter", "Placed real SIM ${slotIndex + 1} call via TelecomManager")
                "Calling via SIM ${slotIndex + 1}"
            }.recoverCatching {
                val fallback = Intent(Intent.ACTION_CALL, uri).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                    if (handle != null) {
                        putExtra(TelecomManager.EXTRA_PHONE_ACCOUNT_HANDLE, handle)
                    }
                }
                context.startActivity(fallback)
                "Calling via SIM ${slotIndex + 1}"
            }
        }

        // Graceful fallback to system dialer when CALL_PHONE isn't granted
        return runCatching {
            val dialIntent = Intent(Intent.ACTION_DIAL, uri).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            context.startActivity(dialIntent)
            "Opened system dialer (grant CALL_PHONE for direct SIM calling)"
        }
    }
}
