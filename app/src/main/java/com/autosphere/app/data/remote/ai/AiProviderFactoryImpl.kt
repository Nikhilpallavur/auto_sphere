package com.autosphere.app.data.remote.ai

import com.autosphere.app.domain.model.AiProviderType
import com.autosphere.app.domain.model.AutomationConfig
import com.autosphere.app.domain.repository.AiProvider
import com.autosphere.app.domain.repository.AiProviderFactory
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Builds a provider for one resolved configuration.
 *
 * The Retrofit clients are injected once and shared; only the thin provider
 * wrapper is per-call, so switching an account between OpenAI and Gemini costs
 * an object allocation rather than a new connection pool.
 */
@Singleton
class AiProviderFactoryImpl @Inject constructor(
    private val openAiCompatibleApi: OpenAiCompatibleApi,
    private val geminiApi: GeminiApi,
) : AiProviderFactory {

    override fun create(config: AutomationConfig, apiKey: String?): AiProvider =
        when (config.provider) {
            AiProviderType.GEMINI -> GeminiProvider(
                api = geminiApi,
                config = config,
                apiKey = apiKey,
            )

            // OpenAI, Kimi and Custom/Ollama all speak the same REST dialect;
            // only the base URL and capabilities differ, and both come from the
            // enum and the config.
            AiProviderType.OPENAI,
            AiProviderType.KIMI,
            AiProviderType.CUSTOM,
            -> OpenAiCompatibleProvider(
                type = config.provider,
                api = openAiCompatibleApi,
                config = config,
                apiKey = apiKey,
            )
        }
}
