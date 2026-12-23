package com.example.pavantraders.data.repository

import com.google.android.gms.tasks.Task
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.ListenerRegistration
import com.google.firebase.firestore.QuerySnapshot
import com.google.firebase.firestore.SetOptions
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

class FirebaseSyncManager {

    companion object {
        const val BUSINESS_ID = "pavan-traders-vijayapur"

        private const val COLLECTION_PRODUCTS = "products"
        private const val COLLECTION_PARTIES = "parties"
        private const val COLLECTION_PURCHASES = "purchases"
        private const val COLLECTION_SALES = "sales"
        private const val COLLECTION_STOCK = "stock"
        private const val COLLECTION_STOCK_MOVEMENTS = "stock_movements"
        private const val COLLECTION_LEDGER = "ledger_entries"
        private const val COLLECTION_CASH_FLOW = "cash_flow"

        private val ALLOWED_COLLECTIONS = setOf(
            COLLECTION_PRODUCTS,
            COLLECTION_PARTIES,
            COLLECTION_PURCHASES,
            COLLECTION_SALES,
            COLLECTION_STOCK,
            COLLECTION_STOCK_MOVEMENTS,
            COLLECTION_LEDGER,
            COLLECTION_CASH_FLOW
        )
    }

    private val auth: FirebaseAuth =
        FirebaseAuth.getInstance()

    private val firestore: FirebaseFirestore =
        FirebaseFirestore.getInstance()

    private fun requireSignedInUid(): String {
        return auth.currentUser?.uid
            ?: throw IllegalStateException(
                "Please sign in to your business account before syncing."
            )
    }

    private fun businessDocument() =
        firestore.collection("businesses")
            .document(BUSINESS_ID)

    private fun requireAllowedCollection(collection: String) {
        require(collection in ALLOWED_COLLECTIONS) {
            "Unsupported synchronization collection: $collection"
        }
    }

    /**
     * Confirms that the signed-in Firebase account is an active
     * member of the PAVAN TRADER'S business.
     */
    suspend fun verifyBusinessAccess(): Result<String> {
        return try {
            val uid = requireSignedInUid()

            val businessSnapshot =
                businessDocument().get().awaitResult()

            check(businessSnapshot.exists()) {
                "Business account was not found."
            }

            check(businessSnapshot.getBoolean("active") == true) {
                "This business account is inactive."
            }

            val memberSnapshot =
                businessDocument()
                    .collection("members")
                    .document(uid)
                    .get()
                    .awaitResult()

            check(memberSnapshot.exists()) {
                "This Firebase account is not registered as a business member."
            }

            check(memberSnapshot.getBoolean("active") == true) {
                "Your business access has been deactivated."
            }

            val role = memberSnapshot.getString("role")
                ?: throw IllegalStateException(
                    "Your business role is missing."
                )

            Result.success(role)

        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Returns the Firestore collection belonging only to this business.
     */
    private fun businessCollection(collection: String) =
        businessDocument().collection(collection)

    /**
     * Uploads or updates one document.
     *
     * Document IDs must be stable business identifiers such as
     * productCode, partyCode, purchaseNumber or saleNumber.
     */
    suspend fun uploadDocument(
        collection: String,
        documentId: String,
        data: Map<String, Any?>
    ): Result<Unit> {
        return try {
            requireAllowedCollection(collection)

            require(documentId.isNotBlank()) {
                "A stable document ID is required."
            }

            val uid = requireSignedInUid()

            val access = verifyBusinessAccess()

            if (access.isFailure) {
                throw access.exceptionOrNull()
                    ?: IllegalStateException(
                        "Business access verification failed."
                    )
            }

            val documentData = HashMap(data)

            documentData["syncUpdatedAt"] =
                System.currentTimeMillis()

            documentData["syncUpdatedBy"] = uid

            documentData["isDeleted"] =
                documentData["isDeleted"] ?: false

            businessCollection(collection)
                .document(documentId)
                .set(documentData, SetOptions.merge())
                .awaitResult()

            Result.success(Unit)

        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Reads all documents in one business collection.
     * Used for the first-time download on a new device.
     */
    suspend fun downloadCollection(
        collection: String
    ): Result<QuerySnapshot> {
        return try {
            requireAllowedCollection(collection)

            val access = verifyBusinessAccess()

            if (access.isFailure) {
                throw access.exceptionOrNull()
                    ?: IllegalStateException(
                        "Business access verification failed."
                    )
            }

            val snapshot =
                businessCollection(collection)
                    .get()
                    .awaitResult()

            Result.success(snapshot)

        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Listens for remote changes in real time.
     *
     * The caller must apply received documents to Room without
     * creating new outgoing synchronization events.
     */
    suspend fun listenToCollection(
        collection: String,
        onChange: (QuerySnapshot) -> Unit,
        onError: (Exception) -> Unit
    ): Result<ListenerRegistration> {
        return try {
            requireAllowedCollection(collection)

            val access = verifyBusinessAccess()

            if (access.isFailure) {
                throw access.exceptionOrNull()
                    ?: IllegalStateException(
                        "Business access verification failed."
                    )
            }

            val registration =
                businessCollection(collection)
                    .addSnapshotListener { snapshot, error ->

                        if (error != null) {
                            onError(error)
                            return@addSnapshotListener
                        }

                        if (snapshot != null) {
                            onChange(snapshot)
                        }
                    }

            Result.success(registration)

        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Soft-deletes a remote document.
     * The record remains available for synchronization and auditing.
     */
    suspend fun deactivateDocument(
        collection: String,
        documentId: String
    ): Result<Unit> {
        return uploadDocument(
            collection = collection,
            documentId = documentId,
            data = mapOf(
                "isDeleted" to true,
                "deletedAt" to System.currentTimeMillis()
            )
        )
    }

    fun isSignedIn(): Boolean =
        auth.currentUser != null

    fun currentUserId(): String? =
        auth.currentUser?.uid

    private suspend fun <T> Task<T>.awaitResult(): T =
        suspendCancellableCoroutine { continuation ->

            addOnCompleteListener { task ->

                if (!continuation.isActive) {
                    return@addOnCompleteListener
                }

                if (task.isSuccessful) {
                    continuation.resume(task.result)
                } else {
                    continuation.resumeWithException(
                        task.exception
                            ?: Exception(
                                "Firebase synchronization request failed."
                            )
                    )
                }
            }
        }
}