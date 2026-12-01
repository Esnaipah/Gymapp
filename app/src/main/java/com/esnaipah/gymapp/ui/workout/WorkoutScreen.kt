@file:OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)

package com.esnaipah.gymapp.ui.workout

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.view.WindowManager
import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavHostController
import com.esnaipah.gymapp.R
import com.esnaipah.gymapp.data.TimerMode
import com.esnaipah.gymapp.data.WexTree
import com.esnaipah.gymapp.data.db.WorkoutSetEntity
import com.esnaipah.gymapp.domain.Suggestion
import com.esnaipah.gymapp.domain.TargetKind
import com.esnaipah.gymapp.timer.RestTimer
import com.esnaipah.gymapp.ui.LocalApp
import com.esnaipah.gymapp.ui.LocalSnackbar
import com.esnaipah.gymapp.ui.Routes
import com.esnaipah.gymapp.ui.components.AppIcons
import com.esnaipah.gymapp.ui.components.ConfirmDialog
import com.esnaipah.gymapp.ui.components.ExercisePickerDialog
import com.esnaipah.gymapp.ui.components.NumberDialog
import com.esnaipah.gymapp.ui.components.ScreenScaffold
import com.esnaipah.gymapp.ui.components.SetDots
import com.esnaipah.gymapp.ui.components.Stepper
import com.esnaipah.gymapp.ui.components.TextDialog
import com.esnaipah.gymapp.ui.components.fmtClock
import com.esnaipah.gymapp.ui.components.fmtDate
import com.esnaipah.gymapp.ui.components.fmtKg
import com.esnaipah.gymapp.ui.components.isSpanish
import com.esnaipah.gymapp.ui.components.reduceMotion
import com.esnaipah.gymapp.ui.components.targetLabel
import com.esnaipah.gymapp.ui.theme.Numbers
import com.esnaipah.gymapp.ui.undo
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private fun Context.findActivity(): Activity? {
    var c: Context? = this
    while (c is ContextWrapper) {
        if (c is Activity) return c
        c = c.baseContext
    }
    return null
}

/** Què s'està editant amb un diàleg numèric. */
private sealed interface NumberEdit {
    data class Weight(val set: WorkoutSetEntity) : NumberEdit
    data class Reps(val set: WorkoutSetEntity) : NumberEdit
}

