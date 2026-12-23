package com.example.pavantraders.data.repository

import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import com.example.pavantraders.data.database.AppDatabase
import com.google.firebase.auth.FirebaseAuth
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.concurrent.TimeUnit

object FirebaseSyncScheduler {

    private const val PERIODIC_SYNC_NAME =
        "pavan_traders_periodic_firebase_sync"

    private const val IMMEDIATE_SYNC_NAME =
        "pavan_traders_immediate_firebase_sync"

    private const val TAG = "PavanFirebaseSync"

    @Volatile
    private var activeSession: FirebaseSyncSession? = null

    @Volatile
    private var sessionScope: CoroutineScope? = null

    @Volatile
    private var sessionJob: kotlinx.coroutines.Job? = null

    @Volatile
    private var preferencesListener:
            SharedPreferences.OnSharedPreferenceChangeListener? = null

    private fun networkConstraints(): Constraints {
        return Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()
    }

    fun requestImmediateSync(context: Context) {

        val session = SessionManager(context)

        if (
            !session.isLoggedIn() ||
            !session.isOwner()
        ) return

        if (
            FirebaseAuth.getInstance().currentUser == null
        ) return

        val request =
            OneTimeWorkRequestBuilder<FirebaseSyncWorker>()
                .setConstraints(networkConstraints())
                .setBackoffCriteria(
                    BackoffPolicy.EXPONENTIAL,
                    30,
                    TimeUnit.SECONDS
                )
                .build()

        WorkManager.getInstance(
            context.applicationContext
        ).enqueueUniqueWork(
            IMMEDIATE_SYNC_NAME,
            ExistingWorkPolicy.APPEND_OR_REPLACE,
            request
        )
    }

    fun schedulePeriodicSync(context: Context) {

        val session = SessionManager(context)

        if (
            !session.isLoggedIn() ||
            !session.isOwner()
        ) return

        if (
            FirebaseAuth.getInstance().currentUser == null
        ) return

        val request =
            PeriodicWorkRequestBuilder<FirebaseSyncWorker>(
                15,
                TimeUnit.MINUTES
            )
                .setConstraints(networkConstraints())
                .setBackoffCriteria(
                    BackoffPolicy.EXPONENTIAL,
                    30,
                    TimeUnit.SECONDS
                )
                .build()

        WorkManager.getInstance(
            context.applicationContext
        ).enqueueUniquePeriodicWork(
            PERIODIC_SYNC_NAME,
            ExistingPeriodicWorkPolicy.KEEP,
            request
        )
    }

    fun startSync(context: Context) {

        val appContext = context.applicationContext
        val localSession = SessionManager(appContext)

        if (
            !localSession.isLoggedIn() ||
            !localSession.isOwner()
        ) return

        if (
            FirebaseAuth.getInstance().currentUser == null
        ) return

        installLogoutListener(appContext)

        schedulePeriodicSync(appContext)

        synchronized(this) {

            if (activeSession != null) return

            val database =
                AppDatabase.getDatabase(appContext)

            val manager =
                FirebaseSyncManager()

            val syncSession =
                FirebaseSyncSession(
                    appContext,
                    database,
                    manager
                )

            val scope =
                CoroutineScope(
                    SupervisorJob() + Dispatchers.IO
                )

            activeSession = syncSession
            sessionScope = scope

            sessionJob = scope.launch {

                try {

                    syncSession.start()

                } catch (error: Exception) {

                    Log.e(
                        TAG,
                        "Initial cloud synchronization failed; retrying shortly.",
                        error
                    )

                    syncSession.stop()

                    synchronized(
                        this@FirebaseSyncScheduler
                    ) {

                        if (activeSession === syncSession) {
                            activeSession = null
                            sessionJob = null
                            sessionScope = null
                        }
                    }

                    delay(30_000)

                    val current =
                        SessionManager(appContext)

                    if (
                        current.isLoggedIn() &&
                        current.isOwner() &&
                        FirebaseAuth.getInstance().currentUser != null
                    ) {
                        startSync(appContext)
                    }
                }
            }
        }
    }

    private fun installLogoutListener(
        context: Context
    ) {

        synchronized(this) {

            if (preferencesListener != null) return

            val preferences =
                context.getSharedPreferences(
                    "pavan_traders_session",
                    Context.MODE_PRIVATE
                )

            val listener =
                SharedPreferences.OnSharedPreferenceChangeListener {
                        _,
                        key ->

                    if (
                        key == null ||
                        key == "is_logged_in" ||
                        key == "user_role"
                    ) {

                        val session =
                            SessionManager(context)

                        if (
                            !session.isLoggedIn() ||
                            !session.isOwner()
                        ) {
                            stopSync(context)
                        }
                    }
                }

            preferencesListener = listener

            preferences.registerOnSharedPreferenceChangeListener(
                listener
            )
        }
    }

    fun stopSync(context: Context) {

        synchronized(this) {

            activeSession?.stop()
            activeSession = null

            sessionJob?.cancel()
            sessionJob = null

            sessionScope?.cancel()
            sessionScope = null
        }

        WorkManager.getInstance(
            context.applicationContext
        ).cancelUniqueWork(IMMEDIATE_SYNC_NAME)

        WorkManager.getInstance(
            context.applicationContext
        ).cancelUniqueWork(PERIODIC_SYNC_NAME)

        FirebaseAuth.getInstance().signOut()
    }
}