package com.esnaipah.gymapp.domain.importer

import com.esnaipah.gymapp.domain.SetTarget
import com.esnaipah.gymapp.domain.TargetKind

/**
 * Format de text senzill per enganxar rutines (escrit a mà o generat per una IA):
 *
 *   RUTINA: Bloc 6
 *   DIA: Cama
 *   Hack squat | 3x8-12 | RIR 2 | 150s | nota opcional
 *   Premsa 45° | 6-9, 6-9, 12-15 | RIR 1
 *   DIA: Tors
 *   - Press inclinat amb manuelles | 3 x 10-12 | RIR 2 | 2min
 *
 * També accepta cel·les copiades d'un full de càlcul amb el format de l'entrenadora
 * (columnes separades per tabuladors).
 */
object TextRoutineParser {

    private val routineRx = Regex("""^(?:#\s*)?(?:rutina|routine|bloc|bloque|programa)\s*[:\-–]\s*(.+)$""", RegexOption.IGNORE_CASE)
    private val dayRx = Regex("""^(?:#{1,3}\s*)?(?:d[ií]a|day)\s*(?:(\d+)\s*[:\-–.]?\s*(.*)|[:\-–.]\s*(.*))$""", RegexOption.IGNORE_CASE)
    private val hashDayRx = Regex("""^#{2,3}\s*(.+)$""")
    private val setsRx = Regex("""(\d{1,2})\s*[x×]\s*(\d{1,3})(?:\s*[-–a]\s*(\d{1,3}))?\s*("|''|s\b|seg\b)?""", RegexOption.IGNORE_CASE)
    private val rirRx = Regex("""\bRIR\s*[:=]?\s*(\d+(?:[.,]\d)?)""", RegexOption.IGNORE_CASE)
    private val rpeRx = Regex("""\bRPE\s*[:=]?\s*(\d+(?:[.,]\d)?)""", RegexOption.IGNORE_CASE)
    private val restRx = Regex("""(?:descans[oa]?\s*[:=]?\s*)?(\d{1,2}):(\d{2})|(\d{2,3})\s*(?:s|seg|segons|segundos)\b|(\d(?:[.,]\d)?)\s*(?:min|minuts|minutos|')""", RegexOption.IGNORE_CASE)
    private val bulletRx = Regex("""^\s*(?:[-*•·]|\d{1,2}[.)])\s+""")

    fun parse(text: String, defaultName: String = "Rutina"): ParsedImport {
        if (text.contains('\t')) {
            val grid = text.lines().map { it.split('\t') }
            val sheet = Sheet.fromGrid("SEMANA 1", grid)
            if (CoachSheetParser.looksLikeCoachFormat(listOf(sheet))) {
                return CoachSheetParser.parse(listOf(sheet), defaultName, java.time.LocalDate.now())
                    .let { it.copy(sessions = emptyList()) }
            }
        }

        var name = defaultName
        val days = mutableListOf<ParsedDay>()
        var currentName: String? = null
        var current = mutableListOf<ParsedExercise>()

        fun closeDay() {
            if (currentName != null || current.isNotEmpty()) {
                days += ParsedDay(currentName ?: "Dia ${days.size + 1}", current.toList())
            }
            current = mutableListOf()
            currentName = null
        }

        for (rawLine in text.lines()) {
            val line = rawLine.trim().trim('`')
            if (line.isEmpty() || line.startsWith("//") || line.startsWith("```")) continue
            val routineMatch = routineRx.matchEntire(line)
            if (routineMatch != null) {
                name = routineMatch.groupValues[1].trim()
                continue
            }
            val dayMatch = dayRx.matchEntire(line)
            if (dayMatch != null && !line.contains('|') && setsRx.find(line) == null) {
                closeDay()
                val num = dayMatch.groupValues[1]
                val label = (dayMatch.groupValues[2].ifEmpty { dayMatch.groupValues[3] }).trim().trim(':', '-', ' ')
                currentName = label.ifEmpty { "Dia ${num.ifEmpty { (days.size + 1).toString() }}" }
                continue
            }
            val hashMatch = hashDayRx.matchEntire(line)
            if (hashMatch != null) {
                closeDay()
                currentName = hashMatch.groupValues[1].trim()
                continue
            }
            if (line.startsWith("#")) continue

            val clean = line.replace(bulletRx, "")
            // Text sense format (p. ex. la introducció d'una IA): només s'accepta dins d'un dia
            val structured = clean.contains('|') || setsRx.containsMatchIn(clean)
            if (!structured && (currentName == null || clean.endsWith(':'))) continue
            parseExercise(clean)?.let { current += it }
        }
        closeDay()
        val cleanDays = days.filter { it.exercises.isNotEmpty() }
        if (cleanDays.isEmpty()) throw ImportException("no_exercises")
        return ParsedImport(name, cleanDays)
    }

