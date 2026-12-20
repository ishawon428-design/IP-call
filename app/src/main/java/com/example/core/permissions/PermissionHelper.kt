package com.example.core.permissions

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.PowerManager
import androidx.core.content.ContextCompat

data class PermissionSnapshot(
    val phoneState: Boolean,
    val callPhone: Boolean,
    val phoneNumbers: Boolean,
    val contacts: Boolean,
    val writeContacts: Boolean,
    val callLog: Boolean,
    val microphone: Boolean,
    val notifications: Boolean,
    val bluetoothConnect: Boolean,
    val batteryOptimizationIgnored: Boolean
)

object PermissionHelper {

    fun snapshot(context: Context): PermissionSnapshot {
        val pm = context.getSystemService(Context.POWER_SERVICE) as PowerManager
        return PermissionSnapshot(
            phoneState = granted(context, Manifest.permission.READ_PHONE_STATE),
            callPhone = granted(context, Manifest.permission.CALL_PHONE),
            phoneNumbers = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                granted(context, Manifest.permission.READ_PHONE_NUMBERS)
            } else true,
            contacts = granted(context, Manifest.permission.READ_CONTACTS),
            writeContacts = granted(context, Manifest.permission.WRITE_CONTACTS),
            callLog = granted(context, Manifest.permission.READ_CALL_LOG),
            microphone = granted(context, Manifest.permission.RECORD_AUDIO),
            notifications = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                granted(context, Manifest.permission.POST_NOTIFICATIONS)
            } else true,
            bluetoothConnect = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                granted(context, Manifest.permission.BLUETOOTH_CONNECT)
            } else true,
            batteryOptimizationIgnored = pm.isIgnoringBatteryOptimizations(context.packageName)
        )
    }

    fun granted(context: Context, permission: String): Boolean {
        return ContextCompat.checkSelfPermission(context, permission) ==
            PackageManager.PERMISSION_GRANTED
    }

    fun coreCallingPermissions(): Array<String> {
        val list = mutableListOf(
            Manifest.permission.READ_PHONE_STATE,
            Manifest.permission.CALL_PHONE,
            Manifest.permission.RECORD_AUDIO,
            Manifest.permission.READ_CONTACTS
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            list.add(Manifest.permission.READ_PHONE_NUMBERS)
            list.add(Manifest.permission.ANSWER_PHONE_CALLS)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            list.add(Manifest.permission.BLUETOOTH_CONNECT)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            list.add(Manifest.permission.POST_NOTIFICATIONS)
        }
        return list.toTypedArray()
    }
}
