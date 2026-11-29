package com.celander.app.intake

import com.celander.app.calendar.data.CalendarContentRepository
import com.celander.app.calendar.data.CalendarsRepository
import com.celander.app.core.database.EventDao
import com.celander.app.core.ical.IcsMapper
import com.celander.app.core.model.EventOccurrence
import com.celander.app.core.model.EventTiming
import com.celander.app.event.EventRepository
import java.time.ZoneId
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.first

/** Finds what is already in the calendar for an incoming entry and applies what the user confirmed. */
@Singleton
class IntakeRepository @Inject constructor(
    private val imports: ImportNotes,
    private val events: EventRepository,
    private val eventDao: EventDao,
    private val calendars: CalendarsRepository,
    private val content: CalendarContentRepository,
) {
    suspend fun find(incoming: IncomingEvent): ExistingEvent? =
        find(incoming.uid) ?: incoming.orphanUid?.let { find(it) }

    private suspend fun find(uid: String): ExistingEvent? {
        val list = calendars.first()
        fun calendar(calendarId: Long) = list.firstOrNull { it.id == calendarId }
        fun writable(calendarId: Long) = calendar(calendarId)?.writable == true
        val noted = imports.get(uid)
        val remembered = noted?.let { note -> events.get(note.eventId)?.takeIf { it.createdAt == note.createdAt } }
        val event = remembered
            ?: eventDao.getByUid(uid).sortedByDescending { writable(it.calendarId) }.firstNotNullOfOrNull { events.get(it.id) }
            ?: return null
        val loaded = events.getWithExceptions(event.id) ?: return null
        return ExistingEvent(
            loaded.event,
            loaded.exceptions,
            writable(event.calendarId),
            sequence = noted?.sequence,
            calendarName = calendar(event.calendarId)?.name.orEmpty(),
        )
    }

    /** Adds a new entry to [calendarId]. */
    suspend fun add(incoming: IncomingEvent, calendarId: Long, reminders: List<Int>) {
        val components = listOfNotNull(incoming.master) + incoming.overrides.filter { !it.cancelled || incoming.master != null }
        IcsMapper.fromIcal(components, calendarId).forEach { (event, exceptions) ->
            // Noted before the transaction ends: the account sync sends the UID along with the new event.
            events.atomically {
                val id = events.create(event.copy(reminders = reminders))
                val created = events.get(id) ?: return@atomically
                if (exceptions.isNotEmpty()) events.replace(created, exceptions)
                imports.put(event.uid, id, created.createdAt, incoming.sequence)
            }
        }
    }

    /** Updates or (for a cancellation) deletes the existing event. */
    suspend fun apply(incoming: IncomingEvent, existing: ExistingEvent) {
        val change = IntakePlan.change(incoming, existing)
        if (change == null) {
            events.delete(existing.event.id)
            return
        }
        val uid = incoming.orphanUid?.takeIf { it == existing.event.uid } ?: incoming.uid
        events.atomically {
            imports.put(uid, existing.event.id, existing.event.createdAt, incoming.sequence)
            events.replace(change.event, change.exceptions)
        }
    }

    /** The occurrence that already has this title at this start, for entries that come without a UID. */
    suspend fun duplicate(title: String, timing: EventTiming, zone: ZoneId): EventOccurrence? {
        val day = timing.startDate(zone)
        val window = content.window(day, day.plusDays(1), zone).first()
        return IntakePlan.duplicate(title, timing, window.occurrences)
    }

    /** What else is on while [timing] is; for long entries only their first month is looked at. */
    suspend fun conflicts(timing: EventTiming, ownEventId: Long?, zone: ZoneId): List<EventOccurrence> {
        val first = timing.startDate(zone)
        val last = minOf(timing.lastDate(zone), first.plusDays(30))
        val window = content.window(first, last.plusDays(1), zone).first()
        return IntakePlan.conflicts(timing, window.occurrences, ownEventId, zone)
    }
}
