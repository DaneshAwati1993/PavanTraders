package com.example.pavantraders.data.repository

import android.content.Context
import com.example.pavantraders.data.database.User

class SessionManager(context: Context) {

    private val preferences = context.getSharedPreferences(
        "pavan_traders_session",
        Context.MODE_PRIVATE
    )

    fun saveSession(user: User) {
        preferences.edit()
            .putLong("user_id", user.id)
            .putString("user_name", user.userId)
            .putString("user_role", user.role)
            .putBoolean("is_logged_in", true)
            .apply()
    }

    fun isLoggedIn(): Boolean {
        return preferences.getBoolean("is_logged_in", false)
    }

    fun getUserId(): Long {
        return preferences.getLong("user_id", -1L)
    }

    fun getUserName(): String {
        return preferences.getString("user_name", "") ?: ""
    }

    fun getUserRole(): String {
        return preferences.getString("user_role", "") ?: ""
    }

    fun isOwner(): Boolean {
        return getUserRole() == "OWNER"
    }

    fun isEmployee(): Boolean {
        return getUserRole() == "EMPLOYEE"
    }

    fun logout() {
        preferences.edit().clear().apply()
    }
}