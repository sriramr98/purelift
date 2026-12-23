package com.purelift.app

import android.content.Context
import com.purelift.app.service.RestTimerController
import com.purelift.app.sync.PhoneWearSyncCoordinator
import com.purelift.core.backup.BackupManager
import com.purelift.core.database.DatabaseSeeder
import com.purelift.core.database.ProgressPhotoStorage
import com.purelift.core.database.PureLiftDatabase
import com.purelift.core.database.UserPreferencesRepository
import com.purelift.core.database.repository.AnalyticsRepository
import com.purelift.core.database.repository.BodyRepository
import com.purelift.core.database.repository.ExerciseRepository
import com.purelift.core.database.repository.RoutineRepository
import com.purelift.core.database.repository.WorkoutRepository
import com.purelift.core.health.HealthConnectManager
import com.purelift.core.sync.WearDataLayerClient
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

class AppContainer(context: Context) {
    val appContext: Context = context.applicationContext
    val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    val database = PureLiftDatabase.getInstance(appContext)
    val prefsRepo = UserPreferencesRepository(appContext)
    val photoStorage = ProgressPhotoStorage(appContext)

    val exerciseRepo = ExerciseRepository(database)
    val routineRepo = RoutineRepository(database)
    val analyticsRepo = AnalyticsRepository(database)
    val workoutRepo = WorkoutRepository(database, analyticsRepo)
    val bodyRepo = BodyRepository(database, photoStorage)

    val healthConnect = HealthConnectManager(appContext)
    val backupManager = BackupManager(database, prefsRepo, photoStorage.photosDir)
    val wearClient = WearDataLayerClient(appContext)

    val restTimer = RestTimerController(appContext)
    val wearSync = PhoneWearSyncCoordinator(this)

    private val _isSeeded = MutableStateFlow(false)
    val isSeeded: StateFlow<Boolean> = _isSeeded

    init {
        appScope.launch {
            DatabaseSeeder(database).ensureSeeded()
            _isSeeded.value = true
            wearSync.startObserving()
        }
    }
}
