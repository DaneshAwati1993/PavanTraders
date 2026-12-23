
package com.example.pavantraders.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.example.pavantraders.data.database.AppDatabase
import com.example.pavantraders.data.database.Party
import com.example.pavantraders.data.database.Product
import com.example.pavantraders.data.database.ProductStock
import com.example.pavantraders.data.database.Sale
import com.example.pavantraders.data.repository.SaleRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SalesManagementScreen(
    onBack: () -> Unit = {}
) {
    val context = LocalContext.current
    val database = remember { AppDatabase.getDatabase(context) }
    val repository = remember { SaleRepository(database.saleDao()) }
    val scope = rememberCoroutineScope()

    val snackbarHostState = remember { SnackbarHostState() }

    val sales by repository.getAllSales().collectAsState(initial = emptyList())
    val products by database.productDao().getActiveProducts()
        .collectAsState(initial = emptyList())
    val customers by database.partyDao().getActivePartiesByType("CUSTOMER")
        .collectAsState(initial = emptyList())
    val stocks by database.stockDao().getAllStock()
        .collectAsState(initial = emptyList())

    val totalSales by repository.getTotalSalesAmount()
        .collectAsState(initial = 0.0)
    val totalReceived by repository.getTotalSalesReceived()
        .collectAsState(initial = 0.0)
    val totalPending by repository.getTotalSalesPending()
        .collectAsState(initial = 0.0)

    var searchText by remember { mutableStateOf("") }
    var showEntryDialog by remember { mutableStateOf(false) }
    var editingSale by remember { mutableStateOf<Sale?>(null) }
    var isSaving by remember { mutableStateOf(false) }

    var deletingSale by remember { mutableStateOf<Sale?>(null) }

    var previewSale by remember { mutableStateOf<Sale?>(null) }
    var previewIsDuplicate by remember { mutableStateOf(false) }
    var invoiceBusy by remember { mutableStateOf(false) }

    val filteredSales = sales.filter {
        it.saleNumber.contains(searchText, true) ||
                it.customerName.contains(searchText, true) ||
                it.productName.contains(searchText, true)
    }

    fun performInvoiceAction(sale: Sale, action: String, duplicate: Boolean) {
        if (invoiceBusy) return

        scope.launch {
            invoiceBusy = true

            try {
                val pdfFile = withContext(Dispatchers.IO) {
                    SalesInvoicePdf.createPdf(
                        context = context,
                        sale = sale,
                        duplicate = duplicate
                    )
                }

                when (action) {
                    "PRINT" -> {
                        SalesInvoicePdf.printPdf(
                            context = context,
                            pdfFile = pdfFile,
                            jobName = "PAVAN TRADERS - ${sale.saleNumber}"
                        )

                        snackbarHostState.showSnackbar(
                            "Opening Android print screen..."
                        )
                    }

                    "SAVE" -> {
                        withContext(Dispatchers.IO) {
                            SalesInvoicePdf.savePdfToDownloads(
                                context = context,
                                pdfFile = pdfFile,
                                saleNumber = sale.saleNumber
                            )
                        }

                        snackbarHostState.showSnackbar(
                            "Invoice PDF saved in Downloads/PavanTraders"
                        )
                    }

                    "SHARE" -> {
                        val uri = withContext(Dispatchers.IO) {
                            SalesInvoicePdf.savePdfToDownloads(
                                context = context,
                                pdfFile = pdfFile,
                                saleNumber = sale.saleNumber
                            )
                        }

                        SalesInvoicePdf.sharePdf(
                            context = context,
                            uri = uri,
                            saleNumber = sale.saleNumber
                        )
                    }
                }
            } catch (e: Exception) {
                snackbarHostState.showSnackbar(
                    e.localizedMessage ?: "Unable to process invoice PDF"
                )
            } finally {
                invoiceBusy = false
            }
        }
    }

    Scaffold(
        snackbarHost = {
            SnackbarHost(snackbarHostState)
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = {
                    if (!isSaving) {
                        editingSale = null
                        showEntryDialog = true
                    }
                },
                containerColor = Color(0xFF00897B),
                contentColor = Color.White
            ) {
                Text("+", fontSize = 28.sp)
            }
        }
    ) { padding ->

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SummaryCard(
                    title = "Total Sales",
                    amount = "₹ %.2f".format(totalSales),
                    modifier = Modifier.weight(1f)
                )

                SummaryCard(
                    title = "Received",
                    amount = "₹ %.2f".format(totalReceived),
                    modifier = Modifier.weight(1f)
                )
            }

            Spacer(modifier = Modifier.height(8.dp))

            SummaryCard(
                title = "Customer Pending",
                amount = "₹ %.2f".format(totalPending),
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(modifier = Modifier.height(14.dp))

            OutlinedTextField(
                value = searchText,
                onValueChange = { searchText = it },
                modifier = Modifier.fillMaxWidth(),
                label = { Text("Search sales") },
                placeholder = {
                    Text("Sale number, customer or product")
                },
                singleLine = true
            )

            Spacer(modifier = Modifier.height(12.dp))

            Text(
                "Sales History",
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold
            )

            Text(
                "Tap a sale to view or edit it. Use invoice actions to print or save PDF.",
                fontSize = 12.sp,
                color = Color.Gray
            )

            Spacer(modifier = Modifier.height(8.dp))

            if (filteredSales.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        if (sales.isEmpty()) {
                            "No sales entries available.\nTap + to create a sale."
                        } else {
                            "No matching sales found."
                        },
                        color = Color.Gray
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(
                        items = filteredSales,
                        key = { it.id }
                    ) { sale ->

                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            elevation = CardDefaults.cardElevation(2.dp)
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp)
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            if (!isSaving) {
                                                editingSale = sale
                                                showEntryDialog = true
                                            }
                                        },
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        sale.saleNumber,
                                        fontWeight = FontWeight.Bold
                                    )

                                    Text(
                                        "₹ %.2f".format(sale.totalAmount),
                                        color = Color(0xFF00897B),
                                        fontWeight = FontWeight.Bold
                                    )
                                }

                                Spacer(modifier = Modifier.height(5.dp))

                                Text("Customer: ${sale.customerName}")
                                Text("Product: ${sale.productName}")
                                Text("Quantity: ${sale.quantity} ${sale.quantityUnit}")
                                Text("Weight: %.2f KG".format(sale.totalWeightKg))

                                Text(
                                    "Rate: ₹ %.2f / %s".format(
                                        sale.saleRate,
                                        sale.rateUnit
                                    )
                                )

                                HorizontalDivider(
                                    modifier = Modifier.padding(vertical = 6.dp)
                                )

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(
                                        "Received: ₹ %.2f".format(sale.amountReceived),
                                        color = Color(0xFF2E7D32)
                                    )

                                    Text(
                                        "Due: ₹ %.2f".format(sale.pendingAmount),
                                        color = Color(0xFFD84315)
                                    )
                                }

                                Text(
                                    "Payment: ${sale.paymentMode}",
                                    fontSize = 12.sp,
                                    color = Color.Gray
                                )

                                Text(
                                    SimpleDateFormat(
                                        "dd MMM yyyy",
                                        Locale.getDefault()
                                    ).format(Date(sale.saleDate)),
                                    fontSize = 12.sp,
                                    color = Color.Gray
                                )

                                Spacer(modifier = Modifier.height(8.dp))

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    OutlinedButton(
                                        modifier = Modifier.weight(1f),
                                        enabled = !invoiceBusy,
                                        onClick = {
                                            previewSale = sale
                                            previewIsDuplicate = true
                                        }
                                    ) {
                                        Text("INVOICE", fontSize = 11.sp)
                                    }

                                    OutlinedButton(
                                        modifier = Modifier.weight(1f),
                                        enabled = !invoiceBusy,
                                        onClick = {
                                            performInvoiceAction(
                                                sale,
                                                "PRINT",
                                                true
                                            )
                                        }
                                    ) {
                                        Text("PRINT", fontSize = 11.sp)
                                    }

                                    OutlinedButton(
                                        modifier = Modifier.weight(1f),
                                        enabled = !invoiceBusy,
                                        onClick = {
                                            performInvoiceAction(
                                                sale,
                                                "SAVE",
                                                true
                                            )
                                        }
                                    ) {
                                        Text("PDF", fontSize = 11.sp)
                                    }
                                }

                                Text(
                                    "TAP SALE DETAILS TO EDIT",
                                    fontSize = 10.sp,
                                    color = Color(0xFF00897B),
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            if (!isSaving) {
                                                editingSale = sale
                                                showEntryDialog = true
                                            }
                                        }
                                        .padding(top = 5.dp)
                                )

                                TextButton(
                                    enabled = !isSaving && !invoiceBusy,
                                    onClick = {
                                        deletingSale = sale
                                    },
                                    modifier = Modifier.align(Alignment.End)
                                ) {
                                    Text(
                                        "DELETE SALE",
                                        color = MaterialTheme.colorScheme.error
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showEntryDialog) {
        SaleEntryDialog(
            customers = customers,
            products = products,
            stocks = stocks,
            existingSale = editingSale,
            isSaving = isSaving,
            onDismiss = {
                if (!isSaving) {
                    showEntryDialog = false
                    editingSale = null
                }
            },
            onSave = { sale ->
                if (!isSaving) {
                    scope.launch {
                        isSaving = true

                        try {
                            if (sale.id > 0) {
                                repository.updateSale(sale)
                            } else {
                                repository.addSale(sale)
                            }

                            previewSale = sale
                            previewIsDuplicate = false

                            showEntryDialog = false
                            editingSale = null

                            snackbarHostState.showSnackbar(
                                if (sale.id > 0) {
                                    "Sale updated successfully."
                                } else {
                                    "Sale saved successfully."
                                }
                            )
                        } catch (e: Exception) {
                            snackbarHostState.showSnackbar(
                                e.message ?: "Unable to save sale"
                            )
                        } finally {
                            isSaving = false
                        }
                    }
                }
            }
        )
    }

    deletingSale?.let { saleToDelete ->
        AlertDialog(
            onDismissRequest = {
                if (!isSaving) deletingSale = null
            },
            title = {
                Text("Delete Sale?")
            },
            text = {
                Text(
                    "Delete sale ${saleToDelete.saleNumber}? The sold stock will be restored, " +
                            "the linked customer ledger entry will be removed, and the deletion will sync to Firebase."
                )
            },
            confirmButton = {
                TextButton(
                    enabled = !isSaving,
                    onClick = {
                        if (!isSaving) {
                            scope.launch {
                                isSaving = true
                                try {
                                    repository.deleteSale(saleToDelete.id)
                                    deletingSale = null
                                    snackbarHostState.showSnackbar(
                                        "Sale deleted. Stock and customer ledger were adjusted."
                                    )
                                } catch (e: Exception) {
                                    deletingSale = null
                                    snackbarHostState.showSnackbar(
                                        e.message ?: "Unable to delete sale."
                                    )
                                } finally {
                                    isSaving = false
                                }
                            }
                        }
                    }
                ) {
                    if (isSaving) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp
                        )
                    } else {
                        Text(
                            "DELETE",
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
            },
            dismissButton = {
                TextButton(
                    enabled = !isSaving,
                    onClick = { deletingSale = null }
                ) {
                    Text("CANCEL")
                }
            }
        )
    }

    previewSale?.let { sale ->
        InvoicePreviewDialog(
            sale = sale,
            duplicate = previewIsDuplicate,
            isBusy = invoiceBusy,
            onPrint = {
                performInvoiceAction(sale, "PRINT", previewIsDuplicate)
            },
            onSavePdf = {
                performInvoiceAction(sale, "SAVE", previewIsDuplicate)
            },
            onShare = {
                performInvoiceAction(sale, "SHARE", previewIsDuplicate)
            },
            onDismiss = {
                if (!invoiceBusy) previewSale = null
            }
        )
    }
}

@Composable
private fun InvoicePreviewDialog(
    sale: Sale,
    duplicate: Boolean,
    isBusy: Boolean,
    onPrint: () -> Unit,
    onSavePdf: () -> Unit,
    onShare: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = {
            if (!isBusy) onDismiss()
        },
        title = {
            Text(
                "Sales Invoice",
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 420.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    "PAVAN TRADER'S",
                    fontSize = 20.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFF14305A)
                )

                Text("APMC YARD, VIJAYAPUR")
                HorizontalDivider()

                Text(
                    if (duplicate) "DUPLICATE COPY" else "SALES INVOICE",
                    fontWeight = FontWeight.Bold
                )

                Text("Invoice No: ${sale.saleNumber}")

                Text(
                    "Date: " + SimpleDateFormat(
                        "dd MMM yyyy",
                        Locale.getDefault()
                    ).format(Date(sale.saleDate))
                )

                HorizontalDivider()

                Text("Customer: ${sale.customerName}")
                Text("Product: ${sale.productName}")
                Text("Quantity: ${sale.quantity} ${sale.quantityUnit}")
                Text("Weight: %.2f KG".format(sale.totalWeightKg))
                Text(
                    "Rate: ₹ %.2f per %s".format(
                        sale.saleRate,
                        sale.rateUnit
                    )
                )

                HorizontalDivider()

                InvoiceAmountRow("Total Amount", sale.totalAmount)
                InvoiceAmountRow("Amount Received", sale.amountReceived)
                InvoiceAmountRow("Balance Due", sale.pendingAmount)

                Text("Payment Mode: ${sale.paymentMode}")

                if (sale.notes.isNotBlank()) {
                    Text("Notes: ${sale.notes}")
                }

                if (isBusy) {
                    Spacer(modifier = Modifier.height(8.dp))
                    CircularProgressIndicator(
                        modifier = Modifier.align(Alignment.CenterHorizontally)
                    )
                    Text(
                        "Preparing invoice...",
                        modifier = Modifier.align(Alignment.CenterHorizontally),
                        color = Color.Gray
                    )
                }
            }
        },
        confirmButton = {
            Column(
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Button(
                    onClick = onPrint,
                    enabled = !isBusy,
                    modifier = Modifier.fillMaxWidth(),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color(0xFF00897B)
                    )
                ) {
                    Text("PRINT INVOICE")
                }

                OutlinedButton(
                    onClick = onSavePdf,
                    enabled = !isBusy,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("SAVE PDF")
                }

                OutlinedButton(
                    onClick = onShare,
                    enabled = !isBusy,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("SHARE PDF")
                }
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                enabled = !isBusy
            ) {
                Text("CLOSE")
            }
        }
    )
}

