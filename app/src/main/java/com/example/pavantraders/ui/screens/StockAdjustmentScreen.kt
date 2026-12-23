
package com.example.pavantraders.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.pavantraders.data.database.AppDatabase
import com.example.pavantraders.data.database.Product
import com.example.pavantraders.data.database.ProductStock
import com.example.pavantraders.data.repository.StockAdjustmentRepository
import kotlinx.coroutines.launch
import java.util.Locale

@Composable
fun StockAdjustmentScreen() {

    val context = LocalContext.current

    val database = remember {
        AppDatabase.getDatabase(context)
    }

    val repository = remember {
        StockAdjustmentRepository(
            productDao = database.productDao(),
            stockDao = database.stockDao()
        )
    }

    val products by database.productDao()
        .getActiveProducts()
        .collectAsState(initial = emptyList())

    var selectedProduct by remember {
        mutableStateOf<Product?>(null)
    }

    var productDropdownExpanded by remember {
        mutableStateOf(false)
    }

    var isIncrease by remember {
        mutableStateOf(true)
    }

    var quantityText by remember {
        mutableStateOf("")
    }

    var weightText by remember {
        mutableStateOf("")
    }

    var referenceNumber by remember {
        mutableStateOf("")
    }

    var reason by remember {
        mutableStateOf("")
    }

    var isSaving by remember {
        mutableStateOf(false)
    }

    val snackbarHostState = remember {
        SnackbarHostState()
    }

    val scope = rememberCoroutineScope()

    // Explicit nullable ProductStock state.
    var currentStock by remember {
        mutableStateOf<ProductStock?>(null)
    }

    // Load stock whenever the selected product changes.
    LaunchedEffect(selectedProduct?.id) {
        currentStock = selectedProduct?.let {
            database.stockDao().getStock(it.id)
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {

        Text(
            "Stock Adjustment",
            style = MaterialTheme.typography.headlineSmall,
            fontWeight = FontWeight.Bold
        )

        Text(
            "Manually increase or decrease product stock.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        HorizontalDivider()

        Text(
            "1. Select Product",
            fontWeight = FontWeight.Bold
        )

        Box {

            OutlinedButton(
                onClick = {
                    productDropdownExpanded = true
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    selectedProduct?.let {
                        "${it.productCode} - ${it.productName}"
                    } ?: "Select Product"
                )
            }

            DropdownMenu(
                expanded = productDropdownExpanded,
                onDismissRequest = {
                    productDropdownExpanded = false
                }
            ) {

                products.forEach { product ->

                    DropdownMenuItem(
                        text = {
                            Text(
                                "${product.productCode} - ${product.productName}"
                            )
                        },
                        onClick = {
                            selectedProduct = product
                            quantityText = ""
                            weightText = ""
                            productDropdownExpanded = false
                        }
                    )
                }
            }
        }

        if (selectedProduct != null) {

            Text(
                "Current Stock",
                fontWeight = FontWeight.Bold
            )

            Card(
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp)
                ) {

                    if (selectedProduct!!.quantityEnabled) {
                        Text(
                            "Available Quantity: ${
                                String.format(
                                    Locale.getDefault(),
                                    "%.2f",
                                    currentStock?.availableQuantity ?: 0.0
                                )
                            } ${selectedProduct!!.quantityUnit}"
                        )
                    }

                    if (selectedProduct!!.weightEnabled) {
                        Text(
                            "Available Weight: ${
                                String.format(
                                    Locale.getDefault(),
                                    "%.2f",
                                    currentStock?.availableWeightKg ?: 0.0
                                )
                            } kg"
                        )
                    }
                }
            }

            HorizontalDivider()

            Text(
                "2. Adjustment Type",
                fontWeight = FontWeight.Bold
            )

            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {

                FilterChip(
                    selected = isIncrease,
                    onClick = {
                        isIncrease = true
                    },
                    label = {
                        Text("Increase Stock")
                    }
                )

                FilterChip(
                    selected = !isIncrease,
                    onClick = {
                        isIncrease = false
                    },
                    label = {
                        Text("Decrease Stock")
                    }
                )
            }

            Text(
                "3. Adjustment Details",
                fontWeight = FontWeight.Bold
            )

            if (selectedProduct!!.quantityEnabled) {

                OutlinedTextField(
                    value = quantityText,
                    onValueChange = {
                        quantityText = it
                    },
                    label = {
                        Text(
                            "Quantity (${selectedProduct!!.quantityUnit})"
                        )
                    },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Decimal
                    )
                )
            }

            if (selectedProduct!!.weightEnabled) {

                OutlinedTextField(
                    value = weightText,
                    onValueChange = {
                        weightText = it
                    },
                    label = {
                        Text("Weight (kg)")
                    },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Decimal
                    )
                )
            }

            HorizontalDivider()

            Text(
                "4. Reference Information",
                fontWeight = FontWeight.Bold
            )

            OutlinedTextField(
                value = referenceNumber,
                onValueChange = {
                    referenceNumber = it
                },
                label = {
                    Text("Reference Number")
                },
                placeholder = {
                    Text("Example: ADJ-001")
                },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true
            )

            OutlinedTextField(
                value = reason,
                onValueChange = {
                    reason = it
                },
                label = {
                    Text("Reason for Adjustment")
                },
                placeholder = {
                    Text("Example: Physical stock correction")
                },
                modifier = Modifier.fillMaxWidth(),
                minLines = 2
            )

            Button(
                onClick = {

                    val product = selectedProduct

                    if (product == null) {
                        scope.launch {
                            snackbarHostState.showSnackbar(
                                "Please select a product."
                            )
                        }
                        return@Button
                    }

                    val quantity = if (product.quantityEnabled) {
                        quantityText.toDoubleOrNull()
                    } else {
                        0.0
                    }

                    val weight = if (product.weightEnabled) {
                        weightText.toDoubleOrNull()
                    } else {
                        0.0
                    }

                    if (
                        quantity == null ||
                        weight == null ||
                        !quantity.isFinite() ||
                        !weight.isFinite() ||
                        quantity < 0.0 ||
                        weight < 0.0
                    ) {
                        scope.launch {
                            snackbarHostState.showSnackbar(
                                "Please enter valid non-negative numbers."
                            )
                        }
                        return@Button
                    }

                    if (
                        (product.quantityEnabled && quantity == 0.0) &&
                        (product.weightEnabled && weight == 0.0)
                    ) {
                        scope.launch {
                            snackbarHostState.showSnackbar(
                                "Enter a quantity or weight greater than zero."
                            )
                        }
                        return@Button
                    }

                    if (referenceNumber.isBlank()) {
                        scope.launch {
                            snackbarHostState.showSnackbar(
                                "Please enter a reference number."
                            )
                        }
                        return@Button
                    }

                    if (reason.isBlank()) {
                        scope.launch {
                            snackbarHostState.showSnackbar(
                                "Please enter the reason for adjustment."
                            )
                        }
                        return@Button
                    }

                    isSaving = true

                    scope.launch {

                        try {

                            val result = repository.adjustStock(
                                productId = product.id,
                                quantity = quantity,
                                weightKg = weight,
                                isIncrease = isIncrease,
                                referenceNumber = referenceNumber,
                                reason = reason
                            )

                            snackbarHostState.showSnackbar(
                                result.message
                            )

                            if (result.success) {

                                // Refresh current stock after saving.
                                currentStock =
                                    database.stockDao().getStock(product.id)

                                quantityText = ""
                                weightText = ""
                                referenceNumber = ""
                                reason = ""
                            }

                        } catch (e: Exception) {

                            snackbarHostState.showSnackbar(
                                "Unable to save adjustment: ${
                                    e.localizedMessage ?: "Unknown error"
                                }"
                            )

                        } finally {
                            isSaving = false
                        }
                    }
                },
                modifier = Modifier.fillMaxWidth(),
                enabled = !isSaving
            ) {

                if (isSaving) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        strokeWidth = 2.dp
                    )
                    Spacer(Modifier.width(8.dp))
                    Text("Saving...")
                } else {
                    Text("Save Stock Adjustment")
                }
            }
        }

        SnackbarHost(
            hostState = snackbarHostState
        )
    }
}
