package com.celander.app.event

import android.content.Intent
import android.provider.Settings
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.LocationOff
import androidx.compose.material.icons.outlined.Place
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.ce.kit.places.Geofences
import com.ce.kit.places.NamedPlace
import com.ce.kit.places.PlaceDialog
import com.ce.kit.ui.LocalMotion
import com.celander.app.R
import com.celander.app.core.model.TaskPlace
import com.celander.app.notifications.WarningCard
import com.ce.kit.R as KitR

private enum class PlaceRequest { CHOOSE, PERMISSION }

/** "Remind me at a place" of a task: opens the place dialog, and says when this device would not remind there. */
@Composable
fun PlaceSection(place: TaskPlace?, known: List<TaskPlace>, inGoogle: Boolean, onChange: (TaskPlace?) -> Unit, warning: @Composable () -> Unit) {
    val context = LocalContext.current
    val colors = MaterialTheme.colorScheme
    val motion = LocalMotion.current
    var request by remember { mutableStateOf<PlaceRequest?>(null) }
    var allowed by remember { mutableStateOf(Geofences.allowed(context, background = true)) }
    var available by remember { mutableStateOf(Geofences.available(context)) }
    LifecycleResumeEffect(Unit) {
        // Back from Android's settings.
        available = Geofences.available(context)
        allowed = Geofences.allowed(context, background = true)
        onPauseOrDispose {}
    }

    EditorRow(Icons.Outlined.Place, label = null, modifier = Modifier.clickable(role = Role.Button) { request = PlaceRequest.CHOOSE }) {
        Column(Modifier.weight(1f)) {
            Text(stringResource(KitR.string.kit_place_title), style = MaterialTheme.typography.bodyLarge, color = colors.onSurface)
            Text(
                when {
                    place == null -> stringResource(R.string.reminder_none)
                    place.leave -> stringResource(KitR.string.kit_place_chip_leave, place.name)
                    else -> stringResource(KitR.string.kit_place_chip_arrive, place.name)
                },
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurfaceVariant,
            )
        }
    }
    AnimatedVisibility(place != null, enter = motion.expandIn(), exit = motion.shrinkOut()) {
        Column(Modifier.padding(bottom = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            if (inGoogle) {
                Text(
                    stringResource(R.string.task_place_in_google),
                    style = MaterialTheme.typography.bodySmall,
                    color = colors.onSurfaceVariant,
                    modifier = Modifier.padding(start = 44.dp),
                )
            }
            if (!allowed) {
                WarningCard(
                    Icons.Outlined.LocationOff, stringResource(R.string.task_place_blocked), stringResource(R.string.task_place_allow),
                    onAction = { request = PlaceRequest.PERMISSION },
                )
            } else if (!available) {
                WarningCard(
                    Icons.Outlined.LocationOff, stringResource(KitR.string.kit_place_off), stringResource(R.string.reminders_turn_on),
                    onAction = { runCatching { context.startActivity(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS)) } },
                )
            }
            warning()
        }
    }

    request?.let { asked ->
        val current = place?.named()
        PlaceDialog(
            current = current,
            leave = place?.leave == true,
            places = known.map { it.named() }.let { if (current == null || current in it) it else listOf(current) + it },
            onSet = { chosen, leave ->
                onChange(chosen?.let { TaskPlace.of(it.name, it.latitude, it.longitude, leave) })
                allowed = Geofences.allowed(context, background = true)
                request = null
            },
            onDismiss = { request = null },
            askPermission = asked == PlaceRequest.PERMISSION,
        )
    }
}

private fun TaskPlace.named() = NamedPlace(name, latitude, longitude)
