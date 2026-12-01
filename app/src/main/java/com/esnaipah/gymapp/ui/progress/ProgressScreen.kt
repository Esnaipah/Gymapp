@file:OptIn(ExperimentalMaterial3Api::class)

package com.esnaipah.gymapp.ui.progress

import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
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
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import com.esnaipah.gymapp.R
import com.esnaipah.gymapp.data.db.BodyEntryEntity
import com.esnaipah.gymapp.domain.Equipment
import com.esnaipah.gymapp.domain.MuscleGroup
import com.esnaipah.gymapp.domain.importer.ExerciseMatcher
import com.esnaipah.gymapp.ui.LocalApp
import com.esnaipah.gymapp.ui.LocalSnackbar
import com.esnaipah.gymapp.ui.Routes
import com.esnaipah.gymapp.ui.components.EmptyState
import com.esnaipah.gymapp.ui.components.ExerciseFormDialog
import com.esnaipah.gymapp.ui.components.FlatCard
import com.esnaipah.gymapp.ui.components.LineChart
import com.esnaipah.gymapp.ui.components.ScreenScaffold
import com.esnaipah.gymapp.ui.components.SectionLabel
import com.esnaipah.gymapp.ui.components.equipmentLabel
import com.esnaipah.gymapp.ui.components.fmtDate
import com.esnaipah.gymapp.ui.components.fmtKg
import com.esnaipah.gymapp.ui.components.isSpanish
import com.esnaipah.gymapp.ui.components.muscleLabel
import com.esnaipah.gymapp.ui.undo
import kotlinx.coroutines.launch
import java.time.LocalDate

@Composable
fun ProgressScreen(nav: NavHostController) {
    val app = LocalApp.current
    val scope = rememberCoroutineScope()
    var tab by rememberSaveable { mutableStateOf(0) }
    var creating by remember { mutableStateOf(false) }
    var bodyDialog by remember { mutableStateOf<BodyEntryEntity?>(null) }
    var bodyNew by remember { mutableStateOf(false) }

    ScreenScaffold(
        title = stringResource(R.string.tab_progress),
        isTab = true,
        floating = {
            FloatingActionButton(onClick = { if (tab == 0) creating = true else bodyNew = true }, containerColor = MaterialTheme.colorScheme.secondaryContainer) {
                Icon(Icons.Filled.Add, stringResource(if (tab == 0) R.string.exercise_new else R.string.body_entry_title))
            }
        },
    ) { pad ->
        Column(Modifier.fillMaxSize().padding(pad)) {
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().padding(horizontal = 16.dp)) {
                SegmentedButton(selected = tab == 0, onClick = { tab = 0 }, shape = SegmentedButtonDefaults.itemShape(0, 2)) { Text(stringResource(R.string.progress_exercises)) }
                SegmentedButton(selected = tab == 1, onClick = { tab = 1 }, shape = SegmentedButtonDefaults.itemShape(1, 2)) { Text(stringResource(R.string.progress_body)) }
            }
            if (tab == 0) ExerciseLibrary(nav) else BodySection(onEdit = { bodyDialog = it })
        }
    }

    if (creating) ExerciseFormDialog(
        initialName = "", initialMuscle = MuscleGroup.OTHER, initialEquipment = Equipment.OTHER,
        onSave = { n, m, e -> scope.launch { app.repo.addExercise(n, m.name, e.name) }; creating = false },
        onDismiss = { creating = false },
    )
    if (bodyNew || bodyDialog != null) BodyEntryDialog(
        initial = bodyDialog, full = true,
        onSave = { e -> scope.launch { app.repo.saveBody(e) } },
        onDismiss = { bodyNew = false; bodyDialog = null },
    )
}

