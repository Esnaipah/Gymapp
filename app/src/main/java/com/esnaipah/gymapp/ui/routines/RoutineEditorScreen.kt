@file:OptIn(ExperimentalMaterial3Api::class)

package com.esnaipah.gymapp.ui.routines

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavHostController
import com.esnaipah.gymapp.GymApp
import com.esnaipah.gymapp.R
import com.esnaipah.gymapp.data.EditDay
import com.esnaipah.gymapp.data.EditExercise
import com.esnaipah.gymapp.data.EditRoutine
import com.esnaipah.gymapp.data.toEdit
import com.esnaipah.gymapp.domain.RepTargetParser
import com.esnaipah.gymapp.domain.RoutineText
import com.esnaipah.gymapp.domain.SetTarget
import com.esnaipah.gymapp.domain.TargetKind
import com.esnaipah.gymapp.ui.LocalApp
import com.esnaipah.gymapp.ui.components.ConfirmDialog
import com.esnaipah.gymapp.ui.components.ExercisePickerDialog
import com.esnaipah.gymapp.ui.components.ScreenScaffold
import com.esnaipah.gymapp.ui.components.TextDialog
import com.esnaipah.gymapp.ui.components.fmtClock
import com.esnaipah.gymapp.ui.components.fmtKg
import com.esnaipah.gymapp.ui.components.isSpanish
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch

/** Manté la rutina en edició (sobreviu a girar la pantalla). */
class RoutineEditorViewModel(private val app: GymApp, private val routineId: Long, defaultDays: List<String>) : ViewModel() {
    val state = MutableStateFlow<EditRoutine?>(null)
    var dirty = false
        private set

    init {
        viewModelScope.launch {
            state.value = if (routineId == 0L) {
                EditRoutine(name = "", days = defaultDays.map { EditDay(it, emptyList()) })
            } else app.repo.routineTree(routineId)?.toEdit()
        }
    }

    fun update(f: (EditRoutine) -> EditRoutine) {
        state.value = state.value?.let(f)
        dirty = true
    }

    fun updateDay(i: Int, f: (EditDay) -> EditDay) = update { r -> r.copy(days = r.days.mapIndexed { j, d -> if (j == i) f(d) else d }) }

    fun save(fallbackName: String, onDone: () -> Unit) {
        val r = state.value ?: return
        viewModelScope.launch {
            app.repo.saveRoutine(r.copy(name = r.name.ifBlank { fallbackName }))
            dirty = false
            onDone()
        }
    }
}

private fun <T> List<T>.move(i: Int, delta: Int): List<T> {
    val j = i + delta
    if (j !in indices) return this
    val m = toMutableList(); val t = m[i]; m[i] = m[j]; m[j] = t
    return m
}

