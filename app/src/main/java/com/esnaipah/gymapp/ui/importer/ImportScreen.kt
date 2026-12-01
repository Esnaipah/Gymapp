@file:OptIn(ExperimentalMaterial3Api::class)

package com.esnaipah.gymapp.ui.importer

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.navigation.NavHostController
import com.esnaipah.gymapp.R
import com.esnaipah.gymapp.data.Backup
import com.esnaipah.gymapp.data.ImportOutcome
import com.esnaipah.gymapp.domain.importer.CoachSheetParser
import com.esnaipah.gymapp.domain.importer.ImportException
import com.esnaipah.gymapp.domain.importer.ParsedImport
import com.esnaipah.gymapp.domain.importer.TextRoutineParser
import com.esnaipah.gymapp.domain.importer.XlsxReader
import com.esnaipah.gymapp.ui.LocalApp
import com.esnaipah.gymapp.ui.Routes
import com.esnaipah.gymapp.ui.components.AppIcons
import com.esnaipah.gymapp.ui.components.ConfirmDialog
import com.esnaipah.gymapp.ui.components.FlatCard
import com.esnaipah.gymapp.ui.components.ScreenScaffold
import com.esnaipah.gymapp.ui.components.SectionLabel
import com.esnaipah.gymapp.ui.components.fmtDate
import com.esnaipah.gymapp.ui.goTab
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate

/** Tipus MIME que acceptem en triar fitxer. */
private val MIME = arrayOf(
    "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet",
    "application/vnd.ms-excel",
    "application/octet-stream",
    "text/plain", "text/csv", "text/comma-separated-values",
)

private fun displayName(ctx: Context, uri: Uri): String =
    runCatching {
        ctx.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) c.getString(0) else null
        }
    }.getOrNull() ?: uri.lastPathSegment ?: "Rutina"

/** "BLOQUE_5_1.xlsx" -> "BLOQUE 5 1" */
private fun routineNameFromFile(n: String) = n.substringBeforeLast('.').replace('_', ' ').trim().ifEmpty { "Rutina" }

