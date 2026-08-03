package com.autosphere.app.presentation.theme

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role

/**
 * Tactile feedback for glass surfaces: spring press-scale and haptics.
 *
 * The glass system replaces Material's ripple with a scale response. A ripple
 * needs an opaque surface to spread across; on a translucent card it smears the
 * background through the fill and muddies the edge. Scale reads correctly at any
 * translucency and is what makes a large bento tile feel like a single physical
 * object rather than a region with a link in it.
 */

/**
 * Springs the composable down to [pressedScale] while [interactionSource] is
 * pressed.
 *
 * Pair with `indication = null` on the click modifier, or the ripple and the
 * scale will fight each other.
 */
@Composable
fun Modifier.pressScale(
    interactionSource: InteractionSource,
    pressedScale: Float = GlassTokens.PressedScale,
): Modifier {
    val pressed by interactionSource.collectIsPressedAsState()
    val scale = animateFloatAsState(
        targetValue = if (pressed) pressedScale else 1f,
        animationSpec = GlassTokens.PressSpring,
        label = "glassPressScale",
    )

    // `scale.value` is read inside the lambda so the animation reruns the layer
    // block only — it never invalidates composition or layout.
    return this.graphicsLayer {
        scaleX = scale.value
        scaleY = scale.value
    }
}

/**
 * Clickable glass surface: spring press-scale plus a light haptic tick, with
 * the ripple suppressed.
 *
 * Use this for tiles, pills and chips. Keep the standard `clickable`/`Button`
 * for anything sitting on an opaque Material surface, where the ripple is still
 * the right affordance.
 *
 * @param haptic set false for high-frequency or repeated presses (a stepper,
 *        a scrubber) where a tick per press becomes noise.
 * @param onClickLabel accessibility description of the action, e.g. "switch
 *        account". Announced by TalkBack in place of the generic "double tap to
 *        activate".
 */
@Composable
fun Modifier.glassClickable(
    onClick: () -> Unit,
    enabled: Boolean = true,
    haptic: Boolean = true,
    role: Role? = null,
    onClickLabel: String? = null,
    pressedScale: Float = GlassTokens.PressedScale,
): Modifier {
    val interactionSource = remember { MutableInteractionSource() }
    val haptics = rememberHaptics()

    return this
        .pressScale(interactionSource, pressedScale)
        .clickable(
            interactionSource = interactionSource,
            indication = null,
            enabled = enabled,
            onClickLabel = onClickLabel,
            role = role,
        ) {
            if (haptic) haptics.tick()
            onClick()
        }
}

/**
 * Named haptic vocabulary.
 *
 * Wrapping [HapticFeedback] keeps the mapping from *intent* ("this was
 * confirmed") to *constant* in one place. Call sites that say
 * `HapticFeedbackType.LongPress` for an account switch drift out of sync the
 * moment the intensity is retuned.
 */
@Stable
class AutoSphereHaptics(private val haptics: HapticFeedback) {

    /** Light tick: toggles, tab changes, chip selection, key auto-paste. */
    fun tick() = haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)

    /** Heavier confirm: account switch, connect succeeded, publish committed. */
    fun confirm() = haptics.performHapticFeedback(HapticFeedbackType.LongPress)
}

/** Remembers the [AutoSphereHaptics] vocabulary for the current composition. */
@Composable
fun rememberHaptics(): AutoSphereHaptics {
    val haptics = LocalHapticFeedback.current
    return remember(haptics) { AutoSphereHaptics(haptics) }
}
