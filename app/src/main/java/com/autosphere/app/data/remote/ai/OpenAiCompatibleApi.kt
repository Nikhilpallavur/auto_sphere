package com.autosphere.app.data.remote.ai

import retrofit2.http.Body
import retrofit2.http.GET
import retrofit2.http.Header
import retrofit2.http.POST
import retrofit2.http.Url

/**
 * The OpenAI REST shape, which OpenAI, Moonshot (Kimi) and Ollama all speak.
 *
 * Every method takes a full `@Url` rather than a path. One Retrofit instance can
 * therefore serve any base URL — including a user-typed Ollama address — without
 * rebuilding the client, which is what makes the Custom/Ollama provider possible
 * at all.
 *
 * The key is a per-call `@Header` for the same reason: the user can change it in
 * Settings at any moment, and two accounts may hold different keys for the same
 * provider.
 */
interface OpenAiCompatibleApi {

    @POST
    suspend fun chatCompletion(
        @Url url: String,
        @Header("Authorization") bearer: String,
        @Body request: ChatRequestDto,
    ): ChatResponseDto

    @POST
    suspend fun generateImage(
        @Url url: String,
        @Header("Authorization") bearer: String,
        @Body request: ImageRequestDto,
    ): ImageResponseDto

    @GET
    suspend fun listModels(
        @Url url: String,
        @Header("Authorization") bearer: String,
    ): ModelListDto
}
