
package com.example.pavantraders.ui.screens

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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.pavantraders.data.database.AppDatabase
import com.example.pavantraders.data.database.Party
import com.example.pavantraders.data.repository.PartyRepository
import kotlinx.coroutines.launch
import java.util.UUID
import java.util.Locale

@Composable
fun PartyManagementScreen(
    partyType: String,
    onBack: () -> Unit = {}
) {
    val context = LocalContext.current

    val database = remember {
        AppDatabase.getDatabase(context)
    }

    val partyDao = remember {
        database.partyDao()
    }

    val repository = remember {
        PartyRepository(partyDao)
    }

    val scope = rememberCoroutineScope()

    var searchText by remember {
        mutableStateOf("")
    }

    var showDialog by remember {
        mutableStateOf(false)
    }

    var selectedParty by remember {
        mutableStateOf<Party?>(null)
    }

    var selectedLedgerCustomer by remember {
        mutableStateOf<Party?>(null)
    }

    var selectedLedgerSupplier by remember {
        mutableStateOf<Party?>(null)
    }

    var message by remember {
        mutableStateOf("")
    }

    val parties by repository.searchParties(
        partyType,
        searchText
    ).collectAsStateWithLifecycle(
        initialValue = emptyList()
    )

    val customerLedgerSummaries by partyDao
        .getCustomerLedgerSummaries()
        .collectAsStateWithLifecycle(
            initialValue = emptyList()
        )

    val supplierLedgerSummaries by partyDao
        .getSupplierLedgerSummaries()
        .collectAsStateWithLifecycle(
            initialValue = emptyList()
        )

    val outstandingByCustomer = remember(customerLedgerSummaries) {
        customerLedgerSummaries.associate {
            it.customerId to it.outstandingBalance
        }
    }

    val outstandingBySupplier = remember(supplierLedgerSummaries) {
        supplierLedgerSummaries.associate {
            it.customerId to it.outstandingBalance
        }
    }

    val isCustomer = partyType == "CUSTOMER"

    val heading = if (isCustomer) {
        "Customer Management"
    } else {
        "Supplier Management"
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(16.dp)
    ) {

        Text(
            text = heading,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold
        )

        Spacer(modifier = Modifier.height(12.dp))

        OutlinedTextField(
            value = searchText,
            onValueChange = {
                searchText = it
            },
            label = {
                Text("Search by name, code or mobile")
            },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true
        )

        Spacer(modifier = Modifier.height(12.dp))

        Button(
            onClick = {
                selectedParty = null
                showDialog = true
            },
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                if (isCustomer) {
                    "+ Add Customer"
                } else {
                    "+ Add Supplier"
                }
            )
        }

        Spacer(modifier = Modifier.height(12.dp))

        Text(
            text = "Total Records: ${parties.size}",
            fontWeight = FontWeight.SemiBold
        )

        Spacer(modifier = Modifier.height(8.dp))

        if (parties.isEmpty()) {

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                Text("No records found. Add a new record.")
            }

        } else {

            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {

                items(
                    items = parties,
                    key = { it.id }
                ) { party ->

                    val balance = if (isCustomer) {
                        outstandingByCustomer[party.id] ?: 0.0
                    } else {
                        outstandingBySupplier[party.id] ?: 0.0
                    }

                    PartyCard(
                        party = party,
                        outstandingBalance = balance,
                        isCustomer = isCustomer,

                        onEdit = {
                            selectedParty = party
                            showDialog = true
                        },

                        onViewLedger = {
                            if (isCustomer) {
                                selectedLedgerCustomer = party
                            } else {
                                selectedLedgerSupplier = party
                            }
                        },

                        onStatusChange = { active ->

                            scope.launch {
                                try {
                                    repository.setPartyStatus(
                                        party.id,
                                        active
                                    )
                                } catch (e: Exception) {
                                    message = e.message
                                        ?: "Operation failed"
                                }
                            }
                        }
                    )
                }
            }
        }
    }

    if (showDialog) {

        PartyFormDialog(
            existingParty = selectedParty,
            partyType = partyType,

            onDismiss = {
                showDialog = false
                selectedParty = null
            },

            onSave = { party ->

                scope.launch {

                    try {

                        if (selectedParty == null) {
                            repository.addParty(party)
                        } else {
                            repository.updateParty(party)
                        }

                        showDialog = false
                        selectedParty = null
                        message = "Saved successfully"

                    } catch (e: Exception) {

                        message = e.message
                            ?: "Unable to save record"
                    }
                }
            }
        )
    }

    selectedLedgerCustomer?.let { customer ->

        CustomerLedgerScreen(
            customer = customer,
            onDismiss = {
                selectedLedgerCustomer = null
            }
        )
    }

    selectedLedgerSupplier?.let { supplier ->

        SupplierLedgerScreen(
            supplier = supplier,
            onDismiss = {
                selectedLedgerSupplier = null
            }
        )
    }

    if (message.isNotBlank()) {

        AlertDialog(
            onDismissRequest = {
                message = ""
            },
            title = {
                Text("PAVAN TRADER'S")
            },
            text = {
                Text(message)
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        message = ""
                    }
                ) {
                    Text("OK")
                }
            }
        )
    }
}

