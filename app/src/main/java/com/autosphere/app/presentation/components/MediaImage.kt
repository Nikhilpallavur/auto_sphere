package com.autosphere.app.presentation.components

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ImageNotSupported
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.compose.AsyncImagePainter
import com.autosphere.app.presentation.theme.GlassTokens

/**
 * Generated-media thumbnail with honest loading and failure states.
 *
 * Plain `AsyncImage` renders nothing while loading and nothing on failure, which
 * is the worst possible outcome for this app specifically: media URLs from the AI
 * provider expire after about an hour, so a draft the background pass generated
 * overnight showed an unexplained blank box that read as a rendering bug rather
 * than an expired link.
 *
 * Loading draws a shimmering glass placeholder in the space the image will
 * occupy, so the layout never shifts when the bitmap arrives; failure draws an
 * explicit icon, which the "Image link expired" card on the detail screen then
 * explains in words.
 *
 * ### Why not `SubcomposeAsyncImage`
 * It would express this in fewer lines, but it subcomposes on every state change
 * and Coil documents it as measurably slower — the wrong trade in a `LazyColumn`.
 * Tracking state through `onState` into a local keeps plain `AsyncImage`, which
 * still measures itself to request a correctly-downsampled bitmap rather than
 * decoding a 1024px original into a 72dp box.
 */
@Composable
fun MediaImage(
    url: String?,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    shape: Shape = GlassTokens.ShapeNested,
    contentScale: ContentScale = ContentScale.Crop,
) {
    Box(modifier = modifier.clip(shape)) {
        if (url.isNullOrBlank()) {
            MediaFallback(Modifier.fillMaxSize())
            return@Box
        }

        var state by remember(url) {
            mutableStateOf<AsyncImagePainter.State>(AsyncImagePainter.State.Empty)
        }

        // Drawn beneath the image, so a loaded bitmap simply covers it.
        when (state) {
            is AsyncImagePainter.State.Loading -> ShimmerPlaceholder(Modifier.fillMaxSize())
            is AsyncImagePainter.State.Error -> MediaFallback(Modifier.fillMaxSize())
            else -> Unit
        }

        AsyncImage(
            model = url,
            contentDescription = contentDescription,
            contentScale = contentScale,
            onState = { state = it },
            modifier = Modifier.fillMaxSize(),
        )
    }
}

/**
 * Circular account avatar that degrades to [fallback] when the URL is missing
 * *or* the fetch fails — Meta's CDN avatar links do rot, and an empty circle in
 * the account switcher reads as a broken account.
 */
@Composable
fun AvatarImage(
    url: String?,
    size: Dp,
    modifier: Modifier = Modifier,
    fallback: @Composable () -> Unit,
) {
    if (url.isNullOrBlank()) {
        fallback()
        return
    }

    var state by remember(url) {
        mutableStateOf<AsyncImagePainter.State>(AsyncImagePainter.State.Empty)
    }

    Box(modifier = modifier.size(size).clip(CircleShape), contentAlignment = Alignment.Center) {
        when (state) {
            is AsyncImagePainter.State.Loading -> ShimmerPlaceholder(Modifier.fillMaxSize())
            is AsyncImagePainter.State.Error -> fallback()
            else -> Unit
        }

        AsyncImage(
            model = url,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            onState = { state = it },
            modifier = Modifier.fillMaxSize(),
        )
    }
}

/**
 * Sweeping highlight over the glass fill.
 *
 * One `infiniteRepeatable` float driving a gradient stop — cheap enough to run in
 * a scrolling list, where a per-item animated `Brush` allocation would not be.
 */
@Composable
private fun ShimmerPlaceholder(modifier: Modifier = Modifier) {
    val transition = rememberInfiniteTransition(label = "shimmer")
    val progress by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = SHIMMER_PERIOD_MS),
            repeatMode = RepeatMode.Restart,
        ),
        label = "shimmerProgress",
    )

    val highlight = GlassTokens.GlowPrimary.copy(alpha = SHIMMER_ALPHA)
    Box(
        modifier = modifier.background(
            Brush.linearGradient(
                colorStops = arrayOf(
                    0f to GlassTokens.Surface,
                    progress.coerceIn(0.01f, 0.99f) to highlight,
                    1f to GlassTokens.Surface,
                ),
            ),
        ),
    )
}

@Composable
private fun MediaFallback(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier.background(GlassTokens.Surface),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = Icons.Filled.ImageNotSupported,
            contentDescription = "Image unavailable",
            tint = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(ICON_SIZE),
        )
    }
}

private const val SHIMMER_PERIOD_MS = 1_200
private const val SHIMMER_ALPHA = 0.20f
private val ICON_SIZE = 24.dp
