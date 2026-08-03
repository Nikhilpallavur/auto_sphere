package com.autosphere.app.data.local.dao

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Query
import androidx.room.Upsert
import com.autosphere.app.data.local.entity.PromptEntity
import com.autosphere.app.domain.model.PromptStatus
import kotlinx.coroutines.flow.Flow

/** Projection for the dashboard's per-status counters. */
data class StatusCount(
    val status: PromptStatus,
    val count: Int,
)

@Dao
interface PromptDao {

    @Query("SELECT * FROM prompts ORDER BY scheduledAt ASC")
    fun observeAll(): Flow<List<PromptEntity>>

    @Query("SELECT * FROM prompts WHERE status = :status ORDER BY scheduledAt ASC")
    fun observeByStatus(status: PromptStatus): Flow<List<PromptEntity>>

    /**
     * Queue for one account, used when the top-bar switcher is not on "Global".
     *
     * Includes unowned (`accountId IS NULL`) prompts, and **must** keep doing
     * so: [getDuePromptsForAccount] picks those up and publishes them, so
     * filtering them out here showed the user "Nothing queued" for items that
     * were about to post to their real audience — with no way to review, edit
     * or delete them. Any change to the ownership rule has to be made in both
     * queries at once or the screen starts lying about what the worker will do.
     */
    @Query(
        """
        SELECT * FROM prompts
        WHERE accountId = :accountId OR accountId IS NULL
        ORDER BY scheduledAt ASC
        """,
    )
    fun observeByAccount(accountId: String): Flow<List<PromptEntity>>

    @Query("SELECT status, COUNT(*) AS count FROM prompts GROUP BY status")
    fun observeStatusCounts(): Flow<List<StatusCount>>

    /**
     * Prompt texts already queued for a theme, used to seed without repeating.
     *
     * Derived from the queue rather than from a stored cursor on purpose: if the
     * user deletes a prompt it becomes available again, and the rule survives a
     * reinstall because it is reconstructed from the data itself.
     */
    @Query("SELECT mediaPrompt FROM prompts WHERE themeTag = :themeTag")
    suspend fun getPromptTextsForTheme(themeTag: String): List<String>

    /**
     * Latest scheduled time for a theme, or null when it has no items.
     *
     * Lets a follow-up batch continue the schedule instead of restarting at
     * "now" and interleaving itself with posts that are already queued.
     */
    @Query("SELECT MAX(scheduledAt) FROM prompts WHERE themeTag = :themeTag")
    suspend fun getLatestScheduledAt(themeTag: String): Long?

    @Query("SELECT * FROM prompts WHERE status = 'PENDING' ORDER BY scheduledAt ASC LIMIT 1")
    fun observeNextScheduled(): Flow<PromptEntity?>

    @Query("SELECT * FROM prompts WHERE id = :id")
    suspend fun getById(id: String): PromptEntity?

    /**
     * The hot path: due, pending, oldest first.
     *
     * `attemptCount < :maxAttempts` keeps a permanently-broken item from being
     * retried forever and burning the user's API credits.
     */
    @Query(
        """
        SELECT * FROM prompts
        WHERE status = 'PENDING'
          AND scheduledAt <= :now
          AND attemptCount < :maxAttempts
        ORDER BY scheduledAt ASC
        LIMIT :limit
        """,
    )
    suspend fun getDuePrompts(now: Long, limit: Int, maxAttempts: Int): List<PromptEntity>

    /**
     * Due items for one account.
     *
     * Unowned (`accountId IS NULL`) prompts are included so a global queue still
     * drains once accounts exist. They are claimed by whichever account's pass
     * reaches them first — the status transition to `GENERATING` is what stops a
     * second account picking up the same row.
     */
    @Query(
        """
        SELECT * FROM prompts
        WHERE status = 'PENDING'
          AND scheduledAt <= :now
          AND attemptCount < :maxAttempts
          AND (accountId = :accountId OR accountId IS NULL)
        ORDER BY scheduledAt ASC
        LIMIT :limit
        """,
    )
    suspend fun getDuePromptsForAccount(
        accountId: String,
        now: Long,
        limit: Int,
        maxAttempts: Int,
    ): List<PromptEntity>

    /** Moves a prompt to a different account, or to the global pool when null. */
    @Query("UPDATE prompts SET accountId = :accountId, updatedAt = :now WHERE id = :id")
    suspend fun assignAccount(id: String, accountId: String?, now: Long)

    @Upsert
    suspend fun upsert(prompt: PromptEntity)

    @Upsert
    suspend fun upsertAll(prompts: List<PromptEntity>)

    @Query("UPDATE prompts SET status = :status, lastError = :error, updatedAt = :now WHERE id = :id")
    suspend fun updateStatus(id: String, status: PromptStatus, error: String?, now: Long)

    @Query("UPDATE prompts SET attemptCount = attemptCount + 1, updatedAt = :now WHERE id = :id")
    suspend fun incrementAttempt(id: String, now: Long)

    /**
     * Resets rows abandoned in a transient state by a killed Worker.
     * Returns the number of rows recovered.
     */
    @Query(
        """
        UPDATE prompts
        SET status = 'PENDING', updatedAt = :now
        WHERE status IN ('GENERATING', 'PUBLISHING')
        """,
    )
    suspend fun recoverStaleInFlight(now: Long): Int

    @Delete
    suspend fun delete(prompt: PromptEntity)

    @Query("DELETE FROM prompts WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM prompts")
    suspend fun deleteAll()
}
