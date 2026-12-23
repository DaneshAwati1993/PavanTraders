
package com.example.pavantraders.data.database

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface CashFlowDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertEntryRecord(entry: CashFlowEntry): Long

    @Update
    suspend fun updateEntryRecord(entry: CashFlowEntry)

    @Delete
    suspend fun deleteEntryRecord(entry: CashFlowEntry)

    @Query("""
        INSERT OR REPLACE INTO sync_outbox (
            entityType,
            entityId,
            operation,
            queuedAt,
            attemptCount,
            lastError
        )
        VALUES (
            'CASH_FLOW',
            :entityId,
            :operation,
            :queuedAt,
            0,
            ''
        )
    """)
    suspend fun enqueueCashFlowSync(
        entityId: String,
        operation: String,
        queuedAt: Long
    )

    private fun cashFlowSyncId(entry: CashFlowEntry): String {
        return listOf(
            "CASH",
            entry.createdAt.toString(),
            entry.transactionType,
            entry.category,
            entry.amount.toString(),
            entry.referenceNumber
        ).joinToString("-")
    }

    @Transaction
    suspend fun insertEntry(entry: CashFlowEntry): Long {
        val insertedId = insertEntryRecord(entry)

        enqueueCashFlowSync(
            entityId = cashFlowSyncId(entry),
            operation = "UPSERT",
            queuedAt = System.currentTimeMillis()
        )

        return insertedId
    }

    @Transaction
    suspend fun updateEntry(entry: CashFlowEntry) {
        updateEntryRecord(entry)

        enqueueCashFlowSync(
            entityId = cashFlowSyncId(entry),
            operation = "UPSERT",
            queuedAt = System.currentTimeMillis()
        )
    }

    @Transaction
    suspend fun deleteEntry(entry: CashFlowEntry) {
        enqueueCashFlowSync(
            entityId = cashFlowSyncId(entry),
            operation = "DELETE",
            queuedAt = System.currentTimeMillis()
        )

        deleteEntryRecord(entry)
    }

    @Query("""
        SELECT * FROM cash_flow_entries
        ORDER BY transactionDate DESC, id DESC
    """)
    fun getAllEntries(): Flow<List<CashFlowEntry>>

    @Query("""
        SELECT * FROM cash_flow_entries
        WHERE transactionDate BETWEEN :startDate AND :endDate
        ORDER BY transactionDate DESC, id DESC
    """)
    fun getEntriesBetween(
        startDate: Long,
        endDate: Long
    ): Flow<List<CashFlowEntry>>

    @Query("""
        SELECT * FROM cash_flow_entries
        WHERE category = :category
        ORDER BY transactionDate DESC, id DESC
    """)
    fun getEntriesByCategory(
        category: String
    ): Flow<List<CashFlowEntry>>

    @Query("""
        SELECT * FROM cash_flow_entries
        WHERE transactionType = :transactionType
        ORDER BY transactionDate DESC, id DESC
    """)
    fun getEntriesByType(
        transactionType: String
    ): Flow<List<CashFlowEntry>>

    @Query("""
        SELECT COALESCE(SUM(amount), 0)
        FROM cash_flow_entries
        WHERE transactionType = :transactionType
        AND transactionDate BETWEEN :startDate AND :endDate
    """)
    fun getTotalByType(
        transactionType: String,
        startDate: Long,
        endDate: Long
    ): Flow<Double>

    @Query("""
        SELECT
            COALESCE(SUM(
                CASE
                    WHEN toAccount = :accountName THEN amount
                    ELSE 0
                END
            ), 0)
            -
            COALESCE(SUM(
                CASE
                    WHEN fromAccount = :accountName THEN amount
                    ELSE 0
                END
            ), 0)
        FROM cash_flow_entries
    """)
    fun getAccountBalance(
        accountName: String
    ): Flow<Double>

    @Query("""
        SELECT COUNT(*)
        FROM cash_flow_entries
    """)
    fun getTransactionCount(): Flow<Int>
}
