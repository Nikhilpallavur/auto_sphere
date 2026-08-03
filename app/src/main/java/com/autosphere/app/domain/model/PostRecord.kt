package com.autosphere.app.domain.model

import java.time.Instant

/** Where a post went. */
enum class PostTarget {
    INSTAGRAM,
    FACEBOOK_PAGE,
}

/** Outcome of a publish attempt. */
enum class PostOutcome {
    PUBLISHED,
    FAILED,
}

/**
 * Immutable audit row for one publish attempt.
 *
 * History is append-only: a retry writes a second record rather than mutating
 * the first. That is what lets the dashboard show "3 attempts, 2 failures" and
 * lets the rate limiter count real publishes against Instagram's rolling
 * 24-hour cap.
 *
 * @property remotePostId the Instagram media id / Facebook post id. Null on
 *   failure.
 * @property captionSnapshot the caption exactly as sent. Kept because the draft
 *   may later be edited or deleted, and the audit trail must not change.
 */
data class PostRecord(
    val id: String,
    val promptId: String?,
    val target: PostTarget,
    val outcome: PostOutcome,
    val captionSnapshot: String,
    val mediaUrlSnapshot: String? = null,
    val remotePostId: String? = null,
    val permalink: String? = null,
    val errorMessage: String? = null,
    val attemptedAt: Instant = Instant.now(),
)
