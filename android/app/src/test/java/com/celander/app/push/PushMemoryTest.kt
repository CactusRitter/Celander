package com.celander.app.push

import android.content.Context
import android.content.SharedPreferences
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class PushMemoryTest {
    private lateinit var prefs: SharedPreferences
    private var clock = 1_000_000L

    @Before
    fun setUp() {
        prefs = ApplicationProvider.getApplicationContext<Context>().getSharedPreferences("push_test", Context.MODE_PRIVATE)
        prefs.edit().clear().commit()
    }

    @Test
    fun onlyTheUnsupportedAnswerIsRemembered() {
        assertTrue(PushUnsupported.isPermanent(400, "Push notifications are not supported by this resource. [pushNotSupportedForRequestedResource]"))
        assertFalse(PushUnsupported.isPermanent(400, "Bad Request [badRequest]"))
        assertFalse(PushUnsupported.isPermanent(403, "[pushNotSupportedForRequestedResource]"))
        assertFalse(PushUnsupported.isPermanent(400, null))
    }

    @Test
    fun anUnsupportedCalendarIsSkippedUntilTimePassesOrTheAccountIsForgotten() {
        val unsupported = PushUnsupported(prefs) { clock }
        unsupported.remember("A@x.test", "holidays")
        assertTrue(unsupported.skips("a@x.test", "holidays"))
        assertFalse(unsupported.skips("a@x.test", "mine"))
        assertFalse(unsupported.skips("b@x.test", "holidays"))
        // Kept between runs.
        assertTrue(PushUnsupported(prefs) { clock + 1000 }.skips("a@x.test", "holidays"))

        clock += PushUnsupported.RETRY_AFTER_MILLIS
        assertFalse(unsupported.skips("a@x.test", "holidays"))

        unsupported.remember("a@x.test", "holidays")
        unsupported.forget("a@x.test")
        assertFalse(unsupported.skips("a@x.test", "holidays"))
    }

    /** The pauses move the clock; [duringPause] and the sync block stand for what arrives meanwhile. */
    private var duringPause: () -> Unit = {}
    private val pauses = mutableListOf<Long>()
    private fun wakeUps() = PushWakeUps(prefs, { clock }) { pauses += it; clock += it; duringPause() }

    @Test
    fun aBurstBecomesTwoSyncs() = runBlocking {
        val wake = wakeUps()
        var syncs = 0
        // The first wake-up syncs at once; five more arrive while it does.
        wake.note("a@x.test")
        wake.run("a@x.test") { syncs++; repeat(5) { wake.note("a@x.test") }; true }
        assertEquals(emptyList<Long>(), pauses)
        // The six runs queued behind: one syncs (after the spacing, taking in one more arrival), the rest find nothing.
        duringPause = { wake.note("a@x.test") }
        repeat(6) { wake.run("a@x.test") { syncs++; true } }
        assertEquals(2, syncs)
        assertEquals(listOf(PushWakeUps.SPACING_MILLIS), pauses)
    }

    @Test
    fun aWakeUpDuringASyncGetsAnotherSync() = runBlocking {
        val wake = wakeUps()
        var syncs = 0
        wake.note("a@x.test")
        wake.run("a@x.test") { syncs++; wake.note("a@x.test"); true }
        wake.run("a@x.test") { syncs++; true }
        wake.run("a@x.test") { syncs++; true }
        assertEquals(2, syncs)
    }

    @Test
    fun aFailedSyncStaysPendingAndAccountsAreApart() = runBlocking {
        val wake = wakeUps()
        var syncs = 0
        wake.note("a@x.test")
        assertFalse(wake.run("a@x.test") { syncs++; false })
        assertTrue(wake.run("b@x.test") { syncs++; true })
        assertEquals(1, syncs)
        assertTrue(wake.run("a@x.test") { syncs++; true })
        assertEquals(2, syncs)
    }

    @Test
    fun aClockSetBackNeverMakesTheWaitLonger() = runBlocking {
        val wake = wakeUps()
        wake.note("a@x.test")
        wake.run("a@x.test") { true }
        clock -= 3_600_000
        wake.note("a@x.test")
        wake.run("a@x.test") { true }
        assertEquals(listOf(PushWakeUps.SPACING_MILLIS), pauses)
    }
}
