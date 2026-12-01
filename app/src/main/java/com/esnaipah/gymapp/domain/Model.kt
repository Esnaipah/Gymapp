package com.esnaipah.gymapp.domain

import java.time.LocalDate

/** Tipus d'objectiu d'una sèrie. */
enum class TargetKind { REPS, TIME, FREE }

/**
 * Objectiu d'una sèrie: repeticions (o rang), segons o lliure, i RIR objectiu.
 * Les rutines de l'entrenadora tenen un objectiu diferent per a cada sèrie.
 */
data class SetTarget(
    val kind: TargetKind = TargetKind.REPS,
    val min: Int? = null,
    val max: Int? = null,
    val rir: Float? = null,
) {
    /** Límit superior efectiu del rang (si només hi ha un valor, és el mateix). */
    val top: Int? get() = max ?: min

    /** Text curt: "8–12", "10", "60s" o "–". */
    fun repsLabel(): String = when (kind) {
        TargetKind.REPS -> when {
            min == null -> "–"
            max == null || max == min -> "$min"
            else -> "$min–$max"
        }
        TargetKind.TIME -> if (min != null) "${min}s" else "–"
        TargetKind.FREE -> "·"
    }
}

/** Grups musculars de la biblioteca. */
enum class MuscleGroup {
    CHEST, BACK, SHOULDERS, BICEPS, TRICEPS, FOREARMS, QUADS, HAMSTRINGS, GLUTES, ADDUCTORS, CALVES, ABS, FULL_BODY, OTHER;

    companion object {
        fun of(name: String?): MuscleGroup = entries.firstOrNull { it.name == name } ?: OTHER
    }
}

/** Material necessari. */
enum class Equipment {
    BARBELL, DUMBBELL, MACHINE, CABLE, BODYWEIGHT, OTHER;

    companion object {
        fun of(name: String?): Equipment = entries.firstOrNull { it.name == name } ?: OTHER
    }
}

/** Una sèrie registrada (vista mínima per als càlculs). */
data class LoggedSet(
    val weight: Double,
    val reps: Int,
    val rir: Float? = null,
    val warmup: Boolean = false,
    val done: Boolean = true,
)

/** Una sessió d'un exercici concret: data i sèries. */
data class ExerciseSession(
    val workoutId: Long,
    val date: LocalDate,
    val sets: List<LoggedSet>,
) {
    val working: List<LoggedSet> get() = sets.filter { it.done && !it.warmup }
}

/** Objectiu general de l'entrenament. */
enum class Goal { HYPERTROPHY, STRENGTH }
