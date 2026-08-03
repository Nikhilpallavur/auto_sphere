package com.autosphere.app.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import com.autosphere.app.domain.model.MediaType
import com.autosphere.app.domain.model.PromptStatus

/**
 * A queue item as stored on disk.
 *
 * Indices are chosen for the one query that runs on every background pass —
 * "pending items whose time has come" — which filters on `status` and orders by
 * `scheduledAt`. Without the composite index that query degrades to a full table
 * scan, which matters once a user imports a few thousand prompts.
 */
@Entity(
    tableName = "prompts",
    foreignKeys = [
        ForeignKey(
            entity = AccountEntity::class,
            parentColumns = ["id"],
            childColumns = ["accountId"],
            // SET NULL, not CASCADE: disconnecting an account should not silently
            // destroy the prompts the user wrote for it. They fall back to the
            // global pool and can be reassigned.
            onDelete = ForeignKey.SET_NULL,
        ),
    ],
    indices = [
        Index(value = ["status", "scheduledAt"]),
        Index(value = ["themeTag"]),
        Index(value = ["accountId"]),
    ],
)
data class PromptEntity(
    @PrimaryKey val id: String,

    /**
     * Owning account, or null for a global item that any account may pick up.
     * Nullable by design — the queue exists before the first account is linked.
     */
    val accountId: String?,

    val mediaPrompt: String,
    val captionPrompt: String?,

    /** Ready-made public HTTPS image, used instead of generating one. */
    val imageUrl: String?,

    val mediaType: MediaType,
    val themeTag: String?,

    /** JSON-encoded `List<String>` — see `Converters`. */
    val hashtags: String,

    /** Epoch millis (UTC). */
    val scheduledAt: Long,

    val status: PromptStatus,

    /** Null means "inherit the global approval setting". */
    val requiresApproval: Boolean?,

    val sourceQueueName: String?,

    @ColumnInfo(defaultValue = "0")
    val attemptCount: Int,

    val lastError: String?,

    val createdAt: Long,
    val updatedAt: Long,
)
