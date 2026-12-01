package com.esnaipah.gymapp.data

import com.esnaipah.gymapp.data.db.BodyEntryEntity
import com.esnaipah.gymapp.data.db.ExerciseEntity
import com.esnaipah.gymapp.data.db.RoutineDayEntity
import com.esnaipah.gymapp.data.db.RoutineEntity
import com.esnaipah.gymapp.data.db.RoutineExerciseEntity
import com.esnaipah.gymapp.data.db.RoutineSetEntity
import com.esnaipah.gymapp.data.db.WorkoutEntity
import com.esnaipah.gymapp.data.db.WorkoutExerciseEntity
import com.esnaipah.gymapp.data.db.WorkoutSetEntity
import com.esnaipah.gymapp.domain.Csv

/**
 * Còpia de seguretat en un únic CSV. La primera columna indica el tipus de registre
 * (EXERCISE, ROUTINE, DAY...). Es pot obrir amb Excel i tornar a importar.
 */
object Backup {

    const val HEADER = "GYMAPP_BACKUP"
    const val VERSION = 1

    data class Snapshot(
        val exercises: List<ExerciseEntity> = emptyList(),
        val routines: List<RoutineEntity> = emptyList(),
        val days: List<RoutineDayEntity> = emptyList(),
        val routineExercises: List<RoutineExerciseEntity> = emptyList(),
        val routineSets: List<RoutineSetEntity> = emptyList(),
        val workouts: List<WorkoutEntity> = emptyList(),
        val workoutExercises: List<WorkoutExerciseEntity> = emptyList(),
        val workoutSets: List<WorkoutSetEntity> = emptyList(),
        val body: List<BodyEntryEntity> = emptyList(),
    )

    fun toCsv(s: Snapshot): String = buildString {
        fun row(vararg f: Any?) { append(Csv.line(f.toList())).append("\r\n") }
        row(HEADER, VERSION)
        s.exercises.forEach { row("EXERCISE", it.id, it.nameCa, it.nameEs, it.normName, it.aliases, it.muscle, it.equipment, it.isCustom, it.archived) }
        s.routines.forEach { row("ROUTINE", it.id, it.name, it.position, it.isActive, it.source, it.createdAt) }
        s.days.forEach { row("DAY", it.id, it.routineId, it.name, it.position) }
        s.routineExercises.forEach { row("REX", it.id, it.dayId, it.exerciseId, it.position, it.restSec, it.note) }
        s.routineSets.forEach { row("RSET", it.id, it.routineExerciseId, it.position, it.kind, it.repsMin, it.repsMax, it.rir) }
        s.workouts.forEach { row("WORKOUT", it.id, it.routineId, it.dayId, it.dayName, it.startedAt, it.endedAt, it.status, it.notes, it.energy, it.effort, it.source) }
        s.workoutExercises.forEach { row("WEX", it.id, it.workoutId, it.exerciseId, it.position, it.replacedExerciseId, it.note, it.restSec) }
        s.workoutSets.forEach {
            row("WSET", it.id, it.workoutExerciseId, it.position, it.weight, it.reps, it.rir, it.done, it.warmup,
                it.targetKind, it.targetMin, it.targetMax, it.targetRir, it.doneAt)
        }
        s.body.forEach { row("BODY", it.id, it.date, it.weight, it.bodyFat, it.waist, it.chest, it.arm, it.thigh, it.hips, it.note) }
    }

    fun isBackup(text: String): Boolean = text.removePrefix("﻿").trimStart().startsWith(HEADER)

    fun fromCsv(text: String): Snapshot {
        val rows = Csv.parse(text)
        require(rows.isNotEmpty() && rows[0][0] == HEADER) { "not_backup" }
        val ex = mutableListOf<ExerciseEntity>()
        val ro = mutableListOf<RoutineEntity>()
        val da = mutableListOf<RoutineDayEntity>()
        val re = mutableListOf<RoutineExerciseEntity>()
        val rs = mutableListOf<RoutineSetEntity>()
        val wo = mutableListOf<WorkoutEntity>()
        val we = mutableListOf<WorkoutExerciseEntity>()
        val ws = mutableListOf<WorkoutSetEntity>()
        val bo = mutableListOf<BodyEntryEntity>()
        for (r in rows.drop(1)) {
            val f = Fields(r)
            when (r[0]) {
                "EXERCISE" -> ex += ExerciseEntity(f.long(1), f.str(2), f.str(3), f.str(4), f.str(5), f.str(6), f.str(7), f.bool(8), f.bool(9))
                "ROUTINE" -> ro += RoutineEntity(f.long(1), f.str(2), f.int(3), f.bool(4), f.str(5), f.long(6))
                "DAY" -> da += RoutineDayEntity(f.long(1), f.long(2), f.str(3), f.int(4))
                "REX" -> re += RoutineExerciseEntity(f.long(1), f.long(2), f.long(3), f.int(4), f.int(5), f.str(6))
                "RSET" -> rs += RoutineSetEntity(f.long(1), f.long(2), f.int(3), f.str(4), f.intN(5), f.intN(6), f.floatN(7))
                "WORKOUT" -> wo += WorkoutEntity(f.long(1), f.longN(2), f.longN(3), f.str(4), f.long(5), f.longN(6), f.str(7), f.str(8), f.intN(9), f.intN(10), f.str(11))
                "WEX" -> we += WorkoutExerciseEntity(f.long(1), f.long(2), f.long(3), f.int(4), f.longN(5), f.str(6), f.int(7))
                "WSET" -> ws += WorkoutSetEntity(
                    f.long(1), f.long(2), f.int(3), f.double(4), f.int(5), f.floatN(6), f.bool(7), f.bool(8),
                    f.str(9), f.intN(10), f.intN(11), f.floatN(12), f.longN(13),
                )
                "BODY" -> bo += BodyEntryEntity(f.long(1), f.long(2), f.doubleN(3), f.doubleN(4), f.doubleN(5), f.doubleN(6), f.doubleN(7), f.doubleN(8), f.doubleN(9), f.str(10))
            }
        }
        return Snapshot(ex, ro, da, re, rs, wo, we, ws, bo)
    }

    private class Fields(val r: List<String>) {
        fun str(i: Int) = r.getOrElse(i) { "" }
        fun long(i: Int) = str(i).toLong()
        fun longN(i: Int) = str(i).toLongOrNull()
        fun int(i: Int) = str(i).toInt()
        fun intN(i: Int) = str(i).toIntOrNull()
        fun double(i: Int) = str(i).toDouble()
        fun doubleN(i: Int) = str(i).toDoubleOrNull()
        fun floatN(i: Int) = str(i).toFloatOrNull()
        fun bool(i: Int) = str(i).toBoolean()
    }
}
