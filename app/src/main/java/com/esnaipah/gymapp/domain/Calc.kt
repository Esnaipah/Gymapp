package com.esnaipah.gymapp.domain

import kotlin.math.max

/** Tipus de rècord personal. */
enum class RecordType { MAX_WEIGHT, E1RM, VOLUME, REPS_AT_WEIGHT }

/** Rècords d'un exercici. */
data class Records(
    val maxWeight: Double = 0.0,
    val maxWeightReps: Int = 0,
    val bestE1rm: Double = 0.0,
    val bestVolume: Double = 0.0,
)

/** Càlculs de volum, 1RM estimat i rècords. */
object Calc {

    /**
     * 1RM estimat amb la fórmula d'Epley, sumant les repeticions en reserva (RIR):
     * 10 reps a RIR 2 equivalen a unes 12 reps al fallo.
     */
    fun e1rm(weight: Double, reps: Int, rir: Float? = null): Double {
        if (weight <= 0.0 || reps <= 0) return 0.0
        val effective = reps + (rir ?: 0f).coerceIn(0f, 5f)
        return if (effective <= 1f) weight else weight * (1.0 + effective / 30.0)
    }

    /** Volum (tonatge) = suma de pes × repeticions de les sèries efectives fetes. */
    fun volume(sets: List<LoggedSet>): Double =
        sets.filter { it.done && !it.warmup }.sumOf { it.weight * it.reps }

    fun sessionMaxWeight(sets: List<LoggedSet>): Double =
        sets.filter { it.done && !it.warmup && it.reps > 0 }.maxOfOrNull { it.weight } ?: 0.0

    fun sessionBestE1rm(sets: List<LoggedSet>): Double =
        sets.filter { it.done && !it.warmup }.maxOfOrNull { e1rm(it.weight, it.reps, it.rir) } ?: 0.0

    /** Rècords acumulats sobre totes les sessions donades. */
    fun records(sessions: List<ExerciseSession>): Records {
        var r = Records()
        for (s in sessions) {
            for (set in s.working) {
                if (set.reps <= 0) continue
                if (set.weight > r.maxWeight || (set.weight == r.maxWeight && set.reps > r.maxWeightReps)) {
                    r = r.copy(maxWeight = set.weight, maxWeightReps = set.reps)
                }
                r = r.copy(bestE1rm = max(r.bestE1rm, e1rm(set.weight, set.reps, set.rir)))
            }
            r = r.copy(bestVolume = max(r.bestVolume, volume(s.sets)))
        }
        return r
    }

    /**
     * Rècords nous aconseguits a [current] respecte de l'historial anterior [previous].
     * La primera vegada que es fa un exercici no compta com a rècord (no hi ha referència).
     */
    fun newRecords(previous: List<ExerciseSession>, current: List<LoggedSet>): List<RecordType> {
        val prev = previous.filter { it.working.isNotEmpty() }
        val work = current.filter { it.done && !it.warmup && it.reps > 0 }
        if (prev.isEmpty() || work.isEmpty()) return emptyList()
        val before = records(prev)
        val eps = 0.001
        val out = mutableListOf<RecordType>()
        val maxW = work.maxOf { it.weight }
        if (maxW > before.maxWeight + eps && maxW > 0) out += RecordType.MAX_WEIGHT
        if (sessionBestE1rm(work) > before.bestE1rm + eps) out += RecordType.E1RM
        if (volume(work) > before.bestVolume + eps) out += RecordType.VOLUME
        if (RecordType.MAX_WEIGHT !in out) {
            // Més repeticions que mai amb el mateix pes màxim
            val prevBestRepsAtW = prev.flatMap { it.working }.filter { it.weight == maxW }.maxOfOrNull { it.reps } ?: 0
            val nowReps = work.filter { it.weight == maxW }.maxOf { it.reps }
            if (prevBestRepsAtW > 0 && nowReps > prevBestRepsAtW) out += RecordType.REPS_AT_WEIGHT
        }
        return out
    }

    /** Arrodoneix al múltiple més proper de l'increment (p. ex. 2,5 kg). */
    fun roundTo(weight: Double, increment: Double): Double {
        if (increment <= 0) return weight
        return Math.round(weight / increment) * increment
    }
}
