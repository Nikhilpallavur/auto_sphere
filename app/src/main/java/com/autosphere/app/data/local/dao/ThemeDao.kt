package com.autosphere.app.data.local.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import com.autosphere.app.data.local.entity.ThemeEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface ThemeDao {

    @Query("SELECT * FROM themes ORDER BY isBuiltIn DESC, name ASC")
    fun observeAll(): Flow<List<ThemeEntity>>

    @Query("SELECT * FROM themes WHERE id = :id")
    suspend fun getById(id: String): ThemeEntity?

    @Query("SELECT COUNT(*) FROM themes")
    suspend fun count(): Int

    @Upsert
    suspend fun upsert(theme: ThemeEntity)

    @Upsert
    suspend fun upsertAll(themes: List<ThemeEntity>)

    /** Built-in themes are protected from deletion at the query level. */
    @Query("DELETE FROM themes WHERE id = :id AND isBuiltIn = 0")
    suspend fun deleteUserTheme(id: String)
}
