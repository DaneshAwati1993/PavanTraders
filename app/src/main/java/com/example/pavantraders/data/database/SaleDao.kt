
package com.example.pavantraders.data.database

import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Dao
interface SaleDao {

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertSale(sale: Sale): Long

    @Update
    suspend fun updateSale(sale: Sale)

    @Query("DELETE FROM sales WHERE id = :saleId")
    suspend fun deleteSaleRecord(saleId: Long): Int

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertStockMovement(movement: StockMovement): Long

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertCustomerLedgerEntry(
        entry: CustomerLedgerEntry
    ): Long

    @Update
    suspend fun updateCustomerLedgerEntry(
        entry: CustomerLedgerEntry
    )

    @Query("""
        DELETE FROM customer_ledger_entries
        WHERE id = :entryId
    """)
    suspend fun deleteCustomerLedgerEntry(
        entryId: Long
    ): Int

    @Query("""
        SELECT * FROM customer_ledger_entries
        WHERE transactionType = 'SALE'
        AND referenceId = :saleId
        LIMIT 1
    """)
    suspend fun getSaleLedgerEntry(
        saleId: Long
    ): CustomerLedgerEntry?

    @Query("""
        SELECT * FROM products
        WHERE id = :productId
        LIMIT 1
    """)
    suspend fun getProductForStock(productId: Long): Product?

    @Query("""
        SELECT * FROM product_stock
        WHERE productId = :productId
        LIMIT 1
    """)
    suspend fun getStockForSale(productId: Long): ProductStock?

