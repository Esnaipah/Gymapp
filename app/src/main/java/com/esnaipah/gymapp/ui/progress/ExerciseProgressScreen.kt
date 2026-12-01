@file:OptIn(ExperimentalMaterial3Api::class)

package com.esnaipah.gymapp.ui.progress

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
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
import com.esnaipah.gymapp.data.db.ExerciseEntity
import com.esnaipah.gymapp.domain.Calc
import com.esnaipah.gymapp.domain.Equipment
import com.esnaipah.gymapp.domain.MuscleGroup
import com.esnaipah.gymapp.ui.LocalApp
import com.esnaipah.gymapp.ui.Routes
import com.esnaipah.gymapp.ui.components.ExerciseFormDialog
import com.esnaipah.gymapp.ui.components.FlatCard
import com.esnaipah.gymapp.ui.components.LineChart
import com.esnaipah.gymapp.ui.components.ScreenScaffold
import com.esnaipah.gymapp.ui.components.SectionLabel
import com.esnaipah.gymapp.ui.components.StatItem
import com.esnaipah.gymapp.ui.components.equipmentLabel
import com.esnaipah.gymapp.ui.components.fmtDate
import com.esnaipah.gymapp.ui.components.fmtKg
import com.esnaipah.gymapp.ui.components.fmtVolume
import com.esnaipah.gymapp.ui.components.isSpanish
import com.esnaipah.gymapp.ui.components.muscleLabel
import com.esnaipah.gymapp.ui.theme.Numbers
import kotlinx.coroutines.launch

/** Progrés d'un exercici: gràfica (pes màxim, volum o 1RM estimat), rècords i últimes sessions. */
@Composable
fun ExerciseProgressScreen(nav: NavHostController, exerciseId: Long) {
    val app = LocalApp.current
    val scope = rememberCoroutineScope()
    val spanish = isSpanish()
    var exercise by remember { mutableStateOf<ExerciseEntity?>(null) }
    val sessions by remember { app.repo.exerciseSessions(exerciseId) }.collectAsStateWithLifecycle(emptyList())
    var metric by rememberSaveable { mutableStateOf(0) }
    var editing by remember { mutableStateOf(false) }
    LaunchedEffect(exerciseId, editing) { exercise = app.repo.exercise(exerciseId) }

    val withWork = sessions.filter { it.working.isNotEmpty() }
    val records = remember(sessions) { Calc.records(sessions) }

    ScreenScaffold(
        title = exercise?.name(spanish) ?: "",
        onBack = { nav.popBackStack() },
        actions = { IconButton(onClick = { editing = true }) { Icon(Icons.Filled.Edit, stringResource(R.string.action_edit)) } },
    ) { pad ->
        LazyColumn(Modifier.fillMaxSize().padding(pad), contentPadding = PaddingValues(16.dp)) {
            item {
                exercise?.let {
                    Text(
                        muscleLabel(MuscleGroup.of(it.muscle)) + " · " + equipmentLabel(Equipment.of(it.equipment)),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Spacer(Modifier.height(12.dp))
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                    val labels = listOf(R.string.metric_max_weight, R.string.metric_volume, R.string.metric_e1rm)
                    labels.forEachIndexed { i, l ->
                        SegmentedButton(selected = metric == i, onClick = { metric = i }, shape = SegmentedButtonDefaults.itemShape(i, labels.size)) {
                            Text(stringResource(l), maxLines = 1)
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
                val points = withWork.map { s ->
                    s.date to when (metric) {
                        0 -> Calc.sessionMaxWeight(s.sets)
                        1 -> Calc.volume(s.sets)
                        else -> Calc.sessionBestE1rm(s.sets)
                    }
                }
                LineChart(
                    points,
                    valueFormat = { if (metric == 1) fmtVolume(it) else fmtKg(it) + " kg" },
                    description = stringResource(R.string.chart_description),
                )
            }
            item {
                SectionLabel(stringResource(R.string.records_title))
                FlatCard {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        StatItem(stringResource(R.string.metric_max_weight), if (records.maxWeight > 0) "${fmtKg(records.maxWeight)}×${records.maxWeightReps}" else "–")
                        StatItem(stringResource(R.string.metric_e1rm), if (records.bestE1rm > 0) fmtKg(Math.round(records.bestE1rm * 2) / 2.0) else "–")
                        StatItem(stringResource(R.string.metric_volume), if (records.bestVolume > 0) fmtVolume(records.bestVolume) else "–")
                    }
                }
                SectionLabel(stringResource(R.string.last_sessions))
                if (withWork.isEmpty()) Text(stringResource(R.string.progress_no_sessions), color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            items(withWork.reversed().take(30), key = { it.workoutId }) { s ->
                Column(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
                    Text(fmtDate(s.date, "EEE d MMM yyyy"), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(
                        s.working.joinToString("   ") { "${fmtKg(it.weight)}×${it.reps}" + (it.rir?.let { r -> " @${fmtKg(r.toDouble())}" } ?: "") },
                        style = MaterialTheme.typography.bodyLarge.merge(Numbers),
                    )
                }
            }
            item {
                Spacer(Modifier.height(8.dp))
                androidx.compose.material3.TextButton(onClick = { nav.navigate(Routes.HISTORY) }) { Text(stringResource(R.string.see_history)) }
            }
        }
    }

    val e = exercise
    if (editing && e != null) ExerciseFormDialog(
        initialName = e.name(spanish), initialMuscle = MuscleGroup.of(e.muscle), initialEquipment = Equipment.of(e.equipment),
        onSave = { n, m, eq ->
            scope.launch {
                val renamed = if (spanish) e.copy(nameEs = n) else e.copy(nameCa = n)
                app.repo.updateExercise(renamed.copy(muscle = m.name, equipment = eq.name))
                editing = false
            }
        },
        onDismiss = { editing = false },
    )
}
