package com.celander.app.intake

import android.content.Context
import com.celander.app.account.AccountSync
import com.celander.app.account.CalendarProvider
import com.celander.app.account.EventSyncResult
import com.celander.app.account.ProviderCapabilities
import com.celander.app.account.RemoteCalendar
import com.celander.app.account.RemoteEvent
import com.celander.app.account.RemoteWrite
import com.celander.app.account.google.GoogleCalendarMapper
import com.celander.app.account.microsoft.GraphCalendarMapper
import com.celander.app.calendar.data.CalendarContentRepository
import com.celander.app.core.database.AccountEntity
import com.celander.app.core.database.AccountTriggers
import com.celander.app.core.database.EventEntity
import com.celander.app.core.database.RemoteCalendarEntity
import com.celander.app.core.ical.ICalEvent
import com.celander.app.core.ical.InviteOrigin
import com.celander.app.core.model.AccessRole
import com.celander.app.core.model.AccountType
import com.celander.app.testing.TestEnvironment
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** An invitation added on one device is recognised on another one, or after a reinstall. */
@RunWith(RobolectricTestRunner::class)
class InviteAcrossDevicesTest {
    @get:Rule val folder = TemporaryFolder()

    /** One event at a server that, like Google and Outlook, gives it a UID of its own. */
    private class Server : CalendarProvider {
        override val type = AccountType.GOOGLE
        override val capabilities = ProviderCapabilities(canWrite = true, maxReminders = null, hasCalendarList = true)
        var stored: ICalEvent? = null

        override suspend fun listCalendars(account: AccountEntity) =
            listOf(RemoteCalendar("primary", "Mine", null, AccessRole.OWNER, isPrimary = true, selected = true, defaultReminders = emptyList(), timeZone = "UTC"))

        override suspend fun syncEvents(account: AccountEntity, calendar: RemoteCalendarEntity) =
            EventSyncResult(listOfNotNull(stored?.let { RemoteEvent("r1", "e", 1, it) }), "T", full = false)

        override suspend fun create(account: AccountEntity, calendar: RemoteCalendarEntity, master: ICalEvent, reminders: List<Int>, key: String): RemoteWrite {
            stored = master.copy(uid = "server@google")
            return RemoteWrite("r1", "server@google", "e", 1)
        }

        override suspend fun update(account: AccountEntity, calendar: RemoteCalendarEntity, remoteId: String, master: ICalEvent, reminders: List<Int>, etag: String?): RemoteWrite {
            // A patch: what is not sent stays.
            stored = master.copy(uid = "server@google", origin = master.origin ?: stored?.origin)
            return RemoteWrite(remoteId, "server@google", "e2", 2)
        }
    }

    private inner class Device(server: Server) {
        val env = TestEnvironment(folder.newFolder())
        val intake: IntakeRepository
        private val sync: AccountSync
        private var account = 0L

        init {
            // A new install knows nothing about earlier imports.
            env.context.getSharedPreferences("ics_imports", Context.MODE_PRIVATE).edit().clear().commit()
            val db = env.db
            AccountTriggers.install(db.openHelper.writableDatabase)
            val notes = ImportNotes(env.context, db.eventDao())
            val content = CalendarContentRepository(db.calendarDao(), db.eventDao(), db.exceptionDao(), db.taskDao(), Dispatchers.IO)
            intake = IntakeRepository(notes, env.events, db.eventDao(), env.calendars, content)
            sync = AccountSync(db, db.accountDao(), db.calendarDao(), db.eventDao(), db.exceptionDao(), mapOf(AccountType.GOOGLE to server), origins = notes)
        }

        suspend fun connect(): Long {
            account = env.db.accountDao().insertAccount(AccountEntity(type = "GOOGLE", identifier = "a@example.com", displayName = "A", createdAt = 1))
            sync()
            return env.db.accountDao().remoteCalendars(account).single().calendarId
        }

        suspend fun sync() {
            sync.sync(account)
        }

        suspend fun events() = env.db.eventDao().getForCalendar(env.db.accountDao().remoteCalendars(account).single().calendarId)
    }

