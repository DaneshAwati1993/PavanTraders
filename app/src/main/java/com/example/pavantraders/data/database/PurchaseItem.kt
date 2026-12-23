
package com.example.pavantraders.data.database

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "purchase_items",
    foreignKeys = [
        ForeignKey(
            entity = Purchase::class,
            parentColumns = ["id"],
            childColumns = ["purchaseId"],
            onDelete = ForeignKey.CASCADE
        ),
        ForeignKey(
            entity = Product::class,
            parentColumns = ["id"],
            childColumns = ["productId"],
            onDelete = ForeignKey.RESTRICT
        )
    ],
    indices = [
        Index(value = ["purchaseId"]),
        Index(value = ["productId"])
    ]
)
data class PurchaseItem(

    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,

    val purchaseId: Long,

    val productId: Long,

    val quantity: Double = 0.0,

    val weightKg: Double = 0.0,

    val ratePerKg: Double = 0.0,

    val totalAmount: Double = 0.0
)
