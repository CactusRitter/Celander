package com.celander.app.account

import android.content.Context
import com.celander.app.account.google.CalendarApiException
import com.celander.app.core.database.AccountEntity
import com.celander.app.core.database.AccountTriggers
import com.celander.app.core.database.EventEntity
import com.celander.app.core.database.EventExceptionEntity
import com.celander.app.core.database.RemoteCalendarEntity
import com.celander.app.core.database.toModel
import com.celander.app.core.model.AccessRole
import com.celander.app.core.model.AccountStatus
import com.celander.app.core.model.SyncState
import com.celander.app.core.recurrence.SeriesEdits
import com.celander.app.event.zone
import com.celander.app.intake.ImportNotes
import com.celander.app.testing.TestEnvironment
import java.io.IOException
import java.time.Instant
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** No event is lost and none ends up twice, whatever happens while it is on its way to the server. */
@RunWith(RobolectricTestRunner::class)
class AccountSendTest {
    @get:Rule val folder = TemporaryFolder()
    private lateinit var env: TestEnvironment
    private lateinit var server: FakeEventServer
    private lateinit var sync: AccountSync
    private var clock = 0L
    private var accountId = 0L
    private val db get() = env.db

    @Before
    fun open() = start(takesIds = true)

    private fun start(takesIds: Boolean) = runBlocking {
        env = TestEnvironment(folder.newFolder())
        env.context.getSharedPreferences("ics_imports", Context.MODE_PRIVATE).edit().clear().commit()
        AccountTriggers.install(db.openHelper.writableDatabase)
        clock = System.currentTimeMillis()
        server = FakeEventServer(takesIds)
        sync = syncWith(server)
        accountId = db.accountDao().insertAccount(AccountEntity(type = server.type.name, identifier = "a@example.com", displayName = "A", createdAt = 1))
        sync()
        Unit
    }

    private fun syncWith(provider: CalendarProvider) =
        AccountSync(db, db.accountDao(), db.calendarDao(), db.eventDao(), db.exceptionDao(), mapOf(server.type to provider), now = { clock })

    private fun restartLikeMicrosoft() {
        env.close()
        start(takesIds = false)
    }

    @After
    fun close() = env.close()

    private suspend fun sync() = sync.sync(accountId)

    private suspend fun calendar(remoteId: String = "one") = db.accountDao().remoteCalendars(accountId).single { it.remoteId == remoteId }.calendarId

    private fun ms(text: String) = Instant.parse(text).toEpochMilli()

    private suspend fun add(title: String, rrule: String? = null, calendar: String = "one") = db.eventDao().insert(
        EventEntity(
            uid = "local-$title", calendarId = calendar(calendar), title = title, location = "", description = "", colorKey = null, allDay = false,
            startUtc = ms("2026-11-20T10:00:00Z"), endUtc = ms("2026-11-20T11:00:00Z"), startDay = null, endDay = null, timeZone = "UTC",
            rrule = rrule, reminders = emptyList(), isSample = false, createdAt = 1, updatedAt = 1,
        ),
    )

    private fun occurrence(id: Long, start: String, title: String) = EventExceptionEntity(
        eventId = id, originalStart = ms(start), cancelled = false, title = title, location = null, description = null, allDay = null,
        startUtc = null, endUtc = null, startDay = null, endDay = null,
    )

    private suspend fun rename(id: Long, title: String) = db.eventDao().update(db.eventDao().getById(id)!!.copy(title = title))

    private suspend fun moveTo(id: Long, calendar: String) = env.events.update(env.events.get(id)!!.copy(calendarId = calendar(calendar)))

    private suspend fun titles(calendar: String = "one") = db.eventDao().getForCalendar(calendar(calendar)).map { it.title }

    private suspend fun link(id: Long) = db.accountDao().eventLink(id)

    private suspend fun pending() = db.accountDao().remoteCalendars(accountId).flatMap { db.accountDao().pendingEventLinks(it.calendarId) }

    /** Deletions made up to now may be sent. */
    private fun afterUndo() {
        clock = System.currentTimeMillis() + EventSend.UNDO_GRACE + 2_000
    }

    // --- Changed or deleted while it is being sent ---

