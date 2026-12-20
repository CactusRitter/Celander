package com.celander.app.core.googletasks

import com.celander.app.core.model.TaskPlace
import com.celander.app.core.recurrence.Frequency
import com.celander.app.core.recurrence.RRule
import com.celander.app.core.recurrence.WeekdayNum
import java.math.BigDecimal
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.format.DateTimeFormatter

/**
 * What Google Tasks cannot store about a task that repeats or reminds at a place, kept as the last line of
 * its note so that it reaches every device: `[Celander: cada semana, lun y jue · 18:30 · aviso 10 min]` or
 * `[Celander: al llegar a Spar Hauptplatz · 47.0707,15.4382 · 150 m]`.
 *
 * The stored note (database and Google) has the line; [com.celander.app.core.model.Task] has the note
 * without it and the parts as fields. The line is Spanish on every device, whatever its language, or the
 * devices would not understand each other: these words are a format, not text of the app. A line that
 * cannot be read stays in the note as it is.
 */
data class TaskLine(
    val rrule: String? = null,
    val time: LocalTime? = null,
    val reminders: List<Int> = emptyList(),
    val place: TaskPlace? = null,
) {

    private fun format(): String = listOfNotNull(
        rrule?.let(::ruleText),
        time?.format(TIME),
        reminders.takeIf { it.isNotEmpty() }?.joinToString(", ", prefix = "aviso ", postfix = " min"),
        place?.let { (if (it.leave) LEAVE else ARRIVE) + it.name },
        // The radius is only for who reads the note: it is the same for every place.
        place?.let { "${plain(it.latitude)},${plain(it.longitude)}$SEPARATOR$RADIUS" },
    ).joinToString(SEPARATOR, prefix = "[Celander: ", postfix = "]")

    companion object {
        /** The most a line and the blank line before it take of the note. */
        const val MAX_LENGTH = 300
        private const val SEPARATOR = " · "
        private const val RAW = "regla "
        private const val ARRIVE = "al llegar a "
        private const val LEAVE = "al salir de "
        private const val RADIUS = "150 m"
        private val POSITION = Regex("""^(-?\d{1,2}(?:\.\d+)?),(-?\d{1,3}(?:\.\d+)?)$""")
        private val TIME: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")
        private val LINE = Regex("""^\[Celander: (.+)]$""")
        private val EVERY = Regex("""^cada (?:(\d+) )?(\p{L}+)$""")
        private val ORDINAL = Regex("""^el (último|[1-5]\.º) (\p{L}+)$""")
        private val COUNT = Regex("""^(\d+) ve(?:z|ces)$""")
        private val REMINDERS = Regex("""^aviso (-?\d+(?:, -?\d+)*) min$""")
        private const val LAST_DAY = "el último día"
        private val UNITS = mapOf(
            Frequency.DAILY to ("día" to "días"),
            Frequency.WEEKLY to ("semana" to "semanas"),
            Frequency.MONTHLY to ("mes" to "meses"),
            Frequency.YEARLY to ("año" to "años"),
        )
        private val DAYS = DayOfWeek.entries.zip(listOf("lun", "mar", "mié", "jue", "vie", "sáb", "dom")).toMap()

        private fun plain(degrees: Double): String = BigDecimal.valueOf(degrees).toPlainString()

        /** The note as stored: [note] with [line] at its end. */
        fun join(note: String, line: TaskLine?): String = when {
            line == null -> note
            note.isBlank() -> line.format()
            else -> note.trimEnd() + "\n\n" + line.format()
        }

        /** The note without its line, and the line; the whole text and null when there is none. */
        fun split(stored: String): Pair<String, TaskLine?> {
            val text = stored.trimEnd()
            val line = LINE.find(text.substringAfterLast('\n').trim())?.let { parse(it.groupValues[1]) } ?: return stored to null
            return (if ('\n' in text) text.substringBeforeLast('\n').trimEnd() else "") to line
        }

        private fun parse(content: String): TaskLine? {
            val parts = content.split(SEPARATOR).map { it.trim() }
            var line = TaskLine()
            parts.forEachIndexed { index, part ->
                val reminders = REMINDERS.find(part)
                line = when {
                    reminders != null -> line.copy(reminders = reminders.groupValues[1].split(", ").map { it.toIntOrNull() ?: return null })
                    part.startsWith(ARRIVE) || part.startsWith(LEAVE) -> line.copy(place = readPlace(part, parts.getOrNull(index + 1)) ?: return null)
                    // Read together with the name before it.
                    line.place != null && (POSITION.matches(part) || part == RADIUS) -> line
                    index == 0 -> line.copy(rrule = readRule(part) ?: return null)
                    else -> line.copy(time = runCatching { LocalTime.parse(part, TIME) }.getOrNull() ?: return null)
                }
            }
            return line.takeIf { it.rrule != null || it.place != null }
        }

        private fun readPlace(words: String, position: String?): TaskPlace? {
            val leave = words.startsWith(LEAVE)
            val (latitude, longitude) = POSITION.find(position ?: return null)?.destructured ?: return null
            if (latitude.toDouble() !in -90.0..90.0 || longitude.toDouble() !in -180.0..180.0) return null
            return TaskPlace.of(words.removePrefix(if (leave) LEAVE else ARRIVE), latitude.toDouble(), longitude.toDouble(), leave)
        }

        /** Rules the words cannot say exactly (from imports) are written as they are. */
        private fun ruleText(rrule: String): String {
            val words = RRule.parse(rrule)?.let(::words)
            return if (words != null && readRule(words) == RRule.parse(rrule)?.format()) words else RAW + rrule
        }

        private fun words(rule: RRule): String? {
            val (one, many) = UNITS[rule.freq] ?: return null
            val detail = when {
                rule.byMonthDay == listOf(-1) -> LAST_DAY
                rule.byDay.isEmpty() -> null
                rule.freq == Frequency.WEEKLY -> rule.byDay.map { DAYS.getValue(it.day) }
                    .let { if (it.size == 1) it.single() else it.dropLast(1).joinToString(" ") + " y " + it.last() }
                else -> rule.byDay.singleOrNull()?.let { "el ${if (it.ordinal == -1) "último" else "${it.ordinal}.º"} ${DAYS.getValue(it.day)}" }
            }
            val end = when {
                rule.until != null -> runCatching { LocalDate.parse(rule.until, DateTimeFormatter.BASIC_ISO_DATE) }.getOrNull()?.let { "hasta $it" } ?: return null
                rule.count != null -> if (rule.count == 1) "1 vez" else "${rule.count} veces"
                else -> null
            }
            return listOfNotNull(if (rule.interval == 1) "cada $one" else "cada ${rule.interval} $many", detail, end).joinToString(", ")
        }

        private fun readRule(text: String): String? {
            if (text.startsWith(RAW)) return text.removePrefix(RAW).takeIf { RRule.parse(it) != null }
            val parts = text.split(", ")
            val every = EVERY.find(parts.first()) ?: return null
            val freq = UNITS.entries.firstOrNull { every.groupValues[2] in it.value.toList() }?.key ?: return null
            val interval = every.groupValues[1].ifEmpty { "1" }.toIntOrNull()?.takeIf { it in 1..RRule.MAX_INTERVAL } ?: return null
            var rule = RRule(freq, interval)
            for (part in parts.drop(1)) {
                val count = COUNT.find(part)
                val ordinal = ORDINAL.find(part)
                rule = when {
                    part == LAST_DAY -> rule.copy(byMonthDay = listOf(-1))
                    part.startsWith("hasta ") -> {
                        val day = runCatching { LocalDate.parse(part.removePrefix("hasta ")) }.getOrNull() ?: return null
                        rule.copy(until = day.format(DateTimeFormatter.BASIC_ISO_DATE))
                    }
                    count != null -> rule.copy(count = count.groupValues[1].toIntOrNull()?.takeIf { it in 1..RRule.MAX_COUNT } ?: return null)
                    ordinal != null -> {
                        val n = if (ordinal.groupValues[1] == "último") -1 else ordinal.groupValues[1].take(1).toInt()
                        rule.copy(byDay = listOf(WeekdayNum(n, day(ordinal.groupValues[2]) ?: return null)))
                    }
                    else -> rule.copy(byDay = part.replace(" y ", " ").split(' ').map { WeekdayNum(0, day(it) ?: return null) })
                }
            }
            return rule.format()
        }

        private fun day(text: String): DayOfWeek? = DAYS.entries.firstOrNull { it.value == text }?.key
    }
}
