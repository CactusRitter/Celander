package com.celander.app.notifications

import org.junit.Assert.assertTrue
import org.junit.Assert.assertNull
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertFalse
import android.Manifest
import android.app.AlarmManager
import android.app.Application
import android.content.Context
import androidx.core.content.edit
import androidx.test.core.app.ApplicationProvider
import com.ce.kit.places.Crossing
import com.celander.app.core.model.EventException
import com.celander.app.core.model.EventTiming
import com.celander.app.core.model.Task
import com.celander.app.core.model.TaskPlace
import com.celander.app.core.time.TimeSource
import com.celander.app.testing.BERLIN
import com.celander.app.testing.TestEnvironment
import com.celander.app.testing.allDayEvent
import com.celander.app.testing.timedEvent
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.ShadowAlarmManager
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

/** Reminders across time zone and clock changes, and of occurrences moved or cut off their series. */
@RunWith(RobolectricTestRunner::class)
class ReminderSchedulerTest {
    @get:Rule val folder = TemporaryFolder()

    /** A clock that can travel and be set. */
    private class Clock(var instant: Instant, var zoneId: ZoneId) : TimeSource {
        override fun now(): Instant = instant

        override fun zone(): ZoneId = zoneId
    }

    private val newYork: ZoneId = ZoneId.of("America/New_York")
    private lateinit var env: TestEnvironment
    private lateinit var app: Application
    private lateinit var clock: Clock
    private lateinit var notifier: ReminderNotifier
    private lateinit var scheduler: ReminderScheduler
    private var calendarId = 0L

    @Before
    fun setUp() = runBlocking {
        env = TestEnvironment(folder.root)
        app = ApplicationProvider.getApplicationContext()
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        notifier = ReminderNotifier(app).also { it.ensureChannels() }
        // Friday, October 23, 10:10 in Berlin, handled up to an hour ago.
        clock = Clock(env.time.now(), BERLIN)
        val db = env.db
        scheduler = ReminderScheduler(app, db, db.calendarDao(), db.eventDao(), db.exceptionDao(), db.taskDao(), db.snoozeDao(), env.settings, notifier, clock)
        handledUntil(clock.instant.minusSeconds(3600), BERLIN)
        env.calendars.ensureDefault("Personal")
        calendarId = env.calendars.first().single().id
    }

    @After
    fun tearDown() = env.close()

    private fun handledUntil(at: Instant, zone: ZoneId) {
        app.getSharedPreferences("reminders", Context.MODE_PRIVATE).edit {
            putLong("last_handled", at.toEpochMilli())
            putString("zone", zone.id)
        }
    }

    private fun task(due: LocalDateTime) =
        Task(calendarId = calendarId, title = "Call back", dueDate = due.toLocalDate(), dueTime = due.toLocalTime(), reminders = listOf(0))

    private fun dismissAll() = notifier.shown().forEach { notifier.cancel(it.key) }

    private fun nextAlarm(): Long = shadowOf(app.getSystemService(AlarmManager::class.java)).peekNextScheduledAlarm()!!.triggerAtMs

    @Test
    fun aReminderShownBeforeAFlightWestDoesNotComeAgain() = runBlocking {
        val id = env.tasks.create(task(LocalDateTime.of(2026, 10, 23, 10, 0)))
        scheduler.deliverDue()
        assertEquals(listOf(id), notifier.shown().map { it.refId })
        dismissAll()

        // In New York, six hours behind, 10:00 on the wall clock comes once more.
        clock.zoneId = newYork
        clock.instant = LocalDateTime.of(2026, 10, 23, 10, 5).atZone(newYork).toInstant()
        scheduler.reschedule()
        scheduler.deliverDue()
        assertEquals(emptyList<DueReminder>(), notifier.shown())
    }

    @Test
    fun aReminderAFlightEastBringsForwardIsShownOnce() = runBlocking {
        // In New York at 6:30 everything so far is handled; the task is due at 9:00.
        clock.zoneId = newYork
        clock.instant = LocalDateTime.of(2026, 10, 23, 6, 30).atZone(newYork).toInstant()
        handledUntil(clock.instant, newYork)
        val id = env.tasks.create(task(LocalDateTime.of(2026, 10, 23, 9, 0)))

        // At 7:00 New York time the phone is in Berlin, where 9:00 was four hours ago.
        clock.zoneId = BERLIN
        clock.instant = LocalDateTime.of(2026, 10, 23, 7, 0).atZone(newYork).toInstant()
        scheduler.reschedule()
        scheduler.deliverDue()
        assertEquals(listOf(id), notifier.shown().map { it.refId })

        dismissAll()
        clock.instant = clock.instant.plus(Duration.ofMinutes(5))
        scheduler.deliverDue()
        assertEquals(emptyList<DueReminder>(), notifier.shown())
    }

