package com.autosphere.app.data.local.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * The "Global / Default" automation setup, applied to every account that has not
 * opted into a custom one.
 *
 * Single-row table pinned to [SINGLETON_ID]. A fixed primary key makes "upsert
 * the global config" a plain `INSERT OR REPLACE` and makes a second row
 * impossible — safer than a settings table of loose key/value pairs where a
 * typo silently creates a new setting.
 */
@Entity(tableName = "global_config")
data class GlobalConfigEntity(
    @PrimaryKey val id: Int = SINGLETON_ID,

    val defaultAiProviderName: String,
    val defaultApiKeyAlias: String,
    val defaultCustomBaseUrl: String?,
    val defaultTextModel: String,
    val defaultImageModel: String,

    val defaultGenerationTimeMinutes: Int,
    val defaultPostingWindowStartMinutes: Int,
    val defaultPostingWindowEndMinutes: Int,

    val defaultAutoPostEnabled: Boolean,
    val defaultThemeTag: String?,

    val defaultCheckIntervalMinutes: Long,
    val defaultDailyPostLimit: Int,
) {
    companion object {
        const val SINGLETON_ID = 1
    }
}
