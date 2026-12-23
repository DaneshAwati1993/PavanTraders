
package com.example.pavantraders.ui.screens

import android.content.Context
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.pavantraders.data.database.AppDatabase
import com.example.pavantraders.data.database.Purchase
import com.example.pavantraders.data.database.Sale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

@Composable
fun ReportsManagementScreen(
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val database = remember {
        AppDatabase.getDatabase(context)
    }

    val purchases by database.purchaseDao()
        .getAllPurchases()
        .collectAsState(initial = emptyList())

    val sales by database.saleDao()
        .getAllSales()
        .collectAsState(initial = emptyList())

    var reportType by remember {
        mutableStateOf("PURCHASE")
    }

    var period by remember {
        mutableStateOf("TODAY")
    }

    var fromDate by remember {
        mutableLongStateOf(startOfDay(System.currentTimeMillis()))
    }

    var toDate by remember {
        mutableLongStateOf(startOfDay(System.currentTimeMillis()))
    }

    var showFromPicker by remember {
        mutableStateOf(false)
    }

    var showToPicker by remember {
        mutableStateOf(false)
    }

    var pendingPdf by remember {
        mutableStateOf<ReportPdfData?>(null)
    }

    val pdfLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/pdf")
    ) { uri: Uri? ->

        val data = pendingPdf
        pendingPdf = null

        if (uri != null && data != null) {
            scope.launch {
                try {
                    withContext(Dispatchers.IO) {
                        writePurchaseSalesReportPdf(
                            context,
                            uri,
                            data
                        )
                    }

                    android.widget.Toast.makeText(
                        context,
                        "Report PDF saved successfully",
                        android.widget.Toast.LENGTH_LONG
                    ).show()

                } catch (e: Exception) {
                    android.widget.Toast.makeText(
                        context,
                        "PDF save failed: ${e.message}",
                        android.widget.Toast.LENGTH_LONG
                    ).show()
                }
            }
        }
    }

    val rangeStart: Long
    val rangeEnd: Long

    when (period) {
        "TODAY" -> {
            rangeStart = startOfDay(System.currentTimeMillis())
            rangeEnd = endOfDay(System.currentTimeMillis())
        }

        "MONTH" -> {
            rangeStart = startOfMonth(System.currentTimeMillis())
            rangeEnd = endOfDay(System.currentTimeMillis())
        }

        "CUSTOM" -> {
            rangeStart = startOfDay(fromDate)
            rangeEnd = endOfDay(toDate)
        }

        else -> {
            rangeStart = Long.MIN_VALUE
            rangeEnd = Long.MAX_VALUE
        }
    }

    val validRange = rangeStart <= rangeEnd

    val filteredPurchases = purchases.filter {
        validRange && it.purchaseDate in rangeStart..rangeEnd
    }

    val filteredSales = sales.filter {
        validRange && it.saleDate in rangeStart..rangeEnd
    }

    val purchaseTotal = filteredPurchases.sumOf {
        it.totalAmount
    }

    val purchasePaid = filteredPurchases.sumOf {
        it.amountPaid
    }

    val purchasePending = filteredPurchases.sumOf {
        it.pendingAmount
    }

    val salesTotal = filteredSales.sumOf {
        it.totalAmount
    }

    val salesReceived = filteredSales.sumOf {
        it.amountReceived
    }

    val salesPending = filteredSales.sumOf {
        it.pendingAmount
    }

    val fromText = formatReportDate(rangeStart)
    val toText = formatReportDate(rangeEnd)

    val reportTitle = if (reportType == "PURCHASE") {
        "PURCHASE REPORT"
    } else {
        "SALES REPORT"
    }

    val reportPdfData = if (reportType == "PURCHASE") {
        ReportPdfData(
            title = reportTitle,
            fromDate = fromText,
            toDate = toText,
            totalAmount = purchaseTotal,
            paidAmount = purchasePaid,
            pendingAmount = purchasePending,
            rows = filteredPurchases.map {
                ReportPdfRow(
                    number = it.purchaseNumber,
                    party = it.supplierName,
                    product = it.productName,
                    amount = it.totalAmount,
                    paid = it.amountPaid,
                    pending = it.pendingAmount,
                    date = formatReportDate(it.purchaseDate)
                )
            }
        )
    } else {
        ReportPdfData(
            title = reportTitle,
            fromDate = fromText,
            toDate = toText,
            totalAmount = salesTotal,
            paidAmount = salesReceived,
            pendingAmount = salesPending,
            rows = filteredSales.map {
                ReportPdfRow(
                    number = it.saleNumber,
                    party = it.customerName,
                    product = it.productName,
                    amount = it.totalAmount,
                    paid = it.amountReceived,
                    pending = it.pendingAmount,
                    date = formatReportDate(it.saleDate)
                )
            }
        )
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp)
    ) {

        Text(
            "Business Reports",
            fontSize = 22.sp,
            fontWeight = FontWeight.Bold
        )

        Spacer(modifier = Modifier.height(16.dp))

        Text(
            "Select Report",
            fontWeight = FontWeight.Bold,
            fontSize = 16.sp
        )

        Spacer(modifier = Modifier.height(8.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FilterChip(
                selected = reportType == "PURCHASE",
                onClick = {
                    reportType = "PURCHASE"
                },
                label = {
                    Text("Purchase")
                }
            )

            FilterChip(
                selected = reportType == "SALES",
                onClick = {
                    reportType = "SALES"
                },
                label = {
                    Text("Sales")
                }
            )

            FilterChip(
                selected = reportType == "INVENTORY",
                onClick = {
                    reportType = "INVENTORY"
                },
                label = {
                    Text("Inventory")
                }
            )
        }

        Spacer(modifier = Modifier.height(6.dp))

        Row(
            modifier = Modifier.fillMaxWidth()
        ) {
            FilterChip(
                selected = reportType == "STOCK_MOVEMENT",
                onClick = {
                    reportType = "STOCK_MOVEMENT"
                },
                label = {
                    Text("Stock Movement")
                }
            )
        }

        Spacer(modifier = Modifier.height(18.dp))

        if (reportType == "INVENTORY") {

            InventoryReportScreen(
                onBack = {
                    reportType = "PURCHASE"
                }
            )

        } else if (reportType == "STOCK_MOVEMENT") {

            StockMovementHistoryScreen()

        } else {

            Text(
                "Report Period",
                fontWeight = FontWeight.Bold,
                fontSize = 16.sp
            )

            Spacer(modifier = Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                FilterChip(
                    selected = period == "TODAY",
                    onClick = {
                        period = "TODAY"
                    },
                    label = {
                        Text("Today")
                    }
                )

                FilterChip(
                    selected = period == "MONTH",
                    onClick = {
                        period = "MONTH"
                    },
                    label = {
                        Text("This Month")
                    }
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                FilterChip(
                    selected = period == "ALL",
                    onClick = {
                        period = "ALL"
                    },
                    label = {
                        Text("All Time")
                    }
                )

                FilterChip(
                    selected = period == "CUSTOM",
                    onClick = {
                        period = "CUSTOM"
                    },
                    label = {
                        Text("Custom Range")
                    }
                )
            }

            if (period == "CUSTOM") {

                Spacer(modifier = Modifier.height(8.dp))

                OutlinedButton(
                    onClick = {
                        showFromPicker = true
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("From: ${formatReportDate(fromDate)}")
                }

                Spacer(modifier = Modifier.height(6.dp))

                OutlinedButton(
                    onClick = {
                        showToPicker = true
                    },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("To: ${formatReportDate(toDate)}")
                }

                if (fromDate > toDate) {
                    Text(
                        "From date cannot be after To date.",
                        color = Color.Red,
                        fontSize = 12.sp
                    )
                }
            }

            Spacer(modifier = Modifier.height(18.dp))

            Text(
                "Financial Summary",
                fontWeight = FontWeight.Bold,
                fontSize = 18.sp
            )

            Spacer(modifier = Modifier.height(10.dp))

            if (!validRange) {
                Text(
                    "Please select a valid date range.",
                    color = Color.Red
                )
            } else {

                if (reportType == "PURCHASE") {

                    ReportSummaryCard(
                        "Total Purchase Amount",
                        purchaseTotal,
                        Color(0xFF1565C0)
                    )

                    ReportSummaryCard(
                        "Total Amount Paid",
                        purchasePaid,
                        Color(0xFF2E7D32)
                    )

                    ReportSummaryCard(
                        "Pending Supplier Payment",
                        purchasePending,
                        Color(0xFFC62828)
                    )

                } else {

                    ReportSummaryCard(
                        "Total Sales Amount",
                        salesTotal,
                        Color(0xFF1565C0)
                    )

                    ReportSummaryCard(
                        "Total Amount Received",
                        salesReceived,
                        Color(0xFF2E7D32)
                    )

                    ReportSummaryCard(
                        "Pending Customer Payment",
                        salesPending,
                        Color(0xFFC62828)
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))

                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(
                        containerColor = Color(0xFFE3F2FD)
                    )
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp)
                    ) {
                        Text(
                            "Report Period",
                            fontWeight = FontWeight.Bold
                        )

                        Text("$fromText to $toText")

                        Spacer(modifier = Modifier.height(5.dp))

                        Text(
                            "Transactions: ${
                                if (reportType == "PURCHASE") {
                                    filteredPurchases.size
                                } else {
                                    filteredSales.size
                                }
                            }"
                        )
                    }
                }

                Spacer(modifier = Modifier.height(14.dp))

                Button(
                    onClick = {
                        if (reportType == "PURCHASE" && filteredPurchases.isEmpty()) {
                            android.widget.Toast.makeText(
                                context,
                                "No purchase records in this period",
                                android.widget.Toast.LENGTH_SHORT
                            ).show()

                        } else if (
                            reportType == "SALES" && filteredSales.isEmpty()
                        ) {
                            android.widget.Toast.makeText(
                                context,
                                "No sales records in this period",
                                android.widget.Toast.LENGTH_SHORT
                            ).show()

                        } else {
                            pendingPdf = reportPdfData

                            val fileName =
                                "PAVAN_TRADERS_${reportType}_REPORT_" +
                                        SimpleDateFormat(
                                            "yyyyMMdd_HHmm",
                                            Locale.getDefault()
                                        ).format(Date()) +
                                        ".pdf"

                            pdfLauncher.launch(fileName)
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color(0xFF1565C0)
                    )
                ) {
                    Text("EXPORT REPORT TO PDF")
                }

                Spacer(modifier = Modifier.height(20.dp))

                HorizontalDivider()

                Spacer(modifier = Modifier.height(14.dp))

                Text(
                    if (reportType == "PURCHASE") {
                        "Purchase Transactions"
                    } else {
                        "Sales Transactions"
                    },
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold
                )

                Spacer(modifier = Modifier.height(8.dp))

                if (
                    (reportType == "PURCHASE" && filteredPurchases.isEmpty()) ||
                    (reportType == "SALES" && filteredSales.isEmpty())
                ) {
                    Text(
                        "No transactions found for this period.",
                        color = Color.Gray
                    )
                }

                if (reportType == "PURCHASE") {
                    filteredPurchases.forEach { purchase ->
                        PurchaseReportCard(purchase)
                    }
                } else {
                    filteredSales.forEach { sale ->
                        SalesReportCard(sale)
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(20.dp))
    }

    if (showFromPicker) {
        ReportDatePickerDialog(
            initialDate = fromDate,
            onDismiss = {
                showFromPicker = false
            },
            onDateSelected = {
                fromDate = it
                period = "CUSTOM"
                showFromPicker = false
            }
        )
    }

    if (showToPicker) {
        ReportDatePickerDialog(
            initialDate = toDate,
            onDismiss = {
                showToPicker = false
            },
            onDateSelected = {
                toDate = it
                period = "CUSTOM"
                showToPicker = false
            }
        )
    }
}

@Composable
private fun ReportSummaryCard(
    title: String,
    amount: Double,
    color: Color
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        colors = CardDefaults.cardColors(
            containerColor = color.copy(alpha = 0.09f)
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
                "₹ %.2f".format(amount),
                fontSize = 20.sp,
                fontWeight = FontWeight.Bold,
                color = color
            )
        }
    }
}

