package com.celander.app.account.google

import com.celander.app.account.RemoteCalendar
import com.celander.app.account.RemoteEvent
import com.celander.app.core.ical.ContentLine
import com.celander.app.core.ical.ICalDates
import com.celander.app.core.ical.ICalEvent
import com.celander.app.core.ical.InviteOrigin
import com.celander.app.core.model.AccessRole
import java.time.Instant
import java.time.LocalDate
import com.celander.app.account.RemoteWrite
import com.celander.app.core.ical.TimeZones
import java.time.OffsetDateTime
import java.time.format.DateTimeFormatter
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.add
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull

/** Google Calendar's JSON (API v3) as the app's provider types. */
object GoogleCalendarMapper {
    private const val DAY_MS = 86_400_000L
    private const val ORIGIN_UID = "celanderUid"
    private const val ORIGIN_SEQUENCE = "celanderSequence"
    private const val OTHER_REMINDERS = "celanderReminders"

    /** Google refuses an event with a reminder outside of this (four weeks), or with more than [MAX_POPUPS] of them. */
    private val POPUP_MINUTES = 0..40_320
    private const val MAX_POPUPS = 5

    private fun JsonObject.str(key: String): String? = (this[key] as? JsonPrimitive)?.contentOrNull

    private fun JsonObject.obj(key: String): JsonObject? = this[key] as? JsonObject

    fun calendar(json: JsonObject): RemoteCalendar? {
        val id = json.str("id") ?: return null
        return RemoteCalendar(
            remoteId = id,
            // The name the user gave it in Google Calendar wins over the calendar's own title.
            name = json.str("summaryOverride")?.takeIf { it.isNotBlank() } ?: json.str("summary").orEmpty().ifBlank { id },
            color = json.str("backgroundColor"),
            accessRole = role(json.str("accessRole")),
            isPrimary = json.str("primary") == "true",
            selected = json.str("selected") == "true" || json.str("primary") == "true",
            defaultReminders = (json["defaultReminders"] as? JsonArray).orEmpty().mapNotNull { it as? JsonObject }
                .filter { it.str("method") != "email" }.mapNotNull { (it["minutes"] as? JsonPrimitive)?.intOrNull }.distinct().sortedDescending(),
            timeZone = json.str("timeZone"),
        )
    }

    fun role(value: String?): AccessRole = when (value) {
        "owner" -> AccessRole.OWNER
        "writer" -> AccessRole.WRITER
        "freeBusyReader" -> AccessRole.FREE_BUSY
        else -> AccessRole.READER
    }

    /** A moment of an event: milliseconds, whether it is a plain date, and the zone it is written in. */
    private data class When(val millis: Long, val allDay: Boolean, val zone: String)

    private fun moment(json: JsonObject?, calendarZone: String?): When? {
        json ?: return null
        json.str("date")?.let { date ->
            val day = runCatching { LocalDate.parse(date) }.getOrNull() ?: return null
            return When(day.toEpochDay() * DAY_MS, allDay = true, zone = "UTC")
        }
        val text = json.str("dateTime") ?: return null
        val at = runCatching { OffsetDateTime.parse(text) }.getOrNull() ?: return null
        // The zone a recurring event repeats in; without one, the calendar's (else the offset it was sent with).
        val zone = json.str("timeZone") ?: calendarZone ?: at.offset.id.let { if (it == "Z") "UTC" else it }
        return When(at.toInstant().toEpochMilli(), allDay = false, zone = zone)
    }

    private fun instant(text: String): Long? = runCatching { Instant.parse(text).toEpochMilli() }.getOrNull()
        ?: runCatching { OffsetDateTime.parse(text).toInstant().toEpochMilli() }.getOrNull()

