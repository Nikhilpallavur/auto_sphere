package com.autosphere.app.domain.model

import java.time.LocalTime

/**
 * The daily window during which publishing is allowed.
 *
 * Stored as minutes-from-midnight rather than a formatted string so SQL and
 * Kotlin can both compare it directly — `"21:00"` sorts fine but `"9:00"` does
 * not, and a String cannot express a window that crosses midnight.
 */
data class PostingWindow(
    val startMinutes: Int = 9 * 60,
    val endMinutes: Int = 21 * 60,
) {
    /**
     * True when [time] falls inside the window.
     *
     * Handles windows that wrap past midnight (22:00 → 02:00), which is a real
     * case for accounts targeting a different timezone's audience.
     */
    fun contains(time: LocalTime): Boolean {
        val minutes = time.hour * 60 + time.minute
        return if (startMinutes <= endMinutes) {
            minutes in startMinutes..endMinutes
        } else {
            minutes >= startMinutes || minutes <= endMinutes
        }
    }

    fun format(): String = "${format(startMinutes)} – ${format(endMinutes)}"

    private fun format(minutes: Int): String =
        "%02d:%02d".format((minutes / 60) % 24, minutes % 60)

    companion object {
        val DEFAULT = PostingWindow()

        fun ofHours(startHour: Int, endHour: Int) =
            PostingWindow(startHour * 60, endHour * 60)
    }
}

/**
 * Automation configuration.
 *
 * The same shape backs both `GlobalConfigEntity` and `AccountConfigEntity` —
 * one model, two rows — so the resolution step ("does this account override the
 * global setup?") is a straight substitution with no field-by-field merging and
 * no chance of the two drifting apart.
 *
 * @property apiKeyAlias key under which this scope's AI credential is stored in
 *   [com.autosphere.app.data.local.prefs.SecureStorage]. Each account can hold
 *   its own key for the same provider.
 * @property generationTimeMinutes minutes-from-midnight at which content is
 *   generated ahead of posting. Generating early means an expired media URL is
 *   discovered while there is still time to regenerate.
 */
data class AutomationConfig(
    val provider: AiProviderType = AiProviderType.OPENAI,
    val apiKeyAlias: String = "",
    val customBaseUrl: String? = null,
    val textModel: String = AiProviderType.OPENAI.defaultTextModel,
    val imageModel: String = AiProviderType.OPENAI.defaultImageModel.orEmpty(),
    val generationTimeMinutes: Int = 8 * 60,
    val postingWindow: PostingWindow = PostingWindow.DEFAULT,
    val autoPostEnabled: Boolean = false,
    val customThemeTag: String? = null,
    val checkIntervalMinutes: Long = 60,
    val dailyPostLimit: Int = 5,
) {
    /** Base URL for the Retrofit client, falling back to the provider default. */
    val effectiveBaseUrl: String?
        get() = customBaseUrl?.takeIf { it.isNotBlank() } ?: provider.defaultBaseUrl
}

/**
 * An account paired with the configuration that actually applies to it.
 *
 * Produced by `ConfigRepository.resolveFor(accountId)` and consumed by the
 * WorkManager pass, so the worker never has to know whether the values came from
 * the global row or an override.
 */
data class ResolvedAccountConfig(
    val account: SocialAccount,
    val config: AutomationConfig,
    /** True when [config] came from the account's own override row. */
    val isCustom: Boolean,
)
