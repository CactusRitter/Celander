package com.celander.app.task

import androidx.room.withTransaction
import com.celander.app.core.database.CelanderDatabase
import com.celander.app.core.database.TaskEntity
import com.celander.app.core.database.toEntity
import com.celander.app.core.database.toModel
import com.celander.app.core.googletasks.TaskFields
import com.celander.app.core.googletasks.TaskLine
import com.celander.app.core.recurrence.RRule
import com.celander.app.core.recurrence.TaskRepeat
import com.celander.app.core.time.TimeSource
import com.celander.app.task.google.fields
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
        followUp(db, time, task, done, completedAt = if (done) now else task.completedAt)
    }

    /**
     * What follows from [task] (as it was before) having been checked off, or on again, at [completedAt]: the next one of a
     * repeating task comes or goes. Also for a task that was checked off elsewhere: then [others], the tasks around it, may show
     * that the repetition went on already ([continues]).
     */
    suspend fun followUp(db: CelanderDatabase, time: TimeSource, task: TaskEntity, done: Boolean, completedAt: Long?, others: List<TaskFields> = emptyList()) = db.withTransaction {
        val dao = db.taskDao()
        val now = time.now().toEpochMilli()
        val next = next(task, dayOf(completedAt ?: return@withTransaction, time), now) ?: return@withTransaction
        val existing = dao.getForCalendar(task.calendarId)
            .firstOrNull { it.id != task.id && !it.done && it.title == next.title && it.note == next.note && it.dueDay == next.dueDay }
        if (done) {
            if (existing == null && !continues(next.fields(), others)) dao.insert(next)
        } else if (existing != null) {
            dao.delete(existing.id)
            db.googleTasksDao().markDeleted(existing.id, now)
        }
    }

    /** Whether [task], checked off elsewhere at [completedAt], should be followed by one that is not among [others]. */
    fun lacksNext(time: TimeSource, task: TaskEntity, completedAt: Long, others: List<TaskFields>): Boolean =
        next(task, dayOf(completedAt, time), completedAt)?.let { !continues(it.fields(), others) } == true

    private fun dayOf(millis: Long, time: TimeSource): LocalDate = Instant.ofEpochMilli(millis).atZone(time.zone()).toLocalDate()

    /** Whether [others] have [next] or a later one of the same repetition, open or done: a device that was off for days learns of several at once. */
    fun continues(next: TaskFields, others: List<TaskFields>): Boolean {
        val rule = ruleOf(next) ?: return false
        return others.any { it.title == next.title && it.dueDay != null && next.dueDay != null && it.dueDay >= next.dueDay && ruleOf(it) == rule }
    }

    /** The repetition of a task without how often it is left, which counts down from one task to the next. */
    private fun ruleOf(task: TaskFields): RRule? = TaskLine.split(task.note).second?.rrule?.let(RRule::parse)?.copy(count = null)

    /** The task that follows [task] when it is completed on [doneOn]; null when it does not repeat any more. */
    private fun next(task: TaskEntity, doneOn: LocalDate, now: Long): TaskEntity? {
        val model = task.toModel()
        val rrule = model.rrule ?: return null
        val (date, rule) = TaskRepeat.next(rrule, model.dueDate ?: doneOn, doneOn) ?: return null
        return model.copy(id = 0, dueDate = date, rrule = rule, done = false, completedAt = null, createdAt = now, updatedAt = now).toEntity()
    }
}
