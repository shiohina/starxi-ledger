package com.starxi.meowledger.data

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface TransactionDao {
    @Query("SELECT * FROM transactions ORDER BY timestampMillis DESC, id DESC")
    fun observeAll(): Flow<List<TransactionEntity>>

    @Query("SELECT * FROM transactions ORDER BY timestampMillis DESC, id DESC")
    suspend fun getAllOnce(): List<TransactionEntity>

    @Query("SELECT * FROM transactions WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): TransactionEntity?

    @Query(
        "SELECT * FROM transactions WHERE timestampMillis >= :startMillis AND timestampMillis < :endMillis " +
            "ORDER BY timestampMillis DESC, id DESC"
    )
    fun observeBetween(startMillis: Long, endMillis: Long): Flow<List<TransactionEntity>>

    @Query(
        "SELECT * FROM transactions WHERE channel = :channel AND type = :type AND amountCents = :amountCents " +
            "AND timestampMillis >= :sinceMillis ORDER BY timestampMillis DESC LIMIT 5"
    )
    suspend fun findRecentMatches(
        channel: String,
        type: String,
        amountCents: Long,
        sinceMillis: Long
    ): List<TransactionEntity>

    @Query(
        "SELECT * FROM transactions WHERE channel = :channel AND type = :type AND amountCents = :amountCents " +
            "AND timestampMillis >= :startMillis AND timestampMillis <= :endMillis ORDER BY timestampMillis DESC LIMIT 10"
    )
    suspend fun findMatchesInWindow(
        channel: String,
        type: String,
        amountCents: Long,
        startMillis: Long,
        endMillis: Long
    ): List<TransactionEntity>

    @Query(
        "SELECT * FROM transactions WHERE type = :type AND amountCents = :amountCents " +
            "AND timestampMillis >= :startMillis AND timestampMillis <= :endMillis " +
            "ORDER BY timestampMillis DESC LIMIT 5"
    )
    suspend fun findCrossChannelMatchesInWindow(
        type: String,
        amountCents: Long,
        startMillis: Long,
        endMillis: Long
    ): List<TransactionEntity>

    @Query(
        "SELECT * FROM transactions WHERE type = 'EXPENSE' AND amountCents = :amountCents " +
            "AND timestampMillis >= :startMillis AND timestampMillis <= :endMillis " +
            "ORDER BY timestampMillis DESC LIMIT 20"
    )
    suspend fun findRecentExpensesByAmount(
        amountCents: Long,
        startMillis: Long,
        endMillis: Long
    ): List<TransactionEntity>

    @Query(
        "SELECT * FROM transactions WHERE type = 'INCOME' AND channel = 'WECHAT' " +
            "AND source = 'AUTO_NOTIFICATION' AND timestampMillis >= :sinceMillis " +
            "AND (merchant LIKE '%群收款%' OR note LIKE '%群收款%') " +
            "ORDER BY timestampMillis DESC LIMIT 50"
    )
    suspend fun findRecentWeChatGroupCollectionNotifIncomes(sinceMillis: Long): List<TransactionEntity>

    @Query(
        "SELECT COALESCE(SUM(amountCents), 0) FROM transactions " +
            "WHERE type = 'EXPENSE' AND timestampMillis >= :startMillis AND timestampMillis < :endMillis"
    )
    suspend fun sumExpenseBetween(startMillis: Long, endMillis: Long): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: TransactionEntity): Long

    @Update
    suspend fun update(entity: TransactionEntity)

    @Delete
    suspend fun delete(entity: TransactionEntity)

    @Query("DELETE FROM transactions WHERE id = :id")
    suspend fun deleteById(id: Long): Int
}

@Dao
interface CategoryRuleDao {
    @Query("SELECT * FROM category_rules ORDER BY isBuiltIn ASC, priority ASC, id DESC")
    fun observeAll(): Flow<List<CategoryRuleEntity>>

    @Query("SELECT * FROM category_rules ORDER BY isBuiltIn ASC, priority ASC, id DESC")
    suspend fun getAllOnce(): List<CategoryRuleEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(rule: CategoryRuleEntity): Long

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertAll(rules: List<CategoryRuleEntity>)

    @Delete
    suspend fun delete(rule: CategoryRuleEntity)

    @Query("SELECT COUNT(*) FROM category_rules")
    suspend fun count(): Int
}

@Dao
interface CaptureLogDao {
    @Query("SELECT * FROM capture_logs ORDER BY timestampMillis DESC, id DESC LIMIT 80")
    fun observeRecent(): Flow<List<CaptureLogEntity>>

    @Insert
    suspend fun insert(log: CaptureLogEntity): Long

    @Query("DELETE FROM capture_logs WHERE id NOT IN (SELECT id FROM capture_logs ORDER BY timestampMillis DESC, id DESC LIMIT 100)")
    suspend fun trimToLatest100()

    @Query("DELETE FROM capture_logs")
    suspend fun clearAll()
}
