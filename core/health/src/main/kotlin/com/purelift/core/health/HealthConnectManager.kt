package com.purelift.core.health

import android.content.Context
import androidx.health.connect.client.HealthConnectClient
import androidx.health.connect.client.records.ActiveCaloriesBurnedRecord
import androidx.health.connect.client.records.BodyFatRecord
import androidx.health.connect.client.records.ExerciseSessionRecord
import androidx.health.connect.client.records.HeartRateRecord
import androidx.health.connect.client.records.Record
import androidx.health.connect.client.records.TotalCaloriesBurnedRecord
import androidx.health.connect.client.records.WeightRecord
import androidx.health.connect.client.records.metadata.Metadata
import androidx.health.connect.client.request.ReadRecordsRequest
import androidx.health.connect.client.time.TimeRangeFilter
import androidx.health.connect.client.units.Energy
import androidx.health.connect.client.units.Mass
import androidx.health.connect.client.units.Percentage
import com.purelift.core.model.BodyMeasurement
import com.purelift.core.model.WorkoutWithDetails
import java.time.Instant
import java.time.ZoneOffset
import java.util.UUID

enum class HealthConnectAvailability {
    AVAILABLE,
    UPDATE_REQUIRED,
    UNAVAILABLE,
}

class HealthConnectManager(private val context: Context) {

    fun availability(): HealthConnectAvailability {
        return when (HealthConnectClient.getSdkStatus(context)) {
            HealthConnectClient.SDK_AVAILABLE -> HealthConnectAvailability.AVAILABLE
            HealthConnectClient.SDK_UNAVAILABLE_PROVIDER_UPDATE_REQUIRED -> HealthConnectAvailability.UPDATE_REQUIRED
            else -> HealthConnectAvailability.UNAVAILABLE
        }
    }

    private fun clientOrNull(): HealthConnectClient? =
        if (availability() == HealthConnectAvailability.AVAILABLE) {
            runCatching { HealthConnectClient.getOrCreate(context) }.getOrNull()
        } else {
            null
        }

    suspend fun hasAllPermissions(): Boolean {
        val client = clientOrNull() ?: return false
        return runCatching {
            val granted = client.permissionController.getGrantedPermissions()
            granted.containsAll(HealthConnectPermissions.allPermissions)
        }.getOrDefault(false)
    }

    /**
     * Writes a single strength training ExerciseSessionRecord encompassing Warm-up + Main + Cool-down,
     * plus Watch Ultra heart rate samples and active/total calories when available.
     * Uses clientRecordId for idempotency so re-syncing never duplicates Samsung Health workouts.
     */
    suspend fun writeCompletedWorkout(details: WorkoutWithDetails): Result<String> {
        val client = clientOrNull() ?: return Result.failure(IllegalStateException("Health Connect unavailable"))
        val w = details.workout
        val startInstant = Instant.ofEpochMilli(w.startedAtEpochMs)
        val endInstant = Instant.ofEpochMilli((w.endedAtEpochMs ?: (w.startedAtEpochMs + 1000L)).coerceAtLeast(w.startedAtEpochMs + 1000L))
        val zoneOffset: ZoneOffset = ZoneOffset.systemDefault().rules.getOffset(startInstant)
        val clientRecordId = "purelift_workout_${w.id}"

        return runCatching {
            val records = mutableListOf<Record>()
            val notesBuilder = StringBuilder()
            if (w.notes.isNotBlank()) notesBuilder.appendLine(w.notes)
            val tags = buildList {
                if (w.warmupCompleted) add("Warm-up completed")
                if (w.cooldownCompleted) add("Cool-down completed")
            }
            if (tags.isNotEmpty()) notesBuilder.append(tags.joinToString(" • "))

            records.add(
                ExerciseSessionRecord(
                    startTime = startInstant,
                    startZoneOffset = zoneOffset,
                    endTime = endInstant,
                    endZoneOffset = zoneOffset,
                    metadata = Metadata.manualEntry(clientRecordId = clientRecordId),
                    exerciseType = ExerciseSessionRecord.EXERCISE_TYPE_STRENGTH_TRAINING,
                    title = w.title,
                    notes = notesBuilder.toString().ifBlank { null },
                ),
            )

            w.activeCaloriesKcal?.takeIf { it > 0.0 }?.let { kcal ->
                records.add(
                    ActiveCaloriesBurnedRecord(
                        startTime = startInstant,
                        startZoneOffset = zoneOffset,
                        endTime = endInstant,
                        endZoneOffset = zoneOffset,
                        energy = Energy.kilocalories(kcal),
                        metadata = Metadata.manualEntry(clientRecordId = "purelift_active_kcal_${w.id}"),
                    ),
                )
            }

            w.totalCaloriesKcal?.takeIf { it > 0.0 }?.let { kcal ->
                records.add(
                    TotalCaloriesBurnedRecord(
                        startTime = startInstant,
                        startZoneOffset = zoneOffset,
                        endTime = endInstant,
                        endZoneOffset = zoneOffset,
                        energy = Energy.kilocalories(kcal),
                        metadata = Metadata.manualEntry(clientRecordId = "purelift_total_kcal_${w.id}"),
                    ),
                )
            }

            val validSamples = details.heartRateSamples
                .filter { it.bpm in 30..240 && it.timestampEpochMs in w.startedAtEpochMs..endInstant.toEpochMilli() }
                .sortedBy { it.timestampEpochMs }
                .map {
                    HeartRateRecord.Sample(
                        time = Instant.ofEpochMilli(it.timestampEpochMs),
                        beatsPerMinute = it.bpm.toLong(),
                    )
                }

            if (validSamples.isNotEmpty()) {
                records.add(
                    HeartRateRecord(
                        startTime = startInstant,
                        startZoneOffset = zoneOffset,
                        endTime = endInstant,
                        endZoneOffset = zoneOffset,
                        samples = validSamples,
                        metadata = Metadata.manualEntry(clientRecordId = "purelift_hr_${w.id}"),
                    ),
                )
            }

            client.insertRecords(records)
            clientRecordId
        }
    }