@Composable
fun RoutineEditorScreen(nav: NavHostController, routineId: Long) {
    val app = LocalApp.current
    val ctx = LocalContext.current
    val spanish = isSpanish()
    val settings by app.settings.flow.collectAsStateWithLifecycle(null)
    val s = settings ?: return
    val defaults = remember(s.daysPerWeek) {
        if (s.daysPerWeek == 3) listOf(ctx.getString(R.string.day_legs), ctx.getString(R.string.day_upper), ctx.getString(R.string.day_full))
        else List(s.daysPerWeek) { ctx.getString(R.string.day_n, it + 1) }
    }
    val vm: RoutineEditorViewModel = viewModel(key = "routine$routineId") { RoutineEditorViewModel(app, routineId, defaults) }
    val routine by vm.state.collectAsStateWithLifecycle()
    val exercises by app.repo.exercises.collectAsStateWithLifecycle(emptyList())
    val names = remember(exercises, spanish) { exercises.associate { it.id to it.name(spanish) } }
    val scope = rememberCoroutineScope()

    var addTo by remember { mutableStateOf<Int?>(null) }
    var editEx by remember { mutableStateOf<Pair<Int, Int>?>(null) }
    var renameDay by remember { mutableStateOf<Int?>(null) }
    var confirmLeave by remember { mutableStateOf(false) }
    val fallback = stringResource(R.string.routine_default_name)

    fun back() { if (vm.dirty) confirmLeave = true else nav.popBackStack() }
    BackHandler { back() }

    ScreenScaffold(
        title = stringResource(if (routineId == 0L) R.string.routine_new else R.string.routine_edit),
        onBack = { back() },
        actions = { TextButton(onClick = { vm.save(fallback) { nav.popBackStack() } }) { Text(stringResource(R.string.action_save)) } },
    ) { pad ->
        val r = routine ?: return@ScreenScaffold
        LazyColumn(Modifier.fillMaxSize().padding(pad), contentPadding = PaddingValues(16.dp)) {
            item {
                OutlinedTextField(
                    value = r.name, onValueChange = { v -> vm.update { it.copy(name = v) } },
                    label = { Text(stringResource(R.string.field_routine_name)) }, placeholder = { Text(fallback) },
                    singleLine = true, modifier = Modifier.fillMaxWidth(),
                )
                Spacer(Modifier.height(8.dp))
            }
            r.days.forEachIndexed { di, d ->
                item(key = "day$di") {
                    var menu by remember { mutableStateOf(false) }
                    Row(Modifier.fillMaxWidth().padding(top = 20.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(d.name, style = MaterialTheme.typography.headlineSmall, modifier = Modifier.weight(1f).clickable { renameDay = di })
                        Box {
                            IconButton(onClick = { menu = true }, modifier = Modifier.size(48.dp)) { Icon(Icons.Filled.MoreVert, stringResource(R.string.more_options)) }
                            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                                DropdownMenuItem(text = { Text(stringResource(R.string.action_rename)) }, onClick = { menu = false; renameDay = di })
                                DropdownMenuItem(text = { Text(stringResource(R.string.action_move_up)) }, onClick = { menu = false; vm.update { it.copy(days = it.days.move(di, -1)) } })
                                DropdownMenuItem(text = { Text(stringResource(R.string.action_move_down)) }, onClick = { menu = false; vm.update { it.copy(days = it.days.move(di, 1)) } })
                                DropdownMenuItem(text = { Text(stringResource(R.string.action_delete)) }, onClick = {
                                    menu = false; vm.update { it.copy(days = it.days.filterIndexed { j, _ -> j != di }) }
                                })
                            }
                        }
                    }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                }
                itemsIndexed(d.exercises, key = { ei, _ -> "d${di}e$ei" }) { ei, e ->
                    var menu by remember { mutableStateOf(false) }
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = 56.dp).clickable { editEx = di to ei }.padding(vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(names[e.exerciseId] ?: "?", style = MaterialTheme.typography.bodyLarge)
                            val rir = e.sets.firstNotNullOfOrNull { it.rir }
                            Text(
                                RoutineText.setsLabel(e.sets) + (rir?.let { " · RIR ${fmtKg(it.toDouble())}" } ?: "") + " · " + fmtClock(e.restSec.toLong()),
                                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Box {
                            IconButton(onClick = { menu = true }, modifier = Modifier.size(48.dp)) { Icon(Icons.Filled.MoreVert, stringResource(R.string.more_options)) }
                            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                                DropdownMenuItem(text = { Text(stringResource(R.string.action_edit)) }, onClick = { menu = false; editEx = di to ei })
                                DropdownMenuItem(text = { Text(stringResource(R.string.action_move_up)) }, onClick = { menu = false; vm.updateDay(di) { it.copy(exercises = it.exercises.move(ei, -1)) } })
                                DropdownMenuItem(text = { Text(stringResource(R.string.action_move_down)) }, onClick = { menu = false; vm.updateDay(di) { it.copy(exercises = it.exercises.move(ei, 1)) } })
                                DropdownMenuItem(text = { Text(stringResource(R.string.action_delete)) }, onClick = {
                                    menu = false; vm.updateDay(di) { it.copy(exercises = it.exercises.filterIndexed { j, _ -> j != ei }) }
                                })
                            }
                        }
                    }
                }
                item(key = "add$di") {
                    TextButton(onClick = { addTo = di }, modifier = Modifier.heightIn(min = 48.dp)) {
                        Icon(Icons.Filled.Add, null); Spacer(Modifier.width(6.dp)); Text(stringResource(R.string.action_add_exercise))
                    }
                }
            }
            item {
                Spacer(Modifier.height(16.dp))
                OutlinedButton(
                    onClick = { vm.update { it.copy(days = it.days + EditDay(ctx.getString(R.string.day_n, it.days.size + 1), emptyList())) } },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp),
                ) { Text(stringResource(R.string.action_add_day)) }
                Spacer(Modifier.height(32.dp))
            }
        }
    }

    addTo?.let { di ->
        ExercisePickerDialog(
            exercises = exercises,
            title = stringResource(R.string.action_add_exercise),
            onCreate = { n, m, e ->
                scope.launch {
                    val id = app.repo.addExercise(n, m.name, e.name)
                    vm.updateDay(di) { it.copy(exercises = it.exercises + newExercise(id, s.defaultRestSec)) }
                }
                addTo = null
            },
            onPick = { ex -> vm.updateDay(di) { it.copy(exercises = it.exercises + newExercise(ex.id, s.defaultRestSec)) }; addTo = null },
            onDismiss = { addTo = null },
        )
    }
    editEx?.let { (di, ei) ->
        val e = routine?.days?.getOrNull(di)?.exercises?.getOrNull(ei)
        if (e == null) editEx = null else ExerciseTargetDialog(
            title = names[e.exerciseId] ?: "",
            initial = e,
            onSave = { updated -> vm.updateDay(di) { d -> d.copy(exercises = d.exercises.mapIndexed { j, x -> if (j == ei) updated else x }) } },
            onDismiss = { editEx = null },
        )
    }
    renameDay?.let { di ->
        TextDialog(
            stringResource(R.string.action_rename), routine?.days?.getOrNull(di)?.name ?: "",
            onDone = { v -> if (v.isNotBlank()) vm.updateDay(di) { it.copy(name = v) } },
            onDismiss = { renameDay = null },
        )
    }
    if (confirmLeave) ConfirmDialog(
        title = stringResource(R.string.unsaved_title), text = stringResource(R.string.unsaved_text),
        confirm = stringResource(R.string.action_discard), onConfirm = { nav.popBackStack() }, onDismiss = { confirmLeave = false },
    )
}