@Composable
fun WorkoutScreen(nav: NavHostController, workoutId: Long) {
    val app = LocalApp.current
    val vm: WorkoutViewModel = viewModel(key = "workout$workoutId") { WorkoutViewModel(app, workoutId) }
    val tree by vm.tree.collectAsStateWithLifecycle()
    val exercises by vm.exercises.collectAsStateWithLifecycle()
    val settings by vm.settings.collectAsStateWithLifecycle()
    val last by vm.last.collectAsStateWithLifecycle()
    val selected by vm.selectedSet.collectAsStateWithLifecycle()
    val expandedId by vm.expanded.collectAsStateWithLifecycle()
    val rest by RestTimer.state.collectAsStateWithLifecycle()
    val spanish = isSpanish()
    val snackbar = LocalSnackbar.current
    val scope = rememberCoroutineScope()
    val ctx = LocalContext.current
    val haptics = LocalHapticFeedback.current
    val reduce = reduceMotion()

    var menuOpen by remember { mutableStateOf(false) }
    var confirmFinish by remember { mutableStateOf(false) }
    var confirmDiscard by remember { mutableStateOf(false) }
    var picker by remember { mutableStateOf<WexTree?>(null) }     // substituir
    var adding by remember { mutableStateOf(false) }               // afegir exercici
    var noteFor by remember { mutableStateOf<WexTree?>(null) }
    var numberEdit by remember { mutableStateOf<NumberEdit?>(null) }
    var energyDismissed by remember { mutableStateOf(false) }

    // Pantalla encesa durant l'entrenament (desactivable a Ajustos)
    DisposableEffect(settings.keepScreenOn) {
        val window = ctx.findActivity()?.window
        if (settings.keepScreenOn) window?.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        onDispose { window?.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) }
    }

    val t = tree
    // L'entrenament ja no existeix (descartat) o s'ha acabat
    LaunchedEffect(t?.workout?.status) {
        if (t != null && t.workout.status == "DONE") nav.navigate(Routes.summary(workoutId)) { popUpTo(Routes.TODAY) }
    }
    if (t == null) {
        Box(Modifier.fillMaxSize())
        return
    }

    val elapsed by produceState(0L, t.workout.startedAt) {
        while (true) { value = (System.currentTimeMillis() - t.workout.startedAt) / 1000; delay(1000) }
    }

    fun name(w: WexTree) = exercises[w.wex.exerciseId]?.name(spanish) ?: "…"
    val current = t.exercises.firstOrNull { it.wex.id == expandedId }
        ?: t.exercises.firstOrNull { w -> w.sets.any { !it.done } }
        ?: t.exercises.lastOrNull()
    val pendingCount = t.exercises.sumOf { w -> w.sets.count { !it.done && !it.warmup } }
    val listState = rememberLazyListState()

    BackHandler { nav.popBackStack(Routes.TODAY, inclusive = false).let { if (!it) nav.navigate(Routes.TODAY) } }

    ScreenScaffold(
        title = t.workout.dayName,
        onBack = { if (!nav.popBackStack(Routes.TODAY, inclusive = false)) nav.navigate(Routes.TODAY) },
        actions = {
            Text(fmtClock(elapsed), style = MaterialTheme.typography.titleMedium.merge(Numbers), modifier = Modifier.padding(end = 8.dp))
            TextButton(onClick = { if (pendingCount > 0) confirmFinish = true else vm.finish { } }) {
                Text(stringResource(R.string.action_finish), fontWeight = FontWeight.SemiBold)
            }
            IconButton(onClick = { menuOpen = true }) { Icon(Icons.Filled.MoreVert, stringResource(R.string.more_options)) }
            DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                DropdownMenuItem(text = { Text(stringResource(R.string.action_add_exercise)) }, onClick = { menuOpen = false; adding = true })
                DropdownMenuItem(text = { Text(stringResource(R.string.action_discard_workout)) }, onClick = { menuOpen = false; confirmDiscard = true })
            }
        },
        bottomBar = {
            RestBar(
                rest = rest,
                timerMode = settings.timerMode,
                restSec = current?.wex?.restSec ?: settings.defaultRestSec,
                onStart = { vm.startRest(it, current?.let(::name) ?: "") },
                onExtend = { RestTimer.extend(app, it) },
                onSkip = { RestTimer.skip(app) },
            )
        },
    ) { pad ->
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize().padding(pad),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (t.workout.energy == null && !energyDismissed && t.exercises.none { w -> w.sets.any { it.done } }) {
                item {
                    Column {
                        Text(stringResource(R.string.energy_question), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp), contentPadding = PaddingValues(vertical = 6.dp)) {
                            items((1..10).toList()) { v ->
                                FilterChip(selected = false, onClick = { vm.setEnergy(v) }, label = { Text("$v") }, modifier = Modifier.heightIn(min = 48.dp))
                            }
                            item { TextButton(onClick = { energyDismissed = true }) { Text(stringResource(R.string.action_skip)) } }
                        }
                    }
                }
            }
            if (t.exercises.isEmpty()) item {
                Column(Modifier.fillMaxWidth().padding(32.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(stringResource(R.string.workout_empty), color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(12.dp))
                    Button(onClick = { adding = true }, modifier = Modifier.heightIn(min = 56.dp)) { Text(stringResource(R.string.action_add_exercise)) }
                }
            }
            items(t.exercises, key = { it.wex.id }) { w ->
                val isCurrent = w.wex.id == current?.wex?.id
                val nextName = t.exercises.getOrNull(t.exercises.indexOf(w) + 1)?.let(::name)
                ExerciseCard(
                    w = w,
                    name = name(w),
                    replacedName = w.wex.replacedExerciseId?.let { exercises[it]?.name(spanish) },
                    expanded = isCurrent,
                    lastLine = last[w.wex.exerciseId]?.let { s ->
                        fmtDate(s.date, "d MMM") + " · " + s.working.joinToString("  ") { "${fmtKg(it.weight)}×${it.reps}" }
                    },
                    suggestion = if (isCurrent) vm.suggestion(w) else null,
                    selectedId = selected,
                    animate = !reduce,
                    onExpand = { vm.expanded.value = w.wex.id; vm.selectedSet.value = null },
                    onSelect = { vm.selectedSet.value = it.id },
                    onWeight = { s, sign -> vm.adjustWeight(s, sign) },
                    onReps = { s, d -> vm.adjustReps(s, d) },
                    onRir = { s, v -> vm.setRir(s, v) },
                    onEditWeight = { numberEdit = NumberEdit.Weight(it) },
                    onEditReps = { numberEdit = NumberEdit.Reps(it) },
                    onToggle = { s ->
                        if (!s.done) haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        val label = ctx.getString(R.string.rest_next, nextName ?: name(w))
                        vm.toggleDone(s, label)
                    },
                    onDeleteSet = { s ->
                        vm.deleteSet(s) { deleted ->
                            scope.launch {
                                if (snackbar.undo(ctx.getString(R.string.set_deleted), ctx.getString(R.string.action_undo))) vm.restoreSet(deleted)
                            }
                        }
                    },
                    onAddSet = { vm.addSet(w.wex.id) },
                    onApplySuggestion = { vm.applySuggestion(w, it) },
                    menu = { close ->
                        DropdownMenuItem(leadingIcon = { Icon(AppIcons.Swap, null) }, text = { Text(stringResource(R.string.action_substitute)) }, onClick = { close(); picker = w })
                        DropdownMenuItem(text = { Text(stringResource(R.string.action_add_warmup)) }, onClick = { close(); vm.addWarmup(w.wex.id) })
                        DropdownMenuItem(text = { Text(stringResource(R.string.action_note)) }, onClick = { close(); noteFor = w })
                        DropdownMenuItem(text = { Text(stringResource(R.string.action_move_up)) }, onClick = { close(); vm.move(w.wex.id, -1) })
                        DropdownMenuItem(text = { Text(stringResource(R.string.action_move_down)) }, onClick = { close(); vm.move(w.wex.id, 1) })
                        DropdownMenuItem(text = { Text(stringResource(R.string.action_remove_from_workout)) }, onClick = {
                            close()
                            vm.removeExercise(w.wex.id) { removed ->
                                scope.launch {
                                    if (snackbar.undo(ctx.getString(R.string.exercise_removed), ctx.getString(R.string.action_undo))) vm.restoreExercise(removed)
                                }
                            }
                        })
                    },
                )
            }
            if (t.exercises.isNotEmpty()) item {
                OutlinedButton(onClick = { adding = true }, modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)) {
                    Icon(Icons.Filled.Add, null); Spacer(Modifier.width(8.dp)); Text(stringResource(R.string.action_add_exercise))
                }
            }
        }
    }

    // ------------------------------------------------------------------ diàlegs
    if (confirmFinish) ConfirmDialog(
        title = stringResource(R.string.finish_title),
        text = stringResource(R.string.finish_pending, pendingCount),
        confirm = stringResource(R.string.action_finish),
        onConfirm = { vm.finish { } },
        onDismiss = { confirmFinish = false },
    )
    if (confirmDiscard) ConfirmDialog(
        title = stringResource(R.string.discard_title),
        text = stringResource(R.string.discard_text),
        confirm = stringResource(R.string.action_discard),
        onConfirm = { vm.discard { nav.navigate(Routes.TODAY) { popUpTo(Routes.TODAY) { inclusive = true } } } },
        onDismiss = { confirmDiscard = false },
    )
    picker?.let { w ->
        ExercisePickerDialog(
            exercises = exercises.values.filter { !it.archived }.toList(),
            title = stringResource(R.string.substitute_title, name(w)),
            preferredMuscle = vm.muscleOf(w),
            excludeId = w.wex.exerciseId,
            onCreate = { n, m, e -> vm.createAndSubstitute(w.wex.id, n, m, e); picker = null },
            onPick = { vm.substitute(w.wex.id, it.id); picker = null },
            onDismiss = { picker = null },
        )
    }
    if (adding) ExercisePickerDialog(
        exercises = exercises.values.filter { !it.archived }.toList(),
        title = stringResource(R.string.action_add_exercise),
        onCreate = { n, m, e -> vm.createAndAdd(n, m, e); adding = false },
        onPick = { vm.addExercise(it.id); adding = false },
        onDismiss = { adding = false },
    )
    noteFor?.let { w ->
        TextDialog(stringResource(R.string.action_note), w.wex.note, onDone = { vm.setNote(w, it) }, onDismiss = { noteFor = null }, singleLine = false)
    }
    when (val e = numberEdit) {
        is NumberEdit.Weight -> NumberDialog(stringResource(R.string.weight_kg), fmtKg(e.set.weight), true, { vm.setWeight(e.set, it) }, { numberEdit = null })
        is NumberEdit.Reps -> NumberDialog(stringResource(R.string.reps), e.set.reps.toString(), false, { vm.setReps(e.set, it.toInt()) }, { numberEdit = null })
        null -> {}
    }
}

