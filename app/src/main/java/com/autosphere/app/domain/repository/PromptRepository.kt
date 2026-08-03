package com.autosphere.app.domain.repository

import com.autosphere.app.core.common.AppResult
import com.autosphere.app.domain.model.PromptItem
import com.autosphere.app.domain.model.PromptStatus
import kotlinx.coroutines.flow.Flow
import java.time.Instant

/**
 * The prompt queue.
 *
 * Reads are [Flow]s so the UI updates itself when a background Worker changes a
 * row; writes are suspending and return [AppResult] so callers never have to
 * catch SQLite exceptions.
 */
interface PromptRepository {

    /** All prompts, newest schedule first. Backed by an observable Room query. */
    fun observeAll(): Flow<List<PromptItem>>

    fun observeByStatus(status: PromptStatus): Flow<List<PromptItem>>

    /**
     * Queue for one account. The Queue tab uses this when the top-bar switcher
     * is on a specific account, and [observeAll] when it is on "Global".
     */
    fun observeByAccount(accountId: String): Flow<List<PromptItem>>

    /** Count per status — drives the dashboard counters without loading rows. */
    fun observeStatusCounts(): Flow<Map<PromptStatus, Int>>

    /** The next item that will fire, or null when the queue is idle. */
    fun observeNextScheduled(): Flow<PromptItem?>

    suspend fun getById(id: String): PromptItem?

    /**
     * Items whose scheduled time has passed and that are still [PromptStatus.PENDING].
     * Ordered oldest-first so a phone that was offline catches up in order.
     *
     * @param limit hard cap so one queue pass cannot exhaust the daily post budget.
     */
    suspend fun getDuePrompts(now: Instant, limit: Int): List<PromptItem>

    /**
     * Due items owned by [accountId], plus unowned global items. Used by the
     * per-account automation pass.
     */
    suspend fun getDuePromptsForAccount(
        accountId: String,
        now: Instant,
        limit: Int,
    ): List<PromptItem>

    /** Moves an item to another account, or to the global pool when null. */
    suspend fun assignAccount(id: String, accountId: String?): AppResult<Unit>

    suspend fun upsert(prompt: PromptItem): AppResult<Unit>

    /** Bulk insert used by JSON import and theme seeding. */
    suspend fun upsertAll(prompts: List<PromptItem>): AppResult<Int>

    suspend fun updateStatus(
        id: String,
        status: PromptStatus,
        error: String? = null,
    ): AppResult<Unit>

    suspend fun incrementAttempt(id: String): AppResult<Unit>

    suspend fun delete(id: String): AppResult<Unit>

    suspend fun deleteAll(): AppResult<Unit>

    /**
     * Resets rows left in a transient state ([PromptStatus.GENERATING] /
     * [PromptStatus.PUBLISHING]) by a Worker that was killed mid-run. Called on
     * every queue pass before picking up new work.
     */
    suspend fun recoverStaleInFlight(): AppResult<Int>
}
