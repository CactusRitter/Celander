package com.celander.app.core.recurrence

import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class TaskRepeatTest {
    private fun day(text: String) = LocalDate.parse(text)
    private fun next(rule: String, due: String, done: String = due) = TaskRepeat.next(rule, day(due), day(done))?.first?.toString()

    @Test
    fun nextDateOfEachKind() {
        assertEquals("2026-12-21", next("FREQ=DAILY", "2026-12-20"))
        assertEquals("2026-12-24", next("FREQ=WEEKLY;BYDAY=MO,TH", "2026-12-21"))
        assertEquals("2027-01-04", next("FREQ=WEEKLY;INTERVAL=2", "2026-12-21"))
        assertEquals("2027-01-31", next("FREQ=MONTHLY;BYMONTHDAY=-1", "2026-12-31"))
        assertEquals("2027-02-28", next("FREQ=MONTHLY;BYMONTHDAY=-1", "2027-01-31"))
        assertEquals("2027-01-29", next("FREQ=MONTHLY;BYDAY=-1FR", "2026-12-25"))
        assertEquals("2028-02-29", next("FREQ=YEARLY", "2024-02-29"))
        assertEquals("2125-12-20", next("FREQ=YEARLY;INTERVAL=99", "2026-12-20"))
    }

    @Test
    fun doneEarlyOrLate() {
        assertEquals("early: still the one after the due date", "2026-12-28", next("FREQ=WEEKLY", "2026-12-21", "2026-12-18"))
        assertEquals("late: missed dates are skipped", "2027-01-11", next("FREQ=WEEKLY", "2026-12-21", "2027-01-05"))
        assertEquals("late: today's still counts", "2026-12-24", next("FREQ=DAILY", "2026-12-20", "2026-12-24"))
        assertEquals("every second week keeps its rhythm", "2027-01-04", next("FREQ=WEEKLY;INTERVAL=2", "2026-12-21", "2026-12-29"))
    }

    @Test
    fun theRepetitionEnds() {
        assertEquals(day("2026-12-21") to "FREQ=DAILY;COUNT=1", TaskRepeat.next("FREQ=DAILY;COUNT=2", day("2026-12-20"), day("2026-12-20")))
        assertNull(next("FREQ=DAILY;COUNT=1", "2026-12-20"))
        assertEquals("2026-12-31", next("FREQ=DAILY;UNTIL=20261231", "2026-12-30"))
        assertNull(next("FREQ=DAILY;UNTIL=20261231", "2026-12-31"))
    }

    @Test
    fun aWeeklyRuleStartsOnOneOfItsDays() {
        assertEquals(day("2026-12-24"), TaskRepeat.start("FREQ=WEEKLY;BYDAY=MO,TH", day("2026-12-22")))
        assertEquals(day("2026-12-22"), TaskRepeat.start("FREQ=WEEKLY", day("2026-12-22")))
        assertEquals(day("2026-12-22"), TaskRepeat.start("FREQ=MONTHLY;BYDAY=1MO", day("2026-12-22")))
    }
}
