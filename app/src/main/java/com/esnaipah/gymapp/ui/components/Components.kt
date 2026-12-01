@file:OptIn(ExperimentalMaterial3Api::class)

package com.esnaipah.gymapp.ui.components

import android.provider.Settings
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.esnaipah.gymapp.R
import com.esnaipah.gymapp.domain.Equipment
import com.esnaipah.gymapp.domain.MuscleGroup
import com.esnaipah.gymapp.domain.RoutineText
import com.esnaipah.gymapp.domain.SetTarget
import com.esnaipah.gymapp.domain.TargetKind
import com.esnaipah.gymapp.ui.theme.Numbers
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

// ------------------------------------------------------------------ format

/** 47.5 -> "47,5" */
fun fmtKg(v: Double): String = RoutineText.fmt(v).replace('.', ',')

fun fmtDuration(ms: Long): String {
    val totalMin = ms / 60_000
    val h = totalMin / 60
    val m = totalMin % 60
    return if (h > 0) "${h} h ${m} min" else "$m min"
}

fun fmtClock(sec: Long): String = "%d:%02d".format(sec / 60, sec % 60)

fun fmtVolume(v: Double): String =
    if (v >= 10_000) String.format(Locale.US, "%.1f t", v / 1000).replace('.', ',') else "${v.toLong()} kg"

@Composable
fun fmtDate(d: LocalDate, pattern: String = "EEE d MMM"): String {
    val locale = LocalContext.current.resources.configuration.locales[0]
    return d.format(DateTimeFormatter.ofPattern(pattern, locale))
}

@Composable
fun targetLabel(t: SetTarget?): String = when {
    t == null -> ""
    t.kind == TargetKind.FREE -> stringResource(R.string.target_free)
    else -> t.repsLabel()
}

@Composable
fun isSpanish(): Boolean = LocalContext.current.resources.configuration.locales[0].language == "es"

/** Animacions reduïdes del sistema (escala d'animació a 0). */
@Composable
fun reduceMotion(): Boolean {
    val ctx = LocalContext.current
    return remember {
        runCatching { Settings.Global.getFloat(ctx.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f }.getOrDefault(false)
    }
}

@Composable
fun muscleLabel(m: MuscleGroup): String = stringResource(
    when (m) {
        MuscleGroup.CHEST -> R.string.muscle_chest
        MuscleGroup.BACK -> R.string.muscle_back
        MuscleGroup.SHOULDERS -> R.string.muscle_shoulders
        MuscleGroup.BICEPS -> R.string.muscle_biceps
        MuscleGroup.TRICEPS -> R.string.muscle_triceps
        MuscleGroup.FOREARMS -> R.string.muscle_forearms
        MuscleGroup.QUADS -> R.string.muscle_quads
        MuscleGroup.HAMSTRINGS -> R.string.muscle_hamstrings
        MuscleGroup.GLUTES -> R.string.muscle_glutes
        MuscleGroup.ADDUCTORS -> R.string.muscle_adductors
        MuscleGroup.CALVES -> R.string.muscle_calves
        MuscleGroup.ABS -> R.string.muscle_abs
        MuscleGroup.FULL_BODY -> R.string.muscle_full_body
        MuscleGroup.OTHER -> R.string.muscle_other
    }
)

@Composable
fun equipmentLabel(e: Equipment): String = stringResource(
    when (e) {
        Equipment.BARBELL -> R.string.eq_barbell
        Equipment.DUMBBELL -> R.string.eq_dumbbell
        Equipment.MACHINE -> R.string.eq_machine
        Equipment.CABLE -> R.string.eq_cable
        Equipment.BODYWEIGHT -> R.string.eq_bodyweight
        Equipment.OTHER -> R.string.eq_other
    }
)

// ------------------------------------------------------------------ peces

/** Etiqueta petita en majúscules per separar seccions. */
@Composable
fun SectionLabel(text: String, modifier: Modifier = Modifier) {
    Text(
        text.uppercase(),
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier.padding(top = 20.dp, bottom = 8.dp),
    )
}

/**
 * Detall propi de l'app: una fila de punts, un per sèrie.
 * Ple = fet, anella coure = la sèrie actual, anella grisa = pendent.
 */
@Composable
fun SetDots(total: Int, done: Int, modifier: Modifier = Modifier, size: Dp = 10.dp) {
    val accent = MaterialTheme.colorScheme.secondary
    val idle = MaterialTheme.colorScheme.outline
    val fill = MaterialTheme.colorScheme.onSurface
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        repeat(total) { i ->
            val mod = Modifier.size(size)
            when {
                i < done -> Box(mod.background(fill, CircleShape))
                i == done -> Box(mod.border(2.dp, accent, CircleShape))
                else -> Box(mod.border(1.dp, idle, CircleShape))
            }
        }
    }
}

