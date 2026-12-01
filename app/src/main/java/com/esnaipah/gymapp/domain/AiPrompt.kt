package com.esnaipah.gymapp.domain

import java.util.Locale

/** Vista simplificada d'una rutina per exportar-la com a text. */
data class TextExercise(val name: String, val targets: List<SetTarget?>, val restSec: Int?, val note: String?)
data class TextDay(val name: String, val exercises: List<TextExercise>)

/** Rendiment recent d'un exercici, per donar context a la IA. */
data class ExerciseTrend(val name: String, val sessions: Int, val firstTop: String, val lastTop: String, val change: String)

/** Preferències del formulari "Generar amb IA". */
data class AiPreferences(
    val goal: Goal = Goal.HYPERTROPHY,
    val daysPerWeek: Int = 3,
    val minutes: Int = 75,
    val split: String = "",
    val equipment: String = "",
    val focus: String = "",
    val limitations: String = "",
    val keepExercises: Boolean = true,
)

object RoutineText {

    /** Exporta una rutina al format de text que entén l'importador. */
    fun export(name: String, days: List<TextDay>): String = buildString {
        appendLine("RUTINA: $name")
        for (d in days) {
            appendLine("DIA: ${d.name}")
            for (e in d.exercises) {
                append(e.name).append(" | ").append(setsLabel(e.targets))
                val rir = e.targets.firstNotNullOfOrNull { it?.rir }
                if (rir != null) append(" | RIR ").append(fmt(rir.toDouble()))
                if (e.restSec != null && e.restSec > 0) append(" | ").append(e.restSec).append("s")
                if (!e.note.isNullOrBlank()) append(" | ").append(e.note)
                appendLine()
            }
        }
    }.trimEnd()

    /** "3x8-12" si totes les sèries són iguals; si no, "6-9, 6-9, 12-15". */
    fun setsLabel(targets: List<SetTarget?>): String {
        val ts = targets.map { it?.copy(rir = null) }
        if (ts.isEmpty()) return "3x8-12"
        val first = ts.first()
        return if (ts.all { it == first } && first != null) {
            "${ts.size}x" + label(first)
        } else ts.joinToString(", ") { it?.let(::label) ?: "8-12" }
    }

    private fun label(t: SetTarget): String = when (t.kind) {
        TargetKind.TIME -> "${t.min ?: 30}s"
        TargetKind.FREE -> "10"
        TargetKind.REPS -> if (t.max != null && t.max != t.min) "${t.min}-${t.max}" else "${t.min ?: 10}"
    }

    fun fmt(v: Double): String =
        if (v == Math.floor(v)) v.toLong().toString() else String.format(Locale.US, "%.1f", v)
}

/**
 * Construeix el prompt per enganxar a qualsevol IA (Claude, ChatGPT...).
 * La resposta s'ha d'enganxar a la pantalla d'importar.
 */
object AiPrompt {

    fun build(
        prefs: AiPreferences,
        currentRoutine: String?,
        trends: List<ExerciseTrend>,
        spanish: Boolean,
    ): String = if (spanish) buildEs(prefs, currentRoutine, trends) else buildCa(prefs, currentRoutine, trends)

    private fun formatBlock(es: Boolean) = if (es) """
FORMATO DE RESPUESTA (obligatorio, solo texto plano, sin explicaciones antes ni después, sin markdown):
RUTINA: <nombre del bloque>
DIA: <nombre del día>
<Ejercicio> | <series>x<reps mín>-<reps máx> | RIR <n> | <descanso en segundos>s | <nota opcional>
Si las series de un ejercicio tienen objetivos distintos, escribe la lista: <Ejercicio> | 6-9, 6-9, 12-15 | RIR 2 | 150s
Repite "DIA:" para cada día. Usa nombres de ejercicio en español, claros y habituales en un gimnasio comercial.
""".trim() else """
FORMAT DE RESPOSTA (obligatori, només text pla, sense explicacions abans ni després, sense markdown):
RUTINA: <nom del bloc>
DIA: <nom del dia>
<Exercici> | <sèries>x<reps mín>-<reps màx> | RIR <n> | <descans en segons>s | <nota opcional>
Si les sèries d'un exercici tenen objectius diferents, escriu la llista: <Exercici> | 6-9, 6-9, 12-15 | RIR 2 | 150s
Repeteix "DIA:" per a cada dia. Fes servir noms d'exercici clars i habituals en un gimnàs comercial.
""".trim()

