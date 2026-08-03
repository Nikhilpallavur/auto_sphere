package com.autosphere.app.presentation.theme

import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color

/**
 * Third-party brand colours.
 *
 * Kept out of the Material colour scheme deliberately: these are fixed by Meta's
 * brand guidelines and must look identical in light and dark themes. Running
 * them through `MaterialTheme.colorScheme` — or letting Material You tint them —
 * would produce an off-brand blue that Meta's review process can flag.
 */
object BrandColors {

    /** Facebook Blue, per Meta's brand resource centre. */
    val FacebookBlue = Color(0xFF1877F2)
    val FacebookOnBlue = Color(0xFFFFFFFF)

    /** Instagram's brand gradient, warm-to-cool across the diagonal. */
    val InstagramGradient = listOf(
        Color(0xFFF58529),
        Color(0xFFDD2A7B),
        Color(0xFF8134AF),
        Color(0xFF515BD4),
    )
    val InstagramOnGradient = Color(0xFFFFFFFF)

    fun instagramBrush(): Brush = Brush.horizontalGradient(InstagramGradient)
}
