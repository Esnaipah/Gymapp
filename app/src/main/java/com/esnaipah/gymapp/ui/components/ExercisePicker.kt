@file:OptIn(ExperimentalMaterial3Api::class)

package com.esnaipah.gymapp.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.esnaipah.gymapp.R
import com.esnaipah.gymapp.data.db.ExerciseEntity
import com.esnaipah.gymapp.domain.Equipment
import com.esnaipah.gymapp.domain.MuscleGroup
import com.esnaipah.gymapp.domain.importer.ExerciseMatcher

/**
 * Selector d'exercicis a pantalla completa: cercador, filtre per grup i opció de crear-ne un.
 * Si [preferredMuscle] no és null, primer es mostren els del mateix grup (útil per substituir).
 */
@Composable
fun ExercisePickerDialog(
    exercises: List<ExerciseEntity>,
    title: String,
    preferredMuscle: MuscleGroup? = null,
    excludeId: Long? = null,
    onCreate: (name: String, muscle: MuscleGroup, equipment: Equipment) -> Unit,
    onPick: (ExerciseEntity) -> Unit,
    onDismiss: () -> Unit,
) {
    val spanish = isSpanish()
    var query by rememberSaveable { mutableStateOf("") }
    var filter by rememberSaveable { mutableStateOf(preferredMuscle?.name) }
    var creating by remember { mutableStateOf(false) }

    val q = ExerciseMatcher.normalize(query)
    val list = exercises
        .filter { it.id != excludeId }
        .filter { filter == null || it.muscle == filter }
        .filter { q.isEmpty() || ExerciseMatcher.normalize(it.name(spanish)).contains(q) || it.normName.contains(q) || it.aliases.contains(q) }
        .sortedBy { it.name(spanish).lowercase() }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Scaffold(
            topBar = {
                TopAppBar(
                    title = { Text(title) },
                    navigationIcon = { IconButton(onClick = onDismiss) { Icon(Icons.Filled.Close, stringResource(R.string.action_close)) } },
                    actions = { TextButton(onClick = { creating = true }) { Text(stringResource(R.string.exercise_new)) } },
                )
            },
        ) { pad ->
            Column(Modifier.padding(pad).fillMaxSize()) {
                OutlinedTextField(
                    value = query,
                    onValueChange = { query = it },
                    leadingIcon = { Icon(Icons.Filled.Search, null) },
                    placeholder = { Text(stringResource(R.string.search_exercise)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                )
                LazyRow(contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    item { FilterChip(selected = filter == null, onClick = { filter = null }, label = { Text(stringResource(R.string.filter_all)) }) }
                    items(MuscleGroup.entries.toList()) { m ->
                        FilterChip(selected = filter == m.name, onClick = { filter = if (filter == m.name) null else m.name }, label = { Text(muscleLabel(m)) })
                    }
                }
                LazyColumn(Modifier.fillMaxSize()) {
                    if (list.isEmpty()) item {
                        Column(Modifier.fillMaxWidth().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(stringResource(R.string.no_results), color = MaterialTheme.colorScheme.onSurfaceVariant)
                            TextButton(onClick = { creating = true }) {
                                Icon(Icons.Filled.Add, null); Text(stringResource(R.string.exercise_create_named, query))
                            }
                        }
                    }
                    items(list, key = { it.id }) { e ->
                        Row(
                            Modifier.fillMaxWidth().heightIn(min = 56.dp).clickable { onPick(e) }.padding(horizontal = 16.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(e.name(spanish), style = MaterialTheme.typography.bodyLarge)
                                Text(
                                    muscleLabel(MuscleGroup.of(e.muscle)) + " · " + equipmentLabel(Equipment.of(e.equipment)),
                                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    }
                }
            }
        }
    }
    if (creating) {
        ExerciseFormDialog(
            initialName = query,
            initialMuscle = MuscleGroup.of(filter ?: preferredMuscle?.name ?: ExerciseMatcher.guessMuscle(query).name),
            initialEquipment = ExerciseMatcher.guessEquipment(query),
            onSave = { n, m, eq -> onCreate(n, m, eq); creating = false },
            onDismiss = { creating = false },
        )
    }
}

/** Formulari per crear o editar un exercici propi. */
@Composable
fun ExerciseFormDialog(
    initialName: String,
    initialMuscle: MuscleGroup,
    initialEquipment: Equipment,
    onSave: (String, MuscleGroup, Equipment) -> Unit,
    onDismiss: () -> Unit,
) {
    var name by rememberSaveable { mutableStateOf(initialName) }
    var muscle by rememberSaveable { mutableStateOf(initialMuscle) }
    var equipment by rememberSaveable { mutableStateOf(initialEquipment) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.exercise_form_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(name, { name = it }, label = { Text(stringResource(R.string.field_name)) }, singleLine = true)
                EnumDropdown(stringResource(R.string.field_muscle), muscle, MuscleGroup.entries.toList(), { muscleLabel(it) }) { muscle = it }
                EnumDropdown(stringResource(R.string.field_equipment), equipment, Equipment.entries.toList(), { equipmentLabel(it) }) { equipment = it }
            }
        },
        confirmButton = {
            TextButton(enabled = name.isNotBlank(), onClick = { onSave(name.trim(), muscle, equipment) }) { Text(stringResource(R.string.action_save)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}

@Composable
fun <T> EnumDropdown(label: String, value: T, options: List<T>, text: @Composable (T) -> String, onChange: (T) -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    ExposedDropdownMenuBox(expanded = expanded, onExpandedChange = { expanded = it }) {
        OutlinedTextField(
            value = text(value), onValueChange = {}, readOnly = true, label = { Text(label) },
            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded) },
            modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryNotEditable).fillMaxWidth(),
        )
        ExposedDropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            options.forEach { o ->
                DropdownMenuItem(text = { Text(text(o)) }, onClick = { onChange(o); expanded = false })
            }
        }
    }
}
