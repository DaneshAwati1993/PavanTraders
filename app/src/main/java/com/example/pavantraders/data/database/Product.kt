
package com.example.pavantraders.data.database

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import java.util.UUID

@Entity(
    tableName = "products",
    indices = [Index(value = ["productCode"], unique = true)]
)
data class Product(

    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,

    val productCode: String =
        "PRD-" + UUID.randomUUID().toString()
            .substring(0, 8).uppercase(),

    val productName: String,

    val category: String = "General",

    val quantityEnabled: Boolean = true,

    val quantityUnit: String = "Bags",

    val weightEnabled: Boolean = true,

    val weightUnit: String = "KG",

    val defaultUnitWeightKg: Double = 50.0,

    val openingQuantity: Double = 0.0,

    val openingWeightKg: Double = 0.0,

    // Product-wise minimum stock thresholds
    @ColumnInfo(defaultValue = "0.0")
    val minimumStockQuantity: Double = 0.0,

    @ColumnInfo(defaultValue = "0.0")
    val minimumStockWeightKg: Double = 0.0,

    val isActive: Boolean = true,

    val createdAt: Long = System.currentTimeMillis()
)
