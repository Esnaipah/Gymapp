package com.esnaipah.gymapp.ui.workout

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.esnaipah.gymapp.GymApp
import com.esnaipah.gymapp.data.AppSettings
import com.esnaipah.gymapp.data.TimerMode
import com.esnaipah.gymapp.data.WexTree
import com.esnaipah.gymapp.data.WorkoutTree
import com.esnaipah.gymapp.data.db.ExerciseEntity
import com.esnaipah.gymapp.data.db.WorkoutSetEntity
import com.esnaipah.gymapp.domain.Equipment
import com.esnaipah.gymapp.domain.ExerciseSession
import com.esnaipah.gymapp.domain.MuscleGroup
import com.esnaipah.gymapp.domain.Progression
import com.esnaipah.gymapp.domain.Suggestion
import com.esnaipah.gymapp.timer.RestTimer
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/**
 * Estat i accions del mode entrenament. Cada toc es desa a l'instant a la base de dades,
 * així l'entrenament sobreviu si l'app es tanca.
 */
class WorkoutViewModel(private val app: GymApp, val workoutId: Long) : ViewModel() {

    private val repo = app.repo

    val tree: StateFlow<WorkoutTree?> = repo.workoutTree(workoutId)
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    val exercises: StateFlow<Map<Long, ExerciseEntity>> = repo.exercises
        .map { list -> list.associateBy { it.id } }
        .stateIn(viewModelScope, SharingStarted.Eagerly, emptyMap())

    val settings: StateFlow<AppSettings> = app.settings.flow
        .stateIn(viewModelScope, SharingStarted.Eagerly, AppSettings())

    /** Última sessió de cada exercici (per id d'exercici), sense comptar la d'avui. */
    private val _last = MutableStateFlow<Map<Long, ExerciseSession?>>(emptyMap())
    val last: StateFlow<Map<Long, ExerciseSession?>> = _last.asStateFlow()

    /** Sèrie seleccionada per editar i exercici desplegat. */
    val selectedSet = MutableStateFlow<Long?>(null)
    val expanded = MutableStateFlow<Long?>(null)

    init {
        viewModelScope.launch {
            tree.filterNotNull()
                .map { t -> t.exercises.map { it.wex.exerciseId }.toSet() }
                .distinctUntilChanged()
                .collect { ids ->
                    val current = _last.value.toMutableMap()
                    for (id in ids) if (!current.containsKey(id)) {
                        current[id] = repo.exerciseSessionsNow(id, workoutId).lastOrNull { it.working.isNotEmpty() }
                    }
                    _last.value = current
                }
        }
    }

    fun suggestion(w: WexTree): Suggestion? {
        if (!settings.value.progression) return null
        val lastSession = _last.value[w.wex.exerciseId] ?: return null
        val target = w.sets.firstOrNull { !it.warmup }?.target() ?: return null
        return Progression.suggest(lastSession.sets, target, settings.value.increment)
    }

    fun muscleOf(w: WexTree): MuscleGroup = MuscleGroup.of(exercises.value[w.wex.exerciseId]?.muscle)
    fun equipmentOf(w: WexTree): Equipment = Equipment.of(exercises.value[w.wex.exerciseId]?.equipment)

    // ------------------------------------------------------------------ sèries

    fun adjustWeight(s: WorkoutSetEntity, sign: Int) = launch {
        changeWeight(s, (s.weight + sign * settings.value.increment).coerceAtLeast(0.0))
    }

    fun adjustReps(s: WorkoutSetEntity, delta: Int) = launch { repo.updateSet(s.copy(reps = (s.reps + delta).coerceAtLeast(0))) }
    fun setWeight(s: WorkoutSetEntity, v: Double) = launch { changeWeight(s, v.coerceAtLeast(0.0)) }

    /** Canviar el pes d'una sèrie efectiva arrossega les pendents posteriors que tenien el mateix pes. */
    private suspend fun changeWeight(s: WorkoutSetEntity, newWeight: Double) {
        val wex = tree.value?.exercises?.firstOrNull { e -> e.sets.any { it.id == s.id } }
        val followers = if (s.warmup || s.done || wex == null) emptyList() else
            wex.sets.filter { !it.done && !it.warmup && it.position > s.position && it.weight == s.weight }
        repo.updateSets(listOf(s.copy(weight = newWeight)) + followers.map { it.copy(weight = newWeight) })
    }
    fun setReps(s: WorkoutSetEntity, v: Int) = launch { repo.updateSet(s.copy(reps = v.coerceAtLeast(0))) }
    fun setRir(s: WorkoutSetEntity, v: Float?) = launch { repo.updateSet(s.copy(rir = v)) }

