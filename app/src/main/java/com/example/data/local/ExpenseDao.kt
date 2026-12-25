package com.example.data.local

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface ExpenseDao {
    @Query("SELECT * FROM expenses WHERE status != 'IGNORED' ORDER BY transactionTimeMillis DESC, id DESC")
    fun observeActiveExpenses(): Flow<List<ExpenseEntity>>

    @Query("SELECT * FROM expenses WHERE status = 'PENDING' ORDER BY createdAtMillis DESC")
    fun observePendingExpenses(): Flow<List<ExpenseEntity>>

    @Query("SELECT * FROM expenses ORDER BY transactionTimeMillis DESC")
    suspend fun getAllExpensesSnapshot(): List<ExpenseEntity>

    @Query("SELECT * FROM expenses WHERE id = :id")
    suspend fun getById(id: Long): ExpenseEntity?

    @Query(
        """
        SELECT * FROM expenses 
        WHERE status != 'IGNORED' 
        AND (
            (:imageMd5 IS NOT NULL AND imageMd5 = :imageMd5)
            OR (
                amountCents = :amountCents 
                AND fingerprint = :fingerprint 
                AND ABS(transactionTimeMillis - :txTimeMillis) <= :windowMillis
            )
        )
        LIMIT 1
        """
    )
    suspend fun findDuplicate(
        amountCents: Long,
        fingerprint: String,
        txTimeMillis: Long,
        windowMillis: Long,
        imageMd5: String?
    ): ExpenseEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(expense: ExpenseEntity): Long

    @Update
    suspend fun update(expense: ExpenseEntity)

    @Delete
    suspend fun delete(expense: ExpenseEntity)

    @Query("UPDATE expenses SET status = :status WHERE id = :id")
    suspend fun updateStatus(id: Long, status: ExpenseStatus)

    @Query("DELETE FROM expenses")
    suspend fun deleteAll()
}

@Dao
interface ScanLogDao {
    @Query("SELECT * FROM scan_logs ORDER BY scannedAtMillis DESC LIMIT 120")
    fun observeRecentLogs(): Flow<List<ScanLogEntity>>

    @Query("SELECT EXISTS(SELECT 1 FROM scan_logs WHERE imageMd5 = :md5)")
    suspend fun existsByMd5(md5: String): Boolean

    @Query("SELECT EXISTS(SELECT 1 FROM scan_logs WHERE sourceUri = :uri)")
    suspend fun existsByUri(uri: String): Boolean

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(log: ScanLogEntity): Long

    @Query("DELETE FROM scan_logs")
    suspend fun clearAll()
}

@Dao
interface CategoryRuleDao {
    @Query("SELECT * FROM category_rules ORDER BY isCustom DESC, id ASC")
    fun observeAllRules(): Flow<List<CategoryRuleEntity>>

    @Query("SELECT * FROM category_rules ORDER BY isCustom DESC, id ASC")
    suspend fun getAllRulesSnapshot(): List<CategoryRuleEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(rules: List<CategoryRuleEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(rule: CategoryRuleEntity): Long

    @Query("DELETE FROM category_rules WHERE id = :id")
    suspend fun deleteById(id: Long)
}
