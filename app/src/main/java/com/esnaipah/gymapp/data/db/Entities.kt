package com.esnaipah.gymapp.data.db

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.esnaipah.gymapp.domain.SetTarget
import com.esnaipah.gymapp.domain.TargetKind

/** Exercici de la biblioteca. Té nom en català i en castellà. */
@Entity(tableName = "exercises", indices = [Index("normName")])
data class ExerciseEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val nameCa: String,
    val nameEs: String,
    /** Nom normalitzat (sense accents) per cercar i emparellar en importar. */
    val normName: String,
    /** Altres noms normalitzats separats per "|". */
    val aliases: String = "",
    val muscle: String,
    val equipment: String,
    val isCustom: Boolean = false,
    val archived: Boolean = false,
) {
    fun name(spanish: Boolean) = if (spanish) nameEs else nameCa
}

/** Rutina (un bloc): conté dies. */
@Entity(tableName = "routines")
data class RoutineEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val position: Int = 0,
    val isActive: Boolean = false,
    /** manual | coach | ai | text */
    val source: String = "manual",
    val createdAt: Long = System.currentTimeMillis(),
)

@Entity(
    tableName = "routine_days",
    foreignKeys = [ForeignKey(entity = RoutineEntity::class, parentColumns = ["id"], childColumns = ["routineId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("routineId")],
)
data class RoutineDayEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val routineId: Long,
    val name: String,
    val position: Int,
)

@Entity(
    tableName = "routine_exercises",
    foreignKeys = [ForeignKey(entity = RoutineDayEntity::class, parentColumns = ["id"], childColumns = ["dayId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("dayId"), Index("exerciseId")],
)
data class RoutineExerciseEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val dayId: Long,
    val exerciseId: Long,
    val position: Int,
    val restSec: Int = 150,
    val note: String = "",
)

/** Objectiu d'una sèrie dins la rutina (cada sèrie pot tenir el seu). */
@Entity(
    tableName = "routine_sets",
    foreignKeys = [ForeignKey(entity = RoutineExerciseEntity::class, parentColumns = ["id"], childColumns = ["routineExerciseId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("routineExerciseId")],
)
data class RoutineSetEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val routineExerciseId: Long,
    val position: Int,
    val kind: String = TargetKind.REPS.name,
    val repsMin: Int? = null,
    val repsMax: Int? = null,
    val rir: Float? = null,
) {
    fun toTarget() = SetTarget(TargetKind.entries.firstOrNull { it.name == kind } ?: TargetKind.REPS, repsMin, repsMax, rir)
}

/** Entrenament. status: ACTIVE (en curs) o DONE. */
@Entity(tableName = "workouts", indices = [Index("startedAt"), Index("status")])
data class WorkoutEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val routineId: Long? = null,
    val dayId: Long? = null,
    val dayName: String,
    val startedAt: Long,
    val endedAt: Long? = null,
    val status: String = STATUS_ACTIVE,
    val notes: String = "",
    val energy: Int? = null,
    val effort: Int? = null,
    /** app | import */
    val source: String = "app",
) {
    companion object {
        const val STATUS_ACTIVE = "ACTIVE"
        const val STATUS_DONE = "DONE"
    }
}

@Entity(
    tableName = "workout_exercises",
    foreignKeys = [ForeignKey(entity = WorkoutEntity::class, parentColumns = ["id"], childColumns = ["workoutId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("workoutId"), Index("exerciseId")],
)
data class WorkoutExerciseEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val workoutId: Long,
    val exerciseId: Long,
    val position: Int,
    /** Si s'ha substituït només per avui, l'exercici original de la rutina. */
    val replacedExerciseId: Long? = null,
    val note: String = "",
    val restSec: Int = 150,
)

@Entity(
    tableName = "workout_sets",
    foreignKeys = [ForeignKey(entity = WorkoutExerciseEntity::class, parentColumns = ["id"], childColumns = ["workoutExerciseId"], onDelete = ForeignKey.CASCADE)],
    indices = [Index("workoutExerciseId")],
)
data class WorkoutSetEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val workoutExerciseId: Long,
    val position: Int,
    val weight: Double = 0.0,
    val reps: Int = 0,
    val rir: Float? = null,
    val done: Boolean = false,
    val warmup: Boolean = false,
    val targetKind: String = TargetKind.REPS.name,
    val targetMin: Int? = null,
    val targetMax: Int? = null,
    val targetRir: Float? = null,
    val doneAt: Long? = null,
) {
    fun target(): SetTarget? =
        if (targetMin == null && targetMax == null && targetKind == TargetKind.REPS.name) null
        else SetTarget(TargetKind.entries.firstOrNull { it.name == targetKind } ?: TargetKind.REPS, targetMin, targetMax, targetRir)
}

/** Pes i mesures corporals d'un dia (date = dies des de 1970). */
@Entity(tableName = "body_entries", indices = [Index("date")])
data class BodyEntryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val date: Long,
    val weight: Double? = null,
    val bodyFat: Double? = null,
    val waist: Double? = null,
    val chest: Double? = null,
    val arm: Double? = null,
    val thigh: Double? = null,
    val hips: Double? = null,
    val note: String = "",
)

/** Fila plana d'una sèrie amb el context de l'entrenament (consultes d'historial). */
data class SetRow(
    val workoutId: Long,
    val startedAt: Long,
    val dayName: String,
    val wexId: Long,
    val exerciseId: Long,
    val wexPosition: Int,
    val setPos: Int,
    val weight: Double,
    val reps: Int,
    val rir: Float?,
    val warmup: Boolean,
    val done: Boolean,
)
