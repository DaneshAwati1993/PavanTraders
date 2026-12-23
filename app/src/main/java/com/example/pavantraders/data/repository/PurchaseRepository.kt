
package com.example.pavantraders.data.repository

import com.example.pavantraders.data.database.Purchase
import com.example.pavantraders.data.database.PurchaseDao
import kotlinx.coroutines.flow.Flow

class PurchaseRepository(
    private val purchaseDao: PurchaseDao
) {

    fun getAllPurchases(): Flow<List<Purchase>> =
        purchaseDao.getAllPurchases()

    fun getPurchasesBySupplier(
        supplierId: Long
    ): Flow<List<Purchase>> =
        purchaseDao.getPurchasesBySupplier(supplierId)

    fun getPurchasesByProduct(
        productId: Long
    ): Flow<List<Purchase>> =
        purchaseDao.getPurchasesByProduct(productId)

    fun searchPurchases(
        search: String
    ): Flow<List<Purchase>> =
        purchaseDao.searchPurchases(search)

    fun getTotalPurchaseAmount(): Flow<Double> =
        purchaseDao.getTotalPurchaseAmount()

    fun getTotalPurchasePaid(): Flow<Double> =
        purchaseDao.getTotalPurchasePaid()

    fun getTotalPurchasePending(): Flow<Double> =
        purchaseDao.getTotalPurchasePending()

    suspend fun getPurchase(id: Long): Purchase? =
        purchaseDao.getPurchaseById(id)

    suspend fun addPurchase(purchase: Purchase): Long {

        validatePurchase(purchase)

        val preparedPurchase = purchase.copy(
            pendingAmount =
                purchase.totalAmount - purchase.amountPaid
        )

        return purchaseDao.insertPurchaseWithStock(
            preparedPurchase
        )
    }

    suspend fun updatePurchase(purchase: Purchase) {

        require(purchase.id > 0) {
            "Invalid purchase record."
        }

        validatePurchase(purchase)

        val preparedPurchase = purchase.copy(
            pendingAmount =
                purchase.totalAmount - purchase.amountPaid
        )

        purchaseDao.updatePurchaseWithStock(
            preparedPurchase
        )
    }

    suspend fun deletePurchase(purchaseId: Long): Boolean {

        require(purchaseId > 0) {
            "Invalid purchase record."
        }

        return purchaseDao.deletePurchaseWithStock(
            purchaseId
        )
    }

    private fun validatePurchase(purchase: Purchase) {

        require(purchase.supplierId > 0) {
            "Please select a supplier."
        }

        require(purchase.productId > 0) {
            "Please select a product."
        }

        require(purchase.quantity > 0) {
            "Quantity must be greater than zero."
        }

        require(purchase.weightPerUnitKg >= 0) {
            "Weight cannot be negative."
        }

        require(purchase.totalWeightKg >= 0) {
            "Total weight cannot be negative."
        }

        require(purchase.purchaseRate >= 0) {
            "Purchase rate cannot be negative."
        }

        require(purchase.totalAmount >= 0) {
            "Purchase amount cannot be negative."
        }

        require(purchase.amountPaid >= 0) {
            "Amount paid cannot be negative."
        }

        require(purchase.amountPaid <= purchase.totalAmount) {
            "Amount paid cannot exceed total purchase amount."
        }

        require(
            purchase.paymentMode in listOf(
                "CASH",
                "CREDIT",
                "UPI"
            )
        ) {
            "Invalid payment mode."
        }
    }
}
