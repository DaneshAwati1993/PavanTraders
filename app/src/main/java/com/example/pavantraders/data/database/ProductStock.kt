package com.example.pavantraders.data.database

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "product_stock")
data class ProductStock(
    @PrimaryKey
    val productId: Long,
    val availableQuantity: Double = 0.0,
    val availableWeightKg: Double = 0.0,
    val updatedAt: Long = System.currentTimeMillis()
)