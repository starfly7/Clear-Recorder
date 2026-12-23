package io.github.starfly7.clearrecorder.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import io.github.starfly7.clearrecorder.MainActivity
import io.github.starfly7.clearrecorder.R
import io.github.starfly7.clearrecorder.audio.RecorderEngine
import io.github.starfly7.clearrecorder.audio.RecorderStatus

/**
 * Foreground service that keeps a recording alive while the app is in the
 * background. It does not record by itself: [RecorderEngine] does the work,
 * this service only holds the foreground notification and takes the
 * Record / Stop commands used by the home-screen widget.
 */
class RecorderService : Service() {

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> {
                if (!RecorderEngine.hasPermission(this)) {
                    // Without the microphone permission a microphone foreground
                    // service cannot run. Open the app so it can ask instead.
                    val open = Intent(this, MainActivity::class.java).apply {
                        addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                        putExtra(MainActivity.EXTRA_REQUEST_PERMISSION, true)
                    }
                    startActivity(open)
                    stopSelf()
                    return START_NOT_STICKY
                }
                RecorderEngine.start(this)
                if (RecorderEngine.state.value.status != RecorderStatus.READY) {
                    startForegroundCompat(buildNotification())
                } else {
                    stopSelf()
                }
            }
            ACTION_PROMOTE -> {
                // Recording was started from the UI; just hold the notification.
                if (RecorderEngine.state.value.status != RecorderStatus.READY) {
                    startForegroundCompat(buildNotification())
                } else {
                    stopSelf()
                }
            }
            ACTION_STOP -> {
                RecorderEngine.stop(this)
                stopForegroundCompat()
                stopSelf()
            }
        }
        return START_NOT_STICKY
    }

    private fun startForegroundCompat(notification: Notification) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ServiceCompat.startForeground(
                this,
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun stopForegroundCompat() {
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
    }

    private fun buildNotification(): Notification {
        ensureChannel()
        val openIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val stopIntent = PendingIntent.getService(
            this,
            1,
            Intent(this, RecorderService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setContentTitle(getString(R.string.notification_recording_title))
            .setContentText(RecorderEngine.state.value.formatLabel)
            .setContentIntent(openIntent)
            .setOngoing(true)
            .addAction(0, getString(R.string.notification_stop), stopIntent)
            .build()
    }

    private fun ensureChannel() {
        val manager = getSystemService(NotificationManager::class.java)
        if (manager.getNotificationChannel(CHANNEL_ID) == null) {
            manager.createNotificationChannel(
                NotificationChannel(
                    CHANNEL_ID,
                    getString(R.string.notification_channel_recording),
                    NotificationManager.IMPORTANCE_LOW
                )
            )
        }
    }

    companion object {
        const val ACTION_START = "io.github.starfly7.clearrecorder.action.START"
        const val ACTION_PROMOTE = "io.github.starfly7.clearrecorder.action.PROMOTE"
        const val ACTION_STOP = "io.github.starfly7.clearrecorder.action.STOP"

        private const val CHANNEL_ID = "recording"
        private const val NOTIFICATION_ID = 1001

        /** Starts the service so it can hold the foreground notification. */
        fun promote(context: Context) {
            val intent = Intent(context, RecorderService::class.java)
                .setAction(ACTION_PROMOTE)
            ContextCompatStart(context, intent)
        }

        fun stop(context: Context) {
            val intent = Intent(context, RecorderService::class.java)
                .setAction(ACTION_STOP)
            context.startService(intent)
        }

        private fun ContextCompatStart(context: Context, intent: Intent) {
            androidx.core.content.ContextCompat.startForegroundService(context, intent)
        }
    }
}
