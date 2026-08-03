package com.autosphere.app.data.repository

import com.autosphere.app.core.common.AppResult
import com.autosphere.app.core.common.IoDispatcher
import com.autosphere.app.core.common.safeCall
import com.autosphere.app.data.local.dao.PostRecordDao
import com.autosphere.app.data.mapper.toDomain
import com.autosphere.app.data.mapper.toEntity
import com.autosphere.app.domain.model.PostRecord
import com.autosphere.app.domain.repository.PostHistoryRepository
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import java.time.Instant
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class PostHistoryRepositoryImpl @Inject constructor(
    private val dao: PostRecordDao,
    @IoDispatcher private val io: CoroutineDispatcher,
) : PostHistoryRepository {

    override fun observeRecent(limit: Int): Flow<List<PostRecord>> =
        dao.observeRecent(limit).map { rows -> rows.map { it.toDomain() } }.flowOn(io)

    override suspend fun record(record: PostRecord): AppResult<Unit> =
        safeCall("record post history") { dao.insert(record.toEntity()) }

    override suspend fun countPublishedSince(since: Instant): Int =
        dao.countPublishedSince(since.toEpochMilli())

    override fun observePublishedCountSince(since: Instant): Flow<Int> =
        dao.observePublishedCountSince(since.toEpochMilli()).flowOn(io)
}
