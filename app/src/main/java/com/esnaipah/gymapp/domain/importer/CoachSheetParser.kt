package com.esnaipah.gymapp.domain.importer

import com.esnaipah.gymapp.domain.RepTargetParser
import com.esnaipah.gymapp.domain.SetTarget
import java.time.LocalDate
import kotlin.math.roundToInt

/**
 * Llegeix el format de l'entrenadora:
 *  - Un full per setmana ("SEMANA 1", "SEMANA 2"...), amb la data d'inici a la capçalera.
 *  - Blocs "DÍA 1", "DÍA 2"... amb una capçalera N° | Ejercicio | REPS KGs RIR (×4 sèries).
 *  - Cada exercici ocupa dues files: la primera amb l'objectiu (reps i RIR per sèrie) i la segona
 *    amb una nota opcional i el que s'ha fet (reps i kg).
 *  - A la dreta: energia abans de l'entrenament, esforç després i comentaris.
 *  - Un full d'informació amb la "DIVISIÓN SEMANAL" (dies de la setmana i nom de cada dia).
 *
 * La rutina activa és la de l'última setmana; les setmanes amb dades formen l'historial.
 */
object CoachSheetParser {

    private val weekRx = Regex("""^(semana|setmana|week|sem)\s*(\d+)""")

    /** Comprova ràpidament si el llibre té aquest format. */
    fun looksLikeCoachFormat(sheets: List<Sheet>): Boolean = sheets.any { findDayRows(it).isNotEmpty() }

    fun parse(sheets: List<Sheet>, routineName: String, today: LocalDate): ParsedImport {
        val division = parseDivision(sheets)
        val weekSheets = sheets.mapNotNull { s ->
            val m = weekRx.find(ExerciseMatcher.normalize(s.name)) ?: return@mapNotNull null
            m.groupValues[2].toInt() to s
        }.sortedBy { it.first }.map { it.second }
            .ifEmpty { sheets.filter { findDayRows(it).isNotEmpty() } }
        if (weekSheets.isEmpty()) throw ImportException("no_days")

        val weeks = weekSheets.map { parseWeek(it) }

        // Dates d'inici: si falta o no avança, setmana anterior + 7 dies
        val starts = ArrayList<LocalDate?>()
        var prev: LocalDate? = null
        for (w in weeks) {
            val d = w.start
            val fixed = when {
                d == null && prev != null -> prev.plusDays(7)
                d != null && prev != null && !d.isAfter(prev) -> prev.plusDays(7)
                else -> d
            }
            starts += fixed
            prev = fixed ?: prev
        }

        val last = weeks.last()
        val dayNames = last.days.indices.map { i ->
            division.getOrNull(i)?.second?.takeIf { it.isNotBlank() } ?: "Dia ${i + 1}"
        }
        val routineDays = last.days.mapIndexed { i, d ->
            ParsedDay(dayNames[i], d.exercises.map { e ->
                // A la rutina només van les sèries prescrites (amb objectiu)
                e.copy(sets = e.sets.filter { it.target != null }.ifEmpty { e.sets }.map { ParsedSet(it.target) })
            })
        }

        val sessions = mutableListOf<ParsedSession>()
        var skippedFuture = 0
        var skippedCopies = 0
        val offsets = dayOffsets(division, last.days.size)
        weeks.forEachIndexed { wi, w ->
            val start = starts[wi] ?: return@forEachIndexed
            w.days.forEachIndexed { di, d ->
                if (d.exercises.none { e -> e.sets.any { it.isLogged } }) return@forEachIndexed
                val date = start.plusDays(offsets.getOrElse(di) { di.toLong() * 2 })
                if (date.isAfter(today)) { skippedFuture++; return@forEachIndexed }
                // Última setmana: un dia idèntic al de la setmana anterior és una plantilla copiada
                if (wi == weeks.lastIndex && wi > 0) {
                    val prevDay = weeks[wi - 1].days.getOrNull(di)
                    if (prevDay != null && loggedSignature(prevDay) == loggedSignature(d)) {
                        skippedCopies++; return@forEachIndexed
                    }
                }
                sessions += ParsedSession(
                    date = date,
                    dayIndex = di,
                    dayName = division.getOrNull(di)?.second?.takeIf { it.isNotBlank() } ?: "Dia ${di + 1}",
                    exercises = d.exercises.map { e -> e.copy(sets = e.sets.filter { it.isLogged }) }.filter { it.sets.isNotEmpty() },
                    energy = d.energy,
                    effort = d.effort,
                    notes = d.comments,
                    durationMin = d.durationMin,
                )
            }
        }
        return ParsedImport(routineName, routineDays, sessions, skippedFuture, skippedCopies)
    }

