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
    private val dataClient: DataClient? by lazy {
        runCatching { Wearable.getDataClient(appContext) }.getOrNull()
    }
    private val messageClient: MessageClient? by lazy {
        runCatching { Wearable.getMessageClient(appContext) }.getOrNull()
    }
    private val nodeClient: NodeClient? by lazy {
        runCatching { Wearable.getNodeClient(appContext) }.getOrNull()
    }

    val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    suspend fun getConnectedNodes(): List<Node> {
        val client = nodeClient ?: return emptyList()
        return runCatching { client.connectedNodes.await() }.getOrDefault(emptyList())
    }

    suspend fun putDataJson(path: String, payloadJson: String, urgent: Boolean = false): Boolean {
        val client = dataClient ?: return false
        return runCatching {
            val req = PutDataMapRequest.create(path).apply {
                dataMap.putString(WearSyncPaths.KEY_PAYLOAD, payloadJson)
                dataMap.putLong(WearSyncPaths.KEY_UPDATED_AT, System.currentTimeMillis())
            }.asPutDataRequest().apply {
                if (urgent) setUrgent()
            }
            client.putDataItem(req).await()
            true
        }.getOrDefault(false)
    }

    suspend fun deleteDataPath(path: String): Boolean {
        val client = dataClient ?: return false
        return runCatching {
            val uri = PutDataMapRequest.create(path).uri
            client.deleteDataItems(uri).await()
            true
        }.getOrDefault(false)
    }

    suspend fun sendMessageToAllNodes(path: String, payloadJson: String): Int {
        val client = messageClient ?: return 0
        val nodes = getConnectedNodes()
        var sent = 0
        val bytes = payloadJson.encodeToByteArray()
        for (node in nodes) {
            val ok = runCatching {
                client.sendMessage(node.id, path, bytes).await()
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