    @Test
    fun anEditWhileTheEventIsBeingCreatedIsKeptAndSentNext() = runBlocking {
        val id = add("Dentist")
        server.meanwhile = { rename(id, "Dentist at nine") }
        assertEquals(SyncOutcome.Done(AccountSyncScheduler.LOCAL_CHANGE_DELAY), sync())
        assertEquals(listOf("Dentist at nine"), titles())
        assertEquals(SyncOutcome.Done(), sync())
        assertEquals(listOf("Dentist at nine"), server.titles())
        assertEquals(listOf("Dentist at nine"), titles())
        assertTrue(pending().isEmpty())
    }

    @Test
    fun anEditWhileAnotherOneIsBeingSentIsNotOverwrittenByThePull() = runBlocking {
        val id = add("Dentist")
        sync()
        rename(id, "Second")
        server.meanwhile = { rename(id, "Third") }
        sync()
        assertEquals(listOf("Third"), titles())
        sync()
        assertEquals(listOf("Third"), server.titles())
        assertEquals(listOf("Third"), titles())
    }

    @Test
    fun anEventDeletedWhileItIsBeingCreatedGoesAtTheServerToo() = runBlocking {
        val id = add("Dentist")
        server.meanwhile = { db.eventDao().delete(id) }
        sync()
        assertEquals(listOf("Dentist"), server.titles())
        assertTrue("the pull does not bring it back", titles().isEmpty())
        afterUndo()
        sync()
        assertTrue(server.titles().isEmpty())
        assertTrue(titles().isEmpty())
        assertNull(link(id))
    }

    @Test
    fun leavingTheAppWhileAnEventIsBeingSentFinishesIt() = runBlocking {
        val id = add("Dentist")
        val sending = CompletableDeferred<Unit>()
        val answer = CompletableDeferred<Unit>()
        server.meanwhile = {
            sending.complete(Unit)
            answer.await()
        }
        val job = async { sync() }
        sending.await()
        job.cancel()
        answer.complete(Unit)
        job.cancelAndJoin()
        assertEquals(SyncState.CLEAN.name, link(id)!!.syncState)
        sync()
        assertEquals(listOf("Dentist"), server.titles())
        assertEquals(listOf("Dentist"), titles())
    }

    // --- Lost answers ---

    @Test
    fun aLostAnswerDoesNotMakeASecondEvent() = runBlocking {
        val id = add("Dentist")
        server.loseAnswer = true
        sync()
        assertEquals("known by its key", listOf("Dentist"), titles())
        repeat(3) { sync() }
        assertEquals(listOf("Dentist"), server.titles())
        assertEquals(listOf("Dentist"), titles())
        assertEquals(SyncState.CLEAN.name, link(id)!!.syncState)
    }

    @Test
    fun aLostAnswerFromAServerWithIdsOfItsOwnDoesNotEither() = runBlocking {
        restartLikeMicrosoft()
        val arrived = add("Arrived")
        server.loseAnswer = true
        sync()
        assertEquals(listOf("Arrived"), titles())
        assertEquals("server-1", link(arrived)!!.remoteId)
        // This one never gets there: once a sync has seen that, it is sent again.
        server.refusal = { if (it == "create") IOException("timeout") else null }
        add("On its way")
        sync()
        server.refusal = { null }
        repeat(2) { sync() }
        assertEquals(listOf("Arrived", "On its way"), server.titles())
        assertEquals(listOf("Arrived", "On its way"), titles())
        assertTrue(pending().isEmpty())
    }

    @Test
    fun anEventDeletedAfterItsAnswerWasLostGoesThereAsWell() = runBlocking {
        restartLikeMicrosoft()
        val id = add("Dentist")
        server.loseAnswer = true
        server.meanwhile = { db.eventDao().delete(id) }
        sync()
        afterUndo()
        repeat(2) { sync() }
        assertTrue(server.titles().isEmpty())
        assertTrue(titles().isEmpty())
        assertTrue(pending().isEmpty())
    }

    @Test
    fun aSeriesWhoseOccurrenceFailsIsNotCreatedAgain() = runBlocking {
        val id = add("Gym", rrule = "FREQ=WEEKLY")
        db.exceptionDao().upsert(occurrence(id, "2026-11-27T10:00:00Z", "Gym late"))
        server.refusal = { if (it == "occurrence") IOException("timeout") else null }
        sync()
        server.refusal = { null }
        sync()
        assertEquals(listOf("Gym"), server.titles())
        assertEquals(1, server.occurrences.size)
        assertEquals(listOf("Gym"), titles())
        assertTrue(pending().isEmpty())
    }