    /**
     * Marca o desmarca una sèrie. En marcar-la, arrenca el descans (si està en mode automàtic)
     * i selecciona la següent sèrie pendent.
     */
    fun toggleDone(s: WorkoutSetEntity, restLabel: String) = launch {
        val nowDone = !s.done
        repo.updateSet(s.copy(done = nowDone, doneAt = if (nowDone) System.currentTimeMillis() else null))
        if (!nowDone) { selectedSet.value = s.id; return@launch }
        val t = tree.value ?: return@launch
        val wex = t.exercises.firstOrNull { e -> e.sets.any { it.id == s.id } } ?: return@launch
        val nextInWex = wex.sets.firstOrNull { !it.done && it.id != s.id && it.position > s.position }
            ?: wex.sets.firstOrNull { !it.done && it.id != s.id }
        if (nextInWex != null) {
            selectedSet.value = nextInWex.id
        } else {
            selectedSet.value = null
            val nextWex = t.exercises.firstOrNull { e -> e.wex.id != wex.wex.id && e.sets.any { !it.done } }
            expanded.value = nextWex?.wex?.id
        }
        val anyPending = t.exercises.any { e -> e.sets.any { !it.done && it.id != s.id } }
        if (anyPending && settings.value.timerMode == TimerMode.AUTO) {
            RestTimer.start(app, if (s.warmup) 60 else wex.wex.restSec, restLabel)
        }
    }

    fun startRest(seconds: Int, label: String) = RestTimer.start(app, seconds, label)

    fun addSet(wexId: Long) = launch { selectedSet.value = repo.addSet(wexId) }

    fun deleteSet(s: WorkoutSetEntity, onDeleted: (WorkoutSetEntity) -> Unit) = launch {
        repo.deleteSet(s); onDeleted(s)
    }

    fun restoreSet(s: WorkoutSetEntity) = launch { repo.restoreSet(s) }

    fun applySuggestion(w: WexTree, sug: Suggestion) = launch {
        repo.updateSets(w.sets.filter { !it.done && !it.warmup }.map { it.copy(weight = sug.weight, reps = sug.reps) })
    }

    // ------------------------------------------------------------------ exercicis

    fun addWarmup(wexId: Long) = launch { repo.addWarmupSets(wexId, settings.value.increment) }

    fun substitute(wexId: Long, exerciseId: Long) = launch {
        _last.value = _last.value + (exerciseId to repo.exerciseSessionsNow(exerciseId, workoutId).lastOrNull { it.working.isNotEmpty() })
        repo.substituteExercise(wexId, exerciseId)
    }

    fun createAndSubstitute(wexId: Long, name: String, muscle: MuscleGroup, eq: Equipment) = launch {
        val id = repo.addExercise(name, muscle.name, eq.name)
        repo.substituteExercise(wexId, id)
    }

    fun addExercise(exerciseId: Long) = launch {
        val id = repo.addExerciseToWorkout(workoutId, exerciseId, settings.value)
        expanded.value = id
    }

    fun createAndAdd(name: String, muscle: MuscleGroup, eq: Equipment) = launch {
        val exId = repo.addExercise(name, muscle.name, eq.name)
        expanded.value = repo.addExerciseToWorkout(workoutId, exId, settings.value)
    }

    fun removeExercise(wexId: Long, onRemoved: (WexTree) -> Unit) = launch {
        repo.deleteWorkoutExercise(wexId)?.let(onRemoved)
    }

    fun restoreExercise(t: WexTree) = launch { repo.restoreWorkoutExercise(t) }
    fun move(wexId: Long, delta: Int) = launch { repo.moveWorkoutExercise(workoutId, wexId, delta) }
    fun setNote(w: WexTree, note: String) = launch { repo.updateWorkoutExercise(w.wex.copy(note = note)) }

    // ------------------------------------------------------------------ entrenament

    fun setEnergy(v: Int) = launch { tree.value?.workout?.let { repo.updateWorkout(it.copy(energy = v)) } }

    fun finish(onDone: () -> Unit) = launch {
        RestTimer.skip(app)
        repo.finishWorkout(workoutId)
        onDone()
    }

    fun discard(onDone: () -> Unit) = launch {
        RestTimer.skip(app)
        repo.deleteWorkout(workoutId)
        onDone()
    }

    private fun launch(block: suspend () -> Unit) { viewModelScope.launch { block() } }
}
