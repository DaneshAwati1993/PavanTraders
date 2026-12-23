
package com.example.pavantraders.data.repository

import com.example.pavantraders.data.database.AppDatabase
import com.example.pavantraders.data.database.User
import com.google.firebase.auth.FirebaseAuth
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class AuthRepository(
    private val database: AppDatabase
) {

    private val userDao = database.userDao()
    private val firebaseAuth = FirebaseAuth.getInstance()
    private val cloudIdentityManager = CloudIdentityManager()

    private val ownerRecoveryPhone = "+919019696568"

    suspend fun hasOwnerAccount(): Boolean {
        return userDao.getOwnerCount() > 0
    }

    suspend fun getOwnerIdByUserId(userId: String): Result<Long> {
        return try {
            val owner = userDao.getUserByUserId(userId.trim())

            if (
                owner == null ||
                owner.role != "OWNER" ||
                !owner.isActive
            ) {
                Result.failure(
                    Exception("Active Owner account not found.")
                )
            } else {
                Result.success(owner.id)
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private suspend fun isValidOwner(ownerUserId: Long): Boolean {
        val owner = userDao.getUserById(ownerUserId)

        return owner != null &&
                owner.role == "OWNER" &&
                owner.isActive
    }

    private fun isOwnerPhoneVerified(): Boolean {
        val verifiedPhone =
            firebaseAuth.currentUser?.phoneNumber ?: return false

        return verifiedPhone == ownerRecoveryPhone
    }

    // ------------------------------------------------
    // CLOUD IDENTITY
    // ------------------------------------------------

    suspend fun linkOwnerCloudIdentity(
        userId: String,
        password: String
    ): Result<CloudIdentity> {
        return try {
            val owner = userDao.getUserByUserId(userId.trim())
                ?: return Result.failure(
                    Exception("Owner account not found.")
                )

            if (owner.role != "OWNER" || !owner.isActive) {
                return Result.failure(
                    Exception("Only the active owner can link cloud access.")
                )
            }

            val validPassword = PasswordManager.verifyPassword(
                password,
                owner.passwordHash,
                owner.passwordSalt
            )

            if (!validPassword) {
                return Result.failure(
                    Exception("Invalid owner password.")
                )
            }

            cloudIdentityManager.linkOwnerIdentity(
                userId = owner.userId,
                password = password,
                expectedPhoneNumber = ownerRecoveryPhone
            )
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Cloud-first owner login.
     *
     * 1. Authenticate using Firebase.
     * 2. Verify active membership in PAVAN TRADER'S.
     * 3. Find the local owner account.
     * 4. If this is a new device, create the local owner account.
     *
     * Firebase authentication and membership verification happen
     * before a new local owner account is created.
     */
    suspend fun loginOwnerWithCloud(
        userId: String,
        password: String
    ): Result<User> {
        return try {

            val cleanUserId = userId.trim()

            if (cleanUserId.isBlank()) {
                return Result.failure(
                    Exception("Owner User ID is required.")
                )
            }

            if (password.isBlank()) {
                return Result.failure(
                    Exception("Password is required.")
                )
            }

            // STEP 1: Authenticate with Firebase.
            val cloudResult = cloudIdentityManager.signInOwner(
                userId = cleanUserId,
                password = password
            )

            val cloudIdentity = cloudResult.getOrElse {
                return Result.failure(it)
            }

            try {

                // STEP 2: Check whether the local owner exists.
                val existingUser =
                    userDao.getUserByUserId(cleanUserId)

                if (existingUser != null) {

                    // Never convert an employee account into an owner.
                    if (existingUser.role != "OWNER") {
                        throw SecurityException(
                            "This User ID belongs to an employee account."
                        )
                    }

                    if (!existingUser.isActive) {
                        throw SecurityException(
                            "This owner account is inactive."
                        )
                    }

                    // Firebase has verified the password.
                    // Refresh the local password hash so local
                    // credentials remain consistent on this device.
                    val (hash, salt) =
                        PasswordManager.createPasswordHash(password)

                    userDao.updatePassword(
                        userId = existingUser.id,
                        passwordHash = hash,
                        passwordSalt = salt
                    )

                    val refreshedUser =
                        userDao.getUserById(existingUser.id)
                            ?: throw Exception(
                                "Unable to load local owner account."
                            )

                    Result.success(refreshedUser)

                } else {

                    // STEP 3: No local account exists.
                    // Check that the User ID is not already used.
                    if (userDao.userIdExists(cleanUserId) > 0) {
                        throw SecurityException(
                            "This User ID is already used by another account."
                        )
                    }

                    // STEP 4: Create a local owner account only
                    // after Firebase authentication and membership
                    // verification have succeeded.
                    val (hash, salt) =
                        PasswordManager.createPasswordHash(password)

                    val newOwner = User(
                        userId = cleanUserId,
                        passwordHash = hash,
                        passwordSalt = salt,
                        role = "OWNER",
                        isActive = true
                    )

                    val newLocalId =
                        userDao.insertUser(newOwner)

                    val createdUser =
                        userDao.getUserById(newLocalId)
                            ?: throw Exception(
                                "Local owner account creation failed."
                            )

                    Result.success(createdUser)
                }

            } catch (e: Exception) {
                // Do not leave an authenticated Firebase session
                // active if local owner setup fails.
                cloudIdentityManager.signOut()
                throw e
            }

        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Legacy cloud login method.
     *
     * New login screens should use loginOwnerWithCloud().
     */
    suspend fun signInOwnerCloud(
        userId: String,
        password: String
    ): Result<CloudIdentity> {
        return try {

            val owner = userDao.getUserByUserId(userId.trim())
                ?: return Result.failure(
                    Exception("Owner account not found on this device.")
                )

            if (owner.role != "OWNER" || !owner.isActive) {
                return Result.failure(
                    Exception("Only the active owner can access cloud data.")
                )
            }

            val validPassword = PasswordManager.verifyPassword(
                password,
                owner.passwordHash,
                owner.passwordSalt
            )

            if (!validPassword) {
                return Result.failure(
                    Exception("Invalid owner password.")
                )
            }

            cloudIdentityManager.signInOwner(
                userId = owner.userId,
                password = password
            )

        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun isCloudAuthenticated(): Boolean {
        return cloudIdentityManager.isCloudAuthenticated()
    }

    fun getCloudUserId(): String? {
        return cloudIdentityManager.getCurrentUid()
    }

    fun signOutCloud() {
        cloudIdentityManager.signOut()
    }

    // ------------------------------------------------
    // OWNER ACCOUNT
    // ------------------------------------------------

    suspend fun createOwner(
        userId: String,
        password: String
    ): Result<Long> {
        return try {

            if (hasOwnerAccount()) {
                return Result.failure(
                    Exception("Owner account already exists.")
                )
            }

            val cleanUserId = userId.trim()

            if (cleanUserId.isBlank()) {
                return Result.failure(
                    Exception("User ID is required.")
                )
            }

            if (userDao.userIdExists(cleanUserId) > 0) {
                return Result.failure(
                    Exception("This User ID already exists.")
                )
            }

            val (hash, salt) =
                PasswordManager.createPasswordHash(password)

            val user = User(
                userId = cleanUserId,
                passwordHash = hash,
                passwordSalt = salt,
                role = "OWNER"
            )

            Result.success(userDao.insertUser(user))

        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    // ------------------------------------------------
    // LOCAL LOGIN
    // ------------------------------------------------

    suspend fun login(
        userId: String,
        password: String
    ): Result<User> {
        return try {

            val user = userDao.getUserByUserId(userId.trim())
                ?: return Result.failure(
                    Exception("Invalid User ID or password.")
                )

            if (!user.isActive) {
                return Result.failure(
                    Exception("This account is inactive.")
                )
            }

            val valid = PasswordManager.verifyPassword(
                password,
                user.passwordHash,
                user.passwordSalt
            )

            if (!valid) {
                return Result.failure(
                    Exception("Invalid User ID or password.")
                )
            }

            Result.success(user)

        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    // ------------------------------------------------
    // EMPLOYEE MANAGEMENT
    // ------------------------------------------------

    suspend fun createEmployee(
        ownerUserId: Long,
        userId: String,
        password: String
    ): Result<Long> {
        return try {

            if (!isValidOwner(ownerUserId)) {
                return Result.failure(
                    Exception("Only an active owner can create employees.")
                )
            }

            val cleanUserId = userId.trim()

            if (cleanUserId.isBlank()) {
                return Result.failure(
                    Exception("User ID is required.")
                )
            }

            if (userDao.userIdExists(cleanUserId) > 0) {
                return Result.failure(
                    Exception("This User ID already exists.")
                )
            }

            val (hash, salt) =
                PasswordManager.createPasswordHash(password)

            val employee = User(
                userId = cleanUserId,
                passwordHash = hash,
                passwordSalt = salt,
                role = "EMPLOYEE"
            )

            Result.success(userDao.insertUser(employee))

        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    fun getEmployees(
        ownerUserId: Long
    ): Flow<List<User>> {
        return userDao.getAllUsers().map { users ->
            users.filter {
                it.role == "EMPLOYEE"
            }
        }
    }

    suspend fun changePassword(
        ownerUserId: Long,
        employeeUserId: Long,
        newPassword: String
    ): Result<Unit> {
        return try {

            if (!isValidOwner(ownerUserId)) {
                return Result.failure(
                    Exception("Only an active owner can reset passwords.")
                )
            }

            if (!isOwnerPhoneVerified()) {
                return Result.failure(
                    Exception("Owner mobile OTP verification is required.")
                )
            }

            val employee = userDao.getUserById(employeeUserId)

            if (employee == null || employee.role != "EMPLOYEE") {
                return Result.failure(
                    Exception("Employee account not found.")
                )
            }

            val (hash, salt) =
                PasswordManager.createPasswordHash(newPassword)

            userDao.updatePassword(
                userId = employeeUserId,
                passwordHash = hash,
                passwordSalt = salt
            )

            Result.success(Unit)

        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun resetOwnerPassword(
        ownerUserId: Long,
        newPassword: String
    ): Result<Unit> {
        return try {

            if (!isOwnerPhoneVerified()) {
                return Result.failure(
                    Exception("Owner mobile OTP verification is required.")
                )
            }

            val owner = userDao.getUserById(ownerUserId)

            if (
                owner == null ||
                owner.role != "OWNER" ||
                !owner.isActive
            ) {
                return Result.failure(
                    Exception("Active owner account not found.")
                )
            }

            val (hash, salt) =
                PasswordManager.createPasswordHash(newPassword)

            userDao.updatePassword(
                userId = ownerUserId,
                passwordHash = hash,
                passwordSalt = salt
            )

            Result.success(Unit)

        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun setUserActive(
        ownerUserId: Long,
        employeeUserId: Long,
        active: Boolean
    ): Result<Unit> {
        return try {

            if (!isValidOwner(ownerUserId)) {
                return Result.failure(
                    Exception("Only an active owner can manage employees.")
                )
            }

            val employee = userDao.getUserById(employeeUserId)

            if (employee == null || employee.role != "EMPLOYEE") {
                return Result.failure(
                    Exception("Employee account not found.")
                )
            }

            userDao.updateUserStatus(
                userId = employeeUserId,
                isActive = active
            )

            Result.success(Unit)

        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
