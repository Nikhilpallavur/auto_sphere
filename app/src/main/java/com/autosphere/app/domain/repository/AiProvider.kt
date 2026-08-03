package com.autosphere.app.domain.repository

import com.autosphere.app.core.common.AppResult
import com.autosphere.app.domain.model.AiProviderType
import com.autosphere.app.domain.model.AutomationConfig

/**
 * One AI backend, resolved for one scope (an account, or the global default).
 *
 * Instances are **not** singletons: each carries the config and credential of
 * the scope it was created for, which is what lets two accounts run different
 * providers with different keys in the same background pass.
 */
interface AiProvider {

    val type: AiProviderType

    /**
     * Writes a caption.
     *
     * @param tone theme voice guidance, applied as a system instruction.
     * @param maxCharacters Instagram truncates captions at 2,200.
     */
    suspend fun generateCaption(
        instruction: String,
        tone: String? = null,
        maxCharacters: Int = 2_200,
    ): AppResult<String>

    /**
     * Generates an image and returns a **publicly reachable HTTPS URL**.
     *
     * That return type is the whole constraint of this app: Instagram fetches
     * media from a URL rather than accepting an upload, so a provider that
     * returns raw bytes or base64 cannot publish without somewhere to host them.
     * Providers where [AiProviderType.supportsImages] is false fail here with a
     * clear message instead of pretending.
     */
    suspend fun generateImage(prompt: String): AppResult<GeneratedMedia>

    /** Cheap authenticated round-trip used to validate a pasted API key. */
    suspend fun validateApiKey(): AppResult<Unit>

    /**
     * Model ids this key can actually use for text generation.
     *
     * Exists because hardcoded model names rot: providers retire them on their
     * own schedule, and the failure surfaces as an opaque *"model not found"*
     * hours later inside a background pass. Asking the provider means the app is
     * never wrong about what is available to this particular key.
     */
    suspend fun listTextModels(): AppResult<List<String>>
}

/**
 * Builds an [AiProvider] from a resolved configuration.
 *
 * Adding a provider means adding an enum constant and one branch here — no
 * caller changes, because everything downstream depends only on [AiProvider].
 */
interface AiProviderFactory {

    /**
     * @param apiKey the decrypted credential for this scope. May be null for
     *   providers where [AiProviderType.requiresApiKey] is false (local Ollama).
     */
    fun create(config: AutomationConfig, apiKey: String?): AiProvider
}
