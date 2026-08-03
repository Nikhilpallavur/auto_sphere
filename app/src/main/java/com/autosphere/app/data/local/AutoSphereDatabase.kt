package com.autosphere.app.data.local

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.TypeConverters
import com.autosphere.app.data.local.converter.Converters
import com.autosphere.app.data.local.dao.AccountDao
import com.autosphere.app.data.local.dao.ConfigDao
import com.autosphere.app.data.local.dao.DraftDao
import com.autosphere.app.data.local.dao.PostRecordDao
import com.autosphere.app.data.local.dao.PromptDao
import com.autosphere.app.data.local.dao.ThemeDao
import com.autosphere.app.data.local.entity.AccountConfigEntity
import com.autosphere.app.data.local.entity.AccountEntity
import com.autosphere.app.data.local.entity.DraftEntity
import com.autosphere.app.data.local.entity.GlobalConfigEntity
import com.autosphere.app.data.local.entity.PostRecordEntity
import com.autosphere.app.data.local.entity.PromptEntity
import com.autosphere.app.data.local.entity.ThemeEntity

/**
 * The single on-device database. Everything the user owns lives here — there is
 * no server copy, which is the whole point of the architecture.
 *
 * `exportSchema = true` writes `app/schemas/<version>.json`. Those files are
 * checked in and are what makes migration tests possible; without them a future
 * schema change can only be verified by hand.
 *
 * ### Version history
 * - **1** — prompts, drafts, post history, themes.
 * - **2** — multi-account: `accounts`, `account_configs`, `global_config`, and
 *   `prompts.accountId`. See [com.autosphere.app.data.local.migration.Migrations].
 * - **3** — `prompts.imageUrl`, for posting a ready-made image instead of
 *   generating one.
 */
@Database(
    entities = [
        PromptEntity::class,
        DraftEntity::class,
        PostRecordEntity::class,
        ThemeEntity::class,
        AccountEntity::class,
        AccountConfigEntity::class,
        GlobalConfigEntity::class,
    ],
    version = 3,
    exportSchema = true,
)
@TypeConverters(Converters::class)
abstract class AutoSphereDatabase : RoomDatabase() {

    abstract fun promptDao(): PromptDao

    abstract fun draftDao(): DraftDao

    abstract fun postRecordDao(): PostRecordDao

    abstract fun themeDao(): ThemeDao

    abstract fun accountDao(): AccountDao

    abstract fun configDao(): ConfigDao
}
