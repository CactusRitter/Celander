package com.celander.app.task

import androidx.lifecycle.SavedStateHandle
import android.content.Context
import com.celander.app.calendar.EditorRequest
import com.celander.app.core.database.toModel
import com.celander.app.core.ical.LocalDataIcs
import com.celander.app.core.model.Task
import com.celander.app.core.model.TaskPlace
import com.celander.app.event.EditorViewModel
import com.celander.app.event.PlaceSearch
import com.celander.app.event.RepeatEnd
import com.celander.app.event.RepeatKind
import com.celander.app.event.RepeatSpec
import com.celander.app.event.SeriesEditor
import com.celander.app.intake.ImportNotes
import com.celander.app.search.SearchFilter
import com.celander.app.search.SearchRepository
import com.celander.app.task.google.FakeAuthorizer
import com.celander.app.task.google.FakeTasksRemote
import com.celander.app.task.google.GoogleTasksAccounts
import com.celander.app.task.google.GoogleTasksSync
import com.celander.app.task.google.MutableTimeSource
import com.celander.app.testing.TestEnvironment
import java.io.File
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/** Repeating tasks from the editor to a second device. The clock stands at Friday 2026-10-23. */
@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class RepeatingTaskTest {
    @get:Rule val folder = TemporaryFolder()
    private lateinit var env: TestEnvironment
    private var calendarId = 0L
    private val friday = LocalDate.of(2026, 10, 23)

    @Before
    fun setUp() = runBlocking {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        env = TestEnvironment(folder.root)
        env.calendars.ensureDefault("Personal")
        calendarId = env.calendars.first().single().id
    }

    @After
    fun tearDown() {
        env.close()
        Dispatchers.resetMain()
    }

    private fun plants(calendar: Long = calendarId, rrule: String = "FREQ=WEEKLY") =
        Task(calendarId = calendar, title = "Plants", note = "Balcony", dueDate = friday, dueTime = LocalTime.of(18, 30), rrule = rrule, reminders = listOf(10))

    private suspend fun TestEnvironment.all(): List<Task> = db.taskDao().getAll().map { it.toModel() }

    @Test
    fun doneMakesTheNextOnceAndUndoTakesItBack() = runBlocking {
        val id = env.tasks.create(plants())
        env.tasks.setDone(id, true)
        env.tasks.setDone(id, true)
        val (done, next) = env.all()
        assertTrue(done.done)
        assertEquals(plants().copy(dueDate = friday.plusWeeks(1)), next.copy(id = 0, createdAt = 0, updatedAt = 0))

        env.tasks.setDone(id, false)
        assertEquals(listOf(id), env.all().map { it.id })
        assertNull(env.all().single().completedAt)
    }

    @Test
    fun plainTasksAndTheLastOneMakeNoNext() = runBlocking {
        env.tasks.setDone(env.tasks.create(plants().copy(rrule = null)), true)
        env.tasks.setDone(env.tasks.create(plants(rrule = "FREQ=DAILY;COUNT=1")), true)
        assertTrue(env.all().all { it.done })
        assertEquals(2, env.all().size)
        assertEquals("a plain task's note has no line", "Balcony", env.db.taskDao().getAll().first().note)
    }

    @Test
    fun theEditorSetsMovesAndRemovesTheRepetition() = runBlocking {
        fun editor() = EditorViewModel(SavedStateHandle(), env.events, env.tasks, env.calendars, env.settings, SeriesEditor(env.events), env.snackbars, env.time, PlaceSearch.None, ImportNotes(env.context, env.db.eventDao()))
        suspend fun edit(request: EditorRequest, change: EditorViewModel.() -> Unit) {
            val editor = editor()
            editor.open(request)
            withTimeout(5_000) { editor.state.first { it.draft != null } }
            editor.change()
            editor.save()
            withTimeout(5_000) { editor.outcomes.first() }
        }
        edit(EditorRequest.NewTask(friday.toEpochDay())) {
            setTitle("Bins")
            setRepeat(RepeatSpec(RepeatKind.WEEKLY, weekdays = setOf(DayOfWeek.MONDAY, DayOfWeek.THURSDAY), end = RepeatEnd.UNTIL, until = LocalDate.of(2026, 12, 31)))
        }
        val bins = env.all().single()
        assertEquals("FREQ=WEEKLY;UNTIL=20261231;BYDAY=MO,TH", bins.rrule)
        assertEquals("starts on the first of its days", friday.plusDays(3), bins.dueDate)

        edit(EditorRequest.EditTask(bins.id)) { setNote("Blue one") }
        assertEquals(bins.copy(note = "Blue one"), env.all().single().copy(updatedAt = bins.updatedAt))

        edit(EditorRequest.EditTask(bins.id)) { setHasDueDate(false) }
        assertNull("no date, no repetition", env.all().single().rrule)
        assertEquals("Blue one", env.db.taskDao().getAll().single().note)
    }

    @Test
    fun searchDoesNotFindTheHiddenLine() = runBlocking {
        env.tasks.create(plants())
        val search = SearchRepository(env.db, env.db.calendarDao(), env.db.eventDao(), env.db.exceptionDao(), env.db.taskDao(), env.time, Dispatchers.Default)
        assertEquals(1, search.search("balcony", SearchFilter()).size)
        assertEquals(0, search.search("celander", SearchFilter()).size)
    }

    @Test
    fun theBackupKeepsTheRepetition() = runBlocking {
        env.tasks.create(plants())
        fun ics(e: TestEnvironment) = LocalDataIcs(e.db, e.db.calendarDao(), e.db.eventDao(), e.db.exceptionDao(), e.db.taskDao())
        val text = ics(env).export()
        TestEnvironment(folder.newFolder()).use { other ->
            other.calendars.ensureDefault("Personal")
            ics(other).import(text)
            assertEquals(plants(), other.all().single().copy(id = 0, calendarId = calendarId, createdAt = 0, updatedAt = 0))
        }
    }

    @Test
    fun theEditorSetsThePlaceWithoutADate() = runBlocking {
        val spar = TaskPlace.of("Spar", 47.0707, 15.43819, leave = false)
        val editor = EditorViewModel(SavedStateHandle(), env.events, env.tasks, env.calendars, env.settings, SeriesEditor(env.events), env.snackbars, env.time, PlaceSearch.None, ImportNotes(env.context, env.db.eventDao()))
        editor.open(EditorRequest.NewTask(title = "Bread"))
        withTimeout(5_000) { editor.state.first { it.draft != null } }
        editor.setPlace(spar)
        editor.save()
        withTimeout(5_000) { editor.outcomes.first() }
        val bread = env.all().single()
        assertEquals(spar, bread.place)
        assertNull(bread.dueDate)
        assertEquals("", bread.note)
        assertEquals(listOf(spar), env.tasks.places.first())
    }

    /** A device with its own database and sync, against the shared fake Google. */
    private inner class Device(name: String, server: FakeTasksRemote, clock: MutableTimeSource) : AutoCloseable {
        val env = TestEnvironment(File(folder.root, name).apply { mkdirs() })
        private val accounts = GoogleTasksAccounts(env.context.getSharedPreferences("tasks_$name", Context.MODE_PRIVATE)).apply { connect("me@example.com") }
        val sync = GoogleTasksSync(env.db, accounts, FakeAuthorizer(), server, env.settings, clock)
        val tasks = TaskRepository(env.db, env.db.taskDao(), env.db.googleTasksDao(), clock)
        suspend fun list() = env.db.googleTasksDao().lists().single().calendarId
        override fun close() = env.close()
    }

    private fun twoDevices(test: suspend (Device, Device, FakeTasksRemote, MutableTimeSource) -> Unit) = runBlocking {
        val clock = MutableTimeSource(Instant.parse("2026-10-23T08:00:00Z").toEpochMilli())
        val server = FakeTasksRemote(clock)
        server.addList("L1", "My Tasks", default = true)
        Device("a", server, clock).use { a ->
            Device("b", server, clock).use { b ->
                a.sync.run()
                a.tasks.create(plants(a.list()))
                a.sync.run()
                clock.advance(1_000)
                b.sync.run()
                clock.advance(1_000)
                test(a, b, server, clock)
            }
        }
    }

    @Test
    fun repetitionTimeAndRemindersReachTheOtherDevice() = twoDevices { a, b, server, clock ->
        assertEquals("Balcony\n\n[Celander: cada semana · 18:30 · aviso 10 min]", server.live("L1").single().notes)
        val there = b.env.all().single()
        assertEquals(plants(b.list()), there.copy(id = 0, createdAt = 0, updatedAt = 0))

        b.tasks.setDone(there.id, true)
        b.sync.run()
        clock.advance(1_000)
        a.sync.run()
        assertEquals("completing on one device makes one next", 2, server.live("L1").size)
        val next = a.env.all().single { !it.done }
        assertEquals(friday.plusWeeks(1), next.dueDate)
        assertEquals(listOf(10), next.reminders)
        assertEquals(LocalTime.of(18, 30), next.dueTime)
    }

    @Test
    fun completedOnBothBeforeSyncingLeavesOneNext() = twoDevices { a, b, server, clock ->
        a.tasks.setDone(a.env.all().single().id, true)
        b.tasks.setDone(b.env.all().single().id, true)
        a.sync.run()
        clock.advance(1_000)
        b.sync.run()
        clock.advance(1_000)
        a.sync.run()
        assertEquals(2, server.live("L1").size)
        assertEquals(1, a.env.all().count { !it.done })
        assertEquals(1, b.env.all().count { !it.done })
    }

    @Test
    fun undoAfterSyncingTakesTheNextBackAtGoogle() = twoDevices { a, b, server, clock ->
        val id = a.env.all().single().id
        a.tasks.setDone(id, true)
        a.sync.run()
        clock.advance(1_000)
        a.tasks.setDone(id, false)
        clock.advance(GoogleTasksSync.DELETE_GRACE + 1_000)
        a.sync.run()
        clock.advance(1_000)
        b.sync.run()
        assertEquals(listOf(false), b.env.all().map { it.done })
        assertEquals(friday, b.env.all().single().dueDate)
        assertEquals(1, server.live("L1").size)
    }
}
