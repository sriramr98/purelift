package com.purelift.app.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.media.RingtoneManager
import android.os.Build
import android.os.IBinder
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.core.app.NotificationCompat
import com.purelift.app.MainActivity
import com.purelift.app.PureLiftApplication
import com.purelift.core.domain.UnitConverter
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

class RestTimerForegroundService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var timerJob: Job? = null
    private lateinit var nm: NotificationManager

    override fun onCreate() {
        super.onCreate()
        nm = getSystemService(NotificationManager::class.java)
        ensureChannels()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val controller = (application as PureLiftApplication).container.restTimer
        when (intent?.action) {
            ACTION_START -> {
                val endMs = intent.getLongExtra(EXTRA_END_EPOCH_MS, System.currentTimeMillis() + 60_000L)
                val total = intent.getIntExtra(EXTRA_TOTAL_SECONDS, 60)
                val label = intent.getStringExtra(EXTRA_LABEL) ?: "Rest"
                startForeground(NOTIF_ID, buildNotification(label, ((endMs - System.currentTimeMillis()) / 1000L).toInt().coerceAtLeast(0), total))
                runCountdown(endMs, total, label)
            }
            ACTION_MINUS_15 -> controller.adjust(-15)
            ACTION_PLUS_15 -> controller.adjust(15)
            ACTION_SKIP -> controller.skip()
            ACTION_STOP -> {
                timerJob?.cancel()
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
            }
        }
        return START_NOT_STICKY
    }

    private fun runCountdown(endMs: Long, total: Int, label: String) {
        timerJob?.cancel()
        timerJob = scope.launch {
            while (true) {
                val rem = ((endMs - System.currentTimeMillis()) + 999L) / 1000L
                if (rem <= 0) {
                    notifyDone(label)
                    stopForeground(STOP_FOREGROUND_REMOVE)
                    stopSelf()
                    break
                }
                nm.notify(NOTIF_ID, buildNotification(label, rem.toInt(), total))
                delay(500L)
            }
        }
    }

    private fun buildNotification(label: String, remainingSeconds: Int, totalSeconds: Int): Notification {
        val openIntent = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        fun actionIntent(action: String, code: Int) = PendingIntent.getService(
            this, code,
            Intent(this, RestTimerForegroundService::class.java).apply { this.action = action },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        return NotificationCompat.Builder(this, CHANNEL_ONGOING)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle("$label Timer")
            .setContentText("${UnitConverter.formatDuration(remainingSeconds)} remaining")
            .setProgress(totalSeconds.coerceAtLeast(1), remainingSeconds.coerceIn(0, totalSeconds.coerceAtLeast(1)), false)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(openIntent)
            .addAction(0, "-15s", actionIntent(ACTION_MINUS_15, 1))
            .addAction(0, "+15s", actionIntent(ACTION_PLUS_15, 2))
            .addAction(0, "Skip", actionIntent(ACTION_SKIP, 3))
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .build()
    }

    private fun notifyDone(label: String) {
        val doneNotif = NotificationCompat.Builder(this, CHANNEL_DONE)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setContentTitle("$label Complete")
            .setContentText("Time for your next set!")
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setSound(RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION))
            .build()
        nm.notify(NOTIF_DONE_ID, doneNotif)

        runCatching {
            val effect = VibrationEffect.createWaveform(longArrayOf(0, 220, 120, 220), -1)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                getSystemService(VibratorManager::class.java)?.defaultVibrator?.vibrate(effect)
            } else {
                @Suppress("DEPRECATION")
                getSystemService(Vibrator::class.java)?.vibrate(effect)
            }
        }
    }

    private fun ensureChannels() {
        val ongoing = NotificationChannel(CHANNEL_ONGOING, "Active Rest Timer", NotificationManager.IMPORTANCE_LOW).apply {
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
        }
        val done = NotificationChannel(CHANNEL_DONE, "Rest Timer Complete", NotificationManager.IMPORTANCE_HIGH)
        nm.createNotificationChannel(ongoing)
        nm.createNotificationChannel(done)
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        const val ACTION_START = "com.purelift.REST_START"
        const val ACTION_MINUS_15 = "com.purelift.REST_MINUS_15"
        const val ACTION_PLUS_15 = "com.purelift.REST_PLUS_15"
        const val ACTION_SKIP = "com.purelift.REST_SKIP"
        const val ACTION_STOP = "com.purelift.REST_STOP"
        const val EXTRA_END_EPOCH_MS = "end_epoch_ms"
        const val EXTRA_TOTAL_SECONDS = "total_seconds"
        const val EXTRA_LABEL = "label"
        private const val CHANNEL_ONGOING = "rest_timer_ongoing"
        private const val CHANNEL_DONE = "rest_timer_done"
        private const val NOTIF_ID = 4101
        private const val NOTIF_DONE_ID = 4102
    }
}
