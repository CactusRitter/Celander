package com.celander.app.ui

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.ce.kit.ui.GlassSnack
import com.ce.kit.ui.LocalMotion
import com.celander.app.core.ui.SnackbarMessage
import com.celander.app.core.ui.asString

/** The kit's floating glass snackbar, fed from the app's own [SnackbarMessage] queue. */
@Composable
fun GlassSnackbarHost(
    message: SnackbarMessage?,
    onAction: (SnackbarMessage) -> Unit,
    onTimeout: (SnackbarMessage) -> Unit,
    modifier: Modifier = Modifier,
) {
    val snack = message?.let { GlassSnack(it.id, it.text.asString(), it.actionLabel?.asString(), it.durationMillis) }
    com.ce.kit.ui.GlassSnackbarHost(
        message = snack,
        onAction = { message?.let(onAction) },
        onTimeout = { message?.let(onTimeout) },
        modifier = modifier,
    )
}

/** Pulsing placeholder block in the glass look, used instead of spinners. */
@Composable
fun SkeletonBlock(modifier: Modifier = Modifier, height: Dp = 16.dp, shape: RoundedCornerShape = RoundedCornerShape(6.dp)) {
    val colors = MaterialTheme.colorScheme
    val alpha = if (LocalMotion.current.reduced) {
        0.6f
    } else {
        val transition = rememberInfiniteTransition(label = "skeleton")
        val value by transition.animateFloat(0.35f, 0.75f, infiniteRepeatable(tween(900), RepeatMode.Reverse), label = "skeletonAlpha")
        value
    }
    Box(
        modifier
            .height(height)
            .alpha(alpha)
            .background(colors.onSurfaceVariant.copy(alpha = 0.22f), shape),
    )
}

/** Skeleton list rows matching the event row layout. */
@Composable
fun SkeletonRows(count: Int, modifier: Modifier = Modifier) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(16.dp)) {
        repeat(count) { index ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                SkeletonBlock(Modifier.size(width = 4.dp, height = 36.dp))
                Spacer(Modifier.size(12.dp))
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SkeletonBlock(Modifier.fillMaxWidth(if (index % 2 == 0) 0.7f else 0.5f))
                    SkeletonBlock(Modifier.fillMaxWidth(0.35f), height = 12.dp)
                }
            }
        }
    }
}
