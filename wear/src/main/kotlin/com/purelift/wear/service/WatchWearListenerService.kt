package com.purelift.wear.service

import com.google.android.gms.wearable.DataEvent
import com.google.android.gms.wearable.DataEventBuffer
import com.google.android.gms.wearable.DataMapItem
import com.google.android.gms.wearable.MessageEvent
import com.google.android.gms.wearable.WearableListenerService
import com.purelift.core.sync.ActiveSessionSyncState
import com.purelift.core.sync.SessionMerger
import com.purelift.core.sync.WatchCommandPayload
import com.purelift.core.sync.WearSyncPaths
import com.purelift.wear.PureLiftWearApp
import kotlinx.coroutines.launch

class WatchWearListenerService : WearableListenerService() {

    override fun onDataChanged(dataEvents: DataEventBuffer) {
        val app = application as PureLiftWearApp
        for (event in dataEvents) {
            if (event.type == DataEvent.TYPE_CHANGED) {
                val path = event.dataItem.uri.path.orEmpty()
                val raw = DataMapItem.fromDataItem(event.dataItem).dataMap.getString(WearSyncPaths.KEY_PAYLOAD) ?: continue
                app.scope.launch {
                    when (path) {
                        WearSyncPaths.ROUTINES -> app.localStore.saveRoutinesJson(raw)
                        WearSyncPaths.QUICK_EXERCISES -> app.localStore.saveQuickExercisesJson(raw)
                        WearSyncPaths.SUMMARY -> {
                            app.localStore.saveSummaryJson(raw)
                            runCatching {
                                val summary = app.wearClient.json.decodeFromString<com.purelift.core.sync.ComplicationSummaryPayload>(raw)
                                com.purelift.wear.crash.WearCrashTracker.updateSyncedDsn(app, summary.sentryDsn)
                            }
                        }
                        WearSyncPaths.ACTIVE_SESSION -> {
                            val incoming = runCatching {
                                app.wearClient.json.decodeFromString<ActiveSessionSyncState>(raw)
                            }.getOrNull() ?: return@launch
                            val local = app.localStore.getActiveSession()
                            val merged = if (local == null) incoming else SessionMerger.merge(local, incoming)
                            app.localStore.saveActiveSession(merged)
                        }
                    }
                }
            }
        }
    }

    override fun onMessageReceived(event: MessageEvent) {
        val app = application as PureLiftWearApp
        val payload = event.data.decodeToString()
        app.scope.launch {
            when {
                event.path.startsWith(WearSyncPaths.ACK_PREFIX) -> {
                    val workoutId = event.path.removePrefix(WearSyncPaths.ACK_PREFIX)
                    app.localStore.acknowledgeCompletedWorkout(workoutId)
                }
                event.path == WearSyncPaths.CMD_REST_TIMER -> {
                    val cmd = runCatching {
                        app.wearClient.json.decodeFromString<WatchCommandPayload>(payload)
                    }.getOrNull() ?: return@launch
                    val current = app.localStore.getActiveSession() ?: return@launch
                    if (current.workoutId == cmd.workoutId) {
                        app.localStore.saveActiveSession(
                            current.copy(
                                restEndEpochMs = cmd.restEndEpochMs,
                                restDurationSeconds = cmd.restDurationSeconds ?: 0,
                                updatedAtEpochMs = System.currentTimeMillis(),
                            ),
                        )
                    }
                }
            }
        }
    }
}
