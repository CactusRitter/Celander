package com.celander.app.account

import com.ce.kit.log.AppLog
import androidx.room.withTransaction
import com.celander.app.account.google.CalendarApiException
import com.celander.app.core.database.AccountDao
import com.celander.app.core.database.AccountEntity
import com.celander.app.core.database.CalendarDao
import com.celander.app.core.database.CalendarEntity
import com.celander.app.core.database.CelanderDatabase
import com.celander.app.core.database.EventDao
import com.celander.app.core.database.EventEntity
import com.celander.app.core.database.EventLinkEntity
import com.celander.app.core.database.ExceptionDao
import com.celander.app.core.database.ExceptionLinkEntity
import com.celander.app.core.database.RemoteCalendarEntity
import com.celander.app.core.database.toEntity
import com.celander.app.core.database.toModel
import com.celander.app.core.model.AccessRole
import com.celander.app.core.model.AccountType
import com.celander.app.core.recurrence.OccurrenceCalculator
import com.celander.app.core.recurrence.SeriesEdits
import com.celander.app.event.zone
import com.celander.app.core.ical.ICalEvent
import com.celander.app.core.ical.IcsMapper
import com.celander.app.core.model.AccountStatus
import com.celander.app.core.model.CalendarSource
import com.celander.app.core.model.Event
import com.celander.app.core.model.EventException
import com.celander.app.core.model.SyncState
import com.celander.app.ui.CalendarColor
import java.io.IOException
import java.time.Instant
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

/** How a sync of an account ended. */
sealed interface SyncOutcome {
    /** Everything was exchanged; [againIn] ms from now something more has to be sent (a deletion that can still be undone, a change made meanwhile). */
    data class Done(val againIn: Long? = null) : SyncOutcome

    /** The sign-in is no longer valid: nothing was changed, the user has to sign in again. */
    data object NeedsSignIn : SyncOutcome

    /** [passing]: worth another try soon; otherwise the next regular sync will do. */
    data class Failed(val reason: String, val passing: Boolean = true) : SyncOutcome
}

/**
 * Brings what a provider knows into the database: the calendars of an account, then the changes of each calendar's
 * events. The screens read only the database, so everything the user sees of an account comes through here.
 * Local changes that have not reached the server (links not [SyncState.CLEAN]) are never overwritten.
 */