@Composable
fun ImportScreen(nav: NavHostController, startWithPaste: Boolean) {
    val app = LocalApp.current
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val clipboard = LocalClipboardManager.current

    var pasteMode by rememberSaveable { mutableStateOf(startWithPaste) }
    var pasteText by rememberSaveable { mutableStateOf("") }
    var parsed by remember { mutableStateOf<ParsedImport?>(null) }
    var source by remember { mutableStateOf("text") }
    var name by rememberSaveable { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<ImportOutcome?>(null) }
    var backup by remember { mutableStateOf<Backup.Snapshot?>(null) }

    fun errorText(e: Throwable): String = when ((e as? ImportException)?.message) {
        "not_xlsx" -> ctx.getString(R.string.import_error_not_xlsx)
        "no_days" -> ctx.getString(R.string.import_error_no_days)
        "no_exercises" -> ctx.getString(R.string.import_error_no_exercises)
        else -> ctx.getString(R.string.import_error_generic)
    }

    fun parseText(text: String, defaultName: String) {
        scope.launch {
            busy = true; error = null; parsed = null
            runCatching {
                withContext(Dispatchers.Default) {
                    if (Backup.isBackup(text)) { backup = Backup.fromCsv(text); null }
                    else TextRoutineParser.parse(text, defaultName)
                }
            }.onSuccess { p -> if (p != null) { parsed = p; name = p.routineName; source = "text" } }
                .onFailure { error = errorText(it) }
            busy = false
        }
    }

    fun load(uri: Uri) {
        scope.launch {
            busy = true; error = null; parsed = null; result = null
            val fileName = displayName(ctx, uri)
            runCatching {
                val bytes = withContext(Dispatchers.IO) { ctx.contentResolver.openInputStream(uri)!!.use { it.readBytes() } }
                withContext(Dispatchers.Default) {
                    if (bytes.size > 2 && bytes[0] == 'P'.code.toByte() && bytes[1] == 'K'.code.toByte()) {
                        val sheets = XlsxReader.read(bytes)
                        if (!CoachSheetParser.looksLikeCoachFormat(sheets)) throw ImportException("no_days")
                        CoachSheetParser.parse(sheets, routineNameFromFile(fileName), LocalDate.now()) to "coach"
                    } else {
                        val text = bytes.toString(Charsets.UTF_8)
                        if (Backup.isBackup(text)) { backup = Backup.fromCsv(text); null }
                        else TextRoutineParser.parse(text, routineNameFromFile(fileName)) to "text"
                    }
                }
            }.onSuccess { r -> if (r != null) { parsed = r.first; source = r.second; name = r.first.routineName } }
                .onFailure { error = errorText(it) }
            busy = false
        }
    }

    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> if (uri != null) load(uri) }

    // Fitxer obert des d'una altra app
    LaunchedEffect(Unit) {
        app.pendingImport.value?.let { load(it); app.pendingImport.value = null }
    }

    ScreenScaffold(title = stringResource(R.string.import_title), onBack = { nav.popBackStack() }) { pad ->
        Column(Modifier.fillMaxSize().padding(pad).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
            val r = result
            val p = parsed
            when {
                r != null -> {
                    Text(stringResource(R.string.import_done_title), style = MaterialTheme.typography.headlineSmall)
                    Spacer(Modifier.height(8.dp))
                    Text(stringResource(R.string.import_done_text, r.days, r.sessionsImported, r.newExercises))
                    if (r.sessionsSkipped > 0) Text(
                        stringResource(R.string.import_skipped, r.sessionsSkipped),
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Spacer(Modifier.height(24.dp))
                    Button(onClick = { nav.goTab(Routes.TODAY) }, modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)) { Text(stringResource(R.string.action_go_today)) }
                    TextButton(onClick = { nav.goTab(Routes.PROGRESS) }) { Text(stringResource(R.string.action_see_progress)) }
                }
                p != null -> {
                    SectionLabel(stringResource(R.string.import_preview))
                    OutlinedTextField(name, { name = it }, label = { Text(stringResource(R.string.field_routine_name)) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    Spacer(Modifier.height(12.dp))
                    FlatCard {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(stringResource(R.string.import_days, p.days.size), style = MaterialTheme.typography.titleMedium)
                            p.days.forEach { d ->
                                Text("• ${d.name} — " + stringResource(R.string.import_exercises_n, d.exercises.size), style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                    }
                    if (p.sessions.isNotEmpty()) {
                        Spacer(Modifier.height(8.dp))
                        FlatCard {
                            Column {
                                Text(stringResource(R.string.import_history, p.sessions.size, p.loggedSetCount), style = MaterialTheme.typography.titleMedium)
                                Text(
                                    fmtDate(p.sessions.minOf { it.date }, "d MMM yyyy") + " – " + fmtDate(p.sessions.maxOf { it.date }, "d MMM yyyy"),
                                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                if (p.skippedFuture + p.skippedCopies > 0) Text(
                                    stringResource(R.string.import_template_skipped, p.skippedFuture + p.skippedCopies),
                                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(8.dp))
                    Text(stringResource(R.string.import_note), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(20.dp))
                    Button(
                        enabled = !busy,
                        onClick = {
                            scope.launch {
                                busy = true
                                val s = app.settings.current()
                                val outcome = app.repo.applyImport(p.copy(routineName = name.ifBlank { p.routineName }), source, s.defaultRestSec)
                                // Els dies per setmana s'adapten a la rutina importada
                                app.settings.update { it.copy(daysPerWeek = p.days.size) }
                                result = outcome
                                busy = false
                            }
                        },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp),
                    ) { Text(stringResource(R.string.action_import)) }
                    TextButton(onClick = { parsed = null }) { Text(stringResource(R.string.action_cancel)) }
                }
                else -> {
                    Spacer(Modifier.height(8.dp))
                    Text(stringResource(R.string.import_intro), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Spacer(Modifier.height(20.dp))
                    Button(onClick = { picker.launch(MIME) }, modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)) {
                        Icon(AppIcons.Upload, null); Spacer(Modifier.size(8.dp)); Text(stringResource(R.string.action_pick_file))
                    }
                    Spacer(Modifier.height(12.dp))
                    OutlinedButton(onClick = { pasteMode = true }, modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)) {
                        Text(stringResource(R.string.action_paste_text))
                    }
                    if (pasteMode) {
                        Spacer(Modifier.height(16.dp))
                        OutlinedTextField(
                            value = pasteText, onValueChange = { pasteText = it },
                            placeholder = { Text(stringResource(R.string.paste_example)) },
                            modifier = Modifier.fillMaxWidth().heightIn(min = 200.dp),
                        )
                        Row2(
                            left = { TextButton(onClick = { clipboard.getText()?.text?.let { pasteText = it } }) { Text(stringResource(R.string.action_paste_clipboard)) } },
                            right = {
                                Button(enabled = pasteText.isNotBlank() && !busy, onClick = { parseText(pasteText, ctx.getString(R.string.routine_default_name)) }) {
                                    Text(stringResource(R.string.action_analyze))
                                }
                            },
                        )
                    }
                    Spacer(Modifier.height(20.dp))
                    SectionLabel(stringResource(R.string.import_formats_title))
                    Text(stringResource(R.string.import_formats_text), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            if (busy) {
                Spacer(Modifier.height(16.dp))
                CircularProgressIndicator()
            }
            error?.let {
                Spacer(Modifier.height(16.dp))
                Text(it, color = MaterialTheme.colorScheme.error)
            }
            Spacer(Modifier.height(32.dp))
        }
    }

    backup?.let { b ->
        ConfirmDialog(
            title = stringResource(R.string.restore_title),
            text = stringResource(R.string.restore_text, b.workouts.size, b.routines.size),
            confirm = stringResource(R.string.action_restore),
            onConfirm = { scope.launch { app.repo.restore(b); nav.goTab(Routes.TODAY) } },
            onDismiss = { backup = null },
        )
    }
}

@Composable
private fun Row2(left: @Composable () -> Unit, right: @Composable () -> Unit) {
    androidx.compose.foundation.layout.Row(
        Modifier.fillMaxWidth().padding(top = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = androidx.compose.ui.Alignment.CenterVertically,
    ) { left(); right() }
}