    @Query("""
        SELECT * FROM sales
        WHERE id = :saleId
        LIMIT 1
    """)
    suspend fun getSaleForEdit(saleId: Long): Sale?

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
            'SALE',
            :saleNumber,
            'UPSERT',
            :queuedAt,
            0,
            ''
        )
    """)
    suspend fun enqueueSaleSync(
        saleNumber: String,
        queuedAt: Long = System.currentTimeMillis()
    )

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
            'SALE',
            :saleNumber,
            'DELETE',
            :queuedAt,
            0,
            ''
        )
    """)
    suspend fun enqueueSaleDelete(
        saleNumber: String,
        queuedAt: Long = System.currentTimeMillis()
    )

    @Query("""
        UPDATE product_stock
        SET availableQuantity = availableQuantity - :quantity,
            availableWeightKg = availableWeightKg - :weightKg,
            updatedAt = :updatedAt
        WHERE productId = :productId
        AND availableQuantity + 0.000001 >= :quantity
        AND availableWeightKg + 0.000001 >= :weightKg
    """)
    suspend fun deductStockForSale(
        productId: Long,
        quantity: Double,
        weightKg: Double,
        updatedAt: Long
    ): Int

    @Query("""
        UPDATE product_stock
        SET availableQuantity = availableQuantity + :quantity,
            availableWeightKg = availableWeightKg + :weightKg,
            updatedAt = :updatedAt
        WHERE productId = :productId
    """)
    suspend fun restoreStockForEdit(
        productId: Long,
        quantity: Double,
        weightKg: Double,
        updatedAt: Long
    ): Int

    @Transaction
    suspend fun insertSaleWithStock(sale: Sale): Long {

        val product = getProductForStock(sale.productId)
            ?: throw IllegalStateException("Selected product was not found.")

        val stock = getStockForSale(sale.productId)
            ?: throw IllegalStateException(
                "Stock record not found. Please check Inventory."
            )

        validateSaleStockValues(sale)

        if (stock.availableQuantity + 0.000001 < sale.quantity) {
            throw IllegalStateException(
                "INSUFFICIENT STOCK: ${product.productName}. " +
                        "Available quantity: ${stock.availableQuantity}. " +
                        "Required quantity: ${sale.quantity}."
            )
        }

        if (stock.availableWeightKg + 0.000001 < sale.totalWeightKg) {
            throw IllegalStateException(
                "INSUFFICIENT WEIGHT STOCK: ${product.productName}. " +
                        "Available weight: ${stock.availableWeightKg} KG. " +
                        "Required weight: ${sale.totalWeightKg} KG."
            )
        }

        val currentTime = System.currentTimeMillis()

        val updatedRows = deductStockForSale(
            productId = sale.productId,
            quantity = sale.quantity,
            weightKg = sale.totalWeightKg,
            updatedAt = currentTime
        )

        check(updatedRows == 1) {
            "Stock is insufficient or has changed. Refresh Inventory and try again."
        }

        val saleId = insertSale(sale)

        insertCustomerLedgerEntry(
            CustomerLedgerEntry(
                customerId = sale.customerId,
                customerName = sale.customerName,
                transactionType = "SALE",
                referenceId = saleId,
                referenceNumber = sale.saleNumber,
                debitAmount = sale.totalAmount,
                creditAmount = sale.amountReceived,
                paymentMode = sale.paymentMode,
                notes = sale.notes,
                transactionDate = sale.saleDate,
                createdAt = currentTime
            )
        )

        insertStockMovement(
            StockMovement(
                productId = sale.productId,
                referenceType = "SALE",
                referenceId = saleId,
                referenceNumber = sale.saleNumber,
                quantityDelta = -sale.quantity,
                weightDeltaKg = -sale.totalWeightKg,
                notes = "Stock deducted for sale",
                createdAt = currentTime
            )
        )

        enqueueSaleSync(
            saleNumber = sale.saleNumber,
            queuedAt = currentTime
        )

        return saleId
    }

    @Transaction
    suspend fun updateSaleWithStock(updatedSale: Sale) {

        require(updatedSale.id > 0) {
            "Invalid sale record."
        }

        validateSaleStockValues(updatedSale)

        val oldSale = getSaleForEdit(updatedSale.id)
            ?: throw IllegalStateException(
                "Original sale record was not found."
            )

        val newProduct = getProductForStock(updatedSale.productId)
            ?: throw IllegalStateException(
                "Selected product was not found."
            )

        getStockForSale(oldSale.productId)
            ?: throw IllegalStateException(
                "Original product stock record was not found."
            )

        getStockForSale(updatedSale.productId)
            ?: throw IllegalStateException(
                "New product stock record was not found."
            )

        val currentTime = System.currentTimeMillis()

        val restoredRows = restoreStockForEdit(
            productId = oldSale.productId,
            quantity = oldSale.quantity,
            weightKg = oldSale.totalWeightKg,
            updatedAt = currentTime
        )

        check(restoredRows == 1) {
            "Unable to restore original sale stock."
        }

        insertStockMovement(
            StockMovement(
                productId = oldSale.productId,
                referenceType = "SALE_EDIT_RESTORE",
                referenceId = oldSale.id,
                referenceNumber =
                    "${oldSale.saleNumber}-RESTORE-$currentTime",
                quantityDelta = oldSale.quantity,
                weightDeltaKg = oldSale.totalWeightKg,
                notes = "Original sale stock restored during edit",
                createdAt = currentTime
            )
        )

        val availableStock = getStockForSale(updatedSale.productId)
            ?: throw IllegalStateException(
                "Product stock record not found."
            )

        if (
            availableStock.availableQuantity + 0.000001 <
            updatedSale.quantity
        ) {
            throw IllegalStateException(
                "INSUFFICIENT STOCK: ${newProduct.productName}. " +
                        "Available quantity: ${availableStock.availableQuantity}. " +
                        "Required quantity: ${updatedSale.quantity}."
            )
        }

        if (
            availableStock.availableWeightKg + 0.000001 <
            updatedSale.totalWeightKg
        ) {
            throw IllegalStateException(
                "INSUFFICIENT WEIGHT STOCK: ${newProduct.productName}. " +
                        "Available weight: ${availableStock.availableWeightKg} KG. " +
                        "Required weight: ${updatedSale.totalWeightKg} KG."
            )
        }

        val deductedRows = deductStockForSale(
            productId = updatedSale.productId,
            quantity = updatedSale.quantity,
            weightKg = updatedSale.totalWeightKg,
            updatedAt = currentTime
        )

        check(deductedRows == 1) {
            "Revised sale stock is insufficient or has changed."
        }

        insertStockMovement(
            StockMovement(
                productId = updatedSale.productId,
                referenceType = "SALE_EDIT",
                referenceId = oldSale.id,
                referenceNumber =
                    "${updatedSale.saleNumber}-EDIT-$currentTime",
                quantityDelta = -updatedSale.quantity,
                weightDeltaKg = -updatedSale.totalWeightKg,
                notes = "Revised sale stock deducted during edit",
                createdAt = currentTime
            )
        )

        updateSale(updatedSale)

        val existingLedgerEntry =
            getSaleLedgerEntry(updatedSale.id)

        if (existingLedgerEntry != null) {

            updateCustomerLedgerEntry(
                existingLedgerEntry.copy(
                    customerId = updatedSale.customerId,
                    customerName = updatedSale.customerName,
                    referenceNumber = updatedSale.saleNumber,
                    debitAmount = updatedSale.totalAmount,
                    creditAmount = updatedSale.amountReceived,
                    paymentMode = updatedSale.paymentMode,
                    notes = updatedSale.notes,
                    transactionDate = updatedSale.saleDate
                )
            )

        } else {

            insertCustomerLedgerEntry(
                CustomerLedgerEntry(
                    customerId = updatedSale.customerId,
                    customerName = updatedSale.customerName,
                    transactionType = "SALE",
                    referenceId = updatedSale.id,
                    referenceNumber = updatedSale.saleNumber,
                    debitAmount = updatedSale.totalAmount,
                    creditAmount = updatedSale.amountReceived,
                    paymentMode = updatedSale.paymentMode,
                    notes = updatedSale.notes,
                    transactionDate = updatedSale.saleDate,
                    createdAt = currentTime
                )
            )
        }

        enqueueSaleSync(
            saleNumber = updatedSale.saleNumber,
            queuedAt = currentTime
        )
    }

    @Transaction
    suspend fun deleteSaleWithStock(
        saleId: Long
    ): Boolean {

        require(saleId > 0) {
            "Invalid sale record."
        }

        val sale = getSaleForEdit(saleId)
            ?: throw IllegalStateException(
                "Sale record not found."
            )

        val currentTime = System.currentTimeMillis()

        // Restore the quantity and weight deducted by this sale.
        val restoredRows = restoreStockForEdit(
            productId = sale.productId,
            quantity = sale.quantity,
            weightKg = sale.totalWeightKg,
            updatedAt = currentTime
        )

        check(restoredRows == 1) {
            "Unable to restore stock for this sale."
        }

        // Keep an audit record of the stock reversal.
        insertStockMovement(
            StockMovement(
                productId = sale.productId,
                referenceType = "SALE_DELETE",
                referenceId = sale.id,
                referenceNumber =
                    "${sale.saleNumber}-DELETE-$currentTime",
                quantityDelta = sale.quantity,
                weightDeltaKg = sale.totalWeightKg,
                notes = "Sale deleted; sold stock restored",
                createdAt = currentTime
            )
        )

        // Remove only the ledger entry linked to this sale.
        val ledgerEntry =
            getSaleLedgerEntry(sale.id)

        if (ledgerEntry != null) {
            deleteCustomerLedgerEntry(ledgerEntry.id)
        }

        val deletedRows =
            deleteSaleRecord(sale.id)

        check(deletedRows == 1) {
            "Sale could not be deleted."
        }

        // Queue the Firebase tombstone atomically with local deletion.
        enqueueSaleDelete(
            saleNumber = sale.saleNumber,
            queuedAt = currentTime
        )

        return true
    }

    private fun validateSaleStockValues(sale: Sale) {
        require(sale.quantity > 0) {
            "Sale quantity must be greater than zero."
        }

        require(sale.totalWeightKg > 0) {
            "Sale weight must be greater than zero."
        }
    }

    @Query("""
        SELECT * FROM sales
        ORDER BY saleDate DESC, id DESC
    """)
    fun getAllSales(): Flow<List<Sale>>

    @Query("""
        SELECT * FROM sales
        WHERE customerId = :customerId
        ORDER BY saleDate DESC, id DESC
    """)
    fun getSalesByCustomer(customerId: Long): Flow<List<Sale>>

    @Query("""
        SELECT * FROM sales
        WHERE productId = :productId
        ORDER BY saleDate DESC, id DESC
    """)
    fun getSalesByProduct(productId: Long): Flow<List<Sale>>

    @Query("""
        SELECT * FROM sales
        WHERE saleNumber LIKE '%' || :search || '%'
        OR customerName LIKE '%' || :search || '%'
        OR productName LIKE '%' || :search || '%'
        ORDER BY saleDate DESC, id DESC
    """)
    fun searchSales(search: String): Flow<List<Sale>>

    @Query("""
        SELECT * FROM sales
        WHERE id = :id
        LIMIT 1
    """)
    suspend fun getSaleById(id: Long): Sale?

    @Query("""
        SELECT COALESCE(SUM(totalAmount), 0)
        FROM sales
    """)
    fun getTotalSalesAmount(): Flow<Double>

    @Query("""
        SELECT COALESCE(SUM(amountReceived), 0)
        FROM sales
    """)
    fun getTotalSalesReceived(): Flow<Double>

    @Query("""
        SELECT COALESCE(SUM(pendingAmount), 0)
        FROM sales
    """)
    fun getTotalSalesPending(): Flow<Double>

    @Query("SELECT COUNT(*) FROM sales")
    suspend fun getSaleCount(): Int

    @Query("""
        SELECT COALESCE(SUM(quantity), 0)
        FROM sales
        WHERE productId = :productId
    """)
    suspend fun getSoldQuantity(productId: Long): Double

    @Query("""
        SELECT COALESCE(SUM(totalWeightKg), 0)
        FROM sales
        WHERE productId = :productId
    """)
    suspend fun getSoldWeight(productId: Long): Double
}