    // --- Undo ---

    @Test
    fun anUndoneDeletionStaysLinkedToItsEvent() = runBlocking {
        val id = add("Dentist")
        sync()
        val before = link(id)!!
        env.events.restore(env.events.delete(id)!!)
        val after = link(id)!!
        assertEquals(before.remoteId, after.remoteId)
        assertEquals(SyncState.DIRTY.name, after.syncState)
        assertNull(after.deletedAt)
        // One the server never answered for is new again, under the same key.
        val unsent = add("Lost")
        db.accountDao().noteCreating(unsent, "ce1")
        env.events.restore(env.events.delete(unsent)!!)
        assertEquals(SyncState.NEW.name, link(unsent)!!.syncState)
        assertEquals("ce1", link(unsent)!!.remoteId)
    }

    @Test
    fun anUndoneDeletionNeverReachesTheServer() = runBlocking {
        val id = add("Dentist")
        sync()
        val snapshot = env.events.delete(id)!!
        clock = System.currentTimeMillis()
        val outcome = sync()
        assertTrue("comes back when Undo is gone", (outcome as SyncOutcome.Done).againIn!! in 1..EventSend.UNDO_GRACE)
        assertEquals(listOf("Dentist"), server.titles())
        env.events.restore(snapshot)
        afterUndo()
        sync()
        assertEquals("the same event, not a copy", 1, server.log.count { it.startsWith("create") })
        assertFalse("delete" in server.log)
        assertEquals(listOf("Dentist"), titles())

        env.events.delete(id)
        afterUndo()
        sync()
        assertTrue(server.titles().isEmpty())
    }

    // --- Refused changes ---

    @Test
    fun aRefusedChangeIsNotSentOverAndOverNorHidesWhatHappensAtTheServer() = runBlocking {
        val id = add("Meeting")
        sync()
        rename(id, "My meeting")
        server.refusal = { if (it == "update") CalendarApiException(403, "no", "forbiddenForNonOrganizer") else null }
        assertEquals(SyncOutcome.Done(), sync())
        sync()
        assertEquals(1, server.log.count { it.startsWith("update") })
        assertEquals(listOf("My meeting"), titles())
        assertNotNull(link(id)!!.refusedAt)

        // The organizer changes the meeting: that must not stay hidden behind a change that cannot be saved.
        server.edit(server.events.keys.single()) { it.copy(summary = "Meeting, new room") }
        sync()
        assertEquals(listOf("Meeting, new room"), titles())
        assertEquals(SyncState.CLEAN.name, link(id)!!.syncState)
    }

    @Test
    fun theNextEditOrTheUserGiveARefusedChangeAnotherChance() = runBlocking {
        val id = add("Refused")
        server.refusal = { CalendarApiException(400, "Invalid value") }
        repeat(2) { sync() }
        assertEquals(1, server.log.size)
        rename(id, "Fixed")
        assertNull(link(id)!!.refusedAt)
        sync()
        assertEquals(2, server.log.size)
        server.refusal = { null }
        // An event that is only here cannot be given up for the server's version.
        sync.discardRefused(accountId)
        assertEquals(listOf("Fixed"), titles())
        db.accountDao().clearRefused(accountId)
        sync()
        assertEquals(listOf("Fixed"), server.titles())
    }

    @Test
    fun givingUpRefusedChangesBringsTheServersVersionBack() = runBlocking {
        val changed = add("Changed")
        val deleted = add("Deleted")
        sync()
        rename(changed, "Mine")
        db.eventDao().delete(deleted)
        afterUndo()
        server.refusal = { CalendarApiException(403, "no") }
        sync()
        assertEquals(listOf("Mine"), titles())
        sync.discardRefused(accountId)
        sync()
        assertEquals(setOf("Changed", "Deleted"), titles().toSet())
        assertTrue(pending().isEmpty())
    }

