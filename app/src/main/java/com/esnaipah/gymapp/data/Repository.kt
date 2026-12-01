package com.esnaipah.gymapp.data

import androidx.room.withTransaction
import com.esnaipah.gymapp.data.db.AppDatabase
import com.esnaipah.gymapp.data.db.BodyEntryEntity
import com.esnaipah.gymapp.data.db.ExerciseEntity
import com.esnaipah.gymapp.data.db.RoutineDayEntity
import com.esnaipah.gymapp.data.db.RoutineEntity
import com.esnaipah.gymapp.data.db.RoutineExerciseEntity
import com.esnaipah.gymapp.data.db.RoutineSetEntity
import com.esnaipah.gymapp.data.db.SetRow
import com.esnaipah.gymapp.data.db.WorkoutEntity
import com.esnaipah.gymapp.data.db.WorkoutExerciseEntity
import com.esnaipah.gymapp.data.db.WorkoutSetEntity
import com.esnaipah.gymapp.domain.Calc
import com.esnaipah.gymapp.domain.Equipment
import com.esnaipah.gymapp.domain.ExerciseSession
import com.esnaipah.gymapp.domain.LoggedSet
import com.esnaipah.gymapp.domain.Prefill
import com.esnaipah.gymapp.domain.SetTarget
import com.esnaipah.gymapp.domain.TargetKind
import com.esnaipah.gymapp.domain.Warmup
import com.esnaipah.gymapp.domain.importer.ExerciseMatcher
import com.esnaipah.gymapp.domain.importer.ParsedImport
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** Accés a les dades de l'app. Totes les escriptures es fan a l'instant (res queda només en memòria). */
@OptIn(ExperimentalCoroutinesApi::class)
class Repository(private val db: AppDatabase) {

    private val exerciseDao = db.exercises()
    private val routineDao = db.routines()
    private val workoutDao = db.workouts()
    private val bodyDao = db.body()
    private val zone: ZoneId get() = ZoneId.systemDefault()

    /** Omple la biblioteca la primera vegada. */
    suspend fun ensureSeeded() {
        if (exerciseDao.count() == 0) exerciseDao.insertAll(Seed.exercises())
    }

    // ------------------------------------------------------------------ exercicis

    val exercises: Flow<List<ExerciseEntity>> = exerciseDao.all()

    suspend fun exercise(id: Long) = exerciseDao.byId(id)

    suspend fun addExercise(name: String, muscle: String, equipment: String): Long =
        exerciseDao.insert(
            ExerciseEntity(
                nameCa = name.trim(), nameEs = name.trim(), normName = ExerciseMatcher.normalize(name),
                muscle = muscle, equipment = equipment, isCustom = true,
            )
        )

    suspend fun updateExercise(e: ExerciseEntity) = exerciseDao.update(e.copy(normName = ExerciseMatcher.normalize(e.nameCa)))

    // ------------------------------------------------------------------ rutines

    val routines: Flow<List<RoutineEntity>> = routineDao.all()

    val activeRoutine: Flow<RoutineTree?> = routineDao.active().flatMapLatest { r ->
        if (r == null) flowOf(null)
        else combine(routineDao.daysFlow(r.id), routineDao.exerciseCountFlow()) { _, _ -> r.id }
            .flatMapLatest { id -> flow { emit(routineTree(id)) } }
    }

    suspend fun routineTree(id: Long): RoutineTree? {
        val r = routineDao.byId(id) ?: return null
        val days = routineDao.days(id).map { d ->
            DayTree(d, routineDao.exercises(d.id).map { e -> RexTree(e, routineDao.sets(e.id)) })
        }
        return RoutineTree(r, days)
    }

    /** Desa (crea o substitueix) una rutina completa. Retorna l'id. */
    suspend fun saveRoutine(edit: EditRoutine, source: String = "manual", activate: Boolean = false): Long = db.withTransaction {
        val existing = if (edit.id != 0L) routineDao.byId(edit.id) else null
        val id = if (existing != null) {
            routineDao.update(existing.copy(name = edit.name))
            routineDao.deleteDays(existing.id)
            existing.id
        } else {
            val pos = (routineDao.allNow().maxOfOrNull { it.position } ?: -1) + 1
            routineDao.insert(RoutineEntity(name = edit.name, position = pos, source = source))
        }
        insertDays(id, edit.days)
        val hasActive = routineDao.allNow().any { it.isActive }
        if (activate || !hasActive) routineDao.setActive(id)
        id
    }