// ------------------------------------------------------------------ targeta d'exercici

@Composable
private fun ExerciseCard(
    w: WexTree,
    name: String,
    replacedName: String?,
    expanded: Boolean,
    lastLine: String?,
    suggestion: Suggestion?,
    selectedId: Long?,
    animate: Boolean,
    onExpand: () -> Unit,
    onSelect: (WorkoutSetEntity) -> Unit,
    onWeight: (WorkoutSetEntity, Int) -> Unit,
    onReps: (WorkoutSetEntity, Int) -> Unit,
    onRir: (WorkoutSetEntity, Float?) -> Unit,
    onEditWeight: (WorkoutSetEntity) -> Unit,
    onEditReps: (WorkoutSetEntity) -> Unit,
    onToggle: (WorkoutSetEntity) -> Unit,
    onDeleteSet: (WorkoutSetEntity) -> Unit,
    onAddSet: () -> Unit,
    onApplySuggestion: (Suggestion) -> Unit,
    menu: @Composable (close: () -> Unit) -> Unit,
) {
    val working = w.sets.filter { !it.warmup }
    val doneWorking = working.count { it.done }
    var menuOpen by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(20.dp)
    val mod = Modifier.fillMaxWidth().let { if (animate) it.animateContentSize() else it }

    Surface(
        onClick = { if (!expanded) onExpand() },
        shape = shape,
        color = if (expanded) MaterialTheme.colorScheme.surfaceContainerLowest else MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = mod.then(if (expanded) Modifier.border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape) else Modifier),
    ) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(name, style = if (expanded) MaterialTheme.typography.titleLarge else MaterialTheme.typography.titleMedium)
                    val firstTarget = working.firstOrNull()?.target()
                    val sub = buildList {
                        add("${working.size} × ${targetLabel(firstTarget)}")
                        firstTarget?.rir?.let { add("RIR ${fmtKg(it.toDouble())}") }
                        add(fmtClock(w.wex.restSec.toLong()))
                    }.joinToString(" · ")
                    Text(sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (!expanded) {
                    SetDots(total = working.size, done = doneWorking)
                } else {
                    Box {
                        IconButton(onClick = { menuOpen = true }, modifier = Modifier.size(48.dp)) { Icon(Icons.Filled.MoreVert, stringResource(R.string.more_options)) }
                        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) { menu { menuOpen = false } }
                    }
                }
            }
            if (!expanded) return@Column

            if (replacedName != null) Text(
                stringResource(R.string.substituted_today, replacedName),
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.secondary,
            )
            if (w.wex.note.isNotBlank()) Text("“${w.wex.note}”", style = MaterialTheme.typography.bodyMedium, modifier = Modifier.padding(top = 4.dp))
            Spacer(Modifier.height(8.dp))
            Text(
                if (lastLine != null) stringResource(R.string.last_time, lastLine) else stringResource(R.string.first_time),
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (suggestion != null && working.any { !it.done }) {
                val text = when (suggestion.kind) {
                    Suggestion.Kind.ADD_WEIGHT -> stringResource(R.string.suggest_weight, fmtKg(suggestion.weight), suggestion.reps)
                    Suggestion.Kind.ADD_REPS -> stringResource(R.string.suggest_reps, fmtKg(suggestion.weight), suggestion.reps)
                    Suggestion.Kind.KEEP -> stringResource(R.string.suggest_keep, fmtKg(suggestion.weight))
                }
                FilterChip(
                    selected = false, onClick = { onApplySuggestion(suggestion) },
                    label = { Text(text) }, leadingIcon = { Icon(AppIcons.TrendingUp, null, Modifier.size(18.dp)) },
                    modifier = Modifier.padding(top = 6.dp).heightIn(min = 48.dp),
                )
            }
            Spacer(Modifier.height(12.dp))

            // Sèrie activa en gran
            val active = w.sets.firstOrNull { it.id == selectedId } ?: w.sets.firstOrNull { !it.done }
            if (active != null) {
                ActiveSetEditor(
                    set = active,
                    index = if (active.warmup) null else working.indexOf(active) + 1,
                    onWeight = { onWeight(active, it) },
                    onReps = { onReps(active, it) },
                    onRir = { onRir(active, it) },
                    onEditWeight = { onEditWeight(active) },
                    onEditReps = { onEditReps(active) },
                    onToggle = { onToggle(active) },
                )
                Spacer(Modifier.height(12.dp))
            } else {
                Text(stringResource(R.string.exercise_complete), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.secondary)
                Spacer(Modifier.height(8.dp))
            }

            // Llista compacta de totes les sèries
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            var n = 0
            w.sets.forEach { s ->
                val label = if (s.warmup) stringResource(R.string.warmup_short) else (++n).toString()
                SetRow(
                    set = s, label = label, selected = s.id == active?.id,
                    onClick = { onSelect(s) }, onLongClick = { onDeleteSet(s) }, onToggle = { onToggle(s) },
                )
            }
            TextButton(onClick = onAddSet, modifier = Modifier.heightIn(min = 48.dp)) {
                Icon(Icons.Filled.Add, null); Spacer(Modifier.width(6.dp)); Text(stringResource(R.string.action_add_set))
            }
        }
    }
}

