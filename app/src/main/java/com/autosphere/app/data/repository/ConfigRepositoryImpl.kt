package com.autosphere.app.data.repository

import com.autosphere.app.core.common.AppResult
import com.autosphere.app.core.common.IoDispatcher
import com.autosphere.app.core.common.safeCall
import com.autosphere.app.data.local.dao.AccountDao
import com.autosphere.app.data.local.dao.ConfigDao
import com.autosphere.app.data.mapper.toAccountEntity
import com.autosphere.app.data.mapper.toDomain
import com.autosphere.app.data.mapper.toGlobalEntity
import com.autosphere.app.domain.model.AiProviderType
import com.autosphere.app.domain.model.AutomationConfig
import com.autosphere.app.domain.model.ResolvedAccountConfig
import com.autosphere.app.domain.model.SocialAccount
import com.autosphere.app.domain.repository.ConfigRepository
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class ConfigRepositoryImpl @Inject constructor(
    private val configDao: ConfigDao,
    private val accountDao: AccountDao,
    @IoDispatcher private val io: CoroutineDispatcher,
) : ConfigRepository {

    // ---- Global ----------------------------------------------------------

    override fun observeGlobalConfig(): Flow<AutomationConfig> =
        configDao.observeGlobal().map { it?.toDomain() ?: defaultGlobalConfig() }.flowOn(io)

    override suspend fun getGlobalConfig(): AutomationConfig =
        configDao.getGlobal()?.toDomain() ?: defaultGlobalConfig()

    override suspend fun updateGlobalConfig(config: AutomationConfig): AppResult<Unit> =
        safeCall("update global config") { configDao.upsertGlobal(config.toGlobalEntity()) }

    override suspend fun ensureGlobalConfig(): AppResult<Unit> =
        safeCall("seed global config") {
            if (configDao.getGlobal() == null) {
                configDao.upsertGlobal(defaultGlobalConfig().toGlobalEntity())
            }
        }

    // ---- Per account -----------------------------------------------------

    override fun observeAccountConfig(accountId: String): Flow<AutomationConfig?> =
        configDao.observeForAccount(accountId).map { it?.toDomain() }.flowOn(io)

    override suspend fun getAccountConfig(accountId: String): AutomationConfig? =
        configDao.getForAccount(accountId)?.toDomain()

    override suspend fun updateAccountConfig(
        accountId: String,
        config: AutomationConfig,
    ): AppResult<Unit> = safeCall("update account config") {
        configDao.upsertForAccount(config.toAccountEntity(accountId))
        // Saving an override implies using it. Making the caller set the flag
        // separately is how you end up with an override row that silently has no
        // effect.
        accountDao.setUsesCustomConfig(accountId, true)
    }

    override suspend fun clearAccountConfig(accountId: String): AppResult<Unit> =
        safeCall("clear account config") {
            configDao.deleteForAccount(accountId)
            accountDao.setUsesCustomConfig(accountId, false)
        }

    // ---- Resolution ------------------------------------------------------

    /**
     * Resolution rule, in one place:
     * use the account's override only when the account is flagged for it *and*
     * the row actually exists. A flag without a row falls back to global rather
     * than failing — that state is reachable if a delete half-completed.
     */
    override suspend fun resolveFor(accountId: String): ResolvedAccountConfig? {
        val row = accountDao.getWithConfig(accountId) ?: return null
        val account = row.account.toDomain()
        val override = row.config?.toDomain()?.takeIf { row.account.usesCustomConfig }

        return ResolvedAccountConfig(
            account = account,
            config = override ?: getGlobalConfig(),
            isCustom = override != null,
        )
    }

    override suspend fun resolveForAllActive(): List<ResolvedAccountConfig> {
        // Read the global row once instead of per account.
        val global = getGlobalConfig()

        return accountDao.getActiveWithConfig().map { row ->
            val override = row.config?.toDomain()?.takeIf { row.account.usesCustomConfig }
            ResolvedAccountConfig(
                account = row.account.toDomain(),
                config = override ?: global,
                isCustom = override != null,
            )
        }
    }

    /**
     * Defaults for a fresh install: OpenAI, generate at 08:00, post between
     * 09:00 and 21:00, and **auto-post off** — publishing unreviewed AI output
     * to someone's real audience is not a sane default.
     */
    private fun defaultGlobalConfig() = AutomationConfig(
        provider = AiProviderType.OPENAI,
        apiKeyAlias = SocialAccount.apiKeyAliasFor(
            SocialAccount.GLOBAL_SCOPE,
            AiProviderType.OPENAI,
        ),
        textModel = AiProviderType.OPENAI.defaultTextModel,
        imageModel = AiProviderType.OPENAI.defaultImageModel.orEmpty(),
        autoPostEnabled = false,
    )
}
