package com.autosphere.app.data.remote.interceptor

import android.util.Log
import okhttp3.Interceptor
import okhttp3.Request
import okhttp3.Response
import java.io.IOException
import java.io.InterruptedIOException
import java.net.ConnectException
import java.net.HttpURLConnection
import java.net.UnknownHostException
import java.time.Duration
import java.time.Instant
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException
import kotlin.math.min
import kotlin.random.Random

/**
 * Retries transient failures inside a single call, before the caller ever sees them.
 *
 * ### Why this exists on top of WorkManager's backoff
 * Recovery used to happen only at the Worker level: one dropped TCP handshake
 * failed the whole queue pass and cost a five-minute backoff before *everything*
 * was re-attempted. Most real-world failures are a single flaky second on a
 * train. Absorbing them here turns a lost cycle into a 700ms pause.
 *
 * ### Safety: what is and is not retried
 * The dangerous case is a **non-idempotent POST whose response was lost**. The
 * server may well have processed it, so a retry would publish twice. AutoSphere
 * publishes to real, public accounts, so that is never risked:
 *
 *  - [ConnectException]/[UnknownHostException] mean the socket never opened, so
 *    the request provably never reached the server. Always safe to retry.
 *  - Everything else — timeouts, 5xx, 429 — is only retried when
 *    [allowResponseRetry] says this request may be repeated. The Meta client
 *    passes GET-only, which excludes `media_publish` and `{pageId}/feed`.
 *
 * @param maxAttempts total attempts including the first, so 3 means two retries.
 * @param allowResponseRetry true when repeating this request is harmless even if
 *   the server already processed it.
 */
class RetryInterceptor(
    private val maxAttempts: Int = DEFAULT_MAX_ATTEMPTS,
    private val allowResponseRetry: (Request) -> Boolean,
) : Interceptor {

    override fun intercept(chain: Interceptor.Chain): Response {
        val request = chain.request()
        val repeatable = allowResponseRetry(request)
        var lastFailure: IOException? = null

        repeat(maxAttempts) { attempt ->
            val isLastAttempt = attempt == maxAttempts - 1

            // A cancelled call must not be dragged out by our own backoff.
            if (chain.call().isCanceled()) {
                throw lastFailure ?: IOException("Call cancelled")
            }

            try {
                val response = chain.proceed(request)

                if (isLastAttempt || !response.isRetryable(repeatable)) return response

                val delayMs = response.retryAfterMillis() ?: backoffMillis(attempt)
                if (delayMs > RETRY_AFTER_CEILING_MS) {
                    // The server is asking for longer than a foreground call should
                    // ever block. Hand the response back and let WorkManager's
                    // five-minute backoff own the wait instead of sleeping here.
                    return response
                }

                // Frees the connection for reuse. Without this each retry leaks one.
                response.close()

                Log.i(TAG, "HTTP ${response.code} on ${request.method} — retry in ${delayMs}ms")
                backOff(delayMs)
            } catch (e: IOException) {
                lastFailure = e

                val connectionNeverOpened = e is ConnectException || e is UnknownHostException
                val mayRetry = connectionNeverOpened || repeatable
                if (isLastAttempt || !mayRetry) throw e

                val delayMs = backoffMillis(attempt)
                Log.i(TAG, "${e.javaClass.simpleName} on ${request.method} — retry in ${delayMs}ms")
                backOff(delayMs)
            }
        }

        // Unreachable: the final iteration always returns or throws.
        throw lastFailure ?: IOException("Request failed after $maxAttempts attempts")
    }

    /**
     * Blocking wait between attempts.
     *
     * Blocking is correct here: interceptors run on OkHttp's own dispatcher
     * thread, never the main thread, and the coroutine that owns the call stays
     * suspended throughout. An interrupt means the call was cancelled, which
     * OkHttp expects to surface as an [InterruptedIOException].
     */
    private fun backOff(millis: Long) {
        try {
            Thread.sleep(millis)
        } catch (e: InterruptedException) {
            Thread.currentThread().interrupt()
            throw InterruptedIOException("Retry backoff interrupted").apply { initCause(e) }
        }
    }

    /**
     * Exponential backoff with **full jitter**: a uniform draw from `[0, cap)`
     * rather than a fixed delay. When a provider rate-limits, every queued call
     * fails at the same instant; fixed backoff marches them all back in lockstep
     * and re-triggers the same limit. Jitter spreads them out.
     */
    private fun backoffMillis(attempt: Int): Long {
        val ceiling = min(MAX_BACKOFF_MS, BASE_BACKOFF_MS shl attempt)
        return Random.nextLong(BASE_BACKOFF_MS / 2, ceiling + 1)
    }

    private companion object {
        const val TAG = "RetryInterceptor"
        const val DEFAULT_MAX_ATTEMPTS = 3
        const val BASE_BACKOFF_MS = 500L
        const val MAX_BACKOFF_MS = 8_000L

        /** Beyond this, waiting is WorkManager's job, not an interceptor's. */
        const val RETRY_AFTER_CEILING_MS = 20_000L
    }
}

/** 429 and the gateway-family 5xx are transient; other codes are the caller's problem. */
private fun Response.isRetryable(repeatable: Boolean): Boolean = when {
    !repeatable -> false
    code == HTTP_TOO_MANY_REQUESTS -> true
    code == HttpURLConnection.HTTP_BAD_GATEWAY -> true
    code == HttpURLConnection.HTTP_UNAVAILABLE -> true
    code == HttpURLConnection.HTTP_GATEWAY_TIMEOUT -> true
    else -> false
}

/**
 * `Retry-After` in either RFC form: delta-seconds, or an HTTP-date.
 *
 * Honouring it matters for OpenAI and Graph alike — both send it on 429, and
 * ignoring it in favour of our own backoff is what turns one rate-limit into a
 * sustained one.
 */
private fun Response.retryAfterMillis(): Long? {
    val header = header("Retry-After")?.trim()?.takeIf { it.isNotEmpty() } ?: return null

    header.toLongOrNull()?.let { seconds ->
        return (seconds * 1_000).coerceAtLeast(0)
    }

    return try {
        val until = Instant.from(DateTimeFormatter.RFC_1123_DATE_TIME.parse(header))
        Duration.between(Instant.now(), until).toMillis().coerceAtLeast(0)
    } catch (_: DateTimeParseException) {
        null
    }
}

private const val HTTP_TOO_MANY_REQUESTS = 429
