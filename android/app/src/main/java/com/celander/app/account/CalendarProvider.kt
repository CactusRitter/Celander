package com.celander.app.account

import com.celander.app.core.database.AccountEntity
import com.celander.app.core.database.RemoteCalendarEntity
import com.celander.app.core.model.AccessRole
import com.celander.app.core.model.AccountType
import com.celander.app.core.ical.ICalEvent

/**
 * What one kind of account can do. The screens ask this instead of the type, so a provider that cannot
 * do something (an .ics feed cannot write; Microsoft has one reminder per event) simply says so.
 */
data class ProviderCapabilities(
    val canWrite: Boolean,
    /** How many reminders one event can carry; 0 for none, null for any number. */
    val maxReminders: Int?,
    /** Whether the provider lists several calendars per account (an .ics feed is one calendar). */
    val hasCalendarList: Boolean,
    /**
     * Whether a new event gets the id the app asks for ([EventKeys]), so that it can be sent twice without ending up twice. A
     * provider without that gives the key back with the event and always syncs in full, which tells whether it arrived.
     */
    val takesIds: Boolean = false,
)

/** A calendar of an account as the provider lists it. */
data class RemoteCalendar(
    val remoteId: String,
    val name: String,
    /** The calendar's own color as #RRGGBB, if the provider has one. */
    val color: String?,
    val accessRole: AccessRole,
    val isPrimary: Boolean,
    /** Whether the user has it switched on in their own calendar app; new calendars start visible only if so. */
    val selected: Boolean,
    /** Reminders (minutes before) that events of this calendar use when they do not carry their own. */
    val defaultReminders: List<Int>,
    val timeZone: String?,
)

/**
 * An event, or one changed occurrence of a series, as a provider sends it, already in the form of an
 * iCalendar component ([ICalEvent]): every provider converts to that one form, and the app's own converter
 * ([com.celander.app.core.ical.IcsMapper.fromIcal]) turns it into events and exceptions. A series and its
 * changed occurrences share [ICalEvent.uid].
 */
data class RemoteEvent(
    val remoteId: String,
    val etag: String?,
    /** Last modified at the server, in ms. */
    val updated: Long,
    /** Null when the event was deleted at the server (there is nothing left to show). */
    val ical: ICalEvent?,
    /** Minutes before the start, as the event carries them; null when the calendar's defaults apply. */
    val reminders: List<Int>? = null,
    /** Google's `eventType` ("default", "birthday"…), for events that have one. */
    val eventType: String? = null,
    /** For a Google birthday event: the contact it is about (`people/cNNN`, from `birthdayProperties`). */
    val birthdayContact: String? = null,
    /** The key this app created the event with, where the provider keeps it apart from the id ([EventKeys]). */
    val key: String? = null,
)

/** What a sync of one calendar brought. */
data class EventSyncResult(
    val events: List<RemoteEvent>,
    /** Token for the next "changes since" request; null when the provider has none. */
    val nextToken: String?,
    /**
     * The provider refused the old token (or there was none): [events] is everything in the calendar, and
     * what is stored locally but not in it must be removed.
     */
    val full: Boolean,
    /** Where [full] does not reach back to the beginning: events that ended before (ms) are not in it, and that says nothing about them. */
    val from: Long? = null,
)

/** What the provider says about an event that was sent: its id, the UID it gave it (for series), the new version and time. */
data class RemoteWrite(val remoteId: String, val uid: String?, val etag: String?, val updated: Long)

/** The server refused a write because the event changed there in the meantime. */
class ConflictException(message: String? = null) : Exception(message)

/** The event to be changed is no longer at the server. */
class GoneException(message: String? = null) : Exception(message)

/** The sign-in of the account no longer works; the user has to sign in again. */
class NeedsSignInException(message: String? = null) : Exception(message)

/**
 * One kind of account. The rest of the app reads only the database; a provider fills it (see the sync) and
 * sends local changes. Adding a kind of account means writing one of these and registering it, nothing else.
 * Events are sent as iCalendar components ([ICalEvent], see [com.celander.app.core.ical.IcsMapper.toIcal]) plus their
 * reminders, the same form they arrive in.
 */
interface CalendarProvider {
    val type: AccountType
    val capabilities: ProviderCapabilities

    /** The calendars of [account]. */
    suspend fun listCalendars(account: AccountEntity): List<RemoteCalendar>

    /**
     * Changes to the events of [calendar] since [calendar]'s sync token, or everything if it has none or the
     * provider refuses it. Throws [NeedsSignInException] when the sign-in is no longer valid.
     */
    suspend fun syncEvents(account: AccountEntity, calendar: RemoteCalendarEntity): EventSyncResult

    /**
     * Sends a new event or series ([master]); throws [UnsupportedOperationException] where [ProviderCapabilities.canWrite] is false.
     * [key] is the same at every try ([EventKeys]): an earlier one may have arrived although its answer did not.
     */
    suspend fun create(account: AccountEntity, calendar: RemoteCalendarEntity, master: ICalEvent, reminders: List<Int>, key: String): RemoteWrite =
        throw UnsupportedOperationException()

    /**
     * Moves an event with all it has (guests, attachments) to [target], a calendar of the same account; [GoneException] when it is
     * not in [calendar]. Only for accounts that can ([AccountType.movesEvents]).
     */
    suspend fun move(account: AccountEntity, calendar: RemoteCalendarEntity, remoteId: String, target: RemoteCalendarEntity): RemoteWrite =
        throw UnsupportedOperationException()

    /**
     * Sends a change to an event or series; [ConflictException] when the server's version moved on ([etag] no longer matches),
     * [GoneException] when it was deleted there.
     */
    suspend fun update(account: AccountEntity, calendar: RemoteCalendarEntity, remoteId: String, master: ICalEvent, reminders: List<Int>, etag: String?): RemoteWrite =
        throw UnsupportedOperationException()

    /** Sends a changed occurrence of the series [masterRemoteId] ([occurrence] carries the start it replaces as its recurrence id). */
    suspend fun writeOccurrence(account: AccountEntity, calendar: RemoteCalendarEntity, masterRemoteId: String, occurrence: ICalEvent, reminders: List<Int>): RemoteWrite =
        throw UnsupportedOperationException()

    /**
     * Whether [remote], the reminders the server has, is all it can keep of [local]. Then [local] stays: the others exist only
     * on this device.
     */
    fun keepsOnly(remote: List<Int>?, local: List<Int>): Boolean = false

    /** Deletes an event, a series or an occurrence; one the server no longer has counts as deleted. */
    suspend fun delete(account: AccountEntity, calendar: RemoteCalendarEntity, remoteId: String, etag: String?): Unit =
        throw UnsupportedOperationException()

    /** Forgets what the app keeps for [account] (its tokens); the server is not touched. */
    suspend fun signOut(account: AccountEntity) = Unit
}
