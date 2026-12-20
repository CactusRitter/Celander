package com.celander.app.core.recurrence

import java.time.LocalDate
import java.time.ZoneOffset

/** Dates of repeating tasks. Unlike a series of events, only the open task exists; done, it makes the next one. */
object TaskRepeat {
    private const val DAY_MILLIS = 86_400_000L

    /** How far ahead the next date is looked for; covers "every 99 years". */
    private const val HORIZON_YEARS = 200L

    /**
     * The task after the one due on [due] and completed on [doneOn]: its date and the rule it carries
     * on with (COUNT is how many are left, this one included). Dates missed meanwhile are skipped, but
     * one that falls on the day of completion still counts. Null when the repetition is over.
     */
    fun next(rrule: String, due: LocalDate, doneOn: LocalDate): Pair<LocalDate, String>? {
        val rule = RRule.parse(rrule) ?: return null
        val left = rule.count?.minus(1)
        if (left != null && left < 1) return null
        val from = maxOf(due.plusDays(1), doneOn)
        val date = dates(rule.copy(count = null), due, from).firstOrNull() ?: return null
        return date to rule.copy(count = left).format()
    }

    /** The first date on or after [due] that a weekly rule on chosen weekdays allows; other rules start on [due]. */
    fun start(rrule: String, due: LocalDate): LocalDate {
        val days = RRule.parse(rrule)?.takeIf { it.freq == Frequency.WEEKLY }?.byDay?.map { it.day }?.toSet().orEmpty()
        if (days.isEmpty()) return due
        return (0L..6L).map(due::plusDays).first { it.dayOfWeek in days }
    }

    private fun dates(rule: RRule, start: LocalDate, from: LocalDate): List<LocalDate> = RecurrenceExpander.expand(
        start = start.toEpochDay() * DAY_MILLIS,
        duration = DAY_MILLIS,
        zone = ZoneOffset.UTC,
        allDay = true,
        rule = rule,
        exdates = emptySet(),
        rangeStart = from.toEpochDay() * DAY_MILLIS,
        rangeEnd = from.plusYears(HORIZON_YEARS).toEpochDay() * DAY_MILLIS,
        limit = 1,
    ).map { LocalDate.ofEpochDay(Math.floorDiv(it, DAY_MILLIS)) }
}
