
package com.example.pavantraders.ui.screens

import android.content.Context
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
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
import com.example.pavantraders.data.database.CashFlowEntry
import com.example.pavantraders.data.repository.CashFlowRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.TimeZone

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CashFlowManagementScreen(
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val database = remember { AppDatabase.getDatabase(context) }

    val repository = remember {
        CashFlowRepository(database.cashFlowDao())
    }

    val entries by repository.getAllEntries()
        .collectAsState(initial = emptyList())

    val parties by database.partyDao()
        .getAllParties()
        .collectAsState(initial = emptyList())

    val ledgerEntries by database.customerLedgerDao()
        .getAllLedgerEntries()
        .collectAsState(initial = emptyList())

    val activeParties = parties.filter { it.isActive }

    val cashBalance by repository.getAccountBalance("CASH")
        .collectAsState(initial = 0.0)

    val bankBalance by repository.getAccountBalance("BANK")
        .collectAsState(initial = 0.0)

    val upiBalance by repository.getAccountBalance("UPI")
        .collectAsState(initial = 0.0)

    var transactionType by remember { mutableStateOf("CASH_IN") }
    var category by remember { mutableStateOf("Customer Payment") }
    var amount by remember { mutableStateOf("") }
    var paymentMode by remember { mutableStateOf("CASH") }
    var selectedAccount by remember { mutableStateOf("CASH") }
    var fromAccount by remember { mutableStateOf("CASH") }
    var toAccount by remember { mutableStateOf("BANK") }
    var partyName by remember { mutableStateOf("") }
    var selectedPartyId by remember { mutableStateOf(0L) }
    var partyDropdownExpanded by remember { mutableStateOf(false) }
    var notes by remember { mutableStateOf("") }

    var editingEntry by remember {
        mutableStateOf<CashFlowEntry?>(null)
    }

    var showDeleteDialog by remember {
        mutableStateOf<CashFlowEntry?>(null)
    }

    // PDF EXPORT STATE

    var pendingPdfData by remember {
        mutableStateOf<CashFlowPdfData?>(null)
    }

    val pdfLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/pdf")
    ) { uri: Uri? ->

        val reportData = pendingPdfData
        pendingPdfData = null

        if (uri != null && reportData != null) {
            scope.launch {
                try {
                    withContext(Dispatchers.IO) {
                        writeCashFlowPdf(context, uri, reportData)
                    }

                    android.widget.Toast.makeText(
                        context,
                        "PDF report saved successfully",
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

    // DATE-WISE REPORT STATE

    var selectedReportDate by remember {
        mutableLongStateOf(
            Calendar.getInstance().apply {
                set(Calendar.HOUR_OF_DAY, 0)
                set(Calendar.MINUTE, 0)
                set(Calendar.SECOND, 0)
                set(Calendar.MILLISECOND, 0)
            }.timeInMillis
        )
    }

    var showReportDatePicker by remember {
        mutableStateOf(false)
    }

    // CUSTOM DATE-RANGE REPORT STATE

    var customFromDate by remember {
        mutableLongStateOf(selectedReportDate)
    }

    var customToDate by remember {
        mutableLongStateOf(selectedReportDate)
    }

    var showFromDatePicker by remember {
        mutableStateOf(false)
    }

    var showToDatePicker by remember {
        mutableStateOf(false)
    }

    var customReportGenerated by remember {
        mutableStateOf(false)
    }

    val reportStart = selectedReportDate

    val reportEnd = remember(selectedReportDate) {
        Calendar.getInstance().apply {
            timeInMillis = selectedReportDate
            set(Calendar.HOUR_OF_DAY, 23)
            set(Calendar.MINUTE, 59)
            set(Calendar.SECOND, 59)
            set(Calendar.MILLISECOND, 999)
        }.timeInMillis
    }

    val reportDateText = remember(selectedReportDate) {
        SimpleDateFormat(
            "dd MMMM yyyy",
            Locale.getDefault()
        ).format(Date(selectedReportDate))
    }

    val todayStart = remember {
        Calendar.getInstance().apply {
            set(Calendar.HOUR_OF_DAY, 0)
            set(Calendar.MINUTE, 0)
            set(Calendar.SECOND, 0)
            set(Calendar.MILLISECOND, 0)
        }.timeInMillis
    }

    val isToday = selectedReportDate == todayStart

    val reportEntries = entries.filter {
        it.transactionDate in reportStart..reportEnd
    }

    val otherReceivedToday = reportEntries
        .filter { it.transactionType == "CASH_IN" }
        .sumOf { it.amount }

    val otherPaidToday = reportEntries
        .filter { it.transactionType == "CASH_OUT" }
        .sumOf { it.amount }

    val purchasePaidToday = ledgerEntries
        .filter {
            it.transactionDate in reportStart..reportEnd &&
                    (it.transactionType == "PURCHASE" ||
                            it.transactionType == "SUPPLIER_PAYMENT")
        }
        .sumOf { it.debitAmount }

    val salesCollectedToday = ledgerEntries
        .filter {
            it.transactionDate in reportStart..reportEnd &&
                    (it.transactionType == "SALE" ||
                            it.transactionType == "PAYMENT")
        }
        .sumOf { it.creditAmount }

    // PAYMENT MODE WISE REPORT

    val todayModes = listOf("CASH", "BANK", "UPI")

    val modeReport = todayModes.map { mode ->

        val purchase = ledgerEntries
            .filter {
                it.transactionDate in reportStart..reportEnd &&
                        (it.transactionType == "PURCHASE" ||
                                it.transactionType == "SUPPLIER_PAYMENT") &&
                        it.paymentMode.equals(mode, ignoreCase = true)
            }
            .sumOf { it.debitAmount }

        val sales = ledgerEntries
            .filter {
                it.transactionDate in reportStart..reportEnd &&
                        (it.transactionType == "SALE" ||
                                it.transactionType == "PAYMENT") &&
                        it.paymentMode.equals(mode, ignoreCase = true)
            }
            .sumOf { it.creditAmount }

        val otherReceived = reportEntries
            .filter {
                it.transactionType == "CASH_IN" &&
                        it.paymentMode.equals(mode, ignoreCase = true)
            }
            .sumOf { it.amount }

        val otherPaid = reportEntries
            .filter {
                it.transactionType == "CASH_OUT" &&
                        it.paymentMode.equals(mode, ignoreCase = true)
            }
            .sumOf { it.amount }

        val net = sales + otherReceived - purchase - otherPaid

        ModeReportData(
            mode = mode,
            purchase = purchase,
            sales = sales,
            otherReceived = otherReceived,
            otherPaid = otherPaid,
            net = net
        )
    }

    val totalNetMovement = modeReport.sumOf { it.net }

    // CUSTOM DATE-RANGE CALCULATIONS

    val customRangeStart = customFromDate

    val customRangeEnd = remember(customToDate) {
        Calendar.getInstance().apply {
            timeInMillis = customToDate
            set(Calendar.HOUR_OF_DAY, 23)
            set(Calendar.MINUTE, 59)
            set(Calendar.SECOND, 59)
            set(Calendar.MILLISECOND, 999)
        }.timeInMillis
    }

    val customRangeValid = customFromDate <= customToDate

    val customRangeEntries = entries.filter {
        customRangeValid &&
                it.transactionDate in customRangeStart..customRangeEnd
    }

    val customOtherReceived = customRangeEntries
        .filter { it.transactionType == "CASH_IN" }
        .sumOf { it.amount }

    val customOtherPaid = customRangeEntries
        .filter { it.transactionType == "CASH_OUT" }
        .sumOf { it.amount }

    val customPurchasePaid = if (customRangeValid) {
        ledgerEntries
            .filter {
                it.transactionDate in customRangeStart..customRangeEnd &&
                        (it.transactionType == "PURCHASE" ||
                                it.transactionType == "SUPPLIER_PAYMENT")
            }
            .sumOf { it.debitAmount }
    } else {
        0.0
    }

    val customSalesCollected = if (customRangeValid) {
        ledgerEntries
            .filter {
                it.transactionDate in customRangeStart..customRangeEnd &&
                        (it.transactionType == "SALE" ||
                                it.transactionType == "PAYMENT")
            }
            .sumOf { it.creditAmount }
    } else {
        0.0
    }

    val customNetMovement =
        customSalesCollected +
                customOtherReceived -
                customPurchasePaid -
                customOtherPaid

    val customFromDateText = remember(customFromDate) {
        SimpleDateFormat(
            "dd MMM yyyy",
            Locale.getDefault()
        ).format(Date(customFromDate))
    }

    val customToDateText = remember(customToDate) {
        SimpleDateFormat(
            "dd MMM yyyy",
            Locale.getDefault()
        ).format(Date(customToDate))
    }

    val matchingParties = activeParties.filter {
        partyName.isNotBlank() &&
                it.partyName.contains(
                    partyName.trim(),
                    ignoreCase = true
                )
    }.take(8)

    fun resetForm() {
        editingEntry = null
        transactionType = "CASH_IN"
        category = "Customer Payment"
        amount = ""
        paymentMode = "CASH"
        selectedAccount = "CASH"
        fromAccount = "CASH"
        toAccount = "BANK"
        partyName = ""
        selectedPartyId = 0L
        partyDropdownExpanded = false
        notes = ""
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(16.dp)
    ) {

        Text(
            "Cash Flow Management",
            fontSize = 22.sp,
            fontWeight = FontWeight.Bold
        )

        Spacer(modifier = Modifier.height(16.dp))

        Text(
            "Current Account Balances",
            fontWeight = FontWeight.Bold,
            fontSize = 18.sp
        )

        Spacer(modifier = Modifier.height(8.dp))

        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            BalanceCard("Cash", cashBalance, Modifier.weight(1f))
            BalanceCard("Bank", bankBalance, Modifier.weight(1f))
            BalanceCard("UPI", upiBalance, Modifier.weight(1f))
        }

        Spacer(modifier = Modifier.height(18.dp))

        Text(
            "Business Summary",
            fontWeight = FontWeight.Bold,
            fontSize = 18.sp
        )

        Spacer(modifier = Modifier.height(8.dp))

        OutlinedButton(
            onClick = {
                showReportDatePicker = true
            },
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("📅 Report Date: $reportDateText")
        }

        Spacer(modifier = Modifier.height(8.dp))

        if (isToday) {
            Text(
                "Showing today's transactions",
                fontSize = 12.sp,
                color = Color(0xFF2E7D32)
            )
        } else {
            Text(
                "Showing historical transactions",
                fontSize = 12.sp,
                color = Color(0xFF1565C0)
            )
        }

        Spacer(modifier = Modifier.height(8.dp))

        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            SummaryAmountCard(
                "Purchase Paid",
                purchasePaidToday,
                Color(0xFFC62828),
                Modifier.weight(1f)
            )

            SummaryAmountCard(
                "Sales Collected",
                salesCollectedToday,
                Color(0xFF2E7D32),
                Modifier.weight(1f)
            )
        }

        Spacer(modifier = Modifier.height(8.dp))

        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            SummaryAmountCard(
                "Other Received",
                otherReceivedToday,
                Color(0xFF1565C0),
                Modifier.weight(1f)
            )

            SummaryAmountCard(
                "Other Paid",
                otherPaidToday,
                Color(0xFFEF6C00),
                Modifier.weight(1f)
            )
        }

        Spacer(modifier = Modifier.height(6.dp))

        Text(
            "Purchase and sales figures come from the Customer/Supplier Ledger. " +
                    "Other Received and Other Paid are manual Cash Flow entries.",
            fontSize = 11.sp,
            color = Color.Gray
        )

        // PAYMENT MODE REPORT

        Spacer(modifier = Modifier.height(20.dp))

        Text(
            "Payment Mode Wise Report",
            fontWeight = FontWeight.Bold,
            fontSize = 18.sp
        )

        Spacer(modifier = Modifier.height(8.dp))

        modeReport.forEach { report ->

            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 5.dp),
                colors = CardDefaults.cardColors(
                    containerColor = Color(0xFFF5F5F5)
                )
            ) {
                Column(
                    modifier = Modifier.padding(14.dp)
                ) {
                    Text(
                        report.mode,
                        fontWeight = FontWeight.Bold,
                        fontSize = 17.sp
                    )

                    HorizontalDivider(
                        modifier = Modifier.padding(vertical = 8.dp)
                    )

                    ReportAmountRow("Purchase Paid", report.purchase)
                    ReportAmountRow("Sales Collected", report.sales)
                    ReportAmountRow("Other Received", report.otherReceived)
                    ReportAmountRow("Other Paid", report.otherPaid)

                    HorizontalDivider(
                        modifier = Modifier.padding(vertical = 8.dp)
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            "Net Movement",
                            fontWeight = FontWeight.Bold
                        )

                        Text(
                            "₹ %.2f".format(report.net),
                            fontWeight = FontWeight.Bold,
                            color = if (report.net >= 0)
                                Color(0xFF2E7D32)
                            else
                                Color(0xFFC62828)
                        )
                    }
                }
            }
        }

        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 8.dp),
            colors = CardDefaults.cardColors(
                containerColor = Color(0xFFE3F2FD)
            )
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    "Total Net Movement",
                    fontWeight = FontWeight.Bold
                )

                Text(
                    "₹ %.2f".format(totalNetMovement),
                    fontWeight = FontWeight.Bold,
                    color = if (totalNetMovement >= 0)
                        Color(0xFF2E7D32)
                    else
                        Color(0xFFC62828)
                )
            }
        }

        Text(
            "Internal transfers are excluded. Credit and blank payment modes " +
                    "are not included in this report.",
            fontSize = 11.sp,
            color = Color.Gray
        )

        // CUSTOM DATE-RANGE REPORT

        Spacer(modifier = Modifier.height(24.dp))

        HorizontalDivider()

        Spacer(modifier = Modifier.height(16.dp))

        Text(
            "Custom Date-Range Report",
            fontWeight = FontWeight.Bold,
            fontSize = 19.sp
        )

        Spacer(modifier = Modifier.height(6.dp))

        Text(
            "Select any period to view your business cash movement.",
            fontSize = 12.sp,
            color = Color.Gray
        )

        Spacer(modifier = Modifier.height(12.dp))

        OutlinedButton(
            onClick = {
                showFromDatePicker = true
            },
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("📅 From Date: $customFromDateText")
        }

        Spacer(modifier = Modifier.height(8.dp))

        OutlinedButton(
            onClick = {
                showToDatePicker = true
            },
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("📅 To Date: $customToDateText")
        }

        Spacer(modifier = Modifier.height(12.dp))

        Button(
            onClick = {
                if (customFromDate > customToDate) {
                    android.widget.Toast.makeText(
                        context,
                        "From Date cannot be after To Date",
                        android.widget.Toast.LENGTH_SHORT
                    ).show()
                    customReportGenerated = false
                } else {
                    customReportGenerated = true
                }
            },
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("GENERATE CUSTOM REPORT")
        }

        if (customReportGenerated && customRangeValid) {

            Spacer(modifier = Modifier.height(14.dp))

            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(
                    containerColor = Color(0xFFE3F2FD)
                )
            ) {
                Column(
                    modifier = Modifier.padding(14.dp)
                ) {
                    Text(
                        "Report Period",
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp
                    )

                    Text(
                        "$customFromDateText  to  $customToDateText",
                        fontSize = 13.sp,
                        color = Color.DarkGray
                    )

                    HorizontalDivider(
                        modifier = Modifier.padding(vertical = 10.dp)
                    )

                    ReportAmountRow(
                        "Purchase Paid",
                        customPurchasePaid
                    )

                    ReportAmountRow(
                        "Sales Collected",
                        customSalesCollected
                    )

                    ReportAmountRow(
                        "Other Received",
                        customOtherReceived
                    )

                    ReportAmountRow(
                        "Other Paid",
                        customOtherPaid
                    )

                    HorizontalDivider(
                        modifier = Modifier.padding(vertical = 10.dp)
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            "Net Cash Movement",
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp
                        )

                        Text(
                            "₹ %.2f".format(customNetMovement),
                            fontWeight = FontWeight.Bold,
                            fontSize = 16.sp,
                            color = if (customNetMovement >= 0)
                                Color(0xFF2E7D32)
                            else
                                Color(0xFFC62828)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            Text(
                "Net Cash Movement = Sales Collected + Other Received " +
                        "- Purchase Paid - Other Paid. Internal transfers " +
                        "are excluded.",
                fontSize = 11.sp,
                color = Color.Gray
            )

            Spacer(modifier = Modifier.height(14.dp))

            Button(
                onClick = {
                    pendingPdfData = CashFlowPdfData(
                        fromDate = customFromDateText,
                        toDate = customToDateText,
                        purchasePaid = customPurchasePaid,
                        salesCollected = customSalesCollected,
                        otherReceived = customOtherReceived,
                        otherPaid = customOtherPaid,
                        netMovement = customNetMovement
                    )

                    val fileName = "PAVAN_TRADERS_Cash_Flow_Report_" +
                            SimpleDateFormat(
                                "yyyyMMdd_HHmm",
                                Locale.getDefault()
                            ).format(Date()) +
                            ".pdf"

                    pdfLauncher.launch(fileName)
                },
                modifier = Modifier.fillMaxWidth(),
                colors = ButtonDefaults.buttonColors(
                    containerColor = Color(0xFF1565C0)
                )
            ) {
                Text("📄 EXPORT REPORT TO PDF")
            }
        }

        Spacer(modifier = Modifier.height(20.dp))

        Text(
            if (editingEntry == null) "Add Transaction" else "Edit Transaction",
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold
        )

        Spacer(modifier = Modifier.height(10.dp))

        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            listOf(
                "CASH_IN" to "Cash In",
                "CASH_OUT" to "Cash Out",
                "TRANSFER" to "Transfer"
            ).forEach { (value, label) ->
                FilterChip(
                    selected = transactionType == value,
                    onClick = {
                        transactionType = value
                        category = when (value) {
                            "CASH_IN" -> "Customer Payment"
                            "CASH_OUT" -> "Supplier Payment"
                            else -> "Account Transfer"
                        }
                    },
                    label = { Text(label) }
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        OutlinedTextField(
            value = category,
            onValueChange = { category = it },
            label = { Text("Category") },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true
        )

        Spacer(modifier = Modifier.height(8.dp))

        OutlinedTextField(
            value = amount,
            onValueChange = {
                amount = it.filter { char ->
                    char.isDigit() || char == '.'
                }
            },
            label = { Text("Amount (₹)") },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true
        )

        Spacer(modifier = Modifier.height(8.dp))

        if (transactionType == "TRANSFER") {

            Text("From Account", fontWeight = FontWeight.SemiBold)

            AccountSelector(
                selected = fromAccount,
                onSelected = { fromAccount = it }
            )

            Spacer(modifier = Modifier.height(8.dp))

            Text("To Account", fontWeight = FontWeight.SemiBold)

            AccountSelector(
                selected = toAccount,
                onSelected = { toAccount = it }
            )

        } else {

            Text("Account", fontWeight = FontWeight.SemiBold)

            AccountSelector(
                selected = selectedAccount,
                onSelected = {
                    selectedAccount = it
                    paymentMode = it
                }
            )
        }

        Spacer(modifier = Modifier.height(8.dp))

        if (transactionType != "TRANSFER") {
            Text("Payment Mode", fontWeight = FontWeight.SemiBold)

            Row(
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                listOf("CASH", "BANK", "UPI").forEach { mode ->
                    FilterChip(
                        selected = paymentMode == mode,
                        onClick = {
                            paymentMode = mode
                            selectedAccount = mode
                        },
                        label = { Text(mode) }
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        Text(
            "Customer / Supplier / Person",
            fontWeight = FontWeight.SemiBold
        )

        Column(
            modifier = Modifier.fillMaxWidth()
        ) {

            OutlinedTextField(
                value = partyName,
                onValueChange = {
                    partyName = it
                    selectedPartyId = 0L
                    partyDropdownExpanded = it.isNotBlank()
                },
                label = { Text("Search or enter name") },
                placeholder = {
                    Text("Type customer or supplier name")
                },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true
            )

            if (partyDropdownExpanded && partyName.isNotBlank()) {

                if (matchingParties.isNotEmpty()) {

                    Spacer(modifier = Modifier.height(4.dp))

                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        elevation = CardDefaults.cardElevation(3.dp)
                    ) {
                        Column(
                            modifier = Modifier.padding(vertical = 4.dp)
                        ) {
                            matchingParties.forEach { party ->

                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            partyName = party.partyName
                                            selectedPartyId = party.id
                                            partyDropdownExpanded = false
                                        }
                                        .padding(
                                            horizontal = 14.dp,
                                            vertical = 10.dp
                                        )
                                ) {
                                    Text(
                                        party.partyName,
                                        fontWeight = FontWeight.Medium
                                    )

                                    Text(
                                        "${party.partyType} • ${party.partyCode}",
                                        fontSize = 11.sp,
                                        color = Color.Gray
                                    )
                                }

                                HorizontalDivider()
                            }
                        }
                    }

                } else {

                    Text(
                        "No matching saved name. You can continue with this name.",
                        fontSize = 12.sp,
                        color = Color.Gray,
                        modifier = Modifier.padding(8.dp)
                    )
                }
            }

            if (selectedPartyId > 0L) {
                Text(
                    "Saved party selected",
                    fontSize = 11.sp,
                    color = Color(0xFF2E7D32),
                    modifier = Modifier.padding(4.dp)
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        OutlinedTextField(
            value = notes,
            onValueChange = { notes = it },
            label = { Text("Description / Notes") },
            modifier = Modifier.fillMaxWidth(),
            minLines = 2
        )

        Spacer(modifier = Modifier.height(14.dp))

        Button(
            onClick = {
                val enteredAmount = amount.toDoubleOrNull()

                when {
                    category.isBlank() -> {
                        android.widget.Toast.makeText(
                            context,
                            "Enter category",
                            android.widget.Toast.LENGTH_SHORT
                        ).show()
                    }

                    enteredAmount == null || enteredAmount <= 0 -> {
                        android.widget.Toast.makeText(
                            context,
                            "Enter a valid amount",
                            android.widget.Toast.LENGTH_SHORT
                        ).show()
                    }

                    transactionType == "TRANSFER" &&
                            fromAccount == toAccount -> {
                        android.widget.Toast.makeText(
                            context,
                            "Select different accounts",
                            android.widget.Toast.LENGTH_SHORT
                        ).show()
                    }

                    else -> {
                        val oldEntry = editingEntry

                        val entry = CashFlowEntry(
                            id = oldEntry?.id ?: 0,
                            transactionType = transactionType,
                            category = category.trim(),
                            amount = enteredAmount,
                            paymentMode = paymentMode,
                            fromAccount = when (transactionType) {
                                "CASH_OUT" -> selectedAccount
                                "TRANSFER" -> fromAccount
                                else -> ""
                            },
                            toAccount = when (transactionType) {
                                "CASH_IN" -> selectedAccount
                                "TRANSFER" -> toAccount
                                else -> ""
                            },
                            partyName = partyName.trim(),
                            partyId = selectedPartyId,
                            referenceType = oldEntry?.referenceType ?: "",
                            referenceId = oldEntry?.referenceId ?: 0,
                            referenceNumber = oldEntry?.referenceNumber ?: "",
                            notes = notes.trim(),
                            transactionDate = oldEntry?.transactionDate
                                ?: System.currentTimeMillis(),
                            createdAt = oldEntry?.createdAt
                                ?: System.currentTimeMillis()
                        )

                        scope.launch {
                            if (oldEntry == null) {
                                repository.addEntry(entry)
                            } else {
                                repository.updateEntry(entry)
                            }

                            resetForm()
                        }
                    }
                }
            },
            modifier = Modifier.fillMaxWidth()
        ) {
            Text(
                if (editingEntry == null) "SAVE TRANSACTION"
                else "UPDATE TRANSACTION"
            )
        }

        if (editingEntry != null) {
            TextButton(
                onClick = { resetForm() },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Cancel Editing")
            }
        }

        Spacer(modifier = Modifier.height(20.dp))

        HorizontalDivider()

        Spacer(modifier = Modifier.height(12.dp))

        Text(
            "Transaction History",
            fontWeight = FontWeight.Bold,
            fontSize = 18.sp
        )

        Spacer(modifier = Modifier.height(10.dp))

        if (entries.isEmpty()) {
            Text(
                "No transactions recorded yet.",
                color = Color.Gray
            )
        } else {
            entries.forEach { entry ->
                CashFlowHistoryCard(
                    entry = entry,
                    onEdit = {
                        editingEntry = entry
                        transactionType = entry.transactionType
                        category = entry.category
                        amount = entry.amount.toString()
                        paymentMode = entry.paymentMode
                        fromAccount = entry.fromAccount.ifBlank { "CASH" }
                        toAccount = entry.toAccount.ifBlank { "BANK" }
                        selectedAccount = when (entry.transactionType) {
                            "CASH_OUT" -> entry.fromAccount
                            else -> entry.toAccount
                        }.ifBlank { "CASH" }
                        partyName = entry.partyName
                        selectedPartyId = entry.partyId
                        partyDropdownExpanded = false
                        notes = entry.notes
                    },
                    onDelete = {
                        showDeleteDialog = entry
                    }
                )
            }
        }

        Spacer(modifier = Modifier.height(24.dp))
    }

    // EXISTING SINGLE-DATE PICKER

    if (showReportDatePicker) {
        ReportDatePickerDialog(
            initialDate = selectedReportDate,
            onDismiss = {
                showReportDatePicker = false
            },
            onDateSelected = { date ->
                selectedReportDate = date
                showReportDatePicker = false
            }
        )
    }

    // CUSTOM FROM-DATE PICKER

    if (showFromDatePicker) {
        ReportDatePickerDialog(
            initialDate = customFromDate,
            onDismiss = {
                showFromDatePicker = false
            },
            onDateSelected = { date ->
                customFromDate = date
                customReportGenerated = false
                showFromDatePicker = false
            }
        )
    }

    // CUSTOM TO-DATE PICKER

    if (showToDatePicker) {
        ReportDatePickerDialog(
            initialDate = customToDate,
            onDismiss = {
                showToDatePicker = false
            },
            onDateSelected = { date ->
                customToDate = date
                customReportGenerated = false
                showToDatePicker = false
            }
        )
    }

    showDeleteDialog?.let { entry ->
        AlertDialog(
            onDismissRequest = {
                showDeleteDialog = null
            },
            title = {
                Text("Delete Transaction?")
            },
            text = {
                Text("This transaction will be permanently deleted.")
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        scope.launch {
                            repository.deleteEntry(entry)
                            if (editingEntry?.id == entry.id) {
                                resetForm()
                            }
                            showDeleteDialog = null
                        }
                    }
                ) {
                    Text("Delete", color = Color.Red)
                }
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        showDeleteDialog = null
                    }
                ) {
                    Text("Cancel")
                }
            }
        )
    }
}

// REUSABLE DATE PICKER

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReportDatePickerDialog(
    initialDate: Long,
    onDismiss: () -> Unit,
    onDateSelected: (Long) -> Unit
) {
    val utcCalendar = Calendar.getInstance(
        TimeZone.getTimeZone("UTC")
    ).apply {
        timeInMillis = initialDate
    }

    val pickerInitialMillis = Calendar.getInstance(
        TimeZone.getTimeZone("UTC")
    ).apply {
        set(
            utcCalendar.get(Calendar.YEAR),
            utcCalendar.get(Calendar.MONTH),
            utcCalendar.get(Calendar.DAY_OF_MONTH),
            0, 0, 0
        )
        set(Calendar.MILLISECOND, 0)
    }.timeInMillis

    val datePickerState = rememberDatePickerState(
        initialSelectedDateMillis = pickerInitialMillis
    )

    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(
                onClick = {
                    datePickerState.selectedDateMillis?.let { millis ->

                        val selectedUtc = Calendar.getInstance(
                            TimeZone.getTimeZone("UTC")
                        ).apply {
                            timeInMillis = millis
                        }

                        val localDate = Calendar.getInstance().apply {
                            set(
                                selectedUtc.get(Calendar.YEAR),
                                selectedUtc.get(Calendar.MONTH),
                                selectedUtc.get(Calendar.DAY_OF_MONTH),
                                0, 0, 0
                            )
                            set(Calendar.MILLISECOND, 0)
                        }.timeInMillis

                        onDateSelected(localDate)
                    } ?: onDismiss()
                }
            ) {
                Text("Apply")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    ) {
        DatePicker(state = datePickerState)
    }
}

data class ModeReportData(
    val mode: String,
    val purchase: Double,
    val sales: Double,
    val otherReceived: Double,
    val otherPaid: Double,
    val net: Double
)

@Composable
fun AccountSelector(
    selected: String,
    onSelected: (String) -> Unit
) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        listOf("CASH", "BANK", "UPI").forEach { account ->
            FilterChip(
                selected = selected == account,
                onClick = { onSelected(account) },
                label = { Text(account) }
            )
        }
    }
}

