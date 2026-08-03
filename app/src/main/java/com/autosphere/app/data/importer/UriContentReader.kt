package com.autosphere.app.data.importer

import android.content.Context
import android.net.Uri
import com.autosphere.app.core.common.AppError
import com.autosphere.app.core.common.AppResult
import com.autosphere.app.core.common.IoDispatcher
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Reads a user-picked document into memory.
 *
 * A hard size cap is enforced because the file comes from the Storage Access
 * Framework and could be anything — pointing the picker at a 2 GB video would
 * otherwise OOM the process before the JSON parser ever sees it.
 */
@Singleton
class UriContentReader @Inject constructor(
    @ApplicationContext private val context: Context,
    @IoDispatcher private val io: CoroutineDispatcher,
) {

    suspend fun readText(uri: Uri): AppResult<String> = withContext(io) {
        try {
            val bytes = context.contentResolver.openInputStream(uri)?.use { stream ->
                stream.readBytes(MAX_FILE_BYTES + 1)
            } ?: return@withContext AppResult.Failure(
                AppError.Validation("That file could not be opened."),
            )

            if (bytes.size > MAX_FILE_BYTES) {
                AppResult.Failure(
                    AppError.Validation("That file is larger than ${MAX_FILE_BYTES / 1_048_576} MB."),
                )
            } else {
                AppResult.Success(bytes.decodeToString())
            }
        } catch (e: SecurityException) {
            AppResult.Failure(
                AppError.Validation("AutoSphere no longer has permission to read that file."),
            )
        } catch (e: Exception) {
            AppResult.Failure(AppError.Unexpected(cause = e))
        }
    }

    /** Reads at most [limit] bytes, so an enormous file is rejected, not loaded. */
    private fun java.io.InputStream.readBytes(limit: Int): ByteArray {
        val buffer = java.io.ByteArrayOutputStream()
        val chunk = ByteArray(DEFAULT_CHUNK)
        var total = 0
        while (true) {
            val read = read(chunk)
            if (read == -1) break
            total += read
            buffer.write(chunk, 0, read)
            if (total > limit) break
        }
        return buffer.toByteArray()
    }

    private companion object {
        /** 8 MB holds well over 50,000 prompts. */
        const val MAX_FILE_BYTES = 8 * 1_048_576
        const val DEFAULT_CHUNK = 16 * 1024
    }
}
