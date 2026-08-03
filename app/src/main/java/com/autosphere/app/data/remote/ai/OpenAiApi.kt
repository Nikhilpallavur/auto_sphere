package com.autosphere.app.data.remote.ai

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.POST

// ---- Chat completions (captions) ------------------------------------------

@Serializable
data class ChatMessageDto(
    val role: String,
    val content: String,
)

@Serializable
data class ChatRequestDto(
    val model: String,
    val messages: List<ChatMessageDto>,
    @SerialName("max_completion_tokens")
    val maxCompletionTokens: Int? = null,
    val temperature: Double = 0.9,
)

@Serializable
data class ChatChoiceDto(
    val index: Int = 0,
    val message: ChatMessageDto? = null,
)

@Serializable
data class ChatResponseDto(
    val choices: List<ChatChoiceDto> = emptyList(),
)

// ---- Images ----------------------------------------------------------------

@Serializable
data class ImageRequestDto(
    val model: String,
    val prompt: String,
    val n: Int = 1,
    /** 1024x1024 is square, which is what Instagram feed posts want. */
    val size: String = "1024x1024",
)

@Serializable
data class ImageDataDto(
    val url: String? = null,
    @SerialName("revised_prompt")
    val revisedPrompt: String? = null,
)

@Serializable
data class ImageResponseDto(
    val created: Long = 0,
    val data: List<ImageDataDto> = emptyList(),
)

// ---- Models (key validation) ----------------------------------------------

@Serializable
data class ModelListDto(
    val data: List<ModelDto> = emptyList(),
)

@Serializable
data class ModelDto(val id: String)

/**
 * OpenAI REST surface.
 *
 * The API key is passed per-call rather than injected by an interceptor: the
 * user can change or clear their key at any moment from Settings, and a
 * per-call header means the very next request uses the new value with no
 * client rebuild.
 */
interface OpenAiApi {

    @POST("v1/chat/completions")
    suspend fun chatCompletion(
        @Header("Authorization") bearer: String,
        @Body request: ChatRequestDto,
    ): ChatResponseDto

    @POST("v1/images/generations")
    suspend fun generateImage(
        @Header("Authorization") bearer: String,
        @Body request: ImageRequestDto,
    ): ImageResponseDto

    /** Cheapest authenticated endpoint — used only to validate a pasted key. */
    @GET("v1/models")
    suspend fun listModels(
        @Header("Authorization") bearer: String,
    ): ModelListDto

    companion object {
        const val BASE_URL = "https://api.openai.com/"
    }
}
