package com.esnaipah.gymapp.domain

import java.time.LocalDate

/**
 * Interpreta els objectius de repeticions tal com arriben dels fulls de càlcul.
 *
 * Detall important: Excel converteix "8-12" en la data 8 de desembre. Per això un número
 * gran (un "serial" de data d'Excel) es torna a convertir en el rang dia–mes.
 */
object RepTargetParser {

    private val rangeRx = Regex("""^(\d{1,3})\s*[-–—a/]\s*(\d{1,3})$""")
    private val timeRx = Regex("""^(\d{1,4})\s*("|''|”|s|seg|sec|segons|segundos)$""", RegexOption.IGNORE_CASE)
    private val minRx = Regex("""^(\d{1,3})\s*(min|')$""", RegexOption.IGNORE_CASE)
    private val numRx = Regex("""^(\d{1,3})$""")

    /** Primer dia que considerem un serial de data d'Excel (any 1982). */
    const val EXCEL_DATE_THRESHOLD = 30000.0

    fun excelSerialToDate(serial: Double): LocalDate =
        LocalDate.of(1899, 12, 30).plusDays(serial.toLong())

    /**
     * Converteix el valor d'una cel·la (String o Double) en un objectiu.
     * Retorna null si la cel·la és buida o 0 (sèrie no prescrita).
     */
    fun parseCell(value: Any?, rir: Float? = null): SetTarget? = when (value) {
        null -> null
        is Number -> parseNumber(value.toDouble(), rir)
        else -> parse(value.toString(), rir)
    }

    private fun parseNumber(v: Double, rir: Float?): SetTarget? {
        if (v >= EXCEL_DATE_THRESHOLD) {
            val d = excelSerialToDate(v)
            return range(d.dayOfMonth, d.monthValue, rir)
        }
        val n = v.toInt()
        if (n <= 0) return null
        return SetTarget(TargetKind.REPS, n, n, rir)
    }

    fun parse(raw: String, rir: Float? = null): SetTarget? {
        val s = raw.trim()
        if (s.isEmpty() || s == "0" || s == "-") return null
        if (s.equals("x", ignoreCase = true) || s.equals("lliure", true) || s.equals("libre", true) || s.equals("amrap", true)) {
            return SetTarget(TargetKind.FREE, rir = rir)
        }
        rangeRx.matchEntire(s)?.let { return range(it.groupValues[1].toInt(), it.groupValues[2].toInt(), rir) }
        timeRx.matchEntire(s)?.let { return SetTarget(TargetKind.TIME, it.groupValues[1].toInt(), it.groupValues[1].toInt(), rir) }
        minRx.matchEntire(s)?.let { val sec = it.groupValues[1].toInt() * 60; return SetTarget(TargetKind.TIME, sec, sec, rir) }
        numRx.matchEntire(s)?.let { val n = it.groupValues[1].toInt(); return if (n == 0) null else SetTarget(TargetKind.REPS, n, n, rir) }
        // Format de data escrit com a text ("08/12/2025"): també és un rang convertit per Excel.
        Regex("""^(\d{1,2})/(\d{1,2})/(\d{2,4})$""").matchEntire(s)?.let {
            return range(it.groupValues[1].toInt(), it.groupValues[2].toInt(), rir)
        }
        return null
    }

    private fun range(a: Int, b: Int, rir: Float?): SetTarget {
        val lo = minOf(a, b)
        val hi = maxOf(a, b)
        return SetTarget(TargetKind.REPS, lo, hi, rir)
    }
}