    @Test
    fun anAllDayReminderShownBeforeAFlightWestDoesNotComeAgain() = runBlocking {
        // -600: on the day at 10:00 on the wall clock.
        val id = env.events.create(allDayEvent(0, LocalDate.of(2026, 10, 23)).copy(calendarId = calendarId, reminders = listOf(-600)))
        scheduler.deliverDue()
        assertEquals(listOf(id), notifier.shown().map { it.refId })
        dismissAll()

        // 10:00 comes once more in New York; it is the same reminder.
        clock.zoneId = newYork
        clock.instant = LocalDateTime.of(2026, 10, 23, 10, 5).atZone(newYork).toInstant()
        scheduler.reschedule()
        scheduler.deliverDue()
        assertEquals(emptyList<DueReminder>(), notifier.shown())
    }

    @Test
    fun anOccurrenceMovedAfterItsReminderRemindsAgain() = runBlocking {
        // Daily at 10:30, reminded at 10:00; today's reminder is shown at 10:10.
        val series = timedEvent(0, LocalDateTime.of(2026, 10, 20, 10, 30), 60, rrule = "FREQ=DAILY").copy(calendarId = calendarId, reminders = listOf(30))
        val id = env.events.create(series)
        scheduler.deliverDue()
        assertEquals(listOf(id), notifier.shown().map { it.refId })
        dismissAll()

        // Only today's occurrence moves to 11:00, so it reminds at 10:30 once more.
        val today = LocalDateTime.of(2026, 10, 23, 10, 30).atZone(BERLIN).toInstant()
        val moved = EventTiming.Timed(today.plus(Duration.ofMinutes(30)), today.plus(Duration.ofMinutes(90)), BERLIN)
        env.events.saveException(EventException(eventId = id, originalStart = today.toEpochMilli(), timing = moved))
        scheduler.reschedule()
        assertEquals(today.toEpochMilli(), nextAlarm())

        clock.instant = today
        scheduler.deliverDue()
        assertEquals(listOf(id), notifier.shown().map { it.refId })
    }

    @Test
    fun aClockSetBackDoesNotRemindTwice() = runBlocking {
        val id = env.events.create(timedEvent(0, LocalDateTime.of(2026, 10, 23, 10, 30), 60).copy(calendarId = calendarId, reminders = listOf(30)))
        scheduler.deliverDue()
        assertEquals(listOf(id), notifier.shown().map { it.refId })
        dismissAll()

        // The clock goes back a quarter of an hour, so 10:00 lies ahead again; it was shown already.
        clock.instant = LocalDateTime.of(2026, 10, 23, 9, 55).atZone(BERLIN).toInstant()
        scheduler.reschedule()
        clock.instant = LocalDateTime.of(2026, 10, 23, 10, 1).atZone(BERLIN).toInstant()
        scheduler.deliverDue()
        assertEquals(emptyList<DueReminder>(), notifier.shown())
    }

    @Test
    fun aClockBrieflySetFarBackBringsNothingBack() = runBlocking {
        val shown = env.tasks.create(task(LocalDateTime.of(2026, 10, 23, 10, 0)))
        scheduler.deliverDue()
        assertEquals(listOf(shown), notifier.shown().map { it.refId })
        dismissAll()
        val later = env.tasks.create(task(LocalDateTime.of(2026, 10, 23, 10, 12)))

        // At boot the clock is a week behind for a moment, until the network time corrects it.
        val correct = clock.instant
        clock.instant = correct.minus(Duration.ofDays(7))
        scheduler.reschedule()
        clock.instant = correct.plus(Duration.ofMinutes(5))
        scheduler.reschedule()
        scheduler.deliverDue()
        assertEquals(listOf(later), notifier.shown().map { it.refId })
    }

