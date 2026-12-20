package com.celander.app.notifications

import com.ce.kit.ui.CeRadius
import androidx.compose.foundation.layout.Arrangement
import com.ce.kit.ui.glass.glassTile
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.NotificationsOff
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import com.celander.app.R
import com.ce.kit.ui.theme.CeTheme
import com.celander.app.ui.Sizes
import com.ce.kit.ui.TextAction

/** Shown where reminders are set when they would not appear, with the way to turn them on. */
@Composable
fun ReminderWarning(access: NotificationAccess, task: Boolean, modifier: Modifier = Modifier) {
    if (!access.status.blocks(task)) return
    WarningCard(Icons.Outlined.NotificationsOff, stringResource(R.string.reminders_blocked), stringResource(R.string.reminders_turn_on), { access.fix(task) }, modifier)
}

/** Says that something will not remind as it is, with the [action] that helps. */
@Composable
fun WarningCard(icon: ImageVector, text: String, action: String, onAction: () -> Unit, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    Column(
        modifier
            .fillMaxWidth()
            .glassTile(RoundedCornerShape(CeRadius.field), tint = colors.error.copy(alpha = 0.12f))
            .padding(start = 12.dp, end = 2.dp, top = 8.dp)
            .semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite },
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(icon, null, tint = colors.error, modifier = Modifier.size(Sizes.iconSmall + 2.dp))
            Text(
                text,
                style = MaterialTheme.typography.bodySmall,
                color = colors.onSurface,
                modifier = Modifier.weight(1f).padding(end = 8.dp),
            )
        }
        TextAction(action, onClick = onAction, modifier = Modifier.align(Alignment.End))
    }
}
