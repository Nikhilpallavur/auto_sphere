package com.autosphere.app.data.repository

import com.autosphere.app.core.common.AppResult
import com.autosphere.app.core.common.IoDispatcher
import com.autosphere.app.core.common.safeCall
import com.autosphere.app.data.local.dao.PromptDao
import com.autosphere.app.data.mapper.toDomain
import com.autosphere.app.data.mapper.toEntity
import com.autosphere.app.domain.model.PromptItem
import com.autosphere.app.domain.model.PromptStatus
import com.autosphere.app.domain.repository.PromptRepository
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import java.time.Instant
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class PromptRepositoryImpl @Inject constructor(
    private val dao: PromptDao,
    @IoDispatcher private val io: CoroutineDispatcher,
) : PromptRepository {

    override fun observeAll(): Flow<List<PromptItem>> =
        dao.observeAll().map { rows -> rows.map { it.toDomain() } }.flowOn(io)

    override fun observeByStatus(status: PromptStatus): Flow<List<PromptItem>> =
        dao.observeByStatus(status).map { rows -> rows.map { it.toDomain() } }.flowOn(io)

    override fun observeByAccount(accountId: String): Flow<List<PromptItem>> =
        dao.observeByAccount(accountId).map { rows -> rows.map { it.toDomain() } }.flowOn(io)

    override fun observeStatusCounts(): Flow<Map<PromptStatus, Int>> =
        dao.observeStatusCounts()
            .map { counts -> counts.associate { it.status to it.count } }
            .flowOn(io)

    override fun observeNextScheduled(): Flow<PromptItem?> =
        dao.observeNextScheduled().map { it?.toDomain() }.flowOn(io)

    override suspend fun getById(id: String): PromptItem? = dao.getById(id)?.toDomain()

    override suspend fun getDuePrompts(now: Instant, limit: Int): List<PromptItem> =
        dao.getDuePrompts(
            now = now.toEpochMilli(),
            limit = limit,
            maxAttempts = PromptItem.MAX_ATTEMPTS,
        ).map { it.toDomain() }

    override suspend fun getDuePromptsForAccount(
        accountId: String,
        now: Instant,
        limit: Int,
    ): List<PromptItem> = dao.getDuePromptsForAccount(
        accountId = accountId,
        now = now.toEpochMilli(),
        limit = limit,
        maxAttempts = PromptItem.MAX_ATTEMPTS,
    ).map { it.toDomain() }

    override suspend fun assignAccount(id: String, accountId: String?): AppResult<Unit> =
        safeCall("assign prompt to account") {
            dao.assignAccount(id, accountId, System.currentTimeMillis())
        }

    override suspend fun upsert(prompt: PromptItem): AppResult<Unit> =
        safeCall("upsert prompt") {
            dao.upsert(prompt.copy(updatedAt = Instant.now()).toEntity())
        }

    override suspend fun upsertAll(prompts: List<PromptItem>): AppResult<Int> =
        safeCall("bulk upsert prompts") {
            // One transaction for the whole batch — importing a few thousand
            // prompts row-by-row would take seconds and hold the UI thread's
            // observers churning on every insert.
            dao.upsertAll(prompts.map { it.toEntity() })
            prompts.size
        }

    override suspend fun updateStatus(
        id: String,
        status: PromptStatus,
        error: String?,
    ): AppResult<Unit> = safeCall("update prompt status") {
        dao.updateStatus(id, status, error, System.currentTimeMillis())
    }

    override suspend fun incrementAttempt(id: String): AppResult<Unit> =
        safeCall("increment prompt attempt") {
            dao.incrementAttempt(id, System.currentTimeMillis())
        }

    override suspend fun delete(id: String): AppResult<Unit> =
        safeCall("delete prompt") { dao.deleteById(id) }

    override suspend fun deleteAll(): AppResult<Unit> =
        safeCall("clear queue") { dao.deleteAll() }

    override suspend fun recoverStaleInFlight(): AppResult<Int> =
        safeCall("recover stale prompts") {
            dao.recoverStaleInFlight(System.currentTimeMillis())
        }
}
