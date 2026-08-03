package com.autosphere.app.data.remote.ai

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.POST
import retrofit2.http.Url

// ---- Request ---------------------------------------------------------------

@Serializable
data class GeminiPartDto(val text: String)

@Serializable
data class GeminiContentDto(
    val parts: List<GeminiPartDto>,
    val role: String? = null,
)

@Serializable
data class GeminiGenerationConfigDto(
    val temperature: Double = 0.9,
    @SerialName("maxOutputTokens")
    val maxOutputTokens: Int = 400,
)

@Serializable
data class GeminiRequestDto(
    val contents: List<GeminiContentDto>,
    /** Gemini's equivalent of a system prompt. */
    @SerialName("systemInstruction")
    val systemInstruction: GeminiContentDto? = null,
    @SerialName("generationConfig")
    val generationConfig: GeminiGenerationConfigDto = GeminiGenerationConfigDto(),
)

// ---- Response --------------------------------------------------------------

@Serializable
data class GeminiCandidateDto(
    val content: GeminiContentDto? = null,
    @SerialName("finishReason")
    val finishReason: String? = null,
)

@Serializable
data class GeminiResponseDto(
    val candidates: List<GeminiCandidateDto> = emptyList(),
) {
    /** Gemini splits output across parts; the caption is their concatenation. */
    val text: String?
        get() = candidates.firstOrNull()
            ?.content
            ?.parts
            ?.joinToString("") { it.text }
            ?.takeIf { it.isNotBlank() }
}

@Serializable
data class GeminiModelListDto(
    val models: List<GeminiModelDto> = emptyList(),
)

@Serializable
data class GeminiModelDto(
    /** Fully qualified, e.g. `models/gemini-2.5-flash`. */
    val name: String,
    /**
     * Which API methods this model supports. A model that omits
     * `generateContent` cannot write captions no matter how new it is —
     * embedding and vision-only models appear in the same list.
     */
    @SerialName("supportedGenerationMethods")
    val supportedGenerationMethods: List<String> = emptyList(),
) {
    val supportsGenerateContent: Boolean
        get() = supportedGenerationMethods.isEmpty() ||
            supportedGenerationMethods.contains("generateContent")

    /** Strips the `models/` prefix the API returns but the request path repeats. */
    val id: String get() = name.removePrefix("models/")
}

/**
 * Google Gemini (Generative Language API).
 *
 * Authentication is a `?key=` query parameter rather than a bearer header, so
 * the key is baked into the `@Url` the provider builds. Full URLs are used for
 * the same reason as the OpenAI-compatible client: one Retrofit instance, any
 * host.
 */
interface GeminiApi {

    @POST
    suspend fun generateContent(
        @Url url: String,
        @Body request: GeminiRequestDto,
    ): GeminiResponseDto

    /** Cheapest authenticated call — used only for key validation. */
    @GET
    suspend fun listModels(@Url url: String): GeminiModelListDto
}
