package com.autosphere.app.domain.model

/** Which AI backend generates content. */
enum class AiProvider(val displayName: String) {
    OPENAI("OpenAI"),
    REPLICATE("Replicate"),
}

/**
 * User-controlled automation behaviour.
 *
 * @property enabled master switch. When false the periodic Worker is cancelled
 *   outright rather than left running as a no-op, so it costs zero battery.
 * @property requireApproval when true, generated content stops at
 *   [PromptStatus.AWAITING_APPROVAL] and notifies the user instead of
 *   publishing. This is the default: auto-publishing an unreviewed AI caption to
 *   a real audience is not something to opt users into silently.
 * @property checkIntervalMinutes how often the queue is inspected. WorkManager
 *   clamps periodic work to a 15-minute minimum regardless of what is set here.
 * @property dailyPostLimit user-facing cap, additionally bounded by Instagram's
 *   hard limit of 50 published posts per rolling 24 hours.
 */
data class AutomationSettings(
    val enabled: Boolean = false,
    val requireApproval: Boolean = true,
    val checkIntervalMinutes: Long = 60,
    val dailyPostLimit: Int = 5,
    val aiProvider: AiProvider = AiProvider.OPENAI,
    val textModel: String = "gpt-4o-mini",
    val imageModel: String = "dall-e-3",
) {
    companion object {
        /** WorkManager will not run periodic work more often than this. */
        const val MIN_INTERVAL_MINUTES = 15L
    }
}
