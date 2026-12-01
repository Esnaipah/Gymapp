package com.esnaipah.gymapp.domain

/** Valors precarregats d'una sèrie quan comença l'entrenament. */
data class PrefilledSet(val weight: Double, val reps: Int, val rir: Float?, val target: SetTarget?)

/**
 * Precàrrega: cada sèrie d'avui agafa el pes i les repeticions de la mateixa sèrie
 * de l'última sessió d'aquest exercici. Si no hi ha historial, posa el mínim del rang.
 */
object Prefill {

    fun build(targets: List<SetTarget?>, last: List<LoggedSet>?): List<PrefilledSet> {
        val working = last.orEmpty().filter { it.done && !it.warmup }
        val list = if (targets.isEmpty()) {
            // Sense rutina: repetim tantes sèries com la darrera vegada (mínim 3)
            List(maxOf(working.size, 3)) { null as SetTarget? }
        } else targets
        return list.mapIndexed { i, target ->
            val src = working.getOrNull(i) ?: working.lastOrNull()
            val reps = src?.reps ?: defaultReps(target)
            PrefilledSet(
                weight = src?.weight ?: 0.0,
                reps = reps,
                rir = target?.rir ?: src?.rir,
                target = target,
            )
        }
    }

    private fun defaultReps(t: SetTarget?): Int = when {
        t == null -> 10
        t.kind == TargetKind.FREE -> 0
        else -> t.min ?: t.max ?: 10
    }
}
