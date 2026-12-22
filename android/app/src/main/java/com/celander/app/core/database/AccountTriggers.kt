package com.celander.app.core.database

import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * Marks local changes to the events of synced calendars as waiting to be sent, whoever makes them (the editor, a
 * series split, undo): triggers on `events` and `event_exceptions` keep `event_links` up to date, so no write
 * path can forget it. They only act for calendars that have a row in `remote_calendars`.
 *
 * The sync itself writes to the same tables; it puts the links back right after (see AccountSync).
 * Created every time the database opens: `IF NOT EXISTS` makes that harmless, and no migration is needed.
 */
object AccountTriggers {
    /** The triggers of database version 6 and before. A trigger that is there already is not replaced by a new text, so they go by name. */
    private val OLD = listOf(
        "account_event_insert", "account_event_update", "account_event_delete",
        "account_exception_insert", "account_exception_update", "account_exception_delete",
    )

    /** A change made here waits to be sent; one the server had refused gets a new chance. */
    private fun changed(eventId: String) =
        "UPDATE event_links SET syncState = CASE syncState WHEN 'CLEAN' THEN 'DIRTY' ELSE syncState END, refusedAt = NULL " +
            "WHERE eventId = $eventId AND (syncState = 'CLEAN' OR refusedAt IS NOT NULL);"

    private val STATEMENTS = listOf(
        // A new event in a synced calendar waits to be created at the server; one that comes back (undo of a deletion) is
        // changed again, or new again if the server never answered for it (no etag). Not "INSERT OR IGNORE": an undo is an "INSERT OR
        // REPLACE", which SQLite applies to what its triggers insert as well, so the link to the server's event would be lost.
        """
        CREATE TRIGGER IF NOT EXISTS account_event_insert_7 AFTER INSERT ON events
        WHEN EXISTS (SELECT 1 FROM remote_calendars WHERE calendarId = NEW.calendarId)
        BEGIN
            INSERT INTO event_links (eventId, calendarId, remoteId, etag, remoteUpdated, syncState)
                SELECT NEW.id, NEW.calendarId, NULL, NULL, 0, 'NEW' WHERE NOT EXISTS (SELECT 1 FROM event_links WHERE eventId = NEW.id);
            UPDATE event_links SET syncState = CASE WHEN etag IS NULL THEN 'NEW' ELSE 'DIRTY' END, deletedAt = NULL, refusedAt = NULL
                WHERE eventId = NEW.id AND syncState = 'DELETED';
        END
        """,
        """
        CREATE TRIGGER IF NOT EXISTS account_event_update_7 AFTER UPDATE ON events
        BEGIN
            ${changed("NEW.id")}
        END
        """,
        // A deleted event that exists at the server (or may: it was being sent) leaves a tombstone; one that was never sent just disappears.
        """
        CREATE TRIGGER IF NOT EXISTS account_event_delete_7 AFTER DELETE ON events
        BEGIN
            UPDATE event_links SET syncState = 'DELETED', deletedAt = CAST(strftime('%s', 'now') AS INTEGER) * 1000, refusedAt = NULL
                WHERE eventId = OLD.id AND remoteId IS NOT NULL;
            DELETE FROM event_links WHERE eventId = OLD.id AND remoteId IS NULL;
        END
        """,
        // A changed, cancelled or restored occurrence changes the series.
        """
        CREATE TRIGGER IF NOT EXISTS account_exception_insert_7 AFTER INSERT ON event_exceptions
        BEGIN
            ${changed("NEW.eventId")}
        END
        """,
        """
        CREATE TRIGGER IF NOT EXISTS account_exception_update_7 AFTER UPDATE ON event_exceptions
        BEGIN
            ${changed("NEW.eventId")}
        END
        """,
        """
        CREATE TRIGGER IF NOT EXISTS account_exception_delete_7 AFTER DELETE ON event_exceptions
        BEGIN
            ${changed("OLD.eventId")}
        END
        """,
    )

    /** For the database builder: installs the triggers whenever the database opens. */
    val callback = object : androidx.room.RoomDatabase.Callback() {
        override fun onOpen(db: SupportSQLiteDatabase) = install(db)
    }

    fun install(db: SupportSQLiteDatabase) {
        OLD.forEach { db.execSQL("DROP TRIGGER IF EXISTS $it") }
        STATEMENTS.forEach { db.execSQL(it.trimIndent()) }
    }
}
