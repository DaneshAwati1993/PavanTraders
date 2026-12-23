
package com.example.pavantraders.data.repository

import com.example.pavantraders.data.database.Sale
import com.example.pavantraders.data.database.SaleDao
import kotlinx.coroutines.flow.Flow

class SaleRepository(
    private val saleDao: SaleDao
) {

    fun getAllSales(): Flow<List<Sale>> =
        saleDao.getAllSales()

    fun getSalesByCustomer(customerId: Long): Flow<List<Sale>> =
        saleDao.getSalesByCustomer(customerId)

    fun getSalesByProduct(productId: Long): Flow<List<Sale>> =
        saleDao.getSalesByProduct(productId)

    fun searchSales(search: String): Flow<List<Sale>> =
        saleDao.searchSales(search)

    fun getTotalSalesAmount(): Flow<Double> =
        saleDao.getTotalSalesAmount()

    fun getTotalSalesReceived(): Flow<Double> =
        saleDao.getTotalSalesReceived()

    fun getTotalSalesPending(): Flow<Double> =
        saleDao.getTotalSalesPending()

    suspend fun getSale(id: Long): Sale? =
        saleDao.getSaleById(id)

    suspend fun getSoldQuantity(productId: Long): Double =
        saleDao.getSoldQuantity(productId)

    suspend fun getSoldWeight(productId: Long): Double =
        saleDao.getSoldWeight(productId)

    // Calculate sale amount according to selected rate unit.
    fun calculateTotalAmount(
        quantity: Double,
        totalWeightKg: Double,
        rateUnit: String,
        saleRate: Double
    ): Double {

        val billableUnits = when (rateUnit) {
            "KG" -> totalWeightKg
            "QUINTAL" -> totalWeightKg / 100.0
            "BAG" -> quantity
            "PIECE" -> quantity
            "TON" -> totalWeightKg / 1000.0
            else -> throw IllegalArgumentException(
                "Invalid rate unit"
            )
        }

        return billableUnits * saleRate
    }

    // CREATE SALE
    // Sale and stock deduction happen in one transaction.
    suspend fun addSale(sale: Sale): Long {

        val preparedSale = prepareSale(sale)

        return saleDao.insertSaleWithStock(preparedSale)
    }

    // EDIT SALE
    // Original stock is restored and revised stock deducted
    // inside one database transaction.
    suspend fun updateSale(sale: Sale) {

        require(sale.id > 0) {
            "Invalid sale record."
        }

        val preparedSale = prepareSale(sale)

        saleDao.updateSaleWithStock(preparedSale)
    }

    // VALIDATE AND PREPARE SALE
    private fun prepareSale(sale: Sale): Sale {

        require(sale.customerId > 0) {
            "Please select a customer."
        }

        require(sale.productId > 0) {
            "Please select a product."
        }

        require(sale.quantity > 0) {
            "Quantity must be greater than zero."
        }

        require(sale.weightPerUnitKg >= 0) {
            "Weight cannot be negative."
        }

        require(sale.totalWeightKg > 0) {
            "Total weight must be greater than zero."
        }

        require(sale.saleRate >= 0) {
            "Sale rate cannot be negative."
        }

        require(
            sale.rateUnit in listOf(
                "KG",
                "QUINTAL",
                "BAG",
                "PIECE",
                "TON"
            )
        ) {
            "Invalid rate unit."
        }

        require(
            sale.paymentMode in listOf(
                "CASH",
                "CREDIT",
                "UPI"
            )
        ) {
            "Invalid payment mode."
        }

        val total = calculateTotalAmount(
            quantity = sale.quantity,
            totalWeightKg = sale.totalWeightKg,
            rateUnit = sale.rateUnit,
            saleRate = sale.saleRate
        )

        require(sale.amountReceived >= 0) {
            "Amount received cannot be negative."
        }

        require(sale.amountReceived <= total) {
            "Amount received cannot exceed the sale amount."
        }

        return sale.copy(
            totalAmount = total,
            pendingAmount = total - sale.amountReceived
        )
    }
}
