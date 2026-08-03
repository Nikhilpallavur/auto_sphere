package com.autosphere.app.data.local.migration

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

/**
 * Schema history.
 *
 * Migrations are written by hand and the schema JSON is checked in, so an
 * upgrade never destroys a user's queue. This app has no server copy of
 * anything — a destructive fallback would mean permanent data loss, so there is
 * deliberately no `fallbackToDestructiveMigration()` anywhere in the build.
 */
object Migrations {

    /**
     * v1 → v2: multi-account support.
     *
     * Adds the account, per-account config and global config tables, and links
     * prompts to an owning account.
     *
     * `prompts` has to be **rebuilt** rather than altered: SQLite's
     * `ALTER TABLE ... ADD COLUMN` cannot add a foreign key, and Room validates
     * the live schema against the generated one at open time — a missing FK
     * clause would abort startup with an IllegalStateException on every launch.
     */
    val MIGRATION_1_2 = object : Migration(1, 2) {
        override fun migrate(db: SupportSQLiteDatabase) {
            // ---- accounts ------------------------------------------------
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `accounts` (
                    `id` TEXT NOT NULL,
                    `platformName` TEXT NOT NULL,
                    `profileName` TEXT NOT NULL,
                    `avatarUrl` TEXT,
                    `oauthTokenKey` TEXT NOT NULL,
                    `usesCustomConfig` INTEGER NOT NULL DEFAULT 0,
                    `remoteUserId` TEXT,
                    `pageId` TEXT,
                    `tokenExpiresAt` INTEGER,
                    `isActive` INTEGER NOT NULL DEFAULT 1,
                    `createdAt` INTEGER NOT NULL,
                    PRIMARY KEY(`id`)
                )
                """.trimIndent(),
            )
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_accounts_platformName` ON `accounts` (`platformName`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_accounts_isActive` ON `accounts` (`isActive`)")

            // ---- account_configs -----------------------------------------
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `account_configs` (
                    `accountId` TEXT NOT NULL,
                    `aiProviderName` TEXT NOT NULL,
                    `apiKeyAlias` TEXT NOT NULL,
                    `customBaseUrl` TEXT,
                    `textModel` TEXT NOT NULL,
                    `imageModel` TEXT NOT NULL,
                    `generationTimeMinutes` INTEGER NOT NULL,
                    `postingWindowStartMinutes` INTEGER NOT NULL,
                    `postingWindowEndMinutes` INTEGER NOT NULL,
                    `autoPostEnabled` INTEGER NOT NULL,
                    `customThemeTag` TEXT,
                    `checkIntervalMinutes` INTEGER NOT NULL,
                    `dailyPostLimit` INTEGER NOT NULL,
                    PRIMARY KEY(`accountId`),
                    FOREIGN KEY(`accountId`) REFERENCES `accounts`(`id`)
                        ON UPDATE NO ACTION ON DELETE CASCADE
                )
                """.trimIndent(),
            )

            // ---- global_config -------------------------------------------
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `global_config` (
                    `id` INTEGER NOT NULL,
                    `defaultAiProviderName` TEXT NOT NULL,
                    `defaultApiKeyAlias` TEXT NOT NULL,
                    `defaultCustomBaseUrl` TEXT,
                    `defaultTextModel` TEXT NOT NULL,
                    `defaultImageModel` TEXT NOT NULL,
                    `defaultGenerationTimeMinutes` INTEGER NOT NULL,
                    `defaultPostingWindowStartMinutes` INTEGER NOT NULL,
                    `defaultPostingWindowEndMinutes` INTEGER NOT NULL,
                    `defaultAutoPostEnabled` INTEGER NOT NULL,
                    `defaultThemeTag` TEXT,
                    `defaultCheckIntervalMinutes` INTEGER NOT NULL,
                    `defaultDailyPostLimit` INTEGER NOT NULL,
                    PRIMARY KEY(`id`)
                )
                """.trimIndent(),
            )

            // ---- prompts: rebuild with accountId + FK ---------------------
            db.execSQL(
                """
                CREATE TABLE IF NOT EXISTS `prompts_new` (
                    `id` TEXT NOT NULL,
                    `accountId` TEXT,
                    `mediaPrompt` TEXT NOT NULL,
                    `captionPrompt` TEXT,
                    `mediaType` TEXT NOT NULL,
                    `themeTag` TEXT,
                    `hashtags` TEXT NOT NULL,
                    `scheduledAt` INTEGER NOT NULL,
                    `status` TEXT NOT NULL,
                    `requiresApproval` INTEGER,
                    `sourceQueueName` TEXT,
                    `attemptCount` INTEGER NOT NULL DEFAULT 0,
                    `lastError` TEXT,
                    `createdAt` INTEGER NOT NULL,
                    `updatedAt` INTEGER NOT NULL,
                    PRIMARY KEY(`id`),
                    FOREIGN KEY(`accountId`) REFERENCES `accounts`(`id`)
                        ON UPDATE NO ACTION ON DELETE SET NULL
                )
                """.trimIndent(),
            )

            // Existing rows predate accounts, so they become global items.
            db.execSQL(
                """
                INSERT INTO `prompts_new` (
                    `id`, `accountId`, `mediaPrompt`, `captionPrompt`, `mediaType`, `themeTag`,
                    `hashtags`, `scheduledAt`, `status`, `requiresApproval`, `sourceQueueName`,
                    `attemptCount`, `lastError`, `createdAt`, `updatedAt`
                )
                SELECT
                    `id`, NULL, `mediaPrompt`, `captionPrompt`, `mediaType`, `themeTag`,
                    `hashtags`, `scheduledAt`, `status`, `requiresApproval`, `sourceQueueName`,
                    `attemptCount`, `lastError`, `createdAt`, `updatedAt`
                FROM `prompts`
                """.trimIndent(),
            )

            db.execSQL("DROP TABLE `prompts`")
            db.execSQL("ALTER TABLE `prompts_new` RENAME TO `prompts`")

            // Indices do not survive the rename; recreate all three.
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_prompts_status_scheduledAt` ON `prompts` (`status`, `scheduledAt`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_prompts_themeTag` ON `prompts` (`themeTag`)")
            db.execSQL("CREATE INDEX IF NOT EXISTS `index_prompts_accountId` ON `prompts` (`accountId`)")
        }
    }

    /**
     * v2 → v3: let a prompt carry a ready-made image URL.
     *
     * A plain `ADD COLUMN` is safe here — no foreign key or index changes — so
     * unlike the v1→v2 migration the table does not need rebuilding.
     */
    val MIGRATION_2_3 = object : Migration(2, 3) {
        override fun migrate(db: SupportSQLiteDatabase) {
            db.execSQL("ALTER TABLE `prompts` ADD COLUMN `imageUrl` TEXT")
        }
    }

    val ALL = arrayOf(MIGRATION_1_2, MIGRATION_2_3)
}
