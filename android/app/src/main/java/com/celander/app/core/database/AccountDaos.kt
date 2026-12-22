package com.celander.app.core.database

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import androidx.room.Upsert
import kotlinx.coroutines.flow.Flow

/** Row of [AccountDao.observeRefused]. */
data class RefusedChange(val accountId: Long, val eventId: Long, val title: String?, val syncState: String)

@Dao
interface AccountDao {
    @Query("SELECT * FROM accounts ORDER BY id")
    fun observeAccounts(): Flow<List<AccountEntity>>

    @Query("SELECT * FROM accounts ORDER BY id")
    suspend fun accounts(): List<AccountEntity>

    @Query("SELECT * FROM accounts WHERE id = :id")
    suspend fun account(id: Long): AccountEntity?

    @Query("SELECT * FROM accounts WHERE type = :type AND identifier = :identifier")
    suspend fun account(type: String, identifier: String): AccountEntity?

    @Insert
    suspend fun insertAccount(account: AccountEntity): Long

    @Update
    suspend fun updateAccount(account: AccountEntity)

    /**
     * Removing an account takes these steps, in one transaction and in this order: [deleteEventLinksOfAccount], [deleteExceptionLinksOfAccount],
     * [deleteCalendarsOfAccount] (their events go with them) and this. Nothing is sent to the server.
     */
    @Query("DELETE FROM accounts WHERE id = :id")
    suspend fun deleteAccount(id: Long)

    @Query("DELETE FROM event_links WHERE calendarId IN (SELECT calendarId FROM remote_calendars WHERE accountId = :accountId)")
    suspend fun deleteEventLinksOfAccount(accountId: Long)

    @Query("DELETE FROM exception_links WHERE eventId IN (SELECT id FROM events WHERE calendarId = :calendarId)")
    suspend fun deleteExceptionLinksOfCalendar(calendarId: Long)

    @Query("DELETE FROM exception_links WHERE eventId IN (SELECT id FROM events WHERE calendarId IN (SELECT calendarId FROM remote_calendars WHERE accountId = :accountId))")
    suspend fun deleteExceptionLinksOfAccount(accountId: Long)

    @Query("DELETE FROM calendars WHERE id IN (SELECT calendarId FROM remote_calendars WHERE accountId = :accountId)")
    suspend fun deleteCalendarsOfAccount(accountId: Long)

    @Query("SELECT * FROM remote_calendars")
    fun observeRemoteCalendars(): Flow<List<RemoteCalendarEntity>>

    @Query("SELECT * FROM remote_calendars WHERE accountId = :accountId")
    suspend fun remoteCalendars(accountId: Long): List<RemoteCalendarEntity>

    @Query("SELECT * FROM remote_calendars WHERE calendarId = :calendarId")
    suspend fun remoteCalendar(calendarId: Long): RemoteCalendarEntity?

    @Upsert
    suspend fun upsertRemoteCalendar(calendar: RemoteCalendarEntity)

    /** The next sync of every calendar of [accountId] starts over from the whole calendar (what is no longer there goes away). */
    @Query("UPDATE remote_calendars SET syncToken = NULL WHERE accountId = :accountId")
    suspend fun forgetSyncTokens(accountId: Long)

    /** Like [forgetSyncTokens], for one calendar. */
    @Query("UPDATE remote_calendars SET syncToken = NULL WHERE calendarId = :calendarId")
    suspend fun forgetSyncToken(calendarId: Long)

    @Query("DELETE FROM remote_calendars WHERE calendarId = :calendarId")
    suspend fun deleteRemoteCalendar(calendarId: Long)

    @Query("SELECT * FROM events WHERE calendarId = :calendarId AND uid = :uid LIMIT 1")
    suspend fun eventByUid(calendarId: Long, uid: String): EventEntity?

    @Query("SELECT * FROM exception_links WHERE eventId = :eventId AND originalStart = :originalStart")
    suspend fun exceptionLink(eventId: Long, originalStart: Long): ExceptionLinkEntity?

    @Query("SELECT * FROM event_links WHERE eventId = :eventId")
    suspend fun eventLink(eventId: Long): EventLinkEntity?

