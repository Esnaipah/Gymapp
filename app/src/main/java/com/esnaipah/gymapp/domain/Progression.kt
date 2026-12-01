package com.esnaipah.gymapp.domain

/** Suggeriment de progressió per a la sessió d'avui. */
data class Suggestion(val weight: Double, val reps: Int, val kind: Kind) {
    enum class Kind { ADD_WEIGHT, ADD_REPS, KEEP }
}

/**
 * Doble progressió: primer s'omple el rang de repeticions i, quan totes les sèries
 * arriben al màxim sense passar-se d'esforç, es puja el pes i es torna al mínim.
 */
object Progression {

    fun suggest(
        lastSession: List<LoggedSet>,
        target: SetTarget?,
        increment: Double,
    ): Suggestion? {
        if (target == null || target.kind != TargetKind.REPS) return null
        val min = target.min ?: return null
        val top = target.top ?: min
        val working = lastSession.filter { it.done && !it.warmup && it.reps > 0 }
        if (working.isEmpty()) return null
        val topWeight = working.maxOf { it.weight }
        val atTop = working.filter { it.weight == topWeight }

        // Si es va anar més a prop del fallo del que tocava, no pugem.
        val tooHard = target.rir != null && atTop.any { it.rir != null && it.rir < target.rir - 1f }
        val allAtTop = atTop.all { it.reps >= top }

        return when {
            allAtTop && !tooHard && topWeight > 0 ->
                Suggestion(Calc.roundTo(topWeight + increment, increment.coerceAtLeast(0.5)), min, Suggestion.Kind.ADD_WEIGHT)
            allAtTop && !tooHard && topWeight == 0.0 ->
                Suggestion(0.0, top + 1, Suggestion.Kind.ADD_REPS)
            tooHard -> Suggestion(topWeight, atTop.minOf { it.reps }.coerceAtLeast(min), Suggestion.Kind.KEEP)
            else -> {
                val weakest = atTop.minOf { it.reps }
                Suggestion(topWeight, (weakest + 1).coerceIn(min, top), Suggestion.Kind.ADD_REPS)
            }
        }
    }
}