@Composable
private fun PartyCard(
    party: Party,
    outstandingBalance: Double,
    isCustomer: Boolean,
    onEdit: () -> Unit,
    onViewLedger: () -> Unit,
    onStatusChange: (Boolean) -> Unit
) {

    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp)
    ) {

        Column(
            modifier = Modifier.padding(14.dp)
        ) {

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {

                Column(
                    modifier = Modifier.weight(1f)
                ) {

                    Text(
                        text = party.partyName,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )

                    Text("Code: ${party.partyCode}")

                    if (party.mobileNumber.isNotBlank()) {
                        Text("Mobile: ${party.mobileNumber}")
                    }
                }

                Text(
                    text = if (party.isActive) "ACTIVE" else "INACTIVE",
                    color = if (party.isActive) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.error
                    },
                    fontWeight = FontWeight.Bold
                )
            }

            if (party.address.isNotBlank()) {
                Spacer(modifier = Modifier.height(4.dp))
                Text("Address: ${party.address}")
            }

            Text("City: ${party.city}")

            if (party.openingBalance > 0) {

                Text(
                    text = "Opening Balance: ₹${
                        String.format(
                            Locale.getDefault(),
                            "%,.2f",
                            party.openingBalance
                        )
                    } " +
                            if (party.openingBalanceType == "RECEIVABLE") {
                                "(Receivable)"
                            } else {
                                "(Payable)"
                            }
                )
            }

            HorizontalDivider(
                modifier = Modifier.padding(vertical = 8.dp)
            )

            Text(
                text = if (isCustomer) {
                    "Current Outstanding: ₹${
                        String.format(
                            Locale.getDefault(),
                            "%,.2f",
                            kotlin.math.abs(outstandingBalance)
                        )
                    }"
                } else {
                    "Current Supplier Balance: ₹${
                        String.format(
                            Locale.getDefault(),
                            "%,.2f",
                            kotlin.math.abs(outstandingBalance)
                        )
                    }"
                },
                fontWeight = FontWeight.Bold,
                color = if (outstandingBalance > 0.009) {
                    MaterialTheme.colorScheme.error
                } else if (outstandingBalance < -0.009) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.onSurface
                }
            )

            Text(
                text = if (isCustomer) {
                    when {
                        outstandingBalance > 0.009 ->
                            "Receivable from customer"

                        outstandingBalance < -0.009 ->
                            "Payable to customer"

                        else ->
                            "Account settled"
                    }
                } else {
                    when {
                        outstandingBalance > 0.009 ->
                            "Payable to supplier"

                        outstandingBalance < -0.009 ->
                            "Advance available with supplier"

                        else ->
                            "Account settled"
                    }
                },
                style = MaterialTheme.typography.bodySmall
            )

            Spacer(modifier = Modifier.height(10.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {

                TextButton(
                    onClick = onViewLedger
                ) {
                    Text("View Ledger")
                }

                TextButton(
                    onClick = onEdit
                ) {
                    Text("Edit")
                }

                TextButton(
                    onClick = {
                        onStatusChange(!party.isActive)
                    }
                ) {
                    Text(
                        if (party.isActive) {
                            "Deactivate"
                        } else {
                            "Activate"
                        }
                    )
                }
            }
        }
    }
}

