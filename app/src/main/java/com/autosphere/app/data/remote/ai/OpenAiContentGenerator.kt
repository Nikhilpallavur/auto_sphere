package com.autosphere.app.data.remote.ai

import com.autosphere.app.core.common.AppError
import com.autosphere.app.core.common.AppResult
import com.autosphere.app.core.common.flatMap
import com.autosphere.app.core.common.map
import com.autosphere.app.domain.repository.ContentGenerator
import com.autosphere.app.domain.repository.CredentialsRepository
import com.autosphere.app.domain.repository.GeneratedMedia
import com.autosphere.app.domain.repository.SettingsRepository
import com.autosphere.app.data.remote.apiCall
import java.time.Duration
import java.time.Instant
import javax.inject.Inject
import javax.inject.Singleton

/**
 * [ContentGenerator] backed by OpenAI.
 *
 * The user supplies their own API key, so every call bills their account
 * directly — which is what keeps AutoSphere's infrastructure cost at zero.
 */
@Singleton
class OpenAiContentGenerator @Inject constructor(
    private val api: OpenAiApi,
    private val credentials: CredentialsRepository,
    private val settings: SettingsRepository,
) : ContentGenerator {

    override suspend fun generateCaption(
        instruction: String,
        tone: String?,
        maxCharacters: Int,
    ): AppResult<String> {
        val bearer = bearerOrNull() ?: return missingKey()
        val model = settings.getSettings().textModel

        val system = buildString {
            append("You write social media captions. ")
            append("Return only the caption text — no preamble, no quotation marks, ")
            append("no markdown, and never mention that you are an AI. ")
            append("Stay under $maxCharacters characters. ")
            if (!tone.isNullOrBlank()) append(tone)
        }

        return apiCall("generate caption") {
            api.chatCompletion(
                bearer = bearer,
                request = ChatRequestDto(
                    model = model,
                    messages = listOf(
                        ChatMessageDto(role = "system", content = system),
                        ChatMessageDto(role = "user", content = instruction),
                    ),
                    // Captions are short; capping tokens bounds the user's spend.
                    maxCompletionTokens = 400,
                ),
            )
        }.flatMap { response ->
            val caption = response.choices.firstOrNull()?.message?.content?.trim()
            if (caption.isNullOrBlank()) {
                AppResult.Failure(AppError.Remote("The model returned an empty caption."))
            } else {
                AppResult.Success(caption.take(maxCharacters))
            }
        }
    }

    override suspend fun generateImage(prompt: String): AppResult<GeneratedMedia> {
        val bearer = bearerOrNull() ?: return missingKey()
        val model = settings.getSettings().imageModel

        return apiCall("generate image") {
            api.generateImage(
                bearer = bearer,
                request = ImageRequestDto(model = model, prompt = prompt),
            )
        }.flatMap { response ->
            val url = response.data.firstOrNull()?.url
            if (url.isNullOrBlank()) {
                AppResult.Failure(AppError.Remote("The model returned no image."))
            } else {
                AppResult.Success(
                    GeneratedMedia(
                        url = url,
                        // OpenAI-hosted image URLs stop resolving after about an
                        // hour. We record a slightly earlier expiry so a publish
                        // is never attempted against a URL that dies mid-fetch
                        // on Instagram's side.
                        expiresAt = Instant.now().plus(HOSTED_URL_LIFETIME),
                    ),
                )
            }
        }
    }

    override suspend fun validateApiKey(): AppResult<Unit> {
        val bearer = bearerOrNull() ?: return missingKey()
        return apiCall("validate API key") { api.listModels(bearer) }.map { }
    }

    private suspend fun bearerOrNull(): String? =
        credentials.getAiApiKey()?.takeIf { it.isNotBlank() }?.let { "Bearer $it" }

    private fun <T> missingKey(): AppResult<T> = AppResult.Failure(
        AppError.Validation(
            userMessage = "Add your OpenAI API key in Settings before generating content.",
            field = "aiApiKey",
        ),
    )

    private companion object {
        /** Deliberately shorter than OpenAI's ~60 minute URL lifetime. */
        val HOSTED_URL_LIFETIME: Duration = Duration.ofMinutes(50)
    }
}
