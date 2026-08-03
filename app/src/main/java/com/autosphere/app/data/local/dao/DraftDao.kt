package com.autosphere.app.data.local.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import com.autosphere.app.data.local.entity.DraftEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface DraftDao {

    @Query("SELECT * FROM drafts ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<DraftEntity>>

    @Query("SELECT * FROM drafts WHERE id = :id")
    fun observeById(id: String): Flow<DraftEntity?>

    @Query("SELECT * FROM drafts WHERE id = :id")
    suspend fun getById(id: String): DraftEntity?

    @Query("SELECT * FROM drafts WHERE promptId = :promptId")
    suspend fun getByPromptId(promptId: String): DraftEntity?

    @Upsert
    suspend fun upsert(draft: DraftEntity)

    /** Always flips `userEdited`, which suppresses caption regeneration. */
    @Query("UPDATE drafts SET caption = :caption, userEdited = 1 WHERE id = :id")
    suspend fun updateCaption(id: String, caption: String)

    @Query("DELETE FROM drafts WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM drafts WHERE promptId = :promptId")
    suspend fun deleteByPromptId(promptId: String)
}
