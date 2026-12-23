
package com.example.pavantraders.data.repository

import android.util.Base64
import com.example.pavantraders.data.database.AppDatabase
import com.example.pavantraders.data.database.CashFlowEntry
import com.example.pavantraders.data.database.CustomerLedgerEntry
import com.example.pavantraders.data.database.Party
import com.example.pavantraders.data.database.Product
import com.example.pavantraders.data.database.Purchase
import com.example.pavantraders.data.database.Sale
import com.example.pavantraders.data.database.StockMovement
import kotlinx.coroutines.flow.first
import java.nio.charset.StandardCharsets

class FirebaseSyncRepository(
    private val database: AppDatabase,
    private val firebaseSyncManager: FirebaseSyncManager
) {

    companion object {
        private const val PRODUCTS = "products"
        private const val PARTIES = "parties"
        private const val PURCHASES = "purchases"
        private const val SALES = "sales"
        private const val STOCK = "stock"
        private const val STOCK_MOVEMENTS = "stock_movements"
        private const val LEDGER = "ledger_entries"
        private const val CASH_FLOW = "cash_flow"
    }

    /**
     * Controlled initial upload.
     * Do not use this to initialize a second device before downloading
     * existing cloud data.
     */
    suspend fun uploadExistingLocalData(): Result<Int> {
        return try {
            verifyAccess()

            var count = 0

            val products = database.productDao().getAllProducts().first()
            val parties = database.partyDao().getAllParties().first()

            val productCodes = products.associate {
                it.id to it.productCode
            }

            val partyCodes = parties.associate {
                it.id to it.partyCode
            }

            products.forEach {
                upload(PRODUCTS, it.productCode, productMap(it))
                count++
            }

            parties.forEach {
                upload(PARTIES, it.partyCode, partyMap(it))
                count++
            }

            val purchases = database.purchaseDao()
                .getAllPurchases().first()

            purchases.forEach { purchase ->
                val productCode = productCodes[purchase.productId]
                    ?: error("Product mapping missing for ${purchase.purchaseNumber}")

                val supplierCode = partyCodes[purchase.supplierId]
                    ?: error("Supplier mapping missing for ${purchase.purchaseNumber}")

                upload(
                    PURCHASES,
                    purchase.purchaseNumber,
                    purchaseMap(purchase, productCode, supplierCode)
                )
                count++
            }

            val sales = database.saleDao().getAllSales().first()

            sales.forEach { sale ->
                val productCode = productCodes[sale.productId]
                    ?: error("Product mapping missing for ${sale.saleNumber}")

                val customerCode = partyCodes[sale.customerId]
                    ?: error("Customer mapping missing for ${sale.saleNumber}")

                upload(
                    SALES,
                    sale.saleNumber,
                    saleMap(sale, productCode, customerCode)
                )
                count++
            }

            count += uploadStockSnapshots(productCodes)
            count += uploadMovementSnapshots(productCodes)
            count += uploadLedgerSnapshots(partyCodes)
            count += uploadCashFlowSnapshots(partyCodes)

            Result.success(count)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Uploads pending local changes.
     *
     * This method never applies stock movements to Room.
     * Stock is uploaded as its current balance snapshot.
     */
    suspend fun processPendingOutbox(): Result<Int> {
        return try {
            verifyAccess()

            val outboxDao = database.syncOutboxDao()
            val pending = outboxDao.getPending(100)

            if (pending.isEmpty()) {
                return Result.success(0)
            }

            val products = database.productDao().getAllProducts().first()
            val parties = database.partyDao().getAllParties().first()

            val productCodes = products.associate {
                it.id to it.productCode
            }

            val partyCodes = parties.associate {
                it.id to it.partyCode
            }

            val purchases = database.purchaseDao().getAllPurchases().first()
            val sales = database.saleDao().getAllSales().first()
            val stocks = database.stockDao().getAllStock().first()
            val movements = database.stockDao().getAllStockMovements().first()
            val ledgerEntries = database.customerLedgerDao()
                .getAllLedgerEntries().first()
            val cashEntries = database.cashFlowDao().getAllEntries().first()

            var uploadedCount = 0
            var transactionChanged = false

            for (entry in pending) {
                try {
                    when (entry.entityType) {

                        "PRODUCT" -> {
                            val product = products.firstOrNull {
                                it.productCode == entry.entityId
                            }

                            if (entry.operation == "DELETE") {
                                uploadDeleted(PRODUCTS, entry.entityId)
                            } else {
                                requireNotNull(product) {
                                    "Product not found: ${entry.entityId}"
                                }
                                upload(
                                    PRODUCTS,
                                    product.productCode,
                                    productMap(product)
                                )
                            }
                        }

                        "PARTY" -> {
                            val party = parties.firstOrNull {
                                it.partyCode == entry.entityId
                            }

                            if (entry.operation == "DELETE") {
                                uploadDeleted(PARTIES, entry.entityId)
                            } else {
                                requireNotNull(party) {
                                    "Party not found: ${entry.entityId}"
                                }
                                upload(
                                    PARTIES,
                                    party.partyCode,
                                    partyMap(party)
                                )
                            }
                        }

                        "PURCHASE" -> {
                            val purchase = purchases.firstOrNull {
                                it.purchaseNumber == entry.entityId
                            }

                            if (entry.operation == "DELETE") {
                                uploadDeleted(PURCHASES, entry.entityId)
                            } else {
                                requireNotNull(purchase) {
                                    "Purchase not found: ${entry.entityId}"
                                }

                                val productCode = productCodes[purchase.productId]
                                    ?: error("Purchase product mapping missing")

                                val supplierCode = partyCodes[purchase.supplierId]
                                    ?: error("Purchase supplier mapping missing")

                                upload(
                                    PURCHASES,
                                    purchase.purchaseNumber,
                                    purchaseMap(
                                        purchase,
                                        productCode,
                                        supplierCode
                                    )
                                )

                                transactionChanged = true
                            }
                        }

                        "SALE" -> {
                            val sale = sales.firstOrNull {
                                it.saleNumber == entry.entityId
                            }

                            if (entry.operation == "DELETE") {
                                uploadDeleted(SALES, entry.entityId)
                            } else {
                                requireNotNull(sale) {
                                    "Sale not found: ${entry.entityId}"
                                }

                                val productCode = productCodes[sale.productId]
                                    ?: error("Sale product mapping missing")

                                val customerCode = partyCodes[sale.customerId]
                                    ?: error("Sale customer mapping missing")

                                upload(
                                    SALES,
                                    sale.saleNumber,
                                    saleMap(
                                        sale,
                                        productCode,
                                        customerCode
                                    )
                                )

                                transactionChanged = true
                            }
                        }

                        "STOCK" -> {
                            val stock = stocks.firstOrNull {
                                productCodes[it.productId] == entry.entityId
                            }

                            if (entry.operation == "DELETE") {
                                uploadDeleted(STOCK, entry.entityId)
                            } else {
                                requireNotNull(stock) {
                                    "Stock not found: ${entry.entityId}"
                                }

                                upload(
                                    STOCK,
                                    entry.entityId,
                                    mapOf(
                                        "productCode" to entry.entityId,
                                        "availableQuantity" to stock.availableQuantity,
                                        "availableWeightKg" to stock.availableWeightKg,
                                        "updatedAt" to stock.updatedAt,
                                        "isDeleted" to false
                                    )
                                )
                            }
                        }

                        "STOCK_MOVEMENT" -> {
                            val movement = movements.firstOrNull {
                                movementSyncId(it) == entry.entityId
                            }

                            if (entry.operation == "DELETE") {
                                uploadDeleted(
                                    STOCK_MOVEMENTS,
                                    stableDocumentId(entry.entityId)
                                )
                            } else {
                                requireNotNull(movement) {
                                    "Stock movement not found: ${entry.entityId}"
                                }

                                val productCode =
                                    productCodes[movement.productId]
                                        ?: error("Movement product mapping missing")

                                upload(
                                    STOCK_MOVEMENTS,
                                    stableDocumentId(entry.entityId),
                                    stockMovementMap(movement, productCode)
                                )
                            }
                        }

                        "LEDGER" -> {
                            val ledger = ledgerEntries.firstOrNull {
                                ledgerSyncId(it) == entry.entityId
                            }

                            if (entry.operation == "DELETE") {
                                uploadDeleted(
                                    LEDGER,
                                    stableDocumentId(entry.entityId)
                                )
                            } else {
                                requireNotNull(ledger) {
                                    "Ledger entry not found: ${entry.entityId}"
                                }

                                val partyCode = partyCodes[ledger.customerId]
                                    ?: error("Ledger party mapping missing")

                                upload(
                                    LEDGER,
                                    stableDocumentId(entry.entityId),
                                    ledgerMap(ledger, partyCode)
                                )
                            }
                        }

                        "CASH_FLOW" -> {
                            val cashEntry = cashEntries.firstOrNull {
                                cashFlowSyncId(it) == entry.entityId
                            }

                            if (entry.operation == "DELETE") {
                                uploadDeleted(
                                    CASH_FLOW,
                                    stableDocumentId(entry.entityId)
                                )
                            } else {
                                requireNotNull(cashEntry) {
                                    "Cash flow entry not found: ${entry.entityId}"
                                }

                                val partyCode =
                                    if (cashEntry.partyId > 0) {
                                        partyCodes[cashEntry.partyId]
                                            ?: error("Cash flow party mapping missing")
                                    } else {
                                        ""
                                    }

                                upload(
                                    CASH_FLOW,
                                    stableDocumentId(entry.entityId),
                                    cashFlowMap(cashEntry, partyCode)
                                )
                            }
                        }

                        else -> error(
                            "Unknown sync entity type: ${entry.entityType}"
                        )
                    }

                    outboxDao.remove(entry.id)
                    uploadedCount++

                } catch (e: Exception) {
                    outboxDao.markFailed(
                        entry.id,
                        e.message ?: "Unknown sync error"
                    )
                }
            }

            // Purchase and sale transactions also change stock,
            // stock movement history and ledger balances.
            // Upload their latest snapshots without replaying movements.
            if (transactionChanged) {
                uploadStockSnapshots(productCodes)
                uploadMovementSnapshots(productCodes)
                uploadLedgerSnapshots(partyCodes)
            }

            Result.success(uploadedCount)

        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private suspend fun verifyAccess() {
        val access = firebaseSyncManager.verifyBusinessAccess()

        if (access.isFailure) {
            throw access.exceptionOrNull()
                ?: IllegalStateException("Business access denied.")
        }
    }

    private suspend fun uploadStockSnapshots(
        productCodes: Map<Long, String>
    ): Int {
        val stocks = database.stockDao().getAllStock().first()
        var count = 0

        stocks.forEach { stock ->
            val productCode = productCodes[stock.productId]
                ?: error("Product mapping missing for stock ${stock.productId}")

            upload(
                STOCK,
                productCode,
                mapOf(
                    "productCode" to productCode,
                    "availableQuantity" to stock.availableQuantity,
                    "availableWeightKg" to stock.availableWeightKg,
                    "updatedAt" to stock.updatedAt,
                    "isDeleted" to false
                )
            )
            count++
        }

        return count
    }

    private suspend fun uploadMovementSnapshots(
        productCodes: Map<Long, String>
    ): Int {
        val movements = database.stockDao()
            .getAllStockMovements().first()

        var count = 0

        movements.forEach { movement ->
            val productCode = productCodes[movement.productId]
                ?: error("Product mapping missing for movement ${movement.id}")

            upload(
                STOCK_MOVEMENTS,
                stableDocumentId(movementSyncId(movement)),
                stockMovementMap(movement, productCode)
            )
            count++
        }

        return count
    }

    private suspend fun uploadLedgerSnapshots(
        partyCodes: Map<Long, String>
    ): Int {
        val entries = database.customerLedgerDao()
            .getAllLedgerEntries().first()

        var count = 0

        entries.forEach { entry ->
            val partyCode = partyCodes[entry.customerId]
                ?: error("Party mapping missing for ledger ${entry.id}")

            upload(
                LEDGER,
                stableDocumentId(ledgerSyncId(entry)),
                ledgerMap(entry, partyCode)
            )
            count++
        }

        return count
    }

    private suspend fun uploadCashFlowSnapshots(
        partyCodes: Map<Long, String>
    ): Int {
        val entries = database.cashFlowDao().getAllEntries().first()
        var count = 0

        entries.forEach { entry ->
            val partyCode = if (entry.partyId > 0) {
                partyCodes[entry.partyId]
                    ?: error("Party mapping missing for cash flow ${entry.id}")
            } else {
                ""
            }

            upload(
                CASH_FLOW,
                stableDocumentId(cashFlowSyncId(entry)),
                cashFlowMap(entry, partyCode)
            )
            count++
        }

        return count
    }

    private suspend fun upload(
        collection: String,
        documentId: String,
        data: Map<String, Any?>
    ) {
        val result = firebaseSyncManager.uploadDocument(
            collection = collection,
            documentId = documentId,
            data = data
        )

        if (result.isFailure) {
            throw result.exceptionOrNull()
                ?: IllegalStateException(
                    "Cloud upload failed for $collection/$documentId."
                )
        }
    }

    private suspend fun uploadDeleted(
        collection: String,
        documentId: String
    ) {
        upload(
            collection,
            documentId,
            mapOf(
                "isDeleted" to true,
                "deletedAt" to System.currentTimeMillis()
            )
        )
    }

    private fun productMap(
        product: Product
    ): Map<String, Any?> = mapOf(
        "productCode" to product.productCode,
        "productName" to product.productName,
        "category" to product.category,
        "quantityEnabled" to product.quantityEnabled,
        "quantityUnit" to product.quantityUnit,
        "weightEnabled" to product.weightEnabled,
        "weightUnit" to product.weightUnit,
        "defaultUnitWeightKg" to product.defaultUnitWeightKg,
        "openingQuantity" to product.openingQuantity,
        "openingWeightKg" to product.openingWeightKg,
        "minimumStockQuantity" to product.minimumStockQuantity,
        "minimumStockWeightKg" to product.minimumStockWeightKg,
        "isActive" to product.isActive,
        "createdAt" to product.createdAt,
        "isDeleted" to false
    )

    private fun partyMap(
        party: Party
    ): Map<String, Any?> = mapOf(
        "partyCode" to party.partyCode,
        "partyName" to party.partyName,
        "partyType" to party.partyType,
        "mobileNumber" to party.mobileNumber,
        "address" to party.address,
        "city" to party.city,
        "openingBalance" to party.openingBalance,
        "openingBalanceType" to party.openingBalanceType,
        "isActive" to party.isActive,
        "createdAt" to party.createdAt,
        "isDeleted" to false
    )

    private fun purchaseMap(
        purchase: Purchase,
        productCode: String,
        supplierCode: String
    ): Map<String, Any?> = mapOf(
        "purchaseNumber" to purchase.purchaseNumber,
        "supplierCode" to supplierCode,
        "supplierName" to purchase.supplierName,
        "productCode" to productCode,
        "productName" to purchase.productName,
        "quantity" to purchase.quantity,
        "quantityUnit" to purchase.quantityUnit,
        "weightPerUnitKg" to purchase.weightPerUnitKg,
        "totalWeightKg" to purchase.totalWeightKg,
        "purchaseRate" to purchase.purchaseRate,
        "totalAmount" to purchase.totalAmount,
        "amountPaid" to purchase.amountPaid,
        "pendingAmount" to purchase.pendingAmount,
        "paymentMode" to purchase.paymentMode,
        "purchaseDate" to purchase.purchaseDate,
        "notes" to purchase.notes,
        "createdAt" to purchase.createdAt,
        "isDeleted" to false
    )

    private fun saleMap(
        sale: Sale,
        productCode: String,
        customerCode: String
    ): Map<String, Any?> = mapOf(
        "saleNumber" to sale.saleNumber,
        "customerCode" to customerCode,
        "customerName" to sale.customerName,
        "productCode" to productCode,
        "productName" to sale.productName,
        "quantity" to sale.quantity,
        "quantityUnit" to sale.quantityUnit,
        "weightPerUnitKg" to sale.weightPerUnitKg,
        "totalWeightKg" to sale.totalWeightKg,
        "rateUnit" to sale.rateUnit,
        "saleRate" to sale.saleRate,
        "totalAmount" to sale.totalAmount,
        "amountReceived" to sale.amountReceived,
        "pendingAmount" to sale.pendingAmount,
        "paymentMode" to sale.paymentMode,
        "saleDate" to sale.saleDate,
        "notes" to sale.notes,
        "createdAt" to sale.createdAt,
        "isDeleted" to false
    )

    private fun stockMovementMap(
        movement: StockMovement,
        productCode: String
    ): Map<String, Any?> = mapOf(
        "productCode" to productCode,
        "referenceType" to movement.referenceType,
        "referenceNumber" to movement.referenceNumber,
        "quantityDelta" to movement.quantityDelta,
        "weightDeltaKg" to movement.weightDeltaKg,
        "notes" to movement.notes,
        "createdAt" to movement.createdAt,
        "isDeleted" to false
    )

    private fun ledgerMap(
        entry: CustomerLedgerEntry,
        partyCode: String
    ): Map<String, Any?> = mapOf(
        "partyCode" to partyCode,
        "customerName" to entry.customerName,
        "transactionType" to entry.transactionType,
        "referenceNumber" to entry.referenceNumber,
        "debitAmount" to entry.debitAmount,
        "creditAmount" to entry.creditAmount,
        "paymentMode" to entry.paymentMode,
        "notes" to entry.notes,
        "transactionDate" to entry.transactionDate,
        "createdAt" to entry.createdAt,
        "isDeleted" to false
    )

    private fun cashFlowMap(
        entry: CashFlowEntry,
        partyCode: String
    ): Map<String, Any?> = mapOf(
        "transactionType" to entry.transactionType,
        "category" to entry.category,
        "amount" to entry.amount,
        "paymentMode" to entry.paymentMode,
        "fromAccount" to entry.fromAccount,
        "toAccount" to entry.toAccount,
        "partyCode" to partyCode,
        "partyName" to entry.partyName,
        "referenceType" to entry.referenceType,
        "referenceNumber" to entry.referenceNumber,
        "notes" to entry.notes,
        "transactionDate" to entry.transactionDate,
        "createdAt" to entry.createdAt,
        "isDeleted" to false
    )

    private fun movementSyncId(
        movement: StockMovement
    ): String = "${movement.referenceType}-${movement.referenceNumber}"

    private fun ledgerSyncId(
        entry: CustomerLedgerEntry
    ): String = listOf(
        entry.transactionType,
        entry.referenceNumber.ifBlank { "NO-REFERENCE" },
        entry.createdAt.toString()
    ).joinToString("-")

    private fun cashFlowSyncId(
        entry: CashFlowEntry
    ): String = listOf(
        "CASH",
        entry.createdAt.toString(),
        entry.transactionType,
        entry.category,
        entry.amount.toString(),
        entry.referenceNumber
    ).joinToString("-")

    private fun stableDocumentId(
        vararg parts: String
    ): String {
        val raw = parts.joinToString("|")

        return Base64.encodeToString(
            raw.toByteArray(StandardCharsets.UTF_8),
            Base64.URL_SAFE or Base64.NO_WRAP or Base64.NO_PADDING
        )
    }
}
