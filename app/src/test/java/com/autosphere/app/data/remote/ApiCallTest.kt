package com.autosphere.app.data.remote

import com.autosphere.app.core.common.AppError
import com.autosphere.app.core.common.AppResult
import kotlinx.coroutines.test.runTest
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.HttpException
import java.io.IOException
import java.net.ConnectException
import java.net.SocketTimeoutException
import java.net.UnknownHostException

/**
 * Transport failures are mapped into the [AppError] taxonomy, and the taxonomy
 * drives retry behaviour in the queue processor — so a misclassification here is
 * not a wording bug, it changes whether the app retries.
 */
class ApiCallTest {

    @Test
    fun `no DNS is reported as offline and stays retryable`() = runTest {
        val result = apiCall<Unit>("test") { throw UnknownHostException("graph.facebook.com") }

        val error = (result as AppResult.Failure).error
        assertTrue("must stay retryable", error is AppError.Network)
        assertTrue(error.userMessage.contains("offline", ignoreCase = true))
    }

    @Test
    fun `a refused connection is reported as offline`() = runTest {
        val result = apiCall<Unit>("test") { throw ConnectException("refused") }

        val error = (result as AppResult.Failure).error
        assertTrue(error is AppError.Network)
        assertTrue(error.userMessage.contains("offline", ignoreCase = true))
    }

    @Test
    fun `a timeout is retryable but does not claim the user is offline`() = runTest {
        val result = apiCall<Unit>("test") { throw SocketTimeoutException("timeout") }

        val error = (result as AppResult.Failure).error
        assertTrue(error is AppError.Network)
        assertTrue(error.userMessage.contains("timed out", ignoreCase = true))
    }

    @Test
    fun `blocked cleartext is a config error, not a network one`() = runTest {
        // Reachable only through a user-typed Custom/Ollama base URL on http://.
        // Classifying it as Network would make the queue retry forever against a
        // request the platform will refuse identically every time.
        val result = apiCall<Unit>("test") {
            throw IOException("CLEARTEXT communication to 192.168.1.10 not permitted by network security policy")
        }

        val error = (result as AppResult.Failure).error
        assertTrue("must not be retried", error is AppError.Validation)
        assertTrue(error.userMessage.contains("https://"))
    }

    @Test
    fun `401 stops the queue for reconnection rather than retrying`() = runTest {
        val result = apiCall<Unit>("test") { throw httpException(401) }

        val error = (result as AppResult.Failure).error
        assertTrue(error is AppError.Auth)
    }

    @Test
    fun `429 carries Retry-After through to the caller`() = runTest {
        val result = apiCall<Unit>("test") { throw httpException(429, retryAfter = "42") }

        val error = (result as AppResult.Failure).error as AppError.RateLimited
        assertEquals(42L, error.retryAfterSeconds)
    }

    @Test
    fun `a 5xx is retryable while a 4xx is not`() = runTest {
        val server = (apiCall<Unit>("test") { throw httpException(503) } as AppResult.Failure).error
        val client = (apiCall<Unit>("test") { throw httpException(422) } as AppResult.Failure).error

        assertTrue(server is AppError.Network)
        assertTrue(client is AppError.Remote)
    }

    @Test
    fun `the provider's own message is surfaced when it sends one`() = runTest {
        val body = """{"error":{"message":"Invalid image URL","code":100}}"""
        val result = apiCall<Unit>("test") { throw httpException(400, body = body) }

        val error = (result as AppResult.Failure).error
        assertEquals("Invalid image URL", error.userMessage)
    }

    private fun httpException(
        code: Int,
        body: String = "{}",
        retryAfter: String? = null,
    ): HttpException {
        val response = Response.Builder()
            .code(code)
            .message("error")
            .protocol(Protocol.HTTP_1_1)
            .request(Request.Builder().url("https://graph.facebook.com/v21.0/me").build())
            .apply { retryAfter?.let { header("Retry-After", it) } }
            .build()

        return HttpException(
            retrofit2.Response.error<Unit>(
                body.toResponseBody("application/json".toMediaType()),
                response,
            ),
        )
    }
}
