package com.purelift.app.service

import com.google.android.gms.wearable.DataEvent
import com.google.android.gms.wearable.DataEventBuffer
import com.google.android.gms.wearable.DataMapItem
import com.google.android.gms.wearable.MessageEvent
import com.google.android.gms.wearable.WearableListenerService
import com.purelift.app.PureLiftApplication
import com.purelift.core.sync.WearSyncPaths
import kotlinx.coroutines.launch

class PhoneWearListenerService : WearableListenerService() {

    override fun onMessageReceived(event: MessageEvent) {
        val container = (application as PureLiftApplication).container
        val payload = event.data.decodeToString()
        container.appScope.launch {
            if (event.path.startsWith(WearSyncPaths.COMPLETED_PREFIX)) {
                container.wearSync.handleCompletedWatchWorkout(payload)
            } else {
                container.wearSync.handleWatchCommand(event.path, payload)
            }
        }
    }

    override fun onDataChanged(dataEvents: DataEventBuffer) {
        val container = (application as PureLiftApplication).container
        for (event in dataEvents) {
            if (event.type == DataEvent.TYPE_CHANGED) {
                val path = event.dataItem.uri.path.orEmpty()
                if (path.startsWith(WearSyncPaths.COMPLETED_PREFIX)) {
                    val jsonPayload = DataMapItem.fromDataItem(event.dataItem)
                        .dataMap.getString(WearSyncPaths.KEY_PAYLOAD) ?: continue
                    container.appScope.launch {
                        container.wearSync.handleCompletedWatchWorkout(jsonPayload)
                    }
                }
            }
        }
    }
}
