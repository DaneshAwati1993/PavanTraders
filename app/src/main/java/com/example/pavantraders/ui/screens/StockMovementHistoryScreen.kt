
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
import com.example.pavantraders.data.database.AppDatabase
import com.example.pavantraders.data.database.Product
import com.example.pavantraders.data.database.StockMovement
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

@Composable
fun StockMovementHistoryScreen() {

    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val database = remember {
        AppDatabase.getDatabase(context)
    }

    val movements by database.stockDao()
        .getAllStockMovements()
        .collectAsState(initial = emptyList())

    val products by database.productDao()
        .getAllProducts()
        .collectAsState(initial = emptyList())

    var period by remember {
        mutableStateOf("TODAY")
    }

    var selectedProductId by remember {
        mutableStateOf<Long?>(null)
    }

    var showProductMenu by remember {
        mutableStateOf(false)
    }

    var fromDate by remember {
        mutableLongStateOf(movementStartOfDay(System.currentTimeMillis()))
    }

    var toDate by remember {
        mutableLongStateOf(movementStartOfDay(System.currentTimeMillis()))
    }

    var showFromPicker by remember {
        mutableStateOf(false)
    }

    var showToPicker by remember {
        mutableStateOf(false)
    }

    var pendingPdf by remember {
        mutableStateOf<MovementPdfData?>(null)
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
                        writeStockMovementPdf(context, uri, data)
                    }

                    android.widget.Toast.makeText(
                        context,
                        "Stock movement PDF saved successfully",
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
            rangeStart = movementStartOfDay(System.currentTimeMillis())
            rangeEnd = movementEndOfDay(System.currentTimeMillis())
        }

        "MONTH" -> {
            rangeStart = movementStartOfMonth(System.currentTimeMillis())
            rangeEnd = movementEndOfDay(System.currentTimeMillis())
        }

        "CUSTOM" -> {
            rangeStart = movementStartOfDay(fromDate)
            rangeEnd = movementEndOfDay(toDate)
        }

        else -> {
            rangeStart = Long.MIN_VALUE
            rangeEnd = Long.MAX_VALUE
        }
    }

    val validRange = rangeStart <= rangeEnd

    val productMap = products.associateBy {
        it.id
    }

    val filteredMovements = movements.filter { movement ->
        validRange &&
                movement.createdAt in rangeStart..rangeEnd &&
                (selectedProductId == null ||
                        movement.productId == selectedProductId)
    }

    val totalQuantityIn = filteredMovements.sumOf {
        if (it.quantityDelta > 0) it.quantityDelta else 0.0
    }

    val totalQuantityOut = filteredMovements.sumOf {
        if (it.quantityDelta < 0) -it.quantityDelta else 0.0
    }

    val totalWeightIn = filteredMovements.sumOf {
        if (it.weightDeltaKg > 0) it.weightDeltaKg else 0.0
    }

    val totalWeightOut = filteredMovements.sumOf {
        if (it.weightDeltaKg < 0) -it.weightDeltaKg else 0.0
    }

    val fromText = movementFormatDate(rangeStart)
    val toText = movementFormatDate(rangeEnd)

    val selectedProductName = products.firstOrNull {
        it.id == selectedProductId
    }?.productName ?: "All Products"

    val pdfData = MovementPdfData(
        fromDate = fromText,
        toDate = toText,
        productName = selectedProductName,
        rows = filteredMovements.map { movement ->
            val product = productMap[movement.productId]

            MovementPdfRow(
                date = movementFormatDateTime(movement.createdAt),
                product = product?.productName ?: "Unknown Product",
                code = product?.productCode ?: "-",
                type = movement.referenceType,
                reference = movement.referenceNumber,
                quantity = movement.quantityDelta,
                weight = movement.weightDeltaKg,
                notes = movement.notes
            )
        }
    )

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(4.dp)
    ) {

        Text(
            "Stock Movement History",
            fontSize = 19.sp,
            fontWeight = FontWeight.Bold
        )

        Spacer(modifier = Modifier.height(12.dp))

        Text(
            "Filter by Period",
            fontWeight = FontWeight.Bold
        )

        Spacer(modifier = Modifier.height(6.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            FilterChip(
                selected = period == "TODAY",
                onClick = { period = "TODAY" },
                label = { Text("Today") }
            )

            FilterChip(
                selected = period == "MONTH",
                onClick = { period = "MONTH" },
                label = { Text("This Month") }
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            FilterChip(
                selected = period == "ALL",
                onClick = { period = "ALL" },
                label = { Text("All Time") }
            )

            FilterChip(
                selected = period == "CUSTOM",
                onClick = { period = "CUSTOM" },
                label = { Text("Custom Range") }
            )
        }

        if (period == "CUSTOM") {

            OutlinedButton(
                onClick = { showFromPicker = true },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("From: ${movementFormatDate(fromDate)}")
            }

            OutlinedButton(
                onClick = { showToPicker = true },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("To: ${movementFormatDate(toDate)}")
            }

            if (fromDate > toDate) {
                Text(
                    "From date cannot be after To date.",
                    color = Color.Red,
                    fontSize = 12.sp
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        Text(
            "Product Filter",
            fontWeight = FontWeight.Bold
        )

        Box {
            OutlinedButton(
                onClick = { showProductMenu = true },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(selectedProductName)
            }

            DropdownMenu(
                expanded = showProductMenu,
                onDismissRequest = { showProductMenu = false }
            ) {
                DropdownMenuItem(
                    text = { Text("All Products") },
                    onClick = {
                        selectedProductId = null
                        showProductMenu = false
                    }
                )

                products.forEach { product ->
                    DropdownMenuItem(
                        text = {
                            Text("${product.productName} (${product.productCode})")
                        },
                        onClick = {
                            selectedProductId = product.id
                            showProductMenu = false
                        }
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        Text(
            "Movement Summary",
            fontSize = 17.sp,
            fontWeight = FontWeight.Bold
        )

        MovementSummaryCard(
            title = "Total Stock Received",
            quantity = totalQuantityIn,
            weight = totalWeightIn,
            color = Color(0xFF2E7D32)
        )

        MovementSummaryCard(
            title = "Total Stock Issued",
            quantity = totalQuantityOut,
            weight = totalWeightOut,
            color = Color(0xFFC62828)
        )

        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 5.dp),
            colors = CardDefaults.cardColors(
                containerColor = Color(0xFFE3F2FD)
            )
        ) {
            Column(
                modifier = Modifier.padding(12.dp)
            ) {
                Text(
                    "Total Movement Records",
                    fontWeight = FontWeight.Bold
                )

                Text(
                    "${filteredMovements.size}",
                    fontSize = 22.sp,
                    fontWeight = FontWeight.Bold
                )

                Text("$fromText to $toText")
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        Button(
            onClick = {
                if (!validRange) {
                    android.widget.Toast.makeText(
                        context,
                        "Please select a valid date range",
                        android.widget.Toast.LENGTH_SHORT
                    ).show()
                } else if (filteredMovements.isEmpty()) {
                    android.widget.Toast.makeText(
                        context,
                        "No stock movements found",
                        android.widget.Toast.LENGTH_SHORT
                    ).show()
                } else {
                    pendingPdf = pdfData

                    val fileName =
                        "PAVAN_TRADERS_STOCK_MOVEMENT_" +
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
            Text("EXPORT MOVEMENT REPORT TO PDF")
        }

        Spacer(modifier = Modifier.height(14.dp))

        HorizontalDivider()

        Spacer(modifier = Modifier.height(12.dp))

        Text(
            "Movement Records",
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold
        )

        if (filteredMovements.isEmpty()) {
            Text(
                "No stock movement records found.",
                color = Color.Gray,
                modifier = Modifier.padding(vertical = 12.dp)
            )
        }

        filteredMovements.forEach { movement ->

            val product = productMap[movement.productId]

            StockMovementCard(
                movement = movement,
                product = product
            )
        }
    }

    if (showFromPicker) {
        ReportDatePickerDialog(
            initialDate = fromDate,
            onDismiss = { showFromPicker = false },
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
            onDismiss = { showToPicker = false },
            onDateSelected = {
                toDate = it
                period = "CUSTOM"
                showToPicker = false
            }
        )
    }
}

@Composable
private fun MovementSummaryCard(
    title: String,
    quantity: Double,
    weight: Double,
    color: Color
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        colors = CardDefaults.cardColors(
            containerColor = color.copy(alpha = 0.08f)
        )
    ) {
        Column(
            modifier = Modifier.padding(12.dp)
        ) {
            Text(
                title,
                fontSize = 13.sp,
                color = Color.Gray
            )

            Text(
                "Quantity: %.2f".format(quantity),
                fontWeight = FontWeight.Bold,
                color = color
            )

            Text(
                "Weight: %.2f KG".format(weight),
                fontWeight = FontWeight.Bold,
                color = color
            )
        }
    }
}

@Composable
private fun StockMovementCard(
    movement: StockMovement,
    product: Product?
) {
    val incoming =
        movement.quantityDelta > 0 || movement.weightDeltaKg > 0

    val outgoing =
        movement.quantityDelta < 0 || movement.weightDeltaKg < 0

    val movementColor = when {
        incoming && !outgoing -> Color(0xFF2E7D32)
        outgoing && !incoming -> Color(0xFFC62828)
        else -> Color(0xFF1565C0)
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
                product?.productName ?: "Unknown Product",
                fontWeight = FontWeight.Bold,
                fontSize = 16.sp
            )

            Text(
                "Code: ${product?.productCode ?: "-"}",
                fontSize = 12.sp,
                color = Color.Gray
            )

            Spacer(modifier = Modifier.height(6.dp))

            Text(
                movement.referenceType,
                fontWeight = FontWeight.Bold,
                color = movementColor
            )

            Text(
                "Reference: ${movement.referenceNumber}",
                fontSize = 13.sp
            )

            HorizontalDivider(
                modifier = Modifier.padding(vertical = 7.dp)
            )

            Text(
                "Quantity Change: %+.2f".format(movement.quantityDelta),
                fontWeight = FontWeight.Medium
            )

            Text(
                "Weight Change: %+.2f KG".format(movement.weightDeltaKg),
                fontWeight = FontWeight.Medium
            )

            if (movement.notes.isNotBlank()) {
                Spacer(modifier = Modifier.height(5.dp))

                Text(
                    "Notes: ${movement.notes}",
                    fontSize = 12.sp,
                    color = Color.DarkGray
                )
            }

            Spacer(modifier = Modifier.height(5.dp))

            Text(
                movementFormatDateTime(movement.createdAt),
                fontSize = 11.sp,
                color = Color.Gray
            )
        }
    }
}

private data class MovementPdfRow(
    val date: String,
    val product: String,
    val code: String,
    val type: String,
    val reference: String,
    val quantity: Double,
    val weight: Double,
    val notes: String
)

private data class MovementPdfData(
    val fromDate: String,
    val toDate: String,
    val productName: String,
    val rows: List<MovementPdfRow>
)

private fun writeStockMovementPdf(
    context: Context,
    uri: Uri,
    data: MovementPdfData
) {
    val document = PdfDocument()

    try {
        val titlePaint = Paint().apply {
            color = android.graphics.Color.BLACK
            textSize = 20f
            isFakeBoldText = true
            isAntiAlias = true
        }

        val headingPaint = Paint().apply {
            color = android.graphics.Color.BLACK
            textSize = 12f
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

        val pageWidth = 595
        val pageHeight = 842
        val left = 35f
        val right = 560f

        val rowsPerPage = 12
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
                42f,
                titlePaint
            )

            canvas.drawText(
                "STOCK MOVEMENT HISTORY REPORT",
                left,
                68f,
                headingPaint
            )

            canvas.drawText(
                "Period: ${data.fromDate} to ${data.toDate}",
                left,
                88f,
                normalPaint
            )

            canvas.drawText(
                "Product: ${data.productName}",
                left,
                104f,
                normalPaint
            )

            canvas.drawLine(
                left,
                116f,
                right,
                116f,
                linePaint
            )

            var y = 138f

            canvas.drawText("Date", left, y, headingPaint)
            canvas.drawText("Product / Reference", 130f, y, headingPaint)
            canvas.drawText("Type", 330f, y, headingPaint)
            canvas.drawText("Qty", 405f, y, headingPaint)
            canvas.drawText("Weight KG", 485f, y, headingPaint)

            y += 9f

            canvas.drawLine(left, y, right, y, linePaint)

            y += 18f

            val rows = chunks.getOrNull(pageNumber) ?: emptyList()

            rows.forEach { row ->

                canvas.drawText(
                    row.date.take(16),
                    left,
                    y,
                    normalPaint
                )

                canvas.drawText(
                    row.product.take(27),
                    130f,
                    y,
                    headingPaint
                )

                canvas.drawText(
                    row.reference.take(24),
                    130f,
                    y + 13f,
                    normalPaint
                )

                canvas.drawText(
                    row.type.take(16),
                    330f,
                    y,
                    normalPaint
                )

                canvas.drawText(
                    "%+.2f".format(row.quantity),
                    405f,
                    y,
                    normalPaint
                )

                canvas.drawText(
                    "%+.2f".format(row.weight),
                    485f,
                    y,
                    normalPaint
                )

                if (row.notes.isNotBlank()) {
                    canvas.drawText(
                        "Notes: ${row.notes.take(75)}",
                        130f,
                        y + 27f,
                        normalPaint
                    )
                }

                y += if (row.notes.isNotBlank()) 48f else 38f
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

private fun movementStartOfDay(time: Long): Long {
    return Calendar.getInstance().apply {
        timeInMillis = time
        set(Calendar.HOUR_OF_DAY, 0)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }.timeInMillis
}

private fun movementEndOfDay(time: Long): Long {
    return Calendar.getInstance().apply {
        timeInMillis = time
        set(Calendar.HOUR_OF_DAY, 23)
        set(Calendar.MINUTE, 59)
        set(Calendar.SECOND, 59)
        set(Calendar.MILLISECOND, 999)
    }.timeInMillis
}

private fun movementStartOfMonth(time: Long): Long {
    return Calendar.getInstance().apply {
        timeInMillis = time
        set(Calendar.DAY_OF_MONTH, 1)
        set(Calendar.HOUR_OF_DAY, 0)
        set(Calendar.MINUTE, 0)
        set(Calendar.SECOND, 0)
        set(Calendar.MILLISECOND, 0)
    }.timeInMillis
}

private fun movementFormatDate(time: Long): String {
    if (time == Long.MIN_VALUE || time == Long.MAX_VALUE) {
        return "All Records"
    }

    return SimpleDateFormat(
        "dd MMM yyyy",
        Locale.getDefault()
    ).format(Date(time))
}

private fun movementFormatDateTime(time: Long): String {
    return SimpleDateFormat(
        "dd MMM yyyy, hh:mm a",
        Locale.getDefault()
    ).format(Date(time))
}
