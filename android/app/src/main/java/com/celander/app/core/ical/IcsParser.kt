package com.celander.app.core.ical

import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset
import java.util.UUID

data class ICalEvent(
    val uid: String,
    val summary: String = "",
    val description: String = "",
    val location: String = "",
    val start: Long,
    val end: Long,
    val allDay: Boolean,
    val timeZone: String,
    val rrule: String? = null,
    val exdates: List<Long> = emptyList(),
    val recurrenceId: Long? = null,
    /**
     * How [recurrenceId] is written: like the series' DTSTART (RFC 5545 §3.8.4.4), which may differ
     * from this instance's own start, e.g. an occurrence of a timed series made all-day. Null means
     * like this instance's [allDay] and [timeZone].
     */
    val recurrenceAllDay: Boolean? = null,
    val recurrenceTimeZone: String? = null,
    val cancelled: Boolean = false,
    /** Minutes before the start, one per VALARM relative to it; negative ones lie after it. */
    val reminders: List<Int> = emptyList(),
    val sequence: Int = 0,
    val extra: String? = null,
    /** The UID an event came in with, where an account gives it one of its own; it travels as a property of the server's event. */
    val origin: InviteOrigin? = null,
)

/** The UID and SEQUENCE of the invitation or .ics an event was taken over from. */
data class InviteOrigin(val uid: String, val sequence: Int)

/**
 * A to-do (VTODO). Its time is a wall-clock date and time of the person, not an instant in a zone: [due] is null for a task without date,
 * [dueTime] null for one that is due on a day only.
 */
data class ICalTodo(
    val uid: String,
    val summary: String = "",
    val description: String = "",
    val due: java.time.LocalDate? = null,
    val dueTime: java.time.LocalTime? = null,
    val completed: Boolean = false,
    /** When it was completed (ms), if the file says. */
    val completedAt: Long? = null,
    /** Minutes before the due moment, one per relative VALARM. */
    val reminders: List<Int> = emptyList(),
    /** The calendar it belonged to when it was exported by Celander (`X-CELANDER-CALENDAR`). */
    val calendar: String? = null,
    /** The color of that calendar (`X-CELANDER-CALENDAR-COLOR`). */
    val calendarColor: String? = null,
)

data class ICalCalendar(
    val name: String?,
    val events: List<ICalEvent>,
    val todos: List<ICalTodo> = emptyList(),
    /** The iTIP METHOD of the file in capitals (REQUEST, CANCEL, REPLY…), null for a plain calendar. */
    val method: String? = null,
)

object IcsParser {
    /** Properties mapped to [ICalEvent] fields; everything else is preserved in [ICalEvent.extra]. */
    private val MANAGED = setOf(
        "UID", "DTSTART", "DTEND", "DURATION", "SUMMARY", "DESCRIPTION", "LOCATION", "RRULE",
        "EXDATE", "RECURRENCE-ID", "DTSTAMP", "LAST-MODIFIED", "SEQUENCE", "STATUS", "CREATED",
    )
    private const val DAY = 86_400_000L

    fun parse(text: String): List<ICalEvent> = parseCalendar(text).events

    fun parseCalendar(text: String): ICalCalendar {
        val lines = ContentLine.unfold(text)
        val events = mutableListOf<ICalEvent>()
        val todos = mutableListOf<ICalTodo>()
        var name: String? = null
        var method: String? = null
        var current: MutableList<String>? = null
        var kind = "VEVENT"
        var depth = 0
        for (line in lines) {
            val upper = line.trim().uppercase()
            val event = current
            if (event == null) {
                when {
                    upper == "BEGIN:VEVENT" || upper == "BEGIN:VTODO" -> {
                        current = mutableListOf()
                        kind = upper.removePrefix("BEGIN:")
                        depth = 0
                    }
                    upper.startsWith("METHOD") && method == null ->
                        method = ContentLine.parse(line)?.takeIf { it.name == "METHOD" }?.value?.trim()?.uppercase()
                    upper.startsWith("X-WR-CALNAME") && name == null ->
                        name = ContentLine.parse(line)?.value?.let(ContentLine::unescapeText)
                }
                continue
            }
            when {
                upper == "END:$kind" && depth == 0 -> {
                    // One broken component (an absurd duration, say) is left out; the rest of the file still counts.
                    if (kind == "VTODO") runCatching { parseTodo(event) }.getOrNull()?.let(todos::add)
                    else runCatching { parseEvent(event) }.getOrNull()?.let(events::add)
                    current = null
                }
                upper.startsWith("BEGIN:") -> {
                    depth++
                    event += line
                }
                upper.startsWith("END:") -> {
                    depth--
                    event += line
                }
                else -> event += line
            }
        }
        return ICalCalendar(name, events, todos, method)
    }

