package com.celander.app.core.database

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import java.io.File
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * Version 1 databases keep every row and gain the Google tables empty. The v1 database is built from
 * the exported schema; opening it with Room runs the auto-migration and checks the v2 identity.
 */
@RunWith(RobolectricTestRunner::class)
class MigrationTest {
    private val name = "migration-test.db"
    private val context: Context = ApplicationProvider.getApplicationContext()

    private fun createVersion(version: Int) {
        val schema = Json.parseToJsonElement(File("schemas/${CelanderDatabase::class.qualifiedName}/$version.json").readText()).jsonObject["database"]!!.jsonObject
        val file = context.getDatabasePath(name).apply { parentFile?.mkdirs(); delete() }
        val db = SQLiteDatabase.openOrCreateDatabase(file, null)
        for (entity in schema["entities"]!!.jsonArray) {
            val e = entity.jsonObject
            val table = e["tableName"]!!.jsonPrimitive.content
            db.execSQL(e["createSql"]!!.jsonPrimitive.content.replace("\${TABLE_NAME}", table))
            e["indices"]?.jsonArray?.forEach { db.execSQL(it.jsonObject["createSql"]!!.jsonPrimitive.content.replace("\${TABLE_NAME}", table)) }
            e["contentSyncTriggers"]?.jsonArray?.forEach { db.execSQL(it.jsonPrimitive.content) }
        }
        schema["views"]?.jsonArray?.forEach { db.execSQL(it.jsonObject["createSql"]!!.jsonPrimitive.content) }
        schema["setupQueries"]!!.jsonArray.forEach { db.execSQL(it.jsonPrimitive.content) }
        db.version = version
        db.close()
    }

    @Test
    fun version1MigratesWithoutLosingData() {
        createVersion(1)
        SQLiteDatabase.openDatabase(context.getDatabasePath(name).path, null, SQLiteDatabase.OPEN_READWRITE).use { db ->
            db.execSQL("INSERT INTO calendars (id, name, colorKey, visible, sortOrder, isSample, createdAt) VALUES (1, 'Personal', 'indigo', 1, 0, 0, 0)")
            db.execSQL(
                "INSERT INTO events (id, uid, calendarId, title, location, description, colorKey, allDay, startUtc, endUtc, startDay, endDay, " +
                    "timeZone, rrule, reminders, isSample, createdAt, updatedAt) VALUES (1, 'u1', 1, 'Dentist', '', '', NULL, 0, 0, 3600000, NULL, NULL, " +
                    "'Europe/Berlin', NULL, '10', 0, 0, 0)",
            )
            db.execSQL(
                "INSERT INTO tasks (id, calendarId, title, note, dueDay, dueMinute, reminders, done, completedAt, isSample, createdAt, updatedAt) " +
                    "VALUES (1, 1, 'Book flights', '', NULL, NULL, '', 0, NULL, 0, 0, 0)",
            )
        }
        val db = Room.databaseBuilder(context, CelanderDatabase::class.java, name).build()
        try {
            runBlocking {
                val calendar = db.calendarDao().getAll().single()
                assertEquals("LOCAL", calendar.source)
                assertEquals("Dentist", db.eventDao().getAll().single().title)
                assertEquals("Book flights", db.taskDao().getAll().single().title)
                assertEquals(1, db.eventDao().search("dent*").size)
                assertEquals(1, db.taskDao().search("flight*").size)
                assertTrue(db.googleTasksDao().lists().isEmpty())
                assertTrue(db.googleTasksDao().pendingDeletes().isEmpty())
                assertEquals(1, db.calendarDao().countLocal())
            }
        } finally {
            db.close()
        }
    }

    @Test
    fun version2CalendarsKeepUsingTheDefaultReminders() {
        createVersion(2)
        SQLiteDatabase.openDatabase(context.getDatabasePath(name).path, null, SQLiteDatabase.OPEN_READWRITE).use { db ->
            db.execSQL("INSERT INTO calendars (id, name, colorKey, visible, sortOrder, isSample, createdAt, source) VALUES (1, 'Personal', 'indigo', 1, 0, 0, 0, 'LOCAL')")
        }
        val db = Room.databaseBuilder(context, CelanderDatabase::class.java, name).build()
        try {
            runBlocking {
                val calendar = db.calendarDao().getAll().single()
                assertEquals("Personal", calendar.name)
                assertNull(calendar.toModel().reminderDefaults)
                // The new columns store and read back, empty lists apart from "not set".
                db.calendarDao().update(calendar.copy(eventReminders = listOf(30, 5), allDayReminders = emptyList(), taskReminders = listOf(0)))
                val stored = db.calendarDao().getById(1)!!
                assertEquals(listOf(30, 5), stored.eventReminders)
                assertEquals(emptyList<Int>(), stored.allDayReminders)
            }
        } finally {
            db.close()
        }
    }

    @Test
    fun version4DropsTheSystemCalendarSettingsAndKeepsTheCalendars() {
        createVersion(4)
        SQLiteDatabase.openDatabase(context.getDatabasePath(name).path, null, SQLiteDatabase.OPEN_READWRITE).use { db ->
            db.execSQL("INSERT INTO calendars (id, name, colorKey, visible, sortOrder, isSample, createdAt, source) VALUES (1, 'Personal', 'indigo', 1, 0, 0, 0, 'LOCAL')")
            db.execSQL("INSERT INTO device_calendar_prefs (stableKey, visible, colorKey) VALUES ('com.google|me|work', 0, 'teal')")
        }
        val db = Room.databaseBuilder(context, CelanderDatabase::class.java, name).build()
        try {
            runBlocking { assertEquals("Personal", db.calendarDao().getAll().single().name) }
            val tables = db.openHelper.readableDatabase.query("SELECT name FROM sqlite_master WHERE type = 'table'").use { c ->
                generateSequence { if (c.moveToNext()) c.getString(0) else null }.toList()
            }
            assertTrue(tables.toString(), "device_calendar_prefs" !in tables)
        } finally {
            db.close()
        }
    }

