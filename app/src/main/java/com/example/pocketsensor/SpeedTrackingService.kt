package com.example.pocketsensor

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Color
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat

class SpeedTrackingService : Service() {

    companion object {
        const val CHANNEL_ID = "tools_speed_gps_channel"
        const val NOTIFICATION_ID = 7001
        const val ACTION_START = "com.example.pocketsensor.SPEED_START"
        const val ACTION_UPDATE = "com.example.pocketsensor.SPEED_UPDATE"
        const val ACTION_STOP = "com.example.pocketsensor.SPEED_STOP"
        const val ACTION_BROADCAST_STOP = "com.example.pocketsensor.SPEED_BROADCAST_STOP"
        const val EXTRA_TEXT = "extra_text"

        fun startOrUpdate(context: Context, statusText: String = "") {
            val intent = Intent(context, SpeedTrackingService::class.java).apply {
                action = ACTION_START
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun updateText(context: Context, statusText: String = "") {
            // Minimal notification mode: title stays fixed (LangManager.tr("Đang đo tốc độ")), no per-second redraw needed.
        }

        fun stop(context: Context) {
            val intent = Intent(context, SpeedTrackingService::class.java)
            try {
                context.stopService(intent)
            } catch (_: Exception) {
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        LangManager.init(this)
        ensureChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            sendBroadcast(Intent(ACTION_BROADCAST_STOP).setPackage(packageName))
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return START_NOT_STICKY
        }

        val notification = buildNotification()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
        return START_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun ensureChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            if (nm.getNotificationChannel(CHANNEL_ID) == null) {
                val channel = NotificationChannel(
                    CHANNEL_ID,
                    LangManager.tr("Đo tốc độ GPS"),
                    NotificationManager.IMPORTANCE_LOW
                ).apply {
                    description = LangManager.tr("Thông báo tối giản khi đo tốc độ nền")
                    setShowBadge(false)
                }
                nm.createNotificationChannel(channel)
            }
        }
    }

    private fun buildNotification(): Notification {
        val openAppIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val openPending = PendingIntent.getActivity(
            this,
            0,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val stopIntent = Intent(this, SpeedTrackingService::class.java).apply {
            action = ACTION_STOP
        }
        val stopPending = PendingIntent.getService(
            this,
            1,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_speed)
            .setColor(Color.parseColor("#10B981"))
            .setContentTitle(LangManager.tr("Đang đo tốc độ"))
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setContentIntent(openPending)
            .addAction(0, LangManager.tr("Dừng"), stopPending)
            .build()
    }
}
