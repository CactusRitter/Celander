package com.celander.app.event

import com.celander.app.core.database.AccountEntity
import com.celander.app.core.database.CalendarEntity
import com.celander.app.core.database.RemoteCalendarEntity
import com.celander.app.core.model.AccessRole
import com.celander.app.core.model.CalendarSource
import com.celander.app.core.model.EventAccess
import com.celander.app.core.model.ReadOnlyReason
import com.celander.app.testing.TestEnvironment
import com.celander.app.testing.allDayEvent
import java.time.LocalDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.filterIsInstance
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Events of calendars that can only be read (holidays, birthdays, subscriptions) offer no changes. */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class EventDetailAccessTest {
    @get:Rule val folder = TemporaryFolder()
    private lateinit var env: TestEnvironment

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        env = TestEnvironment(folder.root)
    }

    @After
    fun tearDown() {
        env.close()
        Dispatchers.resetMain()
    }

    private suspend fun accountCalendar(role: AccessRole): Long {
        val dao = env.db.accountDao()
        val account = dao.account("GOOGLE", "a@example.com")?.id
            ?: dao.insertAccount(AccountEntity(type = "GOOGLE", identifier = "a@example.com", displayName = "A", createdAt = 1))
        val calendar = env.db.calendarDao().insert(CalendarEntity(name = role.name, colorKey = "blue", createdAt = 1, source = CalendarSource.ACCOUNT.name))
        dao.upsertRemoteCalendar(RemoteCalendarEntity(calendar, account, role.name, role.name, syncToken = null))
        return calendar
    }

    private suspend fun shown(calendarId: Long): EventDetailUiState.Ready {
        val id = env.events.create(allDayEvent(0, LocalDate.of(2026, 12, 25)).copy(calendarId = calendarId))
        val viewModel = EventDetailViewModel(env.events, EventActions(env.events), env.calendars, env.snackbars)
        viewModel.show(id, LocalDate.of(2026, 12, 25).toEpochDay())
        return viewModel.state.filterIsInstance<EventDetailUiState.Ready>().first()
    }

    @Test
    fun onlyCalendarsThatCanBeWrittenToOfferEditAndDelete() = runBlocking {
        val holidays = shown(accountCalendar(AccessRole.READER))
        assertEquals(EventAccess(canEdit = false, canDelete = false, reason = ReadOnlyReason.CALENDAR), holidays.access)
        assertTrue(holidays.deleteScopes.isEmpty())
        assertEquals(EventAccess(), shown(accountCalendar(AccessRole.OWNER)).access)
        env.calendars.ensureDefault("Personal")
        assertEquals(EventAccess(), shown(env.calendars.first().first().id).access)
    }
}
