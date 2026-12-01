package com.esnaipah.gymapp.domain

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters

/**
 * Ratxa en setmanes consecutives amb almenys un entrenament.
 * La setmana actual només suma: si encara no has entrenat aquesta setmana, la ratxa no es trenca.
 */
object Streak {
    fun weekStart(d: LocalDate): LocalDate = d.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))

    fun weeks(dates: Collection<LocalDate>, today: LocalDate): Int {
        val weeks = dates.map { weekStart(it) }.toSet()
        var w = weekStart(today)
        if (w !in weeks) w = w.minusWeeks(1)
        var count = 0
        while (w in weeks) { count++; w = w.minusWeeks(1) }
        return count
    }
}
