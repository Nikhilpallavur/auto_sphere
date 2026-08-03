package com.autosphere.app.presentation.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.Dp

/**
 * Glassmorphic surface modifiers.
 *
 * These are plain (non-`@Composable`) modifier factories: they read only the
 * static [GlassTokens], so they cost nothing per composition and can be used
 * from any context, including inside `drawBehind` scopes and previews.
 *
 * **On real blur:** Compose has no portable backdrop blur — `Modifier.blur`
 * blurs the composable it is applied to, not what is painted behind it. The
 * depth here comes from layered translucency plus a lit hairline edge, which
 * holds up on every supported API level (min 26) and costs no extra render
 * passes. If true backdrop sampling is wanted later, wrap these surfaces with a
 * `RenderEffect`-based library on API 31+ and keep this as the fallback; the
 * call sites do not change.
 */

/**
 * The standard bento tile: translucent fill, 1dp gradient border, 24dp corners.
 *
 * @param shape corner treatment. Use [GlassTokens.ShapeNested] for controls
 *        nested inside another tile so concentric corners stay parallel.
 * @param fill card body. Pass [GlassTokens.surfaceFill] with a custom alpha for
 *        tiles that need to sit heavier or lighter than the default.
 * @param border hairline edge. Pass [GlassTokens.accentBorder] to mark the tile
 *        as the active/selected option.
 */
fun Modifier.glassCard(
    shape: Shape = GlassTokens.ShapeBento,
    fill: Brush = GlassTokens.SurfaceFill,
    border: Brush = GlassTokens.HairlineBorder,
    borderWidth: Dp = GlassTokens.BorderWidth,
): Modifier = this
    // Clip first so tile content (avatars, gradient buttons) cannot paint over
    // the rounded corners and square them off.
    .clip(shape)
    .background(brush = fill, shape = shape)
    .border(width = borderWidth, brush = border, shape = shape)

/**
 * [glassCard] in pill form — the floating top bar, bottom nav and account
 * switcher. Separate entry point rather than a shape argument because these
 * float above content and carry a brighter edge to separate from what scrolls
 * beneath them.
 */
fun Modifier.glassPill(
    fill: Brush = GlassTokens.SurfaceFill,
    border: Brush = FloatingBorder,
    borderWidth: Dp = GlassTokens.BorderWidth,
): Modifier = glassCard(
    shape = GlassTokens.ShapePill,
    fill = fill,
    border = border,
    borderWidth = borderWidth,
)

/** Brighter edge for surfaces that float over scrolling content. */
private val FloatingBorder: Brush = Brush.linearGradient(
    listOf(
        Color.White.copy(alpha = GlassTokens.BorderAlphaLit + 0.06f),
        Color.White.copy(alpha = GlassTokens.BorderAlphaShadow),
    ),
)

/**
 * Soft radial accent light painted *behind* the composable's content.
 *
 * Coordinates are fractions of the drawn size, so a glow stays put across
 * screen sizes: `centerX = 0f` is the left edge, `1f` the right.
 *
 * @param radiusFraction glow radius as a fraction of the layout's longest side.
 * @param alpha peak opacity at the centre, fading to fully transparent.
 */
fun Modifier.ambientGlow(
    color: Color,
    centerX: Float = 0.5f,
    centerY: Float = 0f,
    radiusFraction: Float = 0.75f,
    alpha: Float = GlassTokens.GlowAlpha,
): Modifier = drawBehind {
    val center = Offset(x = size.width * centerX, y = size.height * centerY)
    val radius = size.maxDimension * radiusFraction

    // Guard against a zero-size first frame: Brush.radialGradient throws on a
    // non-positive radius.
    if (radius <= 0f) return@drawBehind

    drawCircle(
        brush = Brush.radialGradient(
            colors = listOf(color.copy(alpha = alpha), Color.Transparent),
            center = center,
            radius = radius,
        ),
        radius = radius,
        center = center,
    )
}

/**
 * Page chrome: the OLED baseline plus the two ambient accent glows every screen
 * shares. Wrap screen content in this so glows stay consistent instead of each
 * screen inventing its own.
 *
 * The glows are placed asymmetrically — warm-cool off opposite corners — which
 * reads as directional light rather than a symmetric vignette.
 */
@Composable
fun AutoSphereBackground(
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit,
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(GlassTokens.Background)
            .ambientGlow(
                color = GlassTokens.GlowPrimary,
                centerX = 0.12f,
                centerY = 0.02f,
                radiusFraction = 0.62f,
            )
            .ambientGlow(
                color = GlassTokens.GlowSecondary,
                centerX = 0.95f,
                centerY = 0.30f,
                radiusFraction = 0.50f,
                alpha = GlassTokens.GlowAlpha * 0.75f,
            ),
        content = content,
    )
}