/** Botó quadrat gran (mínim 56 dp) per a +/−. */
@Composable
fun BigIconButton(icon: ImageVector?, text: String?, contentDescription: String, onClick: () -> Unit, size: Dp = 60.dp) {
    FilledTonalIconButton(onClick = onClick, modifier = Modifier.size(size)) {
        if (icon != null) Icon(icon, contentDescription)
        else Text(text ?: "", style = MaterialTheme.typography.headlineSmall, modifier = Modifier.semantics { this.contentDescription = contentDescription })
    }
}

/** Valor gran amb botons − i + als costats. Tocar el número permet escriure'l. */
@Composable
fun Stepper(
    value: String,
    unit: String,
    onMinus: () -> Unit,
    onPlus: () -> Unit,
    onEdit: () -> Unit,
    minusLabel: String,
    plusLabel: String,
    modifier: Modifier = Modifier,
) {
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        BigIconButton(null, "−", minusLabel, onMinus)
        Column(
            Modifier.weight(1f).heightIn(min = 60.dp).clickable(onClick = onEdit).padding(horizontal = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            Text(value, style = MaterialTheme.typography.displaySmall.merge(Numbers), maxLines = 1)
            Text(unit, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        BigIconButton(Icons.Filled.Add, null, plusLabel, onPlus)
    }
}

@Composable
fun ConfirmDialog(
    title: String,
    text: String,
    confirm: String,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { Text(text) },
        confirmButton = { TextButton(onClick = { onConfirm(); onDismiss() }) { Text(confirm) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}

/** Diàleg per escriure un número. */
@Composable
fun NumberDialog(
    title: String,
    initial: String,
    decimal: Boolean,
    onDone: (Double) -> Unit,
    onDismiss: () -> Unit,
) {
    var text by rememberSaveable { mutableStateOf(initial) }
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it },
                singleLine = true,
                textStyle = MaterialTheme.typography.headlineMedium.merge(Numbers),
                keyboardOptions = KeyboardOptions(keyboardType = if (decimal) KeyboardType.Decimal else KeyboardType.Number),
                modifier = Modifier.focusRequester(focus),
            )
        },
        confirmButton = {
            TextButton(onClick = {
                text.replace(',', '.').toDoubleOrNull()?.let(onDone)
                onDismiss()
            }) { Text(stringResource(R.string.action_ok)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}

/** Diàleg per escriure un text. */
@Composable
fun TextDialog(title: String, initial: String, onDone: (String) -> Unit, onDismiss: () -> Unit, singleLine: Boolean = true) {
    var text by rememberSaveable { mutableStateOf(initial) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = { OutlinedTextField(value = text, onValueChange = { text = it }, singleLine = singleLine, modifier = Modifier.fillMaxWidth()) },
        confirmButton = { TextButton(onClick = { onDone(text.trim()); onDismiss() }) { Text(stringResource(R.string.action_ok)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.action_cancel)) } },
    )
}

/** Estat buit amb una explicació i accions. */
@Composable
fun EmptyState(title: String, text: String, modifier: Modifier = Modifier, actions: @Composable () -> Unit) {
    Column(modifier.fillMaxWidth().padding(vertical = 32.dp, horizontal = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        SetDots(total = 3, done = 0, size = 12.dp)
        Spacer(Modifier.height(20.dp))
        Text(title, style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
        Spacer(Modifier.height(8.dp))
        Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
        Spacer(Modifier.height(24.dp))
        Column(Modifier.widthIn(max = 360.dp).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) { actions() }
    }
}

/** Gràfica de línia senzilla dibuixada a mà (sense llibreries). */
@Composable
fun LineChart(
    points: List<Pair<LocalDate, Double>>,
    modifier: Modifier = Modifier,
    valueFormat: (Double) -> String = { fmtKg(it) },
    description: String = "",
) {
    val line = MaterialTheme.colorScheme.secondary
    val grid = MaterialTheme.colorScheme.outlineVariant
    val label = MaterialTheme.colorScheme.onSurfaceVariant
    if (points.size < 2) {
        Box(modifier.fillMaxWidth().height(160.dp), contentAlignment = Alignment.Center) {
            Text(stringResource(R.string.chart_not_enough), color = label, style = MaterialTheme.typography.bodySmall)
        }
        return
    }
    val minV = points.minOf { it.second }
    val maxV = points.maxOf { it.second }
    Column(modifier.semantics { contentDescription = description }) {
        Row(Modifier.fillMaxWidth()) {
            Text(valueFormat(maxV), style = MaterialTheme.typography.labelSmall, color = label)
            Spacer(Modifier.weight(1f))
            Text(valueFormat(points.last().second), style = MaterialTheme.typography.labelMedium, color = line)
        }
        Canvas(Modifier.fillMaxWidth().height(160.dp).padding(vertical = 8.dp)) {
            val first = points.first().first.toEpochDay().toFloat()
            val span = (points.last().first.toEpochDay() - points.first().first.toEpochDay()).coerceAtLeast(1).toFloat()
            val range = (maxV - minV).takeIf { it > 0 } ?: 1.0
            fun x(d: LocalDate) = (d.toEpochDay() - first) / span * size.width
            fun y(v: Double) = (size.height - ((v - minV) / range * size.height)).toFloat()
            for (i in 0..2) {
                val gy = size.height * i / 2f
                drawLine(grid, Offset(0f, gy), Offset(size.width, gy), strokeWidth = 1f)
            }
            val path = Path()
            points.forEachIndexed { i, (d, v) -> if (i == 0) path.moveTo(x(d), y(v)) else path.lineTo(x(d), y(v)) }
            drawPath(path, line, style = Stroke(width = 2.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
            val (ld, lv) = points.last()
            drawCircle(line, radius = 4.dp.toPx(), center = Offset(x(ld), y(lv)))
        }
        Row(Modifier.fillMaxWidth()) {
            Text(valueFormat(minV), style = MaterialTheme.typography.labelSmall, color = label)
            Spacer(Modifier.weight(1f))
        }
        Row(Modifier.fillMaxWidth()) {
            Text(fmtDate(points.first().first, "MMM yy"), style = MaterialTheme.typography.labelSmall, color = label)
            Spacer(Modifier.weight(1f))
            Text(fmtDate(points.last().first, "d MMM yy"), style = MaterialTheme.typography.labelSmall, color = label)
        }
    }
}

/** Targeta plana (sense ombra) que fa servir tota l'app. */
@Composable
fun FlatCard(modifier: Modifier = Modifier, onClick: (() -> Unit)? = null, content: @Composable () -> Unit) {
    val shape = RoundedCornerShape(20.dp)
    if (onClick != null) {
        Surface(onClick = onClick, modifier = modifier.fillMaxWidth(), shape = shape, color = MaterialTheme.colorScheme.surfaceContainerLow) {
            Box(Modifier.padding(16.dp)) { content() }
        }
    } else {
        Surface(modifier = modifier.fillMaxWidth(), shape = shape, color = MaterialTheme.colorScheme.surfaceContainerLow) {
            Box(Modifier.padding(16.dp)) { content() }
        }
    }
}

/** Fila petita amb etiqueta i valor. */
@Composable
fun StatItem(label: String, value: String, modifier: Modifier = Modifier) {
    Column(modifier) {
        Text(value, style = MaterialTheme.typography.titleLarge.merge(Numbers))
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
fun Spacer8() = Spacer(Modifier.height(8.dp).width(8.dp))

val PlaceholderColor = Color.Unspecified
