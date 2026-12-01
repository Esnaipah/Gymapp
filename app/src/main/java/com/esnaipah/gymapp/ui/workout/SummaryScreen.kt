@file:OptIn(ExperimentalMaterial3Api::class)

package com.esnaipah.gymapp.ui.workout

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import com.esnaipah.gymapp.R
import com.esnaipah.gymapp.data.WorkoutTree
import com.esnaipah.gymapp.data.toLogged
import com.esnaipah.gymapp.domain.Calc
import com.esnaipah.gymapp.domain.RecordType
import com.esnaipah.gymapp.ui.LocalApp
import com.esnaipah.gymapp.ui.Routes
import com.esnaipah.gymapp.ui.components.FlatCard
import com.esnaipah.gymapp.ui.components.ScreenScaffold
import com.esnaipah.gymapp.ui.components.SectionLabel
import com.esnaipah.gymapp.ui.components.StatItem
import com.esnaipah.gymapp.ui.components.fmtDuration
import com.esnaipah.gymapp.ui.components.fmtVolume
import com.esnaipah.gymapp.ui.components.isSpanish
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId

/** Un rècord aconseguit en aquest entrenament. */
data class AchievedRecord(val exerciseId: Long, val types: List<RecordType>)

/** Rècords de cada exercici d'un entrenament respecte del seu historial anterior. */
suspend fun computeRecords(repo: com.esnaipah.gymapp.data.Repository, t: WorkoutTree): List<AchievedRecord> {
    val date = Instant.ofEpochMilli(t.workout.startedAt).atZone(ZoneId.systemDefault()).toLocalDate()
    return t.exercises.mapNotNull { w ->
        val previous = repo.exerciseSessionsNow(w.wex.exerciseId, t.workout.id).filter { it.date <= date && it.workoutId != t.workout.id }
        val types = Calc.newRecords(previous, w.sets.map { it.toLogged() })
        if (types.isEmpty()) null else AchievedRecord(w.wex.exerciseId, types)
    }
}

@Composable
fun recordLabel(t: RecordType): String = stringResource(
    when (t) {
        RecordType.MAX_WEIGHT -> R.string.record_weight
        RecordType.E1RM -> R.string.record_e1rm
        RecordType.VOLUME -> R.string.record_volume
        RecordType.REPS_AT_WEIGHT -> R.string.record_reps
    }
)

@Composable
fun SummaryScreen(nav: NavHostController, workoutId: Long) {
    val app = LocalApp.current
    val repo = app.repo
    val scope = rememberCoroutineScope()
    val spanish = isSpanish()
    val tree by remember { repo.workoutTree(workoutId) }.collectAsStateWithLifecycle(null)
    val exercises by repo.exercises.collectAsStateWithLifecycle(emptyList())
    var records by remember { mutableStateOf<List<AchievedRecord>>(emptyList()) }
    var notes by rememberSaveable { mutableStateOf<String?>(null) }
    var effort by rememberSaveable { mutableStateOf<Int?>(null) }

    val t = tree
    LaunchedEffect(t?.workout?.id, t?.exercises?.size) {
        if (t != null) {
            records = computeRecords(repo, t)
            if (notes == null) notes = t.workout.notes
            if (effort == null) effort = t.workout.effort
        }
    }

    fun close() {
        val w = t?.workout
        if (w != null) scope.launch { repo.updateWorkout(w.copy(notes = notes.orEmpty(), effort = effort)) }
        nav.navigate(Routes.TODAY) { popUpTo(Routes.TODAY) { inclusive = true } }
    }

    ScreenScaffold(title = stringResource(R.string.summary_title), onBack = { close() }) { pad ->
        if (t == null) return@ScreenScaffold
        val sets = t.exercises.flatMap { w -> w.sets.map { it.toLogged() } }
        val duration = (t.workout.endedAt ?: System.currentTimeMillis()) - t.workout.startedAt
        LazyColumn(Modifier.fillMaxSize().padding(pad), contentPadding = PaddingValues(20.dp)) {
            item {
                Text(t.workout.dayName, style = MaterialTheme.typography.headlineMedium)
                Spacer(Modifier.height(16.dp))
                FlatCard {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        StatItem(stringResource(R.string.stat_duration), fmtDuration(duration))
                        StatItem(stringResource(R.string.stat_volume), fmtVolume(Calc.volume(sets)))
                        StatItem(stringResource(R.string.stat_sets), sets.count { it.done && !it.warmup }.toString())
                    }
                }
            }
            item {
                SectionLabel(stringResource(R.string.records_title))
                if (records.isEmpty()) Text(stringResource(R.string.records_none), color = MaterialTheme.colorScheme.onSurfaceVariant)
                records.forEach { r ->
                    val n = exercises.firstOrNull { it.id == r.exerciseId }?.name(spanish) ?: "?"
                    Text("★ $n", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.secondary)
                    Text(r.types.map { recordLabel(it) }.joinToString(" · "), style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(bottom = 8.dp))
                }
            }
            item {
                SectionLabel(stringResource(R.string.effort_question))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items((1..10).toList()) { v ->
                        FilterChip(selected = effort == v, onClick = { effort = if (effort == v) null else v }, label = { Text("$v") }, modifier = Modifier.heightIn(min = 48.dp))
                    }
                }
                SectionLabel(stringResource(R.string.notes))
                OutlinedTextField(
                    value = notes.orEmpty(), onValueChange = { notes = it },
                    placeholder = { Text(stringResource(R.string.notes_hint)) },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 100.dp),
                )
                Spacer(Modifier.height(24.dp))
                Button(onClick = { close() }, modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)) { Text(stringResource(R.string.action_save)) }
                Spacer(Modifier.height(24.dp))
            }
        }
    }
}