    private suspend fun insertDays(routineId: Long, days: List<EditDay>): List<Long> =
        days.mapIndexed { di, d ->
            val dayId = routineDao.insertDay(RoutineDayEntity(routineId = routineId, name = d.name, position = di))
            d.exercises.forEachIndexed { ei, e ->
                val rexId = routineDao.insertExercise(
                    RoutineExerciseEntity(dayId = dayId, exerciseId = e.exerciseId, position = ei, restSec = e.restSec, note = e.note)
                )
                routineDao.insertSets(e.sets.mapIndexed { si, t ->
                    RoutineSetEntity(routineExerciseId = rexId, position = si, kind = t.kind.name, repsMin = t.min, repsMax = t.max, rir = t.rir)
                })
            }
            dayId
        }

    suspend fun duplicateRoutine(id: Long, suffix: String): Long? {
        val tree = routineTree(id) ?: return null
        val edit = tree.toEdit()
        return saveRoutine(edit.copy(id = 0, name = edit.name + suffix), source = tree.routine.source)
    }

    /** Esborra una rutina. Retorna una còpia per poder desfer. */
    suspend fun deleteRoutine(id: Long): Pair<EditRoutine, Boolean>? = db.withTransaction {
        val tree = routineTree(id) ?: return@withTransaction null
        routineDao.delete(tree.routine)
        if (tree.routine.isActive) routineDao.allNow().firstOrNull()?.let { routineDao.setActive(it.id) }
        tree.toEdit().copy(id = 0) to tree.routine.isActive
    }

    suspend fun setActiveRoutine(id: Long) = routineDao.setActive(id)

    suspend fun moveRoutine(id: Long, delta: Int) = db.withTransaction {
        val list = routineDao.allNow().toMutableList()
        val i = list.indexOfFirst { it.id == id }
        val j = i + delta
        if (i < 0 || j !in list.indices) return@withTransaction
        val tmp = list[i]; list[i] = list[j]; list[j] = tmp
        routineDao.updateAll(list.mapIndexed { p, r -> r.copy(position = p) })
    }

    /** Dia que toca: el següent al darrer fet d'aquesta rutina (si et saltes un dia, simplement continua). */
    suspend fun nextDay(tree: RoutineTree): DayTree? {
        if (tree.days.isEmpty()) return null
        val last = workoutDao.lastDoneForRoutine(tree.routine.id) ?: return tree.days.first()
        val idx = tree.days.indexOfFirst { it.day.id == last.dayId }
            .takeIf { it >= 0 } ?: tree.days.indexOfFirst { it.day.name == last.dayName }
        return if (idx < 0) tree.days.first() else tree.days[(idx + 1) % tree.days.size]
    }

    // ------------------------------------------------------------------ entrenaments

    val activeWorkout: Flow<WorkoutEntity?> = workoutDao.active()

    suspend fun activeWorkoutNow() = workoutDao.activeNow()

    fun workoutTree(id: Long): Flow<WorkoutTree?> =
        combine(workoutDao.byIdFlow(id), workoutDao.exercisesFlow(id), workoutDao.setsFlow(id)) { w, exs, sets ->
            if (w == null) null
            else {
                val byWex = sets.groupBy { it.workoutExerciseId }
                WorkoutTree(w, exs.map { WexTree(it, byWex[it.id].orEmpty()) })
            }
        }

    suspend fun workoutTreeNow(id: Long): WorkoutTree? {
        val w = workoutDao.byId(id) ?: return null
        return WorkoutTree(w, workoutDao.exercises(id).map { WexTree(it, workoutDao.sets(it.id)) })
    }

