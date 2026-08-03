package com.autosphere.app.data.local.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Upsert
import com.autosphere.app.data.local.entity.AccountEntity
import com.autosphere.app.data.local.entity.AccountWithConfig
import kotlinx.coroutines.flow.Flow

@Dao
interface AccountDao {

    @Query("SELECT * FROM accounts ORDER BY createdAt ASC")
    fun observeAll(): Flow<List<AccountEntity>>

    @Query("SELECT * FROM accounts WHERE isActive = 1 ORDER BY createdAt ASC")
    fun observeActive(): Flow<List<AccountEntity>>

    @Query("SELECT * FROM accounts WHERE id = :id")
    fun observeById(id: String): Flow<AccountEntity?>

    @Query("SELECT * FROM accounts WHERE id = :id")
    suspend fun getById(id: String): AccountEntity?

    @Query("SELECT * FROM accounts WHERE isActive = 1 ORDER BY createdAt ASC")
    suspend fun getActive(): List<AccountEntity>

    /**
     * Accounts joined with their override rows in a single pass — this is what
     * the WorkManager worker reads at the start of every automation cycle.
     */
    @Transaction
    @Query("SELECT * FROM accounts WHERE isActive = 1 ORDER BY createdAt ASC")
    suspend fun getActiveWithConfig(): List<AccountWithConfig>

    @Transaction
    @Query("SELECT * FROM accounts WHERE id = :id")
    suspend fun getWithConfig(id: String): AccountWithConfig?

    @Query("SELECT COUNT(*) FROM accounts")
    suspend fun count(): Int

    @Upsert
    suspend fun upsert(account: AccountEntity)

    @Query("UPDATE accounts SET usesCustomConfig = :useCustom WHERE id = :id")
    suspend fun setUsesCustomConfig(id: String, useCustom: Boolean)

    @Query("UPDATE accounts SET isActive = :active WHERE id = :id")
    suspend fun setActive(id: String, active: Boolean)

    @Query("DELETE FROM accounts WHERE id = :id")
    suspend fun deleteById(id: String)
}
