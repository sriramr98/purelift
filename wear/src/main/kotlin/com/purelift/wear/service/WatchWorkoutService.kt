package com.purelift.wear.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.os.IBinder
import android.os.VibrationEffect
import android.os.Vibrator
import androidx.core.app.NotificationCompat
import androidx.health.services.client.ExerciseUpdateCallback
import androidx.health.services.client.HealthServices
import androidx.health.services.client.data.Availability
import androidx.health.services.client.data.DataType
import androidx.health.services.client.data.ExerciseConfig
import androidx.health.services.client.data.ExerciseLapSummary
import androidx.health.services.client.data.ExerciseType
import androidx.health.services.client.data.ExerciseUpdate
import androidx.wear.ongoing.OngoingActivity
import androidx.wear.ongoing.Status
import com.purelift.wear.PureLiftWearApp
import com.purelift.wear.WearMainActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.guava.await
import kotlinx.coroutines.launch

class WatchWorkoutService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var activeWorkoutId: String = ""
    private var exerciseStarted = false
    private var accumulatedActiveKcal = 0.0

    private val exerciseClient by lazy { HealthServices.getClient(this).exerciseClient }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        ensureChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_START -> {
                activeWorkoutId = intent.getStringExtra(EXTRA_WORKOUT_ID).orEmpty()
                accumulatedActiveKcal = 0.0
                val title = intent.getStringExtra(EXTRA_TITLE) ?: "PureLift Workout"
                startForeground(NOTIF_ID, buildOngoingNotification(title))
                startExerciseTracking()
            }
            ACTION_STOP -> {
                stopExerciseTracking()
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
            }
        }
        return START_STICKY
    }

    private fun startExerciseTracking() {
        if (exerciseStarted) return
        scope.launch {
            runCatching {
                val callback = object : ExerciseUpdateCallback {
                    override fun onExerciseUpdateReceived(update: ExerciseUpdate) {
                        val metrics = update.latestMetrics
                        val hr = metrics.getData(DataType.HEART_RATE_BPM).lastOrNull()?.value?.toInt()
                        val deltaKcal = metrics.getData(DataType.CALORIES).sumOf { it.value }
                        if (deltaKcal > 0.0) accumulatedActiveKcal += deltaKcal
                        val totalKcal = metrics.getData(DataType.CALORIES_TOTAL)?.total
                        val activeKcal = accumulatedActiveKcal.takeIf { it > 0.0 } ?: totalKcal
                        (application as PureLiftWearApp).updateLiveMetrics(
                            workoutId = activeWorkoutId,
                            bpm = hr,
                            activeKcal = activeKcal,
                            totalKcal = totalKcal,
                        )
                    }

                    override fun onLapSummaryReceived(lapSummary: ExerciseLapSummary) = Unit
                    override fun onRegistered() = Unit
                    override fun onRegistrationFailed(throwable: Throwable) = Unit
                    override fun onAvailabilityChanged(dataType: DataType<*, *>, availability: Availability) = Unit
                }
                exerciseClient.setUpdateCallback(callback)
                val config = ExerciseConfig.builder(ExerciseType.STRENGTH_TRAINING)
                    .setDataTypes(setOf(DataType.HEART_RATE_BPM, DataType.CALORIES_TOTAL))
                    .setIsAutoPauseAndResumeEnabled(false)
                    .build()
                exerciseClient.startExerciseAsync(config).await()
                exerciseStarted = true
            }
        }
    }

    private fun stopExerciseTracking() {
        if (!exerciseStarted) return
        scope.launch {
            runCatching {
                exerciseClient.endExerciseAsync().await()
            }
            exerciseStarted = false
        }
    }

    private fun buildOngoingNotification(title: String): Notification {
        val launchIntent = PendingIntent.getActivity(
            this, 0, Intent(this, WearMainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val builder = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_media_play)
            .setContentTitle(title)
            .setContentText("Tracking HR & sets")
            .setOngoing(true)
            .setCategory(NotificationCompat.CATEGORY_WORKOUT)
            .setContentIntent(launchIntent)

        val status = Status.Builder().addTemplate(title).build()
        val ongoing = OngoingActivity.Builder(applicationContext, NOTIF_ID, builder)
            .setStaticIcon(android.R.drawable.ic_media_play)
            .setTouchIntent(launchIntent)
            .setStatus(status)
            .build()
        ongoing.apply(applicationContext)
        return builder.build()
    }

    private fun ensureChannel() {
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, "Active Workout", NotificationManager.IMPORTANCE_LOW),
        )
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }

    companion object {
        const val ACTION_START = "com.purelift.wear.WORKOUT_START"
        const val ACTION_STOP = "com.purelift.wear.WORKOUT_STOP"
        const val EXTRA_WORKOUT_ID = "workout_id"
        const val EXTRA_TITLE = "title"
        private const val CHANNEL_ID = "purelift_wear_workout"
        private const val NOTIF_ID = 5101

        fun buzz(context: android.content.Context, strong: Boolean = false) {
            runCatching {
                val v = context.getSystemService(Vibrator::class.java)
                val effect = if (strong) {
                    VibrationEffect.createWaveform(longArrayOf(0, 180, 90, 220), -1)
                } else {
                    VibrationEffect.createOneShot(90, VibrationEffect.DEFAULT_AMPLITUDE)
                }
                v?.vibrate(effect)
            }
        }
    }
}
