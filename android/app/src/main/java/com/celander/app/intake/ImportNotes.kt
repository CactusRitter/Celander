package com.celander.app.intake

import android.content.Context
import com.celander.app.account.InviteOrigins
import com.celander.app.core.database.EventDao
import com.celander.app.core.ical.InviteOrigin
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Which event an imported UID became, and with which SEQUENCE: accounts give an event their own UID at
 * the first sync, and the events table has no sequence. It is kept here; for other devices the account
 * sync sends it along with the event and notes it again when the event comes back.
 */
@Singleton
class ImportNotes @Inject constructor(
    @ApplicationContext context: Context,
    private val events: EventDao,
) : InviteOrigins {
    /** The creation time guards against the id naming another event after a restore. */
    data class Note(val eventId: Long, val createdAt: Long, val sequence: Int)

    /** UID to "id:createdAt:sequence". */
    private val prefs = context.getSharedPreferences("ics_imports", Context.MODE_PRIVATE)

    fun get(uid: String): Note? = parse(prefs.getString(uid, null))

    fun put(uid: String, eventId: Long, createdAt: Long, sequence: Int) {
        prefs.edit().putString(uid, "$eventId:$createdAt:$sequence").apply()
    }

    override fun of(eventId: Long, createdAt: Long): InviteOrigin? =
        prefs.all.mapNotNull { (uid, value) ->
            parse(value as? String)?.takeIf { it.eventId == eventId && it.createdAt == createdAt }?.let { InviteOrigin(uid, it.sequence) }
        }.maxByOrNull { it.sequence }

    override suspend fun learned(origin: InviteOrigin, eventId: Long, createdAt: Long) {
        val known = get(origin.uid)
        val same = known != null && known.eventId == eventId && known.createdAt == createdAt
        // The same invitation in a second calendar: the first one stays, as long as it is there.
        if (known != null && !same && events.getById(known.eventId)?.createdAt == known.createdAt) return
        put(origin.uid, eventId, createdAt, if (known != null && same) maxOf(known.sequence, origin.sequence) else origin.sequence)
    }

    private fun parse(value: String?): Note? =
        value?.split(':')?.mapNotNull { it.toLongOrNull() }?.takeIf { it.size == 3 }?.let { Note(it[0], it[1], it[2].toInt()) }
}
