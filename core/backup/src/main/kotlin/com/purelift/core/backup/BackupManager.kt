package com.purelift.core.backup

import androidx.room.withTransaction
import com.purelift.core.database.PureLiftDatabase
import com.purelift.core.database.UserPreferencesRepository
import com.purelift.core.database.toDomain
import com.purelift.core.database.toEntity
import com.purelift.core.domain.HevyCsvExporter
import com.purelift.core.domain.PrCalculator
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

class BackupManager(
    private val db: PureLiftDatabase,
    private val prefsRepo: UserPreferencesRepository,
    private val photosDir: File,
) {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true; prettyPrint = false }

    suspend fun createSnapshot(): BackupSnapshot = withContext(Dispatchers.IO) {
        BackupSnapshot(
            exercises = db.exerciseDao().getAll().map { it.toDomain() },
            folders = db.routineDao().getFolders().map { it.toDomain() },
            routines = db.routineDao().getRoutinesWithDetails().map { it.toDomain() },
            mobilityPresets = db.mobilityPresetDao().getPresetsWithItems().map { it.toDomain() },
            workouts = db.workoutDao().getAllWorkouts().map { it.toDomain() },
            personalRecords = db.analyticsDao().getPersonalRecords().map { it.toDomain() },
            muscleTargets = db.analyticsDao().getMuscleTargets().map { it.toDomain() },
            bodyMeasurements = db.bodyDao().getMeasurements().map { it.toDomain() },
            progressPhotos = db.bodyDao().getPhotos().map { it.toDomain() },
            preferences = prefsRepo.getCurrent(),
        )
    }

    suspend fun exportZip(outputStream: OutputStream) = withContext(Dispatchers.IO) {
        val snapshot = createSnapshot()
        writeZip(snapshot, photosDir, outputStream, json)
    }

    suspend fun importZip(inputStream: InputStream): BackupSnapshot = withContext(Dispatchers.IO) {
        val snapshot = readZip(inputStream, photosDir, json)
        restoreSnapshot(snapshot)
        snapshot
    }

    suspend fun exportHevyCsv(outputStream: OutputStream, includeMobilityPhases: Boolean = false) =
        withContext(Dispatchers.IO) {
            val workouts = db.workoutDao().getCompletedWorkouts().map { it.toDomain() }
            val csv = HevyCsvExporter.exportCsv(workouts, includeMobilityPhases = includeMobilityPhases)
            outputStream.bufferedWriter(Charsets.UTF_8).use { it.write(csv) }
        }

    suspend fun restoreSnapshot(snapshot: BackupSnapshot) = withContext(Dispatchers.IO) {
        require(snapshot.schemaVersion in 1..1) { "Unsupported backup schema version: ${snapshot.schemaVersion}" }
        db.withTransaction {
            db.exerciseDao().upsertAll(snapshot.exercises.map { it.toEntity() })
            db.routineDao().upsertFolders(snapshot.folders.map { it.toEntity() })
            for (r in snapshot.routines) {
                db.routineDao().replaceRoutineGraph(
                    r.routine.toEntity(),
                    r.exercises.map { it.routineExercise.toEntity() },
                    r.exercises.flatMap { it.sets.map { s -> s.toEntity() } },
                )
            }
            for (p in snapshot.mobilityPresets) {
                db.mobilityPresetDao().replacePresetGraph(
                    p.preset.toEntity(),
                    p.items.map { it.item.toEntity() },
                )
            }
            for (w in snapshot.workouts) {
                db.workoutDao().replaceWorkoutGraph(
                    w.workout.toEntity(),
                    w.exercises.map { it.workoutExercise.toEntity() },
                    w.exercises.flatMap { it.sets.map { s -> s.toEntity() } },
                    w.heartRateSamples.map { it.toEntity() },
                )
            }
            db.analyticsDao().upsertMuscleTargets(snapshot.muscleTargets.map { it.toEntity() })
            db.bodyDao().upsertMeasurements(snapshot.bodyMeasurements.map { it.toEntity() })
            db.bodyDao().upsertPhotos(snapshot.progressPhotos.map { it.toEntity() })
            val recomputed = PrCalculator.recalculateAllPrs(snapshot.workouts)
            db.analyticsDao().replaceAllPersonalRecords(recomputed.map { it.toEntity() })
        }
        prefsRepo.replaceAll(snapshot.preferences)
    }

    companion object {
        const val SNAPSHOT_ENTRY = "purelift_backup.json"
        const val PHOTOS_PREFIX = "progress_photos/"

        internal fun writeZip(
            snapshot: BackupSnapshot,
            photosDir: File,
            outputStream: OutputStream,
            json: Json = Json { ignoreUnknownKeys = true; encodeDefaults = true },
        ) {
            ZipOutputStream(outputStream.buffered()).use { zos ->
                zos.putNextEntry(ZipEntry(SNAPSHOT_ENTRY))
                zos.write(json.encodeToString(snapshot).toByteArray(Charsets.UTF_8))
                zos.closeEntry()

                if (photosDir.exists()) {
                    val photoFiles = photosDir.listFiles()?.filter { it.isFile && it.name != ".nomedia" }.orEmpty()
                    for (file in photoFiles) {
                        zos.putNextEntry(ZipEntry("$PHOTOS_PREFIX${file.name}"))
                        file.inputStream().use { it.copyTo(zos) }
                        zos.closeEntry()
                    }
                }
            }
        }

        internal fun readZip(
            inputStream: InputStream,
            photosDir: File,
            json: Json = Json { ignoreUnknownKeys = true; encodeDefaults = true },
        ): BackupSnapshot {
            photosDir.mkdirs()
            val canonicalPhotosDir = photosDir.canonicalFile
            var snapshot: BackupSnapshot? = null

            ZipInputStream(inputStream.buffered()).use { zis ->
                while (true) {
                    val entry = zis.nextEntry ?: break
                    val name = entry.name
                    if (entry.isDirectory) {
                        zis.closeEntry()
                        continue
                    }
                    when {
                        name == SNAPSHOT_ENTRY -> {
                            val text = zis.readBytes().toString(Charsets.UTF_8)
                            snapshot = json.decodeFromString<BackupSnapshot>(text)
                        }
                        name.startsWith(PHOTOS_PREFIX) -> {
                            if (name.contains("..") || name.contains("\\")) {
                                throw SecurityException("Unsafe zip entry rejected: $name")
                            }
                            val fileName = name.removePrefix(PHOTOS_PREFIX)
                            if (fileName.isBlank() || fileName.contains("/")) {
                                throw SecurityException("Invalid photo entry path: $name")
                            }
                            val target = File(canonicalPhotosDir, fileName).canonicalFile
                            if (!target.path.startsWith(canonicalPhotosDir.path + File.separator)) {
                                throw SecurityException("Zip Slip path traversal blocked: $name")
                            }
                            target.outputStream().use { out -> zis.copyTo(out) }
                        }
                    }
                    zis.closeEntry()
                }
            }

            return snapshot ?: throw IllegalArgumentException("Backup archive missing $SNAPSHOT_ENTRY")
        }
    }
}