@Composable
private fun PurchaseReportCard(
    purchase: Purchase
) {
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
                purchase.purchaseNumber,
                fontWeight = FontWeight.Bold
            )

            Text(
                "Supplier: ${purchase.supplierName}",
                fontSize = 13.sp
            )

            Text(
                "Product: ${purchase.productName}",
                fontSize = 13.sp
            )

            Text(
                "Quantity: ${purchase.quantity} ${purchase.quantityUnit} • " +
                        "Weight: %.2f KG".format(purchase.totalWeightKg),
                fontSize = 12.sp,
                color = Color.Gray
            )

            HorizontalDivider(
                modifier = Modifier.padding(vertical = 7.dp)
            )

            ReportDetailRow("Total", purchase.totalAmount)
            ReportDetailRow("Paid", purchase.amountPaid)
            ReportDetailRow("Pending", purchase.pendingAmount)

            Text(
                formatReportDate(purchase.purchaseDate),
                fontSize = 11.sp,
                color = Color.Gray
            )
        }
    }
}

@Composable
private fun SalesReportCard(
    sale: Sale
) {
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
                sale.saleNumber,
                fontWeight = FontWeight.Bold
            )

            Text(
                "Customer: ${sale.customerName}",
                fontSize = 13.sp
            )

            Text(
                "Product: ${sale.productName}",
                fontSize = 13.sp
            )

            Text(
                "Quantity: ${sale.quantity} ${sale.quantityUnit} • " +
                        "Weight: %.2f KG".format(sale.totalWeightKg),
                fontSize = 12.sp,
                color = Color.Gray
            )

            HorizontalDivider(
                modifier = Modifier.padding(vertical = 7.dp)
            )

            ReportDetailRow("Total", sale.totalAmount)
            ReportDetailRow("Received", sale.amountReceived)
            ReportDetailRow("Pending", sale.pendingAmount)

            Text(
                formatReportDate(sale.saleDate),
                fontSize = 11.sp,
                color = Color.Gray
            )
        }
    }
}

