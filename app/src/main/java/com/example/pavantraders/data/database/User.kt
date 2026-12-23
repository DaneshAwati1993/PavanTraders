package com.example.pavantraders.data.database

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "users",
    indices = [
        Index(value = ["userId"], unique = true)
    ]
)
data class User(

    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,

    val userId: String,

    // Store a salted password hash, never the plain password.
    val passwordHash: String,

    val passwordSalt: String,

    // OWNER or EMPLOYEE
    val role: String,

    val isActive: Boolean = true,

    val createdAt: Long = System.currentTimeMillis(),

    val updatedAt: Long = System.currentTimeMillis()
)