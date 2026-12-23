
package com.example.pavantraders.data.database

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "cash_flow_entries",
    indices = [
        Index(value = ["transactionDate"]),
        Index(value = ["transactionType"]),
        Index(value = ["referenceType", "referenceId"]),
        Index(value = ["fromAccount"]),
        Index(value = ["toAccount"])
    ]
)
data class CashFlowEntry(

    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,

    val transactionType: String,

    val category: String,

    val amount: Double,

    val paymentMode: String,

    val fromAccount: String = "",

    val toAccount: String = "",

    val partyId: Long = 0,

    val partyName: String = "",

    val referenceType: String = "",

    val referenceId: Long = 0,

    val referenceNumber: String = "",

    val notes: String = "",

    val transactionDate: Long = System.currentTimeMillis(),

    val createdAt: Long = System.currentTimeMillis()
)
