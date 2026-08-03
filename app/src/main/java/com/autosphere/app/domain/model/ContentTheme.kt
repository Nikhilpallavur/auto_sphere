package com.autosphere.app.domain.model

/**
 * A content theme — a reusable style wrapper applied to every prompt tagged with
 * it.
 *
 * Themes do not store prompts themselves. Selecting a theme seeds the queue from
 * a bundled asset file, after which the generated [PromptItem]s are ordinary,
 * fully editable queue rows. That keeps "built-in" and "imported" content on
 * exactly one code path.
 *
 * @property styleSuffix appended to every media prompt using this theme, e.g.
 *   "anime key visual, cel shaded, vibrant colours". This is what makes an
 *   account look visually consistent across hundreds of auto-generated posts.
 * @property captionTone prepended to the caption instruction to fix the voice.
 * @property isBuiltIn built-in themes ship with the APK and cannot be deleted,
 *   only copied.
 */
data class ContentTheme(
    val id: String,
    val name: String,
    val description: String,
    val styleSuffix: String,
    val captionTone: String,
    val defaultHashtags: List<String> = emptyList(),
    val isBuiltIn: Boolean = false,
) {
    /** Builds the final image prompt for a queue item using this theme. */
    fun applyToMediaPrompt(prompt: String): String =
        if (styleSuffix.isBlank()) prompt else "$prompt, $styleSuffix"

    /** Builds the final caption instruction for a queue item using this theme. */
    fun applyToCaptionPrompt(prompt: String): String =
        if (captionTone.isBlank()) prompt else "$captionTone\n\n$prompt"
}
