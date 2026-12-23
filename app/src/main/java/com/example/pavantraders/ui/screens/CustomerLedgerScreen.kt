
package com.example.pavantraders.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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
import com.example.pavantraders.data.repository.CustomerLedgerRepository
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun CustomerLedgerScreen(
    customer: Party,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current

    val repository = remember {
        CustomerLedgerRepository(
            AppDatabase.getDatabase(context).customerLedgerDao()
        )
    }

    val scope = rememberCoroutineScope()

    val ledger by repository.getCustomerLedger(customer.id)
        .collectAsStateWithLifecycle(initialValue = emptyList())

    val outstanding by repository.getCustomerOutstanding(customer.id)
        .collectAsStateWithLifecycle(initialValue = 0.0)

    var paymentAmount by remember { mutableStateOf("") }
    var paymentMode by remember { mutableStateOf("CASH") }
    var paymentNotes by remember { mutableStateOf("") }
    var message by remember { mutableStateOf("") }
    var isSaving by remember { mutableStateOf(false) }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false
        )
    ) {
        Card(
            modifier = Modifier
                .fillMaxWidth(0.96f)
                .heightIn(max = 750.dp),
            shape = RoundedCornerShape(16.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(16.dp)
            ) {

                Text(
                    text = "Customer Ledger",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )

                Spacer(modifier = Modifier.height(6.dp))

                Text(
                    text = customer.partyName,
                    style = MaterialTheme.typography.titleMedium
                )

                Text(
                    text = "Code: ${customer.partyCode}"
                )

                HorizontalDivider(
                    modifier = Modifier.padding(vertical = 10.dp)
                )

                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer
                    )
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp)
                    ) {
                        Text(
                            text = "Current Outstanding",
                            style = MaterialTheme.typography.titleSmall
                        )

                        Text(
                            text = "₹${String.format(Locale.getDefault(), "%,.2f", outstanding)}",
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Bold
                        )

                        Text(
                            text = when {
                                outstanding > 0.009 -> "Amount receivable from customer"
                                outstanding < -0.009 -> "Amount payable to customer"
                                else -> "Account settled"
                            },
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                Text(
                    text = "Record Customer Payment",
                    fontWeight = FontWeight.Bold
                )

                OutlinedTextField(
                    value = paymentAmount,
                    onValueChange = {
                        paymentAmount = it.filter { char ->
                            char.isDigit() || char == '.'
                        }
                    },
                    label = { Text("Payment Amount (₹)") },
                    modifier = Modifier.fillMaxWidth(),
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Decimal
                    ),
                    singleLine = true
                )

                Spacer(modifier = Modifier.height(8.dp))

                Text(
                    text = "Payment Mode",
                    fontWeight = FontWeight.Medium
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    listOf("CASH", "UPI", "BANK").forEach { mode ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.clickable {
                                paymentMode = mode
                            }
                        ) {
                            RadioButton(
                                selected = paymentMode == mode,
                                onClick = { paymentMode = mode }
                            )
                            Text(mode)
                        }
                    }
                }

                OutlinedTextField(
                    value = paymentNotes,
                    onValueChange = { paymentNotes = it },
                    label = { Text("Notes (Optional)") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )

                if (message.isNotBlank()) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = message,
                        color = MaterialTheme.colorScheme.error
                    )
                }

                Spacer(modifier = Modifier.height(8.dp))

                Button(
                    onClick = {
                        val amount = paymentAmount.toDoubleOrNull()

                        if (amount == null || amount <= 0.0) {
                            message = "Enter a valid payment amount"
                        } else {
                            scope.launch {
                                isSaving = true
                                message = ""

                                try {
                                    repository.recordPayment(
                                        customerId = customer.id,
                                        customerName = customer.partyName,
                                        amount = amount,
                                        paymentMode = paymentMode,
                                        notes = paymentNotes
                                    )

                                    paymentAmount = ""
                                    paymentNotes = ""
                                    message = "Payment recorded successfully"

                                } catch (e: Exception) {
                                    message = e.message
                                        ?: "Unable to record payment"
                                } finally {
                                    isSaving = false
                                }
                            }
                        }
                    },
                    modifier = Modifier.fillMaxWidth(),
                    enabled = !isSaving
                ) {
                    Text(
                        if (isSaving) "Saving..." else "Save Payment"
                    )
                }

                HorizontalDivider(
                    modifier = Modifier.padding(vertical = 12.dp)
                )

                Text(
                    text = "Transaction History",
                    fontWeight = FontWeight.Bold,
                    style = MaterialTheme.typography.titleMedium
                )

                Spacer(modifier = Modifier.height(8.dp))

                if (ledger.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("No ledger transactions found.")
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(
                            items = ledger,
                            key = { it.id }
                        ) { entry ->

                            Card(
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(12.dp)
                                ) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = entry.transactionType,
                                            fontWeight = FontWeight.Bold
                                        )

                                        Text(
                                            text = SimpleDateFormat(
                                                "dd MMM yyyy",
                                                Locale.getDefault()
                                            ).format(Date(entry.transactionDate))
                                        )
                                    }

                                    if (entry.referenceNumber.isNotBlank()) {
                                        Text(
                                            text = "Reference: ${entry.referenceNumber}",
                                            style = MaterialTheme.typography.bodySmall
                                        )
                                    }

                                    if (entry.debitAmount > 0) {
                                        Text(
                                            text = "Debit: ₹${String.format(Locale.getDefault(), "%,.2f", entry.debitAmount)}",
                                            color = MaterialTheme.colorScheme.error
                                        )
                                    }

                                    if (entry.creditAmount > 0) {
                                        Text(
                                            text = "Credit: ₹${String.format(Locale.getDefault(), "%,.2f", entry.creditAmount)}",
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }

                                    if (entry.paymentMode.isNotBlank()) {
                                        Text("Mode: ${entry.paymentMode}")
                                    }

                                    if (entry.notes.isNotBlank()) {
                                        Text("Notes: ${entry.notes}")
                                    }
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                OutlinedButton(
                    onClick = onDismiss,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Close")
                }
            }
        }
    }
}
