package com.example.service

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
import com.example.MainActivity
import com.example.R
import com.example.SadoApplication
import com.example.util.CrashReporter
import com.example.util.PermissionHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

/**
 * Displays the persistent service notification with a Stop action while the
 * floating microphone bubble service is running.
 *
 * Strictly complies with Android 14+ foregroundServiceType="microphone" rules:
 * never calls startForeground without RECORD_AUDIO permission granted.
 */
class BubbleForegroundService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        ensureChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            val app = application as? SadoApplication
            if (app != null) {
                scope.launch {
                    app.container.dictationSessionManager.stopAndFinalize()
                    app.container.preferencesManager.setBubbleEnabled(false)
                }
            }
            runCatching { stopForeground(STOP_FOREGROUND_REMOVE) }
            stopSelf()
            return START_NOT_STICKY
        }

        val isRecording = intent?.getBooleanExtra(EXTRA_RECORDING, false) ?: false
        val notification = buildNotification(isRecording)

        if (!PermissionHelper.hasRecordAudio(this)) {
            // Android 14+ forbids starting a microphone FGS without RECORD_AUDIO granted.
            val nm = getSystemService(NotificationManager::class.java)
            runCatching { nm?.notify(NOTIFICATION_ID, notification) }
            stopSelf()
            return START_NOT_STICKY
        }

        try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(
                    NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE,
                )
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
        } catch (t: Throwable) {
            CrashReporter.appendError(
                context = this,
                source = "BubbleForegroundService.startForeground",
                message = "Foreground service start failed: ${t.message}",
                throwable = t,
            )
            val nm = getSystemService(NotificationManager::class.java)
            runCatching { nm?.notify(NOTIFICATION_ID, notification) }
            stopSelf()
            return START_NOT_STICKY
        }

        return START_STICKY
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    private fun ensureChannel() {
        val nm = getSystemService(NotificationManager::class.java) ?: return
        val existing = nm.getNotificationChannel(CHANNEL_ID)
        if (existing == null) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.notification_channel_name),
                NotificationManager.IMPORTANCE_LOW,
            ).apply {
                description = getString(R.string.notification_channel_desc)
                setShowBadge(false)
            }
            nm.createNotificationChannel(channel)
        }
    }

    private fun buildNotification(isRecording: Boolean): Notification {
        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val openPending = PendingIntent.getActivity(
            this,
            0,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val stopIntent = Intent(this, BubbleForegroundService::class.java).apply {
            action = ACTION_STOP
        }
        val stopPending = PendingIntent.getService(
            this,
            1,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val bodyText = if (isRecording) {
            getString(R.string.notification_recording_text)
        } else {
            getString(R.string.notification_text)
        }

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setContentTitle(getString(R.string.notification_title))
            .setContentText(bodyText)
            .setOngoing(true)
            .setSilent(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setContentIntent(openPending)
            .addAction(
                android.R.drawable.ic_media_pause,
                getString(R.string.notification_action_stop),
                stopPending,
            )
            .build()
    }

    companion object {
        const val CHANNEL_ID = "sado_service_channel"
        const val NOTIFICATION_ID = 4102
        const val ACTION_STOP = "com.example.action.STOP_BUBBLE_SERVICE"
        const val EXTRA_RECORDING = "extra_recording"

        fun start(context: Context, isRecording: Boolean = false) {
            if (!PermissionHelper.hasRecordAudio(context)) return
            val intent = Intent(context, BubbleForegroundService::class.java).apply {
                putExtra(EXTRA_RECORDING, isRecording)
            }
            runCatching {
                context.startForegroundService(intent)
            }.onFailure { err ->
                CrashReporter.appendError(
                    context = context,
                    source = "BubbleForegroundService.start",
                    message = "startForegroundService rejected by OS",
                    throwable = err,
                )
            }
        }

        fun stop(context: Context) {
            val intent = Intent(context, BubbleForegroundService::class.java)
            runCatching { context.stopService(intent) }
        }
    }
}
