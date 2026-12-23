
package com.example.pavantraders.data.database

data class CustomerLedgerSummary(

    val customerId: Long,

    val customerName: String,

    val mobileNumber: String,

    val partyCode: String,

    val totalDebit: Double,

    val totalCredit: Double,

    val outstandingBalance: Double
)
