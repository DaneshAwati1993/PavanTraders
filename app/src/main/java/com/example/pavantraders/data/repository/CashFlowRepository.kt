
package com.example.pavantraders.data.repository

import com.example.pavantraders.data.database.CashFlowDao
import com.example.pavantraders.data.database.CashFlowEntry
import kotlinx.coroutines.flow.Flow

class CashFlowRepository(
    private val cashFlowDao: CashFlowDao
) {

    // Add transaction
    suspend fun addEntry(entry: CashFlowEntry): Long {
        return cashFlowDao.insertEntry(entry)
    }

    // Update transaction
    suspend fun updateEntry(entry: CashFlowEntry) {
        cashFlowDao.updateEntry(entry)
    }

    // Delete transaction
    suspend fun deleteEntry(entry: CashFlowEntry) {
        cashFlowDao.deleteEntry(entry)
    }

    // Get all transactions
    fun getAllEntries(): Flow<List<CashFlowEntry>> {
        return cashFlowDao.getAllEntries()
    }

    // Get transactions between dates
    fun getEntriesBetween(
        startDate: Long,
        endDate: Long
    ): Flow<List<CashFlowEntry>> {
        return cashFlowDao.getEntriesBetween(startDate, endDate)
    }

    // Get transactions by category
    fun getEntriesByCategory(
        category: String
    ): Flow<List<CashFlowEntry>> {
        return cashFlowDao.getEntriesByCategory(category)
    }

    // Get transactions by type
    fun getEntriesByType(
        transactionType: String
    ): Flow<List<CashFlowEntry>> {
        return cashFlowDao.getEntriesByType(transactionType)
    }

    // Get total by transaction type
    fun getTotalByType(
        transactionType: String,
        startDate: Long,
        endDate: Long
    ): Flow<Double> {
        return cashFlowDao.getTotalByType(
            transactionType,
            startDate,
            endDate
        )
    }

    // Get account balance
    fun getAccountBalance(accountName: String): Flow<Double> {
        return cashFlowDao.getAccountBalance(accountName)
    }

    // Get transaction count
    fun getTransactionCount(): Flow<Int> {
        return cashFlowDao.getTransactionCount()
    }
}
