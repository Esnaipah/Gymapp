@file:OptIn(ExperimentalMaterial3Api::class)

package com.esnaipah.gymapp.ui.history

import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavHostController
import com.esnaipah.gymapp.R
import com.esnaipah.gymapp.domain.Csv
import com.esnaipah.gymapp.domain.Streak
import com.esnaipah.gymapp.ui.LocalApp
import com.esnaipah.gymapp.ui.Routes
import com.esnaipah.gymapp.ui.components.EmptyState
import com.esnaipah.gymapp.ui.components.FlatCard
import com.esnaipah.gymapp.ui.components.ScreenScaffold
import com.esnaipah.gymapp.ui.components.SectionLabel
import com.esnaipah.gymapp.ui.components.fmtDate
import com.esnaipah.gymapp.ui.components.fmtDuration
import com.esnaipah.gymapp.ui.components.fmtVolume
import com.esnaipah.gymapp.ui.components.isSpanish
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

@Composable
fun HistoryScreen(nav: NavHostController) {
    val app = LocalApp.current
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val spanish = isSpanish()
    val done by app.repo.doneWorkouts.collectAsStateWithLifecycle(emptyList())
    val zone = ZoneId.systemDefault()
    val dates = remember(done) { done.map { Instant.ofEpochMilli(it.workout.startedAt).atZone(zone).toLocalDate() }.toSet() }
    var month by remember { mutableStateOf(YearMonth.now()) }
    var shareMenu by remember { mutableStateOf(false) }

    /** Exporta l'historial llegible a CSV i obre el menú de compartir (WhatsApp, correu...). */
    fun share(days: Long?) {
        scope.launch {
            val to = LocalDate.now()
            val from = if (days == null) LocalDate.of(2000, 1, 1) else to.minusDays(days - 1)
            val header = listOf(
                ctx.getString(R.string.csv_date), ctx.getString(R.string.csv_day), ctx.getString(R.string.csv_exercise), ctx.getString(R.string.csv_set),
                ctx.getString(R.string.csv_target), ctx.getString(R.string.reps), "kg", "RIR", ctx.getString(R.string.csv_note),
                ctx.getString(R.string.csv_energy), ctx.getString(R.string.csv_effort), ctx.getString(R.string.csv_comments),
            )
            val file = withContext(Dispatchers.IO) {
                val rows = app.repo.historyRows(from, to, spanish)
                val text = "﻿" + (listOf(header) + rows).joinToString("\r\n") { Csv.line(it) }
                File(ctx.cacheDir, "exports").apply { mkdirs() }.resolve("gymapp_historial_$to.csv").apply { writeText(text) }
            }
            val uri = FileProvider.getUriForFile(ctx, ctx.packageName + ".files", file)
            val send = Intent(Intent.ACTION_SEND).setType("text/csv").putExtra(Intent.EXTRA_STREAM, uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            ctx.startActivity(Intent.createChooser(send, ctx.getString(R.string.share_history)))
        }
    }

    ScreenScaffold(
        title = stringResource(R.string.tab_history),
        isTab = true,
        actions = {
            Box {
                IconButton(onClick = { shareMenu = true }) { Icon(Icons.Filled.Share, stringResource(R.string.share_history)) }
                DropdownMenu(expanded = shareMenu, onDismissRequest = { shareMenu = false }) {
                    DropdownMenuItem(text = { Text(stringResource(R.string.share_last_week)) }, onClick = { shareMenu = false; share(7) })
                    DropdownMenuItem(text = { Text(stringResource(R.string.share_last_month)) }, onClick = { shareMenu = false; share(31) })
                    DropdownMenuItem(text = { Text(stringResource(R.string.share_all)) }, onClick = { shareMenu = false; share(null) })
                }
            }
        },
    ) { pad ->
        LazyColumn(Modifier.fillMaxSize().padding(pad), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            item {
                MonthCalendar(month, dates, onPrev = { month = month.minusMonths(1) }, onNext = { month = month.plusMonths(1) })
                Spacer(Modifier.height(8.dp))
                Text(
                    stringResource(R.string.streak_line, Streak.weeks(dates, LocalDate.now()), dates.count { YearMonth.from(it) == YearMonth.now() }),
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (done.isEmpty()) item {
                EmptyState(stringResource(R.string.empty_history_title), stringResource(R.string.empty_history_text)) {}
            }
            var lastMonth: YearMonth? = null
            done.forEach { s ->
                val d = Instant.ofEpochMilli(s.workout.startedAt).atZone(zone).toLocalDate()
                val ym = YearMonth.from(d)
                if (ym != lastMonth) {
                    lastMonth = ym
                    item(key = "m$ym") { SectionLabel(fmtDate(d, "MMMM yyyy")) }
                }
                item(key = s.workout.id) {
                    FlatCard(onClick = { nav.navigate(Routes.workoutDetail(s.workout.id)) }) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(s.workout.dayName, style = MaterialTheme.typography.titleMedium)
                                Text(
                                    fmtDate(d) + " · " + s.sets + " " + stringResource(R.string.stat_sets).lowercase() +
                                        (s.workout.endedAt?.let { " · " + fmtDuration(it - s.workout.startedAt) } ?: ""),
                                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Text(fmtVolume(s.volume), style = MaterialTheme.typography.titleMedium)
                        }
                    }
                }
            }
        }
    }
}

/** Calendari mensual amb un punt els dies entrenats. */
@Composable
fun MonthCalendar(month: YearMonth, dates: Set<LocalDate>, onPrev: () -> Unit, onNext: () -> Unit) {
    val today = LocalDate.now()
    Column {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onPrev) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, stringResource(R.string.prev_month)) }
            Text(
                fmtDate(month.atDay(1), "MMMM yyyy").replaceFirstChar { it.uppercase() },
                style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f),
            )
            IconButton(onClick = onNext) { Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, stringResource(R.string.next_month)) }
        }
        val first = month.atDay(1)
        val offset = first.dayOfWeek.value - 1
        val cells = offset + month.lengthOfMonth()
        val rows = (cells + 6) / 7
        Row(Modifier.fillMaxWidth()) {
            (0..6).forEach { i ->
                Text(
                    fmtDate(first.minusDays(offset.toLong()).plusDays(i.toLong()), "EEEEE"),
                    style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f), textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                )
            }
        }
        for (r in 0 until rows) {
            Row(Modifier.fillMaxWidth()) {
                for (c in 0..6) {
                    val idx = r * 7 + c - offset
                    Box(Modifier.weight(1f).aspectRatio(1.3f), contentAlignment = Alignment.Center) {
                        if (idx in 0 until month.lengthOfMonth()) {
                            val d = month.atDay(idx + 1)
                            val has = d in dates
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(
                                    "${idx + 1}", style = MaterialTheme.typography.bodySmall,
                                    color = if (d == today) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.onSurface,
                                )
                                Box(
                                    Modifier.padding(top = 2.dp).size(6.dp)
                                        .background(if (has) MaterialTheme.colorScheme.onSurface else androidx.compose.ui.graphics.Color.Transparent, CircleShape)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
