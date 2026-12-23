
package com.example.pavantraders.data.repository

import com.google.android.gms.tasks.Task
import com.google.firebase.auth.EmailAuthProvider
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.firestore.FirebaseFirestore
import kotlinx.coroutines.suspendCancellableCoroutine
import java.security.MessageDigest
import java.util.Locale
import kotlin.coroutines.resume
import kotlin.coroutines.resumeWithException

data class CloudIdentity(
    val uid: String,
    val email: String
)

class CloudIdentityManager {

    private val auth: FirebaseAuth =
        FirebaseAuth.getInstance()

    private val firestore: FirebaseFirestore =
        FirebaseFirestore.getInstance()

    companion object {
        private const val AUTH_DOMAIN =
            "pavan-traders-f4bf4.firebaseapp.com"

        const val BUSINESS_ID =
            "pavan-traders-vijayapur"

        private fun generateOwnerEmail(userId: String): String {
            val cleanUserId =
                userId.trim().lowercase(Locale.US)

            val digest = MessageDigest.getInstance("SHA-256")
                .digest(cleanUserId.toByteArray())

            val hash = digest.joinToString("") {
                "%02x".format(it.toInt() and 0xff)
            }

            return "owner-$hash@$AUTH_DOMAIN"
        }
    }

    suspend fun linkOwnerIdentity(
        userId: String,
        password: String,
        expectedPhoneNumber: String
    ): Result<CloudIdentity> {
        return try {
            require(userId.isNotBlank()) {
                "Owner User ID is required."
            }

            val phoneUser = auth.currentUser
                ?: throw IllegalStateException(
                    "No verified Firebase phone account is signed in."
                )

            val verifiedPhone = phoneUser.phoneNumber
                ?: throw IllegalStateException(
                    "Verified phone number is unavailable."
                )

            if (
                verifiedPhone.replace(" ", "") !=
                expectedPhoneNumber.replace(" ", "")
            ) {
                throw IllegalStateException(
                    "Verified mobile number does not match the registered owner number."
                )
            }

            val ownerEmail = generateOwnerEmail(userId)

            val credential = EmailAuthProvider.getCredential(
                ownerEmail,
                password
            )

            val linkedUser = phoneUser
                .linkWithCredential(credential)
                .awaitResult()
                .user
                ?: throw IllegalStateException(
                    "Unable to link owner identity."
                )

            verifyBusinessMembership(linkedUser.uid)

            Result.success(
                CloudIdentity(linkedUser.uid, ownerEmail)
            )

        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Signs in only to an EXISTING Firebase owner account.
     *
     * It does not create new Firebase accounts during login.
     * The signed-in UID must have an active owner membership
     * in this business.
     */
    suspend fun signInOwner(
        userId: String,
        password: String
    ): Result<CloudIdentity> {
        return try {
            require(userId.isNotBlank()) {
                "Owner User ID is required."
            }

            require(password.isNotBlank()) {
                "Owner password is required."
            }

            val ownerEmail = generateOwnerEmail(userId)

            val user = auth.signInWithEmailAndPassword(
                ownerEmail,
                password
            ).awaitResult().user
                ?: throw IllegalStateException(
                    "Cloud login failed."
                )

            try {
                verifyBusinessMembership(user.uid)
            } catch (e: Exception) {
                auth.signOut()
                throw e
            }

            Result.success(
                CloudIdentity(
                    uid = user.uid,
                    email = ownerEmail
                )
            )

        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Verifies that this Firebase UID belongs to the
     * configured business and has an active owner role.
     */
    suspend fun verifyBusinessMembership(
        uid: String
    ) {
        require(uid.isNotBlank()) {
            "Firebase user ID is missing."
        }

        val membership = firestore
            .collection("businesses")
            .document(BUSINESS_ID)
            .collection("members")
            .document(uid)
            .get()
            .awaitResult()

        if (!membership.exists()) {
            throw SecurityException(
                "This Firebase account is not authorised for PAVAN TRADER'S."
            )
        }

        if (membership.getBoolean("active") != true) {
            throw SecurityException(
                "Your PAVAN TRADER'S account is inactive."
            )
        }

        val role = membership.getString("role")

        if (role != "owner") {
            throw SecurityException(
                "Only the authorised owner account can use this login."
            )
        }
    }

    fun getCurrentUid(): String? {
        return auth.currentUser?.uid
    }

    fun isCloudAuthenticated(): Boolean {
        return auth.currentUser != null
    }

    fun signOut() {
        auth.signOut()
    }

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
                                "Firebase operation failed."
                            )
                    )
                }
            }
        }
}