    /**
     * One event of an events list. A deleted event comes with little more than its id and status: its
     * [RemoteEvent.ical] is null. A cancelled occurrence of a series is kept (marked cancelled) so the series
     * learns about it. [calendarZone] is the zone of the calendar, for events that do not name one.
     */
    fun event(json: JsonObject, calendarZone: String?): RemoteEvent? {
        val id = json.str("id") ?: return null
        val etag = json.str("etag")
        val updated = json.str("updated")?.let(::instant) ?: 0L
        val cancelled = json.str("status") == "cancelled"
        val start = moment(json.obj("start"), calendarZone)
        val original = moment(json.obj("originalStartTime"), calendarZone)
        if (start == null && !(cancelled && original != null)) {
            // Nothing to show: a deleted event, or one the server sent without a time.
            return RemoteEvent(id, etag, updated, ical = null)
        }
        // A cancelled occurrence has no start of its own: it takes the one it replaced.
        val from = start ?: original!!
        val to = moment(json.obj("end"), calendarZone)
        val end = when {
            to == null || to.millis < from.millis -> from.millis + if (from.allDay) DAY_MS else 0L
            else -> to.millis
        }
        val lines = (json["recurrence"] as? JsonArray).orEmpty().mapNotNull { (it as? JsonPrimitive)?.contentOrNull }
        val rrule = lines.firstOrNull { it.startsWith("RRULE:", ignoreCase = true) }?.substringAfter(':')?.trim()
        val exdates = lines.filter { it.startsWith("EXDATE", ignoreCase = true) }
            .mapNotNull(ContentLine::parse)
            .flatMap(ICalDates::parseList)
            .map { it.millis }
        val ical = ICalEvent(
            // A series and its changed occurrences share the iCalendar UID.
            uid = json.str("iCalUID")?.takeIf { it.isNotBlank() } ?: json.str("recurringEventId") ?: id,
            summary = json.str("summary").orEmpty(),
            description = json.str("description").orEmpty(),
            location = json.str("location").orEmpty(),
            start = from.millis,
            end = end,
            allDay = from.allDay,
            timeZone = from.zone,
            rrule = rrule,
            exdates = exdates,
            recurrenceId = original?.millis,
            recurrenceAllDay = original?.allDay,
            recurrenceTimeZone = original?.zone,
            cancelled = cancelled,
            origin = if (original == null) origin(json) else null,
        )
        return RemoteEvent(
            id, etag, updated, ical, reminders = reminders(json.obj("reminders"))?.let { (it + otherReminders(json)).distinct().sortedDescending() },
            eventType = json.str("eventType"), birthdayContact = json.obj("birthdayProperties")?.str("contact"),
        )
    }

    /** The private properties that keep the UID of an invitation with the event, which has an iCalUID of Google's. */
    private fun origin(json: JsonObject): InviteOrigin? {
        val own = json.obj("extendedProperties")?.obj("private") ?: return null
        val uid = own.str(ORIGIN_UID)?.takeIf { it.isNotBlank() } ?: return null
        return InviteOrigin(uid, own.str(ORIGIN_SEQUENCE)?.toIntOrNull() ?: 0)
    }

    /** The reminders that Google cannot store as such ("on the day at 9:00" lies after the start of an all-day event), see [toJson]. */
    private fun otherReminders(json: JsonObject): List<Int> =
        json.obj("extendedProperties")?.obj("private")?.str(OTHER_REMINDERS).orEmpty().split(',').mapNotNull { it.trim().toIntOrNull() }

    /** The popup reminders an event carries; null when it uses the calendar's own defaults (which the app does not know). */
    private fun reminders(json: JsonObject?): List<Int>? {
        json ?: return null
        if (json.str("useDefault") == "true") return null
        val overrides = json["overrides"] as? JsonArray ?: return emptyList()
        return overrides.mapNotNull { it as? JsonObject }
            .filter { it.str("method") != "email" }
            .mapNotNull { (it["minutes"] as? JsonPrimitive)?.intOrNull }
            .distinct()
            .sortedDescending()
    }

    // --- Writing: the app's event (as an iCalendar component) as Google's JSON ---

    private fun JsonObjectBuilder.moment(key: String, millis: Long, allDay: Boolean, zone: String) {
        putJsonObject(key) {
            if (allDay) {
                put("date", LocalDate.ofEpochDay(Math.floorDiv(millis, DAY_MS)).toString())
            } else {
                val zoneId = TimeZones.resolve(zone)
                put("dateTime", Instant.ofEpochMilli(millis).atZone(zoneId).toOffsetDateTime().format(DateTimeFormatter.ISO_OFFSET_DATE_TIME))
                put("timeZone", if (TimeZones.isUtc(zoneId)) "UTC" else zoneId.id)
            }
        }
    }