    @Query("SELECT * FROM event_links WHERE calendarId = :calendarId AND remoteId = :remoteId")
    suspend fun eventLinkByRemoteId(calendarId: Long, remoteId: String): EventLinkEntity?

    @Query("SELECT * FROM event_links WHERE calendarId = :calendarId")
    suspend fun eventLinks(calendarId: Long): List<EventLinkEntity>

    /** Events with local changes that have not reached the server (to create, change or delete), refused ones included. */
    @Query("SELECT * FROM event_links WHERE calendarId = :calendarId AND syncState != 'CLEAN'")
    suspend fun pendingEventLinks(calendarId: Long): List<EventLinkEntity>

    /** Changes that wait to be sent; the ones the server refused do not count, sending them again soon would not help. */
    @Query("SELECT COUNT(*) FROM event_links WHERE syncState != 'CLEAN' AND refusedAt IS NULL")
    fun observePendingCount(): Flow<Int>

    /** The changes the servers refused, for the screen; the title is null for an event that was deleted here. */
    @Query(
        """
        SELECT r.accountId AS accountId, l.eventId AS eventId, e.title AS title, l.syncState AS syncState
        FROM event_links l JOIN remote_calendars r ON r.calendarId = l.calendarId LEFT JOIN events e ON e.id = l.eventId
        WHERE l.syncState != 'CLEAN' AND l.refusedAt IS NOT NULL ORDER BY l.eventId
        """,
    )
    fun observeRefused(): Flow<List<RefusedChange>>

    /** Lets everything the server of [accountId] refused be sent once more. */
    @Query("UPDATE event_links SET refusedAt = NULL WHERE calendarId IN (SELECT calendarId FROM remote_calendars WHERE accountId = :accountId)")
    suspend fun clearRefused(accountId: Long)

    /** Only what went wrong is written: the event may have been changed or deleted here meanwhile. */
    @Query("UPDATE event_links SET lastError = :error, refusedAt = :refusedAt WHERE eventId = :eventId")
    suspend fun noteSendError(eventId: Long, error: String?, refusedAt: Long?)

    /** The event is about to be created at the server with [key] (see EventKeys), which is noted first. 0 if it was deleted here meanwhile. */
    @Query("UPDATE event_links SET remoteId = :key, etag = NULL, syncState = 'NEW' WHERE eventId = :eventId AND syncState != 'DELETED'")
    suspend fun noteCreating(eventId: Long, key: String?): Int

    /** What the server has now, right after it answered. The event still counts as changed until all of it was sent. */
    @Query(
        "UPDATE event_links SET calendarId = :calendarId, remoteId = :remoteId, etag = :etag, remoteUpdated = :updated, " +
            "syncState = CASE syncState WHEN 'DELETED' THEN 'DELETED' ELSE 'DIRTY' END WHERE eventId = :eventId",
    )
    suspend fun noteAtServer(eventId: Long, calendarId: Long, remoteId: String, etag: String?, updated: Long)

    /** All of the event was sent; one deleted here meanwhile stays a tombstone. */
    @Query("UPDATE event_links SET syncState = :state, lastError = NULL, refusedAt = NULL WHERE eventId = :eventId AND syncState != 'DELETED'")
    suspend fun finishSend(eventId: Long, state: String)

    /** The UID the server gave an event; nothing else of the row, which may have been edited meanwhile. */
    @Query("UPDATE events SET uid = :uid WHERE id = :eventId")
    suspend fun setUid(eventId: Long, uid: String)

    @Upsert
    suspend fun upsertEventLink(link: EventLinkEntity)

    @Query("DELETE FROM event_links WHERE eventId = :eventId")
    suspend fun deleteEventLink(eventId: Long)

    @Query("SELECT * FROM exception_links WHERE eventId = :eventId")
    suspend fun exceptionLinks(eventId: Long): List<ExceptionLinkEntity>

    @Upsert
    suspend fun upsertExceptionLink(link: ExceptionLinkEntity)

    @Query("DELETE FROM exception_links WHERE eventId = :eventId")
    suspend fun deleteExceptionLinks(eventId: Long)

    @Query("DELETE FROM exception_links WHERE id = :id")
    suspend fun deleteExceptionLink(id: Long)
}
