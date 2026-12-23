
package com.example.pavantraders.data.database

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import java.util.UUID

@Entity(
    tableName = "purchases",
    indices = [
        Index(value = ["purchaseNumber"], unique = true),
        Index(value = ["supplierId"]),
        Index(value = ["productId"])
    ]
)
data class Purchase(

    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,

    val purchaseNumber: String =
        "PUR-" + UUID.randomUUID()
            .toString()
            .substring(0, 8)
            .uppercase(),

    val supplierId: Long,

    val supplierName: String,

    val productId: Long,

    val productName: String,

    val quantity: Double = 0.0,

    val quantityUnit: String = "Bags",

    val weightPerUnitKg: Double = 0.0,

    val totalWeightKg: Double = 0.0,

    // Purchase rate per bag/piece/unit
    val purchaseRate: Double = 0.0,

    val totalAmount: Double = 0.0,

    val amountPaid: Double = 0.0,

    val pendingAmount: Double = 0.0,

    // CASH, CREDIT or UPI
    val paymentMode: String = "CASH",

    val purchaseDate: Long = System.currentTimeMillis(),

    val notes: String = "",

    val createdAt: Long = System.currentTimeMillis()
)