    @Test
    fun oneCalendarTheServerRefusesDoesNotStopTheOthers() = runBlocking {
        val broken = object : CalendarProvider by server {
            override suspend fun syncEvents(account: AccountEntity, calendar: RemoteCalendarEntity) =
                if (calendar.remoteId == "one") throw CalendarApiException(404, "Not Found") else server.syncEvents(account, calendar)
        }
        add("Other", calendar = "two")
        val outcome = syncWith(broken).sync(accountId)
        assertEquals(listOf("Other"), server.titles("two"))
        assertFalse((outcome as SyncOutcome.Failed).passing)
        assertEquals(AccountStatus.ERROR.name, db.accountDao().account(accountId)!!.status)
    }

    @Test
    fun anEventDeletedInACalendarThatCannotBeWrittenToComesBack() = runBlocking {
        val id = add("Holiday")
        sync()
        server.roles["one"] = AccessRole.READER
        db.eventDao().delete(id)
        sync()
        assertEquals(listOf("Holiday"), titles())
        assertTrue(pending().isEmpty())
        assertFalse("delete" in server.log)
    }

    @Test
    fun anEventDeletedElsewhereWhileItWasChangedHereComesBackOnce() = runBlocking {
        val id = add("Dentist")
        sync()
        rename(id, "Dentist at nine")
        server.remove(server.events.keys.single())
        repeat(3) { sync() }
        assertEquals(listOf("Dentist at nine"), server.titles())
        assertEquals(listOf("Dentist at nine"), titles())
        assertTrue(pending().isEmpty())
    }

    @Test
    fun anEventTheServerDoesNotFindOnceIsNotMadeAgain() = runBlocking {
        val id = add("Dentist")
        sync()
        moveTo(id, "two")
        server.refusal = { if (it == "update") GoneException("HTTP 404") else null }
        sync()
        server.refusal = { null }
        repeat(2) { sync() }
        assertEquals(1, server.events.size)
        assertEquals(1, server.log.count { it.startsWith("create") })
        assertEquals(listOf("Dentist"), titles("two"))
        assertTrue(pending().isEmpty())
    }

    // --- Another calendar, the color ---

    @Test
    fun anotherCalendarOfTheAccountMovesTheEventItself() = runBlocking {
        val id = add("Dentist")
        sync()
        val remoteId = server.events.keys.single()
        moveTo(id, "two")
        rename(id, "Dentist moved")
        repeat(2) { sync() }
        assertEquals(setOf(remoteId), server.events.keys)
        assertEquals(listOf("Dentist moved"), server.titles("two"))
        assertEquals(listOf("Dentist moved"), titles("two"))
        assertTrue(titles("one").isEmpty())
        assertEquals("the row stays", id, db.eventDao().getAll().single().id)
        assertTrue(pending().isEmpty())
    }

    @Test
    fun aMoveWhoseAnswerIsLostIsNotDoneTwice() = runBlocking {
        val id = add("Dentist")
        sync()
        moveTo(id, "two")
        server.loseAnswer = true
        repeat(3) { sync() }
        assertEquals(1, server.events.size)
        assertEquals(listOf("Dentist"), titles("two"))
        assertTrue(titles("one").isEmpty())
        assertTrue(pending().isEmpty())
    }

    @Test
    fun anEventPutIntoAnotherCalendarBeforeItWasSentGoesOnlyThere() = runBlocking {
        moveTo(add("Dentist"), "two")
        repeat(2) { sync() }
        assertTrue(server.titles("one").isEmpty())
        assertEquals(listOf("Dentist"), server.titles("two"))
        assertEquals(listOf("Dentist"), titles("two"))
        assertTrue(pending().isEmpty())
    }

    @Test
    fun anEventPutIntoAnotherCalendarAfterItsAnswerWasLostEndsUpThereOnce() = runBlocking {
        val id = add("Dentist")
        server.refusal = { if (it == "create") IOException("timeout") else null }
        sync()
        server.refusal = { null }
        moveTo(id, "two")
        repeat(3) { sync() }
        assertEquals(1, server.events.size)
        assertEquals(listOf("Dentist"), server.titles("two"))
        assertEquals(listOf("Dentist"), titles("two"))
        assertTrue(pending().isEmpty())
    }