    /** Comença l'entrenament d'un dia de rutina (o buit si dayId és null). Si n'hi ha un en curs, el retorna. */
    suspend fun startWorkout(dayId: Long?, settings: AppSettings, emptyName: String): Long = db.withTransaction {
        workoutDao.activeNow()?.let { return@withTransaction it.id }
        val day = dayId?.let { routineDao.day(it) }
        val wid = workoutDao.insert(
            WorkoutEntity(routineId = day?.routineId, dayId = day?.id, dayName = day?.name ?: emptyName, startedAt = System.currentTimeMillis())
        )
        if (day != null) {
            val warmedMuscles = mutableSetOf<String>()
            routineDao.exercises(day.id).forEachIndexed { i, rex ->
                val ex = exerciseDao.byId(rex.exerciseId)
                val firstOfMuscle = ex != null && warmedMuscles.add(ex.muscle)
                insertWorkoutExercise(
                    workoutId = wid, exerciseId = rex.exerciseId, position = i,
                    targets = routineDao.sets(rex.id).map { it.toTarget() },
                    restSec = rex.restSec, note = rex.note,
                    warmup = settings.warmup && firstOfMuscle, increment = settings.increment,
                )
            }
        }
        wid
    }

    /** Sèries de l'última sessió d'un exercici (sense comptar l'entrenament actual). */
    suspend fun lastSession(exerciseId: Long, excludeWorkout: Long): List<LoggedSet> {
        val rows = workoutDao.setsForExerciseNow(exerciseId, excludeWorkout)
        val first = rows.firstOrNull() ?: return emptyList()
        return rows.filter { it.wexId == first.wexId }.sortedBy { it.setPos }.map { it.toLogged() }
    }

    private suspend fun insertWorkoutExercise(
        workoutId: Long, exerciseId: Long, position: Int, targets: List<SetTarget>,
        restSec: Int, note: String, warmup: Boolean, increment: Double, replaced: Long? = null,
    ): Long {
        val wexId = workoutDao.insertExercise(
            WorkoutExerciseEntity(workoutId = workoutId, exerciseId = exerciseId, position = position, restSec = restSec, note = note, replacedExerciseId = replaced)
        )
        val last = lastSession(exerciseId, workoutId)
        val pre = Prefill.build(targets, last)
        val sets = mutableListOf<WorkoutSetEntity>()
        val firstWeight = pre.firstOrNull()?.weight ?: 0.0
        if (warmup && firstWeight > 0) {
            val eq = Equipment.of(exerciseDao.byId(exerciseId)?.equipment)
            Warmup.sets(firstWeight, eq, increment).forEach { w ->
                sets += WorkoutSetEntity(workoutExerciseId = wexId, position = sets.size, weight = w.weight, reps = w.reps, warmup = true)
            }
        }
        pre.forEach { p ->
            val t = p.target
            sets += WorkoutSetEntity(
                workoutExerciseId = wexId, position = sets.size, weight = p.weight, reps = p.reps, rir = p.rir,
                targetKind = (t?.kind ?: TargetKind.REPS).name, targetMin = t?.min, targetMax = t?.max, targetRir = t?.rir,
            )
        }
        workoutDao.insertSets(sets)
        return wexId
    }

    suspend fun addExerciseToWorkout(workoutId: Long, exerciseId: Long, settings: AppSettings) = db.withTransaction {
        val pos = workoutDao.exercises(workoutId).size
        val targets = List(3) { SetTarget(TargetKind.REPS, 8, 12, 2f) }
        insertWorkoutExercise(workoutId, exerciseId, pos, targets, settings.defaultRestSec, "", false, settings.increment)
    }

    /** Substitueix un exercici només en aquest entrenament; la rutina no canvia. */
    suspend fun substituteExercise(wexId: Long, newExerciseId: Long) = db.withTransaction {
        val wex = workoutDao.exercise(wexId) ?: return@withTransaction
        workoutDao.updateExercise(wex.copy(exerciseId = newExerciseId, replacedExerciseId = wex.replacedExerciseId ?: wex.exerciseId))
        // Les sèries pendents es tornen a precarregar amb l'historial del nou exercici
        val sets = workoutDao.sets(wexId)
        val pending = sets.filter { !it.done && !it.warmup }
        val last = lastSession(newExerciseId, wex.workoutId)
        val pre = Prefill.build(pending.map { it.target() ?: SetTarget(TargetKind.REPS, it.reps, it.reps) }, last)
        workoutDao.updateSets(pending.mapIndexed { i, s -> s.copy(weight = pre[i].weight, reps = pre[i].reps) })
        sets.filter { it.warmup && !it.done }.forEach { workoutDao.deleteSet(it) }
    }

    suspend fun updateSet(s: WorkoutSetEntity) = workoutDao.updateSet(s)
    suspend fun updateSets(list: List<WorkoutSetEntity>) = workoutDao.updateSets(list)

