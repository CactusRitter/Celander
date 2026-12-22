package com.celander.app.account

import com.celander.app.account.google.CalendarApiException
import com.celander.app.account.ics.IcsFeedException
import com.celander.app.account.microsoft.UnsupportedRecurrenceException
import com.celander.app.calendar.AccountProblem
import com.celander.app.core.database.AccountEntity
import com.celander.app.core.database.EventEntity
import com.celander.app.core.database.EventExceptionEntity
import com.celander.app.core.database.EventLinkEntity
import com.celander.app.core.database.RefusedChange
import com.celander.app.core.model.AccountStatus
import com.celander.app.core.model.SyncState
import com.celander.app.core.ui.SnackbarMessage
import java.io.IOException
import java.net.UnknownHostException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EventSendTest {
    private val sent = EventEntity(
        id = 7, uid = "local", calendarId = 1, title = "Dentist", location = "", description = "", colorKey = null, allDay = false,
        startUtc = 1_000, endUtc = 2_000, startDay = null, endDay = null, timeZone = "UTC", rrule = "FREQ=WEEKLY", reminders = listOf(10),
        isSample = false, createdAt = 5, updatedAt = 5,
    )

    private fun cancelled(id: Long, start: Long) = EventExceptionEntity(id, 7, start, true, null, null, null, null, null, null, null, null)

    private fun link(deletedAt: Long? = null, refusedAt: Long? = null) =
        EventLinkEntity(7, 1, "r", "e", syncState = SyncState.DELETED.name, deletedAt = deletedAt, refusedAt = refusedAt)

    @Test
    fun onlyAnEventNobodyTouchedMeanwhileCountsAsAgreed() {
        val exceptions = listOf(cancelled(1, 100))
        // The server's UID, a save without changes and exceptions written anew are no change.
        assertEquals(SyncState.CLEAN, EventSend.stateAfter(sent, exceptions, sent.copy(uid = "server", updatedAt = 9), listOf(cancelled(4, 100))))
        assertEquals(SyncState.DIRTY, EventSend.stateAfter(sent, exceptions, sent.copy(startUtc = 1_500), exceptions))
        assertEquals(SyncState.DIRTY, EventSend.stateAfter(sent, exceptions, sent.copy(calendarId = 2), exceptions))
        assertEquals(SyncState.DIRTY, EventSend.stateAfter(sent, exceptions, sent, exceptions + cancelled(2, 200)))
        assertEquals(SyncState.DELETED, EventSend.stateAfter(sent, exceptions, null, emptyList()))
    }

    @Test
    fun aDeletionWaitsUntilUndoIsGone() {
        assertEquals(EventSend.UNDO_GRACE, EventSend.undoLeft(link(deletedAt = 50_000), now = 50_000))
        assertEquals(2_000L, EventSend.undoLeft(link(deletedAt = 50_000), now = 58_000))
        assertEquals(0L, EventSend.undoLeft(link(deletedAt = 50_000), now = 60_000))
        assertEquals("a clock set back", 0L, EventSend.undoLeft(link(deletedAt = 50_000), now = 49_000))
        assertEquals("from before the update", 0L, EventSend.undoLeft(link(), now = 50_000))
        assertTrue("longer than the message with Undo", EventSend.UNDO_GRACE > SnackbarMessage.ACTION_DURATION)
    }

    @Test
    fun aRefusedChangeRestsForADay() {
        assertFalse(EventSend.isParked(link(), now = 5))
        assertTrue(EventSend.isParked(link(refusedAt = 1_000), now = 1_000))
        assertFalse(EventSend.isParked(link(refusedAt = 1_000), now = 1_000 + EventSend.REFUSED_PAUSE))
    }

    @Test
    fun theKeyIsAlwaysTheSameForAnEventAndAnIdGoogleAccepts() {
        val key = EventKeys.of(sent)
        assertEquals(key, EventKeys.of(sent.copy(title = "Edited", startUtc = 9, updatedAt = 99)))
        assertTrue(key, Regex("[0-9a-v]{5,1024}").matches(key))
        assertTrue(EventKeys.isKey(key))
        assertFalse(EventKeys.isKey("33dk7igrf8pufqiunu5nbn58vc"))
        assertFalse(EventKeys.isKey(null))
        val others = listOf(sent.copy(id = 8), sent.copy(uid = "x"), sent.copy(createdAt = 6), sent.copy(calendarId = 2)).map { EventKeys.of(it) } +
            EventKeys.of(sent, replaces = "gone")
        others.forEach { assertNotEquals(key, it) }
        assertEquals(others.size, others.toSet().size)
    }

    @Test
    fun failuresAreToldApart() {
        val passing = listOf(
            UnknownHostException("www.googleapis.com"), IOException("timeout"), IllegalStateException("?"),
            CalendarApiException(500), CalendarApiException(503), CalendarApiException(429), CalendarApiException(408), CalendarApiException(409),
            CalendarApiException(403, "Rate Limit Exceeded", "rateLimitExceeded"), CalendarApiException(403, "Quota", "quotaExceeded"),
            IcsFeedException(503),
        )
        val final = listOf(
            CalendarApiException(400, "Invalid value"), CalendarApiException(404), CalendarApiException(410),
            CalendarApiException(403, "Shared properties can only be changed by the organizer", "forbiddenForNonOrganizer"), CalendarApiException(403),
            GoneException(), UnsupportedRecurrenceException("hourly"), IcsFeedException(404), IcsFeedException(0),
        )
        passing.forEach { assertFalse(it.toString(), SyncFailure.isFinal(it)) }
        final.forEach { assertTrue(it.toString(), SyncFailure.isFinal(it)) }
    }

    @Test
    fun theHomeScreenTellsTheMostPressingProblem() {
        val ok = AccountEntity(id = 1, type = "GOOGLE", identifier = "a@example.com", displayName = "A", createdAt = 1)
        val refused = listOf(RefusedChange(1, 7, "Dentist", "DIRTY"))
        assertNull(AccountProblem.of(listOf(ok, ok.copy(status = AccountStatus.ERROR.name)), emptyList()))
        assertEquals(AccountProblem.Refused(1), AccountProblem.of(listOf(ok), refused))
        assertEquals(AccountProblem.SignIn("A"), AccountProblem.of(listOf(ok.copy(status = AccountStatus.NEEDS_SIGN_IN.name)), refused))
    }
}
