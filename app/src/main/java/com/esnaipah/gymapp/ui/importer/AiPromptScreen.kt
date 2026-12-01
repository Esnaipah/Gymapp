@file:OptIn(ExperimentalMaterial3Api::class)

package com.esnaipah.gymapp.ui.importer

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import com.esnaipah.gymapp.R
import com.esnaipah.gymapp.domain.AiPreferences
import com.esnaipah.gymapp.domain.AiPrompt
import com.esnaipah.gymapp.domain.Goal
import com.esnaipah.gymapp.domain.RoutineText
import com.esnaipah.gymapp.domain.TextDay
import com.esnaipah.gymapp.domain.TextExercise
import com.esnaipah.gymapp.ui.LocalApp
import com.esnaipah.gymapp.ui.LocalSnackbar
import com.esnaipah.gymapp.ui.Routes
import com.esnaipah.gymapp.ui.components.AppIcons
import com.esnaipah.gymapp.ui.components.ScreenScaffold
import com.esnaipah.gymapp.ui.components.SectionLabel
import com.esnaipah.gymapp.ui.components.isSpanish
import kotlinx.coroutines.launch
import java.time.LocalDate

/**
 * Genera un prompt per a qualsevol IA amb les preferències, la rutina actual i l'evolució.
 * La resposta s'enganxa a la pantalla d'importar.
 */
@Composable
fun AiPromptScreen(nav: NavHostController) {
    val app = LocalApp.current
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val clipboard = LocalClipboardManager.current
    val snackbar = LocalSnackbar.current
    val spanish = isSpanish()
    val routine by app.repo.activeRoutine.collectAsStateWithLifecycle(null)
    val exercises by app.repo.exercises.collectAsStateWithLifecycle(emptyList())

    var goal by rememberSaveable { mutableStateOf(Goal.HYPERTROPHY) }
    var days by rememberSaveable { mutableStateOf("") }
    var minutes by rememberSaveable { mutableStateOf("75") }
    var split by rememberSaveable { mutableStateOf("") }
    var equipment by rememberSaveable { mutableStateOf("") }
    var focus by rememberSaveable { mutableStateOf("") }
    var limits by rememberSaveable { mutableStateOf("") }
    var useRoutine by rememberSaveable { mutableStateOf(true) }
    var useTrends by rememberSaveable { mutableStateOf(true) }
    var prompt by remember { mutableStateOf("") }

    LaunchedEffect(Unit) {
        val s = app.settings.current()
        goal = s.goal
        if (days.isEmpty()) days = s.daysPerWeek.toString()
        if (split.isEmpty() && s.daysPerWeek == 3) split = ctx.getString(R.string.ai_default_split)
    }

    fun build() {
        scope.launch {
            val names = exercises.associate { it.id to it.name(spanish) }
            val r = routine
            val routineText = if (useRoutine && r != null) RoutineText.export(r.routine.name, r.days.map { d ->
                TextDay(d.day.name, d.exercises.map { e -> TextExercise(names[e.rex.exerciseId] ?: "?", e.sets.map { it.toTarget() }, e.rex.restSec, e.rex.note) })
            }) else null
            val trends = if (useTrends && r != null) {
                val since = LocalDate.now().minusWeeks(8)
                r.days.flatMap { d -> d.exercises.map { it.rex.exerciseId } }.distinct().mapNotNull { id ->
                    val sessions = app.repo.exerciseSessionsNow(id).filter { it.date >= since }
                    AiPrompt.trend(names[id] ?: "?", sessions)
                }
            } else emptyList()
            prompt = AiPrompt.build(
                AiPreferences(
                    goal = goal, daysPerWeek = days.toIntOrNull() ?: 3, minutes = minutes.toIntOrNull() ?: 75,
                    split = split, equipment = equipment, focus = focus, limitations = limits, keepExercises = useRoutine,
                ),
                routineText, trends, spanish,
            )
            clipboard.setText(AnnotatedString(prompt))
            snackbar.showSnackbar(ctx.getString(R.string.prompt_copied))
        }
    }

    ScreenScaffold(title = stringResource(R.string.ai_title), onBack = { nav.popBackStack() }) { pad ->
        Column(Modifier.fillMaxSize().padding(pad).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
            Text(stringResource(R.string.ai_intro), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            SectionLabel(stringResource(R.string.field_goal))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(selected = goal == Goal.HYPERTROPHY, onClick = { goal = Goal.HYPERTROPHY }, label = { Text(stringResource(R.string.goal_hypertrophy)) })
                FilterChip(selected = goal == Goal.STRENGTH, onClick = { goal = Goal.STRENGTH }, label = { Text(stringResource(R.string.goal_strength)) })
            }
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(days, { days = it }, label = { Text(stringResource(R.string.field_days)) }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.weight(1f))
                OutlinedTextField(minutes, { minutes = it }, label = { Text(stringResource(R.string.field_minutes)) }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number), modifier = Modifier.weight(1f))
            }
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(split, { split = it }, label = { Text(stringResource(R.string.field_split)) }, modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(equipment, { equipment = it }, label = { Text(stringResource(R.string.field_equipment_ai)) },
                placeholder = { Text(stringResource(R.string.field_equipment_ai_hint)) }, modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(focus, { focus = it }, label = { Text(stringResource(R.string.field_focus)) }, modifier = Modifier.fillMaxWidth())
            Spacer(Modifier.height(8.dp))
            OutlinedTextField(limits, { limits = it }, label = { Text(stringResource(R.string.field_limits)) }, modifier = Modifier.fillMaxWidth())
            if (routine != null) {
                SwitchRow(stringResource(R.string.ai_use_routine, routine?.routine?.name ?: ""), useRoutine) { useRoutine = it }
                SwitchRow(stringResource(R.string.ai_use_trends), useTrends) { useTrends = it }
            }
            Spacer(Modifier.height(20.dp))
            Button(onClick = { build() }, modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)) {
                Icon(AppIcons.Copy, null); Spacer(Modifier.size(8.dp)); Text(stringResource(R.string.action_copy_prompt))
            }
            Spacer(Modifier.height(8.dp))
            OutlinedButton(onClick = { nav.navigate(Routes.import(paste = true)) }, modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)) {
                Text(stringResource(R.string.action_paste_answer))
            }
            if (prompt.isNotEmpty()) {
                SectionLabel(stringResource(R.string.ai_prompt_preview))
                SelectionContainer { Text(prompt, style = MaterialTheme.typography.bodySmall) }
            }
            Spacer(Modifier.height(32.dp))
        }
    }
}

@Composable
fun SwitchRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().heightIn(min = 56.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
        Switch(checked = checked, onCheckedChange = onChange)
    }
}