private fun newExercise(id: Long, rest: Int) =
    EditExercise(id, rest, "", List(3) { SetTarget(TargetKind.REPS, 8, 12, 2f) })

/**
 * Editar objectius d'un exercici: sèries, repeticions (rang o llista per sèrie), RIR, descans i nota.
 * Exemple de llista: "6-9, 6-9, 12-15".
 */
@Composable
fun ExerciseTargetDialog(title: String, initial: EditExercise, onSave: (EditExercise) -> Unit, onDismiss: () -> Unit) {
    val allSame = initial.sets.map { it.copy(rir = null) }.distinct().size <= 1
    var count by rememberSaveable { mutableStateOf(initial.sets.size.coerceAtLeast(1).toString()) }
    var reps by rememberSaveable {
        mutableStateOf(
            if (allSame) initial.sets.firstOrNull()?.let { RoutineText.setsLabel(listOf(it)).removePrefix("1x") } ?: "8-12"
            else RoutineText.setsLabel(initial.sets)
        )
    }
    var rir by rememberSaveable { mutableStateOf(initial.sets.firstNotNullOfOrNull { it.rir }?.let { fmtKg(it.toDouble()) } ?: "") }
    var rest by rememberSaveable { mutableStateOf(initial.restSec.toString()) }
    var note by rememberSaveable { mutableStateOf(initial.note) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                val isList = reps.contains(',')
                if (!isList) OutlinedTextField(
                    count, { count = it }, label = { Text(stringResource(R.string.field_sets)) }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                )
                OutlinedTextField(
                    reps, { reps = it }, label = { Text(stringResource(R.string.field_reps)) }, singleLine = true,
                    supportingText = { Text(stringResource(R.string.field_reps_help)) },
                )
                OutlinedTextField(
                    rir, { rir = it }, label = { Text(stringResource(R.string.field_rir)) }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                )
                OutlinedTextField(
                    rest, { rest = it }, label = { Text(stringResource(R.string.field_rest)) }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                )
                OutlinedTextField(note, { note = it }, label = { Text(stringResource(R.string.field_note)) })
            }
        },
        confirmButton = {
            TextButton(onClick = {
                val rirV = rir.replace(',', '.').toFloatOrNull()
                val targets: List<SetTarget> = if (reps.contains(',')) {
                    reps.split(',').mapNotNull { RepTargetParser.parse(it.trim(), rirV) }
                } else {
                    val t = RepTargetParser.parse(reps.trim(), rirV) ?: SetTarget(TargetKind.REPS, 8, 12, rirV)
                    List(count.toIntOrNull()?.coerceIn(1, 12) ?: 3) { t }
                }
                onSave(initial.copy(sets = targets.ifEmpty { initial.sets }, restSec = rest.toIntOrNull() ?: initial.restSec, note = note.trim()))
                onDismiss()
            }) { Text(stringResource(R.string.action_save)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}