@Composable
private fun PartyFormDialog(
    existingParty: Party?,
    partyType: String,
    onDismiss: () -> Unit,
    onSave: (Party) -> Unit
) {

    val isCustomer = partyType == "CUSTOMER"

    var partyCode by remember(existingParty) {
        mutableStateOf(
            existingParty?.partyCode
                ?: "PTY-" + UUID.randomUUID()
                    .toString()
                    .substring(0, 8)
                    .uppercase()
        )
    }

    var partyName by remember(existingParty) {
        mutableStateOf(existingParty?.partyName ?: "")
    }

    var mobile by remember(existingParty) {
        mutableStateOf(existingParty?.mobileNumber ?: "")
    }

    var address by remember(existingParty) {
        mutableStateOf(existingParty?.address ?: "")
    }

    var city by remember(existingParty) {
        mutableStateOf(existingParty?.city ?: "Vijayapur")
    }

    var openingBalance by remember(existingParty) {
        mutableStateOf(
            if (
                existingParty == null ||
                existingParty.openingBalance == 0.0
            ) {
                ""
            } else {
                existingParty.openingBalance.toString()
            }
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
                .heightIn(max = 650.dp),
            shape = RoundedCornerShape(16.dp)
        ) {

            Column(
                modifier = Modifier.padding(16.dp)
            ) {

                Text(
                    text = if (existingParty == null) {
                        if (isCustomer) "Add Customer" else "Add Supplier"
                    } else {
                        if (isCustomer) "Edit Customer" else "Edit Supplier"
                    },
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )

                Spacer(modifier = Modifier.height(12.dp))

                Column(
                    modifier = Modifier
                        .weight(1f, fill = false)
                        .verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {

                    OutlinedTextField(
                        value = partyCode,
                        onValueChange = {},
                        label = {
                            Text("Party Code")
                        },
                        modifier = Modifier.fillMaxWidth(),
                        readOnly = true,
                        singleLine = true
                    )

                    OutlinedTextField(
                        value = partyName,
                        onValueChange = {
                            partyName = it
                        },
                        label = {
                            Text("Name *")
                        },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true
                    )

                    OutlinedTextField(
                        value = mobile,
                        onValueChange = {
                            mobile = it.filter { char ->
                                char.isDigit() || char == '+' || char == ' '
                            }
                        },
                        label = {
                            Text("Mobile Number")
                        },
                        modifier = Modifier.fillMaxWidth(),
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Phone
                        ),
                        singleLine = true
                    )

                    OutlinedTextField(
                        value = address,
                        onValueChange = {
                            address = it
                        },
                        label = {
                            Text("Address")
                        },
                        modifier = Modifier.fillMaxWidth(),
                        minLines = 2
                    )

                    OutlinedTextField(
                        value = city,
                        onValueChange = {
                            city = it
                        },
                        label = {
                            Text("City")
                        },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true
                    )

                    OutlinedTextField(
                        value = openingBalance,
                        onValueChange = {
                            openingBalance = it
                        },
                        label = {
                            Text("Opening Balance (₹)")
                        },
                        modifier = Modifier.fillMaxWidth(),
                        readOnly = existingParty != null,
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Decimal
                        ),
                        singleLine = true
                    )

                    Text(
                        text = when {
                            existingParty != null ->
                                "Opening balance cannot be edited here. Use the ledger to record further adjustments."

                            isCustomer ->
                                "Opening balance represents amount receivable from customer."

                            else ->
                                "Opening balance represents amount payable to supplier. You can record an advance using the supplier ledger after saving."
                        },
                        style = MaterialTheme.typography.bodySmall
                    )

                    if (errorMessage.isNotBlank()) {
                        Text(
                            text = errorMessage,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }

                HorizontalDivider(
                    modifier = Modifier.padding(vertical = 12.dp)
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {

                    OutlinedButton(
                        onClick = onDismiss,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Cancel")
                    }

                    Button(
                        onClick = {

                            val balance =
                                if (openingBalance.isBlank()) {
                                    0.0
                                } else {
                                    openingBalance.toDoubleOrNull()
                                }

                            if (partyName.isBlank()) {

                                errorMessage = "Please enter the name"

                            } else if (
                                balance == null ||
                                balance < 0
                            ) {

                                errorMessage =
                                    "Enter a valid opening balance"

                            } else {

                                val newParty = Party(
                                    id = existingParty?.id ?: 0,
                                    partyCode = partyCode,
                                    partyName = partyName.trim(),
                                    partyType = partyType,
                                    mobileNumber = mobile.trim(),
                                    address = address.trim(),
                                    city = city.trim(),
                                    openingBalance = existingParty?.openingBalance
                                        ?: balance,
                                    openingBalanceType =
                                        existingParty?.openingBalanceType
                                            ?: if (balance == 0.0) {
                                                "NONE"
                                            } else if (isCustomer) {
                                                "RECEIVABLE"
                                            } else {
                                                "PAYABLE"
                                            },
                                    isActive = existingParty?.isActive ?: true,
                                    createdAt = existingParty?.createdAt
                                        ?: System.currentTimeMillis()
                                )

                                onSave(newParty)
                            }
                        },
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Save")
                    }
                }
            }
        }
    }
}