    @Test
    fun aClockSetBackStillRemindsOfWhatLiesAhead() = runBlocking {
        // The clock ran a week ahead, so everything up to then counted as handled.
        handledUntil(clock.instant.plus(Duration.ofDays(7)), BERLIN)
        val id = env.events.create(timedEvent(0, LocalDateTime.of(2026, 10, 23, 11, 0), 60).copy(calendarId = calendarId, reminders = listOf(30)))
        scheduler.reschedule()
        assertEquals(LocalDateTime.of(2026, 10, 23, 10, 30).atZone(BERLIN).toInstant().toEpochMilli(), nextAlarm())

        clock.instant = LocalDateTime.of(2026, 10, 23, 10, 30).atZone(BERLIN).toInstant()
        scheduler.deliverDue()
        assertEquals(listOf(id), notifier.shown().map { it.refId })
    }

    @Test
    fun endingTheSeriesBeforeAnOccurrenceWithdrawsItsReminder() = runBlocking {
        val series = timedEvent(0, LocalDateTime.of(2026, 10, 20, 10, 30), 60, rrule = "FREQ=DAILY").copy(calendarId = calendarId, reminders = listOf(30))
        val id = env.events.create(series)
        scheduler.deliverDue()
        assertEquals(listOf(id), notifier.shown().map { it.refId })

        // "Delete this and following" from today on: the rule now ends yesterday.
        env.events.update(series.copy(id = id, rrule = "FREQ=DAILY;UNTIL=20261022T235959Z"))
        scheduler.reschedule()
        assertEquals(emptyList<DueReminder>(), notifier.shown())
    }

    @Test
    fun aSnoozedReminderOfAnOccurrenceCutOffTheSeriesStaysQuiet() = runBlocking {
        val series = timedEvent(0, LocalDateTime.of(2026, 10, 20, 10, 30), 60, rrule = "FREQ=DAILY").copy(calendarId = calendarId, reminders = listOf(30))
        val id = env.events.create(series)
        scheduler.deliverDue()
        scheduler.snooze(notifier.shown().single())
        assertEquals(emptyList<DueReminder>(), notifier.shown())

        env.events.update(series.copy(id = id, rrule = "FREQ=DAILY;UNTIL=20261022T235959Z"))
        clock.instant = clock.instant.plus(ReminderScheduler.SNOOZE).plusSeconds(60)
        scheduler.deliverDue()
        assertEquals(emptyList<DueReminder>(), notifier.shown())
    }

    @Test
    fun aSnoozedReminderComesBackAfterTheSnooze() = runBlocking {
        val id = env.tasks.create(task(LocalDateTime.of(2026, 10, 23, 10, 0)))
        scheduler.deliverDue()
        scheduler.snooze(notifier.shown().single())
        clock.instant = clock.instant.plus(ReminderScheduler.SNOOZE).plusSeconds(60)
        scheduler.deliverDue()
        assertEquals(listOf(id), notifier.shown().map { it.refId })
    }

    private val spar = TaskPlace.of("Spar", 47.0707, 15.43819, leave = false)

    @Test
    fun aPlaceRemindsEveryTimeUntilTheTaskIsDone() = runBlocking {
        val id = env.tasks.create(Task(calendarId = calendarId, title = "Bread", place = spar))
        val arrived = Crossing(setOf(id.toString()), leaving = false)
        scheduler.deliverPlaces(Crossing(setOf(id.toString()), leaving = true))
        assertEquals("leaving is not arriving", emptyList<DueReminder>(), notifier.shown())

        scheduler.deliverPlaces(arrived)
        assertEquals(listOf(id), notifier.shown().map { it.refId })
        dismissAll()

        // Standing at the edge of the circle crosses it again and again.
        clock.instant = clock.instant.plus(Duration.ofMinutes(5))
        scheduler.deliverPlaces(arrived)
        assertEquals(emptyList<DueReminder>(), notifier.shown())

        // Now it should remind on leaving: the rest after arriving does not count.
        env.tasks.update(env.tasks.get(id)!!.copy(place = spar.copy(leave = true)))
        scheduler.deliverPlaces(Crossing(setOf(id.toString()), leaving = true))
        assertEquals(listOf(id), notifier.shown().map { it.refId })
        dismissAll()
        env.tasks.update(env.tasks.get(id)!!.copy(place = spar))

        // The next visit, also after the ordinary reminders have tidied what they remember.
        clock.instant = clock.instant.plus(Duration.ofHours(20))
        scheduler.deliverDue()
        scheduler.deliverPlaces(arrived)
        assertEquals(listOf(id), notifier.shown().map { it.refId })
        dismissAll()

        env.tasks.setDone(id, true)
        clock.instant = clock.instant.plus(Duration.ofHours(20))
        scheduler.deliverPlaces(arrived)
        assertEquals(emptyList<DueReminder>(), notifier.shown())
    }

