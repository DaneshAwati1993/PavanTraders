
package com.example.pavantraders.data.backup

import android.content.Context
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import java.util.concurrent.TimeUnit

object BackupScheduler {

    private const val DAILY_BACKUP_WORK =
        "pavan_traders_daily_automatic_backup"

    fun scheduleDailyBackup(context: Context) {

        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.NOT_REQUIRED)
            .build()

        val backupRequest =
            PeriodicWorkRequestBuilder<DailyBackupWorker>(
                1,
                TimeUnit.DAYS
            )
                .setConstraints(constraints)
                .build()

        WorkManager.getInstance(context.applicationContext)
            .enqueueUniquePeriodicWork(
                DAILY_BACKUP_WORK,
                ExistingPeriodicWorkPolicy.KEEP,
                backupRequest
            )
    }
}
