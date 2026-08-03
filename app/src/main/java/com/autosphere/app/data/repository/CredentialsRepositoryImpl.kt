package com.autosphere.app.data.repository

import com.autosphere.app.core.common.AppResult
import com.autosphere.app.core.common.safeCall
import com.autosphere.app.data.local.prefs.SecureStorage
import com.autosphere.app.domain.model.MetaConnection
import com.autosphere.app.domain.repository.CredentialsRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.time.Duration
import java.time.Instant
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Persisted shape of [MetaConnection]. Kept separate from the domain model so a
 * field rename in the app cannot silently orphan already-stored data.
 */
@Serializable
private data class StoredConnection(
    val userId: String,
    val userName: String? = null,
    val pageId: String? = null,
    val pageName: String? = null,
    val instagramBusinessAccountId: String? = null,
    val instagramUsername: String? = null,
    val expiresAtEpochMs: Long? = null,
    val connectedAtEpochMs: Long,
)

@Singleton
class CredentialsRepositoryImpl @Inject constructor(
    private val secureStorage: SecureStorage,
) : CredentialsRepository {

    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    // ---- Meta login staging ----------------------------------------------

    override suspend fun getStagedConnection(): MetaConnection? {
        val raw = secureStorage.getString(SecureStorage.KEY_META_CONNECTION) ?: return null
        return runCatching { json.decodeFromString<StoredConnection>(raw) }
            .getOrNull()
            ?.toDomain()
    }

    override suspend fun getStagedAccessToken(): String? =
        secureStorage.getString(SecureStorage.KEY_META_ACCESS_TOKEN)

    override suspend fun saveStagedCredentials(
        accessToken: String,
        connection: MetaConnection,
    ): AppResult<Unit> = safeCall("save Meta credentials") {
        secureStorage.putString(SecureStorage.KEY_META_ACCESS_TOKEN, accessToken)
        secureStorage.putString(
            SecureStorage.KEY_META_CONNECTION,
            json.encodeToString(StoredConnection.serializer(), connection.toStored()),
        )
    }

    override suspend fun updateStagedConnection(connection: MetaConnection): AppResult<Unit> =
        safeCall("update Meta connection") {
            secureStorage.putString(
                SecureStorage.KEY_META_CONNECTION,
                json.encodeToString(StoredConnection.serializer(), connection.toStored()),
            )
        }

    override suspend fun clearMetaStaging(): AppResult<Unit> = safeCall("clear Meta staging") {
        secureStorage.remove(SecureStorage.KEY_META_ACCESS_TOKEN)
        secureStorage.remove(SecureStorage.KEY_META_CONNECTION)
    }

    // ---- AI keys, per scope ---------------------------------------------

    override suspend fun getApiKey(alias: String): String? =
        secureStorage.getString(alias)?.takeIf { it.isNotBlank() }

    override suspend fun getApiKeyPreview(alias: String): String? =
        getApiKey(alias)?.let(::maskKey)

    /**
     * Keeps a short recognisable prefix and the last four characters. Anything
     * more would leak usable material; anything less and the user cannot tell
     * two of their own keys apart.
     */
    private fun maskKey(key: String): String = when {
        key.length <= 8 -> "•".repeat(key.length)
        else -> key.take(3) + "•".repeat(8) + key.takeLast(4)
    }

    override suspend fun saveApiKey(alias: String, key: String): AppResult<Unit> =
        safeCall("save API key") { secureStorage.putString(alias, key.trim()) }

    override suspend fun removeApiKey(alias: String): AppResult<Unit> =
        safeCall("remove API key") { secureStorage.remove(alias) }

    override fun observeHasApiKey(alias: String): Flow<Boolean> =
        secureStorage.observeHasKey(alias)

    // ---- AI provider (legacy single-key path) ---------------------------

    override suspend fun getAiApiKey(): String? =
        secureStorage.getString(SecureStorage.KEY_AI_API_KEY)

    override suspend fun saveAiApiKey(key: String): AppResult<Unit> =
        safeCall("save AI API key") {
            secureStorage.putString(SecureStorage.KEY_AI_API_KEY, key.trim())
        }

    override suspend fun clearAiApiKey(): AppResult<Unit> =
        safeCall("clear AI API key") { secureStorage.remove(SecureStorage.KEY_AI_API_KEY) }

    override fun observeHasAiApiKey(): Flow<Boolean> =
        secureStorage.observeHasKey(SecureStorage.KEY_AI_API_KEY)

    // ---- OAuth CSRF ------------------------------------------------------

    override suspend fun savePendingOAuthState(state: String, issuedAt: Instant) {
        secureStorage.putString(SecureStorage.KEY_OAUTH_STATE, state)
        secureStorage.putString(
            SecureStorage.KEY_OAUTH_STATE_ISSUED_AT,
            issuedAt.toEpochMilli().toString(),
        )
    }

    /**
     * Single-use read. The state is cleared whether or not it was still valid,
     * so a captured redirect cannot be replayed.
     */
    override suspend fun consumePendingOAuthState(): String? {
        val state = secureStorage.getString(SecureStorage.KEY_OAUTH_STATE)
        val issuedAt = secureStorage.getString(SecureStorage.KEY_OAUTH_STATE_ISSUED_AT)
            ?.toLongOrNull()

        secureStorage.remove(SecureStorage.KEY_OAUTH_STATE)
        secureStorage.remove(SecureStorage.KEY_OAUTH_STATE_ISSUED_AT)

        if (state == null || issuedAt == null) return null

        val age = Duration.ofMillis(System.currentTimeMillis() - issuedAt)
        return if (age > OAUTH_STATE_TTL) null else state
    }

    // ---- Mapping ---------------------------------------------------------

    private fun MetaConnection.toStored() = StoredConnection(
        userId = userId,
        userName = userName,
        pageId = pageId,
        pageName = pageName,
        instagramBusinessAccountId = instagramBusinessAccountId,
        instagramUsername = instagramUsername,
        expiresAtEpochMs = expiresAt?.toEpochMilli(),
        connectedAtEpochMs = connectedAt.toEpochMilli(),
    )

    private fun StoredConnection.toDomain() = MetaConnection(
        userId = userId,
        userName = userName,
        pageId = pageId,
        pageName = pageName,
        instagramBusinessAccountId = instagramBusinessAccountId,
        instagramUsername = instagramUsername,
        expiresAt = expiresAtEpochMs?.let(Instant::ofEpochMilli),
        connectedAt = Instant.ofEpochMilli(connectedAtEpochMs),
    )

    private companion object {
        /** An OAuth round-trip that takes longer than this is treated as stale. */
        val OAUTH_STATE_TTL: Duration = Duration.ofMinutes(15)
    }
}
