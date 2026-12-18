package com.celander.app.calendar

import androidx.annotation.StringRes
import com.ce.kit.ui.glass.GlassKind
import com.ce.kit.ui.glass.glass
import androidx.compose.material3.MaterialTheme
import com.ce.kit.ui.LocalMotion
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitHorizontalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.horizontalDrag
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.CalendarViewDay
import androidx.compose.material.icons.outlined.TaskAlt
import androidx.compose.material.icons.outlined.ViewAgenda
import androidx.compose.material.icons.rounded.ExpandMore
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.celander.app.R
import com.ce.kit.ui.glass.SlidingPill
import com.ce.kit.ui.theme.CeTheme
import com.celander.app.ui.Sizes
import com.ce.kit.ui.blockTouchesBelow
import com.ce.kit.ui.rememberHaptics
import com.ce.kit.ui.springClickable
import kotlinx.coroutines.launch

val HomeDestination.icon: ImageVector
    get() = when (this) {
        HomeDestination.YEAR -> Icons.Outlined.Apps
        HomeDestination.MONTH -> Icons.Outlined.CalendarMonth
        HomeDestination.DAY -> Icons.Outlined.CalendarViewDay
        HomeDestination.AGENDA -> Icons.Outlined.ViewAgenda
        HomeDestination.TASKS -> Icons.Outlined.TaskAlt
    }

@get:StringRes
val HomeDestination.label: Int
    get() = when (this) {
        HomeDestination.YEAR -> R.string.view_year
        HomeDestination.MONTH -> R.string.view_month
        HomeDestination.DAY -> R.string.view_day
        HomeDestination.AGENDA -> R.string.view_agenda
        HomeDestination.TASKS -> R.string.view_tasks
    }

private val ChevronSize = 16.dp

/**
 * Floating navigation pill of icons only; the heading above the view names the period. The active
 * segment sits on a tinted container and, with a small chevron, opens the date picker. "New entry"
 * sits at the top, next to search ([HomeTopBar]).
 *
 * The pill itself (the container that glides to the chosen segment, the slide of a finger along it, the
 * ticks) is the kit's SlidingPill, the same as Cenotes' layout pill. While the finger is down the segments
 * keep their places (the wide one stays where the slide began), and so does its date picker.
 */
@Composable
fun NavigationPill(
    current: HomeDestination,
    destinations: List<HomeDestination>,
    onSelect: (HomeDestination) -> Unit,
    onContextClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    SlidingPill(
        items = destinations, selected = current, onSelect = onSelect, context = onContextClick,
        modifier = modifier,
        height = Sizes.pillHeight, highlightHeight = Sizes.pillAddButton, contentPadding = 4.dp + 2.dp,
        separatorBefore = { it == HomeDestination.TASKS },
    ) { destination, state, track ->
        if (state.selected) {
            ActiveSegment(destination, state.context, track)
        } else {
            IconSegment(destination, highlighted = state.hovered, modifier = track, onClick = { onSelect(destination) })
        }
    }
}

@Composable
private fun IconSegment(destination: HomeDestination, highlighted: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val name = stringResource(destination.label)
    val colors = MaterialTheme.colorScheme
    Box(
        modifier
            .size(Sizes.pillSegment)
            .springClickable(shape = CircleShape, pressedScale = 0.9f, onClick = onClick)
            .semantics {
                role = Role.Tab
                selected = false
                contentDescription = name
            },
        contentAlignment = Alignment.Center,
    ) {
        Icon(destination.icon, null, tint = if (highlighted) colors.primary else colors.onSurfaceVariant, modifier = Modifier.size(Sizes.icon))
    }
}

@Composable
private fun ActiveSegment(destination: HomeDestination, onContextClick: (() -> Unit)?, modifier: Modifier) {
    val colors = MaterialTheme.colorScheme
    val name = stringResource(destination.label)
    val pickDate = stringResource(R.string.pill_pick_date)
    // The tinted container behind it is drawn by the pill, so it can follow a finger.
    Row(
        modifier
            .height(Sizes.pillAddButton)
            .springClickable(enabled = onContextClick != null, onClickLabel = pickDate, shape = CircleShape) { onContextClick?.invoke() }
            .semantics {
                role = Role.Tab
                selected = true
                contentDescription = name
            }
            .padding(horizontal = 12.dp - 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(destination.icon, null, tint = colors.primary, modifier = Modifier.size(Sizes.icon))
        if (onContextClick != null) {
            Spacer(Modifier.width(2.dp))
            Icon(Icons.Rounded.ExpandMore, null, tint = colors.onSurfaceVariant, modifier = Modifier.size(ChevronSize))
        }
    }
}

