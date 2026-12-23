package com.example.pavantraders.data.repository

import android.util.Base64
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

object PasswordManager {

    private const val ITERATIONS = 210_000
    private const val KEY_LENGTH = 256
    private const val SALT_LENGTH = 16

    private fun generateSalt(): ByteArray {
        val salt = ByteArray(SALT_LENGTH)
        SecureRandom().nextBytes(salt)
        return salt
    }

    private fun hashPassword(
        password: String,
        salt: ByteArray
    ): String {

        val spec = PBEKeySpec(
            password.toCharArray(),
            salt,
            ITERATIONS,
            KEY_LENGTH
        )

        return try {
            val factory = SecretKeyFactory.getInstance(
                "PBKDF2WithHmacSHA256"
            )

            Base64.encodeToString(
                factory.generateSecret(spec).encoded,
                Base64.NO_WRAP
            )
        } finally {
            spec.clearPassword()
        }
    }

    fun createPasswordHash(password: String): Pair<String, String> {

        require(password.length >= 8) {
            "Password must contain at least 8 characters."
        }

        val salt = generateSalt()

        val saltString = Base64.encodeToString(
            salt,
            Base64.NO_WRAP
        )

        val hash = hashPassword(password, salt)

        return Pair(hash, saltString)
    }

    fun verifyPassword(
        password: String,
        storedHash: String,
        storedSalt: String
    ): Boolean {

        return try {
            val salt = Base64.decode(
                storedSalt,
                Base64.NO_WRAP
            )

            val calculatedHash = hashPassword(
                password,
                salt
            )

            val expected = Base64.decode(
                storedHash,
                Base64.NO_WRAP
            )

            val actual = Base64.decode(
                calculatedHash,
                Base64.NO_WRAP
            )

            java.security.MessageDigest.isEqual(
                expected,
                actual
            )

        } catch (e: Exception) {
            false
        }
    }
}