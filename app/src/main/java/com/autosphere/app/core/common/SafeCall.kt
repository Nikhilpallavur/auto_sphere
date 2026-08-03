package com.autosphere.app.core.common

import android.util.Log
import kotlinx.coroutines.CancellationException
import java.io.IOException

private const val TAG = "AutoSphere"

/**
 * Runs [block], converting any throwable into an [AppResult.Failure].
 *
 * [CancellationException] is deliberately rethrown: swallowing it would break
 * structured concurrency, leaving a cancelled Worker or ViewModel scope running
 * work nobody is waiting for.
 */
suspend fun <T> safeCall(
    operation: String,
    block: suspend () -> T,
): AppResult<T> = try {
    AppResult.Success(block())
} catch (e: CancellationException) {
    throw e
} catch (e: IOException) {
    Log.w(TAG, "$operation failed: network", e)
    AppResult.Failure(AppError.Network(cause = e))
} catch (e: Throwable) {
    Log.e(TAG, "$operation failed", e)
    AppResult.Failure(AppError.Unexpected(cause = e))
}
