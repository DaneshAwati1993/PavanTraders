
package com.example.pavantraders.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.Alignment
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.pavantraders.data.database.AppDatabase
import com.example.pavantraders.data.database.Product
import com.example.pavantraders.data.repository.ProductRepository
import kotlinx.coroutines.launch

@Composable
fun ProductMasterScreen() {

    val context = LocalContext.current

    val dao = remember {
        AppDatabase.getDatabase(context).productDao()
    }

    val repository = remember {
        ProductRepository(dao)
    }

    val products by repository.getAllProducts()
        .collectAsStateWithLifecycle(initialValue = emptyList())

    val scope = rememberCoroutineScope()

    var search by remember {
        mutableStateOf("")
    }

    var showDialog by remember {
        mutableStateOf(false)
    }

    var editingProduct by remember {
        mutableStateOf<Product?>(null)
    }

    var message by remember {
        mutableStateOf<String?>(null)
    }

    val filteredProducts = products.filter {
        it.productName.contains(search, ignoreCase = true) ||
                it.productCode.contains(search, ignoreCase = true)
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp)
    ) {

        Text(
            text = "Product Master",
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold
        )

        Spacer(Modifier.height(12.dp))

        OutlinedTextField(
            value = search,
            onValueChange = { search = it },
            label = { Text("Search products") },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true
        )

        Spacer(Modifier.height(12.dp))

        Button(
            onClick = {
                editingProduct = null
                showDialog = true
            },
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("+ Add New Product")
        }

        Spacer(Modifier.height(12.dp))

        Text(
            text = "Total products: ${products.size}",
            style = MaterialTheme.typography.bodyLarge
        )

        Spacer(Modifier.height(8.dp))

        LazyColumn(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {

            items(filteredProducts, key = { it.id }) { product ->

                Card(
                    modifier = Modifier.fillMaxWidth()
                ) {

                    Column(
                        modifier = Modifier.padding(12.dp)
                    ) {

                        Text(
                            text = product.productName,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold
                        )

                        Text("Code: ${product.productCode}")
                        Text("Category: ${product.category}")

                        Text(
                            "Opening stock: ${product.openingQuantity} ${product.quantityUnit}"
                        )

                        Text(
                            "Opening weight: ${product.openingWeightKg} KG"
                        )

                        Text(
                            "Minimum quantity: ${
                                if (product.quantityEnabled)
                                    product.minimumStockQuantity
                                else
                                    "Not tracked"
                            } ${product.quantityUnit}"
                        )

                        Text(
                            "Minimum weight: ${
                                if (product.weightEnabled)
                                    product.minimumStockWeightKg
                                else
                                    "Not tracked"
                            } KG"
                        )

                        Text(
                            text = if (product.isActive)
                                "Active"
                            else
                                "Inactive",
                            color = if (product.isActive)
                                MaterialTheme.colorScheme.primary
                            else
                                MaterialTheme.colorScheme.error
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End
                        ) {

                            TextButton(
                                onClick = {
                                    editingProduct = product
                                    showDialog = true
                                }
                            ) {
                                Text("Edit")
                            }

                            TextButton(
                                onClick = {
                                    scope.launch {
                                        try {
                                            repository.setProductStatus(
                                                product.id,
                                                !product.isActive
                                            )

                                            message =
                                                if (product.isActive)
                                                    "Product deactivated"
                                                else
                                                    "Product activated"

                                        } catch (e: Exception) {
                                            message = e.message
                                                ?: "Unable to update product"
                                        }
                                    }
                                }
                            ) {
                                Text(
                                    if (product.isActive)
                                        "Deactivate"
                                    else
                                        "Activate"
                                )
                            }
                        }
                    }
                }
            }

            if (filteredProducts.isEmpty()) {
                item {
                    Text(
                        text = "No products found",
                        modifier = Modifier.padding(16.dp),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }

    if (showDialog) {

        ProductFormDialog(
            existingProduct = editingProduct,

            onDismiss = {
                showDialog = false
            },

            onSave = { product ->

                scope.launch {
                    try {

                        if (product.id == 0L) {
                            repository.addProduct(product)
                            message = "Product added successfully"
                        } else {
                            repository.updateProduct(product)
                            message = "Product updated successfully"
                        }

                        showDialog = false

                    } catch (e: Exception) {

                        message = e.message
                            ?: "Unable to save product"
                    }
                }
            }
        )
    }

    message?.let { currentMessage ->

        AlertDialog(
            onDismissRequest = {
                message = null
            },

            confirmButton = {
                TextButton(
                    onClick = {
                        message = null
                    }
                ) {
                    Text("OK")
                }
            },

            title = {
                Text("PAVAN TRADER'S")
            },

            text = {
                Text(currentMessage)
            }
        )
    }
}

@Composable
private fun ProductFormDialog(
    existingProduct: Product?,
    onDismiss: () -> Unit,
    onSave: (Product) -> Unit
) {

    var productCode by remember(existingProduct) {
        mutableStateOf(existingProduct?.productCode ?: "")
    }

    var name by remember(existingProduct) {
        mutableStateOf(existingProduct?.productName ?: "")
    }

    var category by remember(existingProduct) {
        mutableStateOf(existingProduct?.category ?: "Grains")
    }

    var quantityUnit by remember(existingProduct) {
        mutableStateOf(existingProduct?.quantityUnit ?: "Bags")
    }

    var weight by remember(existingProduct) {
        mutableStateOf(
            existingProduct?.openingWeightKg?.toString() ?: ""
        )
    }

    var quantity by remember(existingProduct) {
        mutableStateOf(
            existingProduct?.openingQuantity?.toString() ?: ""
        )
    }

    var unitWeight by remember(existingProduct) {
        mutableStateOf(
            existingProduct?.defaultUnitWeightKg?.toString() ?: ""
        )
    }

    var quantityEnabled by remember(existingProduct) {
        mutableStateOf(existingProduct?.quantityEnabled ?: true)
    }

    var weightEnabled by remember(existingProduct) {
        mutableStateOf(existingProduct?.weightEnabled ?: true)
    }

    // Product-wise minimum stock settings

    var minimumQuantity by remember(existingProduct) {
        mutableStateOf(
            existingProduct?.minimumStockQuantity?.toString() ?: "0"
        )
    }

    var minimumWeight by remember(existingProduct) {
        mutableStateOf(
            existingProduct?.minimumStockWeightKg?.toString() ?: "0"
        )
    }

    var errorMessage by remember {
        mutableStateOf("")
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false
        )
    ) {

        Card(
            modifier = Modifier
                .fillMaxWidth(0.95f)
                .heightIn(max = 700.dp),
            shape = RoundedCornerShape(16.dp)
        ) {

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp)
            ) {

                Text(
                    text = if (existingProduct == null)
                        "Add Product"
                    else
                        "Edit Product",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )

                Spacer(Modifier.height(12.dp))

                Column(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {

                    OutlinedTextField(
                        value = productCode,
                        onValueChange = {
                            productCode = it.uppercase()
                            errorMessage = ""
                        },
                        label = { Text("Product Code") },
                        placeholder = { Text("Example: WHT001") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        enabled = existingProduct == null
                    )

                    OutlinedTextField(
                        value = name,
                        onValueChange = {
                            name = it
                            errorMessage = ""
                        },
                        label = { Text("Product Name") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true
                    )

                    OutlinedTextField(
                        value = category,
                        onValueChange = { category = it },
                        label = { Text("Category") },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true
                    )

                    HorizontalDivider()

                    Text(
                        "Quantity Configuration",
                        fontWeight = FontWeight.Bold
                    )

                    Row(
                        verticalAlignment = Alignment.CenterVertically
                    ) {

                        Checkbox(
                            checked = quantityEnabled,
                            onCheckedChange = {
                                quantityEnabled = it
                            }
                        )

                        Text("Track Quantity")
                    }

                    if (quantityEnabled) {

                        OutlinedTextField(
                            value = quantity,
                            onValueChange = { quantity = it },
                            label = { Text("Opening Quantity") },
                            placeholder = { Text("Enter quantity") },
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Decimal
                            ),
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true
                        )

                        OutlinedTextField(
                            value = quantityUnit,
                            onValueChange = { quantityUnit = it },
                            label = {
                                Text("Quantity Unit (Bags, Pieces, etc.)")
                            },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true
                        )

                        HorizontalDivider()

                        Text(
                            "Minimum Stock Quantity",
                            fontWeight = FontWeight.Bold
                        )

                        OutlinedTextField(
                            value = minimumQuantity,
                            onValueChange = {
                                minimumQuantity = it
                                errorMessage = ""
                            },
                            label = {
                                Text("Minimum Quantity (${quantityUnit.ifBlank { "Units" }})")
                            },
                            placeholder = {
                                Text("Example: 10")
                            },
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Decimal
                            ),
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true
                        )

                        Text(
                            "Alert when available quantity falls below this value.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    HorizontalDivider()

                    Text(
                        "Weight Configuration",
                        fontWeight = FontWeight.Bold
                    )

                    Row(
                        verticalAlignment = Alignment.CenterVertically
                    ) {

                        Checkbox(
                            checked = weightEnabled,
                            onCheckedChange = {
                                weightEnabled = it
                            }
                        )

                        Text("Track Weight")
                    }

                    if (weightEnabled) {

                        OutlinedTextField(
                            value = weight,
                            onValueChange = { weight = it },
                            label = { Text("Opening Weight in KG") },
                            placeholder = { Text("Enter weight") },
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Decimal
                            ),
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true
                        )

                        OutlinedTextField(
                            value = unitWeight,
                            onValueChange = { unitWeight = it },
                            label = {
                                Text("Default Weight Per Unit (KG)")
                            },
                            placeholder = { Text("Enter unit weight") },
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Decimal
                            ),
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true
                        )

                        HorizontalDivider()

                        Text(
                            "Minimum Stock Weight",
                            fontWeight = FontWeight.Bold
                        )

                        OutlinedTextField(
                            value = minimumWeight,
                            onValueChange = {
                                minimumWeight = it
                                errorMessage = ""
                            },
                            label = {
                                Text("Minimum Weight (KG)")
                            },
                            placeholder = {
                                Text("Example: 500")
                            },
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Decimal
                            ),
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true
                        )

                        Text(
                            "Alert when available weight falls below this value.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    if (errorMessage.isNotBlank()) {
                        Text(
                            text = errorMessage,
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }

                    Spacer(Modifier.height(8.dp))
                }

                HorizontalDivider()

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 12.dp),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically
                ) {

                    TextButton(
                        onClick = onDismiss
                    ) {
                        Text("Cancel")
                    }

                    Spacer(Modifier.width(8.dp))

                    Button(
                        onClick = {

                            val code = productCode.trim().uppercase()

                            val q = if (quantity.isBlank()) {
                                0.0
                            } else {
                                quantity.toDoubleOrNull()
                            }

                            val w = if (weight.isBlank()) {
                                0.0
                            } else {
                                weight.toDoubleOrNull()
                            }

                            val uw = if (unitWeight.isBlank()) {
                                0.0
                            } else {
                                unitWeight.toDoubleOrNull()
                            }

                            val minQ = if (minimumQuantity.isBlank()) {
                                0.0
                            } else {
                                minimumQuantity.toDoubleOrNull()
                            }

                            val minW = if (minimumWeight.isBlank()) {
                                0.0
                            } else {
                                minimumWeight.toDoubleOrNull()
                            }

                            errorMessage = when {

                                code.isBlank() ->
                                    "Product code is required"

                                name.isBlank() ->
                                    "Product name is required"

                                q == null ->
                                    "Enter a valid opening quantity"

                                w == null ->
                                    "Enter a valid opening weight"

                                uw == null ->
                                    "Enter a valid default unit weight"

                                minQ == null ->
                                    "Enter a valid minimum quantity"

                                minW == null ->
                                    "Enter a valid minimum weight"

                                q < 0 ->
                                    "Quantity cannot be negative"

                                w < 0 ->
                                    "Weight cannot be negative"

                                uw < 0 ->
                                    "Unit weight cannot be negative"

                                minQ < 0 ->
                                    "Minimum quantity cannot be negative"

                                minW < 0 ->
                                    "Minimum weight cannot be negative"

                                else -> ""
                            }

                            if (errorMessage.isBlank()) {

                                onSave(
                                    Product(
                                        id = existingProduct?.id ?: 0,

                                        productCode = if (
                                            existingProduct == null
                                        ) {
                                            code
                                        } else {
                                            existingProduct.productCode
                                        },

                                        productName = name.trim(),

                                        category = category.trim()
                                            .ifBlank { "General" },

                                        quantityEnabled = quantityEnabled,

                                        quantityUnit = quantityUnit.trim()
                                            .ifBlank { "Bags" },

                                        weightEnabled = weightEnabled,

                                        weightUnit = "KG",

                                        defaultUnitWeightKg =
                                            if (weightEnabled) uw ?: 0.0
                                            else 0.0,

                                        openingQuantity =
                                            if (quantityEnabled) q ?: 0.0
                                            else 0.0,

                                        openingWeightKg =
                                            if (weightEnabled) w ?: 0.0
                                            else 0.0,

                                        minimumStockQuantity =
                                            if (quantityEnabled) minQ ?: 0.0
                                            else 0.0,

                                        minimumStockWeightKg =
                                            if (weightEnabled) minW ?: 0.0
                                            else 0.0,

                                        isActive =
                                            existingProduct?.isActive ?: true,

                                        createdAt =
                                            existingProduct?.createdAt
                                                ?: System.currentTimeMillis()
                                    )
                                )
                            }
                        }
                    ) {
                        Text("Save Product")
                    }
                }
            }
        }
    }
}
