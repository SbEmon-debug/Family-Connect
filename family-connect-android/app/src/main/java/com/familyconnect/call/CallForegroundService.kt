package com.familyconnect.call

import android.app.*
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.familyconnect.R

/**
 * Keeps the process alive during an active call/screen-share and shows a
 * persistent notification — the user always knows a call or screen share is live.
 */
class CallForegroundService : Service() {

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val isScreenShare = intent?.getBooleanExtra(EXTRA_IS_SCREEN_SHARE, false) ?: false
        startForeground(NOTIFICATION_ID, buildNotification(isScreenShare))
        return START_STICKY
    }

    private fun buildNotification(isScreenShare: Boolean): Notification {
        val channelId = "call_channel"
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(channelId, "Calls", NotificationManager.IMPORTANCE_HIGH)
            (getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager)
                .createNotificationChannel(channel)
        }
        val text = if (isScreenShare) "You are sharing your screen" else "Call in progress"
        return NotificationCompat.Builder(this, channelId)
            .setContentTitle("Family Connect")
            .setContentText(text)
            .setSmallIcon(R.drawable.ic_call_notification)
            .setOngoing(true)
            .build()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        const val NOTIFICATION_ID = 77
        const val EXTRA_IS_SCREEN_SHARE = "is_screen_share"

        fun start(context: Context, isScreenShare: Boolean = false) {
            val intent = Intent(context, CallForegroundService::class.java)
                .putExtra(EXTRA_IS_SCREEN_SHARE, isScreenShare)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, CallForegroundService::class.java))
        }
    }
}