@Composable
private fun ActiveSetEditor(
    set: WorkoutSetEntity,
    index: Int?,
    onWeight: (Int) -> Unit,
    onReps: (Int) -> Unit,
    onRir: (Float?) -> Unit,
    onEditWeight: () -> Unit,
    onEditReps: () -> Unit,
    onToggle: () -> Unit,
) {
    val target = set.target()
    Column(Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                if (index == null) stringResource(R.string.warmup_set) else stringResource(R.string.set_n, index),
                style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.secondary,
            )
            Spacer(Modifier.weight(1f))
            if (target != null) Text(
                stringResource(R.string.target_line, targetLabel(target), target.rir?.let { fmtKg(it.toDouble()) } ?: "–"),
                style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.height(8.dp))
        Stepper(
            value = fmtKg(set.weight), unit = "kg",
            onMinus = { onWeight(-1) }, onPlus = { onWeight(1) }, onEdit = onEditWeight,
            minusLabel = stringResource(R.string.cd_weight_minus), plusLabel = stringResource(R.string.cd_weight_plus),
        )
        Spacer(Modifier.height(6.dp))
        Stepper(
            value = set.reps.toString(),
            unit = if (target?.kind == TargetKind.TIME) stringResource(R.string.unit_seconds) else stringResource(R.string.reps),
            onMinus = { onReps(-1) }, onPlus = { onReps(1) }, onEdit = onEditReps,
            minusLabel = stringResource(R.string.cd_reps_minus), plusLabel = stringResource(R.string.cd_reps_plus),
        )
        if (!set.warmup) {
            Spacer(Modifier.height(6.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("RIR", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.width(40.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(listOf(0f, 1f, 2f, 3f, 4f, 5f)) { v ->
                        FilterChip(
                            selected = set.rir == v,
                            onClick = { onRir(if (set.rir == v) null else v) },
                            label = { Text(if (v >= 5f) "5+" else fmtKg(v.toDouble())) },
                            modifier = Modifier.heightIn(min = 48.dp),
                        )
                    }
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        Button(
            onClick = onToggle,
            modifier = Modifier.fillMaxWidth().heightIn(min = 64.dp),
            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.secondary, contentColor = MaterialTheme.colorScheme.onSecondary),
            shape = RoundedCornerShape(18.dp),
        ) {
            Icon(Icons.Filled.Check, null)
            Spacer(Modifier.width(8.dp))
            Text(stringResource(if (set.done) R.string.action_unmark else R.string.action_mark_done), style = MaterialTheme.typography.titleMedium)
        }
    }
}

@Composable
private fun SetRow(
    set: WorkoutSetEntity,
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onToggle: () -> Unit,
) {
    val fg = if (set.done) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .then(if (selected) Modifier.background(MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.35f), RoundedCornerShape(12.dp)) else Modifier)
            .padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.width(32.dp))
        Text(
            "${fmtKg(set.weight)} kg × ${set.reps}",
            style = MaterialTheme.typography.bodyLarge.merge(Numbers), color = fg, modifier = Modifier.weight(1f),
        )
        set.target()?.let { Text(targetLabel(it), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        if (set.rir != null && !set.warmup) Text(
            "  RIR ${fmtKg(set.rir.toDouble())}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        val desc = stringResource(if (set.done) R.string.action_unmark else R.string.action_mark_done)
        IconButton(onClick = onToggle, modifier = Modifier.size(56.dp).semantics { contentDescription = desc }) {
            val m = Modifier.size(30.dp)
            if (set.done) Box(m.background(MaterialTheme.colorScheme.onSurface, CircleShape), contentAlignment = Alignment.Center) {
                Icon(Icons.Filled.Check, null, tint = MaterialTheme.colorScheme.surface, modifier = Modifier.size(18.dp))
            } else Box(m.border(1.5.dp, MaterialTheme.colorScheme.outline, CircleShape))
        }
    }
}

// ------------------------------------------------------------------ barra de descans

@Composable
private fun RestBar(
    rest: com.esnaipah.gymapp.timer.RestState?,
    timerMode: TimerMode,
    restSec: Int,
    onStart: (Int) -> Unit,
    onExtend: (Int) -> Unit,
    onSkip: () -> Unit,
) {
    if (rest == null) {
        if (timerMode == TimerMode.TAP) {
            Surface(color = MaterialTheme.colorScheme.surfaceContainer) {
                Box(Modifier.fillMaxWidth().navigationBarsPadding().padding(12.dp)) {
                    FilledTonalButton(onClick = { onStart(restSec) }, modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)) {
                        Icon(AppIcons.Timer, null); Spacer(Modifier.width(8.dp)); Text(stringResource(R.string.action_start_rest, fmtClock(restSec.toLong())))
                    }
                }
            }
        }
        return
    }
    val remaining by produceState(rest.remainingMs(), rest) {
        while (true) { value = rest.remainingMs(); if (value <= 0) break; delay(250) }
    }
    val secs = (remaining + 999) / 1000
    Surface(color = MaterialTheme.colorScheme.primary, contentColor = MaterialTheme.colorScheme.onPrimary) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 16.dp, vertical = 10.dp)) {
            LinearProgressIndicator(
                progress = { (remaining / (rest.totalSec * 1000f)).coerceIn(0f, 1f) },
                modifier = Modifier.fillMaxWidth().height(3.dp),
                color = MaterialTheme.colorScheme.secondary,
                trackColor = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.15f),
            )
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(fmtClock(secs), style = MaterialTheme.typography.displaySmall.merge(Numbers))
                    Text(rest.label, style = MaterialTheme.typography.bodySmall, maxLines = 1)
                }
                TextButton(onClick = { onExtend(-15) }, modifier = Modifier.heightIn(min = 56.dp)) { Text("−15", color = MaterialTheme.colorScheme.onPrimary) }
                TextButton(onClick = { onExtend(30) }, modifier = Modifier.heightIn(min = 56.dp)) { Text("+30", color = MaterialTheme.colorScheme.onPrimary) }
                TextButton(onClick = onSkip, modifier = Modifier.heightIn(min = 56.dp)) { Text(stringResource(R.string.rest_skip), color = MaterialTheme.colorScheme.secondary) }
            }
        }
    }
}
