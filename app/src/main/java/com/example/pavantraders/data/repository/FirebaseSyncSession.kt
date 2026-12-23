package com.example.pavantraders.data.repository

import android.content.Context
import androidx.room.InvalidationTracker
import com.example.pavantraders.data.database.AppDatabase
import com.google.firebase.firestore.ListenerRegistration
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext

class FirebaseSyncSession(
    context: Context,
    private val database: AppDatabase,
    private val manager: FirebaseSyncManager =
        FirebaseSyncManager()
) {

    private val appContext = context.applicationContext

    private val repository =
        FirebaseSyncRepository(database, manager)

    private val importer =
        FirebaseRemoteImportRepository(database)

    private val publisher =
        FirebaseSyncSnapshotPublisher(database, manager)

    private val scope =
        CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val importMutex = Mutex()

    private val registrations =
        mutableListOf<ListenerRegistration>()

    private var outboxObserver:
            InvalidationTracker.Observer? = null

    @Volatile
    private var stopped = false

    private val collections = listOf(
        "products",
        "parties",
        "purchases",
        "sales",
        "stock",
        "stock_movements",
        "ledger_entries",
        "cash_flow"
    )

    suspend fun start() {

        val localSession = SessionManager(appContext)

        if (
            !localSession.isLoggedIn() ||
            !localSession.isOwner()
        ) return

        if (!manager.isSignedIn()) return

        val access = manager.verifyBusinessAccess()

        check(access.isSuccess) {
            access.exceptionOrNull()?.message
                ?: "Business cloud access is unavailable."
        }

        // Download every collection before deciding whether this
        // device should seed an empty cloud.
        val snapshots =
            linkedMapOf<
                    String,
                    com.google.firebase.firestore.QuerySnapshot
                    >()

        collections.forEach { collection ->

            val result =
                manager.downloadCollection(collection)

            snapshots[collection] =
                result.getOrElse { throw it }
        }

        val cloudHasAnyData =
            snapshots.values.any {
                it.documents.isNotEmpty()
            }

        if (!cloudHasAnyData) {

            // First device: upload its existing local database.
            val seeded =
                repository.uploadExistingLocalData()

            check(seeded.isSuccess) {
                seeded.exceptionOrNull()?.message
                    ?: "Initial cloud upload failed."
            }

            publisher.reconcileCloudStock()

        } else {

            // New device: parents first, then dependent records.
            collections.forEach { collection ->

                withContext(Dispatchers.IO) {

                    importMutex.withLock {

                        importer.applySnapshot(
                            collection,
                            snapshots.getValue(collection)
                        )
                    }
                }
            }

            val pendingBeforeUpload =
                database.syncOutboxDao().getPending(100)

            val pendingUpload =
                repository.processPendingOutbox()

            check(pendingUpload.isSuccess) {
                pendingUpload.exceptionOrNull()?.message
                    ?: "Pending changes could not be uploaded."
            }

            publisher.publishBootstrapRecords(
                pendingBeforeUpload
            )

            if (
                database.syncOutboxDao()
                    .getPendingCount() == 0
            ) {
                publisher.reconcileCloudStock()
            }
        }

        if (stopped) return

        startOutboxObserver()
        startListeners()

        FirebaseSyncScheduler.requestImmediateSync(
            appContext
        )
    }

    private fun startOutboxObserver() {

        if (outboxObserver != null) return

        val observer =
            object : InvalidationTracker.Observer(
                "sync_outbox"
            ) {

                override fun onInvalidated(
                    tables: Set<String>
                ) {

                    if (
                        !stopped &&
                        manager.isSignedIn()
                    ) {
                        FirebaseSyncScheduler
                            .requestImmediateSync(appContext)
                    }
                }
            }

        outboxObserver = observer

        database.invalidationTracker.addObserver(
            observer
        )
    }

    private suspend fun startListeners() {

        collections.forEach { collection ->

            if (stopped) return

            val result =
                manager.listenToCollection(
                    collection = collection,

                    onChange = { snapshot ->

                        scope.launch {

                            try {

                                importMutex.withLock {

                                    if (!stopped) {
                                        importer.applySnapshot(
                                            collection,
                                            snapshot
                                        )
                                    }
                                }

                            } catch (_: Exception) {
                                // A later snapshot or next app start retries.
                            }
                        }
                    },

                    onError = { error ->

                        if (!stopped) {
                            android.util.Log.e(
                                "PavanFirebaseSync",
                                "Listener failed: $collection",
                                error
                            )
                        }
                    }
                )

            result.onSuccess { registration ->

                if (stopped) {
                    registration.remove()
                } else {
                    registrations.add(registration)
                }

            }.onFailure { error ->

                android.util.Log.e(
                    "PavanFirebaseSync",
                    "Could not listen to $collection",
                    error
                )
            }
        }
    }

    fun stop() {

        stopped = true

        registrations.forEach {
            it.remove()
        }

        registrations.clear()

        outboxObserver?.let {
            database.invalidationTracker.removeObserver(it)
        }

        outboxObserver = null

        scope.cancel()
    }
}