package com.autosphere.app.presentation.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.expandVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.CloudQueue
import androidx.compose.material.icons.filled.WifiTethering
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.autosphere.app.core.network.NetworkStatus
import com.autosphere.app.presentation.theme.Accent
import com.autosphere.app.presentation.theme.Accents
import com.autosphere.app.presentation.theme.glassPill
import kotlinx.coroutines.delay

/**
 * Global connection state, shown directly under the top bar.
 *
 * ### Why this earns permanent space in the shell
 * Every button in this app is a network call — generate, publish, connect — and
 * without this the app gave no indication that a tap could not possibly succeed.
 * People pressed "Run now", watched a spinner, and got a generic failure two
 * minutes later. One line of persistent state replaces all of that guessing.
 *
 * Three states, and only two are ever visible:
 *  - **Offline** — persistent, amber. Says what happens next, not just what broke.
 *  - **No internet** — connected to a network that fails validation, i.e. the
 *    captive-portal hotspot case. Distinct because the fix is different: sign in
 *    to the Wi-Fi, don't wait.
 *  - **Back online** — green, auto-dismissing. Confirms recovery, then gets out
 *    of the way rather than becoming furniture the user learns to ignore.
 */
@Composable
fun ConnectivityBanner(
    status: NetworkStatus,
    modifier: Modifier = Modifier,
) {
    // Tracks whether we have *been* offline, so "Back online" only appears after
    // a real recovery. Without it the green pill would flash on every cold start.
    var hasBeenOffline by remember { mutableStateOf(false) }
    var showRecovered by remember { mutableStateOf(false) }

    LaunchedEffect(status.isUsable) {
        if (!status.isUsable) {
            hasBeenOffline = true
            showRecovered = false
        } else if (hasBeenOffline) {
            showRecovered = true
            delay(RECOVERED_VISIBLE_MS)
            showRecovered = false
            hasBeenOffline = false
        }
    }

    val state = when {
        !status.isOnline -> BannerState.Offline
        !status.isValidated -> BannerState.NoInternet
        showRecovered -> BannerState.Recovered
        else -> null
    }

    AnimatedVisibility(
        visible = state != null,
        // Expand rather than slide: the banner pushes content down instead of
        // covering the first row of it, so nothing is ever hidden behind it.
        enter = expandVertically() + fadeIn(),
        exit = shrinkVertically() + fadeOut(),
        modifier = modifier,
    ) {
        // Keeps rendering the previous state through the exit animation rather
        // than collapsing to an empty pill mid-transition.
        val shown = state ?: BannerState.Recovered
        BannerRow(shown)
    }
}

@Composable
private fun BannerRow(state: BannerState) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 4.dp)
            .glassPill(fill = state.accent.flatBrush(), border = state.accent.borderBrush())
            .padding(horizontal = 14.dp, vertical = 8.dp)
            // Announced by TalkBack when it changes: losing connectivity is
            // exactly the kind of state a screen-reader user must be told about
            // without having to go hunting for it.
            .semantics { liveRegion = LiveRegionMode.Polite },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(
            imageVector = state.icon,
            contentDescription = null,
            tint = state.accent.primary,
            modifier = Modifier.size(18.dp),
        )
        Text(
            text = state.message,
            style = MaterialTheme.typography.bodySmall,
            color = state.accent.on,
        )
    }
}

private enum class BannerState(
    val accent: Accent,
    val icon: ImageVector,
    val message: String,
) {
    Offline(
        accent = Accents.Review,
        icon = Icons.Filled.CloudOff,
        // Says what the app will do, because it genuinely will: the queue worker
        // carries a CONNECTED constraint and WorkManager runs it on reconnect.
        message = "No connection — queued work resumes automatically.",
    ),
    NoInternet(
        accent = Accents.Review,
        icon = Icons.Filled.WifiTethering,
        message = "Connected, but no internet. You may need to sign in to this network.",
    ),
    Recovered(
        accent = Accents.Published,
        icon = Icons.Filled.CloudQueue,
        message = "Back online.",
    ),
}

/** Long enough to register, short enough not to become furniture. */
private const val RECOVERED_VISIBLE_MS = 2_200L
