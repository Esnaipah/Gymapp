package com.esnaipah.gymapp.data.db

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface ExerciseDao {
    @Query("SELECT * FROM exercises WHERE archived = 0 ORDER BY nameCa COLLATE NOCASE")
    fun all(): Flow<List<ExerciseEntity>>

    @Query("SELECT * FROM exercises")
    suspend fun allNow(): List<ExerciseEntity>

    @Query("SELECT * FROM exercises WHERE id = :id")
    suspend fun byId(id: Long): ExerciseEntity?

    @Query("SELECT COUNT(*) FROM exercises")
    suspend fun count(): Int

    @Insert
    suspend fun insert(e: ExerciseEntity): Long

    @Insert
    suspend fun insertAll(list: List<ExerciseEntity>): List<Long>

    @Update
    suspend fun update(e: ExerciseEntity)

    @Query("DELETE FROM exercises")
    suspend fun deleteAll()

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(list: List<ExerciseEntity>)
}

@Dao
interface RoutineDao {
    @Query("SELECT * FROM routines ORDER BY position, id")
    fun all(): Flow<List<RoutineEntity>>

    @Query("SELECT * FROM routines ORDER BY position, id")
    suspend fun allNow(): List<RoutineEntity>

    @Query("SELECT * FROM routines WHERE id = :id")
    suspend fun byId(id: Long): RoutineEntity?

    @Query("SELECT * FROM routines WHERE isActive = 1 LIMIT 1")
    fun active(): Flow<RoutineEntity?>

    @Insert suspend fun insert(r: RoutineEntity): Long
    @Update suspend fun update(r: RoutineEntity)
    @Update suspend fun updateAll(list: List<RoutineEntity>)
    @Delete suspend fun delete(r: RoutineEntity)

    @Query("UPDATE routines SET isActive = (id = :id)")
    suspend fun setActive(id: Long)

    @Query("SELECT * FROM routine_days WHERE routineId = :routineId ORDER BY position")
    suspend fun days(routineId: Long): List<RoutineDayEntity>

    @Query("SELECT * FROM routine_days WHERE routineId = :routineId ORDER BY position")
    fun daysFlow(routineId: Long): Flow<List<RoutineDayEntity>>

    @Query("SELECT * FROM routine_days WHERE id = :id")
    suspend fun day(id: Long): RoutineDayEntity?

    @Query("SELECT * FROM routine_exercises WHERE dayId = :dayId ORDER BY position")
    suspend fun exercises(dayId: Long): List<RoutineExerciseEntity>

    @Query("SELECT * FROM routine_sets WHERE routineExerciseId = :rexId ORDER BY position")
    suspend fun sets(rexId: Long): List<RoutineSetEntity>

    @Query("SELECT * FROM routine_days") suspend fun allDays(): List<RoutineDayEntity>
    @Query("SELECT * FROM routine_exercises") suspend fun allExercises(): List<RoutineExerciseEntity>
    @Query("SELECT * FROM routine_sets") suspend fun allSets(): List<RoutineSetEntity>

    /** Es fa servir per refrescar la pantalla "Avui" quan canvia qualsevol cosa d'una rutina. */
    @Query("SELECT COUNT(*) FROM routine_exercises")
    fun exerciseCountFlow(): Flow<Int>

    @Insert suspend fun insertDay(d: RoutineDayEntity): Long
    @Insert suspend fun insertExercise(e: RoutineExerciseEntity): Long
    @Insert suspend fun insertSets(s: List<RoutineSetEntity>)

    @Query("DELETE FROM routine_days WHERE routineId = :routineId")
    suspend fun deleteDays(routineId: Long)

    @Query("DELETE FROM routines") suspend fun deleteAll()
}

@Dao
interface WorkoutDao {
    @Query("SELECT * FROM workouts WHERE status = 'ACTIVE' ORDER BY startedAt DESC LIMIT 1")
    fun active(): Flow<WorkoutEntity?>

    @Query("SELECT * FROM workouts WHERE status = 'ACTIVE' ORDER BY startedAt DESC LIMIT 1")
    suspend fun activeNow(): WorkoutEntity?

    @Query("SELECT * FROM workouts WHERE id = :id")
    fun byIdFlow(id: Long): Flow<WorkoutEntity?>

    @Query("SELECT * FROM workouts WHERE id = :id")
    suspend fun byId(id: Long): WorkoutEntity?

    @Query("SELECT * FROM workouts WHERE status = 'DONE' ORDER BY startedAt DESC")
    fun done(): Flow<List<WorkoutEntity>>

    @Query("SELECT * FROM workouts WHERE status = 'DONE' AND routineId = :routineId ORDER BY startedAt DESC LIMIT 1")
    suspend fun lastDoneForRoutine(routineId: Long): WorkoutEntity?

    @Query("SELECT * FROM workouts WHERE status = 'DONE' AND startedAt >= :from AND startedAt < :to")
    suspend fun doneBetween(from: Long, to: Long): List<WorkoutEntity>

    @Query("SELECT * FROM workout_exercises WHERE workoutId = :workoutId ORDER BY position")
    fun exercisesFlow(workoutId: Long): Flow<List<WorkoutExerciseEntity>>

    @Query("SELECT * FROM workout_exercises WHERE workoutId = :workoutId ORDER BY position")
    suspend fun exercises(workoutId: Long): List<WorkoutExerciseEntity>

