
package com.example.pavantraders.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.Alignment
import com.example.pavantraders.data.database.AppDatabase
import com.example.pavantraders.data.database.Party
import com.example.pavantraders.data.database.Product
import com.example.pavantraders.data.database.Purchase
import com.example.pavantraders.data.repository.PartyRepository
import com.example.pavantraders.data.repository.ProductRepository
import com.example.pavantraders.data.repository.PurchaseRepository
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

@Composable
fun PurchaseManagementScreen(
    onBack: () -> Unit = {}
) {
    val context = LocalContext.current

    val database = remember {
        AppDatabase.getDatabase(context)
    }

    val purchaseRepository = remember {
        PurchaseRepository(database.purchaseDao())
    }

    val productRepository = remember {
        ProductRepository(database.productDao())
    }

    val partyRepository = remember {
        PartyRepository(database.partyDao())
    }

    val purchases by purchaseRepository
        .getAllPurchases()
        .collectAsState(initial = emptyList())

    val products by productRepository
        .getActiveProducts()
        .collectAsState(initial = emptyList())

    val suppliers by partyRepository
        .getActivePartiesByType("SUPPLIER")
        .collectAsState(initial = emptyList())

    val scope = rememberCoroutineScope()

    var showForm by remember { mutableStateOf(false) }
    var showSupplierPicker by remember { mutableStateOf(false) }
    var showProductPicker by remember { mutableStateOf(false) }

    var editingPurchase by remember {
        mutableStateOf<Purchase?>(null)
    }

    var selectedSupplier by remember {
        mutableStateOf<Party?>(null)
    }

    var selectedProduct by remember {
        mutableStateOf<Product?>(null)
    }

    var quantity by remember { mutableStateOf("") }
    var weightPerUnit by remember { mutableStateOf("") }
    var purchaseRate by remember { mutableStateOf("") }
    var amountPaid by remember { mutableStateOf("") }
    var paymentMode by remember { mutableStateOf("CASH") }
    var notes by remember { mutableStateOf("") }

    var errorMessage by remember { mutableStateOf("") }
    var successMessage by remember { mutableStateOf("") }
    var isSaving by remember { mutableStateOf(false) }

    var deletingPurchase by remember {
        mutableStateOf<Purchase?>(null)
    }

    val qtyValue = quantity.toDoubleOrNull() ?: 0.0
    val weightValue = weightPerUnit.toDoubleOrNull() ?: 0.0
    val rateValue = purchaseRate.toDoubleOrNull() ?: 0.0
    val paidValue = amountPaid.toDoubleOrNull() ?: 0.0

    val calculatedWeight = qtyValue * weightValue
    val calculatedTotal = qtyValue * rateValue
    val calculatedPending = calculatedTotal - paidValue

    fun clearForm() {
        editingPurchase = null
        selectedSupplier = null
        selectedProduct = null
        quantity = ""
        weightPerUnit = ""
        purchaseRate = ""
        amountPaid = ""
        paymentMode = "CASH"
        notes = ""
        errorMessage = ""
    }

    fun openNewPurchase() {
        if (isSaving) return

        clearForm()
        showForm = true
    }

    fun openEditPurchase(purchase: Purchase) {
        if (isSaving) return

        editingPurchase = purchase

        selectedSupplier = suppliers.find {
            it.id == purchase.supplierId
        } ?: Party(
            id = purchase.supplierId,
            partyName = purchase.supplierName,
            partyType = "SUPPLIER"
        )

        selectedProduct = products.find {
            it.id == purchase.productId
        } ?: Product(
            id = purchase.productId,
            productName = purchase.productName
        )

        quantity = purchase.quantity.toString()
        weightPerUnit = purchase.weightPerUnitKg.toString()
        purchaseRate = purchase.purchaseRate.toString()
        amountPaid = purchase.amountPaid.toString()
        paymentMode = purchase.paymentMode
        notes = purchase.notes

        errorMessage = ""
        showForm = true
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp)
    ) {

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column {
                Text(
                    "Purchase Management",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )

                Text(
                    "PAVAN TRADER'S",
                    style = MaterialTheme.typography.bodySmall
                )
            }

            TextButton(
                onClick = onBack,
                enabled = !isSaving
            ) {
                Text("Back")
            }
        }

        Spacer(modifier = Modifier.height(12.dp))

        Button(
            onClick = { openNewPurchase() },
            modifier = Modifier.fillMaxWidth(),
            enabled = !isSaving
        ) {
            Text("+ New Purchase")
        }

        Spacer(modifier = Modifier.height(12.dp))

        Card(
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(14.dp)
            ) {
                Text(
                    "Purchase Summary",
                    fontWeight = FontWeight.Bold
                )

                Spacer(modifier = Modifier.height(8.dp))

                Text("Total purchase entries: ${purchases.size}")

                Text(
                    "Total purchase value: ₹${
                        String.format(
                            Locale.getDefault(),
                            "%.2f",
                            purchases.sumOf { it.totalAmount }
                        )
                    }"
                )

                Text(
                    "Total paid: ₹${
                        String.format(
                            Locale.getDefault(),
                            "%.2f",
                            purchases.sumOf { it.amountPaid }
                        )
                    }"
                )

                Text(
                    "Total pending: ₹${
                        String.format(
                            Locale.getDefault(),
                            "%.2f",
                            purchases.sumOf { it.pendingAmount }
                        )
                    }",
                    fontWeight = FontWeight.Bold
                )
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        Text(
            "Purchase History",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold
        )

        Spacer(modifier = Modifier.height(8.dp))

        if (purchases.isEmpty()) {

            Text(
                "No purchase entries available. Tap New Purchase to add your first entry."
            )

        } else {

            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {

                items(
                    purchases,
                    key = { it.id }
                ) { purchase ->

                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable(
                                enabled = !isSaving
                            ) {
                                openEditPurchase(purchase)
                            }
                    ) {

                        Column(
                            modifier = Modifier.padding(12.dp)
                        ) {

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {

                                Text(
                                    purchase.purchaseNumber,
                                    fontWeight = FontWeight.Bold
                                )

                                Text(
                                    formatPurchaseDate(
                                        purchase.purchaseDate
                                    ),
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }

                            Text("Supplier: ${purchase.supplierName}")
                            Text("Product: ${purchase.productName}")

                            Text(
                                "Quantity: ${purchase.quantity} ${purchase.quantityUnit}"
                            )

                            Text(
                                "Weight: %.2f KG".format(
                                    purchase.totalWeightKg
                                )
                            )

                            Text(
                                "Rate per unit: ₹%.2f".format(
                                    purchase.purchaseRate
                                )
                            )

                            HorizontalDivider(
                                modifier = Modifier.padding(vertical = 6.dp)
                            )

                            Text(
                                "Total: ₹%.2f".format(purchase.totalAmount)
                            )

                            Text(
                                "Paid: ₹%.2f".format(purchase.amountPaid)
                            )

                            Text(
                                "Pending: ₹%.2f".format(
                                    purchase.pendingAmount
                                ),
                                fontWeight = FontWeight.Bold,
                                color = if (purchase.pendingAmount > 0)
                                    MaterialTheme.colorScheme.error
                                else
                                    MaterialTheme.colorScheme.primary
                            )

                            Text(
                                "Payment: ${purchase.paymentMode}",
                                style = MaterialTheme.typography.bodySmall
                            )

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    "Tap this entry to edit",
                                    style = MaterialTheme.typography.labelSmall
                                )

                                TextButton(
                                    enabled = !isSaving,
                                    onClick = {
                                        deletingPurchase = purchase
                                    }
                                ) {
                                    Text(
                                        "DELETE",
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

    // PURCHASE ENTRY / EDIT DIALOG

    if (showForm) {

        AlertDialog(
            onDismissRequest = {
                if (!isSaving) {
                    showForm = false
                    clearForm()
                }
            },

            title = {
                Text(
                    if (editingPurchase == null)
                        "New Purchase Entry"
                    else
                        "Edit Purchase Entry"
                )
            },

            text = {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 520.dp)
                        .verticalScroll(rememberScrollState()),

                    verticalArrangement = Arrangement.spacedBy(9.dp)
                ) {

                    OutlinedButton(
                        onClick = {
                            showSupplierPicker = true
                        },
                        modifier = Modifier.fillMaxWidth(),
                        enabled = !isSaving
                    ) {
                        Text(
                            selectedSupplier?.partyName
                                ?: "Select Supplier *"
                        )
                    }

                    OutlinedButton(
                        onClick = {
                            showProductPicker = true
                        },
                        modifier = Modifier.fillMaxWidth(),
                        enabled = !isSaving
                    ) {
                        Text(
                            selectedProduct?.productName
                                ?: "Select Product *"
                        )
                    }

                    OutlinedTextField(
                        value = quantity,
                        onValueChange = {
                            quantity = it
                            errorMessage = ""
                        },
                        label = {
                            Text("Quantity (Bags / Pieces) *")
                        },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        enabled = !isSaving
                    )

                    OutlinedTextField(
                        value = weightPerUnit,
                        onValueChange = {
                            weightPerUnit = it
                            errorMessage = ""
                        },
                        label = {
                            Text("Weight per unit (KG)")
                        },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        enabled = !isSaving
                    )

                    Text(
                        "Total Weight: %.2f KG".format(
                            calculatedWeight
                        ),
                        fontWeight = FontWeight.SemiBold
                    )

                    OutlinedTextField(
                        value = purchaseRate,
                        onValueChange = {
                            purchaseRate = it
                            errorMessage = ""
                        },
                        label = {
                            Text("Purchase rate per unit (₹) *")
                        },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        enabled = !isSaving
                    )

                    Text(
                        "Total Purchase Amount: ₹%.2f".format(
                            calculatedTotal
                        ),
                        fontWeight = FontWeight.Bold
                    )

                    OutlinedTextField(
                        value = amountPaid,
                        onValueChange = {
                            amountPaid = it
                            errorMessage = ""
                        },
                        label = {
                            Text("Amount Paid (₹)")
                        },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        enabled = !isSaving
                    )

                    Text(
                        "Remaining Pending: ₹%.2f".format(
                            calculatedPending
                        ),
                        fontWeight = FontWeight.Bold,
                        color = if (calculatedPending > 0)
                            MaterialTheme.colorScheme.error
                        else
                            MaterialTheme.colorScheme.primary
                    )

                    Text(
                        "Payment Mode",
                        fontWeight = FontWeight.SemiBold
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {

                        listOf(
                            "CASH",
                            "CREDIT",
                            "UPI"
                        ).forEach { mode ->

                            FilterChip(
                                selected = paymentMode == mode,
                                onClick = {
                                    paymentMode = mode
                                },
                                label = {
                                    Text(mode)
                                },
                                enabled = !isSaving
                            )
                        }
                    }

                    OutlinedTextField(
                        value = notes,
                        onValueChange = {
                            notes = it
                        },
                        label = {
                            Text("Notes / Details")
                        },
                        modifier = Modifier.fillMaxWidth(),
                        minLines = 2,
                        enabled = !isSaving
                    )

                    if (errorMessage.isNotBlank()) {

                        Text(
                            errorMessage,
                            color = MaterialTheme.colorScheme.error,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            },

            confirmButton = {

                Button(
                    enabled = !isSaving,
                    onClick = {

                        errorMessage = ""

                        val qty = quantity.toDoubleOrNull()
                        val weight =
                            weightPerUnit.toDoubleOrNull() ?: 0.0
                        val rate = purchaseRate.toDoubleOrNull()
                        val paid =
                            amountPaid.toDoubleOrNull() ?: 0.0

                        when {

                            selectedSupplier == null -> {
                                errorMessage =
                                    "Please select a supplier."
                            }

                            selectedProduct == null -> {
                                errorMessage =
                                    "Please select a product."
                            }

                            qty == null || qty <= 0 -> {
                                errorMessage =
                                    "Enter a valid quantity."
                            }

                            weight < 0 -> {
                                errorMessage =
                                    "Weight cannot be negative."
                            }

                            rate == null || rate < 0 -> {
                                errorMessage =
                                    "Enter a valid purchase rate."
                            }

                            paid < 0 -> {
                                errorMessage =
                                    "Amount paid cannot be negative."
                            }

                            qty * rate < paid -> {
                                errorMessage =
                                    "Amount paid cannot exceed total amount."
                            }

                            else -> {

                                val supplier = selectedSupplier!!
                                val product = selectedProduct!!
                                val total = qty * rate

                                val purchase = Purchase(
                                    id = editingPurchase?.id ?: 0,

                                    purchaseNumber =
                                        editingPurchase?.purchaseNumber
                                            ?: (
                                                    "PUR-" +
                                                            UUID.randomUUID()
                                                                .toString()
                                                                .substring(0, 8)
                                                                .uppercase()
                                                    ),

                                    supplierId = supplier.id,
                                    supplierName = supplier.partyName,

                                    productId = product.id,
                                    productName = product.productName,

                                    quantity = qty,
                                    quantityUnit = product.quantityUnit,

                                    weightPerUnitKg = weight,
                                    totalWeightKg = qty * weight,

                                    purchaseRate = rate,
                                    totalAmount = total,
                                    amountPaid = paid,
                                    pendingAmount = total - paid,

                                    paymentMode = paymentMode,

                                    purchaseDate =
                                        editingPurchase?.purchaseDate
                                            ?: System.currentTimeMillis(),

                                    notes = notes
                                )

                                if (!isSaving) {

                                    scope.launch {

                                        isSaving = true

                                        try {

                                            if (editingPurchase == null) {

                                                purchaseRepository.addPurchase(
                                                    purchase
                                                )

                                            } else {

                                                purchaseRepository.updatePurchase(
                                                    purchase
                                                )
                                            }

                                            showForm = false
                                            clearForm()

                                            successMessage =
                                                if (purchase.id == 0L) {
                                                    "Purchase saved successfully. Inventory updated."
                                                } else {
                                                    "Purchase updated successfully. Inventory corrected."
                                                }

                                        } catch (e: Exception) {

                                            errorMessage =
                                                e.message
                                                    ?: "Unable to save purchase."

                                        } finally {

                                            isSaving = false
                                        }
                                    }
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
                            if (editingPurchase == null)
                                "SAVE PURCHASE"
                            else
                                "UPDATE PURCHASE"
                        )
                    }
                }
            },

            dismissButton = {

                TextButton(
                    onClick = {
                        if (!isSaving) {
                            showForm = false
                            clearForm()
                        }
                    },
                    enabled = !isSaving
                ) {
                    Text("CANCEL")
                }
            }
        )
    }

    // SUPPLIER PICKER

    if (showSupplierPicker) {

        AlertDialog(
            onDismissRequest = {
                showSupplierPicker = false
            },

            title = {
                Text("Select Supplier")
            },

            text = {

                if (suppliers.isEmpty()) {

                    Text(
                        "No active suppliers found. Add a supplier first."
                    )

                } else {

                    LazyColumn(
                        modifier = Modifier.heightIn(max = 350.dp)
                    ) {

                        items(
                            suppliers,
                            key = { it.id }
                        ) { supplier ->

                            Text(
                                text = supplier.partyName,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable(
                                        enabled = !isSaving
                                    ) {
                                        selectedSupplier = supplier
                                        showSupplierPicker = false
                                    }
                                    .padding(12.dp)
                            )

                            HorizontalDivider()
                        }
                    }
                }
            },

            confirmButton = {

                TextButton(
                    onClick = {
                        showSupplierPicker = false
                    }
                ) {
                    Text("CLOSE")
                }
            }
        )
    }

    // PRODUCT PICKER

    if (showProductPicker) {

        AlertDialog(
            onDismissRequest = {
                showProductPicker = false
            },

            title = {
                Text("Select Product")
            },

            text = {

                if (products.isEmpty()) {

                    Text(
                        "No active products found. Add a product first."
                    )

                } else {

                    LazyColumn(
                        modifier = Modifier.heightIn(max = 350.dp)
                    ) {

                        items(
                            products,
                            key = { it.id }
                        ) { product ->

                            Text(
                                text = product.productName,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable(
                                        enabled = !isSaving
                                    ) {

                                        selectedProduct = product

                                        weightPerUnit =
                                            product.defaultUnitWeightKg.toString()

                                        showProductPicker = false
                                        errorMessage = ""
                                    }
                                    .padding(12.dp)
                            )

                            HorizontalDivider()
                        }
                    }
                }
            },

            confirmButton = {

                TextButton(
                    onClick = {
                        showProductPicker = false
                    }
                ) {
                    Text("CLOSE")
                }
            }
        )
    }

    // PURCHASE DELETE CONFIRMATION

    deletingPurchase?.let { purchaseToDelete ->

        AlertDialog(
            onDismissRequest = {
                if (!isSaving) {
                    deletingPurchase = null
                }
            },

            title = {
                Text("Delete Purchase?")
            },

            text = {
                Text(
                    "Delete purchase ${purchaseToDelete.purchaseNumber}? " +
                            "The linked supplier ledger entry will be removed and stock will be reversed. " +
                            "If that stock has already been used, deletion will be blocked to protect inventory."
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

                                    purchaseRepository.deletePurchase(
                                        purchaseToDelete.id
                                    )

                                    deletingPurchase = null

                                    successMessage =
                                        "Purchase deleted. Stock and supplier ledger were adjusted."

                                } catch (e: Exception) {

                                    deletingPurchase = null

                                    errorMessage =
                                        e.message
                                            ?: "Unable to delete purchase."

                                } finally {

                                    isSaving = false
                                }
                            }
                        }
                    }
                ) {

                    if (isSaving) {

                        CircularProgressIndicator(
                            modifier = Modifier.size(16.dp),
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
                    onClick = {
                        deletingPurchase = null
                    }
                ) {
                    Text("CANCEL")
                }
            }
        )
    }

    // SUCCESS MESSAGE

    if (successMessage.isNotBlank()) {

        AlertDialog(
            onDismissRequest = {
                successMessage = ""
            },

            title = {
                Text("Success")
            },

            text = {
                Text(successMessage)
            },

            confirmButton = {

                TextButton(
                    onClick = {
                        successMessage = ""
                    }
                ) {
                    Text("OK")
                }
            }
        )
    }
}

private fun formatPurchaseDate(timestamp: Long): String {

    return SimpleDateFormat(
        "dd-MM-yyyy",
        Locale.getDefault()
    ).format(Date(timestamp))
}