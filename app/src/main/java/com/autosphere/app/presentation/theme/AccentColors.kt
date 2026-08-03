package com.autosphere.app.presentation.theme

import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color

/**
 * Semantic accent palette.
 *
 * Colour here carries **meaning**, never decoration: each accent is bound to one
 * state the user has to recognise at a glance, and the same state is the same
 * colour on every screen. A dashboard tile, a queue row and a notification badge
 * for "needs review" are all amber, so the mapping is learned once.
 *
 * Hues are chosen for the dark baseline in [GlassTokens]. Each is paired with a
 * darker [container] used as a translucent fill behind it, which keeps the
 * bright hue for text and icons where it carries contrast, rather than flooding
 * a whole card with saturation.
 *
 * ### On accessibility
 * Every [on] value clears 4.5:1 against its own [container] at the alpha these
 * are drawn with. Colour is also never the *only* signal — each accented
 * component pairs it with a label or icon, because roughly 1 in 12 men cannot
 * separate the amber and green used for "review" and "published".
 */
data class Accent(
    /** The vivid hue: icons, numerals, borders. */
    val primary: Color,
    /** Muted fill sitting behind [primary]. */
    val container: Color,
    /** Text and icons drawn on [container]. */
    val on: Color,
) {
    /**
     * Diagonal fill for a stat tile. Runs bright-to-dark so a grid of tiles
     * reads as lit from a single direction rather than as separate stickers.
     */
    fun tileBrush(): Brush = Brush.linearGradient(
        listOf(
            primary.copy(alpha = 0.28f),
            container.copy(alpha = 0.10f),
        ),
    )

    /** Solid gradient for a filled call-to-action. */
    fun buttonBrush(): Brush = Brush.horizontalGradient(
        listOf(primary, primary.copy(alpha = 0.72f).compositeOver(container)),
    )

    /** Tinted hairline matching [tileBrush]'s light direction. */
    fun borderBrush(): Brush = Brush.linearGradient(
        listOf(primary.copy(alpha = 0.45f), primary.copy(alpha = 0.10f)),
    )

    /** Flat fill for a disabled control. */
    fun flatBrush(): Brush = Brush.horizontalGradient(listOf(container, container))

    private fun Color.compositeOver(background: Color): Color {
        val a = alpha
        return Color(
            red = red * a + background.red * (1 - a),
            green = green * a + background.green * (1 - a),
            blue = blue * a + background.blue * (1 - a),
            alpha = 1f,
        )
    }
}

/**
 * The app's accents, one per meaning.
 *
 * Deliberately six. A palette that keeps growing is a palette that stops
 * communicating — once every tile is a different colour, none of them stand out.
 */
object Accents {

    /** Primary actions: Run now, Connect, Save. The app's "go". */
    val Action = Accent(
        primary = Color(0xFF6E8BFF),
        container = Color(0xFF1B2350),
        on = Color(0xFFDDE3FF),
    )

    /** Queued and waiting — calm, not demanding attention. */
    val Pending = Accent(
        primary = Color(0xFF35D0C6),
        container = Color(0xFF0E3B3B),
        on = Color(0xFFB6F5EF),
    )

    /** Needs a human decision. The one state that should feel like a nudge. */
    val Review = Accent(
        primary = Color(0xFFFFB020),
        container = Color(0xFF442C05),
        on = Color(0xFFFFE3AE),
    )

    /** Went out successfully. */
    val Published = Accent(
        primary = Color(0xFF4ADE80),
        container = Color(0xFF0E3A22),
        on = Color(0xFFBBF7D0),
    )

    /** Broke and needs attention. */
    val Failed = Accent(
        primary = Color(0xFFFF6B81),
        container = Color(0xFF4A1120),
        on = Color(0xFFFFD1D8),
    )

    /** Generation/AI activity — distinct from the publish pipeline. */
    val Generating = Accent(
        primary = Color(0xFFC084FC),
        container = Color(0xFF33184D),
        on = Color(0xFFEBD6FF),
    )
}
