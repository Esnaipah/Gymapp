package com.esnaipah.gymapp

import com.esnaipah.gymapp.data.Backup
import com.esnaipah.gymapp.data.db.BodyEntryEntity
import com.esnaipah.gymapp.data.db.ExerciseEntity
import com.esnaipah.gymapp.data.db.WorkoutEntity
import com.esnaipah.gymapp.data.db.WorkoutSetEntity
import com.esnaipah.gymapp.domain.Csv
import com.esnaipah.gymapp.domain.MuscleGroup
import com.esnaipah.gymapp.domain.RoutineText
import com.esnaipah.gymapp.domain.SetTarget
import com.esnaipah.gymapp.domain.TargetKind
import com.esnaipah.gymapp.domain.TextDay
import com.esnaipah.gymapp.domain.TextExercise
import com.esnaipah.gymapp.domain.importer.CoachSheetParser
import com.esnaipah.gymapp.domain.importer.ExerciseMatcher
import com.esnaipah.gymapp.domain.importer.TextRoutineParser
import com.esnaipah.gymapp.domain.importer.XlsxReader
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/** Proves d'importació (Excel de l'entrenadora, text, IA) i de la còpia de seguretat. */
class ImportTest {

    private fun fixture() = XlsxReader.read(javaClass.classLoader!!.getResourceAsStream("coach_sample.xlsx")!!)
    private val today = LocalDate.of(2026, 12, 1)

    @Test fun readsWorkbook() {
        val sheets = fixture()
        assertEquals(listOf("INFORMACIÓN.", "SEMANA 1", "SEMANA 2", "SEMANA 3", "SEMANA 4", "SEMANA 5"), sheets.map { it.name })
        assertTrue(CoachSheetParser.looksLikeCoachFormat(sheets))
    }

    @Test fun divisionFromInfoSheet() {
        val div = CoachSheetParser.parseDivision(fixture())
        assertEquals(listOf(0L, 2L, 4L), div.map { it.first })
        assertEquals(listOf("Pierna", "Torso", "Full body + Abdomen"), div.map { it.second })
    }

    @Test fun routineFromLastWeek() {
        val p = CoachSheetParser.parse(fixture(), "Bloque test", today)
        assertEquals("Bloque test", p.routineName)
        assertEquals(3, p.days.size)
        assertEquals("Pierna", p.days[0].name)
        val hack = p.days[0].exercises[0]
        assertEquals("Sentadilla hack", hack.name)
        // Rangs que Excel havia convertit en dates
        assertEquals(listOf(SetTarget(TargetKind.REPS, 6, 9, 2f), SetTarget(TargetKind.REPS, 6, 9, 2f), SetTarget(TargetKind.REPS, 12, 15, 2f)),
            hack.sets.map { it.target })
        // Sèrie sense objectiu (només RIR) no compta
        assertEquals(2, p.days[0].exercises[1].sets.size)
        assertEquals("Agarre neutro", p.days[0].exercises[1].note)
        // "x" = lliure, 0 = no prescrita
        assertEquals(listOf(TargetKind.FREE, TargetKind.FREE), p.days[0].exercises[2].sets.map { it.target?.kind })
        // 60" = temps
        assertEquals(TargetKind.TIME, p.days[2].exercises[1].sets[0].target?.kind)
        assertEquals(SetTarget(TargetKind.REPS, 12, 12, 2f), p.days[1].exercises[1].sets[0].target)
    }

    @Test fun historyWithFixedDates() {
        val p = CoachSheetParser.parse(fixture(), "B", today)
        // S1: 3 dies, S2: 3, S3: 1, S4: 2, S5 és futura
        assertEquals(9, p.sessions.size)
        assertEquals(3, p.skippedFuture)
        assertEquals(53, p.loggedSetCount)
        val dates = p.sessions.map { it.date }.distinct().sorted()
        assertEquals(LocalDate.of(2026, 1, 5), dates.first())
        // S2 tenia la mateixa data que S1 -> +7 dies; S3 sense data -> +7 més
        assertTrue(LocalDate.of(2026, 1, 12) in dates)
        assertTrue(LocalDate.of(2026, 1, 19) in dates)
        assertTrue(LocalDate.of(2026, 1, 28) in dates) // S4 dia 2 (dimecres)
        val first = p.sessions.first { it.date == LocalDate.of(2026, 1, 5) }
        assertEquals("Pierna", first.dayName)
        assertEquals(8, first.energy)
        assertEquals(9, first.effort)
        assertEquals(87, first.durationMin)
        assertEquals("Comentario dia 1", first.notes)
        val hack = first.exercises.first()
        assertEquals(listOf(10, 11, 12), hack.sets.map { it.reps })
        assertEquals(listOf(50.0, 50.0, 50.0), hack.sets.map { it.weight })
    }

    @Test fun lastWeekCopyIsSkipped() {
        // Si la darrera setmana és una còpia de l'anterior, no s'importa
        val sheets = fixture().filter { it.name != "SEMANA 5" }
        val p = CoachSheetParser.parse(sheets, "B", today)
        // S4 dia 0 és idèntic a S3 dia 0 -> plantilla copiada
        assertEquals(1, p.skippedCopies)
        assertEquals(8, p.sessions.size)
    }

