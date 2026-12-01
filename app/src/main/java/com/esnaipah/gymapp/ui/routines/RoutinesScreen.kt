@file:OptIn(ExperimentalMaterial3Api::class)

package com.esnaipah.gymapp.ui.routines

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import com.esnaipah.gymapp.R
import com.esnaipah.gymapp.data.db.RoutineEntity
import com.esnaipah.gymapp.ui.LocalApp
import com.esnaipah.gymapp.ui.LocalSnackbar
import com.esnaipah.gymapp.ui.Routes
import com.esnaipah.gymapp.ui.components.AppIcons
import com.esnaipah.gymapp.ui.components.ConfirmDialog
import com.esnaipah.gymapp.ui.components.EmptyState
import com.esnaipah.gymapp.ui.components.FlatCard
import com.esnaipah.gymapp.ui.components.ScreenScaffold
import com.esnaipah.gymapp.ui.undo
import kotlinx.coroutines.launch

@Composable
fun RoutinesScreen(nav: NavHostController) {
    val app = LocalApp.current
    val repo = app.repo
    val scope = rememberCoroutineScope()
    val snackbar = LocalSnackbar.current
    val ctx = LocalContext.current
    val routines by repo.routines.collectAsStateWithLifecycle(emptyList())
    val dayNames = remember { mutableStateMapOf<Long, String>() }
    var toDelete by remember { mutableStateOf<RoutineEntity?>(null) }

    LaunchedEffect(routines) {
        routines.forEach { r -> repo.routineTree(r.id)?.let { t -> dayNames[r.id] = t.days.joinToString(" · ") { it.day.name } } }
    }

    ScreenScaffold(
        title = stringResource(R.string.tab_routines),
        isTab = true,
        actions = {
            IconButton(onClick = { nav.navigate(Routes.import()) }) { Icon(AppIcons.Upload, stringResource(R.string.action_import_routine)) }
            IconButton(onClick = { nav.navigate(Routes.AI) }) { Icon(AppIcons.Sparkle, stringResource(R.string.action_generate_ai)) }
            IconButton(onClick = { nav.navigate(Routes.routine(0)) }) { Icon(Icons.Filled.Add, stringResource(R.string.action_create_routine)) }
        },
    ) { pad ->
        LazyColumn(Modifier.fillMaxSize().padding(pad), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            if (routines.isEmpty()) item {
                EmptyState(stringResource(R.string.empty_routines_title), stringResource(R.string.empty_today_text)) {
                    Button(onClick = { nav.navigate(Routes.import()) }, modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)) { Text(stringResource(R.string.action_import_routine)) }
                    OutlinedButton(onClick = { nav.navigate(Routes.routine(0)) }, modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)) { Text(stringResource(R.string.action_create_routine)) }
                    OutlinedButton(onClick = { nav.navigate(Routes.AI) }, modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)) { Text(stringResource(R.string.action_generate_ai)) }
                }
            }
            items(routines, key = { it.id }) { r ->
                var menu by remember { mutableStateOf(false) }
                FlatCard(onClick = { nav.navigate(Routes.routine(r.id)) }) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            if (r.isActive) Text(stringResource(R.string.routine_active), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.secondary)
                            Text(r.name, style = MaterialTheme.typography.titleLarge)
                            Text(dayNames[r.id] ?: "", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                        Box {
                            IconButton(onClick = { menu = true }, modifier = Modifier.size(48.dp)) { Icon(Icons.Filled.MoreVert, stringResource(R.string.more_options)) }
                            DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                                if (!r.isActive) DropdownMenuItem(text = { Text(stringResource(R.string.action_activate)) }, onClick = { menu = false; scope.launch { repo.setActiveRoutine(r.id) } })
                                DropdownMenuItem(text = { Text(stringResource(R.string.action_edit)) }, onClick = { menu = false; nav.navigate(Routes.routine(r.id)) })
                                DropdownMenuItem(text = { Text(stringResource(R.string.action_duplicate)) }, onClick = {
                                    menu = false; scope.launch { repo.duplicateRoutine(r.id, ctx.getString(R.string.copy_suffix)) }
                                })
                                DropdownMenuItem(text = { Text(stringResource(R.string.action_new_block_ai)) }, onClick = {
                                    menu = false
                                    scope.launch { repo.setActiveRoutine(r.id); nav.navigate(Routes.AI) }
                                })
                                DropdownMenuItem(text = { Text(stringResource(R.string.action_move_up)) }, onClick = { menu = false; scope.launch { repo.moveRoutine(r.id, -1) } })
                                DropdownMenuItem(text = { Text(stringResource(R.string.action_move_down)) }, onClick = { menu = false; scope.launch { repo.moveRoutine(r.id, 1) } })
                                DropdownMenuItem(text = { Text(stringResource(R.string.action_delete)) }, onClick = { menu = false; toDelete = r })
                            }
                        }
                    }
                }
            }
            item { Spacer(Modifier.heightIn(min = 24.dp)) }
        }
    }

    toDelete?.let { r ->
        ConfirmDialog(
            title = stringResource(R.string.delete_routine_title),
            text = stringResource(R.string.delete_routine_text, r.name),
            confirm = stringResource(R.string.action_delete),
            onConfirm = {
                scope.launch {
                    val backup = repo.deleteRoutine(r.id) ?: return@launch
                    if (snackbar.undo(ctx.getString(R.string.routine_deleted), ctx.getString(R.string.action_undo))) {
                        repo.saveRoutine(backup.first, source = r.source, activate = backup.second)
                    }
                }
            },
            onDismiss = { toDelete = null },
        )
    }
}