    @Test
    fun whereTheServerCannotMoveTheEventIsMadeAnewAndDeleted() = runBlocking {
        restartLikeMicrosoft()
        val id = add("Gym", rrule = "FREQ=WEEKLY")
        db.exceptionDao().upsert(occurrence(id, "2026-11-27T10:00:00Z", "Gym late"))
        sync()
        // It came from an invitation: the next version of that has to find it in its new place.
        val notes = ImportNotes(env.context, db.eventDao()).also { it.put("invite@example", id, createdAt = 1, sequence = 2) }
        moveTo(id, "two")
        sync()
        afterUndo()
        repeat(2) { sync() }
        assertTrue(server.titles("one").isEmpty())
        assertEquals(listOf("Gym"), server.titles("two"))
        assertTrue(titles("one").isEmpty())
        val moved = db.eventDao().getForCalendar(calendar("two")).single()
        assertEquals("Gym late", db.exceptionDao().getForEvent(moved.id).single().title)
        assertEquals(ImportNotes.Note(moved.id, 1, 2), notes.get("invite@example"))
        assertTrue(pending().isEmpty())
    }

    @Test
    fun theColorOfAnEventStaysWhenItComesBackFromTheServer() = runBlocking {
        val id = add("Dentist")
        db.eventDao().update(db.eventDao().getById(id)!!.copy(colorKey = "teal"))
        sync()
        assertEquals("teal", db.eventDao().getById(id)!!.colorKey)
        server.edit(server.events.keys.single()) { it.copy(summary = "Dentist, second floor") }
        sync()
        val event = db.eventDao().getById(id)!!
        assertEquals("Dentist, second floor", event.title)
        assertEquals("teal", event.colorKey)
    }

    // --- Occurrences that left their series ---

    /** "This and following" deleted from the third week on: the changed fourth and fifth are not the series' any more. */
    @Test
    fun occurrencesTheSeriesNoLongerHasAreNotBroughtBack() = runBlocking {
        val id = add("Gym", rrule = "FREQ=WEEKLY")
        db.exceptionDao().upsert(occurrence(id, "2026-11-27T10:00:00Z", "Second"))
        db.exceptionDao().upsert(occurrence(id, "2026-12-11T10:00:00Z", "Fourth"))
        db.exceptionDao().upsert(occurrence(id, "2026-12-18T10:00:00Z", "Fifth"))
        sync()
        assertEquals(3, server.occurrences.size)
        val event = db.eventDao().getById(id)!!.toModel()
        val key = ms("2026-12-04T10:00:00Z")
        val exceptions = db.exceptionDao().getForEvent(id).map { it.toModel(event.zone) }
        env.events.replace(SeriesEdits.endBefore(event, key)!!, SeriesEdits.exceptionsBefore(exceptions, key))
        server.log.clear()
        repeat(2) { sync() }
        assertEquals(listOf("Second"), server.occurrences.values.map { it.summary })
        assertEquals(2, server.log.count { it == "delete" })
        assertEquals(1, db.accountDao().exceptionLinks(id).size)
        assertEquals(1, db.exceptionDao().getForEvent(id).size)
        assertTrue(pending().isEmpty())
    }

    @Test
    fun anOldOccurrenceTheServerRefusesToDeleteDoesNotHoldUpTheSeries() = runBlocking {
        val id = add("Gym", rrule = "FREQ=WEEKLY")
        db.exceptionDao().upsert(occurrence(id, "2026-12-11T10:00:00Z", "Fourth"))
        sync()
        val event = db.eventDao().getById(id)!!.toModel()
        env.events.replace(SeriesEdits.endBefore(event, ms("2026-12-04T10:00:00Z"))!!, emptyList())
        server.refusal = { if (it == "delete") CalendarApiException(400, "Invalid") else null }
        sync()
        assertTrue(pending().isEmpty())
        assertTrue(db.accountDao().exceptionLinks(id).isEmpty())
    }

    // --- Full fetches ---

    @Test
    fun aFullFetchLeavesEventsFromBeforeItAlone() = runBlocking {
        val old = add("Old")
        val new = add("New")
        sync()
        db.eventDao().getById(old)!!.let { db.eventDao().update(it.copy(startUtc = ms("2020-01-01T10:00:00Z"), endUtc = ms("2020-01-01T11:00:00Z"))) }
        sync()
        val empty = object : CalendarProvider by server {
            override suspend fun syncEvents(account: AccountEntity, calendar: RemoteCalendarEntity) =
                EventSyncResult(emptyList(), "T2", full = true, from = ms("2024-12-01T00:00:00Z"))
        }
        syncWith(empty).sync(accountId)
        assertNotNull(db.eventDao().getById(old))
        assertNull(db.eventDao().getById(new))
    }
}
