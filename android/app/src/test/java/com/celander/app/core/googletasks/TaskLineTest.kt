package com.celander.app.core.googletasks

import com.celander.app.core.model.TaskPlace
import java.time.LocalTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TaskLineTest {
    private fun check(rrule: String, text: String) {
        val stored = TaskLine.join("", TaskLine(rrule))
        assertEquals("[Celander: $text]", stored)
        assertEquals("" to TaskLine(rrule), TaskLine.split(stored))
    }

    @Test
    fun everyRuleOfTheEditorIsWrittenInWordsAndReadBack() {
        check("FREQ=DAILY", "cada día")
        check("FREQ=DAILY;INTERVAL=3", "cada 3 días")
        check("FREQ=WEEKLY", "cada semana")
        check("FREQ=WEEKLY;BYDAY=SA", "cada semana, sáb")
        check("FREQ=WEEKLY;INTERVAL=2;BYDAY=MO,WE,TH", "cada 2 semanas, lun mié y jue")
        check("FREQ=MONTHLY", "cada mes")
        check("FREQ=MONTHLY;BYMONTHDAY=-1", "cada mes, el último día")
        check("FREQ=MONTHLY;BYDAY=2TU", "cada mes, el 2.º mar")
        check("FREQ=MONTHLY;INTERVAL=2;BYDAY=-1FR", "cada 2 meses, el último vie")
        check("FREQ=YEARLY;UNTIL=20301231", "cada año, hasta 2030-12-31")
        check("FREQ=DAILY;COUNT=1", "cada día, 1 vez")
        check("FREQ=WEEKLY;COUNT=10;BYDAY=MO,TH", "cada semana, lun y jue, 10 veces")
    }

    @Test
    fun rulesWithoutWordsAreKeptAsTheyAre() {
        for (rule in listOf("FREQ=WEEKLY;INTERVAL=2;WKST=SU", "FREQ=YEARLY;BYMONTH=3;BYDAY=1MO", "FREQ=DAILY;UNTIL=20301231T225959Z", "FREQ=MONTHLY;BYMONTHDAY=1,15")) {
            check(rule, "regla $rule")
        }
    }

    @Test
    fun theNoteTimeAndRemindersSurvive() {
        val line = TaskLine("FREQ=WEEKLY;BYDAY=MO,TH", LocalTime.of(18, 30), listOf(0, 10))
        val stored = TaskLine.join("Las del balcón también.\n", line)
        assertEquals("Las del balcón también.\n\n[Celander: cada semana, lun y jue · 18:30 · aviso 0, 10 min]", stored)
        assertEquals("Las del balcón también." to line, TaskLine.split(stored))
        assertEquals("Las del balcón también." to line, TaskLine.split(stored.replace("\n\n", "\r\n") + "\n"))
        assertTrue(stored.length < TaskLine.MAX_LENGTH)
    }

    @Test
    fun aPlaceIsWrittenAndReadBack() {
        val spar = TaskPlace.of("Spar Hauptplatz", 47.07070001, 15.43819, leave = false)
        val stored = TaskLine.join("Integral", TaskLine(place = spar))
        assertEquals("Integral\n\n[Celander: al llegar a Spar Hauptplatz · 47.0707,15.43819 · 150 m]", stored)
        assertEquals("Integral" to TaskLine(place = spar), TaskLine.split(stored))

        for (place in listOf(
            TaskPlace.of("Casa", -33.5, -0.00004, leave = true),
            TaskPlace.of(" Bar «a · b» [x]\n2.º, 18:30 ", 0.0, 179.99999, leave = true),
            TaskPlace.of("cada día", 47.0, 15.0, leave = false),
            TaskPlace.of("x".repeat(500), 47.0, 15.0, leave = false),
            TaskPlace.of(" ", 47.0, 15.0, leave = false),
        )) {
            val line = TaskLine("FREQ=WEEKLY;BYDAY=MO,TH", LocalTime.of(7, 5), listOf(0, 10), place)
            val text = TaskLine.join("n", line)
            assertEquals("n" to line, TaskLine.split(text))
            assertTrue(text.length < TaskLine.MAX_LENGTH)
        }
    }

    @Test
    fun aDamagedLineStaysInTheNote() {
        for (note in listOf("a\n\n[Celander: cada luna]", "[Celander: cada día · 25:00]", "[Celander: cada semana, lunes]", "[Celander: cada día · aviso x min]", "[Celander: ]", "[Celander: al llegar a Spar]", "[Celander: al llegar a Spar · 47.1]", "[Celander: al llegar a Spar · 147.1,15.2 · 150 m]", "[Celander: 18:30]", "[Celander: cada día] y más", "plain", "")) {
            val (text, line) = TaskLine.split(note)
            assertNull(note, line)
            assertEquals(note, text)
        }
    }
}
