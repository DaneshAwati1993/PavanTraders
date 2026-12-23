
package com.example.pavantraders.data.database

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import java.util.UUID

@Entity(
    tableName = "sales",
    indices = [
        Index(value = ["saleNumber"], unique = true),
        Index(value = ["customerId"]),
        Index(value = ["productId"])
    ]
)
data class Sale(

    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,

    val saleNumber: String =
        "SAL-" + UUID.randomUUID().toString()
            .substring(0, 8).uppercase(),

    val customerId: Long,
    val customerName: String,

    val productId: Long,
    val productName: String,

    val quantity: Double = 0.0,
    val quantityUnit: String = "Bags",

    val weightPerUnitKg: Double = 0.0,
    val totalWeightKg: Double = 0.0,

    // KG, QUINTAL, BAG, PIECE or TON
    val rateUnit: String = "QUINTAL",

    val saleRate: Double = 0.0,
    val totalAmount: Double = 0.0,

    val amountReceived: Double = 0.0,
    val pendingAmount: Double = 0.0,

    // CASH, CREDIT or UPI
    val paymentMode: String = "CASH",

    val saleDate: Long = System.currentTimeMillis(),
    val notes: String = "",

    val createdAt: Long = System.currentTimeMillis()
)
