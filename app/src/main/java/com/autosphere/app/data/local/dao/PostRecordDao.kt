package com.autosphere.app.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.autosphere.app.data.local.entity.PostRecordEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface PostRecordDao {

    @Query("SELECT * FROM post_history ORDER BY attemptedAt DESC LIMIT :limit")
    fun observeRecent(limit: Int): Flow<List<PostRecordEntity>>

    /** History is append-only; a duplicate id is a bug, so let it abort. */
    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(record: PostRecordEntity)

    /**
     * Successful publishes since [since] (epoch millis). Drives both the user's
     * daily cap and Instagram's hard 50-per-24h limit.
     */
    @Query("SELECT COUNT(*) FROM post_history WHERE outcome = 'PUBLISHED' AND attemptedAt >= :since")
    suspend fun countPublishedSince(since: Long): Int

    @Query("SELECT COUNT(*) FROM post_history WHERE outcome = 'PUBLISHED' AND attemptedAt >= :since")
    fun observePublishedCountSince(since: Long): Flow<Int>
}