    suspend fun addSet(wexId: Long): Long {
        val sets = workoutDao.sets(wexId)
        val last = sets.lastOrNull { !it.warmup } ?: sets.lastOrNull()
        val new = (last ?: WorkoutSetEntity(workoutExerciseId = wexId, position = 0, reps = 10))
            .copy(id = 0, position = (sets.maxOfOrNull { it.position } ?: -1) + 1, done = false, warmup = false, doneAt = null)
        return workoutDao.insertSet(new)
    }

    suspend fun addWarmupSets(wexId: Long, increment: Double) = db.withTransaction {
        val wex = workoutDao.exercise(wexId) ?: return@withTransaction
        val sets = workoutDao.sets(wexId)
        val w = sets.firstOrNull { !it.warmup }?.weight ?: return@withTransaction
        val eq = Equipment.of(exerciseDao.byId(wex.exerciseId)?.equipment)
        val warm = Warmup.sets(w, eq, increment)
        if (warm.isEmpty()) return@withTransaction
        // Desplacem les sèries existents i posem l'escalfament al principi
        workoutDao.updateSets(sets.map { it.copy(position = it.position + warm.size) })
        workoutDao.insertSets(warm.mapIndexed { i, ws -> WorkoutSetEntity(workoutExerciseId = wexId, position = i, weight = ws.weight, reps = ws.reps, warmup = true) })
    }

    suspend fun deleteSet(s: WorkoutSetEntity) = workoutDao.deleteSet(s)
    suspend fun restoreSet(s: WorkoutSetEntity) { workoutDao.insertSet(s) }

    suspend fun deleteWorkoutExercise(wexId: Long): WexTree? = db.withTransaction {
        val wex = workoutDao.exercise(wexId) ?: return@withTransaction null
        val tree = WexTree(wex, workoutDao.sets(wexId))
        workoutDao.deleteExercise(wex)
        tree
    }

    suspend fun restoreWorkoutExercise(t: WexTree) = db.withTransaction {
        workoutDao.insertExercise(t.wex)
        workoutDao.insertSets(t.sets)
    }

    suspend fun moveWorkoutExercise(workoutId: Long, wexId: Long, delta: Int) = db.withTransaction {
        val list = workoutDao.exercises(workoutId).toMutableList()
        val i = list.indexOfFirst { it.id == wexId }
        val j = i + delta
        if (i < 0 || j !in list.indices) return@withTransaction
        val tmp = list[i]; list[i] = list[j]; list[j] = tmp
        workoutDao.updateExercises(list.mapIndexed { p, e -> e.copy(position = p) })
    }

    suspend fun updateWorkout(w: WorkoutEntity) = workoutDao.update(w)
    suspend fun updateWorkoutExercise(e: WorkoutExerciseEntity) = workoutDao.updateExercise(e)

    /** Tanca l'entrenament: treu les sèries no fetes i els exercicis buits. */
    suspend fun finishWorkout(id: Long) = db.withTransaction {
        val w = workoutDao.byId(id) ?: return@withTransaction
        for (e in workoutDao.exercises(id)) {
            val sets = workoutDao.sets(e.id)
            sets.filter { !it.done }.forEach { workoutDao.deleteSet(it) }
            if (sets.none { it.done }) workoutDao.deleteExercise(e)
        }
        workoutDao.update(w.copy(status = WorkoutEntity.STATUS_DONE, endedAt = System.currentTimeMillis()))
    }

    suspend fun deleteWorkout(id: Long): WorkoutTree? = db.withTransaction {
        val tree = workoutTreeNow(id) ?: return@withTransaction null
        workoutDao.delete(tree.workout)
        tree
    }

    suspend fun restoreWorkout(t: WorkoutTree) = db.withTransaction {
        workoutDao.insert(t.workout)
        t.exercises.forEach { e -> workoutDao.insertExercise(e.wex); workoutDao.insertSets(e.sets) }
    }

    // ------------------------------------------------------------------ historial i progrés