class AccountSync(
    private val db: CelanderDatabase,
    private val accountDao: AccountDao,
    private val calendarDao: CalendarDao,
    private val eventDao: EventDao,
    private val exceptionDao: ExceptionDao,
    private val providers: Map<AccountType, CalendarProvider>,
    private val now: () -> Long = System::currentTimeMillis,
    private val origins: InviteOrigins = InviteOrigins.None,
) {
    suspend fun sync(accountId: Long): SyncOutcome {
        val account = accountDao.account(accountId) ?: return SyncOutcome.Failed("no such account")
        val provider = providers[AccountType.valueOf(account.type)] ?: return SyncOutcome.Failed("no provider")
        return try {
            val calendars = reconcileCalendars(account, provider)
            val again = mutableListOf<Long>()
            val tried = mutableSetOf<Long>()
            var refused: CalendarApiException? = null
            for (calendar in calendars) {
                try {
                    val current = push(account, calendar, provider, again, tried)
                    // Pulled after sending, so the server's answer to what was just sent is what ends up stored.
                    pull(account, current, provider)
                } catch (e: CalendarApiException) {
                    // The server answered, only not for this calendar: the others go on. Without a connection they would all fail.
                    AppLog.i("accounts", "calendar ${calendar.calendarId} not synced: ${e.message}")
                    refused = refused ?: e
                }
            }
            refused?.let { throw it }
            accountDao.updateAccount(account.copy(status = AccountStatus.OK.name, lastSyncAt = now(), lastError = null))
            SyncOutcome.Done(again.minOrNull())
        } catch (_: NeedsSignInException) {
            accountDao.updateAccount(account.copy(status = AccountStatus.NEEDS_SIGN_IN.name))
            SyncOutcome.NeedsSignIn
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            accountDao.updateAccount(account.copy(status = AccountStatus.ERROR.name, lastError = e.message?.take(200)))
            SyncOutcome.Failed(e.message ?: e.javaClass.simpleName, passing = !SyncFailure.isFinal(e))
        }
    }

    /** Makes the account's calendars in the database match the provider's list; returns them. */
    private suspend fun reconcileCalendars(account: AccountEntity, provider: CalendarProvider): List<RemoteCalendarEntity> {
        val listed = provider.listCalendars(account)
        return db.withTransaction {
            val known = accountDao.remoteCalendars(account.id).associateBy { it.remoteId }
            listed.forEach { remote ->
                val existing = known[remote.remoteId]
                if (existing == null) {
                    val calendarId = calendarDao.insert(
                        CalendarEntity(
                            name = remote.name,
                            colorKey = colorKey(remote.color),
                            visible = remote.selected,
                            enabled = remote.selected,
                            sortOrder = calendarDao.maxSortOrder() + 1,
                            createdAt = now(),
                            source = CalendarSource.ACCOUNT.name,
                        ),
                    )
                    accountDao.upsertRemoteCalendar(
                        RemoteCalendarEntity(
                            calendarId, account.id, remote.remoteId, remote.accessRole.name, syncToken = null,
                            timeZone = remote.timeZone, remoteColor = remote.color, defaultReminders = remote.defaultReminders,
                        ),
                    )
                } else {
                    // The name follows the server (the user renames it there); color and visibility are the user's own here.
                    calendarDao.getById(existing.calendarId)?.let { calendarDao.update(it.copy(name = remote.name)) }
                    accountDao.upsertRemoteCalendar(
                        existing.copy(
                            accessRole = remote.accessRole.name, timeZone = remote.timeZone, remoteColor = remote.color,
                            defaultReminders = remote.defaultReminders,
                        ),
                    )
                }
            }
            val listedIds = listed.map { it.remoteId }.toSet()
            known.values.filter { it.remoteId !in listedIds }.forEach { gone ->
                // Removed at the server (or no longer shared with the user): it goes with its events.
                accountDao.eventLinks(gone.calendarId).forEach { accountDao.deleteEventLink(it.eventId) }
                accountDao.deleteExceptionLinksOfCalendar(gone.calendarId)
                calendarDao.delete(gone.calendarId)
            }
            accountDao.remoteCalendars(account.id)
        }
    }

    private fun colorKey(hex: String?): String {
        val argb = hex?.removePrefix("#")?.toLongOrNull(16)?.toInt()?.let { 0xFF000000.toInt() or it } ?: return CalendarColor.DEFAULT.key
        return CalendarColor.nearest(argb).key
    }

    /**
     * Sends what changed here since the last sync (the links that are not [SyncState.CLEAN]): new events are created,
     * changed ones updated, deleted ones deleted. A change that fails stays pending and is tried again at the next sync; one
     * the server refuses for good waits for the user (see [EventSend.isParked]). If the server's version moved on in the
     * meantime, the change made here wins: this is one person's calendar. [again] collects in how many ms more has to be sent,
     * [tried] what this sync sent already: an event that went to another calendar comes up there as well. Returned is the
     * calendar as it has to be pulled now.
     */
    private suspend fun push(account: AccountEntity, calendar: RemoteCalendarEntity, provider: CalendarProvider, again: MutableList<Long>, tried: MutableSet<Long>): RemoteCalendarEntity {
        val pending = accountDao.pendingEventLinks(calendar.calendarId)
        if (!provider.capabilities.canWrite || !AccessRole.valueOf(calendar.accessRole).canWrite) return keepReadOnly(calendar, pending)
        for (id in pending.map { it.eventId }) {
            // Read again: sending the ones before it took a while.
            val link = accountDao.eventLink(id)?.takeIf { it.syncState != SyncState.CLEAN.name } ?: continue
            val left = EventSend.undoLeft(link, now())
            if (left > 0) again += left
            if (left > 0 || EventSend.isParked(link, now()) || !tried.add(id)) continue
            try {
                // An event is sent to its end, also when the app leaves the screen meanwhile and the sync is cancelled.
                withContext(NonCancellable) { pushOne(account, calendar, provider, link) }?.let { again += it }
            } catch (e: NeedsSignInException) {
                throw e
            } catch (e: Exception) {
                val refused = SyncFailure.isFinal(e)
                AppLog.i("accounts", "event $id (${link.syncState}) not sent, ${if (refused) "refused" else "tried again later"}: ${e.message ?: e.javaClass.simpleName}")
                accountDao.noteSendError(id, e.message?.take(200), if (refused) now() else null)
            }
            currentCoroutineContext().ensureActive()
        }
        return calendar
    }

    /**
     * Changes made in a calendar that cannot be written to never get to the server. An event that was deleted is still there,
     * so everything is fetched again; other changes are marked as refused, which the screen tells.
     */
    private suspend fun keepReadOnly(calendar: RemoteCalendarEntity, pending: List<EventLinkEntity>): RemoteCalendarEntity {
        val (deleted, changed) = pending.partition { it.syncState == SyncState.DELETED.name }
        changed.filterNot { EventSend.isParked(it, now()) }.forEach { accountDao.noteSendError(it.eventId, "read only", now()) }
        deleted.forEach { forget(it.eventId) }
        return if (deleted.isEmpty()) calendar else calendar.copy(syncToken = null)
    }

    /** Sends one event; returns in how many ms it has to be sent again because it was changed meanwhile, else null. */
    private suspend fun pushOne(account: AccountEntity, calendar: RemoteCalendarEntity, provider: CalendarProvider, link: EventLinkEntity): Long? {
        // Sent before without an answer, to a server that gives its own ids: the pull finds out whether it arrived.
        if (!provider.capabilities.takesIds && EventKeys.isKey(link.remoteId)) return null
        if (link.syncState == SyncState.DELETED.name) return pushDeletion(account, calendar, provider, link)
        val (entity, rows) = db.withTransaction { eventDao.getById(link.eventId) to exceptionDao.getForEvent(link.eventId) }
        if (entity == null) {
            accountDao.deleteEventLink(link.eventId)
            return null
        }
        val isNew = link.syncState == SyncState.NEW.name
        // Put into another calendar before it was ever sent: it is that one's to send.
        if (isNew && link.remoteId == null && entity.calendarId != calendar.calendarId) {
            accountDao.upsertEventLink(link.copy(calendarId = entity.calendarId))
            return AccountSyncScheduler.LOCAL_CHANGE_DELAY
        }
        val event = entity.toModel()
        AppLog.i("accounts", "sending ${link.syncState} event ${link.eventId}")
        val exceptions = rows.map { it.toModel(event.zone) }
        val parts = IcsMapper.toIcal(event, exceptions)
        val master = parts.first().copy(origin = origins.of(entity.id, entity.createdAt))
        var target = calendar
        val write = if (isNew) {
            create(account, calendar, provider, entity, master, link.remoteId ?: EventKeys.of(entity))
        } else {
            var at = link
            targetOf(account, entity, calendar)?.let {
                at = move(account, calendar, provider, link, it)
                target = it
            }
            try {
                update(account, target, provider, at, master, event.reminders)
            } catch (e: GoneException) {
                // Deleted there while it was changed here: the change wins, as a new event. Only when a later try hears the same:
                // right after a move, say, the server may not find it yet, and then there would be two.
                if (link.lastError?.startsWith(GONE) != true) throw IOException("$GONE: ${e.message}")
                accountDao.deleteExceptionLinks(entity.id)
                create(account, target, provider, entity, master, EventKeys.of(entity, replaces = at.remoteId))
            }
        } ?: return null
        AppLog.i("accounts", "sent event ${link.eventId} as ${write.remoteId}")
        // Noted at once: if one of the occurrences fails now, the next try does not create the event a second time.
        db.withTransaction {
            dropTwin(target.calendarId, write.remoteId, entity.id)
            // The server gives a series its own UID; the occurrences that come back later are matched by it.
            write.uid?.let { accountDao.setUid(entity.id, it) }
            accountDao.noteAtServer(entity.id, target.calendarId, write.remoteId, write.etag, write.updated)
        }
        for (occurrence in parts.drop(1)) {
            val done = provider.writeOccurrence(account, target, write.remoteId, occurrence.copy(uid = write.uid ?: occurrence.uid), event.reminders)
            val original = exceptions.firstOrNull { it.originalStart == keyOf(event, occurrence.recurrenceId) }?.originalStart ?: continue
            val existing = accountDao.exceptionLink(entity.id, original)
            accountDao.upsertExceptionLink(ExceptionLinkEntity(existing?.id ?: 0, entity.id, original, done.remoteId, done.etag, SyncState.CLEAN.name))
        }
        pushReverted(account, target, provider, event, exceptions, write)
        // A new one that was put into another calendar while its first answer was missing still has to go there.
        val toMove = targetOf(account, entity, target) != null
        val state = db.withTransaction {
            val after = EventSend.stateAfter(entity, rows, eventDao.getById(entity.id), exceptionDao.getForEvent(entity.id))
            (if (after == SyncState.CLEAN && toMove) SyncState.DIRTY else after).also { accountDao.finishSend(entity.id, it.name) }
        }
        return if (state == SyncState.CLEAN) null else AccountSyncScheduler.LOCAL_CHANGE_DELAY
    }

    private suspend fun pushDeletion(account: AccountEntity, calendar: RemoteCalendarEntity, provider: CalendarProvider, link: EventLinkEntity): Long? {
        link.remoteId?.let { provider.delete(account, calendar, it, link.etag) }
        AppLog.i("accounts", "deleted event ${link.eventId} at the server")
        return db.withTransaction {
            val undone = accountDao.eventLink(link.eventId)?.takeIf { it.syncState != SyncState.DELETED.name }
            forget(link.eventId)
            // Brought back here while the server deleted it: it has to be created there again.
            undone?.let {
                accountDao.upsertEventLink(EventLinkEntity(it.eventId, it.calendarId, remoteId = null, etag = null, syncState = SyncState.NEW.name))
                AccountSyncScheduler.LOCAL_CHANGE_DELAY
            }
        }
    }

    /** Creates [entity] at the server under [key], which is noted first: whatever becomes of the answer, the next try is the same one. Null if it was deleted here meanwhile. */
    private suspend fun create(account: AccountEntity, calendar: RemoteCalendarEntity, provider: CalendarProvider, entity: EventEntity, master: ICalEvent, key: String): RemoteWrite? =
        if (accountDao.noteCreating(entity.id, key) == 0) null else provider.create(account, calendar, master, entity.reminders, key)

    private suspend fun update(account: AccountEntity, calendar: RemoteCalendarEntity, provider: CalendarProvider, link: EventLinkEntity, master: ICalEvent, reminders: List<Int>): RemoteWrite {
        val remoteId = link.remoteId ?: throw GoneException("never sent")
        return try {
            provider.update(account, calendar, remoteId, master, reminders, link.etag)
        } catch (_: ConflictException) {
            provider.update(account, calendar, remoteId, master, reminders, null)
        }
    }

    /** The calendar [entity] was put into here, if that is another one than [calendar] and the server can move it there. */
    private suspend fun targetOf(account: AccountEntity, entity: EventEntity, calendar: RemoteCalendarEntity): RemoteCalendarEntity? =
        if (entity.calendarId == calendar.calendarId || !AccountType.valueOf(account.type).movesEvents) null
        else accountDao.remoteCalendar(entity.calendarId)?.takeIf { it.accountId == account.id }

    private suspend fun move(account: AccountEntity, calendar: RemoteCalendarEntity, provider: CalendarProvider, link: EventLinkEntity, target: RemoteCalendarEntity): EventLinkEntity {
        val remoteId = link.remoteId ?: return link
        val moved = try {
            provider.move(account, calendar, remoteId, target)
        } catch (_: GoneException) {
            null // An earlier try moved it, only its answer was lost; or it was deleted, which the update finds out.
        }
        val at = link.copy(calendarId = target.calendarId, remoteId = moved?.remoteId ?: remoteId, etag = moved?.etag)
        db.withTransaction {
            dropTwin(target.calendarId, at.remoteId!!, link.eventId)
            accountDao.noteAtServer(link.eventId, target.calendarId, at.remoteId, at.etag, link.remoteUpdated)
        }
        return at
    }

    /** The server's event may have come in as another one before its answer did: the one made here stays. */
    private suspend fun dropTwin(calendarId: Long, remoteId: String, eventId: Long) {
        val twin = accountDao.eventLinkByRemoteId(calendarId, remoteId)?.takeIf { it.eventId != eventId && it.syncState == SyncState.CLEAN.name } ?: return
        eventDao.delete(twin.eventId)
        forget(twin.eventId)
    }

    /**
     * An occurrence that was sent changed and is back to the series' values (or was cancelled and restored): its instance at the
     * server is rewritten with the series' values. One that the series no longer has ("this and following", another time) goes
     * there as well; rewriting it would bring it back. Either way it is no longer a separate occurrence.
     */
    private suspend fun pushReverted(account: AccountEntity, calendar: RemoteCalendarEntity, provider: CalendarProvider, event: Event, exceptions: List<EventException>, series: RemoteWrite) {
        val kept = exceptions.map { it.originalStart }.toSet()
        val reverted = accountDao.exceptionLinks(event.id).filter { it.syncState == SyncState.CLEAN.name && it.originalStart !in kept }
        val inSeries = SeriesEdits.producedKeys(event, reverted.map { it.originalStart })
        for (link in reverted) {
            if (link.originalStart in inSeries) {
                val revert = IcsMapper.toIcal(event, listOf(EventException(eventId = event.id, originalStart = link.originalStart))).drop(1).single()
                provider.writeOccurrence(account, calendar, series.remoteId, revert.copy(uid = series.uid ?: revert.uid), event.reminders)
            } else {
                try {
                    link.remoteId?.let { provider.delete(account, calendar, it, null) }
                } catch (e: CalendarApiException) {
                    // The server may have dropped it with the change of the series; that must not hold up the series.
                    if (!SyncFailure.isFinal(e)) throw e
                    AppLog.i("accounts", "old occurrence of event ${event.id} not deleted: ${e.message}")
                }
            }
            accountDao.deleteExceptionLink(link.id)
        }
    }

    /** Drops what is known about an event at its server; the event itself is not touched. */
    private suspend fun forget(eventId: Long) {
        accountDao.deleteEventLink(eventId)
        accountDao.deleteExceptionLinks(eventId)
    }

    /** The key of an occurrence (millis, or epoch day for all-day series) from an iCalendar recurrence id in millis. */
    private fun keyOf(event: Event, recurrenceId: Long?): Long? =
        recurrenceId?.let { if (event.allDay) Math.floorDiv(it, 86_400_000L) else it }

    /** What a pull changed here, for the log: what keeps changing by itself shows there. */
    private class Tally {
        var added = 0
        var changed = 0
        var sameVersion = 0
        var deleted = 0
        var occurrences = 0

        val isEmpty get() = added + changed + deleted + occurrences == 0

        override fun toString() = "$added new, $changed changed ($sameVersion of them the same version), $deleted deleted, $occurrences occurrences"
    }

    private suspend fun pull(account: AccountEntity, calendar: RemoteCalendarEntity, provider: CalendarProvider) {
        val result = provider.syncEvents(account, calendar)
        val tally = db.withTransaction {
            accountDao.upsertRemoteCalendar(
                calendar.copy(syncToken = result.nextToken, lastFullSyncAt = if (result.full) now() else calendar.lastFullSyncAt),
            )
            apply(calendar, provider, result)
        }
        if (!tally.isEmpty) AppLog.i("accounts", "calendar ${calendar.calendarId}${if (result.full) " (all of it)" else ""}: $tally")
    }

    private suspend fun apply(calendar: RemoteCalendarEntity, provider: CalendarProvider, result: EventSyncResult): Tally {
        val calendarId = calendar.calendarId
        val tally = Tally()
        val seen = mutableSetOf<String>()
        val (series, instances) = result.events.partition { it.ical?.recurrenceId == null }
        for (remote in series) {
            seen += remote.remoteId
            val ical = remote.ical
            if (ical == null || ical.cancelled) delete(calendarId, remote.remoteId, tally) else applySeries(calendar, provider, remote, ical, tally)
        }
        for (remote in instances) {
            seen += remote.remoteId
            remote.ical?.let { applyInstance(calendarId, remote, it, tally) }
        }
        if (result.full) removeUnseen(calendarId, seen, result.from, provider.capabilities.takesIds, tally)
        return tally
    }

    /**
     * Whether what was changed here stays although the server has something else ([etag] is its version). It does until it was
     * sent; but a change the server refused must not hide what happens to the event there, a meeting that was moved for example.
     */
    private fun staysAsHere(link: EventLinkEntity, etag: String?): Boolean = when (link.syncState) {
        SyncState.CLEAN.name -> false
        SyncState.NEW.name -> true
        else -> link.refusedAt == null || etag != null && etag == link.etag
    }

    private suspend fun delete(calendarId: Long, remoteId: String, tally: Tally) {
        val link = accountDao.eventLinkByRemoteId(calendarId, remoteId) ?: return
        // A local edit that was not sent yet would be lost with the event; the user's change wins and is sent again.
        if (staysAsHere(link, etag = null)) return
        eventDao.delete(link.eventId)
        forget(link.eventId)
        tally.deleted++
    }

    private suspend fun applySeries(calendar: RemoteCalendarEntity, provider: CalendarProvider, remote: RemoteEvent, ical: ICalEvent, tally: Tally) {
        val calendarId = calendar.calendarId
        // Found by its key: an event that was sent from here and whose answer got lost.
        val link = accountDao.eventLinkByRemoteId(calendarId, remote.remoteId) ?: remote.key?.let { accountDao.eventLinkByRemoteId(calendarId, it) }
        if (link != null && staysAsHere(link, remote.etag)) {
            ical.origin?.let { origin -> eventDao.getById(link.eventId)?.let { origins.learned(origin, it.id, it.createdAt) } }
            // Changed here and not sent yet: keep the local version, but remember the server's version so the send replaces it.
            accountDao.upsertEventLink(
                link.copy(
                    remoteId = remote.remoteId, etag = remote.etag, remoteUpdated = remote.updated,
                    syncState = if (link.syncState == SyncState.NEW.name) SyncState.DIRTY.name else link.syncState,
                    refusedAt = link.refusedAt.takeIf { link.syncState != SyncState.NEW.name },
                ),
            )
            return
        }
        val current = link?.let { eventDao.getById(it.eventId) }
        if (link != null && current == null) forget(link.eventId)
        val (parsed, exdateExceptions) = IcsMapper.fromIcal(listOf(ical), calendarId).firstOrNull() ?: return
        val event = parsed.copy(
            reminders = current?.reminders?.takeIf { provider.keepsOnly(remote.reminders, it) } ?: remote.reminders ?: calendar.defaultReminders,
            // The color of a single event is chosen here and stays here: the servers are not told.
            colorKey = current?.colorKey,
            updatedAt = remote.updated,
        )
        val eventId = if (current == null) {
            tally.added++
            eventDao.insert(event.copy(createdAt = now()).toEntity())
        } else {
            tally.changed++
            if (remote.etag != null && remote.etag == link.etag) tally.sameVersion++
            eventDao.update(event.copy(id = current.id, createdAt = current.createdAt).toEntity())
            current.id
        }
        // The invitation it came from, if the server's event says so: an update of it is then recognised here as well.
        ical.origin?.let { origin -> eventDao.getById(eventId)?.let { origins.learned(origin, eventId, it.createdAt) } }
        // Occurrences cancelled with EXDATE are rebuilt from the series; those changed or cancelled as separate
        // occurrences have their own link and stay.
        exceptionDao.getForEvent(eventId).filter { accountDao.exceptionLink(eventId, it.originalStart) == null }
            .forEach { exceptionDao.delete(eventId, it.originalStart) }
        exdateExceptions.forEach { exceptionDao.upsert(it.copy(eventId = eventId).toEntity()) }
        accountDao.upsertEventLink(
            EventLinkEntity(eventId, calendarId, remote.remoteId, remote.etag, remote.updated, SyncState.CLEAN.name),
        )
    }

    private suspend fun applyInstance(calendarId: Long, remote: RemoteEvent, ical: ICalEvent, tally: Tally) {
        val master = accountDao.eventByUid(calendarId, ical.uid) ?: return // its series is not here (yet)
        val model = master.toModel()
        val masterIcal = IcsMapper.toIcal(model, emptyList()).first()
        val exception = IcsMapper.fromIcal(listOf(masterIcal, ical), calendarId).firstOrNull()?.second?.singleOrNull() ?: return
        val link = accountDao.exceptionLink(master.id, exception.originalStart)
        if (link != null && link.syncState != SyncState.CLEAN.name) return
        val masterLink = accountDao.eventLink(master.id)
        exceptionDao.upsert(exception.copy(eventId = master.id).toEntity())
        tally.occurrences++
        // The trigger on exceptions marks the series as changed here; this change came from the server.
        masterLink?.let { accountDao.upsertEventLink(it) }
        accountDao.upsertExceptionLink(
            ExceptionLinkEntity(link?.id ?: 0, master.id, exception.originalStart, remote.remoteId, remote.etag, SyncState.CLEAN.name),
        )
    }

    /** After a full fetch: what is in the database but no longer at the server was deleted there. */
    private suspend fun removeUnseen(calendarId: Long, seen: Set<String>, from: Long?, takesIds: Boolean, tally: Tally) {
        for (link in accountDao.eventLinks(calendarId).filter { it.remoteId != null && it.remoteId !in seen }) {
            if (link.syncState == SyncState.CLEAN.name) {
                val event = eventDao.getById(link.eventId)?.toModel()
                // The fetch does not reach back that far: such an event may well be there.
                if (from != null && event != null && OccurrenceCalculator.endsBefore(event, Instant.ofEpochMilli(from))) continue
                eventDao.delete(link.eventId)
                forget(link.eventId)
                tally.deleted++
            } else if (!takesIds && EventKeys.isKey(link.remoteId)) {
                // Sent without an answer, and it did not arrive: a new event can be sent again, a deleted one is done with.
                if (link.syncState == SyncState.DELETED.name) forget(link.eventId) else accountDao.noteCreating(link.eventId, null)
            }
        }
    }

    /**
     * Gives up the changes the server of [accountId] refused: the next sync brings its version back. An event that exists
     * only here stays; it is the user's to delete.
     */
    suspend fun discardRefused(accountId: Long) = db.withTransaction {
        for (calendar in accountDao.remoteCalendars(accountId)) {
            val refused = accountDao.pendingEventLinks(calendar.calendarId).filter { it.refusedAt != null && it.syncState != SyncState.NEW.name }
            for (link in refused) {
                if (link.syncState == SyncState.DELETED.name) forget(link.eventId)
                else accountDao.finishSend(link.eventId, SyncState.CLEAN.name)
            }
            if (refused.isNotEmpty()) accountDao.forgetSyncToken(calendar.calendarId)
        }
    }

    /** Removes an account with its calendars, events and links, and what the provider keeps for it. Nothing is sent to the server. */
    suspend fun remove(accountId: Long) {
        val account = accountDao.account(accountId) ?: return
        db.withTransaction {
            accountDao.deleteEventLinksOfAccount(accountId)
            accountDao.deleteExceptionLinksOfAccount(accountId)
            accountDao.deleteCalendarsOfAccount(accountId)
            accountDao.deleteAccount(accountId)
        }
        providers[AccountType.valueOf(account.type)]?.signOut(account)
    }

    private companion object {
        /** How the note of an event the server did not find begins ([EventLinkEntity.lastError]). */
        const val GONE = "not at the server"
    }
}
