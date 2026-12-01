package com.esnaipah.gymapp.data

import com.esnaipah.gymapp.data.db.RoutineDayEntity
import com.esnaipah.gymapp.data.db.RoutineEntity
import com.esnaipah.gymapp.data.db.RoutineExerciseEntity
import com.esnaipah.gymapp.data.db.RoutineSetEntity
import com.esnaipah.gymapp.data.db.WorkoutEntity
import com.esnaipah.gymapp.data.db.WorkoutExerciseEntity
import com.esnaipah.gymapp.data.db.WorkoutSetEntity
import com.esnaipah.gymapp.domain.LoggedSet
import com.esnaipah.gymapp.domain.SetTarget

data class RoutineTree(val routine: RoutineEntity, val days: List<DayTree>)
data class DayTree(val day: RoutineDayEntity, val exercises: List<RexTree>)
data class RexTree(val rex: RoutineExerciseEntity, val sets: List<RoutineSetEntity>)

data class WorkoutTree(val workout: WorkoutEntity, val exercises: List<WexTree>)
data class WexTree(val wex: WorkoutExerciseEntity, val sets: List<WorkoutSetEntity>)

data class WorkoutSummary(val workout: WorkoutEntity, val volume: Double, val sets: Int, val exercises: Int)

/** Model editable d'una rutina (editor, duplicar, desfer). */
data class EditRoutine(val id: Long = 0, val name: String, val days: List<EditDay>)
data class EditDay(val name: String, val exercises: List<EditExercise>)
data class EditExercise(val exerciseId: Long, val restSec: Int, val note: String, val sets: List<SetTarget>)

fun WorkoutSetEntity.toLogged() = LoggedSet(weight, reps, rir, warmup, done)

fun RoutineTree.toEdit() = EditRoutine(
    id = routine.id,
    name = routine.name,
    days = days.map { d ->
        EditDay(d.day.name, d.exercises.map { e -> EditExercise(e.rex.exerciseId, e.rex.restSec, e.rex.note, e.sets.map { it.toTarget() }) })
    },
)

data class ImportOutcome(
    val routineId: Long,
    val days: Int,
    val sessionsImported: Int,
    val sessionsSkipped: Int,
    val newExercises: Int,
)
