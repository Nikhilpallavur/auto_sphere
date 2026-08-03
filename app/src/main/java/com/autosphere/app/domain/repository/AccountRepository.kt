package com.autosphere.app.domain.repository

import com.autosphere.app.core.common.AppResult
import com.autosphere.app.domain.model.SocialAccount
import kotlinx.coroutines.flow.Flow

/**
 * Connected publishing accounts.
 *
 * The repository owns the *pairing* between an account row and its token entry
 * in secure storage: [delete] removes both, so an account can never be left
 * behind as an orphaned credential.
 */
interface AccountRepository {

    fun observeAll(): Flow<List<SocialAccount>>

    fun observeActive(): Flow<List<SocialAccount>>

    fun observeById(id: String): Flow<SocialAccount?>

    suspend fun getById(id: String): SocialAccount?

    suspend fun getActive(): List<SocialAccount>

    suspend fun count(): Int

    /**
     * Creates or updates an account and stores its access token under the
     * account's own [SocialAccount.oauthTokenKey].
     */
    suspend fun upsert(account: SocialAccount, accessToken: String?): AppResult<Unit>

    /** Flips the account between the global setup and its own override. */
    suspend fun setUsesCustomConfig(id: String, useCustom: Boolean): AppResult<Unit>

    suspend fun setActive(id: String, active: Boolean): AppResult<Unit>

    /** Deletes the account, its override row and its stored token. */
    suspend fun delete(id: String): AppResult<Unit>

    /** Reads this account's access token from secure storage. */
    suspend fun getAccessToken(id: String): String?
}
