
package com.example.pavantraders.data.repository

import com.example.pavantraders.data.database.CustomerLedgerDao
import com.example.pavantraders.data.database.CustomerLedgerEntry
import kotlinx.coroutines.flow.Flow
import java.util.UUID

class CustomerLedgerRepository(
    private val ledgerDao: CustomerLedgerDao
) {

    // Get customer ledger history
    fun getCustomerLedger(
        customerId: Long
    ): Flow<List<CustomerLedgerEntry>> {

        return ledgerDao.getCustomerLedger(customerId)
    }

    // Get ledger history between dates
    fun getCustomerLedgerByDate(
        customerId: Long,
        startDate: Long,
        endDate: Long
    ): Flow<List<CustomerLedgerEntry>> {

        require(customerId > 0) {
            "Invalid customer"
        }

        require(startDate <= endDate) {
            "Invalid date range"
        }

        return ledgerDao.getCustomerLedgerByDate(
            customerId,
            startDate,
            endDate
        )
    }

    // Get current customer outstanding balance
    fun getCustomerOutstanding(
        customerId: Long
    ): Flow<Double> {

        return ledgerDao.getCustomerOutstanding(customerId)
    }

    // Get outstanding balance once
    suspend fun getCustomerOutstandingOnce(
        customerId: Long
    ): Double {

        require(customerId > 0) {
            "Invalid customer"
        }

        return ledgerDao.getCustomerOutstandingOnce(customerId)
    }

    // Record customer payment
    suspend fun recordPayment(
        customerId: Long,
        customerName: String,
        amount: Double,
        paymentMode: String,
        notes: String = "",
        transactionDate: Long = System.currentTimeMillis()
    ): Long {

        require(customerId > 0) {
            "Please select a valid customer"
        }

        require(customerName.isNotBlank()) {
            "Customer name is required"
        }

        require(amount > 0) {
            "Payment amount must be greater than zero"
        }

        require(
            paymentMode.uppercase() in
                    listOf("CASH", "UPI", "BANK")
        ) {
            "Invalid payment mode"
        }

        val paymentReference =
            "PAY-" + UUID.randomUUID()
                .toString()
                .substring(0, 8)
                .uppercase()

        val entry = CustomerLedgerEntry(
            customerId = customerId,
            customerName = customerName.trim(),
            transactionType = "PAYMENT",
            referenceId = 0,
            referenceNumber = paymentReference,
            debitAmount = 0.0,
            creditAmount = amount,
            paymentMode = paymentMode.uppercase(),
            notes = notes.trim(),
            transactionDate = transactionDate
        )

        return ledgerDao.insertEntry(entry)
    }

    // Record a debit adjustment
    suspend fun recordDebitAdjustment(
        customerId: Long,
        customerName: String,
        amount: Double,
        notes: String,
        transactionDate: Long = System.currentTimeMillis()
    ): Long {

        require(customerId > 0) {
            "Please select a valid customer"
        }

        require(customerName.isNotBlank()) {
            "Customer name is required"
        }

        require(amount > 0) {
            "Adjustment amount must be greater than zero"
        }

        require(notes.isNotBlank()) {
            "Please enter adjustment details"
        }

        val reference =
            "ADJ-" + UUID.randomUUID()
                .toString()
                .substring(0, 8)
                .uppercase()

        return ledgerDao.insertEntry(
            CustomerLedgerEntry(
                customerId = customerId,
                customerName = customerName.trim(),
                transactionType = "ADJUSTMENT",
                referenceNumber = reference,
                debitAmount = amount,
                creditAmount = 0.0,
                notes = notes.trim(),
                transactionDate = transactionDate
            )
        )
    }

    // Record a credit adjustment
    suspend fun recordCreditAdjustment(
        customerId: Long,
        customerName: String,
        amount: Double,
        notes: String,
        transactionDate: Long = System.currentTimeMillis()
    ): Long {

        require(customerId > 0) {
            "Please select a valid customer"
        }

        require(customerName.isNotBlank()) {
            "Customer name is required"
        }

        require(amount > 0) {
            "Adjustment amount must be greater than zero"
        }

        require(notes.isNotBlank()) {
            "Please enter adjustment details"
        }

        val reference =
            "ADJ-" + UUID.randomUUID()
                .toString()
                .substring(0, 8)
                .uppercase()

        return ledgerDao.insertEntry(
            CustomerLedgerEntry(
                customerId = customerId,
                customerName = customerName.trim(),
                transactionType = "ADJUSTMENT",
                referenceNumber = reference,
                debitAmount = 0.0,
                creditAmount = amount,
                notes = notes.trim(),
                transactionDate = transactionDate
            )
        )
    }

    // Get all ledger entries
    fun getAllLedgerEntries():
            Flow<List<CustomerLedgerEntry>> {

        return ledgerDao.getAllLedgerEntries()
    }
}
