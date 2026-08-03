package com.autosphere.app.di

import com.autosphere.app.core.common.ApplicationScope
import com.autosphere.app.core.common.DefaultDispatcher
import com.autosphere.app.core.common.IoDispatcher
import com.autosphere.app.core.common.MainDispatcher
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import javax.inject.Singleton

/**
 * Provides dispatchers and the process-scoped [CoroutineScope].
 *
 * Tests replace this module (or the individual bindings) with test dispatchers.
 */
@Module
@InstallIn(SingletonComponent::class)
object CoroutinesModule {

    @Provides
    @IoDispatcher
    fun provideIoDispatcher(): CoroutineDispatcher = Dispatchers.IO

    @Provides
    @DefaultDispatcher
    fun provideDefaultDispatcher(): CoroutineDispatcher = Dispatchers.Default

    @Provides
    @MainDispatcher
    fun provideMainDispatcher(): CoroutineDispatcher = Dispatchers.Main.immediate

    /**
     * Lives as long as the process. Use for fire-and-forget work that must
     * outlive a ViewModel (e.g. persisting a token right after OAuth returns).
     * [SupervisorJob] keeps one failed child from cancelling the others.
     */
    @Provides
    @Singleton
    @ApplicationScope
    fun provideApplicationScope(
        @DefaultDispatcher dispatcher: CoroutineDispatcher,
    ): CoroutineScope = CoroutineScope(SupervisorJob() + dispatcher)
}
