package com.celander.app.account

import com.celander.app.core.ical.InviteOrigin

/** What the app remembers about the invitations its events came from, for the account sync. */
interface InviteOrigins {
    /** Where the event [eventId] (created at [createdAt]) came from, if it came from outside. */
    fun of(eventId: Long, createdAt: Long): InviteOrigin?

    /** The server says that the event [eventId] came from [origin] (taken over on another device, or before a reinstall). */
    suspend fun learned(origin: InviteOrigin, eventId: Long, createdAt: Long)

    object None : InviteOrigins {
        override fun of(eventId: Long, createdAt: Long): InviteOrigin? = null

        override suspend fun learned(origin: InviteOrigin, eventId: Long, createdAt: Long) = Unit
    }
}
