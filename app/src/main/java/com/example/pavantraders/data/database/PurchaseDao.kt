
package com.example.pavantraders.data.database

import androidx.room.*
import kotlinx.coroutines.flow.Flow

@Dao
interface PurchaseDao {

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertPurchase(purchase: Purchase): Long

    @Update
    suspend fun updatePurchase(purchase: Purchase)

    @Query("DELETE FROM purchases WHERE id = :purchaseId")
    suspend fun deletePurchaseRecord(purchaseId: Long): Int

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertStockMovement(
        movement: StockMovement
    ): Long

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertSupplierLedgerEntry(
        entry: CustomerLedgerEntry
    ): Long

    @Update
    suspend fun updateSupplierLedgerEntry(
        entry: CustomerLedgerEntry
    )

    @Query("""
        DELETE FROM customer_ledger_entries
        WHERE id = :entryId
    """)
    suspend fun deleteSupplierLedgerEntry(
        entryId: Long
    ): Int

    @Query("""
        SELECT * FROM customer_ledger_entries
        WHERE transactionType = 'PURCHASE'
        AND referenceId = :purchaseId
        LIMIT 1
    """)
    suspend fun getPurchaseLedgerEntry(
        purchaseId: Long
    ): CustomerLedgerEntry?

    @Query("""
        SELECT * FROM purchases
        WHERE id = :purchaseId
        LIMIT 1
    """)
    suspend fun getPurchaseForEdit(
        purchaseId: Long
    ): Purchase?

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
            'PURCHASE',
            :purchaseNumber,
            'UPSERT',
            :queuedAt,
            0,
            ''
        )
    """)
    suspend fun enqueuePurchaseSync(
        purchaseNumber: String,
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
            'PURCHASE',
            :purchaseNumber,
            'DELETE',
            :queuedAt,
            0,
            ''
        )
    """)
    suspend fun enqueuePurchaseDelete(
        purchaseNumber: String,
        queuedAt: Long = System.currentTimeMillis()
    )

    @Query("""
        UPDATE product_stock
        SET availableQuantity = availableQuantity + :quantityDelta,
            availableWeightKg = availableWeightKg + :weightDeltaKg,
            updatedAt = :updatedAt
        WHERE productId = :productId
        AND availableQuantity + :quantityDelta >= -0.000001
        AND availableWeightKg + :weightDeltaKg >= -0.000001
    """)
    suspend fun applyStockDelta(
        productId: Long,
        quantityDelta: Double,
        weightDeltaKg: Double,
        updatedAt: Long
    ): Int

    @Query("""
        UPDATE product_stock
        SET availableQuantity = availableQuantity + :quantity,
            availableWeightKg = availableWeightKg + :weightKg,
            updatedAt = :updatedAt
        WHERE productId = :productId
    """)
    suspend fun addPurchaseStock(
        productId: Long,
        quantity: Double,
        weightKg: Double,
        updatedAt: Long
    ): Int

    @Transaction
    suspend fun insertPurchaseWithStock(
        purchase: Purchase
    ): Long {

        val purchaseId = insertPurchase(purchase)
        val currentTime = System.currentTimeMillis()

        val updatedRows = addPurchaseStock(
            productId = purchase.productId,
            quantity = purchase.quantity,
            weightKg = purchase.totalWeightKg,
            updatedAt = currentTime
        )

        check(updatedRows == 1) {
            "Stock record not found for this product. Purchase was not saved."
        }

        insertStockMovement(
            StockMovement(
                productId = purchase.productId,
                referenceType = "PURCHASE",
                referenceId = purchaseId,
                referenceNumber = purchase.purchaseNumber,
                quantityDelta = purchase.quantity,
                weightDeltaKg = purchase.totalWeightKg,
                notes = "Purchase stock received",
                createdAt = currentTime
            )
        )

        insertSupplierLedgerEntry(
            CustomerLedgerEntry(
                customerId = purchase.supplierId,
                customerName = purchase.supplierName,
                transactionType = "PURCHASE",
                referenceId = purchaseId,
                referenceNumber = purchase.purchaseNumber,
                debitAmount = purchase.amountPaid,
                creditAmount = purchase.totalAmount,
                paymentMode = purchase.paymentMode,
                notes = purchase.notes,
                transactionDate = purchase.purchaseDate,
                createdAt = currentTime
            )
        )

        enqueuePurchaseSync(
            purchaseNumber = purchase.purchaseNumber,
            queuedAt = currentTime
        )

        return purchaseId
    }

    @Transaction
    suspend fun updatePurchaseWithStock(
        updatedPurchase: Purchase
    ) {

        require(updatedPurchase.id > 0) {
            "Invalid purchase record."
        }

        val oldPurchase = getPurchaseForEdit(updatedPurchase.id)
            ?: throw IllegalStateException("Purchase record not found.")

        val currentTime = System.currentTimeMillis()

        if (oldPurchase.productId == updatedPurchase.productId) {

            val quantityDelta =
                updatedPurchase.quantity - oldPurchase.quantity

            val weightDelta =
                updatedPurchase.totalWeightKg - oldPurchase.totalWeightKg

            if (quantityDelta != 0.0 || weightDelta != 0.0) {

                val updatedRows = applyStockDelta(
                    productId = oldPurchase.productId,
                    quantityDelta = quantityDelta,
                    weightDeltaKg = weightDelta,
                    updatedAt = currentTime
                )

                check(updatedRows == 1) {
                    "Purchase edit rejected. Stock would become negative or stock record is missing."
                }

                insertStockMovement(
                    StockMovement(
                        productId = oldPurchase.productId,
                        referenceType = "PURCHASE_EDIT",
                        referenceId = oldPurchase.id,
                        referenceNumber =
                            "${oldPurchase.purchaseNumber}-EDIT-$currentTime",
                        quantityDelta = quantityDelta,
                        weightDeltaKg = weightDelta,
                        notes = "Stock correction after purchase edit",
                        createdAt = currentTime
                    )
                )
            }

        } else {

            val oldStockUpdated = applyStockDelta(
                productId = oldPurchase.productId,
                quantityDelta = -oldPurchase.quantity,
                weightDeltaKg = -oldPurchase.totalWeightKg,
                updatedAt = currentTime
            )

            check(oldStockUpdated == 1) {
                "Cannot change product. Existing purchase stock has already been consumed or stock record is missing."
            }

            insertStockMovement(
                StockMovement(
                    productId = oldPurchase.productId,
                    referenceType = "PURCHASE_EDIT_REVERSAL",
                    referenceId = oldPurchase.id,
                    referenceNumber =
                        "${oldPurchase.purchaseNumber}-REV-$currentTime",
                    quantityDelta = -oldPurchase.quantity,
                    weightDeltaKg = -oldPurchase.totalWeightKg,
                    notes = "Old product stock reversed after purchase edit",
                    createdAt = currentTime
                )
            )

            val newStockUpdated = addPurchaseStock(
                productId = updatedPurchase.productId,
                quantity = updatedPurchase.quantity,
                weightKg = updatedPurchase.totalWeightKg,
                updatedAt = currentTime
            )

            check(newStockUpdated == 1) {
                "New product stock record not found. Purchase edit cancelled."
            }

            insertStockMovement(
                StockMovement(
                    productId = updatedPurchase.productId,
                    referenceType = "PURCHASE_EDIT",
                    referenceId = oldPurchase.id,
                    referenceNumber =
                        "${updatedPurchase.purchaseNumber}-NEW-$currentTime",
                    quantityDelta = updatedPurchase.quantity,
                    weightDeltaKg = updatedPurchase.totalWeightKg,
                    notes = "New product stock added after purchase edit",
                    createdAt = currentTime
                )
            )
        }

        updatePurchase(updatedPurchase)

        val existingLedgerEntry =
            getPurchaseLedgerEntry(updatedPurchase.id)

        if (existingLedgerEntry != null) {

            updateSupplierLedgerEntry(
                existingLedgerEntry.copy(
                    customerId = updatedPurchase.supplierId,
                    customerName = updatedPurchase.supplierName,
                    referenceNumber = updatedPurchase.purchaseNumber,
                    debitAmount = updatedPurchase.amountPaid,
                    creditAmount = updatedPurchase.totalAmount,
                    paymentMode = updatedPurchase.paymentMode,
                    notes = updatedPurchase.notes,
                    transactionDate = updatedPurchase.purchaseDate
                )
            )

        } else {

            insertSupplierLedgerEntry(
                CustomerLedgerEntry(
                    customerId = updatedPurchase.supplierId,
                    customerName = updatedPurchase.supplierName,
                    transactionType = "PURCHASE",
                    referenceId = updatedPurchase.id,
                    referenceNumber = updatedPurchase.purchaseNumber,
                    debitAmount = updatedPurchase.amountPaid,
                    creditAmount = updatedPurchase.totalAmount,
                    paymentMode = updatedPurchase.paymentMode,
                    notes = updatedPurchase.notes,
                    transactionDate = updatedPurchase.purchaseDate,
                    createdAt = currentTime
                )
            )
        }

        enqueuePurchaseSync(
            purchaseNumber = updatedPurchase.purchaseNumber,
            queuedAt = currentTime
        )
    }

    @Transaction
    suspend fun deletePurchaseWithStock(
        purchaseId: Long
    ): Boolean {

        require(purchaseId > 0) {
            "Invalid purchase record."
        }

        val purchase = getPurchaseForEdit(purchaseId)
            ?: throw IllegalStateException(
                "Purchase record not found."
            )

        val currentTime = System.currentTimeMillis()

        // Reverse the original purchase stock.
        // Deletion is rejected if that stock has already been consumed.
        val stockUpdated = applyStockDelta(
            productId = purchase.productId,
            quantityDelta = -purchase.quantity,
            weightDeltaKg = -purchase.totalWeightKg,
            updatedAt = currentTime
        )

        check(stockUpdated == 1) {
            "Cannot delete this purchase because the stock has already been consumed or the stock record is missing."
        }

        // Keep a permanent audit movement for the reversal.
        insertStockMovement(
            StockMovement(
                productId = purchase.productId,
                referenceType = "PURCHASE_DELETE",
                referenceId = purchase.id,
                referenceNumber =
                    "${purchase.purchaseNumber}-DELETE-$currentTime",
                quantityDelta = -purchase.quantity,
                weightDeltaKg = -purchase.totalWeightKg,
                notes = "Purchase deleted; original stock reversed",
                createdAt = currentTime
            )
        )

        // Remove only the ledger entry linked to this purchase.
        val ledgerEntry =
            getPurchaseLedgerEntry(purchase.id)

        if (ledgerEntry != null) {
            deleteSupplierLedgerEntry(ledgerEntry.id)
        }

        val deletedRows =
            deletePurchaseRecord(purchase.id)

        check(deletedRows == 1) {
            "Purchase could not be deleted."
        }

        // Queue cloud tombstone in the same Room transaction.
        enqueuePurchaseDelete(
            purchaseNumber = purchase.purchaseNumber,
            queuedAt = currentTime
        )

        return true
    }

    @Query("""
        SELECT * FROM purchases
        ORDER BY purchaseDate DESC, id DESC
    """)
    fun getAllPurchases(): Flow<List<Purchase>>

    @Query("""
        SELECT * FROM purchases
        WHERE supplierId = :supplierId
        ORDER BY purchaseDate DESC, id DESC
    """)
    fun getPurchasesBySupplier(
        supplierId: Long
    ): Flow<List<Purchase>>

    @Query("""
        SELECT * FROM purchases
        WHERE productId = :productId
        ORDER BY purchaseDate DESC, id DESC
    """)
    fun getPurchasesByProduct(
        productId: Long
    ): Flow<List<Purchase>>

    @Query("""
        SELECT * FROM purchases
        WHERE purchaseNumber LIKE '%' || :search || '%'
        OR supplierName LIKE '%' || :search || '%'
        OR productName LIKE '%' || :search || '%'
        ORDER BY purchaseDate DESC, id DESC
    """)
    fun searchPurchases(
        search: String
    ): Flow<List<Purchase>>

    @Query("""
        SELECT * FROM purchases
        WHERE id = :id
        LIMIT 1
    """)
    suspend fun getPurchaseById(id: Long): Purchase?

    @Query("""
        SELECT COALESCE(SUM(totalAmount), 0)
        FROM purchases
    """)
    fun getTotalPurchaseAmount(): Flow<Double>

    @Query("""
        SELECT COALESCE(SUM(amountPaid), 0)
        FROM purchases
    """)
    fun getTotalPurchasePaid(): Flow<Double>

    @Query("""
        SELECT COALESCE(SUM(pendingAmount), 0)
        FROM purchases
    """)
    fun getTotalPurchasePending(): Flow<Double>

    @Query("SELECT COUNT(*) FROM purchases")
    suspend fun getPurchaseCount(): Int
}