    // ---------------------------------------------------------------- estructura interna

    private class WeekData(val start: LocalDate?, val days: List<DayData>)
    private class DayData(
        val exercises: List<ParsedExercise>,
        val energy: Int?,
        val effort: Int?,
        val comments: String?,
        val durationMin: Int?,
    )

    private fun loggedSignature(d: DayData): String =
        d.exercises.joinToString("|") { e -> e.name + ":" + e.sets.joinToString(",") { "${it.reps}x${it.weight}" } }

    private fun findDayRows(sheet: Sheet): List<Pair<Int, Int>> {
        val out = mutableListOf<Pair<Int, Int>>()
        for (r in 1..sheet.maxRow) {
            for (c in 1..minOf(sheet.maxCol, 6)) {
                val s = sheet.string(r, c) ?: continue
                val n = ExerciseMatcher.normalize(s)
                if (Regex("""^(dia|day)\s*\d+""").containsMatchIn(n)) { out += r to c; break }
            }
        }
        return out
    }

    private fun parseWeek(sheet: Sheet): WeekData {
        val dayRows = findDayRows(sheet)
        // Data d'inici: primer serial de data a la capçalera (abans del primer "DÍA"),
        // per no confondre-la amb un rang de repeticions convertit en data
        var start: LocalDate? = null
        val headerEnd = minOf(14, (dayRows.firstOrNull()?.first ?: 15) - 1, sheet.maxRow)
        loop@ for (r in 1..headerEnd) {
            for (c in 1..minOf(8, sheet.maxCol)) {
                val v = sheet[r, c]
                if (v is Double && v >= RepTargetParser.EXCEL_DATE_THRESHOLD && v < 80000) {
                    start = RepTargetParser.excelSerialToDate(v); break@loop
                }
            }
        }
        val days = dayRows.mapIndexed { i, (row, col) ->
            val end = dayRows.getOrNull(i + 1)?.first ?: (sheet.maxRow + 1)
            parseDay(sheet, row, col, end)
        }
        return WeekData(start, days)
    }

    private fun parseDay(sheet: Sheet, dayRow: Int, dayCol: Int, endRow: Int): DayData {
        // Capçalera amb "REPS": les columnes de cada sèrie són REPS, KGs, RIR
        var headerRow = -1
        var repsCols = emptyList<Int>()
        var nameCol = dayCol + 1
        var numCol = dayCol
        for (r in dayRow until endRow) {
            val cols = (1..sheet.maxCol).filter { c -> sheet.string(r, c)?.let { ExerciseMatcher.normalize(it) == "reps" } == true }
            if (cols.isNotEmpty()) {
                headerRow = r
                repsCols = cols
                (1..sheet.maxCol).forEach { c ->
                    val n = sheet.string(r, c)?.let { ExerciseMatcher.normalize(it) } ?: return@forEach
                    if (n.startsWith("ejercicio") || n.startsWith("exercici") || n.startsWith("exercise")) nameCol = c
                    if (n == "n" || n == "n°" || n == "nº" || n == "no" || n == "num") numCol = c
                }
                break
            }
        }
        if (headerRow < 0) repsCols = listOf(dayCol + 2, dayCol + 5, dayCol + 8, dayCol + 11)

        // Durada a la fila del dia (format h.mm: 1.27 = 1 h 27 min)
        val durationMin = (dayCol + 1..sheet.maxCol).firstNotNullOfOrNull { c -> sheet[dayRow, c] as? Double }
            ?.takeIf { it > 0 && it < 5 }
            ?.let { val h = it.toInt(); h * 60 + ((it - h) * 100).roundToInt() }

        val exercises = mutableListOf<ParsedExercise>()
        var energy: Int? = null
        var effort: Int? = null
        var comments: String? = null
        var commentsFound = false
        val firstRow = if (headerRow > 0) headerRow + 1 else dayRow + 1

        for (r in dayRow until endRow) {
            // Panell de la dreta
            for (c in (repsCols.lastOrNull() ?: 1) + 2..sheet.maxCol) {
                val s = sheet.string(r, c) ?: continue
                val n = ExerciseMatcher.normalize(s)
                when {
                    n.contains("energ") -> energy = numberRight(sheet, r, c)?.roundToInt()
                    n.contains("esfuerzo") || n.contains("esforc") || n.contains("rpe") -> effort = numberRight(sheet, r, c)?.roundToInt()
                    n.startsWith("coment") && !commentsFound -> {
                        commentsFound = true
                        comments = (r + 1..minOf(r + 8, endRow - 1)).firstNotNullOfOrNull { rr ->
                            sheet.string(rr, c)?.takeIf { t -> !ExerciseMatcher.normalize(t).let { it.contains("energ") || it.contains("esfuerzo") } }
                        }
                    }
                }
            }
            if (r < firstRow) continue
            val num = sheet[r, numCol]
            val name = sheet.string(r, nameCol)
            val isExerciseRow = name != null && (num is Double || (num as? String)?.trim()?.toIntOrNull() != null)
            if (!isExerciseRow) continue

            // Si la fila següent ja és un altre exercici, no hi ha fila de resultats
            val nextIsExercise = sheet[r + 1, numCol] is Double && sheet.string(r + 1, nameCol) != null
            val note = if (nextIsExercise) null else sheet.string(r + 1, nameCol)
            val sets = repsCols.mapNotNull { rc ->
                val rir = sheet.number(r, rc + 2)?.toFloat()
                val target: SetTarget? = RepTargetParser.parseCell(sheet[r, rc], rir)
                val reps = if (nextIsExercise) null else
                    sheet.number(r + 1, rc)?.takeIf { it > 0 && it < RepTargetParser.EXCEL_DATE_THRESHOLD }?.roundToInt()
                val kg = if (nextIsExercise) null else sheet.number(r + 1, rc + 1)?.takeIf { it >= 0 && it < 2000 }
                if (target == null && reps == null) null else ParsedSet(target, reps, if (reps != null) (kg ?: 0.0) else kg)
            }
            if (sets.isEmpty()) continue
            exercises += ParsedExercise(ExerciseMatcher.cleanDisplay(name!!), note?.let { ExerciseMatcher.cleanDisplay(it) }, sets)
        }
        return DayData(exercises, energy, effort, comments, durationMin)
    }

