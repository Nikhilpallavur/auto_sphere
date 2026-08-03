package com.autosphere.app.data.repository

import com.autosphere.app.domain.model.AutomationConfig
import com.autosphere.app.domain.repository.AiProvider
import com.autosphere.app.domain.repository.AiProviderFactory
import com.autosphere.app.domain.repository.ConfigRepository
import com.autosphere.app.domain.repository.CredentialsRepository
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Turns a scope into a ready-to-use [AiProvider].
 *
 * This is the join point between the three moving parts: the resolved config
 * (global or per-account), the encrypted credential for that config's alias, and
 * the provider factory. Keeping it in one class means the Worker, the Settings
 * screen and the manual "Regenerate" button cannot each resolve a *slightly*
 * different provider.
 *
 * The key is read on every call rather than cached, so revoking it in Settings
 * takes effect on the very next generation instead of after a process restart.
 */
@Singleton
class AiProviderResolver @Inject constructor(
    private val configRepository: ConfigRepository,
    private val credentials: CredentialsRepository,
    private val factory: AiProviderFactory,
) {

    /** Provider for an explicit configuration. */
    suspend fun forConfig(config: AutomationConfig): AiProvider =
        factory.create(config, credentials.getApiKey(config.apiKeyAlias))

    /**
     * Provider for an account, honouring its override. Falls back to the global
     * configuration when [accountId] is null or unknown.
     */
    suspend fun forAccount(accountId: String?): AiProvider {
        val config = accountId
            ?.let { configRepository.resolveFor(it)?.config }
            ?: configRepository.getGlobalConfig()

        return forConfig(config)
    }
}