@Composable
private fun InvoiceAmountRow(
    label: String,
    amount: Double
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label)
        Text(
            "₹ %.2f".format(amount),
            fontWeight = FontWeight.Bold
        )
    }
}

@Composable
private fun SummaryCard(
    title: String,
    amount: String,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier,
        colors = CardDefaults.cardColors(
            containerColor = Color.White
        ),
        elevation = CardDefaults.cardElevation(2.dp)
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(title, color = Color.Gray, fontSize = 12.sp)
            Spacer(modifier = Modifier.height(5.dp))
            Text(
                amount,
                fontSize = 17.sp,
                fontWeight = FontWeight.Bold,
                color = Color(0xFF00897B)
            )
        }
    }
}

@Composable
private fun SaleEntryDialog(
    customers: List<Party>,
    products: List<Product>,
    stocks: List<ProductStock>,
    existingSale: Sale?,
    isSaving: Boolean,
    onDismiss: () -> Unit,
    onSave: (Sale) -> Unit
) {
    var customerId by remember(existingSale?.id) {
        mutableLongStateOf(existingSale?.customerId ?: 0L)
    }
    var productId by remember(existingSale?.id) {
        mutableLongStateOf(existingSale?.productId ?: 0L)
    }
    var quantity by remember(existingSale?.id) {
        mutableStateOf(existingSale?.quantity?.toString() ?: "")
    }
    var weightPerUnit by remember(existingSale?.id) {
        mutableStateOf(existingSale?.weightPerUnitKg?.toString() ?: "50")
    }
    var rateUnit by remember(existingSale?.id) {
        mutableStateOf(existingSale?.rateUnit ?: "QUINTAL")
    }
    var saleRate by remember(existingSale?.id) {
        mutableStateOf(existingSale?.saleRate?.toString() ?: "")
    }
    var amountReceived by remember(existingSale?.id) {
        mutableStateOf(existingSale?.amountReceived?.toString() ?: "0")
    }
    var paymentMode by remember(existingSale?.id) {
        mutableStateOf(existingSale?.paymentMode ?: "CASH")
    }
    var notes by remember(existingSale?.id) {
        mutableStateOf(existingSale?.notes ?: "")
    }
    var validationError by remember(existingSale?.id) {
        mutableStateOf("")
    }

    val selectedCustomer = customers.find { it.id == customerId }
    val selectedProduct = products.find { it.id == productId }
    val selectedStock = stocks.find { it.productId == productId }

    val qty = quantity.toDoubleOrNull() ?: 0.0
    val weight = weightPerUnit.toDoubleOrNull() ?: 0.0
    val rate = saleRate.toDoubleOrNull() ?: 0.0
    val received = amountReceived.toDoubleOrNull() ?: 0.0

    val totalWeight = qty * weight

    val billableUnits = when (rateUnit) {
        "KG" -> totalWeight
        "QUINTAL" -> totalWeight / 100.0
        "BAG", "PIECE" -> qty
        "TON" -> totalWeight / 1000.0
        else -> 0.0
    }

    val totalAmount = billableUnits * rate
    val pendingAmount = totalAmount - received

    val isSameOriginalProduct =
        existingSale != null && existingSale.productId == productId

    val originalQuantityToRestore =
        if (isSameOriginalProduct) existingSale?.quantity ?: 0.0 else 0.0

    val originalWeightToRestore =
        if (isSameOriginalProduct) existingSale?.totalWeightKg ?: 0.0 else 0.0

    val effectiveAvailableQuantity =
        (selectedStock?.availableQuantity ?: 0.0) + originalQuantityToRestore

    val effectiveAvailableWeight =
        (selectedStock?.availableWeightKg ?: 0.0) + originalWeightToRestore

    val quantityShortage =
        selectedProduct != null &&
                selectedProduct.quantityEnabled &&
                selectedStock != null &&
                effectiveAvailableQuantity + 0.000001 < qty

    val weightShortage =
        selectedProduct != null &&
                selectedProduct.weightEnabled &&
                selectedStock != null &&
                effectiveAvailableWeight + 0.000001 < totalWeight

    AlertDialog(
        onDismissRequest = {
            if (!isSaving) onDismiss()
        },
        title = {
            Text(
                if (existingSale == null) "New Sale Entry" else "Edit Sale Entry",
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 520.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (existingSale != null) {
                    Text(
                        "Sale Number: ${existingSale.saleNumber}",
                        fontWeight = FontWeight.SemiBold,
                        color = Color(0xFF00897B)
                    )
                }

                SearchableSelectionField(
                    label = "Select Customer",
                    selectedText = selectedCustomer?.let {
                        "${it.partyName} (${it.partyCode})"
                    } ?: existingSale?.customerName.orEmpty(),
                    options = customers.map {
                        it.id to "${it.partyName} (${it.partyCode})"
                    },
                    onSelect = {
                        customerId = it
                        validationError = ""
                    }
                )

                SearchableSelectionField(
                    label = "Select Product",
                    selectedText = selectedProduct?.let {
                        "${it.productName} (${it.productCode})"
                    } ?: existingSale?.productName.orEmpty(),
                    options = products.map {
                        it.id to "${it.productName} (${it.productCode})"
                    },
                    onSelect = { id ->
                        productId = id
                        validationError = ""
                        products.find { it.id == id }?.let {
                            weightPerUnit = it.defaultUnitWeightKg.toString()
                        }
                    }
                )

                if (selectedProduct != null) {
                    Card(
                        colors = CardDefaults.cardColors(
                            containerColor = Color(0xFFE3F2FD)
                        )
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(5.dp)
                        ) {
                            Text(
                                "Available Stock",
                                fontWeight = FontWeight.Bold,
                                color = Color(0xFF1565C0)
                            )

                            if (selectedStock == null) {
                                Text(
                                    "Stock record unavailable. Sale cannot be completed.",
                                    color = MaterialTheme.colorScheme.error
                                )
                            } else {
                                if (selectedProduct.quantityEnabled) {
                                    Text(
                                        "Quantity: %.2f %s".format(
                                            effectiveAvailableQuantity,
                                            selectedProduct.quantityUnit
                                        )
                                    )
                                }

                                if (selectedProduct.weightEnabled) {
                                    Text(
                                        "Weight: %.2f KG".format(
                                            effectiveAvailableWeight
                                        )
                                    )
                                }

                                if (isSameOriginalProduct) {
                                    Text(
                                        "Includes original sale stock for editing.",
                                        fontSize = 11.sp,
                                        color = Color.Gray
                                    )
                                }
                            }
                        }
                    }
                }

                OutlinedTextField(
                    value = quantity,
                    onValueChange = {
                        quantity = it
                        validationError = ""
                    },
                    label = { Text("Quantity") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Decimal
                    )
                )

                OutlinedTextField(
                    value = weightPerUnit,
                    onValueChange = {
                        weightPerUnit = it
                        validationError = ""
                    },
                    label = { Text("Weight per unit (KG)") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Decimal
                    )
                )

                Text(
                    "Total Weight: %.2f KG".format(totalWeight),
                    fontWeight = FontWeight.SemiBold
                )

                if (quantityShortage || weightShortage) {
                    Card(
                        colors = CardDefaults.cardColors(
                            containerColor = Color(0xFFFFEBEE)
                        )
                    ) {
                        Column(modifier = Modifier.padding(12.dp)) {
                            Text(
                                "Insufficient Stock",
                                color = Color(0xFFC62828),
                                fontWeight = FontWeight.Bold
                            )

                            if (quantityShortage) {
                                Text(
                                    "Available quantity: %.2f\nRequired quantity: %.2f".format(
                                        effectiveAvailableQuantity,
                                        qty
                                    ),
                                    color = Color(0xFFC62828)
                                )
                            }

                            if (weightShortage) {
                                Text(
                                    "Available weight: %.2f KG\nRequired weight: %.2f KG".format(
                                        effectiveAvailableWeight,
                                        totalWeight
                                    ),
                                    color = Color(0xFFC62828)
                                )
                            }
                        }
                    }
                }

                SimpleSelectionDropdown(
                    label = "Selling Rate Unit",
                    selected = rateUnit,
                    options = listOf("KG", "QUINTAL", "BAG", "PIECE", "TON"),
                    onSelect = {
                        rateUnit = it
                        validationError = ""
                    }
                )

                OutlinedTextField(
                    value = saleRate,
                    onValueChange = {
                        saleRate = it
                        validationError = ""
                    },
                    label = { Text("Selling Rate (₹ per $rateUnit)") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Decimal
                    )
                )

                Card(
                    colors = CardDefaults.cardColors(
                        containerColor = Color(0xFFE8F5E9)
                    )
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(12.dp)
                    ) {
                        Text("Total Sale Amount", color = Color.Gray)
                        Text(
                            "₹ %.2f".format(totalAmount),
                            fontSize = 22.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF2E7D32)
                        )
                    }
                }

                OutlinedTextField(
                    value = amountReceived,
                    onValueChange = {
                        amountReceived = it
                        validationError = ""
                    },
                    label = { Text("Amount Received (₹)") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Decimal
                    )
                )

                Text(
                    "Customer Pending: ₹ %.2f".format(pendingAmount),
                    fontWeight = FontWeight.Bold,
                    color = Color(0xFFD84315)
                )

                SimpleSelectionDropdown(
                    label = "Payment Mode",
                    selected = paymentMode,
                    options = listOf("CASH", "CREDIT", "UPI"),
                    onSelect = { paymentMode = it }
                )

                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("Notes (Optional)") },
                    modifier = Modifier.fillMaxWidth()
                )

                if (validationError.isNotBlank()) {
                    Text(
                        validationError,
                        color = MaterialTheme.colorScheme.error
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                enabled = !isSaving,
                onClick = {
                    validationError = when {
                        customerId <= 0 -> "Please select a customer"
                        productId <= 0 -> "Please select a product"
                        selectedProduct == null ->
                            "Selected product is not active or not found"
                        selectedCustomer == null &&
                                existingSale?.customerId != customerId ->
                            "Please select a valid active customer"
                        selectedStock == null ->
                            "Stock record not found for this product"
                        qty <= 0 -> "Enter a valid quantity"
                        weight <= 0 -> "Enter a valid weight per unit"
                        rate <= 0 -> "Enter a valid selling rate"
                        totalAmount <= 0 ->
                            "Sale amount must be greater than zero"
                        received < 0 ->
                            "Received amount cannot be negative"
                        received > totalAmount ->
                            "Received amount cannot exceed total amount"
                        quantityShortage -> "Insufficient quantity stock"
                        weightShortage -> "Insufficient weight stock"
                        else -> ""
                    }

                    if (validationError.isBlank()) {
                        val sale = Sale(
                            id = existingSale?.id ?: 0L,
                            saleNumber = existingSale?.saleNumber
                                ?: (
                                        "SAL-" +
                                                UUID.randomUUID()
                                                    .toString()
                                                    .substring(0, 8)
                                                    .uppercase()
                                        ),
                            customerId = customerId,
                            customerName = selectedCustomer?.partyName
                                ?: existingSale?.customerName.orEmpty(),
                            productId = productId,
                            productName = selectedProduct?.productName
                                ?: existingSale?.productName.orEmpty(),
                            quantity = qty,
                            quantityUnit = selectedProduct?.quantityUnit
                                ?: existingSale?.quantityUnit
                                ?: "Bags",
                            weightPerUnitKg = weight,
                            totalWeightKg = totalWeight,
                            rateUnit = rateUnit,
                            saleRate = rate,
                            totalAmount = totalAmount,
                            amountReceived = received,
                            pendingAmount = pendingAmount,
                            paymentMode = paymentMode,
                            saleDate = existingSale?.saleDate
                                ?: System.currentTimeMillis(),
                            notes = notes,
                            createdAt = existingSale?.createdAt
                                ?: System.currentTimeMillis()
                        )

                        onSave(sale)
                    }
                }
            ) {
                if (isSaving) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp
                    )
                } else {
                    Text(if (existingSale == null) "SAVE" else "UPDATE")
                }
            }
        },
        dismissButton = {
            TextButton(
                enabled = !isSaving,
                onClick = onDismiss
            ) {
                Text("CANCEL")
            }
        }
    )
}

