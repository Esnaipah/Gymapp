package com.esnaipah.gymapp.domain.importer

import com.esnaipah.gymapp.domain.SetTarget
import java.time.LocalDate

/** Sèrie llegida: objectiu i, si n'hi ha, el que es va fer (reps i kg). */
data class ParsedSet(
    val target: SetTarget?,
    val reps: Int? = null,
    val weight: Double? = null,
) {
    val isLogged: Boolean get() = reps != null && reps > 0
}

data class ParsedExercise(
    val name: String,
    val note: String? = null,
    val sets: List<ParsedSet>,
    val restSec: Int? = null,
)

data class ParsedDay(val name: String, val exercises: List<ParsedExercise>)

/** Un entrenament fet (historial) llegit del fitxer. */
data class ParsedSession(
    val date: LocalDate,
    val dayIndex: Int,
    val dayName: String,
    val exercises: List<ParsedExercise>,
    val energy: Int? = null,
    val effort: Int? = null,
    val notes: String? = null,
    val durationMin: Int? = null,
)

/** Resultat complet d'una importació. */
data class ParsedImport(
    val routineName: String,
    val days: List<ParsedDay>,
    val sessions: List<ParsedSession> = emptyList(),
    val skippedFuture: Int = 0,
    val skippedCopies: Int = 0,
) {
    val exerciseCount: Int get() = days.sumOf { it.exercises.size }
    val loggedSetCount: Int get() = sessions.sumOf { s -> s.exercises.sumOf { e -> e.sets.count { it.isLogged } } }
}

class ImportException(message: String) : Exception(message)
