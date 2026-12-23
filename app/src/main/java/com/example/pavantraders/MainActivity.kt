package com.example.pavantraders

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.platform.LocalContext
import com.example.pavantraders.data.backup.BackupScheduler
import com.example.pavantraders.data.backup.BackupReminderScheduler
import com.example.pavantraders.data.database.AppDatabase
import com.example.pavantraders.data.repository.AuthRepository
import com.example.pavantraders.data.repository.SessionManager
import com.example.pavantraders.data.repository.FirebaseSyncScheduler
import com.example.pavantraders.ui.screens.LoginScreen
import com.example.pavantraders.ui.screens.ProductMasterScreen
import com.example.pavantraders.ui.screens.PartyManagementScreen
import com.example.pavantraders.ui.screens.PurchaseManagementScreen
import com.example.pavantraders.ui.screens.SalesManagementScreen
import com.example.pavantraders.ui.screens.CashFlowManagementScreen
import com.example.pavantraders.ui.screens.ReportsManagementScreen
import com.example.pavantraders.ui.screens.StockAdjustmentScreen
import com.example.pavantraders.ui.screens.SettingsScreen
import com.example.pavantraders.ui.screens.EmployeeManagementScreen
import java.util.Calendar
import java.util.Locale

class MainActivity : ComponentActivity() {

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        BackupScheduler.scheduleDailyBackup(applicationContext)
        BackupReminderScheduler.scheduleWeeklyReminder(applicationContext)

        setContent {
            MaterialTheme {
                AuthenticationGate()
            }
        }
    }
}

@Composable
fun AuthenticationGate() {

    val context = LocalContext.current

    val database = remember {
        AppDatabase.getDatabase(context)
    }

    val repository = remember {
        AuthRepository(database)
    }

    val sessionManager = remember {
        SessionManager(context)
    }

    var isLoading by remember {
        mutableStateOf(true)
    }

    var loggedIn by remember {
        mutableStateOf(sessionManager.isLoggedIn())
    }

    var showThankYou by remember {
        mutableStateOf(false)
    }

    LaunchedEffect(Unit) {

        if (loggedIn) {

            val user = database.userDao()
                .getUserById(sessionManager.getUserId())

            if (user == null || !user.isActive) {

                sessionManager.logout()
                loggedIn = false

            } else {

                sessionManager.saveSession(user)
            }
        }

        if (loggedIn) {
            FirebaseSyncScheduler.startSync(context)
        }

        isLoading = false
    }

    when {

        isLoading -> {

            Box(
                modifier = Modifier.fillMaxSize(),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator()
            }
        }

        !loggedIn && showThankYou -> {

            LogoutThankYouScreen(
                onContinue = {
                    showThankYou = false
                }
            )
        }

        !loggedIn -> {

            LoginScreen(
                repository = repository,
                onLoginSuccess = { user ->

                    sessionManager.saveSession(user)
                    FirebaseSyncScheduler.startSync(context)
                    loggedIn = true
                }
            )
        }

        else -> {

            PavanApp(
                sessionManager = sessionManager,
                repository = repository,
                onLogout = {
                    sessionManager.logout()
                    loggedIn = false
                    showThankYou = true
                }
            )
        }
    }
}

