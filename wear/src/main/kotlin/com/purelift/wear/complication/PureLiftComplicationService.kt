package com.purelift.wear.complication

import android.app.PendingIntent
import android.content.Intent
import androidx.wear.watchface.complications.data.ComplicationData
import androidx.wear.watchface.complications.data.ComplicationType
import androidx.wear.watchface.complications.data.PlainComplicationText
import androidx.wear.watchface.complications.data.RangedValueComplicationData
import androidx.wear.watchface.complications.data.ShortTextComplicationData
import androidx.wear.watchface.complications.datasource.ComplicationRequest
import androidx.wear.watchface.complications.datasource.SuspendingComplicationDataSourceService
import com.purelift.wear.PureLiftWearApp
import com.purelift.wear.WearMainActivity

class PureLiftComplicationService : SuspendingComplicationDataSourceService() {

    override fun getPreviewData(type: ComplicationType): ComplicationData? {
        return when (type) {
            ComplicationType.SHORT_TEXT -> ShortTextComplicationData.Builder(
                text = PlainComplicationText.Builder("3/4").build(),
                contentDescription = PlainComplicationText.Builder("PureLift weekly workouts").build(),
            ).setTitle(PlainComplicationText.Builder("Lift").build()).build()
            ComplicationType.RANGED_VALUE -> RangedValueComplicationData.Builder(
                value = 3f, min = 0f, max = 4f,
                contentDescription = PlainComplicationText.Builder("PureLift weekly goal").build(),
            ).setText(PlainComplicationText.Builder("3/4").build()).build()
            else -> null
        }
    }

    override suspend fun onComplicationRequest(request: ComplicationRequest): ComplicationData? {
        val summary = (application as PureLiftWearApp).localStore.getSummary()
        val tapIntent = PendingIntent.getActivity(
            this, 0, Intent(this, WearMainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val count = summary.workoutsThisWeek
        val goal = summary.weeklyGoal.coerceAtLeast(1)
        val text = if (summary.isWorkoutActive) "LIVE" else "$count/$goal"

        return when (request.complicationType) {
            ComplicationType.SHORT_TEXT -> ShortTextComplicationData.Builder(
                text = PlainComplicationText.Builder(text).build(),
                contentDescription = PlainComplicationText.Builder("$count of $goal workouts this week").build(),
            )
                .setTitle(PlainComplicationText.Builder(if (summary.currentStreakWeeks > 0) "${summary.currentStreakWeeks}w" else "Lift").build())
                .setTapAction(tapIntent)
                .build()
            ComplicationType.RANGED_VALUE -> RangedValueComplicationData.Builder(
                value = count.toFloat().coerceAtMost(goal.toFloat()),
                min = 0f,
                max = goal.toFloat(),
                contentDescription = PlainComplicationText.Builder("$count of $goal workouts this week").build(),
            )
                .setText(PlainComplicationText.Builder(text).build())
                .setTapAction(tapIntent)
                .build()
            else -> null
        }
    }
}
