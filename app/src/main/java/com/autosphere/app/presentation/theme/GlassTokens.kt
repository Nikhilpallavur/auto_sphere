package com.autosphere.app.presentation.theme

import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.dp

/**
 * Design tokens for the glassmorphic surface system.
 *
 * Everything visual about a "glass" surface resolves here, so a palette change
 * is a one-file edit rather than a sweep through every screen. These values sit
 * *outside* `MaterialTheme.colorScheme` on purpose: glassmorphism depends on
 * knowing the exact luminance behind a translucent layer, and Material You's
 * wallpaper-derived surfaces change that value per device. Running glass through
 * the dynamic scheme produces washed-out, low-contrast cards on some phones and
 * muddy ones on others.
 *
 * Brush and shape constants are held as cached `val`s rather than functions so
 * the common path allocates nothing per composition.
 */
object GlassTokens {

    // ---- Surfaces ---------------------------------------------------------

    /** OLED-friendly page baseline. True-black is avoided: it makes the
     *  translucent cards read as grey smudges instead of lit glass. */
    val Background: Color = GlassBackgroundDark

    /** Base tone of every elevated card, before alpha. */
    val Surface: Color = GlassSurfaceDark

    /** Card translucency from the spec. [surfaceFill] spreads a gradient either
     *  side of this midpoint to fake a light source above the card. */
    const val SurfaceAlpha: Float = 0.85f

    /** How far [surfaceFill] deviates from [SurfaceAlpha] top-to-bottom. */
    private const val FillAlphaSpread: Float = 0.05f

    // ---- Hairline borders -------------------------------------------------

    /** Lit edge, where the imagined light source strikes the card. */
    const val BorderAlphaLit: Float = 0.12f

    /** Shadowed edge. Non-zero so the card never dissolves into the page. */
    const val BorderAlphaShadow: Float = 0.04f

    val BorderWidth = 1.dp

    // ---- Corner radii -----------------------------------------------------

    /** Outer bento tiles. */
    val RadiusBento = 24.dp

    /** Controls nested inside a bento tile. Smaller so concentric corners stay
     *  visually parallel rather than bowing apart. */
    val RadiusNested = 16.dp

    /** Chips, badges and the auto-paste prompt. */
    val RadiusChip = 14.dp

    /** Pill bars — top bar, bottom nav, account switcher. Large-but-finite
     *  beats `CircleShape` here: it stays a pill if a bar ever grows to two
     *  lines instead of collapsing into a lozenge. */
    val RadiusPill = 100.dp

    val ShapeBento: Shape = RoundedCornerShape(RadiusBento)
    val ShapeNested: Shape = RoundedCornerShape(RadiusNested)
    val ShapeChip: Shape = RoundedCornerShape(RadiusChip)
    val ShapePill: Shape = RoundedCornerShape(RadiusPill)

    // ---- Ambient glows ----------------------------------------------------

    /** Accent light bled behind the page to stop large dark areas reading as
     *  flat. Kept far below the card alphas so it never competes with content. */
    val GlowPrimary: Color = IndigoPrimaryLight
    val GlowSecondary: Color = Color(0xFF8134AF)
    const val GlowAlpha: Float = 0.16f

    // ---- Motion -----------------------------------------------------------

    /** Press depth. 0.97 is deliberately shallow — enough to feel tactile at a
     *  glance, not enough to look like the tile is collapsing. */
    const val PressedScale: Float = 0.97f

    /** Press/release spring. Low stiffness with no bounce: overshoot on release
     *  reads as a wobble on large bento tiles. */
    val PressSpring: AnimationSpec<Float> = spring(
        dampingRatio = Spring.DampingRatioNoBouncy,
        stiffness = Spring.StiffnessMediumLow,
    )

    /** Sliding selection indicator (bottom nav, segmented toggles). Slight
     *  bounce here is wanted — it sells the indicator as a physical object. */
    val IndicatorSpring: AnimationSpec<Float> = spring(
        dampingRatio = Spring.DampingRatioLowBouncy,
        stiffness = Spring.StiffnessMedium,
    )

    // ---- Derived brushes --------------------------------------------------

    /** Default card fill at [SurfaceAlpha]. */
    val SurfaceFill: Brush = surfaceFill(SurfaceAlpha)

    /** Default 1dp gradient border, lit top-left to shadowed bottom-right. */
    val HairlineBorder: Brush = Brush.linearGradient(
        listOf(
            Color.White.copy(alpha = BorderAlphaLit),
            Color.White.copy(alpha = BorderAlphaShadow),
        ),
    )

    /**
     * Card fill at an arbitrary translucency — for tiles that need to sit
     * heavier or lighter than the default (e.g. a disabled override tile).
     */
    fun surfaceFill(alpha: Float): Brush = Brush.verticalGradient(
        listOf(
            Surface.copy(alpha = (alpha + FillAlphaSpread).coerceAtMost(1f)),
            Surface.copy(alpha = (alpha - FillAlphaSpread).coerceAtLeast(0f)),
        ),
    )

    /**
     * Tinted border marking a tile as selected or active — the accent version
     * of [HairlineBorder]. Used for the chosen AI provider, the active account
     * row, and any "this is the setting in force" affordance.
     */
    fun accentBorder(
        color: Color,
        litAlpha: Float = 0.55f,
        shadowAlpha: Float = 0.15f,
    ): Brush = Brush.linearGradient(
        listOf(color.copy(alpha = litAlpha), color.copy(alpha = shadowAlpha)),
    )
}