    @Query("SELECT * FROM workout_exercises WHERE id = :id")
    suspend fun exercise(id: Long): WorkoutExerciseEntity?

    @Query("SELECT s.* FROM workout_sets s JOIN workout_exercises we ON s.workoutExerciseId = we.id WHERE we.workoutId = :workoutId ORDER BY we.position, s.position")
    fun setsFlow(workoutId: Long): Flow<List<WorkoutSetEntity>>

    @Query("SELECT * FROM workout_sets WHERE workoutExerciseId = :wexId ORDER BY position")
    suspend fun sets(wexId: Long): List<WorkoutSetEntity>

    @Query(
        """SELECT w.id AS workoutId, w.startedAt AS startedAt, w.dayName AS dayName, we.id AS wexId,
           we.exerciseId AS exerciseId, we.position AS wexPosition, s.position AS setPos, s.weight AS weight,
           s.reps AS reps, s.rir AS rir, s.warmup AS warmup, s.done AS done
           FROM workout_sets s JOIN workout_exercises we ON s.workoutExerciseId = we.id
           JOIN workouts w ON we.workoutId = w.id
           WHERE w.status = 'DONE' AND we.exerciseId = :exerciseId
           ORDER BY w.startedAt DESC, we.position, s.position"""
    )
    fun setsForExercise(exerciseId: Long): Flow<List<SetRow>>

    @Query(
        """SELECT w.id AS workoutId, w.startedAt AS startedAt, w.dayName AS dayName, we.id AS wexId,
           we.exerciseId AS exerciseId, we.position AS wexPosition, s.position AS setPos, s.weight AS weight,
           s.reps AS reps, s.rir AS rir, s.warmup AS warmup, s.done AS done
           FROM workout_sets s JOIN workout_exercises we ON s.workoutExerciseId = we.id
           JOIN workouts w ON we.workoutId = w.id
           WHERE w.status = 'DONE' AND we.exerciseId = :exerciseId AND w.id != :excludeWorkout
           ORDER BY w.startedAt DESC, we.position, s.position"""
    )
    suspend fun setsForExerciseNow(exerciseId: Long, excludeWorkout: Long): List<SetRow>

    @Query(
        """SELECT w.id AS workoutId, w.startedAt AS startedAt, w.dayName AS dayName, we.id AS wexId,
           we.exerciseId AS exerciseId, we.position AS wexPosition, s.position AS setPos, s.weight AS weight,
           s.reps AS reps, s.rir AS rir, s.warmup AS warmup, s.done AS done
           FROM workout_sets s JOIN workout_exercises we ON s.workoutExerciseId = we.id
           JOIN workouts w ON we.workoutId = w.id
           WHERE w.status = 'DONE'
           ORDER BY w.startedAt DESC, we.position, s.position"""
    )
    fun allDoneSets(): Flow<List<SetRow>>

    @Query("SELECT DISTINCT we.exerciseId FROM workout_exercises we JOIN workouts w ON we.workoutId = w.id WHERE w.status = 'DONE'")
    fun exercisesWithHistory(): Flow<List<Long>>

    @Query("SELECT * FROM workouts") suspend fun allNow(): List<WorkoutEntity>
    @Query("SELECT * FROM workout_exercises") suspend fun allExercises(): List<WorkoutExerciseEntity>
    @Query("SELECT * FROM workout_sets") suspend fun allSets(): List<WorkoutSetEntity>

    @Query("SELECT COUNT(*) FROM workouts WHERE status = 'DONE' AND startedAt >= :from AND startedAt < :to AND dayName = :dayName")
    suspend fun countOnDay(from: Long, to: Long, dayName: String): Int

    @Query("SELECT COUNT(*) FROM workouts WHERE startedAt >= :from AND startedAt < :to")
    suspend fun countBetween(from: Long, to: Long): Int

    @Insert suspend fun insert(w: WorkoutEntity): Long
    @Update suspend fun update(w: WorkoutEntity)
    @Delete suspend fun delete(w: WorkoutEntity)
    @Insert suspend fun insertExercise(e: WorkoutExerciseEntity): Long
    @Update suspend fun updateExercise(e: WorkoutExerciseEntity)
    @Update suspend fun updateExercises(list: List<WorkoutExerciseEntity>)
    @Delete suspend fun deleteExercise(e: WorkoutExerciseEntity)
    @Insert suspend fun insertSet(s: WorkoutSetEntity): Long
    @Insert suspend fun insertSets(s: List<WorkoutSetEntity>)
    @Update suspend fun updateSet(s: WorkoutSetEntity)
    @Update suspend fun updateSets(s: List<WorkoutSetEntity>)
    @Delete suspend fun deleteSet(s: WorkoutSetEntity)

    @Query("DELETE FROM workouts") suspend fun deleteAll()
}

@Dao
interface BodyDao {
    @Query("SELECT * FROM body_entries ORDER BY date DESC, id DESC")
    fun all(): Flow<List<BodyEntryEntity>>

    @Query("SELECT * FROM body_entries") suspend fun allNow(): List<BodyEntryEntity>
    @Insert suspend fun insert(e: BodyEntryEntity): Long
    @Insert suspend fun insertAll(list: List<BodyEntryEntity>)
    @Update suspend fun update(e: BodyEntryEntity)
    @Delete suspend fun delete(e: BodyEntryEntity)
    @Query("DELETE FROM body_entries") suspend fun deleteAll()
}