data class DashboardItem(
    val title: String,
    val icon: ImageVector,
    val color: Color
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PavanApp(
    sessionManager: SessionManager,
    repository: AuthRepository,
    onLogout: () -> Unit
) {

    var selectedModule by remember {
        mutableStateOf<String?>(null)
    }

    val currentModule = selectedModule

    BackHandler(enabled = currentModule != null) {
        selectedModule = null
    }

    val screenTitle = when (currentModule) {
        "Purchase" -> "Purchase Management"
        "Sales" -> "Sales Management"
        "Inventory" -> "Product Master"
        "Customers" -> "Customer Management"
        "Suppliers" -> "Supplier Management"
        "Cash Flow" -> "Cash Flow Management"
        "Reports" -> "Purchase & Sales Reports"
        "Stock Adjustment" -> "Stock Adjustment Management"
        "Settings" -> "Settings & Data Backup"
        "Employees" -> "Employee Management"
        else -> "PAVAN TRADER'S"
    }

    val screenSubtitle = when (currentModule) {
        "Purchase" -> "Purchase Entries & Supplier Payments"
        "Sales" -> "Sales Entries & Customer Payments"
        "Inventory" -> "Inventory Management"
        "Customers" -> "Customer Records"
        "Suppliers" -> "Supplier Records"
        "Cash Flow" -> "Income, Expenses & Account Transfers"
        "Reports" -> "Purchase & Sales Reports"
        "Stock Adjustment" -> "Manual Stock Increase & Decrease"
        "Settings" -> "Database Backup & Restore"
        "Employees" -> "Manage Employee Accounts & Access"
        else -> "Business Management"
    }

    Scaffold(
        topBar = {

            TopAppBar(
                navigationIcon = {

                    if (currentModule != null) {

                        IconButton(
                            onClick = {
                                selectedModule = null
                            }
                        ) {
                            Icon(
                                Icons.Default.ArrowBack,
                                contentDescription = "Back"
                            )
                        }
                    }
                },

                title = {

                    Column {

                        Text(
                            screenTitle,
                            fontWeight = FontWeight.Bold,
                            fontSize = 19.sp
                        )

                        Text(
                            screenSubtitle,
                            fontSize = 12.sp
                        )
                    }
                },

                actions = {

                    var showAccountMenu by remember {
                        mutableStateOf(false)
                    }

                    Box {

                        IconButton(
                            onClick = {
                                showAccountMenu = true
                            }
                        ) {
                            Icon(
                                Icons.Default.AccountCircle,
                                contentDescription = "Account"
                            )
                        }

                        DropdownMenu(
                            expanded = showAccountMenu,
                            onDismissRequest = {
                                showAccountMenu = false
                            }
                        ) {

                            DropdownMenuItem(
                                text = {
                                    Text(sessionManager.getUserName())
                                },
                                onClick = {
                                    showAccountMenu = false
                                },
                                leadingIcon = {
                                    Icon(
                                        Icons.Default.Person,
                                        contentDescription = null
                                    )
                                }
                            )

                            DropdownMenuItem(
                                text = {
                                    Text(sessionManager.getUserRole())
                                },
                                onClick = {
                                    showAccountMenu = false
                                },
                                leadingIcon = {
                                    Icon(
                                        Icons.Default.Badge,
                                        contentDescription = null
                                    )
                                }
                            )

                            HorizontalDivider()

                            DropdownMenuItem(
                                text = {
                                    Text("Logout")
                                },
                                onClick = {
                                    showAccountMenu = false
                                    onLogout()
                                },
                                leadingIcon = {
                                    Icon(
                                        Icons.Default.Logout,
                                        contentDescription = null
                                    )
                                }
                            )
                        }
                    }
                },

                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = Color(0xFF1746A2),
                    titleContentColor = Color.White,
                    navigationIconContentColor = Color.White,
                    actionIconContentColor = Color.White
                )
            )
        }

    ) { padding ->

        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {

            when (currentModule) {

                "Purchase" -> {

                    PurchaseManagementScreen(
                        onBack = {
                            selectedModule = null
                        }
                    )
                }

                "Sales" -> {

                    SalesManagementScreen(
                        onBack = {
                            selectedModule = null
                        }
                    )
                }

                "Inventory" -> {

                    ProductMasterScreen()
                }

                "Customers" -> {

                    PartyManagementScreen(
                        partyType = "CUSTOMER",
                        onBack = {
                            selectedModule = null
                        }
                    )
                }

                "Suppliers" -> {

                    PartyManagementScreen(
                        partyType = "SUPPLIER",
                        onBack = {
                            selectedModule = null
                        }
                    )
                }

                "Cash Flow" -> {

                    CashFlowManagementScreen(
                        onBack = {
                            selectedModule = null
                        }
                    )
                }

                "Reports" -> {

                    ReportsManagementScreen(
                        onBack = {
                            selectedModule = null
                        }
                    )
                }

                "Stock Adjustment" -> {

                    StockAdjustmentScreen()
                }

                "Settings" -> {

                    SettingsScreen()
                }

                "Employees" -> {

                    if (sessionManager.isOwner()) {

                        EmployeeManagementScreen(
                            repository = repository,
                            ownerUserId = sessionManager.getUserId()
                        )

                    } else {

                        selectedModule = null
                    }
                }

                else -> {

                    PavanDashboard(
                        isOwner = sessionManager.isOwner(),
                        onMenuClick = { title ->
                            selectedModule = title
                        }
                    )
                }
            }
        }
    }
}

