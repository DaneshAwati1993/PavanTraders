
package com.example.pavantraders.data.database

import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Dao
interface ProductDao {

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertProduct(product: Product): Long

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertOpeningStock(stock: ProductStock)

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertOpeningMovement(movement: StockMovement): Long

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
            'PRODUCT',
            :productCode,
            'UPSERT',
            :queuedAt,
            0,
            ''
        )
    """)
    suspend fun enqueueProductSync(
        productCode: String,
        queuedAt: Long = System.currentTimeMillis()
    )

    @Transaction
    suspend fun insertProductWithOpeningStock(product: Product): Long {

        require(product.productCode.isNotBlank()) {
            "Product code cannot be empty."
        }

        val productId = insertProduct(product)
        val currentTime = System.currentTimeMillis()

        insertOpeningStock(
            ProductStock(
                productId = productId,
                availableQuantity = product.openingQuantity,
                availableWeightKg = product.openingWeightKg,
                updatedAt = currentTime
            )
        )

        insertOpeningMovement(
            StockMovement(
                productId = productId,
                referenceType = "OPENING",
                referenceId = productId,
                referenceNumber = "OPENING-${product.productCode}",
                quantityDelta = product.openingQuantity,
                weightDeltaKg = product.openingWeightKg,
                notes = "Initial product opening stock",
                createdAt = currentTime
            )
        )

        enqueueProductSync(
            productCode = product.productCode,
            queuedAt = currentTime
        )

        return productId
    }

    @Update
    suspend fun updateProductRecord(product: Product)

    @Transaction
    suspend fun updateProduct(product: Product) {

        require(product.productCode.isNotBlank()) {
            "Product code cannot be empty."
        }

        updateProductRecord(product)

        enqueueProductSync(
            productCode = product.productCode
        )
    }

    @Query("SELECT * FROM products ORDER BY productName ASC")
    fun getAllProducts(): Flow<List<Product>>

    @Query("""
        SELECT * FROM products
        WHERE isActive = 1
        ORDER BY productName ASC
    """)
    fun getActiveProducts(): Flow<List<Product>>

    @Query("""
        SELECT * FROM products
        WHERE productName LIKE '%' || :search || '%'
        OR productCode LIKE '%' || :search || '%'
        ORDER BY productName ASC
    """)
    fun searchProducts(search: String): Flow<List<Product>>

    @Query("SELECT * FROM products WHERE id = :id LIMIT 1")
    suspend fun getProductById(id: Long): Product?

    @Query("SELECT COUNT(*) FROM products WHERE productCode = :code")
    suspend fun productCodeExists(code: String): Int

    @Query("""
        UPDATE products
        SET isActive = :active
        WHERE id = :id
    """)
    suspend fun updateProductActiveRecord(
        id: Long,
        active: Boolean
    )

    @Transaction
    suspend fun setProductActive(id: Long, active: Boolean) {

        updateProductActiveRecord(id, active)

        val product = getProductById(id)
            ?: throw IllegalStateException("Product not found.")

        enqueueProductSync(
            productCode = product.productCode
        )
    }

    @Query("SELECT COUNT(*) FROM products")
    suspend fun getProductCount(): Int
}
