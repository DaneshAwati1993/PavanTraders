
package com.example.pavantraders.data.backup

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.net.Uri
import com.example.pavantraders.data.database.AppDatabase
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

class DatabaseBackupManager(context: Context) {

    private val appContext = context.applicationContext

    private val databaseFile: File
        get() = appContext.getDatabasePath("pavan_traders_database")

    private val requiredTables = setOf(
        "products",
        "parties",
        "purchases",
        "sales",
        "product_stock",
        "stock_movements",
        "customer_ledger_entries",
        "cash_flow_entries"
    )

    /**
     * Creates a complete database backup at the selected document URI.
     */
    suspend fun createBackup(destinationUri: Uri): Result<Unit> =
        withContext(Dispatchers.IO) {

            var databaseClosed = false

            val result = try {
                val database = AppDatabase.getDatabase(appContext)

                checkpointDatabase(database)

                AppDatabase.closeDatabase()
                databaseClosed = true

                if (!databaseFile.exists()) {
                    error("Database file was not found.")
                }

                val output = appContext.contentResolver
                    .openOutputStream(destinationUri, "wt")
                    ?: error("Unable to open the selected backup location.")

                output.use { stream ->
                    databaseFile.inputStream().use { input ->
                        input.copyTo(stream)
                    }
                }

                Result.success(Unit)

            } catch (e: Exception) {
                Result.failure(e)
            }

            if (databaseClosed) {
                try {
                    AppDatabase.getDatabase(appContext)
                        .openHelper.writableDatabase
                } catch (e: Exception) {
                    return@withContext Result.failure(
                        IllegalStateException(
                            "Backup operation finished, but the database could not be reopened.",
                            e
                        )
                    )
                }
            }

            result
        }

    /**
     * Creates an automatic local database backup.
     */
    suspend fun createAutomaticBackup(
        destinationFile: File
    ): Result<Unit> = withContext(Dispatchers.IO) {

        var databaseClosed = false

        val result = try {

            // Ensure the backup folder exists.
            val parent = destinationFile.parentFile
                ?: error("Backup folder is unavailable.")

            if (!parent.exists() && !parent.mkdirs()) {
                error("Unable to create automatic backup folder.")
            }

            // Checkpoint database changes before copying.
            val database = AppDatabase.getDatabase(appContext)

            checkpointDatabase(database)

            // Close Room before copying the database file.
            AppDatabase.closeDatabase()
            databaseClosed = true

            if (!databaseFile.exists()) {
                error("Database file was not found.")
            }

            // Create the automatic backup.
            databaseFile.copyTo(
                destinationFile,
                overwrite = true
            )

            if (destinationFile.length() == 0L) {
                error("Automatic backup file is empty.")
            }

            Result.success(Unit)

        } catch (e: Exception) {

            destinationFile.delete()

            Result.failure(e)
        }

        // Always reopen Room after the backup operation.
        if (databaseClosed) {
            try {
                AppDatabase.getDatabase(appContext)
                    .openHelper.writableDatabase

            } catch (e: Exception) {

                destinationFile.delete()

                return@withContext Result.failure(
                    IllegalStateException(
                        "Automatic backup finished, but the database could not be reopened.",
                        e
                    )
                )
            }
        }

        result
    }

