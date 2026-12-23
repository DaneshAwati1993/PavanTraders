package com.example.pavantraders.data.database

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "customer_ledger_entries",
    indices = [
        Index(value = ["customerId"]),
        Index(value = ["transactionDate"]),
        Index(value = ["transactionType", "referenceId"])
    ]
)
data class CustomerLedgerEntry(

    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,

    val customerId: Long,

    val customerName: String,

    // OPENING, SALE, PAYMENT or ADJUSTMENT
    val transactionType: String,

    val referenceId: Long = 0,

    val referenceNumber: String = "",

    // Debit increases customer outstanding.
    val debitAmount: Double = 0.0,

    // Credit reduces customer outstanding.
    val creditAmount: Double = 0.0,

    // CASH, UPI, BANK, CREDIT or empty
    val paymentMode: String = "",

    val notes: String = "",

    val transactionDate: Long =
        System.currentTimeMillis(),

    val createdAt: Long =
        System.currentTimeMillis()
)