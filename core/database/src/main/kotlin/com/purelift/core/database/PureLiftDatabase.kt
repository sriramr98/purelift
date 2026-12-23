package com.purelift.core.database

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import com.purelift.core.database.dao.*
import com.purelift.core.database.entity.*

@Database(
    entities = [
        ExerciseEntity::class,
        RoutineFolderEntity::class,
        RoutineEntity::class,
        RoutineExerciseEntity::class,
        RoutineSetEntity::class,
        MobilityPresetEntity::class,
        MobilityPresetItemEntity::class,
        WorkoutEntity::class,
        WorkoutExerciseEntity::class,
        WorkoutSetEntity::class,
        HeartRateSampleEntity::class,
        PersonalRecordEntity::class,
        MuscleWeeklyTargetEntity::class,
        BodyMeasurementEntity::class,
        ProgressPhotoEntity::class,
    ],
    version = 1,
    exportSchema = true,
)
@TypeConverters(PureLiftTypeConverters::class)
abstract class PureLiftDatabase : RoomDatabase() {
    abstract fun exerciseDao(): ExerciseDao
    abstract fun routineDao(): RoutineDao
    abstract fun mobilityPresetDao(): MobilityPresetDao
    abstract fun workoutDao(): WorkoutDao
    abstract fun analyticsDao(): AnalyticsDao
    abstract fun bodyDao(): BodyDao

    companion object {
        @Volatile private var instance: PureLiftDatabase? = null

        fun getInstance(context: Context): PureLiftDatabase =
            instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    PureLiftDatabase::class.java,
                    "purelift.db",
                ).build().also { instance = it }
            }
    }
}
