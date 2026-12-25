package com.shoppinglist.mobile.data.local

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey

interface SessionTokenStore {
    val sessionVersion: Long
    fun loadToken(): String?
    fun loadRefreshToken(): String?
    fun saveTokens(accessToken: String, refreshToken: String?)
    fun clearToken()
}

class TokenStorage(context: Context) : SessionTokenStore {
    private val legacyPreferences = context.getSharedPreferences("shopping-list", Context.MODE_PRIVATE)
    private val securePreferences by lazy { createSecurePreferences(context) }
    @Volatile
    override var sessionVersion: Long = 0
        private set

    override fun loadToken(): String? {
        val encryptedToken = securePreferences.getString("token", null)
        val legacyToken = legacyPreferences.getString("token", null)
        if (!legacyToken.isNullOrBlank()) {
            if (encryptedToken.isNullOrBlank()) {
                securePreferences.edit().putString("token", legacyToken).apply()
            }
            legacyPreferences.edit().remove("token").apply()
            return encryptedToken ?: legacyToken
        }
        return encryptedToken
    }

    override fun loadRefreshToken(): String? {
        return securePreferences.getString("refreshToken", null)
    }

    override fun saveTokens(accessToken: String, refreshToken: String?) {
        val editor = securePreferences.edit().putString("token", accessToken)
        if (refreshToken.isNullOrBlank()) {
            editor.remove("refreshToken")
        } else {
            editor.putString("refreshToken", refreshToken)
        }
        editor.apply()
        legacyPreferences.edit().remove("token").apply()
    }

    @Synchronized
    fun replaceSession(accessToken: String, refreshToken: String?) {
        sessionVersion++
        saveTokens(accessToken, refreshToken)
    }

    @Synchronized
    override fun clearToken() {
        sessionVersion++
        securePreferences.edit().remove("token").remove("refreshToken").apply()
        legacyPreferences.edit().remove("token").apply()
    }

    private fun createSecurePreferences(context: Context): SharedPreferences {
        val masterKey = MasterKey.Builder(context)
            .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
            .build()
        return EncryptedSharedPreferences.create(
            context,
            "shopping-list-secure",
            masterKey,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
        )
    }
}
