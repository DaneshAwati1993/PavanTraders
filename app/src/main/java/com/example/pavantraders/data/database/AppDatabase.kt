package com.example.pavantraders.data.database

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        Product::class,
        Party::class,
        Purchase::class,
        Sale::class,
        ProductStock::class,
        StockMovement::class,
        CustomerLedgerEntry::class,
        CashFlowEntry::class,
        User::class,
        SyncOutboxEntry::class
    ],
    version = 10,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {

    abstract fun productDao(): ProductDao
    abstract fun partyDao(): PartyDao
    abstract fun purchaseDao(): PurchaseDao
    abstract fun saleDao(): SaleDao
    abstract fun stockDao(): StockDao
    abstract fun customerLedgerDao(): CustomerLedgerDao
    abstract fun cashFlowDao(): CashFlowDao
    abstract fun userDao(): UserDao
    abstract fun syncOutboxDao(): SyncOutboxDao

    companion object {

        @Volatile
        private var INSTANCE: AppDatabase? = null

        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(database: SupportSQLiteDatabase) {

                database.execSQL("""
                    CREATE TABLE IF NOT EXISTS parties (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        partyCode TEXT NOT NULL,
                        partyName TEXT NOT NULL,
                        partyType TEXT NOT NULL,
                        mobileNumber TEXT NOT NULL,
                        address TEXT NOT NULL,
                        city TEXT NOT NULL,
                        openingBalance REAL NOT NULL,
                        openingBalanceType TEXT NOT NULL,
                        isActive INTEGER NOT NULL,
                        createdAt INTEGER NOT NULL
                    )
                """)

                database.execSQL("""
                    CREATE UNIQUE INDEX IF NOT EXISTS
                    index_parties_partyCode
                    ON parties (partyCode)
                """)
            }
        }

        private val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(database: SupportSQLiteDatabase) {

                database.execSQL("""
                    CREATE TABLE IF NOT EXISTS purchases (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        purchaseNumber TEXT NOT NULL,
                        supplierId INTEGER NOT NULL,
                        supplierName TEXT NOT NULL,
                        productId INTEGER NOT NULL,
                        productName TEXT NOT NULL,
                        quantity REAL NOT NULL,
                        quantityUnit TEXT NOT NULL,
                        weightPerUnitKg REAL NOT NULL,
                        totalWeightKg REAL NOT NULL,
                        purchaseRate REAL NOT NULL,
                        totalAmount REAL NOT NULL,
                        amountPaid REAL NOT NULL,
                        pendingAmount REAL NOT NULL,
                        paymentMode TEXT NOT NULL,
                        purchaseDate INTEGER NOT NULL,
                        notes TEXT NOT NULL,
                        createdAt INTEGER NOT NULL
                    )
                """)

                database.execSQL("""
                    CREATE UNIQUE INDEX IF NOT EXISTS
                    index_purchases_purchaseNumber
                    ON purchases (purchaseNumber)
                """)

                database.execSQL("""
                    CREATE INDEX IF NOT EXISTS
                    index_purchases_supplierId
                    ON purchases (supplierId)
                """)

                database.execSQL("""
                    CREATE INDEX IF NOT EXISTS
                    index_purchases_productId
                    ON purchases (productId)
                """)
            }
        }

        private val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(database: SupportSQLiteDatabase) {

                database.execSQL("""
                    CREATE TABLE IF NOT EXISTS sales (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        saleNumber TEXT NOT NULL,
                        customerId INTEGER NOT NULL,
                        customerName TEXT NOT NULL,
                        productId INTEGER NOT NULL,
                        productName TEXT NOT NULL,
                        quantity REAL NOT NULL,
                        quantityUnit TEXT NOT NULL,
                        weightPerUnitKg REAL NOT NULL,
                        totalWeightKg REAL NOT NULL,
                        rateUnit TEXT NOT NULL,
                        saleRate REAL NOT NULL,
                        totalAmount REAL NOT NULL,
                        amountReceived REAL NOT NULL,
                        pendingAmount REAL NOT NULL,
                        paymentMode TEXT NOT NULL,
                        saleDate INTEGER NOT NULL,
                        notes TEXT NOT NULL,
                        createdAt INTEGER NOT NULL
                    )
                """)

                database.execSQL("""
                    CREATE UNIQUE INDEX IF NOT EXISTS
                    index_sales_saleNumber
                    ON sales (saleNumber)
                """)

                database.execSQL("""
                    CREATE INDEX IF NOT EXISTS
                    index_sales_customerId
                    ON sales (customerId)
                """)

                database.execSQL("""
                    CREATE INDEX IF NOT EXISTS
                    index_sales_productId
                    ON sales (productId)
                """)
            }
        }

        // VERSION 4 TO 5: STOCK MANAGEMENT
        private val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(database: SupportSQLiteDatabase) {

                database.execSQL("""
                    CREATE TABLE IF NOT EXISTS product_stock (
                        productId INTEGER NOT NULL PRIMARY KEY,
                        availableQuantity REAL NOT NULL,
                        availableWeightKg REAL NOT NULL,
                        updatedAt INTEGER NOT NULL
                    )
                """)

                database.execSQL("""
                    CREATE TABLE IF NOT EXISTS stock_movements (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        productId INTEGER NOT NULL,
                        referenceType TEXT NOT NULL,
                        referenceId INTEGER NOT NULL,
                        referenceNumber TEXT NOT NULL,
                        quantityDelta REAL NOT NULL,
                        weightDeltaKg REAL NOT NULL,
                        notes TEXT NOT NULL,
                        createdAt INTEGER NOT NULL
                    )
                """)

                database.execSQL("""
                    CREATE INDEX IF NOT EXISTS
                    index_stock_movements_productId
                    ON stock_movements (productId)
                """)

                database.execSQL("""
                    CREATE INDEX IF NOT EXISTS
                    index_stock_movements_referenceType_referenceId
                    ON stock_movements (referenceType, referenceId)
                """)

                database.execSQL("""
                    INSERT INTO product_stock (
                        productId,
                        availableQuantity,
                        availableWeightKg,
                        updatedAt
                    )
                    SELECT
                        p.id,
                        p.openingQuantity
                            + COALESCE(pur.totalQuantity, 0)
                            - COALESCE(sal.totalQuantity, 0),
                        p.openingWeightKg
                            + COALESCE(pur.totalWeight, 0)
                            - COALESCE(sal.totalWeight, 0),
                        CAST(strftime('%s', 'now') AS INTEGER) * 1000
                    FROM products p
                    LEFT JOIN (
                        SELECT
                            productId,
                            SUM(quantity) AS totalQuantity,
                            SUM(totalWeightKg) AS totalWeight
                        FROM purchases
                        GROUP BY productId
                    ) pur ON pur.productId = p.id
                    LEFT JOIN (
                        SELECT
                            productId,
                            SUM(quantity) AS totalQuantity,
                            SUM(totalWeightKg) AS totalWeight
                        FROM sales
                        GROUP BY productId
                    ) sal ON sal.productId = p.id
                """)

                database.execSQL("""
                    INSERT INTO stock_movements (
                        productId,
                        referenceType,
                        referenceId,
                        referenceNumber,
                        quantityDelta,
                        weightDeltaKg,
                        notes,
                        createdAt
                    )
                    SELECT
                        id,
                        'OPENING',
                        id,
                        'OPENING-' || id,
                        openingQuantity,
                        openingWeightKg,
                        'Opening stock',
                        createdAt
                    FROM products
                """)

                database.execSQL("""
                    INSERT INTO stock_movements (
                        productId,
                        referenceType,
                        referenceId,
                        referenceNumber,
                        quantityDelta,
                        weightDeltaKg,
                        notes,
                        createdAt
                    )
                    SELECT
                        productId,
                        'PURCHASE',
                        id,
                        purchaseNumber,
                        quantity,
                        totalWeightKg,
                        'Historical purchase',
                        createdAt
                    FROM purchases
                """)

                database.execSQL("""
                    INSERT INTO stock_movements (
                        productId,
                        referenceType,
                        referenceId,
                        referenceNumber,
                        quantityDelta,
                        weightDeltaKg,
                        notes,
                        createdAt
                    )
                    SELECT
                        productId,
                        'SALE',
                        id,
                        saleNumber,
                        -quantity,
                        -totalWeightKg,
                        'Historical sale',
                        createdAt
                    FROM sales
                """)
            }
        }

        // VERSION 5 TO 6: CUSTOMER AND SUPPLIER LEDGERS
        private val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(database: SupportSQLiteDatabase) {

                database.execSQL("""
                    CREATE TABLE IF NOT EXISTS customer_ledger_entries (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        customerId INTEGER NOT NULL,
                        customerName TEXT NOT NULL,
                        transactionType TEXT NOT NULL,
                        referenceId INTEGER NOT NULL,
                        referenceNumber TEXT NOT NULL,
                        debitAmount REAL NOT NULL,
                        creditAmount REAL NOT NULL,
                        paymentMode TEXT NOT NULL,
                        notes TEXT NOT NULL,
                        transactionDate INTEGER NOT NULL,
                        createdAt INTEGER NOT NULL
                    )
                """)

                database.execSQL("""
                    CREATE INDEX IF NOT EXISTS
                    index_customer_ledger_entries_customerId
                    ON customer_ledger_entries (customerId)
                """)

                database.execSQL("""
                    CREATE INDEX IF NOT EXISTS
                    index_customer_ledger_entries_transactionDate
                    ON customer_ledger_entries (transactionDate)
                """)

                database.execSQL("""
                    CREATE INDEX IF NOT EXISTS
                    index_customer_ledger_entries_transactionType_referenceId
                    ON customer_ledger_entries (transactionType, referenceId)
                """)

                database.execSQL("""
                    INSERT INTO customer_ledger_entries (
                        customerId,
                        customerName,
                        transactionType,
                        referenceId,
                        referenceNumber,
                        debitAmount,
                        creditAmount,
                        paymentMode,
                        notes,
                        transactionDate,
                        createdAt
                    )
                    SELECT
                        id,
                        partyName,
                        'OPENING',
                        id,
                        'OPENING-' || id,
                        CASE
                            WHEN openingBalanceType = 'RECEIVABLE'
                            THEN openingBalance
                            ELSE 0
                        END,
                        CASE
                            WHEN openingBalanceType = 'PAYABLE'
                            THEN openingBalance
                            ELSE 0
                        END,
                        '',
                        'Opening customer balance migrated',
                        createdAt,
                        createdAt
                    FROM parties
                    WHERE partyType = 'CUSTOMER'
                      AND openingBalance > 0
                      AND openingBalanceType IN ('RECEIVABLE', 'PAYABLE')
                """)

                database.execSQL("""
                    INSERT INTO customer_ledger_entries (
                        customerId,
                        customerName,
                        transactionType,
                        referenceId,
                        referenceNumber,
                        debitAmount,
                        creditAmount,
                        paymentMode,
                        notes,
                        transactionDate,
                        createdAt
                    )
                    SELECT
                        customerId,
                        customerName,
                        'SALE',
                        id,
                        saleNumber,
                        totalAmount,
                        amountReceived,
                        paymentMode,
                        notes,
                        saleDate,
                        createdAt
                    FROM sales
                """)
            }
        }

        // VERSION 6 TO 7: CASH FLOW MANAGEMENT
        private val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(database: SupportSQLiteDatabase) {

                database.execSQL("""
                    CREATE TABLE IF NOT EXISTS cash_flow_entries (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        transactionType TEXT NOT NULL,
                        category TEXT NOT NULL,
                        amount REAL NOT NULL,
                        paymentMode TEXT NOT NULL,
                        fromAccount TEXT NOT NULL,
                        toAccount TEXT NOT NULL,
                        partyId INTEGER NOT NULL,
                        partyName TEXT NOT NULL,
                        referenceType TEXT NOT NULL,
                        referenceId INTEGER NOT NULL,
                        referenceNumber TEXT NOT NULL,
                        notes TEXT NOT NULL,
                        transactionDate INTEGER NOT NULL,
                        createdAt INTEGER NOT NULL
                    )
                """)

                database.execSQL("""
                    CREATE INDEX IF NOT EXISTS
                    index_cash_flow_entries_transactionDate
                    ON cash_flow_entries (transactionDate)
                """)

                database.execSQL("""
                    CREATE INDEX IF NOT EXISTS
                    index_cash_flow_entries_transactionType
                    ON cash_flow_entries (transactionType)
                """)

                database.execSQL("""
                    CREATE INDEX IF NOT EXISTS
                    index_cash_flow_entries_referenceType_referenceId
                    ON cash_flow_entries (referenceType, referenceId)
                """)

                database.execSQL("""
                    CREATE INDEX IF NOT EXISTS
                    index_cash_flow_entries_fromAccount
                    ON cash_flow_entries (fromAccount)
                """)

                database.execSQL("""
                    CREATE INDEX IF NOT EXISTS
                    index_cash_flow_entries_toAccount
                    ON cash_flow_entries (toAccount)
                """)
            }
        }

        // VERSION 7 TO 8: PRODUCT-WISE LOW STOCK THRESHOLDS
        private val MIGRATION_7_8 = object : Migration(7, 8) {
            override fun migrate(database: SupportSQLiteDatabase) {

                database.execSQL("""
                    ALTER TABLE products
                    ADD COLUMN minimumStockQuantity
                    REAL NOT NULL DEFAULT 0.0
                """)

                database.execSQL("""
                    ALTER TABLE products
                    ADD COLUMN minimumStockWeightKg
                    REAL NOT NULL DEFAULT 0.0
                """)
            }
        }

        // VERSION 8 TO 9: USER LOGIN MANAGEMENT
        private val MIGRATION_8_9 = object : Migration(8, 9) {
            override fun migrate(database: SupportSQLiteDatabase) {

                database.execSQL("""
                    CREATE TABLE IF NOT EXISTS users (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        userId TEXT NOT NULL,
                        passwordHash TEXT NOT NULL,
                        passwordSalt TEXT NOT NULL,
                        role TEXT NOT NULL,
                        isActive INTEGER NOT NULL,
                        createdAt INTEGER NOT NULL,
                        updatedAt INTEGER NOT NULL
                    )
                """)

                database.execSQL("""
                    CREATE UNIQUE INDEX IF NOT EXISTS
                    index_users_userId
                    ON users (userId)
                """)
            }
        }

        // VERSION 9 TO 10: LOCAL QUEUE FOR AUTOMATIC CLOUD SYNCHRONIZATION
        private val MIGRATION_9_10 = object : Migration(9, 10) {
            override fun migrate(database: SupportSQLiteDatabase) {

                database.execSQL("""
                    CREATE TABLE IF NOT EXISTS sync_outbox (
                        id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        entityType TEXT NOT NULL,
                        entityId TEXT NOT NULL,
                        operation TEXT NOT NULL,
                        queuedAt INTEGER NOT NULL,
                        attemptCount INTEGER NOT NULL,
                        lastError TEXT NOT NULL
                    )
                """)

                database.execSQL("""
                    CREATE UNIQUE INDEX IF NOT EXISTS
                    index_sync_outbox_entityType_entityId
                    ON sync_outbox (entityType, entityId)
                """)
            }
        }

        fun getDatabase(context: Context): AppDatabase {

            return INSTANCE ?: synchronized(this) {

                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "pavan_traders_database"
                )
                    .addMigrations(
                        MIGRATION_1_2,
                        MIGRATION_2_3,
                        MIGRATION_3_4,
                        MIGRATION_4_5,
                        MIGRATION_5_6,
                        MIGRATION_6_7,
                        MIGRATION_7_8,
                        MIGRATION_8_9,
                        MIGRATION_9_10
                    )
                    .build()

                INSTANCE = instance
                instance
            }
        }

        // Close the current database before a restore operation.
        fun closeDatabase() {
            synchronized(this) {
                INSTANCE?.close()
                INSTANCE = null
            }
        }
    }
}