package com.autosphere.app.data.remote.ai

import com.autosphere.app.core.common.AppError
import com.autosphere.app.core.common.AppResult
import com.autosphere.app.core.common.flatMap
import com.autosphere.app.core.common.map
import com.autosphere.app.data.remote.apiCall
import com.autosphere.app.domain.model.AiProviderType
import com.autosphere.app.domain.model.AutomationConfig
import com.autosphere.app.domain.repository.AiProvider
import com.autosphere.app.domain.repository.GeneratedMedia
import java.time.Duration
import java.time.Instant

/**
 * Serves every provider that speaks the OpenAI REST dialect: **OpenAI**, **Kimi
 * (Moonshot)** and **Custom / Ollama**.
 *
 * One implementation rather than three because the wire format is identical; the
 * differences are the base URL, whether a key is required, and whether image
 * generation exists at all — all of which come from [AiProviderType] and the
 * config, not from separate code paths.
 */
class OpenAiCompatibleProvider(
    override val type: AiProviderType,
    private val api: OpenAiCompatibleApi,
    private val config: AutomationConfig,
    private val apiKey: String?,
) : AiProvider {

    private val baseUrl: String = (config.effectiveBaseUrl ?: "").trimEnd('/')

    override suspend fun generateCaption(
        instruction: String,
        tone: String?,
        maxCharacters: Int,
    ): AppResult<String> {
        validateSetup()?.let { return AppResult.Failure(it) }

        val system = buildString {
            append("You write social media captions. ")
            append("Return only the caption text — no preamble, no quotation marks, ")
            append("no markdown, and never mention that you are an AI. ")
            append("Stay under $maxCharacters characters. ")
            if (!tone.isNullOrBlank()) append(tone)
        }

        return apiCall("generate caption (${type.displayName})") {
            api.chatCompletion(
                url = "$baseUrl/v1/chat/completions",
                bearer = bearer(),
                request = ChatRequestDto(
                    model = config.textModel,
                    messages = listOf(
                        ChatMessageDto(role = "system", content = system),
                        ChatMessageDto(role = "user", content = instruction),
                    ),
                    maxCompletionTokens = 400,
                ),
            )
        }.flatMap { response ->
            val caption = response.choices.firstOrNull()?.message?.content?.trim()
            if (caption.isNullOrBlank()) {
                AppResult.Failure(AppError.Remote("${type.displayName} returned an empty caption."))
            } else {
                AppResult.Success(caption.take(maxCharacters))
            }
        }
    }

    override suspend fun generateImage(prompt: String): AppResult<GeneratedMedia> {
        validateSetup()?.let { return AppResult.Failure(it) }

        if (!type.supportsImages) {
            return AppResult.Failure(
                AppError.Validation(
                    "${type.displayName} cannot generate images. Switch this account to OpenAI, " +
                        "or set its posts to text-only.",
                ),
            )
        }

        return apiCall("generate image (${type.displayName})") {
            api.generateImage(
                url = "$baseUrl/v1/images/generations",
                bearer = bearer(),
                request = ImageRequestDto(model = config.imageModel, prompt = prompt),
            )
        }.flatMap { response ->
            val url = response.data.firstOrNull()?.url
            if (url.isNullOrBlank()) {
                AppResult.Failure(AppError.Remote("${type.displayName} returned no image."))
            } else {
                AppResult.Success(
                    GeneratedMedia(
                        url = url,
                        // Provider-hosted URLs lapse after roughly an hour, and
                        // Instagram fetches the image itself — so we record an
                        // expiry slightly inside that window and refuse to
                        // publish past it.
                        expiresAt = Instant.now().plus(HOSTED_URL_LIFETIME),
                    ),
                )
            }
        }
    }

    override suspend fun validateApiKey(): AppResult<Unit> {
        validateSetup()?.let { return AppResult.Failure(it) }

        return apiCall("validate key (${type.displayName})") {
            api.listModels(url = "$baseUrl/v1/models", bearer = bearer())
        }.map { }
    }

    override suspend fun listTextModels(): AppResult<List<String>> {
        validateSetup()?.let { return AppResult.Failure(it) }

        return apiCall("list models (${type.displayName})") {
            api.listModels(url = "$baseUrl/v1/models", bearer = bearer())
        }.map { response ->
            response.data
                .map { it.id }
                // Image and audio models share this list; they cannot write
                // captions, so filtering keeps the picker honest.
                .filterNot { id -> IMAGE_OR_AUDIO_HINTS.any { id.contains(it, ignoreCase = true) } }
                .sorted()
        }
    }

    /** Returns the reason this provider cannot run, or null when it is usable. */
    private fun validateSetup(): AppError? = when {
        baseUrl.isBlank() -> AppError.Validation(
            userMessage = "Set a base URL for ${type.displayName} in Settings.",
            field = "customBaseUrl",
        )

        type.requiresApiKey && apiKey.isNullOrBlank() -> AppError.Validation(
            userMessage = "Add your ${type.displayName} API key in Settings.",
            field = "apiKey",
        )

        else -> null
    }

    /**
     * Ollama ignores auth entirely but Retrofit will not send a null header, so
     * an empty bearer is used when no key is configured.
     */
    private fun bearer(): String = apiKey?.takeIf { it.isNotBlank() }?.let { "Bearer $it" } ?: ""

    private companion object {
        val HOSTED_URL_LIFETIME: Duration = Duration.ofMinutes(50)

        val IMAGE_OR_AUDIO_HINTS = listOf(
            "dall-e", "whisper", "tts", "embedding", "moderation", "image",
        )
    }
}