    /**
     * The JSON of [ical] for an insert or a patch. A series carries its RRULE and the EXDATEs of cancelled occurrences;
     * [reminders] are written as popup reminders (none: no reminder at all, not the calendar's defaults); those Google would refuse
     * the whole event for travel in a private property, so that they reach the other devices as well. [update]: the event may
     * have that property from before, and it goes away only by being written empty.
     */
    fun toJson(ical: ICalEvent, reminders: List<Int>, update: Boolean = false): JsonObject = buildJsonObject {
        val popups = reminders.distinct().filter { it in POPUP_MINUTES }.take(MAX_POPUPS)
        val others = reminders.distinct() - popups.toSet()
        // An occurrence is always written as confirmed: this also restores one that was cancelled.
        if (ical.recurrenceId != null) put("status", "confirmed")
        put("summary", ical.summary)
        put("description", ical.description)
        put("location", ical.location)
        moment("start", ical.start, ical.allDay, ical.timeZone)
        moment("end", ical.end, ical.allDay, ical.timeZone)
        if (ical.recurrenceId == null) {
            val lines = buildList {
                ical.rrule?.let { add("RRULE:$it") }
                if (ical.rrule != null) {
                    ical.exdates.forEach { millis ->
                        val (params, value) = ICalDates.format(millis, ical.allDay, ical.timeZone)
                        add("EXDATE$params:$value")
                    }
                }
            }
            putJsonArray("recurrence") { lines.forEach { add(it) } }
        }
        // A patch merges these into what the event has; edits without an origin leave it alone.
        if (ical.recurrenceId == null && (ical.origin != null || others.isNotEmpty() || update)) {
            putJsonObject("extendedProperties") {
                putJsonObject("private") {
                    ical.origin?.let { origin ->
                        put(ORIGIN_UID, origin.uid)
                        put(ORIGIN_SEQUENCE, origin.sequence.toString())
                    }
                    if (others.isNotEmpty() || update) put(OTHER_REMINDERS, others.joinToString(","))
                }
            }
        }
        putJsonObject("reminders") {
            put("useDefault", false)
            putJsonArray("overrides") {
                popups.forEach { minutes ->
                    addJsonObject {
                        put("method", "popup")
                        put("minutes", minutes)
                    }
                }
            }
        }
    }

    /** The id Google gives an occurrence of the series [seriesId]: the series' id and the original start (UTC, or the date for all-day series). */
    fun instanceId(seriesId: String, originalStart: Long, allDay: Boolean): String {
        val suffix = if (allDay) {
            LocalDate.ofEpochDay(Math.floorDiv(originalStart, DAY_MS)).format(DateTimeFormatter.BASIC_ISO_DATE)
        } else {
            Instant.ofEpochMilli(originalStart).atZone(java.time.ZoneOffset.UTC).format(DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss'Z'"))
        }
        return seriesId + "_" + suffix
    }

    /** Whether Google's answer to a change says that the event is a deleted one (it keeps them for a while). */
    fun isDeleted(json: JsonObject): Boolean = json.str("status") == "cancelled"

    /** [body] for an event that has to be there afterwards, also if it was deleted. */
    fun restoring(body: JsonObject): JsonObject = JsonObject(body + ("status" to JsonPrimitive("confirmed")))

    /** [body] for a new event that gets the id [key]. */
    fun withId(body: JsonObject, key: String): JsonObject = JsonObject(body + ("id" to JsonPrimitive(key)))

    /** What Google answered to a write. */
    fun written(json: JsonObject): RemoteWrite? {
        val id = json.str("id") ?: return null
        return RemoteWrite(id, json.str("iCalUID"), json.str("etag"), json.str("updated")?.let(::instant) ?: 0L)
    }

    private fun JsonArray?.orEmpty(): JsonArray = this ?: JsonArray(emptyList())

}