    val doneWorkouts: Flow<List<WorkoutSummary>> =
        combine(workoutDao.done(), workoutDao.allDoneSets()) { ws, rows ->
            val byWorkout = rows.groupBy { it.workoutId }
            ws.map { w ->
                val r = byWorkout[w.id].orEmpty()
                val logged = r.map { it.toLogged() }
                WorkoutSummary(w, Calc.volume(logged), logged.count { it.done && !it.warmup }, r.map { it.wexId }.distinct().size)
            }
        }

    val exercisesWithHistory: Flow<Set<Long>> = workoutDao.exercisesWithHistory().map { it.toSet() }

    /** Sessions d'un exercici, de la més antiga a la més recent. */
    fun exerciseSessions(exerciseId: Long): Flow<List<ExerciseSession>> =
        workoutDao.setsForExercise(exerciseId).map { rows -> rows.toSessions() }

    suspend fun exerciseSessionsNow(exerciseId: Long, excludeWorkout: Long = -1): List<ExerciseSession> =
        workoutDao.setsForExerciseNow(exerciseId, excludeWorkout).toSessions()

    private fun List<SetRow>.toSessions(): List<ExerciseSession> =
        groupBy { it.workoutId }.map { (wid, rs) ->
            ExerciseSession(
                wid,
                Instant.ofEpochMilli(rs.first().startedAt).atZone(zone).toLocalDate(),
                rs.sortedWith(compareBy({ it.wexPosition }, { it.setPos })).map { it.toLogged() },
            )
        }.sortedBy { it.date }

    private fun SetRow.toLogged() = LoggedSet(weight, reps, rir, warmup, done)

    // ------------------------------------------------------------------ cos

    val bodyEntries: Flow<List<BodyEntryEntity>> = bodyDao.all()
    suspend fun saveBody(e: BodyEntryEntity) { if (e.id == 0L) bodyDao.insert(e) else bodyDao.update(e) }
    suspend fun deleteBody(e: BodyEntryEntity) = bodyDao.delete(e)
    suspend fun restoreBody(e: BodyEntryEntity) { bodyDao.insert(e) }

    // ------------------------------------------------------------------ importar

    /** Troba un exercici pel nom o el crea (amb grup muscular endevinat). */
    private suspend fun resolver(): suspend (String) -> Pair<Long, Boolean> {
        val index = HashMap<String, Long>()
        exerciseDao.allNow().forEach { e ->
            index[e.normName] = e.id
            index.putIfAbsent(ExerciseMatcher.normalize(e.nameEs), e.id)
            e.aliases.split('|').filter { it.isNotBlank() }.forEach { index.putIfAbsent(it, e.id) }
        }
        return { name ->
            val n = ExerciseMatcher.normalize(name)
            val found = index[n]
            if (found != null) found to false
            else {
                val id = exerciseDao.insert(
                    ExerciseEntity(
                        nameCa = name, nameEs = name, normName = n, muscle = ExerciseMatcher.guessMuscle(name).name,
                        equipment = ExerciseMatcher.guessEquipment(name).name, isCustom = true,
                    )
                )
                index[n] = id
                id to true
            }
        }
    }

    /**
     * Desa una importació: crea la rutina (activa) i afegeix l'historial.
     * Els dies que ja tenen un entrenament guardat no es dupliquen (es pot reimportar el bloc següent).
     */
    suspend fun applyImport(p: ParsedImport, source: String, defaultRest: Int): ImportOutcome = db.withTransaction {
        val resolve = resolver()
        var newExercises = 0
        val days = p.days.map { d ->
            EditDay(d.name, d.exercises.map { e ->
                val (id, created) = resolve(e.name)
                if (created) newExercises++
                EditExercise(
                    exerciseId = id, restSec = e.restSec ?: defaultRest, note = e.note.orEmpty(),
                    sets = e.sets.map { it.target ?: SetTarget(TargetKind.REPS, 8, 12) },
                )
            })
        }
        val routineId = saveRoutine(EditRoutine(name = p.routineName, days = days), source = source, activate = true)
        val dayIds = routineDao.days(routineId).map { it.id }

        var imported = 0
        var skipped = 0
        for (s in p.sessions) {
            val start = s.date.atTime(10, 0).atZone(zone).toInstant().toEpochMilli()
            val dayStart = s.date.atStartOfDay(zone).toInstant().toEpochMilli()
            val dayEnd = s.date.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
            if (workoutDao.countBetween(dayStart, dayEnd) > 0) { skipped++; continue }
            val wid = workoutDao.insert(
                WorkoutEntity(
                    routineId = routineId, dayId = dayIds.getOrNull(s.dayIndex), dayName = s.dayName,
                    startedAt = start, endedAt = start + (s.durationMin ?: 60) * 60_000L,
                    status = WorkoutEntity.STATUS_DONE, notes = s.notes.orEmpty(),
                    energy = s.energy, effort = s.effort, source = "import",
                )
            )
            s.exercises.forEachIndexed { i, e ->
                val (exId, created) = resolve(e.name)
                if (created) newExercises++
                val wexId = workoutDao.insertExercise(
                    WorkoutExerciseEntity(workoutId = wid, exerciseId = exId, position = i, note = e.note.orEmpty(), restSec = e.restSec ?: defaultRest)
                )
                workoutDao.insertSets(e.sets.mapIndexed { si, set ->
                    val t = set.target
                    WorkoutSetEntity(
                        workoutExerciseId = wexId, position = si, weight = set.weight ?: 0.0, reps = set.reps ?: 0,
                        rir = t?.rir, done = true, targetKind = (t?.kind ?: TargetKind.REPS).name,
                        targetMin = t?.min, targetMax = t?.max, targetRir = t?.rir, doneAt = start,
                    )
                })
            }
            imported++
        }
        ImportOutcome(routineId, days.size, imported, skipped + p.skippedFuture + p.skippedCopies, newExercises)
    }

