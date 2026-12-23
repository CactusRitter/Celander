package com.celander.app.widget

import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import androidx.glance.GlanceModifier
import androidx.glance.action.Action
import androidx.glance.action.clickable
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.padding
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import com.ce.kit.widget.WidgetTokens

/** A list cut for a widget: the [rows] it shows and how many entries did not fit ([hidden]). */
internal data class CappedRows<T>(val rows: List<T>, val hidden: Int)

/**
 * The first [max] of [rows]. [isEntry] tells entries from headings: a heading cut off from its
 * entries goes too, and only entries count as hidden.
 */
internal fun <T> capRows(rows: List<T>, max: Int, isEntry: (T) -> Boolean): CappedRows<T> {
    if (rows.size <= max) return CappedRows(rows, 0)
    val kept = rows.take(max).dropLastWhile { !isEntry(it) }
    return CappedRows(kept, rows.count(isEntry) - kept.count(isEntry))
}

/** The last line of a capped list: how many entries did not fit; a tap shows them in the app. */
@Composable
internal fun MoreLine(text: String, colors: WidgetColors, onClick: Action) {
    Text(
        text,
        style = TextStyle(color = colors.accent, fontSize = WidgetTokens.bodySize, fontWeight = FontWeight.Medium),
        maxLines = 1,
        modifier = GlanceModifier.fillMaxWidth().padding(vertical = 10.dp).clickable(onClick),
    )
}