    @Test
    fun aPlaceWithADateWaitsForItsDay() = runBlocking {
        val today = LocalDate.of(2026, 10, 23)
        fun bread(id: Long, due: LocalDate?, leave: Boolean = false, done: Boolean = false) =
            Task(id = id, calendarId = calendarId, title = "Bread", dueDate = due, place = spar.copy(leave = leave), done = done)
        val tasks = listOf(
            bread(1, today.plusDays(1)), bread(2, today), bread(3, today.minusDays(3)), bread(4, null),
            bread(5, null, leave = true), bread(6, null, done = true), bread(7, null).copy(place = null),
        )
        val all = tasks.map { it.id.toString() }.toSet()
        assertEquals(listOf(2L, 3L, 4L), TaskPlaces.due(tasks, Crossing(all, leaving = false), today).map { it.id })
        assertEquals(listOf(5L), TaskPlaces.due(tasks, Crossing(all, leaving = true), today).map { it.id })
        assertEquals(setOf("1", "2", "3", "4", "5"), TaskPlaces.fences(tasks).map { it.id }.toSet())
    }

    /** Some phones deliver an exact alarm at the last multiple of five minutes before it, and again only at the next one. */
    @Test
    fun anAlarmThatCameTooEarlyIsSetAsAnAlarmClockAndNothingIsShownTwice() = runBlocking {
        ShadowAlarmManager.setCanScheduleExactAlarms(true)
        val alarms = shadowOf(app.getSystemService(AlarmManager::class.java))
        val id = env.tasks.create(task(LocalDateTime.of(2026, 10, 23, 10, 30)))
        val due = LocalDateTime.of(2026, 10, 23, 10, 30).atZone(BERLIN).toInstant()
        scheduler.reschedule()
        assertEquals(due.toEpochMilli(), nextAlarm())
        assertNull("twenty minutes ahead no alarm shows in the status bar", alarms.peekNextScheduledAlarm()!!.alarmClockInfo)

        clock.instant = due.minusSeconds(145)
        scheduler.deliverDue()
        assertEquals(emptyList<DueReminder>(), notifier.shown())
        assertEquals(due.toEpochMilli(), alarms.peekNextScheduledAlarm()!!.alarmClockInfo!!.triggerTime)
        assertEquals("it took the place of the other", 1, alarms.scheduledAlarms.size)

        clock.instant = due
        scheduler.deliverDue()
        assertEquals(listOf(id), notifier.shown().map { it.refId })
        assertNull("gone from the status bar", alarms.peekNextScheduledAlarm()!!.alarmClockInfo)
        assertEquals(1, alarms.scheduledAlarms.size)
    }

    @Test
    fun theAlarmClockGoesWithItsReminder() = runBlocking {
        ShadowAlarmManager.setCanScheduleExactAlarms(true)
        val alarms = shadowOf(app.getSystemService(AlarmManager::class.java))
        val id = env.tasks.create(task(LocalDateTime.of(2026, 10, 23, 10, 13)))
        scheduler.reschedule()
        assertNotNull(alarms.peekNextScheduledAlarm()!!.alarmClockInfo)
        env.tasks.delete(id)
        scheduler.reschedule()
        assertNull(alarms.peekNextScheduledAlarm()!!.alarmClockInfo)
        assertEquals(1, alarms.scheduledAlarms.size)
    }

    @Test
    fun onlyTheLastMinutesCountAsTheLastStretch() {
        val now = clock.instant
        assertTrue(ReminderScheduler.isLastStretch(now, now.plusSeconds(1)))
        assertTrue(ReminderScheduler.isLastStretch(now, now.plusSeconds(299)))
        assertFalse(ReminderScheduler.isLastStretch(now, now.plusSeconds(300)))
        assertFalse("due already: at once, as before", ReminderScheduler.isLastStretch(now, now))
        assertFalse(ReminderScheduler.isLastStretch(now, now.minusSeconds(60)))
    }
}