    /** Interpreta una línia d'exercici. Retorna null si no sembla un exercici. */
    fun parseExercise(line: String): ParsedExercise? {
        val parts = line.split('|', ';').map { it.trim() }.filter { it.isNotEmpty() }
        if (parts.isEmpty()) return null
        var exName: String
        var rest: List<String>
        if (parts.size > 1) {
            exName = parts[0]; rest = parts.drop(1)
        } else {
            // Sense separadors: el nom és el que hi ha abans de "3x10"
            val m = setsRx.find(line)
            exName = if (m != null) line.substring(0, m.range.first).trim().trimEnd(':', '-', ',') else line
            rest = if (m != null) listOf(line.substring(m.range.first)) else emptyList()
        }
        exName = exName.trim().trimEnd(':', '-', ',')
        if (exName.isEmpty() || exName.length > 80) return null
        val joined = rest.joinToString(" | ")

        val rir = rirRx.find(joined)?.groupValues?.get(1)?.replace(',', '.')?.toFloatOrNull()
            ?: rpeRx.find(joined)?.groupValues?.get(1)?.replace(',', '.')?.toFloatOrNull()?.let { (10f - it).coerceAtLeast(0f) }

        var sets: List<SetTarget> = emptyList()
        val used = mutableSetOf<String>()
        setsRx.find(joined)?.let { m ->
            val count = m.groupValues[1].toInt().coerceIn(1, 12)
            val a = m.groupValues[2].toInt()
            val b = m.groupValues[3].toIntOrNull()
            val isTime = m.groupValues[4].isNotEmpty()
            val t = if (isTime) SetTarget(TargetKind.TIME, a, a, rir) else SetTarget(TargetKind.REPS, a, b ?: a, rir)
            sets = List(count) { t }
            used += m.value.trim()
        }
        if (sets.isEmpty()) {
            // Llista d'objectius per sèrie: "6-9, 6-9, 12-15"
            val listPart = rest.firstOrNull { p -> Regex("""^\s*\d{1,3}(\s*[-–]\s*\d{1,3})?(\s*[,/]\s*\d{1,3}(\s*[-–]\s*\d{1,3})?)+\s*$""").matches(p) }
            if (listPart != null) {
                sets = listPart.split(',', '/').mapNotNull { com.esnaipah.gymapp.domain.RepTargetParser.parse(it.trim(), rir) }
                used += listPart
            }
        }
        if (sets.isEmpty()) sets = List(3) { SetTarget(TargetKind.REPS, 8, 12, rir) }

        // Descans: busquem a les parts que no són sèries
        var restSec: Int? = null
        for (p in rest) {
            if (p in used || rirRx.containsMatchIn(p) && !p.contains("desc", true)) continue
            val m = restRx.find(p) ?: continue
            restSec = when {
                m.groupValues[1].isNotEmpty() -> m.groupValues[1].toInt() * 60 + m.groupValues[2].toInt()
                m.groupValues[3].isNotEmpty() -> m.groupValues[3].toInt()
                m.groupValues[4].isNotEmpty() -> (m.groupValues[4].replace(',', '.').toDouble() * 60).toInt()
                else -> null
            }
            if (restSec != null) { used += p; break }
        }
        // Nota: la primera part restant que no és ni sèries, ni RIR, ni descans
        val note = rest.firstOrNull { p ->
            p !in used && !rirRx.containsMatchIn(p) && !rpeRx.containsMatchIn(p) && setsRx.find(p) == null
        }
        return ParsedExercise(ExerciseMatcher.cleanDisplay(exName), note, sets.map { ParsedSet(it) }, restSec)
    }
}
