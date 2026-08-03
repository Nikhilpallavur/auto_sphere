package com.autosphere.app.data.local.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.PrimaryKey

/**
 * Per-account override of the global automation setup.
 *
 * A row exists only while the account has "Use custom setup" switched on. Using
 * `accountId` as the primary key enforces the one-config-per-account rule in the
 * schema rather than in code, and the cascade delete means removing an account
 * cannot leave an orphaned override behind.
 *
 * Column names mirror [GlobalConfigEntity] minus the `default` prefix so the two
 * map to the same domain model with no translation table.
 */
@Entity(
    tableName = "account_configs",
    foreignKeys = [
        ForeignKey(
            entity = AccountEntity::class,
            parentColumns = ["id"],
            childColumns = ["accountId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
)
data class AccountConfigEntity(
    @PrimaryKey val accountId: String,

    /** [com.autosphere.app.domain.model.AiProviderType] name. */
    val aiProviderName: String,

    /** SecureStorage key holding this account's AI credential. */
    val apiKeyAlias: String,

    /** Only meaningful for the Custom/Ollama provider. */
    val customBaseUrl: String?,

    val textModel: String,
    val imageModel: String,

    /** Minutes from midnight at which content is generated ahead of posting. */
    val generationTimeMinutes: Int,

    val postingWindowStartMinutes: Int,
    val postingWindowEndMinutes: Int,

    val autoPostEnabled: Boolean,

    /** Forces every post for this account through one theme's style. */
    val customThemeTag: String?,

    val checkIntervalMinutes: Long,
    val dailyPostLimit: Int,
)
