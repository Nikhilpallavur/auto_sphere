package com.autosphere.app.data.local.prefs

import kotlinx.coroutines.flow.Flow

/**
 * Encrypted key/value storage for secrets.
 *
 * This interface exists specifically so the implementation can be replaced.
 * `androidx.security:security-crypto` — which backs the current implementation —
 * is on Google's deprecation path and has been frozen at 1.1.0-alpha06 for
 * years. When it is finally removed, only [EncryptedPrefsSecureStorage] changes;
 * every caller keeps compiling.
 */
interface SecureStorage {

    suspend fun getString(key: String): String?

    suspend fun putString(key: String, value: String)

    suspend fun remove(key: String)

    suspend fun contains(key: String): Boolean

    /** Clears every secret. Used by "disconnect" and "reset app". */
    suspend fun clear()

    /**
     * Emits whether [key] currently has a value, and re-emits on every change.
     * Deliberately exposes presence only — never the value — so a secret cannot
     * leak into observable UI state.
     */
    fun observeHasKey(key: String): Flow<Boolean>

    companion object {
        const val KEY_META_ACCESS_TOKEN = "meta_access_token"
        const val KEY_META_CONNECTION = "meta_connection_json"
        const val KEY_AI_API_KEY = "ai_api_key"
        const val KEY_OAUTH_STATE = "oauth_pending_state"
        const val KEY_OAUTH_STATE_ISSUED_AT = "oauth_pending_state_issued_at"
    }
}