    private fun version(sequence: Int, summary: String = "Dinner", method: String = "REQUEST") =
        entry(ics(vevent(summary = summary, more = arrayOf("SEQUENCE:$sequence")), method = method))

    @Test
    fun anUpdateAndACancellationAreRecognisedElsewhere() = runBlocking {
        val server = Server()
        val first = Device(server)
        val calendar = first.connect()
        first.intake.add(version(1), calendar, emptyList())
        first.sync()
        assertEquals(InviteOrigin("a@example", 1), server.stored!!.origin)

        val second = Device(server)
        second.connect()
        assertEquals(Verdict.UNCHANGED, IntakePlan.verdict(version(1), second.intake.find(version(1))))
        assertEquals(Verdict.OUTDATED, IntakePlan.verdict(version(0), second.intake.find(version(0))))
        val later = version(2, "Dinner at eight")
        assertEquals(Verdict.UPDATE, IntakePlan.verdict(later, second.intake.find(later)))
        second.intake.apply(later, second.intake.find(later)!!)
        second.sync()
        assertEquals(listOf("Dinner at eight"), second.events().map { it.title })
        assertEquals(InviteOrigin("a@example", 2), server.stored!!.origin)

        val third = Device(server)
        third.connect()
        // Edited here afterwards: the mark stays at the server.
        third.env.db.eventDao().update(third.events().single().copy(title = "Supper"))
        third.sync()
        assertEquals(InviteOrigin("a@example", 2), server.stored!!.origin)
        val cancel = version(3, method = "CANCEL")
        assertEquals(Verdict.CANCEL, IntakePlan.verdict(cancel, third.intake.find(cancel)))
        listOf(first, second, third).forEach { it.env.close() }
    }

    @Test
    fun anEventWithoutAnInvitationSendsNoOrigin() = runBlocking {
        val server = Server()
        val device = Device(server)
        val calendar = device.connect()
        device.env.db.eventDao().insert(
            EventEntity(
                uid = "local", calendarId = calendar, title = "Own", location = "", description = "", colorKey = null, allDay = true,
                startUtc = null, endUtc = null, startDay = 20_000, endDay = 20_000, timeZone = "UTC", rrule = null,
                reminders = emptyList(), isSample = false, createdAt = 5, updatedAt = 5,
            ),
        )
        device.sync()
        assertEquals("Own", server.stored!!.summary)
        assertNull(server.stored!!.origin)
        device.env.close()
    }

    private val sample = ICalEvent(uid = "x", summary = "S", start = 0, end = 3_600_000, allDay = false, timeZone = "UTC", origin = InviteOrigin("a:b@example", 4))

    @Test
    fun googleKeepsItInPrivateProperties() {
        val written = GoogleCalendarMapper.toJson(sample, emptyList())
        val answer = JsonObject(written + ("id" to JsonPrimitive("g1")))
        assertEquals(sample.origin, GoogleCalendarMapper.event(answer, "UTC")!!.ical!!.origin)
        assertNull(GoogleCalendarMapper.toJson(sample.copy(origin = null), emptyList())["extendedProperties"])
        assertNull(GoogleCalendarMapper.toJson(sample.copy(recurrenceId = 0), emptyList())["extendedProperties"])
    }

    @Test
    fun microsoftKeepsItInAnExtendedProperty() {
        val written = GraphCalendarMapper.toJson(sample, emptyList())
        val answer = JsonObject(written + ("id" to JsonPrimitive("m1")))
        assertEquals(sample.origin, GraphCalendarMapper.event(answer)!!.ical!!.origin)
        assertNull(GraphCalendarMapper.toJson(sample.copy(origin = null), emptyList())["singleValueExtendedProperties"])
    }
}