    // ------------------------------------------------------------------ còpia de seguretat

    suspend fun snapshot(): Backup.Snapshot = Backup.Snapshot(
        exercises = exerciseDao.allNow(),
        routines = routineDao.allNow(),
        days = routineDao.allDays(),
        routineExercises = routineDao.allExercises(),
        routineSets = routineDao.allSets(),
        workouts = workoutDao.allNow(),
        workoutExercises = workoutDao.allExercises(),
        workoutSets = workoutDao.allSets(),
        body = bodyDao.allNow(),
    )

    /** Substitueix totes les dades per les de la còpia. */
    suspend fun restore(s: Backup.Snapshot) = db.withTransaction {
        workoutDao.deleteAll()
        routineDao.deleteAll()
        bodyDao.deleteAll()
        exerciseDao.deleteAll()
        exerciseDao.upsertAll(s.exercises)
        s.routines.forEach { routineDao.insert(it) }
        s.days.forEach { routineDao.insertDay(it) }
        s.routineExercises.forEach { routineDao.insertExercise(it) }
        routineDao.insertSets(s.routineSets)
        s.workouts.forEach { workoutDao.insert(it) }
        s.workoutExercises.forEach { workoutDao.insertExercise(it) }
        workoutDao.insertSets(s.workoutSets)
        bodyDao.insertAll(s.body)
    }

    /** Taula llegible de l'historial entre dues dates (per enviar a l'entrenadora). */
    suspend fun historyRows(from: LocalDate, to: LocalDate, spanish: Boolean): List<List<Any?>> {
        val fromMs = from.atStartOfDay(zone).toInstant().toEpochMilli()
        val toMs = to.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
        val names = exerciseDao.allNow().associate { it.id to it.name(spanish) }
        val out = mutableListOf<List<Any?>>()
        for (w in workoutDao.doneBetween(fromMs, toMs).sortedBy { it.startedAt }) {
            val date = Instant.ofEpochMilli(w.startedAt).atZone(zone).toLocalDate()
            for (e in workoutDao.exercises(w.id)) {
                val sets = workoutDao.sets(e.id).filter { it.done }
                sets.forEachIndexed { i, s ->
                    out += listOf(
                        date, w.dayName, names[e.exerciseId] ?: "?", if (s.warmup) "E" else (sets.filter { !it.warmup }.indexOf(s) + 1),
                        s.target()?.repsLabel() ?: "", s.reps, RoutineFmt.kg(s.weight), s.rir?.let { RoutineFmt.kg(it.toDouble()) } ?: "",
                        if (i == 0) e.note else "", w.energy ?: "", w.effort ?: "", if (i == 0 && e.position == 0) w.notes else "",
                    )
                }
            }
        }
        return out
    }
}

/** Format de números per a textos i CSV. */
object RoutineFmt {
    fun kg(v: Double): String = com.esnaipah.gymapp.domain.RoutineText.fmt(v)
}
