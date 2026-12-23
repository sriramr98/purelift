package com.purelift.core.sync

import android.content.Context
import com.google.android.gms.wearable.DataClient
import com.google.android.gms.wearable.MessageClient
import com.google.android.gms.wearable.Node
import com.google.android.gms.wearable.NodeClient
import com.google.android.gms.wearable.PutDataMapRequest
import com.google.android.gms.wearable.Wearable
import kotlinx.coroutines.tasks.await
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

class WearDataLayerClient(context: Context) {
    private val appContext = context.applicationContext
    private val dataClient: DataClient = Wearable.getDataClient(appContext)
    private val messageClient: MessageClient = Wearable.getMessageClient(appContext)
    private val nodeClient: NodeClient = Wearable.getNodeClient(appContext)

    val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    suspend fun getConnectedNodes(): List<Node> =
        runCatching { nodeClient.connectedNodes.await() }.getOrDefault(emptyList())

    suspend fun putDataJson(path: String, payloadJson: String, urgent: Boolean = false): Boolean {
        return runCatching {
            val req = PutDataMapRequest.create(path).apply {
                dataMap.putString(WearSyncPaths.KEY_PAYLOAD, payloadJson)
                dataMap.putLong(WearSyncPaths.KEY_UPDATED_AT, System.currentTimeMillis())
            }.asPutDataRequest().apply {
                if (urgent) setUrgent()
            }
            dataClient.putDataItem(req).await()
            true
        }.getOrDefault(false)
    }

    suspend fun deleteDataPath(path: String): Boolean {
        return runCatching {
            val uri = PutDataMapRequest.create(path).uri
            dataClient.deleteDataItems(uri).await()
            true
        }.getOrDefault(false)
    }

    suspend fun sendMessageToAllNodes(path: String, payloadJson: String): Int {
        val nodes = getConnectedNodes()
        var sent = 0
        val bytes = payloadJson.encodeToByteArray()
        for (node in nodes) {
            val ok = runCatching {
                messageClient.sendMessage(node.id, path, bytes).await()
                true
            }.getOrDefault(false)
            if (ok) sent++
        }
        return sent
    }

    suspend inline fun <reified T> putObject(path: String, payload: T, urgent: Boolean = false): Boolean {
        return putDataJson(path, json.encodeToString(payload), urgent)
    }

    suspend inline fun <reified T> sendObject(path: String, payload: T): Int {
        return sendMessageToAllNodes(path, json.encodeToString(payload))
    }
}
