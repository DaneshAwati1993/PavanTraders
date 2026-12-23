
package com.example.pavantraders.data.repository

import com.example.pavantraders.data.database.Product
import com.example.pavantraders.data.database.ProductDao
import kotlinx.coroutines.flow.Flow

class ProductRepository(
    private val productDao: ProductDao
) {

    fun getAllProducts(): Flow<List<Product>> =
        productDao.getAllProducts()

    fun getActiveProducts(): Flow<List<Product>> =
        productDao.getActiveProducts()

    fun searchProducts(query: String): Flow<List<Product>> =
        productDao.searchProducts(query)

    suspend fun addProduct(product: Product): Long {

        require(product.productName.isNotBlank()) {
            "Product name is required"
        }

        require(product.productCode.isNotBlank()) {
            "Product code is required"
        }

        require(
            productDao.productCodeExists(product.productCode) == 0
        ) {
            "This product code already exists. Please enter another code."
        }

        require(
            product.defaultUnitWeightKg >= 0 &&
                    product.openingQuantity >= 0 &&
                    product.openingWeightKg >= 0
        ) {
            "Stock values cannot be negative"
        }

        // Product + opening stock + stock history
        // are saved in one database transaction.
        return productDao.insertProductWithOpeningStock(product)
    }

    suspend fun updateProduct(product: Product) {

        require(product.productName.isNotBlank()) {
            "Product name is required"
        }

        require(product.productCode.isNotBlank()) {
            "Product code is required"
        }

        require(
            product.defaultUnitWeightKg >= 0 &&
                    product.openingQuantity >= 0 &&
                    product.openingWeightKg >= 0
        ) {
            "Stock values cannot be negative"
        }

        require(
            productDao.productCodeExists(
                product.productCode
            ) == 0 || productDao.getProductById(product.id)?.productCode == product.productCode
        ) {
            "This product code already exists. Please enter another code."
        }

        // Do not reset stock when editing product details.
        productDao.updateProduct(product)
    }

    suspend fun deactivateProduct(id: Long) {
        productDao.setProductActive(id, false)
    }

    suspend fun activateProduct(id: Long) {
        productDao.setProductActive(id, true)
    }

    suspend fun setProductStatus(id: Long, active: Boolean) {
        productDao.setProductActive(id, active)
    }

    suspend fun getProduct(id: Long): Product? =
        productDao.getProductById(id)
}
