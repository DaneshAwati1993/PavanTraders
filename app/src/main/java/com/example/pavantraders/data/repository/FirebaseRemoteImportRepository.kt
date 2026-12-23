
package com.example.pavantraders.data.repository

import android.content.ContentValues
import androidx.sqlite.db.SupportSQLiteDatabase
import com.example.pavantraders.data.database.AppDatabase
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.QuerySnapshot

class FirebaseRemoteImportRepository(
    private val database: AppDatabase
) {
    private val db: SupportSQLiteDatabase
        get() = database.openHelper.writableDatabase

    fun applySnapshot(collection: String, snapshot: QuerySnapshot) {
        db.beginTransaction()
        try {
            snapshot.documents.forEach { document ->
                val data = document.data ?: return@forEach

                when (collection) {
                    "products" -> importProduct(document, data)
                    "parties" -> importParty(document, data)
                    "purchases" -> importPurchase(document, data)
                    "sales" -> importSale(document, data)
                    "stock" -> importStock(document, data)
                    "stock_movements" -> importMovement(document, data)
                    "ledger_entries" -> importLedger(document, data)
                    "cash_flow" -> importCashFlow(document, data)
                    else -> error("Unsupported cloud collection: $collection")
                }
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    private fun importProduct(
        doc: DocumentSnapshot,
        d: Map<String, Any>
    ) {
        val code = d.string("productCode", doc.id)
        if (code.isBlank() || hasPending("PRODUCT", code)) return

        if (d.boolean("isDeleted")) {
            db.update(
                "products",
                0,
                ContentValues().apply { put("isActive", 0) },
                "productCode = ?",
                arrayOf<Any?>(code)
            )
            return
        }

        val values = ContentValues().apply {
            put("productCode", code)
            put("productName", d.string("productName"))
            put("category", d.string("category", "General"))
            put("quantityEnabled", d.boolean("quantityEnabled", true))
            put("quantityUnit", d.string("quantityUnit", "Bags"))
            put("weightEnabled", d.boolean("weightEnabled", true))
            put("weightUnit", d.string("weightUnit", "KG"))
            put("defaultUnitWeightKg", d.double("defaultUnitWeightKg", 50.0))
            put("openingQuantity", d.double("openingQuantity"))
            put("openingWeightKg", d.double("openingWeightKg"))
            put("minimumStockQuantity", d.double("minimumStockQuantity"))
            put("minimumStockWeightKg", d.double("minimumStockWeightKg"))
            put("isActive", if (d.boolean("isActive", true)) 1 else 0)
            put("createdAt", d.long("createdAt"))
        }

        upsert("products", "productCode", code, values)

        val productId = idFor("products", "productCode", code) ?: return

        if (count("product_stock", "productId", productId) == 0) {
            db.insert(
                "product_stock",
                0,
                ContentValues().apply {
                    put("productId", productId)
                    put("availableQuantity", d.double("openingQuantity"))
                    put("availableWeightKg", d.double("openingWeightKg"))
                    put("updatedAt", d.long("createdAt"))
                }
            )
        }
    }

    private fun importParty(
        doc: DocumentSnapshot,
        d: Map<String, Any>
    ) {
        val code = d.string("partyCode", doc.id)
        if (code.isBlank() || hasPending("PARTY", code)) return

        if (d.boolean("isDeleted")) {
            db.update(
                "parties",
                0,
                ContentValues().apply { put("isActive", 0) },
                "partyCode = ?",
                arrayOf<Any?>(code)
            )
            return
        }

        val values = ContentValues().apply {
            put("partyCode", code)
            put("partyName", d.string("partyName"))
            put("partyType", d.string("partyType"))
            put("mobileNumber", d.string("mobileNumber"))
            put("address", d.string("address"))
            put("city", d.string("city", "Vijayapur"))
            put("openingBalance", d.double("openingBalance"))
            put("openingBalanceType", d.string("openingBalanceType", "NONE"))
            put("isActive", if (d.boolean("isActive", true)) 1 else 0)
            put("createdAt", d.long("createdAt"))
        }

        upsert("parties", "partyCode", code, values)
    }

    private fun importPurchase(
        doc: DocumentSnapshot,
        d: Map<String, Any>
    ) {
        val number = d.string("purchaseNumber", doc.id)
        if (number.isBlank() || hasPending("PURCHASE", number)) return

        if (d.boolean("isDeleted")) {
            db.delete(
                "purchases",
                "purchaseNumber = ?",
                arrayOf<Any?>(number)
            )
            return
        }

        val productId = idFor(
            "products",
            "productCode",
            d.string("productCode")
        ) ?: return

        val supplierId = idFor(
            "parties",
            "partyCode",
            d.string("supplierCode")
        ) ?: return

        val values = ContentValues().apply {
            put("purchaseNumber", number)
            put("supplierId", supplierId)
            put("supplierName", d.string("supplierName"))
            put("productId", productId)
            put("productName", d.string("productName"))
            put("quantity", d.double("quantity"))
            put("quantityUnit", d.string("quantityUnit", "Bags"))
            put("weightPerUnitKg", d.double("weightPerUnitKg"))
            put("totalWeightKg", d.double("totalWeightKg"))
            put("purchaseRate", d.double("purchaseRate"))
            put("totalAmount", d.double("totalAmount"))
            put("amountPaid", d.double("amountPaid"))
            put("pendingAmount", d.double("pendingAmount"))
            put("paymentMode", d.string("paymentMode", "CASH"))
            put("purchaseDate", d.long("purchaseDate"))
            put("notes", d.string("notes"))
            put("createdAt", d.long("createdAt"))
        }

        upsert("purchases", "purchaseNumber", number, values)
    }

    private fun importSale(
        doc: DocumentSnapshot,
        d: Map<String, Any>
    ) {
        val number = d.string("saleNumber", doc.id)
        if (number.isBlank() || hasPending("SALE", number)) return

        if (d.boolean("isDeleted")) {
            db.delete(
                "sales",
                "saleNumber = ?",
                arrayOf<Any?>(number)
            )
            return
        }

        val productId = idFor(
            "products",
            "productCode",
            d.string("productCode")
        ) ?: return

        val customerId = idFor(
            "parties",
            "partyCode",
            d.string("customerCode")
        ) ?: return

        val values = ContentValues().apply {
            put("saleNumber", number)
            put("customerId", customerId)
            put("customerName", d.string("customerName"))
            put("productId", productId)
            put("productName", d.string("productName"))
            put("quantity", d.double("quantity"))
            put("quantityUnit", d.string("quantityUnit", "Bags"))
            put("weightPerUnitKg", d.double("weightPerUnitKg"))
            put("totalWeightKg", d.double("totalWeightKg"))
            put("rateUnit", d.string("rateUnit", "QUINTAL"))
            put("saleRate", d.double("saleRate"))
            put("totalAmount", d.double("totalAmount"))
            put("amountReceived", d.double("amountReceived"))
            put("pendingAmount", d.double("pendingAmount"))
            put("paymentMode", d.string("paymentMode", "CASH"))
            put("saleDate", d.long("saleDate"))
            put("notes", d.string("notes"))
            put("createdAt", d.long("createdAt"))
        }

        upsert("sales", "saleNumber", number, values)
    }

    private fun importStock(
        doc: DocumentSnapshot,
        d: Map<String, Any>
    ) {
        val code = d.string("productCode", doc.id)

        val productId = idFor(
            "products",
            "productCode",
            code
        ) ?: return

        if (
            hasPending("STOCK", code) ||
            hasPendingTransactionForProduct(productId)
        ) return

        if (d.boolean("isDeleted")) {
            db.delete(
                "product_stock",
                "productId = ?",
                arrayOf<Any?>(productId)
            )
            return
        }

        val values = ContentValues().apply {
            put("productId", productId)
            put("availableQuantity", d.double("availableQuantity"))
            put("availableWeightKg", d.double("availableWeightKg"))
            put("updatedAt", d.long("updatedAt"))
        }

        upsert("product_stock", "productId", productId, values)
    }

    private fun importMovement(
        doc: DocumentSnapshot,
        d: Map<String, Any>
    ) {
        val type = d.string("referenceType")
        val number = d.string("referenceNumber")
        val syncId = "$type-$number"

        if (hasPending("STOCK_MOVEMENT", syncId)) return

        val productId = idFor(
            "products",
            "productCode",
            d.string("productCode")
        ) ?: return

        if (d.boolean("isDeleted")) {
            db.delete(
                "stock_movements",
                """
                productId = ? AND referenceType = ?
                AND referenceNumber = ?
                """.trimIndent(),
                arrayOf<Any?>(productId, type, number)
            )
            return
        }

        val referenceId = resolveReferenceId(
            type,
            number,
            productId
        )

        val values = ContentValues().apply {
            put("productId", productId)
            put("referenceType", type)
            put("referenceId", referenceId)
            put("referenceNumber", number)
            put("quantityDelta", d.double("quantityDelta"))
            put("weightDeltaKg", d.double("weightDeltaKg"))
            put("notes", d.string("notes"))
            put("createdAt", d.long("createdAt"))
        }

        val existing = findLong(
            """
            SELECT id FROM stock_movements
            WHERE productId = ?
            AND referenceType = ?
            AND referenceNumber = ?
            LIMIT 1
            """.trimIndent(),
            arrayOf<Any?>(productId, type, number)
        )

        if (existing == null) {
            db.insert("stock_movements", 0, values)
        } else {
            db.update(
                "stock_movements",
                0,
                values,
                "id = ?",
                arrayOf<Any?>(existing)
            )
        }
    }

    private fun importLedger(
        doc: DocumentSnapshot,
        d: Map<String, Any>
    ) {
        val partyId = idFor(
            "parties",
            "partyCode",
            d.string("partyCode")
        ) ?: return

        val type = d.string("transactionType")
        val reference = d.string("referenceNumber")
        val createdAt = d.long("createdAt")

        val syncId = listOf(
            type,
            reference.ifBlank { "NO-REFERENCE" },
            createdAt.toString()
        ).joinToString("-")

        if (hasPending("LEDGER", syncId)) return

        if (d.boolean("isDeleted")) {
            db.delete(
                "customer_ledger_entries",
                """
                customerId = ?
                AND transactionType = ?
                AND referenceNumber = ?
                AND createdAt = ?
                """.trimIndent(),
                arrayOf<Any?>(
                    partyId,
                    type,
                    reference,
                    createdAt
                )
            )
            return
        }

        val referenceId = resolveReferenceId(
            type,
            reference,
            partyId
        )

        val values = ContentValues().apply {
            put("customerId", partyId)
            put("customerName", d.string("customerName"))
            put("transactionType", type)
            put("referenceId", referenceId)
            put("referenceNumber", reference)
            put("debitAmount", d.double("debitAmount"))
            put("creditAmount", d.double("creditAmount"))
            put("paymentMode", d.string("paymentMode"))
            put("notes", d.string("notes"))
            put("transactionDate", d.long("transactionDate"))
            put("createdAt", createdAt)
        }

        val existing = findLong(
            """
            SELECT id FROM customer_ledger_entries
            WHERE customerId = ?
            AND transactionType = ?
            AND referenceNumber = ?
            AND createdAt = ?
            LIMIT 1
            """.trimIndent(),
            arrayOf<Any?>(
                partyId,
                type,
                reference,
                createdAt
            )
        )

        if (existing == null) {
            db.insert("customer_ledger_entries", 0, values)
        } else {
            db.update(
                "customer_ledger_entries",
                0,
                values,
                "id = ?",
                arrayOf<Any?>(existing)
            )
        }
    }

    private fun importCashFlow(
        doc: DocumentSnapshot,
        d: Map<String, Any>
    ) {
        val createdAt = d.long("createdAt")
        val type = d.string("transactionType")
        val category = d.string("category")
        val amount = d.double("amount")
        val reference = d.string("referenceNumber")

        val syncId = listOf(
            "CASH",
            createdAt.toString(),
            type,
            category,
            amount.toString(),
            reference
        ).joinToString("-")

        if (hasPending("CASH_FLOW", syncId)) return

        val partyCode = d.string("partyCode")

        val partyId = if (partyCode.isBlank()) {
            0L
        } else {
            idFor("parties", "partyCode", partyCode) ?: return
        }

        val referenceType = d.string("referenceType")

        val referenceId = when {
            referenceType.contains("PURCHASE", ignoreCase = true) ->
                idFor("purchases", "purchaseNumber", reference) ?: 0L

            referenceType.contains("SALE", ignoreCase = true) ->
                idFor("sales", "saleNumber", reference) ?: 0L

            else -> 0L
        }

        if (d.boolean("isDeleted")) {
            db.delete(
                "cash_flow_entries",
                """
                createdAt = ?
                AND transactionType = ?
                AND category = ?
                AND amount = ?
                AND referenceNumber = ?
                """.trimIndent(),
                arrayOf<Any?>(
                    createdAt,
                    type,
                    category,
                    amount,
                    reference
                )
            )
            return
        }

        val values = ContentValues().apply {
            put("transactionType", type)
            put("category", category)
            put("amount", amount)
            put("paymentMode", d.string("paymentMode"))
            put("fromAccount", d.string("fromAccount"))
            put("toAccount", d.string("toAccount"))
            put("partyId", partyId)
            put("partyName", d.string("partyName"))
            put("referenceType", referenceType)
            put("referenceId", referenceId)
            put("referenceNumber", reference)
            put("notes", d.string("notes"))
            put("transactionDate", d.long("transactionDate"))
            put("createdAt", createdAt)
        }

        val existing = findLong(
            """
            SELECT id FROM cash_flow_entries
            WHERE createdAt = ?
            AND transactionType = ?
            AND category = ?
            AND amount = ?
            AND referenceNumber = ?
            LIMIT 1
            """.trimIndent(),
            arrayOf<Any?>(
                createdAt,
                type,
                category,
                amount,
                reference
            )
        )

        if (existing == null) {
            db.insert("cash_flow_entries", 0, values)
        } else {
            db.update(
                "cash_flow_entries",
                0,
                values,
                "id = ?",
                arrayOf<Any?>(existing)
            )
        }
    }

    private fun resolveReferenceId(
        type: String,
        number: String,
        fallback: Long
    ): Long {
        val referenceNumber = number
            .substringBefore("-EDIT-")
            .substringBefore("-REV-")
            .substringBefore("-NEW-")

        return when {
            type.startsWith("PURCHASE") ->
                idFor("purchases", "purchaseNumber", referenceNumber) ?: 0L

            type.startsWith("SALE") ->
                idFor("sales", "saleNumber", referenceNumber) ?: 0L

            type == "OPENING" -> fallback

            else -> 0L
        }
    }

    private fun hasPending(
        type: String,
        id: String
    ): Boolean {
        return count(
            "sync_outbox",
            "entityType",
            type,
            "entityId",
            id
        ) > 0
    }

    private fun hasPendingTransactionForProduct(
        productId: Long
    ): Boolean {
        return countJoinPending(
            "purchases",
            "PURCHASE",
            productId
        ) || countJoinPending(
            "sales",
            "SALE",
            productId
        )
    }

    private fun countJoinPending(
        table: String,
        type: String,
        productId: Long
    ): Boolean {
        val numberColumn = if (table == "purchases") {
            "t.purchaseNumber"
        } else {
            "t.saleNumber"
        }

        val sql = """
            SELECT COUNT(*) FROM $table t
            INNER JOIN sync_outbox o
            ON o.entityId = $numberColumn
            WHERE o.entityType = ? AND t.productId = ?
        """.trimIndent()

        return rawCount(
            sql,
            arrayOf<Any?>(type, productId)
        ) > 0
    }

    private fun upsert(
        table: String,
        key: String,
        value: String,
        values: ContentValues
    ) {
        val updated = db.update(
            table,
            0,
            values,
            "$key = ?",
            arrayOf<Any?>(value)
        )

        if (updated == 0) {
            db.insert(table, 0, values)
        }
    }

    private fun upsert(
        table: String,
        key: String,
        value: Long,
        values: ContentValues
    ) {
        val updated = db.update(
            table,
            0,
            values,
            "$key = ?",
            arrayOf<Any?>(value)
        )

        if (updated == 0) {
            db.insert(table, 0, values)
        }
    }

    private fun idFor(
        table: String,
        key: String,
        value: String
    ): Long? {
        return findLong(
            "SELECT id FROM $table WHERE $key = ? LIMIT 1",
            arrayOf<Any?>(value)
        )
    }

    private fun count(
        table: String,
        key: String,
        value: String
    ): Int {
        return rawCount(
            "SELECT COUNT(*) FROM $table WHERE $key = ?",
            arrayOf<Any?>(value)
        )
    }

    private fun count(
        table: String,
        key: String,
        value: Long
    ): Int {
        return rawCount(
            "SELECT COUNT(*) FROM $table WHERE $key = ?",
            arrayOf<Any?>(value)
        )
    }

    private fun count(
        table: String,
        key1: String,
        value1: String,
        key2: String,
        value2: String
    ): Int {
        return rawCount(
            "SELECT COUNT(*) FROM $table WHERE $key1 = ? AND $key2 = ?",
            arrayOf<Any?>(value1, value2)
        )
    }

    private fun rawCount(
        sql: String,
        args: Array<out Any?>
    ): Int {
        return db.query(sql, args).use {
            if (it.moveToFirst()) it.getInt(0) else 0
        }
    }

    private fun findLong(
        sql: String,
        args: Array<out Any?>
    ): Long? {
        return db.query(sql, args).use {
            if (it.moveToFirst()) it.getLong(0) else null
        }
    }

    private fun Map<String, Any>.string(
        key: String,
        default: String = ""
    ): String {
        return this[key] as? String ?: default
    }

    private fun Map<String, Any>.double(
        key: String,
        default: Double = 0.0
    ): Double {
        return (this[key] as? Number)?.toDouble() ?: default
    }

    private fun Map<String, Any>.long(
        key: String,
        default: Long = 0L
    ): Long {
        return (this[key] as? Number)?.toLong() ?: default
    }

    private fun Map<String, Any>.boolean(
        key: String,
        default: Boolean = false
    ): Boolean {
        return this[key] as? Boolean ?: default
    }
}
