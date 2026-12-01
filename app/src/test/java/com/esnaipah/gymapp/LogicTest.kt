package com.esnaipah.gymapp

import com.esnaipah.gymapp.domain.Calc
import com.esnaipah.gymapp.domain.Equipment
import com.esnaipah.gymapp.domain.ExerciseSession
import com.esnaipah.gymapp.domain.LoggedSet
import com.esnaipah.gymapp.domain.Prefill
import com.esnaipah.gymapp.domain.Progression
import com.esnaipah.gymapp.domain.RecordType
import com.esnaipah.gymapp.domain.RepTargetParser
import com.esnaipah.gymapp.domain.SetTarget
import com.esnaipah.gymapp.domain.Streak
import com.esnaipah.gymapp.domain.Suggestion
import com.esnaipah.gymapp.domain.TargetKind
import com.esnaipah.gymapp.domain.Warmup
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/** Proves de la lògica: objectius, precàrrega, volum, rècords, progressió, escalfament i ratxa. */
class LogicTest {

    private fun reps(min: Int, max: Int, rir: Float? = null) = SetTarget(TargetKind.REPS, min, max, rir)

    // ------------------------------------------------------------ objectius
    @Test fun excelDateBecomesRange() {
        // 8 de desembre de 2025 = "8-12" convertit per Excel
        val serial = 45999.0 // 2025-12-08
        assertEquals(LocalDate.of(2025, 12, 8), RepTargetParser.excelSerialToDate(serial))
        assertEquals(reps(8, 12, 2f), RepTargetParser.parseCell(serial, 2f))
        // 6 de setembre = "6-9"
        val sep6 = (LocalDate.of(2025, 9, 6).toEpochDay() - LocalDate.of(1899, 12, 30).toEpochDay()).toDouble()
        assertEquals(reps(6, 9), RepTargetParser.parseCell(sep6))
    }

    @Test fun textTargets() {
        assertEquals(reps(10, 15), RepTargetParser.parse("10-15"))
        assertEquals(reps(10, 15), RepTargetParser.parse(" 10-15"))
        assertEquals(reps(12, 12), RepTargetParser.parse("12"))
        assertEquals(TargetKind.TIME, RepTargetParser.parse("60\"")?.kind)
        assertEquals(60, RepTargetParser.parse("60\"")?.min)
        assertEquals(TargetKind.FREE, RepTargetParser.parse("x")?.kind)
        assertNull(RepTargetParser.parseCell(0.0))
        assertNull(RepTargetParser.parseCell(null))
        assertNull(RepTargetParser.parse(""))
    }

    // ------------------------------------------------------------ precàrrega
    @Test fun prefillCopiesLastSessionSetBySet() {
        val last = listOf(
            LoggedSet(20.0, 8, warmup = true),
            LoggedSet(47.5, 15), LoggedSet(47.5, 14), LoggedSet(45.0, 13),
        )
        val p = Prefill.build(listOf(reps(10, 15), reps(10, 15), reps(12, 15)), last)
        assertEquals(listOf(47.5, 47.5, 45.0), p.map { it.weight })
        assertEquals(listOf(15, 14, 13), p.map { it.reps })
    }

    @Test fun prefillWithMoreSetsThanLastTimeRepeatsLast() {
        val p = Prefill.build(List(4) { reps(8, 12) }, listOf(LoggedSet(60.0, 10), LoggedSet(60.0, 9)))
        assertEquals(listOf(60.0, 60.0, 60.0, 60.0), p.map { it.weight })
        assertEquals(listOf(10, 9, 9, 9), p.map { it.reps })
    }

    @Test fun prefillWithoutHistoryUsesRangeMinimum() {
        val p = Prefill.build(listOf(reps(8, 12, 2f), reps(8, 12, 2f)), null)
        assertEquals(listOf(0.0, 0.0), p.map { it.weight })
        assertEquals(listOf(8, 8), p.map { it.reps })
        assertEquals(2f, p.first().rir)
    }

    // ------------------------------------------------------------ volum i rècords
    @Test fun volumeIgnoresWarmupAndPendingSets() {
        val sets = listOf(
            LoggedSet(20.0, 10, warmup = true),
            LoggedSet(50.0, 10), LoggedSet(50.0, 8),
            LoggedSet(50.0, 8, done = false),
        )
        assertEquals(900.0, Calc.volume(sets), 0.001)
    }

    @Test fun e1rmUsesRir() {
        assertEquals(100.0 * (1 + 10 / 30.0), Calc.e1rm(100.0, 10), 0.001)
        assertEquals(100.0 * (1 + 12 / 30.0), Calc.e1rm(100.0, 10, 2f), 0.001)
        assertEquals(140.0, Calc.e1rm(140.0, 1), 0.001)
        assertEquals(0.0, Calc.e1rm(0.0, 10), 0.001)
    }

