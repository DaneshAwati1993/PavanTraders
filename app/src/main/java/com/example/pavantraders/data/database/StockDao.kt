
package com.example.pavantraders.data.database

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
interface StockDao {

    @Query("""
        SELECT * FROM product_stock
        WHERE productId = :productId
        LIMIT 1
    """)
    suspend fun getStock(productId: Long): ProductStock?

    @Query("""
        SELECT * FROM product_stock
        ORDER BY productId ASC
    """)
    fun getAllStock(): Flow<List<ProductStock>>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertStock(stock: ProductStock)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertMovement(movement: StockMovement): Long

    @Query("""
        SELECT * FROM stock_movements
        ORDER BY createdAt DESC, id DESC
    """)
    fun getAllStockMovements(): Flow<List<StockMovement>>

    @Query("""
        SELECT productCode FROM products
        WHERE id = :productId
        LIMIT 1
    """)
    suspend fun getProductCode(productId: Long): String?

    @Query("""
        INSERT OR REPLACE INTO sync_outbox (
            entityType,
            entityId,
            operation,
            queuedAt,
            attemptCount,
            lastError
        )
        VALUES (
            :entityType,
            :entityId,
            'UPSERT',
            :queuedAt,
            0,
            ''
        )
    """)
    suspend fun enqueueStockSync(
        entityType: String,
        entityId: String,
        queuedAt: Long
    )

    @Query("""
        UPDATE product_stock
        SET availableQuantity = availableQuantity + :quantityDelta,
            availableWeightKg = availableWeightKg + :weightDeltaKg,
            updatedAt = :updatedAt
        WHERE productId = :productId
    """)
    suspend fun increaseStock(
        productId: Long,
        quantityDelta: Double,
        weightDeltaKg: Double,
        updatedAt: Long = System.currentTimeMillis()
    ): Int

    @Query("""
        UPDATE product_stock
        SET availableQuantity = availableQuantity - :quantityToDeduct,
            availableWeightKg = availableWeightKg - :weightToDeductKg,
            updatedAt = :updatedAt
        WHERE productId = :productId
        AND (
            :checkQuantity = 0
            OR availableQuantity + 0.000001 >= :quantityToDeduct
        )
        AND (
            :checkWeight = 0
            OR availableWeightKg + 0.000001 >= :weightToDeductKg
        )
    """)
    suspend fun deductStockIfAvailable(
        productId: Long,
        quantityToDeduct: Double,
        weightToDeductKg: Double,
        checkQuantity: Boolean,
        checkWeight: Boolean,
        updatedAt: Long = System.currentTimeMillis()
    ): Int

    @Query("""
        UPDATE product_stock
        SET availableQuantity = availableQuantity + :quantityToRestore,
            availableWeightKg = availableWeightKg + :weightToRestoreKg,
            updatedAt = :updatedAt
        WHERE productId = :productId
    """)
    suspend fun restoreStock(
        productId: Long,
        quantityToRestore: Double,
        weightToRestoreKg: Double,
        updatedAt: Long = System.currentTimeMillis()
    ): Int

    @Query("""
        SELECT COUNT(*) FROM product_stock
        WHERE productId = :productId
    """)
    suspend fun stockRecordExists(productId: Long): Int

    @Transaction
    suspend fun adjustStockWithMovement(
        productId: Long,
        quantity: Double,
        weightKg: Double,
        isIncrease: Boolean,
        checkQuantity: Boolean,
        checkWeight: Boolean,
        movement: StockMovement
    ): Boolean {

        if (stockRecordExists(productId) == 0) {
            return false
        }

        require(quantity >= 0.0 && weightKg >= 0.0) {
            "Stock adjustment values cannot be negative."
        }

        val updatedRows = if (isIncrease) {

            increaseStock(
                productId = productId,
                quantityDelta = quantity,
                weightDeltaKg = weightKg
            )

        } else {

            deductStockIfAvailable(
                productId = productId,
                quantityToDeduct = quantity,
                weightToDeductKg = weightKg,
                checkQuantity = checkQuantity,
                checkWeight = checkWeight
            )
        }

        if (updatedRows == 0) {
            return false
        }

        insertMovement(movement)

        val productCode = getProductCode(productId)
            ?: throw IllegalStateException(
                "Product code not found. Stock adjustment cancelled."
            )

        val currentTime = System.currentTimeMillis()

        // Queue the latest stock balance.
        enqueueStockSync(
            entityType = "STOCK",
            entityId = productCode,
            queuedAt = currentTime
        )

        // Queue the individual stock movement.
        enqueueStockSync(
            entityType = "STOCK_MOVEMENT",
            entityId = "${movement.referenceType}-${movement.referenceNumber}",
            queuedAt = currentTime
        )

        return true
    }
}
