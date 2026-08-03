package com.autosphere.app.domain.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * The ranking that replaces hardcoded model defaults. Worth pinning: the whole
 * point is that it keeps working for model ids that do not exist yet.
 */
class ModelPreferenceTest {

    @Test
    fun `picks the highest version`() {
        val best = ModelPreference.best(
            listOf("gemini-1.5-flash", "gemini-2.5-flash", "gemini-3.5-flash"),
        )
        assertEquals("gemini-3.5-flash", best)
    }

    @Test
    fun `compares versions numerically, not alphabetically`() {
        // The provider returns these sorted as strings, where "gemini-10" lands
        // before "gemini-9". Sorting on the raw list would pick the older model.
        val best = ModelPreference.best(listOf("gemini-9.0-flash", "gemini-10.0-flash"))
        assertEquals("gemini-10.0-flash", best)
    }

    @Test
    fun `prefers the fast tier for captions and the capable tier on request`() {
        val models = listOf("gemini-3.5-pro", "gemini-3.5-flash")

        assertEquals(
            "gemini-3.5-flash",
            ModelPreference.best(models, tier = ModelPreference.Tier.FAST),
        )
        assertEquals(
            "gemini-3.5-pro",
            ModelPreference.best(models, tier = ModelPreference.Tier.CAPABLE),
        )
    }

    @Test
    fun `does not match a tier keyword inside a longer word`() {
        // "gemini" contains "mini". Substring matching classified every Gemini
        // model as the fast tier, which made the tier comparison a no-op and
        // silently handed caption work to the pro model.
        assertEquals(
            "gemini-3.5-flash",
            ModelPreference.best(
                listOf("gemini-3.5-pro", "gemini-3.5-flash"),
                tier = ModelPreference.Tier.FAST,
            ),
        )
        // The same keyword must still match when it is a real token.
        assertEquals(
            "gpt-4o-mini",
            ModelPreference.best(
                listOf("gpt-4o", "gpt-4o-mini"),
                tier = ModelPreference.Tier.FAST,
            ),
        )
    }

    @Test
    fun `prefers stable over preview at the same version`() {
        val best = ModelPreference.best(
            listOf("gemini-3.5-flash-preview-0114", "gemini-3.5-flash"),
        )
        assertEquals("gemini-3.5-flash", best)
    }

    @Test
    fun `excludes models that are not general text models`() {
        val best = ModelPreference.best(
            listOf("text-embedding-004", "imagen-3.0-generate", "gemini-2.5-flash"),
        )
        assertEquals("gemini-2.5-flash", best)
    }

    @Test
    fun `strips the models prefix Gemini returns`() {
        val best = ModelPreference.best(listOf("models/gemini-3.5-flash"))
        assertEquals("gemini-3.5-flash", best)
    }

    @Test
    fun `falls back when nothing is usable`() {
        assertEquals(
            "gemini-2.5-flash",
            ModelPreference.best(listOf("text-embedding-004"), fallback = "gemini-2.5-flash"),
        )
        assertNull(ModelPreference.best(emptyList()))
    }

    @Test
    fun `does not mistake a context window for a version`() {
        // "8k" is a context size. Reading it as version 8 would rank this above
        // every real model.
        assertTrue(
            "moonshot-v1-8k should parse as v1",
            ModelPreference.versionOf("moonshot-v1-8k") < 2.0,
        )
        assertEquals("moonshot-v2-8k", ModelPreference.best(listOf("moonshot-v1-8k", "moonshot-v2-8k")))
    }

    @Test
    fun `handles OpenAI style ids`() {
        assertEquals(
            "gpt-5-mini",
            ModelPreference.best(listOf("gpt-4o-mini", "gpt-5-mini")),
        )
    }
}