@Composable
fun BalanceCard(
    title: String,
    amount: Double,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier,
        colors = CardDefaults.cardColors(
            containerColor = Color(0xFFE8F5E9)
        )
    ) {
        Column(modifier = Modifier.padding(10.dp)) {
            Text(
                title,
                fontSize = 12.sp,
                color = Color.Gray
            )

            Text(
                "₹ %.2f".format(amount),
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
fun SummaryAmountCard(
    title: String,
    amount: Double,
    color: Color,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier,
        colors = CardDefaults.cardColors(
            containerColor = color.copy(alpha = 0.10f)
        )
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(
                title,
                fontSize = 13.sp,
                color = Color.Gray
            )

            Text(
                "₹ %.2f".format(amount),
                fontSize = 18.sp,
                fontWeight = FontWeight.Bold,
                color = color
            )
        }
    }
}

@Composable
fun ReportAmountRow(
    title: String,
    amount: Double
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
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

@Composable
fun CashFlowHistoryCard(
    entry: CashFlowEntry,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val dateFormat = remember {
        SimpleDateFormat(
            "dd MMM yyyy, hh:mm a",
            Locale.getDefault()
        )
    }

    val isCashIn = entry.transactionType == "CASH_IN"
    val isTransfer = entry.transactionType == "TRANSFER"

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 5.dp),
        colors = CardDefaults.cardColors(
            containerColor = Color.White
        ),
        elevation = CardDefaults.cardElevation(2.dp)
    ) {
        Column(modifier = Modifier.padding(12.dp)) {

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    entry.category,
                    fontWeight = FontWeight.Bold
                )

                Text(
                    (if (isTransfer) "" else if (isCashIn) "+" else "-") +
                            "₹ %.2f".format(entry.amount),
                    color = if (isCashIn) Color(0xFF2E7D32)
                    else if (isTransfer) Color(0xFF1565C0)
                    else Color(0xFFC62828),
                    fontWeight = FontWeight.Bold
                )
            }

            Spacer(modifier = Modifier.height(5.dp))

            Text(
                if (isTransfer) {
                    "${entry.fromAccount} → ${entry.toAccount}"
                } else {
                    "${entry.paymentMode} • ${entry.partyName}"
                },
                fontSize = 13.sp,
                color = Color.Gray
            )

            if (entry.notes.isNotBlank()) {
                Text(
                    entry.notes,
                    fontSize = 13.sp
                )
            }

            Text(
                dateFormat.format(Date(entry.transactionDate)),
                fontSize = 11.sp,
                color = Color.Gray
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End
            ) {
                TextButton(onClick = onEdit) {
                    Text("Edit")
                }

                TextButton(onClick = onDelete) {
                    Text("Delete", color = Color.Red)
                }
            }
        }
    }
}