    /**
     * Reads external bodyweight & body fat records (e.g. Samsung Health / smart scale)
     * excluding PureLift's own writes to prevent feedback loops.
     */
    suspend fun readExternalBodyMetrics(sinceEpochMs: Long): Result<List<BodyMeasurement>> {
        val client = clientOrNull() ?: return Result.failure(IllegalStateException("Health Connect unavailable"))
        val start = Instant.ofEpochMilli(sinceEpochMs)
        val end = Instant.now()
        val filter = TimeRangeFilter.between(start, end)
        val myPkg = context.packageName

        return runCatching {
            val weightResp = client.readRecords(ReadRecordsRequest(WeightRecord::class, filter))
            val bodyFatResp = client.readRecords(ReadRecordsRequest(BodyFatRecord::class, filter))

            val results = mutableListOf<BodyMeasurement>()
            for (wr in weightResp.records) {
                if (wr.metadata.dataOrigin.packageName == myPkg) continue
                results.add(
                    BodyMeasurement(
                        id = UUID.nameUUIDFromBytes("hc_w_${wr.metadata.id}".toByteArray()).toString(),
                        recordedAtEpochMs = wr.time.toEpochMilli(),
                        weightKg = wr.weight.inKilograms,
                        healthConnectWeightRecordId = wr.metadata.id,
                        sourcePackage = wr.metadata.dataOrigin.packageName,
                    ),
                )
            }
            for (bf in bodyFatResp.records) {
                if (bf.metadata.dataOrigin.packageName == myPkg) continue
                results.add(
                    BodyMeasurement(
                        id = UUID.nameUUIDFromBytes("hc_bf_${bf.metadata.id}".toByteArray()).toString(),
                        recordedAtEpochMs = bf.time.toEpochMilli(),
                        bodyFatPercent = bf.percentage.value,
                        healthConnectBodyFatRecordId = bf.metadata.id,
                        sourcePackage = bf.metadata.dataOrigin.packageName,
                    ),
                )
            }
            results.sortedByDescending { it.recordedAtEpochMs }
        }
    }

    suspend fun writeBodyWeight(measurement: BodyMeasurement): Result<String> {
        val weightKg = measurement.weightKg ?: return Result.failure(IllegalArgumentException("No weight provided"))
        val client = clientOrNull() ?: return Result.failure(IllegalStateException("Health Connect unavailable"))
        val time = Instant.ofEpochMilli(measurement.recordedAtEpochMs)
        val zoneOffset = ZoneOffset.systemDefault().rules.getOffset(time)
        val clientId = "purelift_weight_${measurement.id}"

        return runCatching {
            client.insertRecords(
                listOf(
                    WeightRecord(
                        time = time,
                        zoneOffset = zoneOffset,
                        weight = Mass.kilograms(weightKg),
                        metadata = Metadata.manualEntry(clientRecordId = clientId),
                    ),
                ),
            )
            clientId
        }
    }
}
