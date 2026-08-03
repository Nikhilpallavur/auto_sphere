package com.autosphere.app.data.local.entity

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Generated content awaiting publication.
 *
 * The foreign key cascades: deleting a prompt deletes its draft, because a draft
 * without its instruction cannot be regenerated and is meaningless on its own.
 * Published *history*, by contrast, deliberately has no such cascade — the audit
 * trail must survive queue cleanup.
 */
@Entity(
    tableName = "drafts",
    foreignKeys = [
        ForeignKey(
            entity = PromptEntity::class,
            parentColumns = ["id"],
            childColumns = ["promptId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index(value = ["promptId"], unique = true)],
)
data class DraftEntity(
    @PrimaryKey val id: String,
    val promptId: String,
    val caption: String,
    val mediaUrl: String?,

    /** Epoch millis when [mediaUrl] stops resolving; null = never expires. */
    val mediaExpiresAt: Long?,

    /** True once the user hand-edited the caption. */
    val userEdited: Boolean,

    val createdAt: Long,
)
