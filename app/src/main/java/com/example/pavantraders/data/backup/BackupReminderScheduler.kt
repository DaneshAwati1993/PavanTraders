
package com.example.pavantraders.data.backup

import android.content.Context
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import java.util.concurrent.TimeUnit

object BackupReminderScheduler {

    private const val WEEKLY_REMINDER_WORK =
        "pavan_traders_weekly_backup_reminder"

    fun scheduleWeeklyReminder(context: Context) {

        val reminderRequest =
            PeriodicWorkRequestBuilder<WeeklyBackupReminderWorker>(
                7,
                TimeUnit.DAYS
            ).build()

        WorkManager.getInstance(context.applicationContext)
            .enqueueUniquePeriodicWork(
                WEEKLY_REMINDER_WORK,
                ExistingPeriodicWorkPolicy.KEEP,
                reminderRequest
            )
    }
}