@Composable
fun PavanDashboard(
    isOwner: Boolean,
    onMenuClick: (String) -> Unit
) {

    val context = LocalContext.current

    val database = remember {
        AppDatabase.getDatabase(context)
    }

    // LIVE DATABASE DATA

    val purchases by database.purchaseDao()
        .getAllPurchases()
        .collectAsState(initial = emptyList())

    val sales by database.saleDao()
        .getAllSales()
        .collectAsState(initial = emptyList())

    val customerSummaries by database.partyDao()
        .getCustomerLedgerSummaries()
        .collectAsState(initial = emptyList())

    val supplierSummaries by database.partyDao()
        .getSupplierLedgerSummaries()
        .collectAsState(initial = emptyList())

    val ledgerEntries by database.customerLedgerDao()
        .getAllLedgerEntries()
        .collectAsState(initial = emptyList())

    val cashFlowEntries by database.cashFlowDao()
        .getAllEntries()
        .collectAsState(initial = emptyList())

    val products by database.productDao()
        .getAllProducts()
        .collectAsState(initial = emptyList())

    val stocks by database.stockDao()
        .getAllStock()
        .collectAsState(initial = emptyList())

    // TODAY'S DATE RANGE

    val todayRange = remember {

        val calendar = Calendar.getInstance()

        calendar.set(Calendar.HOUR_OF_DAY, 0)
        calendar.set(Calendar.MINUTE, 0)
        calendar.set(Calendar.SECOND, 0)
        calendar.set(Calendar.MILLISECOND, 0)

        val start = calendar.timeInMillis

        calendar.add(Calendar.DAY_OF_MONTH, 1)

        val end = calendar.timeInMillis - 1

        start..end
    }

    // TODAY'S PURCHASE TOTAL

    val todayPurchaseTotal = purchases
        .filter {
            it.purchaseDate in todayRange
        }
        .sumOf {
            it.totalAmount
        }

    // TODAY'S SALES TOTAL

    val todaySalesTotal = sales
        .filter {
            it.saleDate in todayRange
        }
        .sumOf {
            it.totalAmount
        }

    // CUSTOMER OUTSTANDING BALANCE

    val customerDue = customerSummaries
        .filter {
            it.outstandingBalance > 0.0
        }
        .sumOf {
            it.outstandingBalance
        }

    // SUPPLIER PENDING BALANCE

    val supplierDue = supplierSummaries
        .filter {
            it.outstandingBalance > 0.0
        }
        .sumOf {
            it.outstandingBalance
        }

    // CURRENT ESTIMATED STOCK VALUE

    val stockMap = remember(stocks) {
        stocks.associateBy {
            it.productId
        }
    }

    var totalStockValue = 0.0
    var valuedProductCount = 0
    var unvaluedProductCount = 0

    products.forEach { product ->

        val stock = stockMap[product.id]

        val productPurchases = purchases.filter {
            it.productId == product.id
        }

        val purchaseAmount = productPurchases.sumOf {
            it.totalAmount
        }

        val purchasedWeight = productPurchases.sumOf {
            it.totalWeightKg
        }

        val purchasedQuantity = productPurchases.sumOf {
            it.quantity
        }

        val availableWeight = stock?.availableWeightKg ?: 0.0
        val availableQuantity = stock?.availableQuantity ?: 0.0

        val averageRate = if (product.weightEnabled) {

            if (purchasedWeight > 0.000001) {
                purchaseAmount / purchasedWeight
            } else {
                null
            }

        } else if (product.quantityEnabled) {

            if (purchasedQuantity > 0.000001) {
                purchaseAmount / purchasedQuantity
            } else {
                null
            }

        } else {
            null
        }

        val productStockValue = averageRate?.let { rate ->

            if (product.weightEnabled) {
                availableWeight * rate
            } else if (product.quantityEnabled) {
                availableQuantity * rate
            } else {
                null
            }
        }

        if (productStockValue != null) {
            totalStockValue += productStockValue
            valuedProductCount++
        } else {
            unvaluedProductCount++
        }
    }

    val stockValueText = if (valuedProductCount > 0) {

        String.format(
            Locale.US,
            "₹%,.2f",
            totalStockValue
        )

    } else {
        "Not Available"
    }

    // TODAY'S CASH MOVEMENT

    val purchasePaidToday = ledgerEntries
        .filter {
            it.transactionDate in todayRange &&
                    (
                            it.transactionType == "PURCHASE" ||
                                    it.transactionType == "SUPPLIER_PAYMENT"
                            )
        }
        .sumOf {
            it.debitAmount
        }

    val salesCollectedToday = ledgerEntries
        .filter {
            it.transactionDate in todayRange &&
                    (
                            it.transactionType == "SALE" ||
                                    it.transactionType == "PAYMENT"
                            )
        }
        .sumOf {
            it.creditAmount
        }

    val otherReceivedToday = cashFlowEntries
        .filter {
            it.transactionDate in todayRange &&
                    it.transactionType == "CASH_IN"
        }
        .sumOf {
            it.amount
        }

    val otherPaidToday = cashFlowEntries
        .filter {
            it.transactionDate in todayRange &&
                    it.transactionType == "CASH_OUT"
        }
        .sumOf {
            it.amount
        }

    val todayNetCashMovement =
        salesCollectedToday +
                otherReceivedToday -
                purchasePaidToday -
                otherPaidToday

    fun formatCurrency(amount: Double): String {
        return String.format(
            Locale.US,
            "₹%,.2f",
            amount
        )
    }

    val menuItems = buildList {

        add(
            DashboardItem(
                "Purchase",
                Icons.Default.ShoppingCart,
                Color(0xFF1976D2)
            )
        )

        add(
            DashboardItem(
                "Sales",
                Icons.Default.PointOfSale,
                Color(0xFF00897B)
            )
        )

        add(
            DashboardItem(
                "Customers",
                Icons.Default.People,
                Color(0xFF8E24AA)
            )
        )

        add(
            DashboardItem(
                "Suppliers",
                Icons.Default.LocalShipping,
                Color(0xFFEF6C00)
            )
        )

        add(
            DashboardItem(
                "Inventory",
                Icons.Default.Warehouse,
                Color(0xFF546E7A)
            )
        )

        add(
            DashboardItem(
                "Stock Adjustment",
                Icons.Default.Edit,
                Color(0xFF00838F)
            )
        )

        add(
            DashboardItem(
                "Cash Flow",
                Icons.Default.AccountBalanceWallet,
                Color(0xFF2E7D32)
            )
        )

        add(
            DashboardItem(
                "Reports",
                Icons.Default.BarChart,
                Color(0xFF5E35B1)
            )
        )

        add(
            DashboardItem(
                "Settings",
                Icons.Default.Settings,
                Color(0xFF455A64)
            )
        )

        if (isOwner) {
            add(
                DashboardItem(
                    "Employees",
                    Icons.Default.People,
                    Color(0xFF3949AB)
                )
            )
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFFF3F5F9))
            .padding(16.dp)
    ) {

        Text(
            "Welcome Back!",
            fontSize = 23.sp,
            fontWeight = FontWeight.Bold,
            color = Color(0xFF172B4D)
        )

        Text(
            "APMC YARD, VIJAYAPUR",
            fontSize = 13.sp,
            color = Color.Gray
        )

        Spacer(modifier = Modifier.height(18.dp))

        Text(
            "Business Overview",
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold
        )

        Spacer(modifier = Modifier.height(12.dp))

        // FIRST ROW

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {

            SummaryCard(
                "Today's Sales",
                formatCurrency(todaySalesTotal),
                Color(0xFF00897B),
                Modifier.weight(1f)
            )

            SummaryCard(
                "Today's Purchase",
                formatCurrency(todayPurchaseTotal),
                Color(0xFF1976D2),
                Modifier.weight(1f)
            )
        }

        Spacer(modifier = Modifier.height(10.dp))

        // SECOND ROW

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {

            SummaryCard(
                "Customer Due",
                formatCurrency(customerDue),
                Color(0xFFE65100),
                Modifier.weight(1f)
            )

            SummaryCard(
                "Supplier Due",
                formatCurrency(supplierDue),
                Color(0xFF8E24AA),
                Modifier.weight(1f)
            )
        }

        Spacer(modifier = Modifier.height(10.dp))

        // THIRD ROW

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {

            SummaryCard(
                "Estimated Stock Value",
                stockValueText,
                Color(0xFF546E7A),
                Modifier.weight(1f)
            )

            SummaryCard(
                "Today's Net Cash",
                formatCurrency(todayNetCashMovement),
                if (todayNetCashMovement >= 0)
                    Color(0xFF2E7D32)
                else
                    Color(0xFFC62828),
                Modifier.weight(1f)
            )
        }

        if (unvaluedProductCount > 0) {

            Text(
                "$unvaluedProductCount product(s) without purchase-cost valuation.",
                fontSize = 11.sp,
                color = Color.Gray,
                modifier = Modifier.padding(top = 5.dp)
            )
        }

        Spacer(modifier = Modifier.height(18.dp))

        Text(
            "Manage Business",
            fontSize = 18.sp,
            fontWeight = FontWeight.Bold
        )

        Spacer(modifier = Modifier.height(12.dp))

        LazyVerticalGrid(
            columns = GridCells.Fixed(2),
            modifier = Modifier.fillMaxSize(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {

            items(menuItems) { item ->

                MenuCard(item) {
                    onMenuClick(item.title)
                }
            }
        }
    }
}

@Composable
fun SummaryCard(
    title: String,
    amount: String,
    color: Color,
    modifier: Modifier = Modifier
) {

    Card(
        modifier = modifier.height(100.dp),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(
            containerColor = Color.White
        ),
        elevation = CardDefaults.cardElevation(2.dp)
    ) {

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(12.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {

            Text(
                title,
                fontSize = 12.sp,
                color = Color.Gray
            )

            Text(
                amount,
                fontSize = 17.sp,
                fontWeight = FontWeight.Bold,
                color = color,
                maxLines = 1
            )
        }
    }
}

@Composable
fun MenuCard(
    item: DashboardItem,
    onClick: () -> Unit
) {

    Card(
        modifier = Modifier
            .fillMaxWidth()
            .height(105.dp)
            .clickable {
                onClick()
            },
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(
            containerColor = Color.White
        ),
        elevation = CardDefaults.cardElevation(3.dp)
    ) {

        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {

            Icon(
                imageVector = item.icon,
                contentDescription = item.title,
                tint = item.color,
                modifier = Modifier.size(32.dp)
            )

            Spacer(modifier = Modifier.height(8.dp))

            Text(
                item.title,
                fontWeight = FontWeight.SemiBold,
                fontSize = 14.sp
            )
        }
    }
}

@Composable
fun LogoutThankYouScreen(
    onContinue: () -> Unit
) {

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color(0xFF10254A)),
        contentAlignment = Alignment.Center
    ) {

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            modifier = Modifier.padding(24.dp)
        ) {

            Text(
                text = "PAVAN TRADER'S",
                fontSize = 28.sp,
                fontWeight = FontWeight.Bold,
                color = Color(0xFFFFD700)
            )

            Spacer(modifier = Modifier.height(24.dp))

            Icon(
                imageVector = Icons.Default.CheckCircle,
                contentDescription = "Thank You",
                tint = Color(0xFFFFD700),
                modifier = Modifier.size(65.dp)
            )

            Spacer(modifier = Modifier.height(20.dp))

            Text(
                text = "Thank You!",
                fontSize = 30.sp,
                fontWeight = FontWeight.Bold,
                color = Color.White
            )

            Spacer(modifier = Modifier.height(12.dp))

            Text(
                text = "Thank you for using PAVAN TRADER'S.",
                fontSize = 16.sp,
                color = Color.White
            )

            Text(
                text = "Have a great day!",
                fontSize = 15.sp,
                color = Color(0xFFFFD700)
            )

            Spacer(modifier = Modifier.height(32.dp))

            Button(
                onClick = onContinue,
                colors = ButtonDefaults.buttonColors(
                    containerColor = Color(0xFFFFD700),
                    contentColor = Color(0xFF10254A)
                )
            ) {
                Text(
                    text = "Continue to Login",
                    fontWeight = FontWeight.Bold
                )
            }
        }
    }
}