    /**
     * Restores a database backup after validating it.
     * A safety copy is retained until the restored database opens successfully.
     */
    suspend fun restoreBackup(sourceUri: Uri): Result<Unit> =
        withContext(Dispatchers.IO) {

            val backupFile = File.createTempFile(
                "pavan_backup_",
                ".db",
                appContext.cacheDir
            )

            val safetyFile = File.createTempFile(
                "pavan_safety_",
                ".db",
                appContext.cacheDir
            )

            var databaseClosed = false

            val result = try {

                // Copy the selected backup into temporary app storage.
                val input = appContext.contentResolver
                    .openInputStream(sourceUri)
                    ?: error("Unable to read the selected backup file.")

                input.use { inputStream ->
                    backupFile.outputStream().use { outputStream ->
                        inputStream.copyTo(outputStream)
                    }
                }

                // Validate before touching the current database.
                validateBackup(backupFile)

                val database = AppDatabase.getDatabase(appContext)

                checkpointDatabase(database)

                AppDatabase.closeDatabase()
                databaseClosed = true

                if (!databaseFile.exists()) {
                    error("Current database file was not found.")
                }

                // Preserve the current database before replacing it.
                databaseFile.copyTo(safetyFile, overwrite = true)

                deleteDatabaseSidecars()

                // Replace the database with the validated backup.
                backupFile.copyTo(databaseFile, overwrite = true)

                try {
                    // Force Room to open and validate the restored database.
                    AppDatabase.getDatabase(appContext)
                        .openHelper.writableDatabase

                    databaseClosed = false

                    Result.success(Unit)

                } catch (restoreException: Exception) {

                    // Close the failed restored database.
                    AppDatabase.closeDatabase()
                    databaseClosed = true

                    // Restore the original database.
                    safetyFile.copyTo(databaseFile, overwrite = true)
                    deleteDatabaseSidecars()

                    // Reopen the original database.
                    AppDatabase.getDatabase(appContext)
                        .openHelper.writableDatabase

                    databaseClosed = false

                    throw IllegalStateException(
                        "Restore failed. Your previous database has been restored.",
                        restoreException
                    )
                }

            } catch (e: Exception) {
                Result.failure(e)

            } finally {
                backupFile.delete()
                safetyFile.delete()
            }

            // Ensure Room is reopened if an earlier operation failed.
            if (databaseClosed) {
                try {
                    AppDatabase.getDatabase(appContext)
                        .openHelper.writableDatabase

                } catch (e: Exception) {
                    return@withContext Result.failure(
                        IllegalStateException(
                            "The database could not be reopened. Please do not close the app.",
                            e
                        )
                    )
                }
            }

            result
        }

    /**
     * Checkpoints committed WAL data before closing Room.
     */
    private fun checkpointDatabase(database: AppDatabase) {

        database.openHelper.writableDatabase
            .query("PRAGMA wal_checkpoint(FULL)")
            .use { cursor ->

                if (cursor.moveToFirst() && cursor.getInt(0) != 0) {
                    error("Database checkpoint is busy. Please try again.")
                }
            }
    }

    /**
     * Checks the backup file's SQLite integrity, database version,
     * and required application tables.
     */
    private fun validateBackup(file: File) {

        if (!file.exists() || file.length() == 0L) {
            error("The selected backup file is empty or invalid.")
        }

        val sqlite = SQLiteDatabase.openDatabase(
            file.absolutePath,
            null,
            SQLiteDatabase.OPEN_READONLY
        )

        sqlite.use { database ->

            val version = database.rawQuery(
                "PRAGMA user_version",
                null
            ).use { cursor ->
                if (cursor.moveToFirst()) cursor.getInt(0) else 0
            }

            if (version != 8) {
                error(
                    "Unsupported backup database version: $version. " +
                            "This app currently requires version 8."
                )
            }

            val tables = mutableSetOf<String>()

            database.rawQuery(
                "SELECT name FROM sqlite_master WHERE type = 'table'",
                null
            ).use { cursor ->
                while (cursor.moveToNext()) {
                    tables.add(cursor.getString(0))
                }
            }

            val missingTables = requiredTables - tables

            if (missingTables.isNotEmpty()) {
                error(
                    "This backup is missing required tables: " +
                            missingTables.joinToString()
                )
            }

            val integrity = database.rawQuery(
                "PRAGMA quick_check",
                null
            ).use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0) else "unknown"
            }

            if (!integrity.equals("ok", ignoreCase = true)) {
                error("Backup database integrity check failed.")
            }
        }
    }

    /**
     * Removes SQLite sidecar files only after Room has been closed.
     */
    private fun deleteDatabaseSidecars() {

        File(databaseFile.absolutePath + "-wal").delete()
        File(databaseFile.absolutePath + "-shm").delete()
        File(databaseFile.absolutePath + "-journal").delete()
    }
}
