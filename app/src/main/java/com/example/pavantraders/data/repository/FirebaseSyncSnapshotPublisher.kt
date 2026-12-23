package com.example.pavantraders.data.repository

import android.util.Base64
import com.example.pavantraders.data.database.AppDatabase
import com.example.pavantraders.data.database.SyncOutboxEntry
import kotlinx.coroutines.flow.first
import java.nio.charset.StandardCharsets

class FirebaseSyncSnapshotPublisher(
    private val database: AppDatabase,
    private val manager: FirebaseSyncManager
) {

    suspend fun publishBootstrapRecords(
        pending: List<SyncOutboxEntry>
    ) {
        val productsToPublish = pending
            .filter {
                it.entityType == "PRODUCT" &&
                        it.operation != "DELETE"
            }
            .map { it.entityId }
            .toSet()

        val partiesToPublish = pending
            .filter {
                it.entityType == "PARTY" &&
                        it.operation != "DELETE"
            }
            .map { it.entityId }
            .toSet()

        if (
            productsToPublish.isEmpty() &&
            partiesToPublish.isEmpty()
        ) return

        val products =
            database.productDao().getAllProducts().first()

        val parties =
            database.partyDao().getAllParties().first()

        val productCodes = products.associate {
            it.id to it.productCode
        }

        val partyCodes = parties.associate {
            it.id to it.partyCode
        }

        // Product creation generates an OPENING movement.
        if (productsToPublish.isNotEmpty()) {

            val movements =
                database.stockDao().getAllStockMovements().first()

            movements.filter { movement ->
                movement.referenceType == "OPENING" &&
                        productCodes[movement.productId]
                            ?.let { it in productsToPublish } == true
            }.forEach { movement ->

                val productCode =
                    productCodes[movement.productId]
                        ?: return@forEach

                upload(
                    "stock_movements",
                    stableId(
                        "${movement.referenceType}-${movement.referenceNumber}"
                    ),
                    mapOf(
                        "productCode" to productCode,
                        "referenceType" to movement.referenceType,
                        "referenceNumber" to movement.referenceNumber,
                        "quantityDelta" to movement.quantityDelta,
                        "weightDeltaKg" to movement.weightDeltaKg,
                        "notes" to movement.notes,
                        "createdAt" to movement.createdAt,
                        "isDeleted" to false
                    )
                )
            }
        }

        // Party creation can generate an OPENING ledger entry.
        if (partiesToPublish.isNotEmpty()) {

            val entries =
                database.customerLedgerDao()
                    .getAllLedgerEntries()
                    .first()

            entries.filter { entry ->
                entry.transactionType == "OPENING" &&
                        partyCodes[entry.customerId]
                            ?.let { it in partiesToPublish } == true
            }.forEach { entry ->

                val partyCode =
                    partyCodes[entry.customerId]
                        ?: return@forEach

                val syncId = listOf(
                    entry.transactionType,
                    entry.referenceNumber.ifBlank {
                        "NO-REFERENCE"
                    },
                    entry.createdAt.toString()
                ).joinToString("-")

                upload(
                    "ledger_entries",
                    stableId(syncId),
                    mapOf(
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
                )
            }
        }
    }

    /**
     * Rebuilds cloud stock from the complete shared movement history.
     * Movements are not applied to Room here.
     */
    suspend fun reconcileCloudStock() {

        val products =
            database.productDao().getAllProducts().first()

        if (products.isEmpty()) return

        val movementSnapshot =
            manager.downloadCollection("stock_movements")
                .getOrElse { throw it }

        val totals =
            mutableMapOf<String, Pair<Double, Double>>()

        movementSnapshot.documents.forEach { document ->

            val data = document.data ?: return@forEach

            if (data["isDeleted"] == true) return@forEach

            val productCode =
                data["productCode"] as? String ?: return@forEach

            val quantity =
                (data["quantityDelta"] as? Number)?.toDouble() ?: 0.0

            val weight =
                (data["weightDeltaKg"] as? Number)?.toDouble() ?: 0.0

            val previous =
                totals[productCode] ?: (0.0 to 0.0)

            totals[productCode] =
                (previous.first + quantity) to
                        (previous.second + weight)
        }

        products.forEach { product ->

            val balance =
                totals[product.productCode] ?: (0.0 to 0.0)

            upload(
                "stock",
                product.productCode,
                mapOf(
                    "productCode" to product.productCode,
                    "availableQuantity" to balance.first,
                    "availableWeightKg" to balance.second,
                    "updatedAt" to System.currentTimeMillis(),
                    "isDeleted" to false
                )
            )
        }
    }

    private suspend fun upload(
        collection: String,
        documentId: String,
        data: Map<String, Any?>
    ) {
        val result = manager.uploadDocument(
            collection,
            documentId,
            data
        )

        if (result.isFailure) {
            throw result.exceptionOrNull()
                ?: IllegalStateException(
                    "Failed to publish $collection/$documentId"
                )
        }
    }

    private fun stableId(value: String): String {
        return Base64.encodeToString(
            value.toByteArray(StandardCharsets.UTF_8),
            Base64.URL_SAFE or
                    Base64.NO_WRAP or
                    Base64.NO_PADDING
        )
    }
}