    @Test fun textFormatRoundTrip() {
        val text = """
            RUTINA: Bloc 6
            DIA: Cama
            Hack squat | 3x8-12 | RIR 2 | 150s | peus amunt
            - Premsa 45° | 6-9, 6-9, 12-15 | RIR 1 | 2min
            Extensió de quàdriceps 4x12
            DIA 2 - Tors
            1. Press inclinat amb manuelles | 3 x 10-12 | RIR 2 | 2:30
            Planxa | 3x45s
        """.trimIndent()
        val p = TextRoutineParser.parse(text)
        assertEquals("Bloc 6", p.routineName)
        assertEquals(listOf("Cama", "Tors"), p.days.map { it.name })
        val hack = p.days[0].exercises[0]
        assertEquals("Hack squat", hack.name)
        assertEquals(3, hack.sets.size)
        assertEquals(SetTarget(TargetKind.REPS, 8, 12, 2f), hack.sets[0].target)
        assertEquals(150, hack.restSec)
        assertEquals("peus amunt", hack.note)
        val premsa = p.days[0].exercises[1]
        assertEquals(listOf(6, 6, 12), premsa.sets.map { it.target?.min })
        assertEquals(120, premsa.restSec)
        assertEquals(4, p.days[0].exercises[2].sets.size)
        assertEquals(150, p.days[1].exercises[0].restSec)
        assertEquals(TargetKind.TIME, p.days[1].exercises[1].sets[0].target?.kind)

        // Exportar i tornar a importar dona el mateix
        val exported = RoutineText.export(p.routineName, p.days.map { d ->
            TextDay(d.name, d.exercises.map { e -> TextExercise(e.name, e.sets.map { it.target }, e.restSec, e.note) })
        })
        val again = TextRoutineParser.parse(exported)
        assertEquals(p.days.map { d -> d.exercises.map { it.sets.map { s -> s.target } } }, again.days.map { d -> d.exercises.map { it.sets.map { s -> s.target } } })
        assertEquals(p.days.map { d -> d.exercises.map { it.name } }, again.days.map { d -> d.exercises.map { it.name } })
    }

    @Test fun aiAnswerWithMarkdownNoise() {
        val answer = """
            Aquí tens el bloc:
            ```
            RUTINA: Hipertròfia 4 dies
            DIA: Pierna
            Sentadilla con barra | 4x6-8 | RIR 2 | 180s
            DIA: Torso
            Press banca | 4x6-10 | RPE 8 | 150s
            ```
        """.trimIndent()
        val p = TextRoutineParser.parse(answer)
        assertEquals(2, p.days.size)
        assertEquals(2f, p.days[1].exercises[0].sets[0].target?.rir)
    }

    @Test fun pastedSpreadsheetCells() {
        val tsv = listOf(
            "\tDÍA 1 \t\t\t\t\t\t\t\t\t\t1.27",
            "\tN°\tEjercicio\tREPS\tKGs\tRIR\tREPS\tKGs\tRIR\tREPS\tKGs\tRIR",
            "\t1\tHack-Squat\t6-9\t\t1\t6-9\t\t1\t12-15\t\t1",
            "\t\t\t14\t57,5\t\t13\t57,5\t\t\t\t",
        ).joinToString("\n")
        val p = TextRoutineParser.parse(tsv, "Enganxat")
        assertEquals(1, p.days.size)
        assertEquals("Hack-Squat", p.days[0].exercises[0].name)
        assertEquals(3, p.days[0].exercises[0].sets.size)
    }

    @Test fun guessesMuscleGroups() {
        assertEquals(MuscleGroup.HAMSTRINGS, ExerciseMatcher.guessMuscle("Curl femoral sentado"))
        assertEquals(MuscleGroup.BICEPS, ExerciseMatcher.guessMuscle("Curl bayesian con polea"))
        assertEquals(MuscleGroup.QUADS, ExerciseMatcher.guessMuscle("Extensión de cuádriceps"))
        assertEquals(MuscleGroup.TRICEPS, ExerciseMatcher.guessMuscle("Extensión de tríceps unilateral"))
        assertEquals(MuscleGroup.SHOULDERS, ExerciseMatcher.guessMuscle("Elevaciones laterales pecho apoyado en banco"))
        assertEquals(MuscleGroup.BACK, ExerciseMatcher.guessMuscle("Dominadas agarre supino"))
        assertEquals(MuscleGroup.CHEST, ExerciseMatcher.guessMuscle("Peck deck"))
        assertEquals(MuscleGroup.ADDUCTORS, ExerciseMatcher.guessMuscle("Aducción en máquina"))
        assertEquals(MuscleGroup.GLUTES, ExerciseMatcher.guessMuscle("Abducción en máquina"))
        assertEquals("hack squat", ExerciseMatcher.normalize("Hack-Squat "))
    }

    @Test fun csvQuoting() {
        val line = Csv.line(listOf("a,b", "dit \"hola\"", "multi\nlínia", 3))
        val back = Csv.parse(line + "\r\n")
        assertEquals(listOf(listOf("a,b", "dit \"hola\"", "multi\nlínia", "3")), back)
    }

    @Test fun backupRoundTrip() {
        val snap = Backup.Snapshot(
            exercises = listOf(ExerciseEntity(1, "Pes mort", "Peso muerto", "pes mort", "peso muerto", "HAMSTRINGS", "BARBELL")),
            workouts = listOf(WorkoutEntity(5, null, null, "Cama, dia 1", 1700000000000, 1700003600000, "DONE", "nota amb \"cometes\"", 8, null, "app")),
            workoutSets = listOf(WorkoutSetEntity(9, 3, 0, 102.5, 8, 2f, true, false, "REPS", 6, 9, 2f, 1700000100000)),
            body = listOf(BodyEntryEntity(2, 20000, 81.4, null, 86.0)),
        )
        val back = Backup.fromCsv(Backup.toCsv(snap))
        assertEquals(snap, back)
        assertNotNull(Backup.isBackup(Backup.toCsv(snap)))
    }
}
