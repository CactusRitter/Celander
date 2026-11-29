package com.celander.app.intake

import com.celander.app.calendar.data.CalendarContentRepository
import com.celander.app.core.model.EventTiming
import com.celander.app.testing.BERLIN
import com.celander.app.testing.TestEnvironment
import java.time.Instant
import java.time.LocalDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Entries without a UID: the same title at the same start counts as already there. */
@RunWith(RobolectricTestRunner::class)
class DuplicateTest {
    @get:Rule val folder = TemporaryFolder()
    private lateinit var env: TestEnvironment
    private lateinit var intake: IntakeRepository
    private var calendar = 0L

    @Before
    fun setUp() = runBlocking {
        env = TestEnvironment(folder.root)
        env.calendars.ensureDefault("Personal")
        calendar = env.db.calendarDao().getAll().first().id
        val content = CalendarContentRepository(env.db.calendarDao(), env.db.eventDao(), env.db.exceptionDao(), env.db.taskDao(), Dispatchers.IO)
        intake = IntakeRepository(ImportNotes(env.context, env.db.eventDao()), env.events, env.db.eventDao(), env.calendars, content)
    }

    @After
    fun tearDown() = env.close()

    private fun at(start: String) = EventTiming.Timed(Instant.parse(start), Instant.parse(start).plusSeconds(1_800), BERLIN)

    private suspend fun found(title: String, timing: EventTiming) = intake.duplicate(title, timing, BERLIN)?.title

    @Test
    fun timedEntriesMatchByTitleAndStart() = runBlocking {
        intake.add(entry(ics(vevent(summary = "Cena en Café Luise"))), calendar, emptyList())
        assertEquals("Cena en Café Luise", found("  cena EN cafe   luise! ", at("2026-11-03T18:00:00Z")))
        assertNull(found("Cena en Café Luise", at("2026-11-03T18:30:00Z")))
        assertNull(found("Cena", at("2026-11-03T18:00:00Z")))
        assertNull(found("", at("2026-11-03T18:00:00Z")))
        assertNull(found("Cena en Café Luise", EventTiming.AllDay(LocalDate.of(2026, 11, 3), LocalDate.of(2026, 11, 3))))
    }

    @Test
    fun anOccurrenceOfASeriesCounts() = runBlocking {
        intake.add(entry(ics(vevent(more = arrayOf("RRULE:FREQ=WEEKLY")))), calendar, emptyList())
        assertEquals("Dinner", found("Dinner", at("2026-11-10T18:00:00Z")))
    }

    @Test
    fun allDayEntriesMatchByDate() = runBlocking {
        val text = ics(vevent(summary = "Urlaub"))
            .replace("DTSTART:20261103T180000Z", "DTSTART;VALUE=DATE:20261103")
            .replace("DTEND:20261103T200000Z", "DTEND;VALUE=DATE:20261106")
        intake.add(entry(text), calendar, emptyList())
        val day = LocalDate.of(2026, 11, 3)
        assertEquals("Urlaub", found("urlaub", EventTiming.AllDay(day, day)))
        // A day in the middle of it is another start.
        assertNull(found("Urlaub", EventTiming.AllDay(day.plusDays(1), day.plusDays(1))))
    }
}
