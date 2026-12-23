
package com.example.pavantraders.data.backup

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class DailyBackupWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {

        val backupDirectory = File(
            applicationContext.getExternalFilesDir(null)
                ?: applicationContext.filesDir,
            "PavanTradersBackups"
        )

        if (!backupDirectory.exists() && !backupDirectory.mkdirs()) {
            return Result.retry()
        }

        val timestamp = SimpleDateFormat(
            "yyyyMMdd_HHmmss",
            Locale.US
        ).format(Date())

        val backupFile = File(
            backupDirectory,
            "PAVAN_TRADERS_AUTO_$timestamp.db"
        )

        return try {

            val backupResult = DatabaseBackupManager(
                applicationContext
            ).createAutomaticBackup(backupFile)

            if (backupResult.isSuccess) {

                // Retain only the latest seven automatic backups.
                retainLatestSevenBackups(backupDirectory)

                Result.success()

            } else {

                backupFile.delete()
                Result.retry()
            }

        } catch (e: Exception) {

            backupFile.delete()
            Result.retry()
        }
    }

    private fun retainLatestSevenBackups(directory: File) {

        val backupFiles = directory.listFiles { file ->
            file.isFile &&
                    file.name.startsWith("PAVAN_TRADERS_AUTO_") &&
                    file.name.endsWith(".db")
        }?.sortedByDescending { it.lastModified() }
            ?: return

        backupFiles.drop(7).forEach { oldFile ->
            oldFile.delete()
        }
    }
}
