
package com.example.pavantraders.data.repository

import com.example.pavantraders.data.database.ProductDao
import com.example.pavantraders.data.database.StockDao
import com.example.pavantraders.data.database.StockMovement

data class StockAdjustmentResult(
    val success: Boolean,
    val message: String
)

class StockAdjustmentRepository(
    private val productDao: ProductDao,
    private val stockDao: StockDao
) {

    suspend fun adjustStock(
        productId: Long,
        quantity: Double,
        weightKg: Double,
        isIncrease: Boolean,
        referenceNumber: String,
        reason: String
    ): StockAdjustmentResult {

        val product = productDao.getProductById(productId)
            ?: return StockAdjustmentResult(
                false,
                "Product not found."
            )

        if (quantity < 0.0 || weightKg < 0.0) {
            return StockAdjustmentResult(
                false,
                "Quantity and weight cannot be negative."
            )
        }

        if (!product.quantityEnabled && quantity > 0.0) {
            return StockAdjustmentResult(
                false,
                "Quantity tracking is disabled for this product."
            )
        }

        if (!product.weightEnabled && weightKg > 0.0) {
            return StockAdjustmentResult(
                false,
                "Weight tracking is disabled for this product."
            )
        }

        val hasValidAdjustment =
            (product.quantityEnabled && quantity > 0.0) ||
                    (product.weightEnabled && weightKg > 0.0)

        if (!hasValidAdjustment) {
            return StockAdjustmentResult(
                false,
                "Enter a valid quantity or weight adjustment."
            )
        }

        if (referenceNumber.isBlank()) {
            return StockAdjustmentResult(
                false,
                "Enter a reference number."
            )
        }

        if (reason.isBlank()) {
            return StockAdjustmentResult(
                false,
                "Enter an adjustment reason."
            )
        }

        if (stockDao.getStock(productId) == null) {
            return StockAdjustmentResult(
                false,
                "Stock record not found for this product."
            )
        }

        val sign = if (isIncrease) 1.0 else -1.0
        val now = System.currentTimeMillis()

        val movement = StockMovement(
            productId = productId,
            referenceType = if (isIncrease) {
                "STOCK_ADJUSTMENT_IN"
            } else {
                "STOCK_ADJUSTMENT_OUT"
            },
            referenceId = 0L,
            referenceNumber = referenceNumber.trim(),
            quantityDelta = quantity * sign,
            weightDeltaKg = weightKg * sign,
            notes = reason.trim(),
            createdAt = now
        )

        val success = stockDao.adjustStockWithMovement(
            productId = productId,
            quantity = quantity,
            weightKg = weightKg,
            isIncrease = isIncrease,
            checkQuantity = product.quantityEnabled,
            checkWeight = product.weightEnabled,
            movement = movement
        )

        return if (success) {
            StockAdjustmentResult(
                true,
                "Stock adjustment saved successfully."
            )
        } else {
            StockAdjustmentResult(
                false,
                "Insufficient stock or stock update failed."
            )
        }
    }
}
