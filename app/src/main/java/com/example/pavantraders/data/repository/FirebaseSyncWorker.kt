package com.example.pavantraders.data.repository

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.example.pavantraders.data.database.AppDatabase
import com.google.firebase.auth.FirebaseAuth

class FirebaseSyncWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {

        return try {

            val session =
                SessionManager(applicationContext)

            if (
                !session.isLoggedIn() ||
                !session.isOwner()
            ) {
                return Result.success(
                    workDataOf(
                        "skipped" to "owner_not_logged_in"
                    )
                )
            }

            if (
                FirebaseAuth.getInstance().currentUser == null
            ) {
                return Result.retry()
            }

            val database =
                AppDatabase.getDatabase(applicationContext)

            val manager =
                FirebaseSyncManager()

            val pendingBeforeUpload =
                database.syncOutboxDao().getPending(100)

            val repository =
                FirebaseSyncRepository(
                    database,
                    manager
                )

            val syncResult =
                repository.processPendingOutbox()

            if (syncResult.isFailure) {
                return Result.retry()
            }

            val publisher =
                FirebaseSyncSnapshotPublisher(
                    database,
                    manager
                )

            if (pendingBeforeUpload.isNotEmpty()) {

                publisher.publishBootstrapRecords(
                    pendingBeforeUpload
                )
            }

            val remainingCount =
                database.syncOutboxDao().getPendingCount()

            if (remainingCount > 0) {

                Result.retry()

            } else {

                if (pendingBeforeUpload.isNotEmpty()) {
                    publisher.reconcileCloudStock()
                }

                Result.success(
                    workDataOf(
                        "uploaded_count" to
                                syncResult.getOrDefault(0),

                        "remaining_count" to 0
                    )
                )
            }

        } catch (_: Exception) {

            Result.retry()
        }
    }
}