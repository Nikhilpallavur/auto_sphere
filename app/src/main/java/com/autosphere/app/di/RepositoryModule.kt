package com.autosphere.app.di

import com.autosphere.app.data.local.prefs.EncryptedPrefsSecureStorage
import com.autosphere.app.data.local.prefs.SecureStorage
import com.autosphere.app.data.remote.ai.AiProviderFactoryImpl
import com.autosphere.app.data.remote.ai.OpenAiContentGenerator
import com.autosphere.app.data.remote.meta.MetaPublishingRepositoryImpl
import com.autosphere.app.data.repository.AccountRepositoryImpl
import com.autosphere.app.data.repository.CoilMediaPrefetcher
import com.autosphere.app.data.repository.ConfigRepositoryImpl
import com.autosphere.app.data.repository.CredentialsRepositoryImpl
import com.autosphere.app.data.repository.DraftRepositoryImpl
import com.autosphere.app.data.repository.PostHistoryRepositoryImpl
import com.autosphere.app.data.repository.PromptRepositoryImpl
import com.autosphere.app.data.repository.SettingsRepositoryImpl
import com.autosphere.app.data.repository.ThemeRepositoryImpl
import com.autosphere.app.domain.repository.AccountRepository
import com.autosphere.app.domain.repository.AiProviderFactory
import com.autosphere.app.domain.repository.ConfigRepository
import com.autosphere.app.domain.repository.ContentGenerator
import com.autosphere.app.domain.repository.CredentialsRepository
import com.autosphere.app.domain.repository.DraftRepository
import com.autosphere.app.domain.repository.MediaPrefetcher
import com.autosphere.app.domain.repository.PostHistoryRepository
import com.autosphere.app.domain.repository.PromptRepository
import com.autosphere.app.domain.repository.PublishingRepository
import com.autosphere.app.domain.repository.SettingsRepository
import com.autosphere.app.domain.repository.ThemeRepository
import dagger.Binds
import dagger.Module
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

/**
 * Binds domain interfaces to their data-layer implementations.
 *
 * `@Binds` rather than `@Provides` because Dagger can generate the binding
 * directly from the constructor with no factory method body — swapping an
 * implementation (say, OpenAI for Replicate) is a one-line change here.
 */
@Module
@InstallIn(SingletonComponent::class)
abstract class RepositoryModule {

    @Binds
    @Singleton
    abstract fun bindSecureStorage(impl: EncryptedPrefsSecureStorage): SecureStorage

    @Binds
    @Singleton
    abstract fun bindCredentialsRepository(impl: CredentialsRepositoryImpl): CredentialsRepository

    @Binds
    @Singleton
    abstract fun bindSettingsRepository(impl: SettingsRepositoryImpl): SettingsRepository

    @Binds
    @Singleton
    abstract fun bindPromptRepository(impl: PromptRepositoryImpl): PromptRepository

    @Binds
    @Singleton
    abstract fun bindDraftRepository(impl: DraftRepositoryImpl): DraftRepository

    @Binds
    @Singleton
    abstract fun bindPostHistoryRepository(impl: PostHistoryRepositoryImpl): PostHistoryRepository

    @Binds
    @Singleton
    abstract fun bindThemeRepository(impl: ThemeRepositoryImpl): ThemeRepository

    @Binds
    @Singleton
    abstract fun bindAccountRepository(impl: AccountRepositoryImpl): AccountRepository

    @Binds
    @Singleton
    abstract fun bindConfigRepository(impl: ConfigRepositoryImpl): ConfigRepository

    @Binds
    @Singleton
    abstract fun bindContentGenerator(impl: OpenAiContentGenerator): ContentGenerator

    @Binds
    @Singleton
    abstract fun bindAiProviderFactory(impl: AiProviderFactoryImpl): AiProviderFactory

    @Binds
    @Singleton
    abstract fun bindPublishingRepository(impl: MetaPublishingRepositoryImpl): PublishingRepository

    @Binds
    @Singleton
    abstract fun bindMediaPrefetcher(impl: CoilMediaPrefetcher): MediaPrefetcher
}
