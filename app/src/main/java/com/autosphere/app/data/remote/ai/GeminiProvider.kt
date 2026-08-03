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

/**
 * Google Gemini.
 *
 * Captions only. Imagen returns **base64 image bytes**, not a hosted URL, and
 * Instagram's Content Publishing API fetches media from a URL rather than
 * accepting an upload — so a Gemini image cannot be published without somewhere
 * to host it, which is exactly the backend this app does not have. Rather than
 * generate an image the pipeline would then fail to publish (after billing the
 * user for it), [generateImage] declines up front with an explanation.
 */
class GeminiProvider(
    private val api: GeminiApi,
    private val config: AutomationConfig,
    private val apiKey: String?,
) : AiProvider {

    override val type: AiProviderType = AiProviderType.GEMINI

    private val baseUrl: String =
        (config.effectiveBaseUrl ?: AiProviderType.GEMINI.defaultBaseUrl.orEmpty()).trimEnd('/')

    override suspend fun generateCaption(
        instruction: String,
        tone: String?,
        maxCharacters: Int,
    ): AppResult<String> {
        val key = apiKey?.takeIf { it.isNotBlank() }
            ?: return AppResult.Failure(
                AppError.Validation(
                    userMessage = "Add your Google Gemini API key in Settings.",
                    field = "apiKey",
                ),
            )

        val system = buildString {
            append("You write social media captions. ")
            append("Return only the caption text — no preamble, no quotation marks, ")
            append("no markdown, and never mention that you are an AI. ")
            append("Stay under $maxCharacters characters. ")
            if (!tone.isNullOrBlank()) append(tone)
        }

        return apiCall("generate caption (Gemini)") {
            api.generateContent(
                // Gemini authenticates with a query parameter, not a header.
                url = "$baseUrl/v1beta/models/${config.textModel}:generateContent?key=$key",
                request = GeminiRequestDto(
                    contents = listOf(
                        GeminiContentDto(
                            role = "user",
                            parts = listOf(GeminiPartDto(instruction)),
                        ),
                    ),
                    systemInstruction = GeminiContentDto(
                        parts = listOf(GeminiPartDto(system)),
                    ),
                ),
            )
        }.flatMap { response ->
            val caption = response.text?.trim()
            if (caption.isNullOrBlank()) {
                AppResult.Failure(
                    AppError.Remote(
                        "Gemini returned no caption. It may have blocked the prompt for safety.",
                    ),
                )
            } else {
                AppResult.Success(caption.take(maxCharacters))
            }
        }
    }

    override suspend fun generateImage(prompt: String): AppResult<GeneratedMedia> =
        AppResult.Failure(
            AppError.Validation(
                "Gemini returns image data rather than a hosted link, and Instagram needs a public " +
                    "image URL. Use OpenAI for image posts, or set this account to text-only.",
            ),
        )

    override suspend fun validateApiKey(): AppResult<Unit> {
        val key = apiKey?.takeIf { it.isNotBlank() }
            ?: return AppResult.Failure(
                AppError.Validation("Add your Google Gemini API key in Settings.", "apiKey"),
            )

        return apiCall("validate key (Gemini)") {
            api.listModels("$baseUrl/v1beta/models?key=$key")
        }.map { }
    }

    override suspend fun listTextModels(): AppResult<List<String>> {
        val key = apiKey?.takeIf { it.isNotBlank() }
            ?: return AppResult.Failure(
                AppError.Validation("Add your Google Gemini API key in Settings.", "apiKey"),
            )

        return apiCall("list models (Gemini)") {
            api.listModels("$baseUrl/v1beta/models?key=$key")
        }.map { response ->
            response.models
                .filter { it.supportsGenerateContent }
                .map { it.id }
                .sorted()
        }
    }
}
