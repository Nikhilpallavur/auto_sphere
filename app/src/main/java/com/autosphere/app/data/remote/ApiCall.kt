package com.autosphere.app.data.remote

import android.util.Log
import com.autosphere.app.core.common.AppError
import com.autosphere.app.core.common.AppResult
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import retrofit2.HttpException
import java.io.IOException
import java.net.ConnectException
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import javax.net.ssl.SSLException

private const val TAG = "AutoSphereApi"

/** Shared parser for error bodies — constructing a Json per call is expensive. */
private val errorJson = Json { ignoreUnknownKeys = true }

/**
 * Wraps a network call, translating transport and HTTP failures into the typed
 * [AppError] taxonomy.
 *
 * The mapping is what drives retry behaviour in the queue processor:
 *  - 401/403 → [AppError.Auth]: stop, the user must reconnect. Retrying a
 *    revoked token forever would just burn battery.
 *  - 429 and 5xx → retryable ([AppError.RateLimited] / [AppError.Network]).
 *  - other 4xx → [AppError.Remote]: our request was wrong; retrying is pointless.
 *
 * Error bodies are read for the provider's message but are **never** logged
 * wholesale, because Graph API errors echo back request parameters that can
 * include the access token.
 */
suspend fun <T> apiCall(
    operation: String,
    block: suspend () -> T,
): AppResult<T> = try {
    AppResult.Success(block())
} catch (e: CancellationException) {
    throw e
} catch (e: HttpException) {
    Log.w(TAG, "$operation -> HTTP ${e.code()}")
    AppResult.Failure(mapHttpError(e))
} catch (e: IOException) {
    Log.w(TAG, "$operation -> ${e.javaClass.simpleName}")
    AppResult.Failure(mapIoError(e))
} catch (e: Throwable) {
    Log.e(TAG, "$operation -> unexpected", e)
    AppResult.Failure(AppError.Unexpected(cause = e))
}

/**
 * Distinguishes the transport failures that mean different things to a user.
 *
 * They were all one generic "no connection" message, which sent people to check
 * their Wi-Fi when the real problem was a custom endpoint that release builds
 * refuse to talk to in cleartext. The taxonomy is unchanged — everything here is
 * still retryable [AppError.Network] except the cleartext case, which is a
 * configuration mistake that will fail identically forever.
 */
private fun mapIoError(e: IOException): AppError {
    // Android blocks http:// on targetSdk 28+. Reachable only via a user-typed
    // Custom/Ollama base URL; retrying cannot help, so it is not a Network error.
    if (e.isCleartextBlocked()) {
        return AppError.Validation(
            userMessage = "This endpoint uses http://. Release builds require https:// — " +
                "update the base URL in Settings.",
            field = "baseUrl",
        )
    }

    return when (e) {
        is UnknownHostException, is ConnectException -> AppError.Network(
            userMessage = "You appear to be offline. AutoSphere will try again automatically.",
            cause = e,
        )

        is SocketTimeoutException -> AppError.Network(
            userMessage = "The connection timed out. AutoSphere will try again shortly.",
            cause = e,
        )

        is SSLException -> AppError.Network(
            userMessage = "The secure connection failed. If you are on public Wi-Fi, " +
                "sign in to the network and try again.",
            cause = e,
        )

        else -> AppError.Network(cause = e)
    }
}

/**
 * Matched on message because the platform throws a plain `IOException` for this,
 * with no dedicated type to catch.
 */
private fun IOException.isCleartextBlocked(): Boolean =
    message?.contains("CLEARTEXT", ignoreCase = true) == true

private fun mapHttpError(e: HttpException): AppError {
    val providerMessage = runCatching { e.response()?.errorBody()?.string() }
        .getOrNull()
        ?.let(::extractMessage)

    return when (e.code()) {
        HttpURLConnection.HTTP_UNAUTHORIZED, HttpURLConnection.HTTP_FORBIDDEN ->
            AppError.Auth(
                userMessage = providerMessage
                    ?: "Access was refused. Reconnect your account or check your API key.",
            )

        429 -> AppError.RateLimited(
            userMessage = providerMessage
                ?: "Rate limit reached. AutoSphere will back off and try again later.",
            retryAfterSeconds = e.response()?.headers()?.get("Retry-After")?.toLongOrNull(),
        )

        in 500..599 -> AppError.Network(
            userMessage = "The service is having trouble. AutoSphere will retry.",
        )

        else -> AppError.Remote(
            userMessage = providerMessage ?: "Request rejected (HTTP ${e.code()}).",
            httpCode = e.code(),
        )
    }
}

/**
 * Pulls the human-readable message out of an error body without deserialising
 * into a typed model — OpenAI uses `{"error":{"message":...}}` and Meta uses
 * `{"error":{"message":...,"code":...}}`, so one shallow lookup covers both.
 */
private fun extractMessage(body: String): String? = runCatching {
    val error = (errorJson.parseToJsonElement(body) as? JsonObject)?.get("error")
    val message = (error as? JsonObject)?.get("message")
    (message as? JsonPrimitive)?.content
}.getOrNull()?.takeIf { it.isNotBlank() }
