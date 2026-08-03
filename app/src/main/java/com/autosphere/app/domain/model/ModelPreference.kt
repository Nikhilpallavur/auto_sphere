package com.autosphere.app.domain.model

/**
 * Picks the best model from the list a provider actually reports.
 *
 * Hardcoded model ids go stale — this app already shipped `gemini-1.5-*` as a
 * default and had it retired underneath it, then `gemini-2.5-flash`, which was
 * behind again within months. Naming a newer id here would only reset that
 * clock. Instead the default is *resolved* from whatever the user's own key
 * returns, so a newer Gemini or GPT release is picked up with no code change and
 * no release.
 *
 * Ranking, in order:
 *  1. Highest version number parsed from the id (`gemini-2.5` < `gemini-3.5`).
 *     Compared numerically, so `gemini-10` correctly beats `gemini-9` — the
 *     alphabetical sort the model list arrives in does not.
 *  2. The preferred tier for the task ([Tier]).
 *  3. Stable over dated, preview and experimental builds.
 *
 * Ids that cannot be parsed sort last but stay selectable, so an unrecognised
 * naming scheme degrades to "usable" rather than "invisible".
 */
object ModelPreference {

    /**
     * Capability tier, cheapest first.
     *
     * Captions are two short lines, so [FAST] is the right default: the heavier
     * tiers cost more per call for output the user cannot tell apart. [CAPABLE]
     * exists for callers doing genuine reasoning work.
     */
    enum class Tier(internal val keywords: List<String>) {
        FAST(listOf("flash", "mini", "haiku", "turbo", "lite", "small")),
        CAPABLE(listOf("pro", "opus", "sonnet", "ultra", "large", "max")),
    }

    /** Never auto-selected: not general text models, whatever their version. */
    private val EXCLUDED = listOf(
        "embedding", "embed", "aqa", "tts", "whisper", "imagen", "image",
        "vision", "moderation", "rerank", "audio", "realtime", "search",
    )

    /** Markers of a non-stable build, preferred only when nothing else fits. */
    private val UNSTABLE = listOf("preview", "exp", "experimental", "beta", "alpha", "rc")

    /**
     * Best model in [available] for [tier], or null when none is usable.
     *
     * @param available ids exactly as the provider reported them.
     * @param fallback returned when nothing survives filtering — normally the
     *        provider's compiled-in default, so behaviour never degrades below
     *        what a hardcoded id would have given.
     */
    fun best(
        available: List<String>,
        tier: Tier = Tier.FAST,
        fallback: String? = null,
    ): String? {
        val usable = available
            .map { it.substringAfterLast('/') } // Gemini returns "models/<id>".
            .filterNot(::isExcluded)

        if (usable.isEmpty()) return fallback

        return usable.maxWithOrNull(
            compareBy<String> { versionOf(it) }
                .thenBy { if (matchesTier(it, tier)) 1 else 0 }
                .thenBy { if (isUnstable(it)) 0 else 1 }
                // Shorter ids tend to be the stable alias ("gemini-3.5-flash")
                // rather than a pinned snapshot ("gemini-3.5-flash-preview-0114").
                .thenBy { -it.length },
        ) ?: fallback
    }

    /**
     * Numeric version parsed from an id, or -1.0 when absent.
     *
     * Handles `gemini-2.5-flash`, `gpt-4o-mini` and `moonshot-v1-8k` alike by
     * taking the first number that follows a separator. Deliberately ignores
     * trailing context-window sizes such as the `8k` above, which are not
     * versions and would otherwise dominate the ordering.
     */
    internal fun versionOf(id: String): Double {
        val match = VERSION.find(id.lowercase()) ?: return -1.0
        val major = match.groupValues[1].toIntOrNull() ?: return -1.0
        val minor = match.groupValues[2].toIntOrNull() ?: 0
        return major + minor / 100.0
    }

    /**
     * Tier match on whole tokens, never raw substrings.
     *
     * `"gemini".contains("mini")` is true — so substring matching quietly
     * classified *every* Gemini model as the fast tier, the tier comparison
     * always tied, and the ranking fell through to a tiebreak that picked `pro`
     * for caption work. Splitting on separators is what makes "mini" match
     * `gpt-4o-mini` but not `gemini-3.5-pro`.
     */
    private fun matchesTier(id: String, tier: Tier): Boolean {
        val tokens = id.lowercase().split(*SEPARATORS).toSet()
        return tier.keywords.any { it in tokens }
    }

    /**
     * Substring match, deliberately unlike [matchesTier].
     *
     * The asymmetry is intentional: mis-ranking a model is cosmetic, but
     * auto-selecting an embedding or image endpoint as the caption model breaks
     * generation outright. Here a false positive only costs us a candidate,
     * so the looser test is the safer one — it still catches ids like
     * `textembedding-gecko` where the term is not a separate token.
     */
    private fun isExcluded(id: String): Boolean =
        EXCLUDED.any { id.contains(it, ignoreCase = true) }

    private fun isUnstable(id: String): Boolean {
        val tokens = id.lowercase().split(*SEPARATORS).toSet()
        return UNSTABLE.any { it in tokens }
    }

    private val SEPARATORS = charArrayOf('-', '_', '.', '/', ':', '@')

    /** `-<major>[.<minor>]`, optionally prefixed by `v`, not followed by `k`. */
    private val VERSION = Regex("""[-_]v?(\d+)(?:\.(\d+))?(?![\dk])""")
}
