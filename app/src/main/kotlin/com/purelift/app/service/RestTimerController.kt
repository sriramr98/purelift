package com.purelift.app.service

import android.content.Context
import android.content.Intent
import android.os.Build
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

data class RestTimerState(
    val isRunning: Boolean = false,
    val totalSeconds: Int = 0,
    val remainingSeconds: Int = 0,
    val endEpochMs: Long? = null,
    val label: String = "Rest",
)

class RestTimerController(private val context: Context) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var tickJob: Job? = null

    private val _state = MutableStateFlow(RestTimerState())
    val state: StateFlow<RestTimerState> = _state

    var onTimerChanged: ((endEpochMs: Long?, durationSeconds: Int) -> Unit)? = null

    fun start(seconds: Int, label: String = "Rest", broadcast: Boolean = true) {
        val safeSeconds = seconds.coerceAtLeast(1)
        val endMs = System.currentTimeMillis() + safeSeconds * 1000L
        _state.value = RestTimerState(
            isRunning = true,
            totalSeconds = safeSeconds,
            remainingSeconds = safeSeconds,
            endEpochMs = endMs,
            label = label,
        )
        startTicker()
        startService(safeSeconds, endMs, label)
        if (broadcast) onTimerChanged?.invoke(endMs, safeSeconds)
    }

    fun syncFromRemote(endEpochMs: Long?, durationSeconds: Int) {
        if (endEpochMs == null || endEpochMs <= System.currentTimeMillis()) {
            skip(broadcast = false)
            return
        }
        val rem = ((endEpochMs - System.currentTimeMillis()) / 1000L).toInt().coerceAtLeast(1)
        _state.value = RestTimerState(
            isRunning = true,
            totalSeconds = maxOf(durationSeconds, rem),
            remainingSeconds = rem,
            endEpochMs = endEpochMs,
            label = "Rest",
        )
        startTicker()
        startService(rem, endEpochMs, "Rest")
    }

    fun adjust(deltaSeconds: Int, broadcast: Boolean = true) {
        val current = _state.value
        if (!current.isRunning || current.endEpochMs == null) return
        val newEnd = current.endEpochMs + deltaSeconds * 1000L
        val newRem = ((newEnd - System.currentTimeMillis()) / 1000L).toInt()
        if (newRem <= 0) {
            skip(broadcast)
            return
        }
        val newTotal = maxOf(current.totalSeconds + deltaSeconds, newRem)
        _state.value = current.copy(
            endEpochMs = newEnd,
            remainingSeconds = newRem,
            totalSeconds = newTotal,
        )
        startService(newTotal, newEnd, current.label)
        if (broadcast) onTimerChanged?.invoke(newEnd, newTotal)
    }

    fun skip(broadcast: Boolean = true) {
        tickJob?.cancel()
        tickJob = null
        _state.value = RestTimerState()
        val stopIntent = Intent(context, RestTimerForegroundService::class.java).apply {
            action = RestTimerForegroundService.ACTION_STOP
        }
        runCatching { context.startService(stopIntent) }
        if (broadcast) onTimerChanged?.invoke(null, 0)
    }

    private fun startTicker() {
        tickJob?.cancel()
        tickJob = scope.launch {
            while (true) {
                val end = _state.value.endEpochMs ?: break
                val rem = ((end - System.currentTimeMillis()) + 999L) / 1000L
                if (rem <= 0) {
                    _state.value = RestTimerState()
                    break
                }
                _state.value = _state.value.copy(remainingSeconds = rem.toInt())
                delay(250L)
            }
        }
    }

    private fun startService(totalSeconds: Int, endEpochMs: Long, label: String) {
        val intent = Intent(context, RestTimerForegroundService::class.java).apply {
            action = RestTimerForegroundService.ACTION_START
            putExtra(RestTimerForegroundService.EXTRA_TOTAL_SECONDS, totalSeconds)
            putExtra(RestTimerForegroundService.EXTRA_END_EPOCH_MS, endEpochMs)
            putExtra(RestTimerForegroundService.EXTRA_LABEL, label)
        }
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }
    }
}
