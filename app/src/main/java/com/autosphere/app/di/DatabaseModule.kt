package com.autosphere.app.di

import android.content.Context
import androidx.room.Room
import com.autosphere.app.core.common.AppConstants
import com.autosphere.app.data.local.AutoSphereDatabase
import com.autosphere.app.data.local.dao.AccountDao
import com.autosphere.app.data.local.dao.ConfigDao
import com.autosphere.app.data.local.dao.DraftDao
import com.autosphere.app.data.local.dao.PostRecordDao
import com.autosphere.app.data.local.dao.PromptDao
import com.autosphere.app.data.local.dao.ThemeDao
import com.autosphere.app.data.local.migration.Migrations
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {

    @Provides
    @Singleton
    fun provideDatabase(
        @ApplicationContext context: Context,
    ): AutoSphereDatabase = Room.databaseBuilder(
        context,
        AutoSphereDatabase::class.java,
        AppConstants.DATABASE_NAME,
    )
        // WAL lets the background Worker write while the UI reads, instead of
        // the two blocking each other — which matters because the queue
        // processor runs against the same DB the queue screen is observing.
        .setJournalMode(androidx.room.RoomDatabase.JournalMode.WRITE_AHEAD_LOGGING)
        // Hand-written migrations only. There is deliberately no destructive
        // fallback: with no backend, dropping the database means the user's
        // entire queue and post history are gone for good.
        .addMigrations(*Migrations.ALL)
        .build()

    @Provides
    fun providePromptDao(db: AutoSphereDatabase): PromptDao = db.promptDao()

    @Provides
    fun provideDraftDao(db: AutoSphereDatabase): DraftDao = db.draftDao()

    @Provides
    fun providePostRecordDao(db: AutoSphereDatabase): PostRecordDao = db.postRecordDao()

    @Provides
    fun provideThemeDao(db: AutoSphereDatabase): ThemeDao = db.themeDao()

    @Provides
    fun provideAccountDao(db: AutoSphereDatabase): AccountDao = db.accountDao()

    @Provides
    fun provideConfigDao(db: AutoSphereDatabase): ConfigDao = db.configDao()
}
