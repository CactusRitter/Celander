package com.celander.app.account

import com.celander.app.core.database.AccountEntity
import com.celander.app.core.database.RemoteCalendarEntity
import com.celander.app.core.ical.ICalEvent
import com.celander.app.core.model.AccessRole
import com.celander.app.core.model.AccountType
import java.io.IOException

/** A server with two calendars that behaves like Google's, or ([takesIds] off) like Microsoft's. */
internal class FakeEventServer(private val takesIds: Boolean) : CalendarProvider {
    class Stored(var calendar: String, var ical: ICalEvent, var version: Int, val key: String?)

    override val type = if (takesIds) AccountType.GOOGLE else AccountType.MICROSOFT
    override val capabilities = ProviderCapabilities(canWrite = true, maxReminders = null, hasCalendarList = true, takesIds = takesIds)
    val roles = mutableMapOf("one" to AccessRole.OWNER, "two" to AccessRole.OWNER)
    val events = linkedMapOf<String, Stored>()
    val occurrences = linkedMapOf<String, ICalEvent>()
    val log = mutableListOf<String>()

    /** Changes a pull has not brought yet: calendar to event. */
    private val news = mutableListOf<Pair<String, String>>()
    private var counter = 0

    /** The next write arrives, but its answer does not. */
    var loseAnswer = false

    /** What is thrown instead of a write ("create", "update", "move", "occurrence", "delete"). */
    var refusal: (String) -> Exception? = { null }

    /** Runs once while the server is busy with a write. */
    var meanwhile: suspend () -> Unit = {}

    private suspend fun <T> write(what: String, block: () -> T): T {
        log += what
        refusal(what.substringBefore(' '))?.let { throw it }
        val result = block()
        val now = meanwhile
        meanwhile = {}
        now()
        if (loseAnswer) {
            loseAnswer = false
            throw IOException("timeout")
        }
        return result
    }

    private fun touched(id: String): RemoteWrite {
        val stored = events.getValue(id)
        stored.version = ++counter
        news += stored.calendar to id
        return RemoteWrite(id, "$id@server", "v${stored.version}", counter.toLong())
    }

    /** A change made with another app. */
    fun edit(id: String, change: (ICalEvent) -> ICalEvent) {
        events.getValue(id).let { it.ical = change(it.ical) }
        touched(id)
    }

    fun remove(id: String) {
        events.remove(id)?.let { news += it.calendar to id }
    }

    fun titles(calendar: String = "one") = events.values.filter { it.calendar == calendar }.map { it.ical.summary }

    override suspend fun listCalendars(account: AccountEntity) = roles.map { (id, role) ->
        RemoteCalendar(id, id, null, role, isPrimary = id == "one", selected = true, defaultReminders = emptyList(), timeZone = "UTC")
    }

    private fun remote(id: String, stored: Stored) =
        RemoteEvent(id, "v${stored.version}", 1, stored.ical.copy(uid = "$id@server"), reminders = emptyList(), key = stored.key)

    override suspend fun syncEvents(account: AccountEntity, calendar: RemoteCalendarEntity): EventSyncResult {
        val full = !takesIds || calendar.syncToken == null
        val changed = news.filter { it.first == calendar.remoteId }.map { it.second }.distinct()
        news.removeAll { it.first == calendar.remoteId }
        val items = if (full) {
            events.filterValues { it.calendar == calendar.remoteId }.map { (id, stored) -> remote(id, stored) }
        } else {
            changed.map { id -> events[id]?.takeIf { it.calendar == calendar.remoteId }?.let { remote(id, it) } ?: RemoteEvent(id, null, 1, ical = null) }
        }
        return EventSyncResult(items, "T", full)
    }

    override suspend fun create(account: AccountEntity, calendar: RemoteCalendarEntity, master: ICalEvent, reminders: List<Int>, key: String): RemoteWrite =
        write("create ${master.summary}") {
            val id = if (takesIds) key else "server-${events.size + 1}"
            // Google refuses an id that is taken; the provider then writes the event that has it.
            val there = events[id]
            if (there == null) events[id] = Stored(calendar.remoteId, master, 0, key.takeIf { !takesIds }) else there.ical = master
            touched(id)
        }

    private fun stored(id: String, calendar: RemoteCalendarEntity) = events[id]?.takeIf { it.calendar == calendar.remoteId } ?: throw GoneException()

    override suspend fun update(account: AccountEntity, calendar: RemoteCalendarEntity, remoteId: String, master: ICalEvent, reminders: List<Int>, etag: String?): RemoteWrite =
        write("update ${master.summary}") {
            stored(remoteId, calendar).ical = master
            touched(remoteId)
        }

    override suspend fun move(account: AccountEntity, calendar: RemoteCalendarEntity, remoteId: String, target: RemoteCalendarEntity): RemoteWrite =
        write("move ${calendar.remoteId} ${target.remoteId}") {
            val event = stored(remoteId, calendar)
            news += event.calendar to remoteId
            event.calendar = target.remoteId
            touched(remoteId)
        }

    override suspend fun writeOccurrence(account: AccountEntity, calendar: RemoteCalendarEntity, masterRemoteId: String, occurrence: ICalEvent, reminders: List<Int>): RemoteWrite =
        write("occurrence ${occurrence.summary}") {
            val id = "${masterRemoteId}_${occurrence.recurrenceId}"
            occurrences[id] = occurrence
            RemoteWrite(id, null, "o", 1)
        }

    override suspend fun delete(account: AccountEntity, calendar: RemoteCalendarEntity, remoteId: String, etag: String?): Unit = write("delete") {
        occurrences.remove(remoteId)
        remove(remoteId)
    }
}
