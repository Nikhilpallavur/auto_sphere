package com.autosphere.app.data.local.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Upsert
import com.autosphere.app.data.local.entity.AccountConfigEntity
import com.autosphere.app.data.local.entity.GlobalConfigEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface ConfigDao {

    // ---- Global ----------------------------------------------------------

    @Query("SELECT * FROM global_config WHERE id = :id")
    fun observeGlobal(id: Int = GlobalConfigEntity.SINGLETON_ID): Flow<GlobalConfigEntity?>

    @Query("SELECT * FROM global_config WHERE id = :id")
    suspend fun getGlobal(id: Int = GlobalConfigEntity.SINGLETON_ID): GlobalConfigEntity?

    @Upsert
    suspend fun upsertGlobal(config: GlobalConfigEntity)

    // ---- Per account -----------------------------------------------------

    @Query("SELECT * FROM account_configs WHERE accountId = :accountId")
    fun observeForAccount(accountId: String): Flow<AccountConfigEntity?>

    @Query("SELECT * FROM account_configs WHERE accountId = :accountId")
    suspend fun getForAccount(accountId: String): AccountConfigEntity?

    @Upsert
    suspend fun upsertForAccount(config: AccountConfigEntity)

    /**
     * Removes an override. Called when the user flips an account back to
     * "Use global setup" — the row is dropped rather than kept around, so there
     * is never a stale override waiting to surprise them if they flip back.
     */
    @Query("DELETE FROM account_configs WHERE accountId = :accountId")
    suspend fun deleteForAccount(accountId: String)
}
