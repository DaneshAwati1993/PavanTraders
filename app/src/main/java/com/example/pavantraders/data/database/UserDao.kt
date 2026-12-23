package com.example.pavantraders.data.database

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface UserDao {

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertUser(user: User): Long

    @Update
    suspend fun updateUser(user: User)

    @Query("""
        SELECT * FROM users
        WHERE userId = :userId
        LIMIT 1
    """)
    suspend fun getUserByUserId(userId: String): User?

    @Query("""
        SELECT * FROM users
        WHERE id = :userId
        LIMIT 1
    """)
    suspend fun getUserById(userId: Long): User?

    @Query("""
        SELECT * FROM users
        ORDER BY createdAt DESC
    """)
    fun getAllUsers(): Flow<List<User>>

    @Query("""
        SELECT COUNT(*) FROM users
        WHERE role = 'OWNER'
    """)
    suspend fun getOwnerCount(): Int

    @Query("""
        SELECT COUNT(*) FROM users
        WHERE userId = :userId
    """)
    suspend fun userIdExists(userId: String): Int

    @Query("""
        UPDATE users
        SET passwordHash = :passwordHash,
            passwordSalt = :passwordSalt,
            updatedAt = :updatedAt
        WHERE id = :userId
    """)
    suspend fun updatePassword(
        userId: Long,
        passwordHash: String,
        passwordSalt: String,
        updatedAt: Long = System.currentTimeMillis()
    )

    @Query("""
        UPDATE users
        SET isActive = :isActive,
            updatedAt = :updatedAt
        WHERE id = :userId
    """)
    suspend fun updateUserStatus(
        userId: Long,
        isActive: Boolean,
        updatedAt: Long = System.currentTimeMillis()
    )
}