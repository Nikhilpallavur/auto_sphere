package com.autosphere.app.data.repository

import com.autosphere.app.core.common.AppResult
import com.autosphere.app.core.common.IoDispatcher
import com.autosphere.app.core.common.safeCall
import com.autosphere.app.data.local.dao.DraftDao
import com.autosphere.app.data.mapper.toDomain
import com.autosphere.app.data.mapper.toEntity
import com.autosphere.app.domain.model.GeneratedDraft
import com.autosphere.app.domain.repository.DraftRepository
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class DraftRepositoryImpl @Inject constructor(
    private val dao: DraftDao,
    @IoDispatcher private val io: CoroutineDispatcher,
) : DraftRepository {

    override fun observeAll(): Flow<List<GeneratedDraft>> =
        dao.observeAll().map { rows -> rows.map { it.toDomain() } }.flowOn(io)

    override fun observeById(id: String): Flow<GeneratedDraft?> =
        dao.observeById(id).map { it?.toDomain() }.flowOn(io)

    override suspend fun getById(id: String): GeneratedDraft? = dao.getById(id)?.toDomain()

    override suspend fun getByPromptId(promptId: String): GeneratedDraft? =
        dao.getByPromptId(promptId)?.toDomain()

    override suspend fun upsert(draft: GeneratedDraft): AppResult<Unit> =
        safeCall("upsert draft") { dao.upsert(draft.toEntity()) }

    override suspend fun updateCaption(id: String, caption: String): AppResult<Unit> =
        safeCall("update draft caption") { dao.updateCaption(id, caption) }

    override suspend fun delete(id: String): AppResult<Unit> =
        safeCall("delete draft") { dao.deleteById(id) }
}
