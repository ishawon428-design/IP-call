package com.example.sip.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.example.IpCallApplication
import com.example.MainActivity
import com.example.R
import com.example.core.common.ActiveCallPhase
import com.example.core.common.SipRegistrationState
import com.example.feature.incall.InCallActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

/**
 * Foreground service maintaining SIP registrations, active VoIP call notification,
 * incoming call full-screen notifications with Answer/Reject actions, and missed call alerts.
 */
class SipForegroundService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    override fun onCreate() {
        super.onCreate()
        createChannels(this)
        startForegroundSafe(buildStatusNotification("Initializing SIP engine...", 0, 0))

        val app = application as IpCallApplication
        scope.launch {
            combine(
                app.sipEngine.accountStatuses,
                app.sipEngine.activeCall,
                app.preferences.settingsFlow
            ) { statuses, call, prefs ->
                Triple(statuses, call, prefs.showSipRegNotification)
            }.collect { (statuses, call, showReg) ->
                val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
                if (call != null && call.phase == ActiveCallPhase.INCOMING_RINGING) {
                    nm.notify(NOTIF_ID_INCOMING, buildIncomingCallNotification(call.remoteName, call.sourceLabel))
                    val inCallIntent = Intent(this@SipForegroundService, InCallActivity::class.java).apply {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                    }
                    runCatching { startActivity(inCallIntent) }
                } else {
                    nm.cancel(NOTIF_ID_INCOMING)
                }

                if (call != null && call.phase != ActiveCallPhase.INCOMING_RINGING) {
                    startForegroundSafe(buildActiveCallNotification(call.remoteName, call.sourceLabel))
                } else if (showReg) {
                    val regCount = statuses.values.count { it.state == SipRegistrationState.REGISTERED }
                    val connCount = statuses.values.count { it.state == SipRegistrationState.CONNECTING }
                    val summary = when {
                        statuses.isEmpty() -> "No SIP accounts active"
                        regCount > 0 -> "$regCount SIP account(s) registered"
                        connCount > 0 -> "Connecting to SIP server..."
                        else -> "SIP disconnected"
                    }
                    startForegroundSafe(buildStatusNotification(summary, regCount, statuses.size))
                } else {
                    startForegroundSafe(buildStatusNotification("IP CALL ready", 0, 0))
                }
            }
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        return START_STICKY
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun startForegroundSafe(notification: Notification) {
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(
                    NOTIF_ID_SERVICE,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_PHONE_CALL
                )
            } else {
                startForeground(NOTIF_ID_SERVICE, notification)
            }
        }
    }

    private fun buildStatusNotification(text: String, regCount: Int, total: Int): Notification {
        val openIntent = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val title = if (total > 0 && regCount > 0) "IP CALL • Online" else "IP CALL"
        return NotificationCompat.Builder(this, CHANNEL_SIP_STATUS)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(text)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(openIntent)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
    }

    private fun buildActiveCallNotification(remoteName: String, sourceLabel: String): Notification {
        val openIntent = PendingIntent.getActivity(
            this, 1, Intent(this, InCallActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val hangupIntent = PendingIntent.getBroadcast(
            this, 2,
            Intent(this, CallActionReceiver::class.java).setAction(ACTION_HANGUP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(this, CHANNEL_ACTIVE_CALLS)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(remoteName)
            .setContentText("Active call • $sourceLabel")
            .setOngoing(true)
            .setCategory(NotificationCompat.CATEGORY_CALL)
            .setContentIntent(openIntent)
            .addAction(0, getString(R.string.action_hangup), hangupIntent)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .build()
    }

    private fun buildIncomingCallNotification(remoteName: String, sourceLabel: String): Notification {
        val fullScreenIntent = PendingIntent.getActivity(
            this, 3, Intent(this, InCallActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val answerIntent = PendingIntent.getBroadcast(
            this, 4,
            Intent(this, CallActionReceiver::class.java).setAction(ACTION_ANSWER),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val rejectIntent = PendingIntent.getBroadcast(
            this, 5,
            Intent(this, CallActionReceiver::class.java).setAction(ACTION_REJECT),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(this, CHANNEL_INCOMING_CALLS)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("Incoming SIP Call")
            .setContentText("$remoteName • $sourceLabel")
            .setCategory(NotificationCompat.CATEGORY_CALL)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setFullScreenIntent(fullScreenIntent, true)
            .setOngoing(true)
            .addAction(0, getString(R.string.action_answer), answerIntent)
            .addAction(0, getString(R.string.action_reject), rejectIntent)
            .build()
    }

    companion object {
        const val CHANNEL_INCOMING_CALLS = "ipcall_incoming"
        const val CHANNEL_ACTIVE_CALLS = "ipcall_active"
        const val CHANNEL_SIP_STATUS = "ipcall_sip_status"
        const val CHANNEL_MISSED_CALLS = "ipcall_missed"

        const val NOTIF_ID_SERVICE = 1001
        const val NOTIF_ID_INCOMING = 1002

        const val ACTION_ANSWER = "com.ipcall.dialer.ACTION_ANSWER"
        const val ACTION_REJECT = "com.ipcall.dialer.ACTION_REJECT"
        const val ACTION_HANGUP = "com.ipcall.dialer.ACTION_HANGUP"

        fun createChannels(context: Context) {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.createNotificationChannels(
                listOf(
                    NotificationChannel(
                        CHANNEL_INCOMING_CALLS,
                        context.getString(R.string.channel_incoming_calls),
                        NotificationManager.IMPORTANCE_HIGH
                    ).apply { lockscreenVisibility = Notification.VISIBILITY_PUBLIC },
                    NotificationChannel(
                        CHANNEL_ACTIVE_CALLS,
                        context.getString(R.string.channel_active_calls),
                        NotificationManager.IMPORTANCE_LOW
                    ),
                    NotificationChannel(
                        CHANNEL_SIP_STATUS,
                        context.getString(R.string.channel_sip_status),
                        NotificationManager.IMPORTANCE_MIN
                    ),
                    NotificationChannel(
                        CHANNEL_MISSED_CALLS,
                        context.getString(R.string.channel_missed_calls),
                        NotificationManager.IMPORTANCE_DEFAULT
                    )
                )
            )
        }

        fun postMissedCallNotification(context: Context, caller: String, sourceLabel: String) {
            createChannels(context)
            val openIntent = PendingIntent.getActivity(
                context, 10, Intent(context, MainActivity::class.java),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            val notif = NotificationCompat.Builder(context, CHANNEL_MISSED_CALLS)
                .setSmallIcon(R.mipmap.ic_launcher)
                .setContentTitle("Missed call")
                .setContentText("$caller • $sourceLabel")
                .setAutoCancel(true)
                .setContentIntent(openIntent)
                .build()
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.notify((System.currentTimeMillis() and 0xFFFF).toInt(), notif)
        }

        fun start(context: Context) {
            val intent = Intent(context, SipForegroundService::class.java)
            runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    context.startForegroundService(intent)
                } else {
                    context.startService(intent)
                }
            }
        }
    }
}

class CallActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext as? IpCallApplication ?: return
        when (intent.action) {
            SipForegroundService.ACTION_ANSWER -> app.sipEngine.answerIncomingCall()
            SipForegroundService.ACTION_REJECT -> app.sipEngine.rejectIncomingCall()
            SipForegroundService.ACTION_HANGUP -> app.sipEngine.hangUp()
        }
    }
}

class BootCompletedReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED) {
            SipForegroundService.start(context)
        }
    }
}
