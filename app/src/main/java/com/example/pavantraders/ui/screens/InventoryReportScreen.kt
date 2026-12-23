
package com.example.pavantraders.ui.screens

import android.content.Context
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.pavantraders.data.database.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private data class InventoryRow(
    val code: String,
    val name: String,
    val category: String,
    val quantity: Double,
    val quantityUnit: String,
    val weight: Double,
    val quantityEnabled: Boolean,
    val weightEnabled: Boolean,
    val purchasedQuantity: Double,
    val purchasedWeight: Double,
    val soldQuantity: Double,
    val soldWeight: Double,
    val purchaseAmount: Double,
    val minimumStockQuantity: Double,
    val minimumStockWeightKg: Double,
    val active: Boolean
) {
    val isZeroStock: Boolean
        get() {
            val hasTrackedDimension = quantityEnabled || weightEnabled

            return hasTrackedDimension &&
                    (!quantityEnabled || quantity <= 0.000001) &&
                    (!weightEnabled || weight <= 0.000001)
        }

    val isLowStock: Boolean
        get() {
            val quantityLow =
                quantityEnabled &&
                        minimumStockQuantity > 0.0 &&
                        quantity < minimumStockQuantity

            val weightLow =
                weightEnabled &&
                        minimumStockWeightKg > 0.0 &&
                        weight < minimumStockWeightKg

            return quantityLow || weightLow
        }

    val status: String
        get() = when {
            isZeroStock -> "ZERO STOCK"
            isLowStock -> "LOW STOCK"
            else -> "NORMAL"
        }

    val quantityShortage: Double
        get() = if (
            quantityEnabled &&
            minimumStockQuantity > 0.0
        ) {
            maxOf(0.0, minimumStockQuantity - quantity)
        } else {
            0.0
        }

    val weightShortage: Double
        get() = if (
            weightEnabled &&
            minimumStockWeightKg > 0.0
        ) {
            maxOf(0.0, minimumStockWeightKg - weight)
        } else {
            0.0
        }

    // Weighted average purchase cost.
    // Weight-tracked products use cost per KG.
    // Quantity-only products use cost per unit.
    val averagePurchaseRate: Double?
        get() {
            return if (weightEnabled) {
                if (purchasedWeight > 0.000001) {
                    purchaseAmount / purchasedWeight
                } else {
                    null
                }
            } else if (quantityEnabled) {
                if (purchasedQuantity > 0.000001) {
                    purchaseAmount / purchasedQuantity
                } else {
                    null
                }
            } else {
                null
            }
        }

    // Opening stock is included in available stock.
    // It is estimated using the average recorded purchase cost.
    val stockValue: Double?
        get() {
            val rate = averagePurchaseRate ?: return null

            return if (weightEnabled) {
                weight * rate
            } else if (quantityEnabled) {
                quantity * rate
            } else {
                null
            }
        }

    val valuationUnit: String
        get() = if (weightEnabled) "KG" else quantityUnit

    val averageRateLabel: String
        get() {
            val rate = averagePurchaseRate ?: return "Not Available"
            return "₹%.2f / %s".format(rate, valuationUnit)
        }
}

