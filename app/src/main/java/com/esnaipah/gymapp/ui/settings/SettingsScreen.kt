@file:OptIn(ExperimentalMaterial3Api::class)

package com.esnaipah.gymapp.ui.settings

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatDelegate
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.core.os.LocaleListCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import com.esnaipah.gymapp.BuildConfig
import com.esnaipah.gymapp.R
import com.esnaipah.gymapp.data.AppSettings
import com.esnaipah.gymapp.data.Backup
import com.esnaipah.gymapp.data.ThemeMode
import com.esnaipah.gymapp.data.TimerMode
import com.esnaipah.gymapp.domain.Goal
import com.esnaipah.gymapp.ui.LocalApp
import com.esnaipah.gymapp.ui.LocalSnackbar
import com.esnaipah.gymapp.ui.Routes
import com.esnaipah.gymapp.ui.components.ConfirmDialog
import com.esnaipah.gymapp.ui.components.ScreenScaffold
import com.esnaipah.gymapp.ui.components.SectionLabel
import com.esnaipah.gymapp.ui.components.fmtClock
import com.esnaipah.gymapp.ui.components.fmtKg
import com.esnaipah.gymapp.ui.components.isSpanish
import com.esnaipah.gymapp.ui.goTab
import com.esnaipah.gymapp.ui.importer.SwitchRow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate

@Composable
fun SettingsScreen(nav: NavHostController) {
    val app = LocalApp.current
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbar = LocalSnackbar.current
    val s by app.settings.flow.collectAsStateWithLifecycle(AppSettings())
    val spanish = isSpanish()
    var restore by remember { mutableStateOf<Backup.Snapshot?>(null) }

    fun set(f: (AppSettings) -> AppSettings) { scope.launch { app.settings.update(f) } }

    val exportLauncher = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        if (uri != null) scope.launch {
            withContext(Dispatchers.IO) {
                val csv = Backup.toCsv(app.repo.snapshot())
                ctx.contentResolver.openOutputStream(uri)?.use { it.write(("﻿" + csv).toByteArray()) }
            }
            snackbar.showSnackbar(ctx.getString(R.string.backup_saved))
        }
    }
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) scope.launch {
            val snap = withContext(Dispatchers.IO) {
                runCatching { Backup.fromCsv(ctx.contentResolver.openInputStream(uri)!!.use { it.readBytes().toString(Charsets.UTF_8) }) }.getOrNull()
            }
            if (snap == null) snackbar.showSnackbar(ctx.getString(R.string.backup_invalid)) else restore = snap
        }
    }

    ScreenScaffold(title = stringResource(R.string.settings), onBack = { nav.popBackStack() }) { pad ->
        Column(Modifier.fillMaxSize().padding(pad).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp)) {
            SectionLabel(stringResource(R.string.set_language))
            Chips(listOf("ca" to "Català", "es" to "Español"), if (spanish) "es" else "ca") { tag ->
                AppCompatDelegate.setApplicationLocales(LocaleListCompat.forLanguageTags(tag))
            }

            SectionLabel(stringResource(R.string.set_theme))
            Chips(
                listOf(ThemeMode.SYSTEM to stringResource(R.string.theme_system), ThemeMode.LIGHT to stringResource(R.string.theme_light), ThemeMode.DARK to stringResource(R.string.theme_dark)),
                s.theme,
            ) { v -> set { it.copy(theme = v) } }

            SectionLabel(stringResource(R.string.set_workout))
            Text(stringResource(R.string.set_timer_mode), style = MaterialTheme.typography.bodyLarge)
            Chips(
                listOf(TimerMode.AUTO to stringResource(R.string.timer_auto), TimerMode.TAP to stringResource(R.string.timer_tap), TimerMode.OFF to stringResource(R.string.timer_off)),
                s.timerMode,
            ) { v -> set { it.copy(timerMode = v) } }
            Spacer(Modifier.height(8.dp))
            Text(stringResource(R.string.set_default_rest), style = MaterialTheme.typography.bodyLarge)
            Chips(listOf(60, 90, 120, 150, 180, 240).map { it to fmtClock(it.toLong()) }, s.defaultRestSec) { v -> set { it.copy(defaultRestSec = v) } }
            SwitchRow(stringResource(R.string.set_keep_screen), s.keepScreenOn) { v -> set { it.copy(keepScreenOn = v) } }
            SwitchRow(stringResource(R.string.set_warmup), s.warmup) { v -> set { it.copy(warmup = v) } }
            SwitchRow(stringResource(R.string.set_progression), s.progression) { v -> set { it.copy(progression = v) } }
            if (s.progression) {
                Text(stringResource(R.string.set_increment), style = MaterialTheme.typography.bodyLarge)
                Chips(listOf(1.0, 1.25, 2.0, 2.5, 5.0).map { it to fmtKg(it) + " kg" }, s.increment) { v -> set { it.copy(increment = v) } }
            }

            SectionLabel(stringResource(R.string.set_plan))
            Text(stringResource(R.string.set_days), style = MaterialTheme.typography.bodyLarge)
            Chips((2..6).map { it to it.toString() }, s.daysPerWeek) { v -> set { it.copy(daysPerWeek = v) } }
            Spacer(Modifier.height(8.dp))
            Text(stringResource(R.string.field_goal), style = MaterialTheme.typography.bodyLarge)
            Chips(listOf(Goal.HYPERTROPHY to stringResource(R.string.goal_hypertrophy), Goal.STRENGTH to stringResource(R.string.goal_strength)), s.goal) { v ->
                set { it.copy(goal = v) }
            }

            SectionLabel(stringResource(R.string.set_data))
            OutlinedButton(onClick = { exportLauncher.launch("gymapp_copia_${LocalDate.now()}.csv") }, modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)) {
                Text(stringResource(R.string.action_export_backup))
            }
            Spacer(Modifier.height(8.dp))
            OutlinedButton(onClick = { importLauncher.launch(arrayOf("text/*", "text/csv", "application/octet-stream")) }, modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)) {
                Text(stringResource(R.string.action_import_backup))
            }
            Spacer(Modifier.height(8.dp))
            OutlinedButton(onClick = { nav.navigate(Routes.import()) }, modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp)) {
                Text(stringResource(R.string.action_import_routine))
            }
            Spacer(Modifier.height(24.dp))
            Text("Gymapp ${BuildConfig.VERSION_NAME}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(32.dp))
        }
    }

    restore?.let { b ->
        ConfirmDialog(
            title = stringResource(R.string.restore_title),
            text = stringResource(R.string.restore_text, b.workouts.size, b.routines.size),
            confirm = stringResource(R.string.action_restore),
            onConfirm = { scope.launch { app.repo.restore(b); nav.goTab(Routes.TODAY) } },
            onDismiss = { restore = null },
        )
    }
}

@Composable
private fun <T> Chips(options: List<Pair<T, String>>, selected: T, onSelect: (T) -> Unit) {
    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(vertical = 4.dp)) {
        items(options) { (v, label) ->
            FilterChip(selected = v == selected, onClick = { onSelect(v) }, label = { Text(label) }, modifier = Modifier.heightIn(min = 48.dp))
        }
    }
}
