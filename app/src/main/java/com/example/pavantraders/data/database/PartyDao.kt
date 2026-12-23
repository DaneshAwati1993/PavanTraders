
package com.example.pavantraders.data.database

import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Dao
interface PartyDao {

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertParty(party: Party): Long

    @Update
    suspend fun updatePartyRecord(party: Party)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertOpeningLedgerEntry(
        entry: CustomerLedgerEntry
    ): Long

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
            'PARTY',
            :partyCode,
            'UPSERT',
            :queuedAt,
            0,
            ''
        )
    """)
    suspend fun enqueuePartySync(
        partyCode: String,
        queuedAt: Long = System.currentTimeMillis()
    )

    @Transaction
    suspend fun insertPartyWithOpeningLedger(
        party: Party
    ): Long {

        val partyId = insertParty(party)

        if (party.openingBalance > 0.0) {

            val isCustomer = party.partyType == "CUSTOMER"
            val isSupplier = party.partyType == "SUPPLIER"

            if (isCustomer || isSupplier) {

                val debitAmount: Double
                val creditAmount: Double

                if (isCustomer) {
                    val isReceivable =
                        party.openingBalanceType == "RECEIVABLE"

                    debitAmount = if (isReceivable) {
                        party.openingBalance
                    } else {
                        0.0
                    }

                    creditAmount = if (isReceivable) {
                        0.0
                    } else {
                        party.openingBalance
                    }

                } else {
                    val isPayable =
                        party.openingBalanceType == "PAYABLE"

                    debitAmount = if (isPayable) {
                        0.0
                    } else {
                        party.openingBalance
                    }

                    creditAmount = if (isPayable) {
                        party.openingBalance
                    } else {
                        0.0
                    }
                }

                insertOpeningLedgerEntry(
                    CustomerLedgerEntry(
                        customerId = partyId,
                        customerName = party.partyName,
                        transactionType = "OPENING",
                        referenceId = partyId,
                        referenceNumber = "OPEN-$partyId",
                        debitAmount = debitAmount,
                        creditAmount = creditAmount,
                        notes = "Opening balance",
                        transactionDate = party.createdAt
                    )
                )
            }
        }

        enqueuePartySync(party.partyCode)

        return partyId
    }

    @Transaction
    suspend fun updateParty(party: Party) {
        updatePartyRecord(party)
        enqueuePartySync(party.partyCode)
    }

    @Query("""
        SELECT * FROM parties
        ORDER BY partyName ASC
    """)
    fun getAllParties(): Flow<List<Party>>

    @Query("""
        SELECT * FROM parties
        WHERE partyType = :type
        ORDER BY partyName ASC
    """)
    fun getPartiesByType(type: String): Flow<List<Party>>

    @Query("""
        SELECT * FROM parties
        WHERE partyType = :type
        AND isActive = 1
        ORDER BY partyName ASC
    """)
    fun getActivePartiesByType(type: String): Flow<List<Party>>

    @Query("""
        SELECT * FROM parties
        WHERE partyType = :type
        AND (
            partyName LIKE '%' || :search || '%'
            OR partyCode LIKE '%' || :search || '%'
            OR mobileNumber LIKE '%' || :search || '%'
        )
        ORDER BY partyName ASC
    """)
    fun searchParties(
        type: String,
        search: String
    ): Flow<List<Party>>

    @Query("""
        SELECT * FROM parties
        WHERE id = :id
        LIMIT 1
    """)
    suspend fun getPartyById(id: Long): Party?

    @Query("""
        SELECT COUNT(*) FROM parties
        WHERE partyCode = :code
        AND id != :excludeId
    """)
    suspend fun partyCodeExists(
        code: String,
        excludeId: Long = 0
    ): Int

    @Query("""
        UPDATE parties
        SET isActive = :active
        WHERE id = :id
    """)
    suspend fun updatePartyStatusRecord(
        id: Long,
        active: Boolean
    )

    @Transaction
    suspend fun setPartyStatus(
        id: Long,
        active: Boolean
    ) {
        updatePartyStatusRecord(id, active)

        val party = getPartyById(id)
            ?: throw IllegalStateException("Party not found: $id")

        enqueuePartySync(party.partyCode)
    }

    @Query("""
        SELECT COUNT(*) FROM parties
        WHERE partyType = :type
    """)
    suspend fun getPartyCount(type: String): Int

    @Query("""
        SELECT
            p.id AS customerId,
            p.partyName AS customerName,
            p.mobileNumber AS mobileNumber,
            p.partyCode AS partyCode,
            COALESCE(SUM(l.debitAmount), 0.0) AS totalDebit,
            COALESCE(SUM(l.creditAmount), 0.0) AS totalCredit,
            COALESCE(
                SUM(l.debitAmount - l.creditAmount),
                0.0
            ) AS outstandingBalance
        FROM parties AS p
        LEFT JOIN customer_ledger_entries AS l
            ON p.id = l.customerId
        WHERE p.partyType = 'CUSTOMER'
        GROUP BY
            p.id,
            p.partyName,
            p.mobileNumber,
            p.partyCode
        ORDER BY p.partyName ASC
    """)
    fun getCustomerLedgerSummaries():
            Flow<List<CustomerLedgerSummary>>

    @Query("""
        SELECT
            p.id AS customerId,
            p.partyName AS customerName,
            p.mobileNumber AS mobileNumber,
            p.partyCode AS partyCode,
            COALESCE(SUM(l.debitAmount), 0.0) AS totalDebit,
            COALESCE(SUM(l.creditAmount), 0.0) AS totalCredit,
            COALESCE(
                SUM(l.creditAmount - l.debitAmount),
                0.0
            ) AS outstandingBalance
        FROM parties AS p
        LEFT JOIN customer_ledger_entries AS l
            ON p.id = l.customerId
        WHERE p.partyType = 'SUPPLIER'
        GROUP BY
            p.id,
            p.partyName,
            p.mobileNumber,
            p.partyCode
        ORDER BY p.partyName ASC
    """)
    fun getSupplierLedgerSummaries():
            Flow<List<CustomerLedgerSummary>>
}
