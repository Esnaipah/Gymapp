package com.esnaipah.gymapp.domain

/** Sèrie d'escalfament: pes i repeticions. */
data class WarmupSet(val weight: Double, val reps: Int)

/**
 * Sèries d'escalfament d'aproximació fins al pes de treball.
 * Sempre almenys una sèrie si el pes de treball és prou alt (com demana l'entrenadora).
 */
object Warmup {

    private const val BAR = 20.0

    fun sets(workWeight: Double, equipment: Equipment, increment: Double = 2.5): List<WarmupSet> {
        if (workWeight <= 0.0 || equipment == Equipment.BODYWEIGHT) return emptyList()
        val raw: List<Pair<Double, Int>> = when (equipment) {
            Equipment.BARBELL -> when {
                workWeight < 40 -> listOf(0.5 to 10)
                workWeight < 80 -> listOf(0.4 to 8, 0.6 to 5, 0.8 to 3)
                else -> listOf(0.4 to 8, 0.6 to 5, 0.75 to 3, 0.85 to 2)
            }
            else -> when {
                workWeight <= 10 -> listOf(0.5 to 10)
                workWeight < 60 -> listOf(0.5 to 10, 0.75 to 5)
                else -> listOf(0.4 to 10, 0.6 to 6, 0.8 to 3)
            }
        }
        val out = mutableListOf<WarmupSet>()
        for ((pct, reps) in raw) {
            var w = Calc.roundTo(workWeight * pct, increment)
            if (equipment == Equipment.BARBELL && w < BAR) w = BAR
            if (w <= 0.0 || w >= workWeight) continue
            if (out.any { it.weight == w }) continue
            out += WarmupSet(w, reps)
        }
        if (out.isEmpty() && workWeight > increment) {
            out += WarmupSet(Calc.roundTo(workWeight / 2, increment).coerceAtLeast(increment), 10)
        }
        return out
    }
}