    @Test
    fun version5KeepsWhatWasSwitchedOffAsDisabled() {
        createVersion(5)
        SQLiteDatabase.openDatabase(context.getDatabasePath(name).path, null, SQLiteDatabase.OPEN_READWRITE).use { db ->
            db.execSQL("INSERT INTO calendars (id, name, colorKey, visible, sortOrder, isSample, createdAt, source) VALUES (1, 'On', 'indigo', 1, 0, 0, 0, 'LOCAL')")
            db.execSQL("INSERT INTO calendars (id, name, colorKey, visible, sortOrder, isSample, createdAt, source) VALUES (2, 'Off', 'teal', 0, 1, 0, 0, 'LOCAL')")
        }
        val db = Room.databaseBuilder(context, CelanderDatabase::class.java, name).build()
        try {
            runBlocking {
                val all = db.calendarDao().getAll().associateBy { it.name }
                assertTrue(all.getValue("On").enabled)
                assertTrue(!all.getValue("Off").enabled)
            }
        } finally {
            db.close()
        }
    }

    /** A change that was waiting when the app was updated is still waiting, and the triggers know the new columns. */
    @Test
    fun version6KeepsWhatWaitsToBeSentAndGetsTheNewTriggers() {
        createVersion(6)
        SQLiteDatabase.openDatabase(context.getDatabasePath(name).path, null, SQLiteDatabase.OPEN_READWRITE).use { db ->
            db.execSQL("INSERT INTO accounts (id, type, identifier, displayName, createdAt) VALUES (1, 'GOOGLE', 'a@example.com', 'A', 0)")
            db.execSQL("INSERT INTO calendars (id, name, colorKey, visible, sortOrder, isSample, createdAt, source) VALUES (1, 'Mine', 'indigo', 1, 0, 0, 0, 'ACCOUNT')")
            db.execSQL("INSERT INTO remote_calendars (calendarId, accountId, remoteId, accessRole, syncToken) VALUES (1, 1, 'primary', 'OWNER', 'T')")
            for ((id, title) in listOf(1 to "Sent", 2 to "Waiting")) {
                db.execSQL(
                    "INSERT INTO events (id, uid, calendarId, title, location, description, colorKey, allDay, startUtc, endUtc, startDay, endDay, " +
                        "timeZone, rrule, reminders, isSample, createdAt, updatedAt) VALUES ($id, 'u$id', 1, '$title', '', '', NULL, 0, 0, 3600000, NULL, NULL, " +
                        "'Europe/Berlin', NULL, '10', 0, 0, 0)",
                )
            }
            db.execSQL("INSERT INTO event_links (eventId, calendarId, remoteId, etag, syncState) VALUES (1, 1, 'r1', 'e1', 'CLEAN')")
            db.execSQL("INSERT INTO event_links (eventId, calendarId, remoteId, etag, syncState) VALUES (2, 1, 'r2', 'e2', 'DIRTY')")
            db.execSQL("INSERT INTO event_links (eventId, calendarId, remoteId, etag, syncState) VALUES (3, 1, 'r3', 'e3', 'DELETED')")
            // As the app of version 6 made them.
            db.execSQL(
                "CREATE TRIGGER account_event_delete AFTER DELETE ON events BEGIN " +
                    "UPDATE event_links SET syncState = 'DELETED' WHERE eventId = OLD.id AND remoteId IS NOT NULL; " +
                    "DELETE FROM event_links WHERE eventId = OLD.id AND remoteId IS NULL; END",
            )
        }
        val db = Room.databaseBuilder(context, CelanderDatabase::class.java, name).addCallback(AccountTriggers.callback).build()
        try {
            runBlocking {
                assertEquals(listOf("Sent", "Waiting"), db.eventDao().getAll().map { it.title })
                val pending = db.accountDao().pendingEventLinks(1).associateBy { it.eventId }
                assertEquals(mapOf(2L to "DIRTY", 3L to "DELETED"), pending.mapValues { it.value.syncState })
                assertNull(pending.getValue(2).refusedAt)
                assertNull("a deletion from before may go at once", pending.getValue(3).deletedAt)
                assertEquals("T", db.accountDao().remoteCalendar(1)!!.syncToken)

                db.accountDao().noteSendError(2, "no", 5)
                db.eventDao().update(db.eventDao().getById(2)!!.copy(title = "Changed"))
                assertNull(db.accountDao().eventLink(2)!!.refusedAt)
                db.eventDao().delete(1)
                val deleted = db.accountDao().eventLink(1)!!
                assertEquals("DELETED", deleted.syncState)
                assertTrue(deleted.deletedAt!! > 0)
            }
            val triggers = db.openHelper.readableDatabase.query("SELECT name FROM sqlite_master WHERE type = 'trigger' AND name LIKE 'account_%'").use { c ->
                generateSequence { if (c.moveToNext()) c.getString(0) else null }.toList()
            }
            assertEquals(6, triggers.size)
            assertTrue(triggers.toString(), triggers.all { it.endsWith("_7") })
        } finally {
            db.close()
        }
    }
}