    @Test fun recordsDetected() {
        val d = LocalDate.of(2026, 1, 1)
        val history = listOf(
            ExerciseSession(1, d, listOf(LoggedSet(80.0, 8), LoggedSet(80.0, 8))),
            ExerciseSession(2, d.plusDays(7), listOf(LoggedSet(82.5, 6), LoggedSet(80.0, 8))),
        )
        val r = Calc.records(history)
        assertEquals(82.5, r.maxWeight, 0.001)
        assertEquals(6, r.maxWeightReps)
        assertEquals(1280.0, r.bestVolume, 0.001)

        // 85×6 + 85×6 + 80×9 = 1740 kg > 1280 kg
        val today = listOf(LoggedSet(85.0, 6), LoggedSet(85.0, 6), LoggedSet(80.0, 9))
        val got = Calc.newRecords(history, today)
        assertTrue(RecordType.MAX_WEIGHT in got)
        assertTrue(RecordType.E1RM in got)
        assertTrue(RecordType.VOLUME in got)
        // Primera vegada: no hi ha rècords
        assertTrue(Calc.newRecords(emptyList(), today).isEmpty())
        // Mateix pes màxim amb més repeticions
        val more = Calc.newRecords(history, listOf(LoggedSet(82.5, 7)))
        assertTrue(RecordType.REPS_AT_WEIGHT in more)
    }

    // ------------------------------------------------------------ progressió
    @Test fun progressionAddsWeightWhenTopOfRangeReached() {
        val s = Progression.suggest(listOf(LoggedSet(47.5, 15), LoggedSet(47.5, 15)), reps(10, 15, 2f), 2.5)!!
        assertEquals(Suggestion.Kind.ADD_WEIGHT, s.kind)
        assertEquals(50.0, s.weight, 0.001)
        assertEquals(10, s.reps)
    }

    @Test fun progressionAddsRepsInsideRange() {
        val s = Progression.suggest(listOf(LoggedSet(47.5, 13), LoggedSet(47.5, 12)), reps(10, 15), 2.5)!!
        assertEquals(Suggestion.Kind.ADD_REPS, s.kind)
        assertEquals(47.5, s.weight, 0.001)
        assertEquals(13, s.reps)
    }

    @Test fun progressionKeepsWhenTooCloseToFailure() {
        val s = Progression.suggest(listOf(LoggedSet(60.0, 12, rir = 0f), LoggedSet(60.0, 12, rir = 0f)), reps(8, 12, 2f), 2.5)!!
        assertEquals(Suggestion.Kind.KEEP, s.kind)
        assertEquals(60.0, s.weight, 0.001)
    }

    @Test fun progressionNeedsHistoryAndRepTarget() {
        assertNull(Progression.suggest(emptyList(), reps(8, 12), 2.5))
        assertNull(Progression.suggest(listOf(LoggedSet(10.0, 60)), SetTarget(TargetKind.TIME, 60, 60), 2.5))
    }

    // ------------------------------------------------------------ escalfament
    @Test fun warmupBarbell() {
        val w = Warmup.sets(100.0, Equipment.BARBELL)
        assertTrue(w.isNotEmpty())
        assertTrue(w.all { it.weight >= 20.0 && it.weight < 100.0 })
        assertTrue(w.zipWithNext().all { (a, b) -> a.weight < b.weight })
        assertTrue(w.all { it.weight % 2.5 == 0.0 })
    }

    @Test fun warmupMachineAlwaysAtLeastOne() {
        assertEquals(1, Warmup.sets(10.0, Equipment.MACHINE).size)
        assertTrue(Warmup.sets(57.5, Equipment.MACHINE).isNotEmpty())
        assertTrue(Warmup.sets(0.0, Equipment.MACHINE).isEmpty())
        assertTrue(Warmup.sets(20.0, Equipment.BODYWEIGHT).isEmpty())
    }

    // ------------------------------------------------------------ ratxa
    @Test fun streakDoesNotBreakDuringCurrentWeek() {
        val today = LocalDate.of(2026, 12, 2) // dimecres
        val dates = listOf(LocalDate.of(2026, 11, 24), LocalDate.of(2026, 11, 17), LocalDate.of(2026, 11, 3))
        assertEquals(2, Streak.weeks(dates, today))
        assertEquals(3, Streak.weeks(dates + LocalDate.of(2026, 11, 30), today))
        assertEquals(0, Streak.weeks(emptyList(), today))
    }
}