// PDF REPORT DATA

data class CashFlowPdfData(
    val fromDate: String,
    val toDate: String,
    val purchasePaid: Double,
    val salesCollected: Double,
    val otherReceived: Double,
    val otherPaid: Double,
    val netMovement: Double
)

// PDF GENERATOR

fun writeCashFlowPdf(
    context: Context,
    uri: Uri,
    data: CashFlowPdfData
) {
    val document = PdfDocument()

    try {
        val pageInfo = PdfDocument.PageInfo.Builder(
            595,
            842,
            1
        ).create()

        val page = document.startPage(pageInfo)
        val canvas = page.canvas

        val titlePaint = Paint().apply {
            color = android.graphics.Color.BLACK
            textSize = 23f
            isFakeBoldText = true
            isAntiAlias = true
        }

        val headingPaint = Paint().apply {
            color = android.graphics.Color.BLACK
            textSize = 16f
            isFakeBoldText = true
            isAntiAlias = true
        }

        val normalPaint = Paint().apply {
            color = android.graphics.Color.DKGRAY
            textSize = 13f
            isAntiAlias = true
        }

        val boldPaint = Paint().apply {
            color = android.graphics.Color.BLACK
            textSize = 14f
            isFakeBoldText = true
            isAntiAlias = true
        }

        val rightPaint = Paint(boldPaint).apply {
            textAlign = Paint.Align.RIGHT
        }

        val linePaint = Paint().apply {
            color = android.graphics.Color.LTGRAY
            strokeWidth = 1f
        }

        canvas.drawText(
            "PAVAN TRADER'S",
            40f,
            65f,
            titlePaint
        )

        canvas.drawText(
            "CASH FLOW REPORT",
            40f,
            100f,
            headingPaint
        )

        canvas.drawLine(
            40f,
            120f,
            555f,
            120f,
            linePaint
        )

        canvas.drawText(
            "Report Period",
            40f,
            155f,
            boldPaint
        )

        canvas.drawText(
            "${data.fromDate}  to  ${data.toDate}",
            40f,
            180f,
            normalPaint
        )

        canvas.drawLine(
            40f,
            200f,
            555f,
            200f,
            linePaint
        )

        canvas.drawText(
            "Financial Summary",
            40f,
            235f,
            headingPaint
        )

        fun drawAmountRow(
            label: String,
            amount: Double,
            y: Float,
            isBold: Boolean = false
        ) {
            val leftPaint = if (isBold) boldPaint else normalPaint

            val amountPaint = if (isBold) {
                rightPaint
            } else {
                Paint(normalPaint).apply {
                    textAlign = Paint.Align.RIGHT
                }
            }

            canvas.drawText(
                label,
                40f,
                y,
                leftPaint
            )

            canvas.drawText(
                String.format(
                    Locale.getDefault(),
                    "Rs. %.2f",
                    amount
                ),
                555f,
                y,
                amountPaint
            )
        }

        drawAmountRow("Purchase Paid", data.purchasePaid, 285f)
        drawAmountRow("Sales Collected", data.salesCollected, 325f)
        drawAmountRow("Other Received", data.otherReceived, 365f)
        drawAmountRow("Other Paid", data.otherPaid, 405f)

        canvas.drawLine(
            40f,
            430f,
            555f,
            430f,
            linePaint
        )

        drawAmountRow(
            "NET CASH MOVEMENT",
            data.netMovement,
            470f,
            true
        )

        canvas.drawLine(
            40f,
            495f,
            555f,
            495f,
            linePaint
        )

        canvas.drawText(
            "Calculation:",
            40f,
            535f,
            boldPaint
        )

        canvas.drawText(
            "Sales Collected + Other Received",
            40f,
            560f,
            normalPaint
        )

        canvas.drawText(
            "- Purchase Paid - Other Paid",
            40f,
            582f,
            normalPaint
        )

        canvas.drawText(
            "Internal account transfers are excluded.",
            40f,
            620f,
            normalPaint
        )

        val generatedDate = SimpleDateFormat(
            "dd MMM yyyy, hh:mm a",
            Locale.getDefault()
        ).format(Date())

        canvas.drawLine(
            40f,
            760f,
            555f,
            760f,
            linePaint
        )

        canvas.drawText(
            "Generated on: $generatedDate",
            40f,
            785f,
            normalPaint
        )

        canvas.drawText(
            "PAVAN TRADER'S",
            40f,
            815f,
            boldPaint
        )

        document.finishPage(page)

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