@Composable
private fun ReportDetailRow(
    title: String,
    amount: Double
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            title,
            fontSize = 13.sp,
            color = Color.DarkGray
        )

        Text(
            "₹ %.2f".format(amount),
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium
        )
    }
}

private fun startOfDay(time: Long): Long {
    return Calendar.getInstance().apply {
        timeInMillis = time
        set(Calendar.HOUR_OF_DAY, 0)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }.timeInMillis
}

private fun endOfDay(time: Long): Long {
    return Calendar.getInstance().apply {
        timeInMillis = time
        set(Calendar.HOUR_OF_DAY, 23)
        set(Calendar.MINUTE, 59)
        set(Calendar.SECOND, 59)
        set(Calendar.MILLISECOND, 999)
    }.timeInMillis
}

private fun startOfMonth(time: Long): Long {
    return Calendar.getInstance().apply {
        timeInMillis = time
        set(Calendar.DAY_OF_MONTH, 1)
        set(Calendar.HOUR_OF_DAY, 0)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }.timeInMillis
}

private fun formatReportDate(time: Long): String {
    if (time == Long.MIN_VALUE) return "All Records"
    if (time == Long.MAX_VALUE) return "All Records"

    return SimpleDateFormat(
        "dd MMM yyyy",
        Locale.getDefault()
    ).format(Date(time))
}

