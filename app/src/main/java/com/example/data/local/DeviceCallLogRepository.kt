package com.example.data.local

import android.Manifest
import android.content.Context
import android.provider.CallLog
import com.example.core.common.CallDirection
import com.example.core.common.CallRecordOrigin
import com.example.core.common.CallSourceType
import com.example.core.database.CallRecordEntity
import com.example.core.permissions.PermissionHelper
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Reads system cellular call-log records when READ_CALL_LOG is granted and clearly
 * labels them SYSTEM_LOG to distinguish them from IP CALL app-owned records.
 */
class DeviceCallLogRepository(private val context: Context) {

    suspend fun readSystemCallLog(limit: Int = 150): List<CallRecordEntity> = withContext(Dispatchers.IO) {
        if (!PermissionHelper.granted(context, Manifest.permission.READ_CALL_LOG)) {
            return@withContext emptyList()
        }
        val items = mutableListOf<CallRecordEntity>()
        val projection = arrayOf(
            CallLog.Calls._ID,
            CallLog.Calls.CACHED_NAME,
            CallLog.Calls.NUMBER,
            CallLog.Calls.TYPE,
            CallLog.Calls.DATE,
            CallLog.Calls.DURATION,
            CallLog.Calls.PHONE_ACCOUNT_ID
        )
        runCatching {
            context.contentResolver.query(
                CallLog.Calls.CONTENT_URI,
                projection,
                null,
                null,
                "${CallLog.Calls.DATE} DESC"
            )?.use { cursor ->
                val nameIdx = cursor.getColumnIndexOrThrow(CallLog.Calls.CACHED_NAME)
                val numIdx = cursor.getColumnIndexOrThrow(CallLog.Calls.NUMBER)
                val typeIdx = cursor.getColumnIndexOrThrow(CallLog.Calls.TYPE)
                val dateIdx = cursor.getColumnIndexOrThrow(CallLog.Calls.DATE)
                val durIdx = cursor.getColumnIndexOrThrow(CallLog.Calls.DURATION)
                val acctIdx = cursor.getColumnIndexOrThrow(CallLog.Calls.PHONE_ACCOUNT_ID)

                var count = 0
                while (cursor.moveToNext() && count < limit) {
                    val number = cursor.getString(numIdx).orEmpty()
                    val name = cursor.getString(nameIdx)?.takeIf { it.isNotBlank() } ?: number.ifBlank { "Unknown" }
                    val direction = when (cursor.getInt(typeIdx)) {
                        CallLog.Calls.INCOMING_TYPE -> CallDirection.INCOMING
                        CallLog.Calls.OUTGOING_TYPE -> CallDirection.OUTGOING
                        CallLog.Calls.MISSED_TYPE -> CallDirection.MISSED
                        CallLog.Calls.REJECTED_TYPE, CallLog.Calls.BLOCKED_TYPE -> CallDirection.REJECTED
                        else -> CallDirection.INCOMING
                    }
                    val accountId = cursor.getString(acctIdx).orEmpty()
                    val isSim2 = accountId.endsWith(":1") || accountId.contains("SIM2", true)
                    val sourceType = if (isSim2) CallSourceType.SIM_2 else CallSourceType.SIM_1
                    val sourceLabel = if (isSim2) "SIM 2" else "SIM 1"
                    items.add(
                        CallRecordEntity(
                            id = -1000L - count, // synthetic negative ID so it never collides with Room IDs
                            origin = CallRecordOrigin.SYSTEM_LOG.name,
                            displayName = name,
                            number = number,
                            direction = direction.name,
                            sourceType = sourceType.name,
                            sourceLabel = sourceLabel,
                            timestamp = cursor.getLong(dateIdx),
                            durationSec = cursor.getLong(durIdx),
                            result = direction.name.lowercase().replaceFirstChar { it.uppercase() }
                        )
                    )
                    count++
                }
            }
        }
        items
    }

    fun exportAppRecordsToCsv(records: List<CallRecordEntity>): String {
        val sb = StringBuilder()
        sb.appendLine("Origin,Name,Number,Direction,Source,Timestamp,DurationSec,Result,Codec,Charge,Currency")
        for (r in records) {
            fun esc(v: String) = "\"" + v.replace("\"", "\"\"") + "\""
            sb.appendLine(
                listOf(
                    esc(r.origin),
                    esc(r.displayName),
                    esc(r.number),
                    esc(r.direction),
                    esc(r.sourceLabel),
                    r.timestamp.toString(),
                    r.durationSec.toString(),
                    esc(r.result),
                    esc(r.negotiatedCodec.orEmpty()),
                    r.callCharge?.toString().orEmpty(),
                    esc(r.currency.orEmpty())
                ).joinToString(",")
            )
        }
        return sb.toString()
    }
}