@Composable
fun InventoryReportScreen(
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val database = remember {
        AppDatabase.getDatabase(context)
    }

    val products by database.productDao()
        .getAllProducts()
        .collectAsState(initial = emptyList())

    val stocks by database.stockDao()
        .getAllStock()
        .collectAsState(initial = emptyList())

    val purchases by database.purchaseDao()
        .getAllPurchases()
        .collectAsState(initial = emptyList())

    val sales by database.saleDao()
        .getAllSales()
        .collectAsState(initial = emptyList())

    var selectedFilter by remember {
        mutableStateOf("ALL")
    }

    var pendingPdf by remember {
        mutableStateOf<List<InventoryRow>>(emptyList())
    }

    var pdfMessage by remember {
        mutableStateOf("")
    }

    val inventoryRows = products.map { product ->

        val stock = stocks.firstOrNull {
            it.productId == product.id
        }

        val productPurchases = purchases.filter {
            it.productId == product.id
        }

        val productSales = sales.filter {
            it.productId == product.id
        }

        InventoryRow(
            code = product.productCode,
            name = product.productName,
            category = product.category,

            quantity = stock?.availableQuantity ?: 0.0,
            quantityUnit = product.quantityUnit,

            weight = stock?.availableWeightKg ?: 0.0,

            quantityEnabled = product.quantityEnabled,
            weightEnabled = product.weightEnabled,

            purchasedQuantity = productPurchases.sumOf {
                it.quantity
            },

            purchasedWeight = productPurchases.sumOf {
                it.totalWeightKg
            },

            soldQuantity = productSales.sumOf {
                it.quantity
            },

            soldWeight = productSales.sumOf {
                it.totalWeightKg
            },

            purchaseAmount = productPurchases.sumOf {
                it.totalAmount
            },

            minimumStockQuantity = product.minimumStockQuantity,
            minimumStockWeightKg = product.minimumStockWeightKg,

            active = product.isActive
        )
    }

    val zeroStockCount = inventoryRows.count {
        it.isZeroStock
    }

    val lowStockCount = inventoryRows.count {
        it.isLowStock && !it.isZeroStock
    }

    val valuedProducts = inventoryRows.filter {
        it.stockValue != null
    }

    val unvaluedProductsCount = inventoryRows.count {
        it.stockValue == null
    }

    val totalStockValue = valuedProducts.sumOf {
        it.stockValue ?: 0.0
    }

    val displayedRows = when (selectedFilter) {
        "LOW_STOCK" -> inventoryRows.filter {
            it.isLowStock && !it.isZeroStock
        }

        "ZERO_STOCK" -> inventoryRows.filter {
            it.isZeroStock
        }

        else -> inventoryRows
    }

    val pdfLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/pdf")
    ) { uri: Uri? ->

        if (uri != null) {
            val rows = pendingPdf

            scope.launch {
                try {
                    withContext(Dispatchers.IO) {
                        createInventoryPdf(
                            context,
                            uri,
                            rows
                        )
                    }

                    pdfMessage = "Inventory PDF saved successfully."

                } catch (e: Exception) {
                    pdfMessage = "PDF export failed: ${e.message}"
                }
            }
        }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(16.dp)
    ) {

        Text(
            "Inventory & Stock Report",
            fontSize = 22.sp,
            fontWeight = FontWeight.Bold
        )

        Spacer(modifier = Modifier.height(16.dp))

        Text(
            "Inventory Summary",
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold
        )

        Spacer(modifier = Modifier.height(8.dp))

        InventorySummaryCard(
            "Total Products",
            inventoryRows.size.toString()
        )

        InventorySummaryCard(
            "Active Products",
            inventoryRows.count { it.active }.toString()
        )

        InventorySummaryCard(
            "Low Stock Products",
            lowStockCount.toString()
        )

        InventorySummaryCard(
            "Zero Stock Products",
            zeroStockCount.toString()
        )

        InventorySummaryCard(
            "Total Available Weight",
            "%.2f KG".format(
                inventoryRows.sumOf { it.weight }
            )
        )

        InventorySummaryCard(
            "Total Estimated Stock Value",
            "₹%,.2f".format(totalStockValue)
        )

        InventorySummaryCard(
            "Products Without Valuation",
            unvaluedProductsCount.toString()
        )

        Text(
            "Valuation is based on weighted average recorded purchase cost. " +
                    "Opening stock is estimated using the same average rate.",
            fontSize = 12.sp,
            color = Color.Gray,
            modifier = Modifier.padding(vertical = 6.dp)
        )

        Spacer(modifier = Modifier.height(16.dp))

        HorizontalDivider()

        Spacer(modifier = Modifier.height(12.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                "Product Stock Details",
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold
            )

            Text(
                "${displayedRows.size} products",
                color = Color.Gray
            )
        }

        Spacer(modifier = Modifier.height(8.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            FilterChip(
                selected = selectedFilter == "ALL",
                onClick = {
                    selectedFilter = "ALL"
                },
                label = {
                    Text("All")
                }
            )

            FilterChip(
                selected = selectedFilter == "LOW_STOCK",
                onClick = {
                    selectedFilter = "LOW_STOCK"
                },
                label = {
                    Text("Low Stock")
                }
            )

            FilterChip(
                selected = selectedFilter == "ZERO_STOCK",
                onClick = {
                    selectedFilter = "ZERO_STOCK"
                },
                label = {
                    Text("Zero Stock")
                }
            )
        }

        Spacer(modifier = Modifier.height(10.dp))

        if (displayedRows.isEmpty()) {
            Text(
                when (selectedFilter) {
                    "LOW_STOCK" -> "No low stock products found."
                    "ZERO_STOCK" -> "No zero stock products found."
                    else -> "No products found."
                },
                color = Color.Gray
            )
        }

        displayedRows.forEach { row ->
            InventoryProductCard(row)
        }

        Spacer(modifier = Modifier.height(16.dp))

        Button(
            onClick = {
                pendingPdf = displayedRows

                val fileName =
                    "PAVAN_TRADERS_INVENTORY_" +
                            SimpleDateFormat(
                                "yyyyMMdd_HHmm",
                                Locale.getDefault()
                            ).format(Date()) +
                            ".pdf"

                pdfLauncher.launch(fileName)
            },
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("EXPORT INVENTORY TO PDF")
        }

        if (pdfMessage.isNotBlank()) {
            Spacer(modifier = Modifier.height(8.dp))

            Text(
                pdfMessage,
                color = Color(0xFF2E7D32)
            )
        }

        Spacer(modifier = Modifier.height(20.dp))
    }
}

