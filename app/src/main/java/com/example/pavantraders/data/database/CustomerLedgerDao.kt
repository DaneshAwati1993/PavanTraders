
package com.example.pavantraders.data.database

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface CustomerLedgerDao {

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertEntryRecord(
        entry: CustomerLedgerEntry
    ): Long

    @Update
    suspend fun updateEntryRecord(
        entry: CustomerLedgerEntry
    )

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
            'LEDGER',
            :entityId,
            'UPSERT',
            :queuedAt,
            0,
            ''
        )
    """)
    suspend fun enqueueLedgerSync(
        entityId: String,
        queuedAt: Long
    )

    private fun ledgerSyncId(
        entry: CustomerLedgerEntry
    ): String {
        return listOf(
            entry.transactionType,
            entry.referenceNumber.ifBlank { "NO-REFERENCE" },
            entry.createdAt.toString()
        ).joinToString("-")
    }

    @Transaction
    suspend fun insertEntry(
        entry: CustomerLedgerEntry
    ): Long {
        val insertedId = insertEntryRecord(entry)

        // Purchase and sale entries are queued by their parent
        // transaction so their related records remain consistent.
        if (
            entry.transactionType != "PURCHASE" &&
            entry.transactionType != "SALE"
        ) {
            enqueueLedgerSync(
                entityId = ledgerSyncId(entry),
                queuedAt = System.currentTimeMillis()
            )
        }

        return insertedId
    }

    @Transaction
    suspend fun updateEntry(
        entry: CustomerLedgerEntry
    ) {
        updateEntryRecord(entry)

        if (
            entry.transactionType != "PURCHASE" &&
            entry.transactionType != "SALE"
        ) {
            enqueueLedgerSync(
                entityId = ledgerSyncId(entry),
                queuedAt = System.currentTimeMillis()
            )
        }
    }

    @Query("""
        SELECT * FROM customer_ledger_entries
        WHERE customerId = :customerId
        ORDER BY transactionDate DESC, id DESC
    """)
    fun getCustomerLedger(
        customerId: Long
    ): Flow<List<CustomerLedgerEntry>>

    @Query("""
        SELECT * FROM customer_ledger_entries
        WHERE customerId = :customerId
        AND transactionDate BETWEEN :startDate AND :endDate
        ORDER BY transactionDate DESC, id DESC
    """)
    fun getCustomerLedgerByDate(
        customerId: Long,
        startDate: Long,
        endDate: Long
    ): Flow<List<CustomerLedgerEntry>>

    @Query("""
        SELECT COALESCE(
            SUM(debitAmount - creditAmount), 0.0
        )
        FROM customer_ledger_entries
        WHERE customerId = :customerId
    """)
    fun getCustomerOutstanding(
        customerId: Long
    ): Flow<Double>

    @Query("""
        SELECT COALESCE(
            SUM(debitAmount - creditAmount), 0.0
        )
        FROM customer_ledger_entries
        WHERE customerId = :customerId
    """)
    suspend fun getCustomerOutstandingOnce(
        customerId: Long
    ): Double

    @Query("""
        SELECT COALESCE(
            SUM(creditAmount - debitAmount), 0.0
        )
        FROM customer_ledger_entries
        WHERE customerId = :supplierId
    """)
    fun getSupplierOutstanding(
        supplierId: Long
    ): Flow<Double>

    @Query("""
        SELECT COALESCE(
            SUM(creditAmount - debitAmount), 0.0
        )
        FROM customer_ledger_entries
        WHERE customerId = :supplierId
    """)
    suspend fun getSupplierOutstandingOnce(
        supplierId: Long
    ): Double

    @Query("""
        SELECT * FROM customer_ledger_entries
        ORDER BY transactionDate DESC, id DESC
    """)
    fun getAllLedgerEntries(): Flow<List<CustomerLedgerEntry>>

    @Query("""
        SELECT * FROM customer_ledger_entries
        WHERE transactionType = :transactionType
        AND referenceId = :referenceId
        LIMIT 1
    """)
    suspend fun getEntryByReference(
        transactionType: String,
        referenceId: Long
    ): CustomerLedgerEntry?

    @Query("""
        SELECT COUNT(*) FROM customer_ledger_entries
        WHERE transactionType = :transactionType
        AND referenceId = :referenceId
    """)
    suspend fun countEntriesByReference(
        transactionType: String,
        referenceId: Long
    ): Int

    @Query("""
        DELETE FROM customer_ledger_entries
        WHERE id = :entryId
    """)
    suspend fun deleteEntry(
        entryId: Long
    )

    @Query("""
        SELECT COUNT(*) FROM customer_ledger_entries
    """)
    suspend fun getLedgerEntryCount(): Int
}
