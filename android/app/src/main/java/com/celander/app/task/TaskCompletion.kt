package com.celander.app.task

import androidx.room.withTransaction
import com.celander.app.core.database.CelanderDatabase
import com.celander.app.core.database.TaskEntity
import com.celander.app.core.database.toEntity
import com.celander.app.core.database.toModel
import com.celander.app.core.recurrence.TaskRepeat
import com.celander.app.core.time.TimeSource
import java.time.Instant
import java.time.LocalDate

/**
 * Checks tasks off and on again, the same from the app, the widgets and a notification. A repeating
 * task that is checked off leaves the next one behind; checked on again (undo), it takes it back.
 */
internal object TaskCompletion {
    suspend fun setDone(db: CelanderDatabase, time: TimeSource, id: Long, done: Boolean) = db.withTransaction {
        val dao = db.taskDao()
        val task = dao.getById(id) ?: return@withTransaction
        // A second tap must not make a second next task.
        if (task.done == done) return@withTransaction
        val now = time.now().toEpochMilli()
        dao.setDone(id, done, if (done) now else null, now)
        val doneOn = if (done) time.today() else task.completedAt?.let { Instant.ofEpochMilli(it).atZone(time.zone()).toLocalDate() }
        val next = next(task, doneOn ?: return@withTransaction, now) ?: return@withTransaction
        val existing = dao.getForCalendar(task.calendarId)
            .firstOrNull { it.id != id && !it.done && it.title == next.title && it.note == next.note && it.dueDay == next.dueDay }
        if (done) {
            if (existing == null) dao.insert(next)
        } else if (existing != null) {
            dao.delete(existing.id)
            db.googleTasksDao().markDeleted(existing.id, now)
        }
    }

    /** The task that follows [task] when it is completed on [doneOn]; null when it does not repeat any more. */
    private fun next(task: TaskEntity, doneOn: LocalDate, now: Long): TaskEntity? {
        val model = task.toModel()
        val rrule = model.rrule ?: return null
        val (date, rule) = TaskRepeat.next(rrule, model.dueDate ?: doneOn, doneOn) ?: return null
        return model.copy(id = 0, dueDate = date, rrule = rule, done = false, completedAt = null, createdAt = now, updatedAt = now).toEntity()
    }
}
