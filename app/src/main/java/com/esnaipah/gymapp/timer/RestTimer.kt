package com.esnaipah.gymapp.timer

import android.content.Context
import android.content.Intent
import android.os.SystemClock
import androidx.core.content.ContextCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Estat del descans: quan acaba (rellotge des de l'arrencada) i quant dura en total. */
data class RestState(val endAtElapsed: Long, val totalSec: Int, val label: String) {
    fun remainingMs(now: Long = SystemClock.elapsedRealtime()) = (endAtElapsed - now).coerceAtLeast(0)
}

/**
 * Punt d'entrada al temporitzador des de la interfície. El compte enrere real el fa
 * [RestTimerService], que continua amb la pantalla apagada i avisa amb vibració i notificació.
 */
object RestTimer {
    private val _state = MutableStateFlow<RestState?>(null)
    val state: StateFlow<RestState?> = _state.asStateFlow()

    internal fun set(s: RestState?) { _state.value = s }

    fun start(context: Context, seconds: Int, label: String) {
        if (seconds <= 0) return
        val s = RestState(SystemClock.elapsedRealtime() + seconds * 1000L, seconds, label)
        _state.value = s
        send(context, RestTimerService.ACTION_START)
    }

    fun extend(context: Context, seconds: Int) {
        val s = _state.value ?: return
        val newEnd = (s.endAtElapsed + seconds * 1000L).coerceAtLeast(SystemClock.elapsedRealtime() + 1000)
        _state.value = s.copy(endAtElapsed = newEnd, totalSec = (s.totalSec + seconds).coerceAtLeast(1))
        send(context, RestTimerService.ACTION_START)
    }

    fun skip(context: Context) {
        _state.value = null
        send(context, RestTimerService.ACTION_STOP)
    }

    private fun send(context: Context, action: String) {
        val i = Intent(context, RestTimerService::class.java).setAction(action)
        if (action == RestTimerService.ACTION_START) ContextCompat.startForegroundService(context, i)
        else context.startService(i)
    }
}
