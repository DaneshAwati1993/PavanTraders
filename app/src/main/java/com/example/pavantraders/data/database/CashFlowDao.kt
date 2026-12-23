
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
        SELECT * FROM cash_flow_entries
        WHERE id = :entryId
        LIMIT 1
    """)
    suspend fun getEntryById(entryId: Long): CashFlowEntry?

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

        require(entry.id > 0) {
            "Invalid cash flow transaction."
        }

        val existingEntry = getEntryById(entry.id)
            ?: throw IllegalStateException(
                "Cash flow transaction not found."
            )

        val oldSyncId = cashFlowSyncId(existingEntry)
        val newSyncId = cashFlowSyncId(entry)
        val currentTime = System.currentTimeMillis()

        // Remove the previous cloud identity if its fields changed.
        if (oldSyncId != newSyncId) {

            enqueueCashFlowSync(
                entityId = oldSyncId,
                operation = "DELETE",
                queuedAt = currentTime
            )
        }

        updateEntryRecord(entry)

        // Upload the latest transaction.
        enqueueCashFlowSync(
            entityId = newSyncId,
            operation = "UPSERT",
            queuedAt = currentTime
        )
    }

    @Transaction
    suspend fun deleteEntry(entry: CashFlowEntry) {

        val existingEntry = getEntryById(entry.id)
            ?: throw IllegalStateException(
                "Cash flow transaction not found."
            )

        enqueueCashFlowSync(
            entityId = cashFlowSyncId(existingEntry),
            operation = "DELETE",
            queuedAt = System.currentTimeMillis()
        )

        deleteEntryRecord(existingEntry)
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