private data class ReportPdfRow(
    val number: String,
    val party: String,
    val product: String,
    val amount: Double,
    val paid: Double,
    val pending: Double,
    val date: String
)

private data class ReportPdfData(
    val title: String,
    val fromDate: String,
    val toDate: String,
    val totalAmount: Double,
    val paidAmount: Double,
    val pendingAmount: Double,
    val rows: List<ReportPdfRow>
)

private fun writePurchaseSalesReportPdf(
    context: Context,
    uri: Uri,
    data: ReportPdfData
) {
    val document = PdfDocument()

    try {
        val titlePaint = Paint().apply {
            color = android.graphics.Color.BLACK
            textSize = 21f
            isFakeBoldText = true
            isAntiAlias = true
        }

        val headingPaint = Paint().apply {
            color = android.graphics.Color.BLACK
            textSize = 13f
            isFakeBoldText = true
            isAntiAlias = true
        }

        val normalPaint = Paint().apply {
            color = android.graphics.Color.DKGRAY
            textSize = 10f
            isAntiAlias = true
        }

        val linePaint = Paint().apply {
            color = android.graphics.Color.LTGRAY
            strokeWidth = 1f
        }

        val pageWidth = 595
        val pageHeight = 842
        val left = 35f
        val right = 560f

        val rowsPerPage = 23
        val chunks = data.rows.chunked(rowsPerPage)

        val pageCount = maxOf(1, chunks.size)

        for (pageNumber in 0 until pageCount) {

            val pageInfo = PdfDocument.PageInfo.Builder(
                pageWidth,
                pageHeight,
                pageNumber + 1
            ).create()

            val page = document.startPage(pageInfo)
            val canvas = page.canvas

            canvas.drawText(
                "PAVAN TRADER'S",
                left,
                45f,
                titlePaint
            )

            canvas.drawText(
                data.title,
                left,
                75f,
                headingPaint
            )

            canvas.drawText(
                "Period: ${data.fromDate} to ${data.toDate}",
                left,
                98f,
                normalPaint
            )

            canvas.drawLine(
                left,
                112f,
                right,
                112f,
                linePaint
            )

            if (pageNumber == 0) {

                canvas.drawText(
                    "Total Amount: Rs. %.2f".format(data.totalAmount),
                    left,
                    140f,
                    headingPaint
                )

                canvas.drawText(
                    "Paid / Received: Rs. %.2f".format(data.paidAmount),
                    left,
                    160f,
                    headingPaint
                )

                canvas.drawText(
                    "Pending Amount: Rs. %.2f".format(data.pendingAmount),
                    left,
                    180f,
                    headingPaint
                )
            }

            var y = if (pageNumber == 0) 220f else 145f

            canvas.drawText(
                "Transaction Details",
                left,
                y,
                headingPaint
            )

            y += 24f

            canvas.drawText(
                "Date",
                left,
                y,
                headingPaint
            )

            canvas.drawText(
                "Number / Party / Product",
                115f,
                y,
                headingPaint
            )

            canvas.drawText(
                "Amount",
                right,
                y,
                Paint(headingPaint).apply {
                    textAlign = Paint.Align.RIGHT
                }
            )

            y += 8f

            canvas.drawLine(
                left,
                y,
                right,
                y,
                linePaint
            )

            y += 18f

            val rows = chunks.getOrNull(pageNumber) ?: emptyList()

            rows.forEach { row ->

                canvas.drawText(
                    row.date,
                    left,
                    y,
                    normalPaint
                )

                canvas.drawText(
                    row.number.take(18),
                    115f,
                    y,
                    headingPaint
                )

                canvas.drawText(
                    row.party.take(32),
                    115f,
                    y + 14f,
                    normalPaint
                )

                canvas.drawText(
                    row.product.take(32),
                    115f,
                    y + 28f,
                    normalPaint
                )

                val amountPaint = Paint(headingPaint).apply {
                    textAlign = Paint.Align.RIGHT
                }

                canvas.drawText(
                    "Rs. %.2f".format(row.amount),
                    right,
                    y,
                    amountPaint
                )

                canvas.drawText(
                    "Paid: %.2f".format(row.paid),
                    right,
                    y + 14f,
                    Paint(normalPaint).apply {
                        textAlign = Paint.Align.RIGHT
                    }
                )

                canvas.drawText(
                    "Pending: %.2f".format(row.pending),
                    right,
                    y + 28f,
                    Paint(normalPaint).apply {
                        textAlign = Paint.Align.RIGHT
                    }
                )

                y += 48f
            }

            canvas.drawLine(
                left,
                790f,
                right,
                790f,
                linePaint
            )

            canvas.drawText(
                "Generated: ${
                    SimpleDateFormat(
                        "dd MMM yyyy, hh:mm a",
                        Locale.getDefault()
                    ).format(Date())
                }",
                left,
                810f,
                normalPaint
            )

            canvas.drawText(
                "Page ${pageNumber + 1} of $pageCount",
                right - 70f,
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