@Composable
private fun SearchableSelectionField(
    label: String,
    selectedText: String,
    options: List<Pair<Long, String>>,
    onSelect: (Long) -> Unit
) {
    var showDialog by remember { mutableStateOf(false) }

    OutlinedTextField(
        value = selectedText,
        onValueChange = {},
        readOnly = true,
        label = { Text(label) },
        placeholder = { Text("Tap to search and select") },
        trailingIcon = { Text("▼") },
        modifier = Modifier
            .fillMaxWidth()
            .clickable { showDialog = true }
    )

    if (showDialog) {
        SearchablePickerDialog(
            title = label,
            options = options,
            onDismiss = { showDialog = false },
            onSelect = {
                onSelect(it)
                showDialog = false
            }
        )
    }
}

@Composable
private fun SearchablePickerDialog(
    title: String,
    options: List<Pair<Long, String>>,
    onDismiss: () -> Unit,
    onSelect: (Long) -> Unit
) {
    var searchText by remember { mutableStateOf("") }

    val filteredOptions = options.filter {
        it.second.contains(searchText, ignoreCase = true)
    }

    Dialog(onDismissRequest = onDismiss) {
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 560.dp),
            shape = RoundedCornerShape(16.dp)
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text(
                    title,
                    fontSize = 19.sp,
                    fontWeight = FontWeight.Bold
                )

                Spacer(modifier = Modifier.height(12.dp))

                OutlinedTextField(
                    value = searchText,
                    onValueChange = { searchText = it },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Search by name or code") },
                    singleLine = true
                )

                Spacer(modifier = Modifier.height(10.dp))

                if (filteredOptions.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(120.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            if (options.isEmpty()) {
                                "No active records found."
                            } else {
                                "No matching records found."
                            },
                            color = Color.Gray
                        )
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier.weight(1f, fill = false)
                    ) {
                        items(
                            items = filteredOptions,
                            key = { it.first }
                        ) { option ->
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        onSelect(option.first)
                                    }
                                    .padding(vertical = 12.dp)
                            ) {
                                Text(
                                    option.second,
                                    fontWeight = FontWeight.Medium
                                )
                            }

                            HorizontalDivider()
                        }
                    }
                }

                Spacer(modifier = Modifier.height(8.dp))

                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier.align(Alignment.End)
                ) {
                    Text("CLOSE")
                }
            }
        }
    }
}

@Composable
private fun SimpleSelectionDropdown(
    label: String,
    selected: String,
    options: List<String>,
    onSelect: (String) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }

    Box(modifier = Modifier.fillMaxWidth()) {
        OutlinedTextField(
            value = selected,
            onValueChange = {},
            readOnly = true,
            label = { Text(label) },
            trailingIcon = { Text("▼") },
            modifier = Modifier
                .fillMaxWidth()
                .clickable { expanded = true }
        )

        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false }
        ) {
            options.forEach { option ->
                DropdownMenuItem(
                    text = { Text(option) },
                    onClick = {
                        onSelect(option)
                        expanded = false
                    }
                )
            }
        }
    }
}
