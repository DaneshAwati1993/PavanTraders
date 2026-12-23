
package com.example.pavantraders.data.repository

import com.example.pavantraders.data.database.CustomerLedgerDao
import com.example.pavantraders.data.database.CustomerLedgerEntry
import kotlinx.coroutines.flow.Flow
import java.util.UUID

class SupplierLedgerRepository(
    private val ledgerDao: CustomerLedgerDao
) {

    // Get complete supplier transaction history.
    fun getSupplierLedger(
        supplierId: Long
    ): Flow<List<CustomerLedgerEntry>> {
        return ledgerDao.getCustomerLedger(supplierId)
    }

    // Get live supplier outstanding payable balance.
    // Positive = payable to supplier.
    // Negative = advance with supplier.
    fun getSupplierOutstanding(
        supplierId: Long
    ): Flow<Double> {
        return ledgerDao.getSupplierOutstanding(supplierId)
    }

    // Get supplier outstanding balance once.
    suspend fun getSupplierOutstandingOnce(
        supplierId: Long
    ): Double {
        require(supplierId > 0) {
            "Invalid supplier selected."
        }

        return ledgerDao.getSupplierOutstandingOnce(supplierId)
    }

    // Record a payment made to a supplier.
    suspend fun recordSupplierPayment(
        supplierId: Long,
        supplierName: String,
        amount: Double,
        paymentMode: String,
        notes: String = "",
        transactionDate: Long = System.currentTimeMillis()
    ): Long {

        require(supplierId > 0) {
            "Please select a valid supplier."
        }

        require(supplierName.isNotBlank()) {
            "Supplier name is required."
        }

        require(amount > 0.0) {
            "Payment amount must be greater than zero."
        }

        val mode = paymentMode.trim().uppercase()

        require(mode in listOf("CASH", "UPI", "BANK")) {
            "Payment mode must be CASH, UPI or BANK."
        }

        val referenceNumber = "SUP-PAY-" +
                UUID.randomUUID()
                    .toString()
                    .replace("-", "")
                    .take(8)
                    .uppercase()

        return ledgerDao.insertEntry(
            CustomerLedgerEntry(
                customerId = supplierId,
                customerName = supplierName.trim(),
                transactionType = "SUPPLIER_PAYMENT",
                referenceId = 0,
                referenceNumber = referenceNumber,

                // Supplier payment reduces payable.
                debitAmount = amount,
                creditAmount = 0.0,

                paymentMode = mode,
                notes = notes.trim(),
                transactionDate = transactionDate
            )
        )
    }
}
