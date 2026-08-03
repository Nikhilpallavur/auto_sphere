package com.autosphere.app.domain.repository

import com.autosphere.app.core.common.AppResult
import com.autosphere.app.domain.model.PostRecord
import kotlinx.coroutines.flow.Flow
import java.time.Instant

/** Append-only publish audit log. */
interface PostHistoryRepository {

    fun observeRecent(limit: Int = 50): Flow<List<PostRecord>>

    suspend fun record(record: PostRecord): AppResult<Unit>

    /**
     * Number of *successful* publishes since [since]. The queue processor calls
     * this with `now - 24h` to enforce both the user's daily cap and Instagram's
     * hard limit of 50 posts per rolling 24 hours — exceeding it makes the Graph
     * API start rejecting containers outright.
     */
    suspend fun countPublishedSince(since: Instant): Int

    fun observePublishedCountSince(since: Instant): Flow<Int>
}
