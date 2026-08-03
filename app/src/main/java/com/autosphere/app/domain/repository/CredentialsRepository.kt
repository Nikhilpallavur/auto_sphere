package com.autosphere.app.domain.repository

import com.autosphere.app.core.common.AppResult
import com.autosphere.app.domain.model.MetaConnection
import kotlinx.coroutines.flow.Flow
import java.time.Instant

/**
 * The only door to secrets.
 *
 * Access tokens and API keys are read through here and nowhere else. Note that
 * the *token* accessors are suspending single-shot reads, never Flows — nothing
 * observable should ever hold a secret, because observable state ends up in UI
 * state objects, and UI state objects end up in logs and crash reports.
 *
 * [MetaConnection] is safe to return because it carries only public metadata
 * (account name, expiry), never the token.
 */
interface CredentialsRepository {

    // ---- Meta login staging ----------------------------------------------

    /**
     * ### This is staging, not the account of record
     *
     * These entries hold a token and its owner metadata for the few seconds
     * between Meta returning a login and the user choosing which Page or
     * Instagram account to publish as. Once that choice is made the token moves
     * into the account's own slot ([SocialAccount.oauthTokenKey]) and the
     * account row in Room becomes the single source of truth; the staging
     * entries are then cleared.
     *
     * Nothing outside the connect flow may read these. Treating this blob as
     * "the connected account" is what previously let a disconnect clear one
     * store while leaving the other populated, so the app disagreed with itself
     * about whether an account existed. Ask [AccountRepository] instead.
     *
     * The token is staged in secure storage rather than held in the connect
     * screen's UI state because that state is observable, and observable state
     * ends up in logs and crash reports.
     */
    suspend fun getStagedConnection(): MetaConnection?

    /** Reads the staged access token. Null once staging has been cleared. */
    suspend fun getStagedAccessToken(): String?

    suspend fun saveStagedCredentials(
        accessToken: String,
        connection: MetaConnection,
    ): AppResult<Unit>

    /** Updates staged metadata (e.g. after account selection) without touching the token. */
    suspend fun updateStagedConnection(connection: MetaConnection): AppResult<Unit>

    /**
     * Wipes the staged token and metadata.
     *
     * Called both when a login completes successfully and when an account is
     * disconnected — see `DisconnectAccountUseCase`, which is the only
     * sanctioned way to remove an account.
     */
    suspend fun clearMetaStaging(): AppResult<Unit>

    // ---- AI keys, per scope ---------------------------------------------

    /**
     * Reads the credential stored under [alias].
     *
     * Aliases come from [com.autosphere.app.domain.model.AutomationConfig.apiKeyAlias],
     * which encodes both the scope (global, or an account id) and the provider —
     * so one account can be on Gemini while another is on OpenAI, each with its
     * own key.
     */
    suspend fun getApiKey(alias: String): String?

    /**
     * A masked form of the stored key — e.g. `AIz••••••••4f2a` — or null when
     * none is stored.
     *
     * Masking happens in the data layer on purpose: this is the only value that
     * may be placed in observable UI state, so the full secret can never reach a
     * `toString()`, a crash report, or a screenshot. Showing the last four
     * characters is enough for the user to confirm *which* key they saved.
     */
    suspend fun getApiKeyPreview(alias: String): String?

    suspend fun saveApiKey(alias: String, key: String): AppResult<Unit>

    suspend fun removeApiKey(alias: String): AppResult<Unit>

    /** Presence only, never the value — safe to drive UI state with. */
    fun observeHasApiKey(alias: String): Flow<Boolean>

    // ---- AI provider (legacy single-key path) ---------------------------

    suspend fun getAiApiKey(): String?

    suspend fun saveAiApiKey(key: String): AppResult<Unit>

    suspend fun clearAiApiKey(): AppResult<Unit>

    /**
     * Whether a key is present, without exposing it — lets Settings render
     * "Key saved ••••" reactively.
     */
    fun observeHasAiApiKey(): Flow<Boolean>

    // ---- OAuth CSRF ------------------------------------------------------

    /** Stores the `state` value for an in-flight OAuth request. */
    suspend fun savePendingOAuthState(state: String, issuedAt: Instant)

    /** Returns and clears the pending `state`, or null if none/expired. */
    suspend fun consumePendingOAuthState(): String?
}
