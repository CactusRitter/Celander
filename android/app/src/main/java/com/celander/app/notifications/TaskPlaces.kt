package com.celander.app.notifications

import android.content.Context
import android.content.Intent
import com.ce.kit.places.Crossing
import com.ce.kit.places.Fence
import com.ce.kit.places.Geofences
import com.celander.app.core.database.CelanderDatabase
import com.celander.app.core.database.toModel
import com.celander.app.core.di.ApplicationScope
import com.celander.app.core.model.Task
import dagger.hilt.android.AndroidEntryPoint
import dagger.hilt.android.qualifiers.ApplicationContext
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.launch

/** Keeps Android watching the places of the open tasks, so that they remind on arriving or leaving. */
@Singleton
class TaskPlaces @Inject constructor(
    @ApplicationContext private val context: Context,
    private val db: CelanderDatabase,
) {
    @OptIn(FlowPreview::class)
    fun start(scope: CoroutineScope) {
        scope.launch { db.invalidationTracker.createFlow("tasks").debounce(CHANGE_DEBOUNCE_MILLIS).collect { sync() } }
    }

    /** Also right after a restart of the phone, which forgets the watched places, and after every crossing (see [TaskPlaceReceiver]). */
    suspend fun sync() = Geofences.watch(context, TaskPlaceReceiver::class.java, fences(db.taskDao().getAll().map { it.toModel() }))

    companion object {
        private const val CHANGE_DEBOUNCE_MILLIS = 300L

        /** One per open task with a place, the next due first: Android takes only so many. */
        fun fences(tasks: List<Task>): List<Fence> = tasks
            .filter { !it.done }
            .sortedWith(compareBy(nullsFirst<LocalDate>()) { it.dueDate })
            .mapNotNull { task -> task.place?.let { Fence(task.id.toString(), it.latitude, it.longitude, it.leave) } }

        /** The tasks that remind at this [crossing]: open ones, and with a date only from that day on. */
        fun due(tasks: List<Task>, crossing: Crossing, today: LocalDate): List<Task> = tasks.filter { task ->
            !task.done && task.id.toString() in crossing.ids && task.place?.leave == crossing.leaving &&
                (task.dueDate == null || !today.isBefore(task.dueDate))
        }
    }
}

/**
 * Google Play services says that a watched place was crossed. Leaving counts only once a new look at the location confirms it:
 * indoors it jumps. Then the crossing names no tasks, so none is shown and none starts its rest, and the places are watched
 * anew, which the real departure needs.
 */
@AndroidEntryPoint
class TaskPlaceReceiver : InjectedReceiver() {
    @Inject lateinit var scheduler: ReminderScheduler

    @Inject lateinit var places: TaskPlaces

    @Inject @ApplicationScope
    lateinit var scope: CoroutineScope

    override fun onReceive(context: Context, intent: Intent) {
        super.onReceive(context, intent)
        // Before anything else: confirming a departure takes some seconds.
        val pending = goAsync()
        scope.launch {
            try {
                val crossing = Geofences.crossing(context, TaskPlaceReceiver::class.java, intent)
                if (crossing != null && crossing.ids.isNotEmpty()) scheduler.deliverPlaces(crossing)
                places.sync()
            } finally {
                pending.finish()
            }
        }
    }
}