    private fun numberRight(sheet: Sheet, row: Int, col: Int): Double? =
        (col + 1..minOf(col + 6, sheet.maxCol)).firstNotNullOfOrNull { c -> sheet.number(row, c) }

    /**
     * Divisió setmanal del full d'informació: [(desplaçament des de dilluns, nom del dia)].
     * Ex.: Lunes C.Posterior, Martes Torso, Jueves Pierna, Sábado Torso (+ Abdomen).
     */
    fun parseDivision(sheets: List<Sheet>): List<Pair<Long, String>> {
        val weekdays = mapOf(
            "lunes" to 0L, "dilluns" to 0L, "monday" to 0L,
            "martes" to 1L, "dimarts" to 1L, "tuesday" to 1L,
            "miercoles" to 2L, "dimecres" to 2L, "wednesday" to 2L,
            "jueves" to 3L, "dijous" to 3L, "thursday" to 3L,
            "viernes" to 4L, "divendres" to 4L, "friday" to 4L,
            "sabado" to 5L, "dissabte" to 5L, "saturday" to 5L,
            "domingo" to 6L, "diumenge" to 6L, "sunday" to 6L,
        )
        for (s in sheets) {
            for (r in 1..s.maxRow) for (c in 1..s.maxCol) {
                val t = s.string(r, c) ?: continue
                val n = ExerciseMatcher.normalize(t)
                if (!(n.contains("division semanal") || n.contains("divisio setmanal"))) continue
                // Fila de dies de la setmana just a sota
                for (wr in r + 1..minOf(r + 3, s.maxRow)) {
                    val cols = (1..s.maxCol).filter { cc -> s.string(wr, cc)?.let { weekdays.containsKey(ExerciseMatcher.normalize(it)) } == true }
                    if (cols.isEmpty()) continue
                    return cols.map { cc ->
                        val off = weekdays.getValue(ExerciseMatcher.normalize(s.string(wr, cc)!!))
                        val parts = (wr + 1..minOf(wr + 3, s.maxRow)).mapNotNull { rr -> s.string(rr, cc) }
                        off to parts.joinToString(" + ") { ExerciseMatcher.cleanDisplay(it) }
                    }
                }
            }
        }
        return emptyList()
    }

    /** Dies des de dilluns per a cada dia de la rutina. */
    private fun dayOffsets(division: List<Pair<Long, String>>, count: Int): List<Long> {
        if (division.size >= count && count > 0) return division.map { it.first }
        return when (count) {
            1 -> listOf(0)
            2 -> listOf(0, 3)
            3 -> listOf(0, 2, 4)
            4 -> listOf(0, 1, 3, 5)
            5 -> listOf(0, 1, 2, 3, 4)
            else -> List(count) { it.toLong().coerceAtMost(6) }
        }
    }
}
