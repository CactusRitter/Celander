package com.celander.app.widget

import android.content.Context
import androidx.glance.unit.ColorProvider
import com.celander.app.calendar.data.CalendarContentRepository
import com.celander.app.calendar.data.CalendarsRepository
import com.celander.app.core.time.TimeSource
import com.celander.app.settings.AppSettings
import com.celander.app.settings.SettingsRepository
import com.celander.app.task.TaskRepository
import com.celander.app.ui.CalendarColor
import com.celander.app.ui.sunday
import dagger.hilt.EntryPoint
import dagger.hilt.InstallIn
import dagger.hilt.android.EntryPointAccessors
import dagger.hilt.components.SingletonComponent
import androidx.compose.ui.unit.dp
import com.ce.kit.widget.WidgetColors as KitWidgetColors

/** Widgets are created by the system, not by Hilt; they reach the app's singletons through this. */
@EntryPoint
@InstallIn(SingletonComponent::class)
interface WidgetEntryPoint {
    fun content(): CalendarContentRepository

    fun calendars(): CalendarsRepository

    fun tasks(): TaskRepository

    fun settings(): SettingsRepository

    fun time(): TimeSource
}

internal fun Context.widgetDeps(): WidgetEntryPoint = EntryPointAccessors.fromApplication(applicationContext, WidgetEntryPoint::class.java)

/** The round mark of a task in the lists. */
internal object TaskMark {
    val size = 18.dp
    val target = 36.dp
}

/** The kit's widget colours (theme, accent and the widget transparency of Settings) plus the calendars' own and Sunday's. */
internal class WidgetColors(settings: AppSettings) : KitWidgetColors(settings, settings.widgetTransparency) {
    val sunday = pair(light.sunday, dark.sunday)

    fun calendar(colorKey: String): ColorProvider = CalendarColor.fromKey(colorKey).let { pair(it.base(dark = false), it.base(dark = true)) }

    /** A calendar's soft tint, as behind the month chips in the app; text on it stays [ink]. */
    fun calendarSoft(colorKey: String): ColorProvider = CalendarColor.fromKey(colorKey).let {
        pair(it.container(dark = false, light.surface), it.container(dark = true, dark.surface))
    }
}
