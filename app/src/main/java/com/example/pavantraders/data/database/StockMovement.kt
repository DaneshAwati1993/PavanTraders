package com.example.pavantraders.data.database

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "stock_movements",
    indices = [
        Index(value = ["productId"]),
        Index(value = ["referenceType", "referenceId"])
    ]
)
data class StockMovement(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val productId: Long,
    val referenceType: String,
    val referenceId: Long,
    val referenceNumber: String,
    val quantityDelta: Double,
    val weightDeltaKg: Double,
    val notes: String = "",
    val createdAt: Long = System.currentTimeMillis()
)