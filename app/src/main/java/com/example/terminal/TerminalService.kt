package com.example.terminal

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.example.MainActivity
import com.example.R

class TerminalService : Service() {

    companion object {
        private const val CHANNEL_ID = "terminal_service_channel"
        private const val NOTIFICATION_ID = 1337
    }

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val count = SessionManager.sessions.value.size
        
        val sharedPrefs = getSharedPreferences("terminal_prefs", Context.MODE_PRIVATE)
        val persistentNotificationEnabled = sharedPrefs.getBoolean("persistent_notification_enabled", true)
        val backgroundSessionsEnabled = sharedPrefs.getBoolean("background_sessions_enabled", true)

        if (backgroundSessionsEnabled && count > 0 && persistentNotificationEnabled) {
            val notification = buildNotification(count)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                    android.content.pm.ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
                } else {
                    0
                }
                startForeground(NOTIFICATION_ID, notification, type)
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
        } else {
            stopForeground(true)
            stopSelf()
        }

        return START_STICKY
    }

    private fun buildNotification(sessionCount: Int): Notification {
        val returnIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        
        val pendingIntentFlags = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        } else {
            PendingIntent.FLAG_UPDATE_CURRENT
        }
        
        val pendingIntent = PendingIntent.getActivity(this, 0, returnIntent, pendingIntentFlags)

        val sessionText = if (sessionCount == 1) {
            "🟢 1 Session Active"
        } else {
            "🟢 $sessionCount Sessions Active"
        }

        val subText = "TX Terminal running in background. Tap to return."

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("TX Terminal")
            .setContentText(sessionText)
            .setSubText(subText)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentIntent(pendingIntent)
            .setOngoing(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setShowWhen(false)
            .setLocalOnly(true)
            .build()
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "TX Terminal Background Service",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Keeps active terminal sessions alive in the background"
                setShowBadge(false)
            }
            val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            manager.createNotificationChannel(channel)
        }
    }

    override fun onBind(intent: Intent?): IBinder? {
        return null
    }
}
