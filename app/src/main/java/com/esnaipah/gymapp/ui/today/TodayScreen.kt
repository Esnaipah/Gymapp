@file:OptIn(ExperimentalMaterial3Api::class)

package com.esnaipah.gymapp.ui.today

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import com.esnaipah.gymapp.R
import com.esnaipah.gymapp.data.AppSettings
import com.esnaipah.gymapp.data.DayTree
import com.esnaipah.gymapp.ui.LocalApp
import com.esnaipah.gymapp.ui.Routes
import com.esnaipah.gymapp.ui.components.AppIcons
import com.esnaipah.gymapp.ui.components.EmptyState
import com.esnaipah.gymapp.ui.components.FlatCard
import com.esnaipah.gymapp.ui.components.ScreenScaffold
import com.esnaipah.gymapp.ui.components.SectionLabel
import com.esnaipah.gymapp.ui.components.fmtDate
import com.esnaipah.gymapp.ui.components.fmtKg
import com.esnaipah.gymapp.ui.components.isSpanish
import com.esnaipah.gymapp.ui.progress.BodyEntryDialog
import com.esnaipah.gymapp.domain.RoutineText
import com.esnaipah.gymapp.domain.Streak
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

@Composable
fun TodayScreen(nav: NavHostController) {
    val app = LocalApp.current
    val repo = app.repo
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val spanish = isSpanish()
    val settings by app.settings.flow.collectAsStateWithLifecycle(AppSettings())
    val routine by repo.activeRoutine.collectAsStateWithLifecycle(null)
    val active by repo.activeWorkout.collectAsStateWithLifecycle(null)
    val done by repo.doneWorkouts.collectAsStateWithLifecycle(emptyList())
    val exercises by repo.exercises.collectAsStateWithLifecycle(emptyList())
    val body by repo.bodyEntries.collectAsStateWithLifecycle(emptyList())
    val names = remember(exercises, spanish) { exercises.associate { it.id to it.name(spanish) } }

    var next by remember { mutableStateOf<DayTree?>(null) }
    var chosenDayId by remember { mutableStateOf<Long?>(null) }
    var askNotif by remember { mutableStateOf<(() -> Unit)?>(null) }
    var weighIn by remember { mutableStateOf(false) }
    LaunchedEffect(routine, done.size) { next = routine?.let { repo.nextDay(it) } }
    val day = routine?.days?.firstOrNull { it.day.id == chosenDayId } ?: next

    val emptyName = stringResource(R.string.free_workout)
    val permLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { _ ->
        askNotif?.invoke(); askNotif = null
    }

    fun start(dayId: Long?) {
        val go: () -> Unit = {
            scope.launch {
                val id = repo.startWorkout(dayId, app.settings.current(), emptyName)
                nav.navigate(Routes.workout(id))
            }
        }
        val needs = Build.VERSION.SDK_INT >= 33 &&
            ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED &&
            !settings.notificationsExplained
        if (needs) askNotif = go else go()
    }

    ScreenScaffold(
        title = stringResource(R.string.tab_today),
        isTab = true,
        actions = { IconButton(onClick = { nav.navigate(Routes.SETTINGS) }) { Icon(Icons.Filled.Settings, stringResource(R.string.settings)) } },
    ) { pad ->
        LazyColumn(Modifier.fillMaxSize().padding(pad), contentPadding = PaddingValues(horizontal = 20.dp, vertical = 8.dp)) {
            item {
                Text(
                    fmtDate(LocalDate.now(), "EEEE d MMMM").replaceFirstChar { it.uppercase() },
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(12.dp))
            }

            val a = active
            if (a != null) {
                item {
                    FlatCard {
                        Column {
                            Text(stringResource(R.string.workout_in_progress), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.secondary)
                            Text(a.dayName, style = MaterialTheme.typography.headlineSmall)
                            Spacer(Modifier.height(12.dp))
                            Button(onClick = { nav.navigate(Routes.workout(a.id)) }, modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)) {
                                Text(stringResource(R.string.action_resume))
                            }
                        }
                    }
                }
            } else if (routine == null) {
                item {
                    EmptyState(stringResource(R.string.empty_today_title), stringResource(R.string.empty_today_text)) {
                        Button(onClick = { nav.navigate(Routes.import()) }, modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)) {
                            Icon(AppIcons.Upload, null); Spacer(Modifier.size(8.dp)); Text(stringResource(R.string.action_import_routine))
                        }
                        OutlinedButton(onClick = { nav.navigate(Routes.routine(0)) }, modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)) {
                            Text(stringResource(R.string.action_create_routine))
                        }
                        OutlinedButton(onClick = { nav.navigate(Routes.AI) }, modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)) {
                            Icon(AppIcons.Sparkle, null); Spacer(Modifier.size(8.dp)); Text(stringResource(R.string.action_generate_ai))
                        }
                        TextButton(onClick = { start(null) }, modifier = Modifier.fillMaxWidth()) { Text(stringResource(R.string.action_free_workout)) }
                    }
                }
            } else if (day != null) {
                item {
                    Text(stringResource(R.string.today_next), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.secondary)
                    Text(day.day.name, style = MaterialTheme.typography.headlineLarge)
                    Text(routine?.routine?.name ?: "", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(16.dp))
                    Button(
                        onClick = { start(day.day.id) },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 64.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                    ) { Text(stringResource(R.string.action_start_today), style = MaterialTheme.typography.titleMedium) }
                    Spacer(Modifier.height(16.dp))
                }
                item {
                    FlatCard {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            day.exercises.forEach { e ->
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(names[e.rex.exerciseId] ?: "?", modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                                    Text(RoutineText.setsLabel(e.sets.map { it.toTarget() }).replace("x", " × "), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                            if (day.exercises.isEmpty()) Text(stringResource(R.string.day_empty), color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
                if ((routine?.days?.size ?: 0) > 1) item {
                    SectionLabel(stringResource(R.string.today_other_day))
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(routine!!.days) { d ->
                            FilterChip(selected = d.day.id == day.day.id, onClick = { chosenDayId = d.day.id }, label = { Text(d.day.name) })
                        }
                    }
                    TextButton(onClick = { start(null) }) { Text(stringResource(R.string.action_free_workout)) }
                }
            }

            // Setmana i ratxa (sense pressió: només informa)
            item {
                val zone = ZoneId.systemDefault()
                val dates = done.map { Instant.ofEpochMilli(it.workout.startedAt).atZone(zone).toLocalDate() }
                val today = LocalDate.now()
                val monday = Streak.weekStart(today)
                SectionLabel(stringResource(R.string.this_week))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    (0..6).forEach { i ->
                        val d = monday.plusDays(i.toLong())
                        val has = d in dates
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(fmtDate(d, "EEEEE"), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Spacer(Modifier.height(6.dp))
                            val m = Modifier.size(28.dp)
                            Box(
                                if (has) m.background(MaterialTheme.colorScheme.onSurface, CircleShape)
                                else if (d == today) m.border(2.dp, MaterialTheme.colorScheme.secondary, CircleShape)
                                else m.border(1.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(
                                    d.dayOfMonth.toString(), style = MaterialTheme.typography.labelSmall,
                                    color = if (has) MaterialTheme.colorScheme.surface else MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
                val streak = Streak.weeks(dates, today)
                val month = dates.count { it.year == today.year && it.month == today.month }
                Text(
                    stringResource(R.string.streak_line, streak, month),
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            item {
                SectionLabel(stringResource(R.string.body_title))
                val last = body.firstOrNull { it.weight != null }
                FlatCard(onClick = { weighIn = true }) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                last?.weight?.let { "${fmtKg(it)} kg" } ?: stringResource(R.string.body_no_data),
                                style = MaterialTheme.typography.titleLarge,
                            )
                            if (last != null) Text(
                                fmtDate(LocalDate.ofEpochDay(last.date)), style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Text(stringResource(R.string.action_log_weight), color = MaterialTheme.colorScheme.secondary)
                    }
                }
                Spacer(Modifier.height(24.dp))
            }
        }
    }

    if (askNotif != null) {
        AlertDialog(
            onDismissRequest = { askNotif?.invoke(); askNotif = null },
            title = { Text(stringResource(R.string.notif_explain_title)) },
            text = { Text(stringResource(R.string.notif_explain_text), textAlign = TextAlign.Start) },
            confirmButton = {
                TextButton(onClick = {
                    scope.launch { app.settings.update { it.copy(notificationsExplained = true) } }
                    if (Build.VERSION.SDK_INT >= 33) permLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                }) { Text(stringResource(R.string.action_allow)) }
            },
            dismissButton = {
                TextButton(onClick = {
                    scope.launch { app.settings.update { it.copy(notificationsExplained = true) } }
                    askNotif?.invoke(); askNotif = null
                }) { Text(stringResource(R.string.action_not_now)) }
            },
        )
    }
    if (weighIn) {
        BodyEntryDialog(
            initial = null, full = false,
            onSave = { e -> scope.launch { repo.saveBody(e) } },
            onDismiss = { weighIn = false },
        )
    }
}
