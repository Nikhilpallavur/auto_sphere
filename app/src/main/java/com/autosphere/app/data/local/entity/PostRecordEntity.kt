package com.autosphere.app.data.local.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.autosphere.app.domain.model.PostOutcome
import com.autosphere.app.domain.model.PostTarget

/**
 * Append-only publish log.
 *
 * `promptId` is intentionally *not* a foreign key: history must outlive the
 * prompt that produced it, so the user can still see what was posted after
 * clearing the queue.
 *
 * The `(outcome, attemptedAt)` index serves the rate-limit query
 * ("successful publishes in the last 24h"), which runs before every publish.
 */
@Entity(
    tableName = "post_history",
    indices = [
        Index(value = ["outcome", "attemptedAt"]),
        Index(value = ["promptId"]),
    ],
)
data class PostRecordEntity(
    @PrimaryKey val id: String,
    val promptId: String?,
    val target: PostTarget,
    val outcome: PostOutcome,
    val captionSnapshot: String,
    val mediaUrlSnapshot: String?,
    val remotePostId: String?,
    val permalink: String?,
    val errorMessage: String?,
    val attemptedAt: Long,
)
