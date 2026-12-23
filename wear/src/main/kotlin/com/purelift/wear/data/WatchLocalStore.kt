package com.purelift.wear.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.purelift.core.sync.*
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

private val Context.watchDataStore: DataStore<Preferences> by preferencesDataStore(name = "purelift_watch_store")

class WatchLocalStore(private val context: Context) {
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    private val keyRoutines = stringPreferencesKey("routines_json")
    private val keyQuickExercises = stringPreferencesKey("quick_exercises_json")
    private val keySummary = stringPreferencesKey("summary_json")
    private val keyActiveSession = stringPreferencesKey("active_session_json")
    private val keyPendingCompleted = stringPreferencesKey("pending_completed_json")

    val routines: Flow<List<SyncedRoutinePayload>> = context.watchDataStore.data.map { p ->
        p[keyRoutines]?.let { runCatching { json.decodeFromString<SyncedRoutineListPayload>(it).routines }.getOrNull() }
            .orEmpty()
    }

    val quickExercises: Flow<List<SyncedQuickExercise>> = context.watchDataStore.data.map { p ->
        p[keyQuickExercises]?.let { runCatching { json.decodeFromString<SyncedQuickExercisesPayload>(it).exercises }.getOrNull() }
            .orEmpty()
    }

    val summary: Flow<ComplicationSummaryPayload> = context.watchDataStore.data.map { p ->
        p[keySummary]?.let { runCatching { json.decodeFromString<ComplicationSummaryPayload>(it) }.getOrNull() }
            ?: ComplicationSummaryPayload()
    }

    val activeSession: Flow<ActiveSessionSyncState?> = context.watchDataStore.data.map { p ->
        p[keyActiveSession]?.let { runCatching { json.decodeFromString<ActiveSessionSyncState>(it) }.getOrNull() }
    }

    val pendingCompleted: Flow<List<CompletedWatchWorkoutPayload>> = context.watchDataStore.data.map { p ->
        p[keyPendingCompleted]?.let { runCatching { json.decodeFromString<List<CompletedWatchWorkoutPayload>>(it) }.getOrNull() }
            .orEmpty()
    }

    suspend fun saveRoutinesJson(raw: String) = context.watchDataStore.edit { it[keyRoutines] = raw }
    suspend fun saveQuickExercisesJson(raw: String) = context.watchDataStore.edit { it[keyQuickExercises] = raw }
    suspend fun saveSummaryJson(raw: String) = context.watchDataStore.edit { it[keySummary] = raw }

    suspend fun getActiveSession(): ActiveSessionSyncState? = activeSession.first()
    suspend fun getSummary(): ComplicationSummaryPayload = summary.first()
    suspend fun getRoutines(): List<SyncedRoutinePayload> = routines.first()
    suspend fun getPendingCompleted(): List<CompletedWatchWorkoutPayload> = pendingCompleted.first()

    suspend fun saveActiveSession(session: ActiveSessionSyncState?) {
        context.watchDataStore.edit { p ->
            if (session == null) p.remove(keyActiveSession) else p[keyActiveSession] = json.encodeToString(session)
        }
    }

    suspend fun enqueueCompletedWorkout(payload: CompletedWatchWorkoutPayload) {
        context.watchDataStore.edit { p ->
            val current = p[keyPendingCompleted]?.let {
                runCatching { json.decodeFromString<List<CompletedWatchWorkoutPayload>>(it) }.getOrNull()
            }.orEmpty().toMutableList()
            current.removeAll { it.session.workoutId == payload.session.workoutId }
            current.add(payload)
            p[keyPendingCompleted] = json.encodeToString(current)
        }
    }

    suspend fun acknowledgeCompletedWorkout(workoutId: String) {
        context.watchDataStore.edit { p ->
            val current = p[keyPendingCompleted]?.let {
                runCatching { json.decodeFromString<List<CompletedWatchWorkoutPayload>>(it) }.getOrNull()
            }.orEmpty().filterNot { it.session.workoutId == workoutId }
            p[keyPendingCompleted] = json.encodeToString(current)
        }
    }
}