@Composable
private fun InventorySummaryCard(
    title: String,
    value: String
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        colors = CardDefaults.cardColors(
            containerColor = Color(0xFFE3F2FD)
        )
    ) {
        Column(
            modifier = Modifier.padding(14.dp)
        ) {
            Text(
                title,
                fontSize = 13.sp,
                color = Color.Gray
            )

            Text(
                value,
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
private fun InventoryProductCard(
    row: InventoryRow
) {
    val statusColor = when (row.status) {
        "ZERO STOCK" -> Color.Red
        "LOW STOCK" -> Color(0xFFE65100)
        else -> Color(0xFF2E7D32)
    }

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 5.dp),
        elevation = CardDefaults.cardElevation(2.dp)
    ) {
        Column(
            modifier = Modifier.padding(12.dp)
        ) {

            Text(
                row.name,
                fontSize = 17.sp,
                fontWeight = FontWeight.Bold
            )

            Text(
                "${row.code} • ${row.category}",
                fontSize = 12.sp,
                color = Color.Gray
            )

            Text(
                if (row.active) "Active Product" else "Inactive Product",
                fontSize = 12.sp,
                color = if (row.active) Color(0xFF2E7D32)
                else Color.Gray
            )

            HorizontalDivider(
                modifier = Modifier.padding(vertical = 8.dp)
            )

            Text(
                "CURRENT STOCK",
                fontWeight = FontWeight.Bold,
                fontSize = 13.sp
            )

            if (row.quantityEnabled) {
                InventoryDetailRow(
                    "Available Quantity",
                    "%.2f %s".format(
                        row.quantity,
                        row.quantityUnit
                    )
                )

                InventoryDetailRow(
                    "Minimum Quantity",
                    if (row.minimumStockQuantity > 0.0) {
                        "%.2f %s".format(
                            row.minimumStockQuantity,
                            row.quantityUnit
                        )
                    } else {
                        "Not Set"
                    }
                )

                if (row.quantityShortage > 0.0) {
                    InventoryDetailRow(
                        "Quantity Shortage",
                        "%.2f %s".format(
                            row.quantityShortage,
                            row.quantityUnit
                        )
                    )
                }
            }

            if (row.weightEnabled) {
                InventoryDetailRow(
                    "Available Weight",
                    "%.2f KG".format(row.weight)
                )

                InventoryDetailRow(
                    "Minimum Weight",
                    if (row.minimumStockWeightKg > 0.0) {
                        "%.2f KG".format(row.minimumStockWeightKg)
                    } else {
                        "Not Set"
                    }
                )

                if (row.weightShortage > 0.0) {
                    InventoryDetailRow(
                        "Weight Shortage",
                        "%.2f KG".format(row.weightShortage)
                    )
                }
            }

            Text(
                row.status,
                color = statusColor,
                fontWeight = FontWeight.Bold,
                fontSize = 13.sp
            )

            HorizontalDivider(
                modifier = Modifier.padding(vertical = 8.dp)
            )

            Text(
                "STOCK VALUATION",
                fontWeight = FontWeight.Bold,
                fontSize = 13.sp
            )

            InventoryDetailRow(
                "Average Purchase Rate",
                row.averageRateLabel
            )

            InventoryDetailRow(
                "Current Stock Value",
                row.stockValue?.let {
                    "₹%,.2f".format(it)
                } ?: "Not Available"
            )

            HorizontalDivider(
                modifier = Modifier.padding(vertical = 8.dp)
            )

            Text(
                "PURCHASE & SALES SUMMARY",
                fontWeight = FontWeight.Bold,
                fontSize = 13.sp
            )

            InventoryDetailRow(
                "Purchased Quantity",
                "%.2f %s".format(
                    row.purchasedQuantity,
                    row.quantityUnit
                )
            )

            InventoryDetailRow(
                "Purchased Weight",
                "%.2f KG".format(row.purchasedWeight)
            )

            InventoryDetailRow(
                "Total Purchase Amount",
                "₹%,.2f".format(row.purchaseAmount)
            )

            InventoryDetailRow(
                "Sold Quantity",
                "%.2f %s".format(
                    row.soldQuantity,
                    row.quantityUnit
                )
            )

            InventoryDetailRow(
                "Sold Weight",
                "%.2f KG".format(row.soldWeight)
            )
        }
    }
}

@Composable
private fun InventoryDetailRow(
    title: String,
    value: String
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            title,
            fontSize = 13.sp,
            color = Color.DarkGray
        )

        Text(
            value,
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium
        )
    }
}