    /** A VTODO: its due moment (or start) as the wall-clock date and time of the person, its state and its relative reminders. */
    private fun parseTodo(lines: List<String>): ICalTodo? {
        val props = lines.mapNotNull(ContentLine::parse)
        fun first(name: String) = props.firstOrNull { it.name == name }
        fun text(name: String) = first(name)?.value?.let(ContentLine::unescapeText).orEmpty()
        val summary = text("SUMMARY")
        val moment = (first("DUE") ?: first("DTSTART"))?.let(ICalDates::parse)
        val local = moment?.takeIf { !it.allDay }?.let { Instant.ofEpochMilli(it.millis).atZone(ZoneId.systemDefault()) }
        val uid = first("UID")?.value?.trim()?.takeIf { it.isNotEmpty() }
            ?: UUID.nameUUIDFromBytes("$summary|${moment?.millis}".toByteArray()).toString()
        val status = first("STATUS")?.value?.trim()
        val completedAt = first("COMPLETED")?.let(ICalDates::parse)?.millis
        val done = status.equals("COMPLETED", ignoreCase = true) || completedAt != null ||
            first("PERCENT-COMPLETE")?.value?.trim()?.toIntOrNull() == 100
        if (summary.isBlank() && moment == null) return null
        // Nested components: relative alarms, in minutes before the due moment.
        val reminders = mutableListOf<Int>()
        var inAlarm = false
        for (line in lines) {
            val upper = line.trim().uppercase()
            when {
                upper == "BEGIN:VALARM" -> inAlarm = true
                upper == "END:VALARM" -> inAlarm = false
                inAlarm && upper.startsWith("TRIGGER") -> {
                    val trigger = ContentLine.parse(line) ?: continue
                    if (trigger.param("VALUE").equals("DATE-TIME", ignoreCase = true)) continue
                    ICalDates.parseDuration(trigger.value)?.let { reminders += (-it.toMinutes()).toInt() }
                }
            }
        }
        return ICalTodo(
            uid = uid,
            summary = summary,
            description = text("DESCRIPTION"),
            due = moment?.let { if (it.allDay) Instant.ofEpochMilli(it.millis).atZone(ZoneOffset.UTC).toLocalDate() else local!!.toLocalDate() },
            dueTime = local?.toLocalTime(),
            completed = done,
            completedAt = completedAt,
            reminders = reminders.distinct(),
            calendar = first("X-CELANDER-CALENDAR")?.value?.let(ContentLine::unescapeText),
            calendarColor = first("X-CELANDER-CALENDAR-COLOR")?.value?.trim(),
        )
    }

    private fun parseEvent(lines: List<String>): ICalEvent? {
        val props = mutableListOf<Pair<ContentLine, String>>()
        val components = mutableListOf<List<String>>()
        var i = 0
        while (i < lines.size) {
            if (lines[i].trim().uppercase().startsWith("BEGIN:")) {
                val block = mutableListOf<String>()
                var depth = 0
                while (i < lines.size) {
                    val upper = lines[i].trim().uppercase()
                    if (upper.startsWith("BEGIN:")) depth++
                    if (upper.startsWith("END:")) depth--
                    block += lines[i]
                    i++
                    if (depth == 0) break
                }
                components += block
                continue
            }
            ContentLine.parse(lines[i])?.let { props += it to lines[i] }
            i++
        }

        fun first(name: String) = props.firstOrNull { it.first.name == name }?.first
        fun text(name: String) = first(name)?.value?.let(ContentLine::unescapeText).orEmpty()

        val dtStart = first("DTSTART")?.let(ICalDates::parse) ?: return null
        var end = first("DTEND")?.let(ICalDates::parse)?.millis
            ?: first("DURATION")?.value?.let { ICalDates.plusDuration(dtStart, it) }
            ?: (if (dtStart.allDay) dtStart.millis + DAY else dtStart.millis)
        if (end < dtStart.millis || (dtStart.allDay && end == dtStart.millis)) {
            end = dtStart.millis + if (dtStart.allDay) DAY else 0
        }

        val summary = text("SUMMARY")
        val uid = first("UID")?.value?.trim()?.takeIf { it.isNotEmpty() }
            ?: UUID.nameUUIDFromBytes("$summary|${dtStart.millis}".toByteArray()).toString()

        val exdates = props.filter { it.first.name == "EXDATE" }
            .flatMap { ICalDates.parseList(it.first) }
            .map { it.millis }

        val recurrenceId = first("RECURRENCE-ID")?.let(ICalDates::parse)
        val alarms = components.mapNotNull { block -> reminderOf(block)?.let { it to block } }
        val alarmBlocks = alarms.map { it.second }
        val extraLines = props.filter { it.first.name !in MANAGED }.map { it.second } +
            components.filter { block -> alarmBlocks.none { it === block } }.flatten()

        return ICalEvent(
            uid = uid,
            summary = summary,
            description = text("DESCRIPTION"),
            location = text("LOCATION"),
            start = dtStart.millis,
            end = end,
            allDay = dtStart.allDay,
            timeZone = dtStart.zone.id,
            rrule = first("RRULE")?.value?.trim()?.takeIf { it.isNotEmpty() },
            exdates = exdates,
            recurrenceId = recurrenceId?.millis,
            recurrenceAllDay = recurrenceId?.allDay,
            recurrenceTimeZone = recurrenceId?.zone?.id,
            cancelled = first("STATUS")?.value.equals("CANCELLED", ignoreCase = true),
            reminders = alarms.map { it.first }.distinct(),
            sequence = first("SEQUENCE")?.value?.trim()?.toIntOrNull() ?: 0,
            extra = extraLines.takeIf { it.isNotEmpty() }?.joinToString("\n"),
        )
    }

    /**
     * A VALARM with a trigger relative to the start, as minutes before the event; null for any other component. A trigger after
     * the start gives negative minutes: on an all-day event, `PT540M` is 9:00 on the day.
     */
    private fun reminderOf(block: List<String>): Int? {
        if (!block.first().trim().equals("BEGIN:VALARM", ignoreCase = true)) return null
        val trigger = block.mapNotNull(ContentLine::parse).firstOrNull { it.name == "TRIGGER" } ?: return null
        if (trigger.param("VALUE").equals("DATE-TIME", ignoreCase = true)) return null
        if (trigger.param("RELATED").equals("END", ignoreCase = true)) return null
        val duration: Duration = ICalDates.parseDuration(trigger.value) ?: return null
        return (-duration.toMinutes()).toInt()
    }
}