/** Biblioteca d'exercicis amb cercador; els que tenen historial porten al seu progrés. */
@Composable
private fun ExerciseLibrary(nav: NavHostController) {
    val app = LocalApp.current
    val spanish = isSpanish()
    val exercises by app.repo.exercises.collectAsStateWithLifecycle(emptyList())
    val withHistory by app.repo.exercisesWithHistory.collectAsStateWithLifecycle(emptySet())
    var query by rememberSaveable { mutableStateOf("") }
    var filter by rememberSaveable { mutableStateOf<String?>(null) }
    var onlyHistory by rememberSaveable { mutableStateOf(true) }
    val q = ExerciseMatcher.normalize(query)
    val list = exercises
        .filter { !onlyHistory || it.id in withHistory || withHistory.isEmpty() }
        .filter { filter == null || it.muscle == filter }
        .filter { q.isEmpty() || ExerciseMatcher.normalize(it.name(spanish)).contains(q) || it.aliases.contains(q) }
        .sortedBy { it.name(spanish).lowercase() }

    Column {
        OutlinedTextField(
            value = query, onValueChange = { query = it }, singleLine = true,
            leadingIcon = { Icon(Icons.Filled.Search, null) }, placeholder = { Text(stringResource(R.string.search_exercise)) },
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
        )
        LazyRow(contentPadding = PaddingValues(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (withHistory.isNotEmpty()) item {
                FilterChip(selected = onlyHistory, onClick = { onlyHistory = !onlyHistory }, label = { Text(stringResource(R.string.filter_with_history)) })
            }
            items(MuscleGroup.entries.toList()) { m ->
                FilterChip(selected = filter == m.name, onClick = { filter = if (filter == m.name) null else m.name }, label = { Text(muscleLabel(m)) })
            }
        }
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 88.dp)) {
            if (withHistory.isEmpty()) item {
                Text(
                    stringResource(R.string.progress_no_history), style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(16.dp),
                )
            }
            items(list, key = { it.id }) { e ->
                Row(
                    Modifier.fillMaxWidth().heightIn(min = 56.dp).clickable { nav.navigate(Routes.exercise(e.id)) }.padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(e.name(spanish), style = MaterialTheme.typography.bodyLarge)
                        Text(
                            muscleLabel(MuscleGroup.of(e.muscle)) + " · " + equipmentLabel(Equipment.of(e.equipment)) +
                                if (e.isCustom) " · " + stringResource(R.string.exercise_custom) else "",
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    if (e.id in withHistory) Text("›", style = MaterialTheme.typography.titleLarge, color = MaterialTheme.colorScheme.secondary)
                }
                HorizontalDivider(Modifier.padding(horizontal = 16.dp), color = MaterialTheme.colorScheme.outlineVariant)
            }
        }
    }
}

@Composable
private fun BodySection(onEdit: (BodyEntryEntity) -> Unit) {
    val app = LocalApp.current
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbar = LocalSnackbar.current
    val entries by app.repo.bodyEntries.collectAsStateWithLifecycle(emptyList())
    val weights = entries.filter { it.weight != null }.map { LocalDate.ofEpochDay(it.date) to it.weight!! }.sortedBy { it.first }
    val waist = entries.filter { it.waist != null }.map { LocalDate.ofEpochDay(it.date) to it.waist!! }.sortedBy { it.first }

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 88.dp)) {
        if (entries.isEmpty()) item {
            EmptyState(stringResource(R.string.body_empty_title), stringResource(R.string.body_empty_text)) {}
        } else {
            item {
                SectionLabel(stringResource(R.string.body_weight))
                LineChart(weights, valueFormat = { fmtKg(it) + " kg" }, description = stringResource(R.string.body_weight))
                if (waist.size >= 2) {
                    SectionLabel(stringResource(R.string.body_waist))
                    LineChart(waist, valueFormat = { fmtKg(it) + " cm" }, description = stringResource(R.string.body_waist))
                }
                SectionLabel(stringResource(R.string.body_entries))
            }
            items(entries, key = { it.id }) { e ->
                FlatCard(Modifier.padding(bottom = 8.dp), onClick = { onEdit(e) }) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(fmtDate(LocalDate.ofEpochDay(e.date), "d MMM yyyy"), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(e.weight?.let { fmtKg(it) + " kg" } ?: "–", style = MaterialTheme.typography.titleMedium)
                            val extras = listOfNotNull(
                                e.bodyFat?.let { "${fmtKg(it)} %" },
                                e.waist?.let { ctx.getString(R.string.body_waist) + " " + fmtKg(it) },
                                e.chest?.let { ctx.getString(R.string.body_chest) + " " + fmtKg(it) },
                                e.arm?.let { ctx.getString(R.string.body_arm) + " " + fmtKg(it) },
                                e.thigh?.let { ctx.getString(R.string.body_thigh) + " " + fmtKg(it) },
                                e.hips?.let { ctx.getString(R.string.body_hips) + " " + fmtKg(it) },
                            )
                            if (extras.isNotEmpty()) Text(extras.joinToString(" · "), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        androidx.compose.material3.TextButton(onClick = {
                            scope.launch {
                                app.repo.deleteBody(e)
                                if (snackbar.undo(ctx.getString(R.string.entry_deleted), ctx.getString(R.string.action_undo))) app.repo.restoreBody(e)
                            }
                        }) { Text(stringResource(R.string.action_delete)) }
                    }
                }
            }
        }
        item { Spacer(Modifier.height(24.dp)) }
    }
}
