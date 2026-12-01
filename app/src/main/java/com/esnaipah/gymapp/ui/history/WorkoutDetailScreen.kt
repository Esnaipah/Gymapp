@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)

package com.esnaipah.gymapp.ui.history

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import com.esnaipah.gymapp.R
import com.esnaipah.gymapp.data.db.WorkoutSetEntity
import com.esnaipah.gymapp.data.toLogged
import com.esnaipah.gymapp.domain.Calc
import com.esnaipah.gymapp.ui.LocalApp
import com.esnaipah.gymapp.ui.LocalSnackbar
import com.esnaipah.gymapp.ui.components.ConfirmDialog
import com.esnaipah.gymapp.ui.components.FlatCard
import com.esnaipah.gymapp.ui.components.ScreenScaffold
import com.esnaipah.gymapp.ui.components.StatItem
import com.esnaipah.gymapp.ui.components.TextDialog
import com.esnaipah.gymapp.ui.components.fmtDate
import com.esnaipah.gymapp.ui.components.fmtDuration
import com.esnaipah.gymapp.ui.components.fmtKg
import com.esnaipah.gymapp.ui.components.fmtVolume
import com.esnaipah.gymapp.ui.components.isSpanish
import com.esnaipah.gymapp.ui.components.targetLabel
import com.esnaipah.gymapp.ui.theme.Numbers
import com.esnaipah.gymapp.ui.undo
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId

/** Detall d'un entrenament passat: es pot editar qualsevol sèrie, afegir-ne o esborrar-ne. */
@Composable
fun WorkoutDetailScreen(nav: NavHostController, workoutId: Long) {
    val app = LocalApp.current
    val repo = app.repo
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbar = LocalSnackbar.current
    val spanish = isSpanish()
    val tree by remember { repo.workoutTree(workoutId) }.collectAsStateWithLifecycle(null)
    val exercises by repo.exercises.collectAsStateWithLifecycle(emptyList())
    var editSet by remember { mutableStateOf<WorkoutSetEntity?>(null) }
    var editNotes by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }

    val t = tree
    ScreenScaffold(
        title = t?.workout?.dayName ?: "",
        onBack = { nav.popBackStack() },
        actions = { IconButton(onClick = { confirmDelete = true }) { Icon(Icons.Filled.Delete, stringResource(R.string.action_delete)) } },
    ) { pad ->
        if (t == null) return@ScreenScaffold
        val w = t.workout
        val date = Instant.ofEpochMilli(w.startedAt).atZone(ZoneId.systemDefault()).toLocalDate()
        val all = t.exercises.flatMap { e -> e.sets.map { it.toLogged() } }
        LazyColumn(Modifier.fillMaxSize().padding(pad), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            item {
                Text(fmtDate(date, "EEEE d MMMM yyyy").replaceFirstChar { it.uppercase() }, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(8.dp))
                FlatCard {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        StatItem(stringResource(R.string.stat_duration), w.endedAt?.let { fmtDuration(it - w.startedAt) } ?: "–")
                        StatItem(stringResource(R.string.stat_volume), fmtVolume(Calc.volume(all)))
                        StatItem(stringResource(R.string.stat_energy), w.energy?.toString() ?: "–")
                        StatItem(stringResource(R.string.stat_effort), w.effort?.toString() ?: "–")
                    }
                }
                TextButton(onClick = { editNotes = true }) {
                    Text(if (w.notes.isBlank()) stringResource(R.string.add_notes) else "“${w.notes}”")
                }
            }
            items(t.exercises, key = { it.wex.id }) { e ->
                FlatCard {
                    Column {
                        Text(exercises.firstOrNull { it.id == e.wex.exerciseId }?.name(spanish) ?: "?", style = MaterialTheme.typography.titleMedium)
                        if (e.wex.note.isNotBlank()) Text(e.wex.note, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        var n = 0
                        e.sets.forEach { s ->
                            Row(
                                Modifier.fillMaxWidth().heightIn(min = 48.dp).combinedClickable(
                                    onClick = { editSet = s },
                                    onLongClick = {
                                        scope.launch {
                                            repo.deleteSet(s)
                                            if (snackbar.undo(ctx.getString(R.string.set_deleted), ctx.getString(R.string.action_undo))) repo.restoreSet(s)
                                        }
                                    },
                                ),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(if (s.warmup) stringResource(R.string.warmup_short) else (++n).toString(), modifier = Modifier.width(32.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text("${fmtKg(s.weight)} kg × ${s.reps}", style = MaterialTheme.typography.bodyLarge.merge(Numbers), modifier = Modifier.weight(1f))
                                Text(
                                    listOfNotNull(s.target()?.let { targetLabel(it) }, s.rir?.let { "RIR ${fmtKg(it.toDouble())}" }).joinToString(" · "),
                                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        TextButton(onClick = { scope.launch { val id = repo.addSet(e.wex.id); repo.workoutTreeNow(workoutId)?.exercises?.flatMap { it.sets }?.firstOrNull { it.id == id }?.let { repo.updateSet(it.copy(done = true)) } } }) {
                            Icon(Icons.Filled.Add, null); Spacer(Modifier.width(6.dp)); Text(stringResource(R.string.action_add_set))
                        }
                    }
                }
            }
            item { Text(stringResource(R.string.edit_hint), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
    }

    editSet?.let { s -> SetEditDialog(s, onSave = { scope.launch { repo.updateSet(it) } }, onDismiss = { editSet = null }) }
    if (editNotes && t != null) TextDialog(
        stringResource(R.string.notes), t.workout.notes,
        onDone = { v -> scope.launch { repo.updateWorkout(t.workout.copy(notes = v)) } },
        onDismiss = { editNotes = false }, singleLine = false,
    )
    if (confirmDelete) ConfirmDialog(
        title = stringResource(R.string.delete_workout_title),
        text = stringResource(R.string.delete_workout_text),
        confirm = stringResource(R.string.action_delete),
        onConfirm = {
            scope.launch {
                val backup = repo.deleteWorkout(workoutId)
                nav.popBackStack()
                if (backup != null && snackbar.undo(ctx.getString(R.string.workout_deleted), ctx.getString(R.string.action_undo))) repo.restoreWorkout(backup)
            }
        },
        onDismiss = { confirmDelete = false },
    )
}

/** Editar pes, repeticions i RIR d'una sèrie. */
@Composable
fun SetEditDialog(set: WorkoutSetEntity, onSave: (WorkoutSetEntity) -> Unit, onDismiss: () -> Unit) {
    var w by rememberSaveable { mutableStateOf(fmtKg(set.weight)) }
    var r by rememberSaveable { mutableStateOf(set.reps.toString()) }
    var rir by rememberSaveable { mutableStateOf(set.rir?.let { fmtKg(it.toDouble()) } ?: "") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.edit_set)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(w, { w = it }, label = { Text(stringResource(R.string.weight_kg)) }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
                OutlinedTextField(r, { r = it }, label = { Text(stringResource(R.string.reps)) }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
                OutlinedTextField(rir, { rir = it }, label = { Text("RIR") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal))
            }
        },
        confirmButton = {
            TextButton(onClick = {
                onSave(
                    set.copy(
                        weight = w.replace(',', '.').toDoubleOrNull() ?: set.weight,
                        reps = r.toIntOrNull() ?: set.reps,
                        rir = rir.replace(',', '.').toFloatOrNull(),
                    )
                )
                onDismiss()
            }) { Text(stringResource(R.string.action_save)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}
