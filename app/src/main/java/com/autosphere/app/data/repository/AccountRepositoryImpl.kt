package com.autosphere.app.data.repository

import com.autosphere.app.core.common.AppResult
import com.autosphere.app.core.common.IoDispatcher
import com.autosphere.app.core.common.safeCall
import com.autosphere.app.data.local.dao.AccountDao
import com.autosphere.app.data.local.prefs.SecureStorage
import com.autosphere.app.data.mapper.toDomain
import com.autosphere.app.data.mapper.toEntity
import com.autosphere.app.domain.model.SocialAccount
import com.autosphere.app.domain.repository.AccountRepository
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class AccountRepositoryImpl @Inject constructor(
    private val dao: AccountDao,
    private val secureStorage: SecureStorage,
    @IoDispatcher private val io: CoroutineDispatcher,
) : AccountRepository {

    override fun observeAll(): Flow<List<SocialAccount>> =
        dao.observeAll().map { rows -> rows.map { it.toDomain() } }.flowOn(io)

    override fun observeActive(): Flow<List<SocialAccount>> =
        dao.observeActive().map { rows -> rows.map { it.toDomain() } }.flowOn(io)

    override fun observeById(id: String): Flow<SocialAccount?> =
        dao.observeById(id).map { it?.toDomain() }.flowOn(io)

    override suspend fun getById(id: String): SocialAccount? = dao.getById(id)?.toDomain()

    override suspend fun getActive(): List<SocialAccount> = dao.getActive().map { it.toDomain() }

    override suspend fun count(): Int = dao.count()

    override suspend fun upsert(
        account: SocialAccount,
        accessToken: String?,
    ): AppResult<Unit> = safeCall("save account") {
        // Token first: if the row were written first and the token write then
        // failed, the switcher would show an account that cannot publish.
        if (accessToken != null) {
            secureStorage.putString(account.oauthTokenKey, accessToken)
        }
        dao.upsert(account.toEntity())
    }

    override suspend fun setUsesCustomConfig(id: String, useCustom: Boolean): AppResult<Unit> =
        safeCall("set custom config flag") { dao.setUsesCustomConfig(id, useCustom) }

    override suspend fun setActive(id: String, active: Boolean): AppResult<Unit> =
        safeCall("set account active") { dao.setActive(id, active) }

    /**
     * Deletes the account row and its credential.
     *
     * The `account_configs` override goes with it via the schema's cascade, and
     * `prompts.accountId` is set to null by its own FK rule, so the user's queue
     * survives as global items.
     */
    override suspend fun delete(id: String): AppResult<Unit> = safeCall("delete account") {
        val account = dao.getById(id)
        dao.deleteById(id)
        account?.let { secureStorage.remove(it.oauthTokenKey) }
    }

    override suspend fun getAccessToken(id: String): String? {
        val account = dao.getById(id) ?: return null
        return secureStorage.getString(account.oauthTokenKey)?.takeIf { it.isNotBlank() }
    }
}
