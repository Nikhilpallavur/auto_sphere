package com.autosphere.app.domain.model

/**
 * The AI backends AutoSphere can talk to.
 *
 * Everything a provider needs is declared here rather than scattered across the
 * UI and the network layer: the console URL powers the "Get API Key" Custom Tab,
 * the default base URL powers the Retrofit client factory, and [supportsImages]
 * lets the queue processor fail fast with a clear message instead of calling an
 * endpoint that does not exist.
 *
 * @property keyConsoleUrl official page where the user creates a key. Null for
 *   [CUSTOM], which is typically a self-hosted Ollama with no key at all.
 * @property requiresApiKey false for [CUSTOM] so local Ollama works with an
 *   empty key field.
 */
enum class AiProviderType(
    val displayName: String,
    val defaultBaseUrl: String?,
    val keyConsoleUrl: String?,
    val defaultTextModel: String,
    val defaultImageModel: String?,
    val supportsImages: Boolean,
    val requiresApiKey: Boolean = true,
) {
    /**
     * Captions only.
     *
     * Imagen returns **base64 image bytes**, and Instagram's Content Publishing
     * API fetches media from a public URL rather than accepting an upload — so a
     * Gemini image cannot be published without somewhere to host it, which is
     * precisely the backend this app does not have. Declaring that here (rather
     * than only failing at generation time) is what makes Settings hide the
     * image-model row and warn up front.
     */
    GEMINI(
        displayName = "Google Gemini",
        defaultBaseUrl = "https://generativelanguage.googleapis.com/",
        keyConsoleUrl = "https://aistudio.google.com/app/apikey",
        // Model ids churn — Gemini 1.5 was retired out from under this default.
        // Settings can pull the live list from the user's own key, which is the
        // only reliable source.
        defaultTextModel = "gemini-2.5-flash",
        defaultImageModel = null,
        supportsImages = false,
    ),

    OPENAI(
        displayName = "OpenAI",
        defaultBaseUrl = "https://api.openai.com/",
        keyConsoleUrl = "https://platform.openai.com/api-keys",
        defaultTextModel = "gpt-4o-mini",
        defaultImageModel = "dall-e-3",
        supportsImages = true,
    ),

    /**
     * Moonshot exposes an OpenAI-compatible surface, so it reuses the OpenAI
     * request/response shapes with a different base URL. It has no image model,
     * which means accounts on Kimi can only produce text posts.
     */
    KIMI(
        displayName = "Kimi (Moonshot)",
        defaultBaseUrl = "https://api.moonshot.cn/",
        keyConsoleUrl = "https://platform.moonshot.cn/console/api-keys",
        defaultTextModel = "moonshot-v1-8k",
        defaultImageModel = null,
        supportsImages = false,
    ),

    /** Any other OpenAI-compatible endpoint, including a local Ollama server. */
    CUSTOM(
        displayName = "Custom / Ollama",
        defaultBaseUrl = null,
        keyConsoleUrl = null,
        defaultTextModel = "llama3.1",
        defaultImageModel = null,
        supportsImages = false,
        requiresApiKey = false,
    );

    companion object {
        /** Tolerant lookup — a stored name that no longer exists degrades to OpenAI. */
        fun fromName(name: String?): AiProviderType =
            entries.firstOrNull { it.name.equals(name, ignoreCase = true) } ?: OPENAI
    }
}
