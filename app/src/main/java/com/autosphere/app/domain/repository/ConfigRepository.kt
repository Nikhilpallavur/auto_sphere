package com.autosphere.app.domain.repository

import com.autosphere.app.core.common.AppResult
import com.autosphere.app.domain.model.AutomationConfig
import com.autosphere.app.domain.model.ResolvedAccountConfig
import kotlinx.coroutines.flow.Flow

/**
 * Global and per-account automation configuration.
 *
 * [resolveFor] is the single place the "does this account override the global
 * setup?" question is answered. The WorkManager pass and the Settings screen
 * both go through it, which is what stops the UI showing one thing while the
 * background worker does another.
 */
interface ConfigRepository {

    // ---- Global ----------------------------------------------------------

    fun observeGlobalConfig(): Flow<AutomationConfig>

    suspend fun getGlobalConfig(): AutomationConfig

    suspend fun updateGlobalConfig(config: AutomationConfig): AppResult<Unit>

    /** Writes the default row on first launch. Idempotent. */
    suspend fun ensureGlobalConfig(): AppResult<Unit>

    // ---- Per account -----------------------------------------------------

    /** Emits the account's override row, or null when it is on the global setup. */
    fun observeAccountConfig(accountId: String): Flow<AutomationConfig?>

    suspend fun getAccountConfig(accountId: String): AutomationConfig?

    /**
     * Saves an override and marks the account as using it. Callers do not have
     * to remember to flip `usesCustomConfig` separately.
     */
    suspend fun updateAccountConfig(
        accountId: String,
        config: AutomationConfig,
    ): AppResult<Unit>

    /** Drops the override and returns the account to the global setup. */
    suspend fun clearAccountConfig(accountId: String): AppResult<Unit>

    // ---- Resolution ------------------------------------------------------

    /**
     * The configuration that actually applies to [accountId] right now.
     * Returns null only when the account does not exist.
     */
    suspend fun resolveFor(accountId: String): ResolvedAccountConfig?

    /** Resolved config for every active account — one pass, no N+1 queries. */
    suspend fun resolveForAllActive(): List<ResolvedAccountConfig>
}
