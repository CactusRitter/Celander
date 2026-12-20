package com.celander.app.settings

import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import com.ce.kit.ui.MotionTokens
import com.ce.kit.ui.LocalMotion
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.runtime.remember
import androidx.compose.runtime.key
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.celander.app.R
import com.celander.app.core.ui.SnackbarMessage
import com.ce.kit.ui.settings.ChoiceChip
import com.ce.kit.ui.settings.SettingsChoiceRow
import com.ce.kit.ui.settings.SettingsDivider
import com.ce.kit.ui.settings.SettingsRow
import com.ce.kit.ui.settings.SettingsSwitchRow
import com.ce.kit.ui.settings.settingsGroup
import com.celander.app.ui.GlassSnackbarHost
import com.celander.app.ui.Sizes
import com.ce.kit.ui.elastic
import com.ce.kit.ui.glass.GlassKind
import com.ce.kit.ui.glass.GlassLayers
import com.ce.kit.ui.glass.GlassSwitch
import com.ce.kit.ui.glass.LocalHazeState
import com.ce.kit.ui.glass.TopScrim
import com.ce.kit.ui.glass.glass
import com.ce.kit.ui.glass.onBackdrop
import dev.chrisbanes.haze.hazeSource
import dev.chrisbanes.haze.rememberHazeState

/**
 * Scaffold for settings pages: the title in a glass pill with the back button over a scrolling list of cards. Sheets and
 * dialogs go into [overlay] so they blur the page; while [modalOpen], the page is hidden from accessibility services.
 */
@Composable
fun SettingsScaffold(
    title: String,
    onBack: () -> Unit,
    snackbar: SnackbarMessage? = null,
    onSnackbarAction: (SnackbarMessage) -> Unit = {},
    onSnackbarTimeout: (SnackbarMessage) -> Unit = {},
    modalOpen: Boolean = false,
    /** Which page of this screen shows (an account, the list): another one fades in instead of replacing the rows at once. */
    page: Any? = null,
    overlay: @Composable BoxScope.() -> Unit = {},
    content: LazyListScope.() -> Unit,
) {
    val hazeState = com.ce.kit.ui.glass.LocalHazeState.current ?: rememberHazeState()
    val listState = rememberLazyListState()
    CompositionLocalProvider(LocalHazeState provides hazeState) {
        Box(Modifier.fillMaxSize()) {
            val hiddenWhileModal = if (modalOpen) Modifier.clearAndSetSemantics { } else Modifier
            run {
                Box(Modifier.fillMaxSize().hazeSource(hazeState, zIndex = GlassLayers.CONTENT).then(hiddenWhileModal)) {
                    val first = remember { page }
                    val motion = LocalMotion.current
                    var turned by remember { mutableStateOf(false) }
                    if (page != first) turned = true
                    key(page) {
                    val shown = remember { Animatable(if (turned) 0f else 1f) }
                    LaunchedEffect(Unit) { shown.animateTo(1f, motion.fade(MotionTokens.LONG)) }
                    LazyColumn(
                        Modifier
                            .fillMaxSize()
                            .graphicsLayer {
                                alpha = shown.value
                                translationY = if (motion.reduced) 0f else (1f - shown.value) * 24.dp.toPx()
                            }
                            .elastic()
                            .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal)),
                        state = listState,
                        // The first card starts under the pill; the cards' shadows spill into the side padding instead of being cut.
                        contentPadding = PaddingValues(
                            top = WindowInsets.statusBars.asTop() + Sizes.topBar + 20.dp,
                            bottom = WindowInsets.navigationBars.asBottom() + 56.dp,
                        ),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        content = content,
                    )
                    }
                }
            }
            TopScrim(
                height = WindowInsets.statusBars.asTop() + Sizes.topBar + 20.dp,
                hazeState = hazeState,
                visible = listState.canScrollBackward,
            )
            // No bar, as in every Ce app: the back button where every screen has its button, the title in the middle.
            com.ce.kit.ui.CeHeader(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .then(hiddenWhileModal)
                    .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal))
                    // In wide windows it lines up with the centred column of cards.
                    .widthIn(max = Sizes.maxFormWidth)
                    .padding(horizontal = 16.dp),
                start = { com.ce.kit.ui.glass.GlassIconButton(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.action_back), onBack) },
                title = { com.ce.kit.ui.CeHeaderTitle(title, shrinkToFit = true) },
            )
            GlassSnackbarHost(
                message = snackbar,
                onAction = onSnackbarAction,
                onTimeout = onSnackbarTimeout,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .windowInsetsPadding(WindowInsets.navigationBars)
                    .padding(12.dp),
            )
            overlay()
        }
    }
}


@Composable
private fun WindowInsets.asTop() = with(androidx.compose.ui.platform.LocalDensity.current) { getTop(this).toDp() }

@Composable
private fun WindowInsets.asBottom() = with(androidx.compose.ui.platform.LocalDensity.current) { getBottom(this).toDp() }
