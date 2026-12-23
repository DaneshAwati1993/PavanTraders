
package com.example.pavantraders.data.database

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import java.util.UUID

@Entity(
    tableName = "parties",
    indices = [
        Index(value = ["partyCode"], unique = true)
    ]
)
data class Party(

    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,

    val partyCode: String =
        "PTY-" + UUID.randomUUID()
            .toString()
            .substring(0, 8)
            .uppercase(),

    val partyName: String,

    // CUSTOMER or SUPPLIER
    val partyType: String,

    val mobileNumber: String = "",

    val address: String = "",

    val city: String = "Vijayapur",

    val openingBalance: Double = 0.0,

    // RECEIVABLE, PAYABLE or NONE
    val openingBalanceType: String = "NONE",

    val isActive: Boolean = true,

    val createdAt: Long = System.currentTimeMillis()
)
