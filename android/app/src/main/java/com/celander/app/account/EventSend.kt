package com.celander.app.account

import com.celander.app.account.google.CalendarApiException
import com.celander.app.account.ics.IcsFeedException
import com.celander.app.account.microsoft.UnsupportedRecurrenceException
import com.celander.app.core.database.EventEntity
import com.celander.app.core.database.EventExceptionEntity
import com.celander.app.core.database.EventLinkEntity
import com.celander.app.core.model.SyncState
import java.security.MessageDigest

/** Decisions about sending one event, apart from the database and the network. */
object EventSend {
    /** A deletion leaves the device only after this: longer than the 8 s "Undo" stays, so an undone one is never sent. */
    const val UNDO_GRACE = 10_000L

    /** A change the server refused for good is tried once more after this, in case the reason went away at the server. */
    const val REFUSED_PAUSE = 24 * 60 * 60 * 1000L

    /** How long a deletion still has to wait for its "Undo" at [now]; 0 when it may go. A clock that was set back holds nothing up. */
    fun undoLeft(link: EventLinkEntity, now: Long): Long {
        val since = now - (link.deletedAt ?: return 0)
        return if (since in 0 until UNDO_GRACE) UNDO_GRACE - since else 0
    }

    /** Whether the server refused the change not long ago: it waits for the next change made here, the user or [REFUSED_PAUSE]. */
    fun isParked(link: EventLinkEntity, now: Long): Boolean = link.refusedAt != null && now - link.refusedAt in 0 until REFUSED_PAUSE

    /**
     * Where an event stands once the server took [sent] with [sentExceptions]. Sending takes a while (seconds on a bad
     * connection), and the event may have been edited or deleted in the meantime: then it has to be sent again, not marked as agreed.
     */
    fun stateAfter(
        sent: EventEntity,
        sentExceptions: List<EventExceptionEntity>,
        current: EventEntity?,
        currentExceptions: List<EventExceptionEntity>,
    ): SyncState = when {
        current == null -> SyncState.DELETED
        // The UID comes from the server and a save without changes only moves the time.
        current.copy(uid = sent.uid, updatedAt = sent.updatedAt) != sent -> SyncState.DIRTY
        currentExceptions.withoutIds() != sentExceptions.withoutIds() -> SyncState.DIRTY
        else -> SyncState.CLEAN
    }

    /** Saving a series writes its exceptions anew, with other row ids. */
    private fun List<EventExceptionEntity>.withoutIds() = map { it.copy(id = 0) }.toSet()
}

/**
 * The key a new event is sent with. It is always the same for the same event, so when the answer is lost (no connection, the
 * app was closed) the next try does not make a second event: Google takes it as the event's id and refuses to use it twice,
 * Microsoft gives it back with the event (`transactionId`).
 */
object EventKeys {
    private const val PREFIX = "ce"
    private val KEY = Regex("$PREFIX[0-9a-f]{40}")

    /** The key of [event]; [replaces] is the id it had at the server when it has to be created there again. */
    fun of(event: EventEntity, replaces: String? = null): String {
        val text = listOf(event.id, event.uid, event.createdAt, event.calendarId, replaces.orEmpty()).joinToString("|")
        // Hexadecimal digits are within what Google allows in an id (0-9 and a-v).
        return PREFIX + MessageDigest.getInstance("SHA-256").digest(text.toByteArray()).joinToString("") { "%02x".format(it) }.take(40)
    }

    /** Whether [remoteId] is still the key and not an id the server gave. */
    fun isKey(remoteId: String?): Boolean = remoteId != null && KEY.matches(remoteId)
}

/** What a failed exchange with a server means for the next try. */
object SyncFailure {
    /**
     * Whether trying again would end the same way: the server understood and said no. Everything else passes (no connection,
     * too many requests, a problem at the server) or is not known to last.
     */
    fun isFinal(e: Throwable): Boolean = when (e) {
        is GoneException, is UnsupportedRecurrenceException -> true
        is CalendarApiException -> when (e.code) {
            // Google also says 403 when there were too many requests.
            403 -> e.reason?.endsWith("Exceeded", ignoreCase = true) != true
            408, 409, 412, 425, 429 -> false
            else -> e.code in 400..499
        }
        is IcsFeedException -> e.code == 0 || e.code in 400..499 && e.code != 408 && e.code != 429
        else -> false
    }
}