private fun createInventoryPdf(
    context: Context,
    uri: Uri,
    rows: List<InventoryRow>
) {
    val document = PdfDocument()

    try {
        val titlePaint = Paint().apply {
            color = android.graphics.Color.BLACK
            textSize = 19f
            isFakeBoldText = true
            isAntiAlias = true
        }

        val headingPaint = Paint().apply {
            color = android.graphics.Color.BLACK
            textSize = 11f
            isFakeBoldText = true
            isAntiAlias = true
        }

        val normalPaint = Paint().apply {
            color = android.graphics.Color.DKGRAY
            textSize = 9f
            isAntiAlias = true
        }

        val linePaint = Paint().apply {
            color = android.graphics.Color.LTGRAY
            strokeWidth = 1f
        }

        // Six products per page to prevent PDF text overflow.
        val chunks = rows.chunked(6)
        val pageCount = maxOf(1, chunks.size)

        for (pageNumber in 0 until pageCount) {

            val pageInfo = PdfDocument.PageInfo.Builder(
                595,
                842,
                pageNumber + 1
            ).create()

            val page = document.startPage(pageInfo)
            val canvas = page.canvas

            canvas.drawText(
                "PAVAN TRADER'S",
                35f,
                40f,
                titlePaint
            )

            canvas.drawText(
                "INVENTORY & STOCK VALUATION REPORT",
                35f,
                65f,
                headingPaint
            )

            canvas.drawText(
                "Generated: ${
                    SimpleDateFormat(
                        "dd MMM yyyy, hh:mm a",
                        Locale.getDefault()
                    ).format(Date())
                }",
                35f,
                85f,
                normalPaint
            )

            canvas.drawLine(
                35f,
                98f,
                560f,
                98f,
                linePaint
            )

            var y = 125f

            val pageRows = chunks.getOrNull(pageNumber) ?: emptyList()

            pageRows.forEach { row ->

                canvas.drawText(
                    "${row.name.take(35)} (${row.code})",
                    35f,
                    y,
                    headingPaint
                )

                y += 17f

                val quantityText = if (row.quantityEnabled) {
                    "Qty: %.2f / Min: %.2f / Short: %.2f %s".format(
                        row.quantity,
                        row.minimumStockQuantity,
                        row.quantityShortage,
                        row.quantityUnit
                    )
                } else {
                    "Quantity: Not tracked"
                }

                canvas.drawText(
                    quantityText.take(90),
                    35f,
                    y,
                    normalPaint
                )

                y += 14f

                val weightText = if (row.weightEnabled) {
                    "Weight: %.2f / Min: %.2f / Short: %.2f KG".format(
                        row.weight,
                        row.minimumStockWeightKg,
                        row.weightShortage
                    )
                } else {
                    "Weight: Not tracked"
                }

                canvas.drawText(
                    weightText.take(90),
                    35f,
                    y,
                    normalPaint
                )

                y += 14f

                canvas.drawText(
                    "Purchased: %.2f %s | Sold: %.2f %s".format(
                        row.purchasedQuantity,
                        row.quantityUnit,
                        row.soldQuantity,
                        row.quantityUnit
                    ).take(90),
                    35f,
                    y,
                    normalPaint
                )

                y += 14f

                canvas.drawText(
                    "Purchased Weight: %.2f KG | Sold Weight: %.2f KG".format(
                        row.purchasedWeight,
                        row.soldWeight
                    ),
                    35f,
                    y,
                    normalPaint
                )

                y += 14f

                canvas.drawText(
                    "Purchase Amount: ₹%.2f".format(row.purchaseAmount),
                    35f,
                    y,
                    normalPaint
                )

                y += 14f

                canvas.drawText(
                    "Average Rate: ${row.averageRateLabel}",
                    35f,
                    y,
                    normalPaint
                )

                y += 14f

                canvas.drawText(
                    "Stock Value: ${
                        row.stockValue?.let { "₹%,.2f".format(it) }
                            ?: "Not Available"
                    }",
                    35f,
                    y,
                    headingPaint
                )

                y += 14f

                canvas.drawText(
                    "Status: ${row.status}",
                    35f,
                    y,
                    headingPaint
                )

                y += 15f

                canvas.drawLine(
                    35f,
                    y,
                    560f,
                    y,
                    linePaint
                )

                y += 12f
            }

            canvas.drawText(
                "Page ${pageNumber + 1} of $pageCount",
                470f,
                810f,
                normalPaint
            )

            document.finishPage(page)
        }

        val outputStream = context.contentResolver
            .openOutputStream(uri)
            ?: throw Exception("Unable to open selected file")

        outputStream.use {
            document.writeTo(it)
        }

    } finally {
        document.close()
    }
}
