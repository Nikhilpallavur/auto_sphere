package com.autosphere.app.core.common

/**
 * Result type used across every layer boundary.
 *
 * Repositories never throw across the boundary — they map exceptions into
 * [AppResult.Failure] with a typed [AppError], so ViewModels and Workers can
 * make decisions (retry? re-auth? surface to user?) without catching raw
 * exceptions or string-matching messages.
 */
sealed interface AppResult<out T> {

    data class Success<T>(val data: T) : AppResult<T>

    data class Failure(val error: AppError) : AppResult<Nothing>

    val isSuccess: Boolean get() = this is Success
}

/**
 * Failure taxonomy for the whole app.
 *
 * The distinctions here are behavioural, not cosmetic:
 *  - [Network] and [RateLimited] are worth a WorkManager retry.
 *  - [Auth] must stop the queue and notify the user to reconnect Meta.
 *  - [Validation] and [Unexpected] should not be retried — they will fail again.
 */
sealed interface AppError {

    /** Message safe to show the user; never contains tokens or API keys. */
    val userMessage: String

    /** Transient connectivity problem — retry with backoff. */
    data class Network(
        override val userMessage: String = "No connection. AutoSphere will try again shortly.",
        val cause: Throwable? = null,
    ) : AppError

    /** Provider throttled us. [retryAfterSeconds] comes from the API when supplied. */
    data class RateLimited(
        override val userMessage: String = "Rate limit reached. Pausing until the limit resets.",
        val retryAfterSeconds: Long? = null,
    ) : AppError

    /** Token expired/revoked, or missing API key. Requires user action. */
    data class Auth(
        override val userMessage: String = "Your Meta connection expired. Please reconnect.",
        val requiresReconnect: Boolean = true,
    ) : AppError

    /** Bad input — malformed prompt JSON, unsupported media, empty caption. */
    data class Validation(
        override val userMessage: String,
        val field: String? = null,
    ) : AppError

    /** API returned a well-formed error we understand but cannot recover from. */
    data class Remote(
        override val userMessage: String,
        val httpCode: Int? = null,
        val providerCode: String? = null,
    ) : AppError

    /** Anything unclassified. Always logged with the cause attached. */
    data class Unexpected(
        override val userMessage: String = "Something went wrong.",
        val cause: Throwable? = null,
    ) : AppError
}

/** Convenience: run [block] on success, leaving failures untouched. */
inline fun <T, R> AppResult<T>.map(block: (T) -> R): AppResult<R> = when (this) {
    is AppResult.Success -> AppResult.Success(block(data))
    is AppResult.Failure -> this
}

/** Chains a second fallible step, short-circuiting on the first failure. */
inline fun <T, R> AppResult<T>.flatMap(block: (T) -> AppResult<R>): AppResult<R> = when (this) {
    is AppResult.Success -> block(data)
    is AppResult.Failure -> this
}

/** Convenience: returns the value or `null` for failures. */
fun <T> AppResult<T>.getOrNull(): T? = (this as? AppResult.Success)?.data