    private fun buildCa(p: AiPreferences, routine: String?, trends: List<ExerciseTrend>) = buildString {
        appendLine("Actua com a entrenador/a de força amb experiència en programació per a persones avançades.")
        appendLine("Crea'm un nou bloc d'entrenament de 4 a 6 setmanes amb aquestes preferències:")
        appendLine("- Objectiu: " + if (p.goal == Goal.STRENGTH) "força" else "guanyar múscul (hipertròfia)")
        appendLine("- Dies per setmana: ${p.daysPerWeek}")
        if (p.split.isNotBlank()) appendLine("- Organització: ${p.split}")
        appendLine("- Durada per sessió: uns ${p.minutes} minuts")
        appendLine("- Nivell: avançat. Esforç mesurat amb RIR (repeticions en reserva).")
        appendLine("- Material: " + p.equipment.ifBlank { "gimnàs comercial complet (barres, manuelles, màquines i politges)" })
        if (p.focus.isNotBlank()) appendLine("- Prioritats o punts febles: ${p.focus}")
        if (p.limitations.isNotBlank()) appendLine("- Lesions o limitacions: ${p.limitations}")
        if (routine != null) {
            appendLine()
            appendLine(if (p.keepExercises) "Rutina actual (mantén els exercicis que funcionen i canvia'n només alguns):" else "Rutina actual (com a referència):")
            appendLine(routine)
        }
        if (trends.isNotEmpty()) {
            appendLine()
            appendLine("Evolució de les últimes setmanes (millor sèrie: primera → última):")
            trends.forEach { appendLine("- ${it.name}: ${it.firstTop} → ${it.lastTop} (${it.change}, ${it.sessions} sessions)") }
        }
        appendLine()
        append(formatBlock(false))
    }

    private fun buildEs(p: AiPreferences, routine: String?, trends: List<ExerciseTrend>) = buildString {
        appendLine("Actúa como entrenador/a de fuerza con experiencia programando para personas avanzadas.")
        appendLine("Créame un nuevo bloque de entrenamiento de 4 a 6 semanas con estas preferencias:")
        appendLine("- Objetivo: " + if (p.goal == Goal.STRENGTH) "fuerza" else "ganar músculo (hipertrofia)")
        appendLine("- Días por semana: ${p.daysPerWeek}")
        if (p.split.isNotBlank()) appendLine("- Organización: ${p.split}")
        appendLine("- Duración por sesión: unos ${p.minutes} minutos")
        appendLine("- Nivel: avanzado. Esfuerzo medido con RIR (repeticiones en reserva).")
        appendLine("- Material: " + p.equipment.ifBlank { "gimnasio comercial completo (barras, mancuernas, máquinas y poleas)" })
        if (p.focus.isNotBlank()) appendLine("- Prioridades o puntos débiles: ${p.focus}")
        if (p.limitations.isNotBlank()) appendLine("- Lesiones o limitaciones: ${p.limitations}")
        if (routine != null) {
            appendLine()
            appendLine(if (p.keepExercises) "Rutina actual (mantén los ejercicios que funcionan y cambia solo algunos):" else "Rutina actual (como referencia):")
            appendLine(routine)
        }
        if (trends.isNotEmpty()) {
            appendLine()
            appendLine("Evolución de las últimas semanas (mejor serie: primera → última):")
            trends.forEach { appendLine("- ${it.name}: ${it.firstTop} → ${it.lastTop} (${it.change}, ${it.sessions} sesiones)") }
        }
        appendLine()
        append(formatBlock(true))
    }

    /** Tendència d'un exercici a partir de les seves sessions (de més antiga a més recent). */
    fun trend(name: String, sessions: List<ExerciseSession>): ExerciseTrend? {
        val withWork = sessions.filter { it.working.isNotEmpty() }.sortedBy { it.date }
        if (withWork.size < 2) return null
        fun top(s: ExerciseSession): LoggedSet = s.working.maxWith(compareBy<LoggedSet> { it.weight }.thenBy { it.reps })
        val a = top(withWork.first())
        val b = top(withWork.last())
        val e1 = Calc.e1rm(a.weight, a.reps, a.rir)
        val e2 = Calc.e1rm(b.weight, b.reps, b.rir)
        val pct = if (e1 > 0) (e2 - e1) / e1 * 100 else 0.0
        val change = (if (pct >= 0) "+" else "") + String.format(Locale.US, "%.0f%%", pct)
        return ExerciseTrend(
            name, withWork.size,
            "${RoutineText.fmt(a.weight)} kg × ${a.reps}",
            "${RoutineText.fmt(b.weight)} kg × ${b.reps}",
            change,
        )
    }
}
