package com.celander.app.calendar

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import com.ce.kit.ui.glass.GlassKind
import com.ce.kit.ui.glass.glass
import androidx.compose.material3.MaterialTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.celander.app.R
import com.ce.kit.ui.AccentButton
import com.ce.kit.ui.theme.CeTheme
import com.ce.kit.ui.SoftButton
import com.ce.kit.ui.blockTouchesBelow

/** First-start card while the calendar is completely empty. */
@Composable
fun WelcomeCard(onCreate: () -> Unit, onLoadSamples: () -> Unit, modifier: Modifier = Modifier) {
    com.ce.kit.ui.WelcomeCard(
        title = stringResource(R.string.welcome_title),
        text = stringResource(R.string.welcome_message),
        icon = { Image(painterResource(R.drawable.logo_mark), null, modifier = Modifier.size(28.dp)) },
        modifier = modifier,
    ) {
        AccentButton(stringResource(R.string.welcome_create), onCreate, icon = Icons.Rounded.Add)
        // Sample data is for testing only: debug builds.
        if (com.celander.app.BuildConfig.DEBUG) SoftButton(stringResource(R.string.welcome_samples), onLoadSamples)
    }
}
