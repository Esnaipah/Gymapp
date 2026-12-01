package com.esnaipah.gymapp.data

import android.content.Context
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.esnaipah.gymapp.domain.Goal
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

enum class ThemeMode { SYSTEM, LIGHT, DARK }

/** Com arrenca el temporitzador de descans en marcar una sèrie. */
enum class TimerMode { AUTO, TAP, OFF }

data class AppSettings(
    val theme: ThemeMode = ThemeMode.SYSTEM,
    val timerMode: TimerMode = TimerMode.AUTO,
    val defaultRestSec: Int = 150,
    val keepScreenOn: Boolean = true,
    val progression: Boolean = true,
    val increment: Double = 2.5,
    val warmup: Boolean = true,
    val daysPerWeek: Int = 3,
    val goal: Goal = Goal.HYPERTROPHY,
    val notificationsExplained: Boolean = false,
)

private val Context.dataStore by preferencesDataStore(name = "settings")

/** Preferències guardades amb DataStore. */
class SettingsStore(private val context: Context) {

    private object K {
        val theme = stringPreferencesKey("theme")
        val timer = stringPreferencesKey("timer_mode")
        val rest = intPreferencesKey("rest_sec")
        val screen = booleanPreferencesKey("keep_screen_on")
        val progression = booleanPreferencesKey("progression")
        val increment = doublePreferencesKey("increment")
        val warmup = booleanPreferencesKey("warmup")
        val days = intPreferencesKey("days_per_week")
        val goal = stringPreferencesKey("goal")
        val notif = booleanPreferencesKey("notifications_explained")
    }

    val flow: Flow<AppSettings> = context.dataStore.data.map { p -> p.toSettings() }

    suspend fun current(): AppSettings = flow.first()

    private fun Preferences.toSettings() = AppSettings(
        theme = ThemeMode.entries.firstOrNull { it.name == this[K.theme] } ?: ThemeMode.SYSTEM,
        timerMode = TimerMode.entries.firstOrNull { it.name == this[K.timer] } ?: TimerMode.AUTO,
        defaultRestSec = this[K.rest] ?: 150,
        keepScreenOn = this[K.screen] ?: true,
        progression = this[K.progression] ?: true,
        increment = this[K.increment] ?: 2.5,
        warmup = this[K.warmup] ?: true,
        daysPerWeek = this[K.days] ?: 3,
        goal = Goal.entries.firstOrNull { it.name == this[K.goal] } ?: Goal.HYPERTROPHY,
        notificationsExplained = this[K.notif] ?: false,
    )

    suspend fun update(transform: (AppSettings) -> AppSettings) {
        context.dataStore.edit { p ->
            val s = transform(p.toSettings())
            p[K.theme] = s.theme.name
            p[K.timer] = s.timerMode.name
            p[K.rest] = s.defaultRestSec
            p[K.screen] = s.keepScreenOn
            p[K.progression] = s.progression
            p[K.increment] = s.increment
            p[K.warmup] = s.warmup
            p[K.days] = s.daysPerWeek
            p[K.goal] = s.goal.name
            p[K.notif] = s.notificationsExplained
        }
    }
}
