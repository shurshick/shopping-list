package com.shoppinglist.mobile.data.local

import android.content.Context
import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import com.shoppinglist.mobile.data.ShoppingListDto

class AppPreferences(context: Context, private val gson: Gson) {
    private val preferences = context.getSharedPreferences("shopping-list", Context.MODE_PRIVATE)

    var cachedSessionKey: String?
        get() = preferences.getString("cachedSessionKey", null)
        set(value) {
            preferences.edit().putString("cachedSessionKey", value).apply()
        }

    var serverUrl: String
        get() = preferences.getString("serverUrl", "") ?: ""
        set(value) {
            preferences.edit().putString("serverUrl", value).apply()
        }

    var useTestServer: Boolean
        get() = preferences.getBoolean("useTestServer", false)
        set(value) {
            preferences.edit().putBoolean("useTestServer", value).apply()
        }

    var customServerUrl: String
        get() = preferences.getString("customServerUrl", "") ?: ""
        set(value) {
            preferences.edit().putString("customServerUrl", value).apply()
        }

    fun loadServerSettings(): ServerSettings {
        val savedCustomUrl = migrateSavedCustomServerUrl(useTestServer, customServerUrl, serverUrl)
        val settings = ServerSettings(
            useTestServer = useTestServer,
            customServerUrl = savedCustomUrl
        )
        saveServerSettings(settings)
        return settings
    }

    fun saveServerSettings(settings: ServerSettings) {
        val normalized = settings.copy(customServerUrl = normalizeCustomServerInput(settings.customServerUrl))
        useTestServer = normalized.useTestServer
        customServerUrl = normalized.customServerUrl
        serverUrl = normalized.effectiveServerUrl
    }

    // Until 1.7.3 the dynamic palette also implied system brightness.
    fun migrateTheme() {
        if (themeMode == "dynamic") {
            preferences.edit().putString("themeMode", "system").putBoolean("deviceColors", true).apply()
        }
    }

    var deviceColors: Boolean
        get() = preferences.getBoolean("deviceColors", false)
        set(value) { preferences.edit().putBoolean("deviceColors", value).apply() }

    var themeMode: String
        get() = preferences.getString("themeMode", "system") ?: "system"
        set(value) {
            preferences.edit().putString("themeMode", value).apply()
        }

    var mergeDuplicateItems: Boolean
        get() = preferences.getBoolean("mergeDuplicateItems", false)
        set(value) {
            preferences.edit().putBoolean("mergeDuplicateItems", value).apply()
        }

    var lastSuccessfulSync: String?
        get() = preferences.getString("lastSuccessfulSync", null)
        set(value) {
            preferences.edit().putString("lastSuccessfulSync", value).apply()
        }

    var lastSyncAttemptAt: String?
        get() = preferences.getString("lastSyncAttemptAt", null)
        set(value) {
            preferences.edit().putString("lastSyncAttemptAt", value).apply()
        }

    var lastSyncError: String?
        get() = preferences.getString("lastSyncError", null)
        set(value) {
            preferences.edit().putString("lastSyncError", value).apply()
        }

    var selectedListId: Int?
        get() = preferences.getInt("selectedListId", 0).takeIf { it > 0 }
        set(value) {
            val editor = preferences.edit()
            if (value == null) {
                editor.remove("selectedListId")
            } else {
                editor.putInt("selectedListId", value)
            }
            editor.apply()
        }

    var defaultListId: Int?
        get() = preferences.getInt("defaultListId", 0).takeIf { it > 0 }
        set(value) {
            val editor = preferences.edit()
            if (value == null) {
                editor.remove("defaultListId")
            } else {
                editor.putInt("defaultListId", value)
            }
            editor.apply()
        }

    fun order(listId: Int?): List<Int> {
        val key = cachedSessionKey ?: return emptyList()
        return preferences.getString("order|$key|$listId", null)?.split(',')?.mapNotNull { it.toIntOrNull() }.orEmpty()
    }

    fun saveOrder(listId: Int, ids: List<Int>) {
        val key = cachedSessionKey ?: return
        preferences.edit().putString("order|$key|$listId", ids.takeIf { it.isNotEmpty() }?.joinToString(",")).apply()
    }

    fun loadCachedLists(): List<ShoppingListDto> {
        val stored = preferences.getString("cachedLists", null) ?: return emptyList()
        return runCatching {
            val type = object : TypeToken<List<ShoppingListDto>>() {}.type
            gson.fromJson<List<ShoppingListDto>>(stored, type)
        }.getOrDefault(emptyList())
    }

    fun cacheLists(lists: List<ShoppingListDto>) {
        preferences.edit().putString("cachedLists", gson.toJson(lists)).apply()
    }

    fun clearCachedSession() {
        preferences.edit()
            .remove("cachedLists")
            .remove("lastSuccessfulSync")
            .remove("lastSyncAttemptAt")
            .remove("lastSyncError")
            .remove("selectedListId")
            .remove("defaultListId")
            .apply()
    }

    fun nextTempId(): Int {
        val nextId = preferences.getInt("nextTempItemId", -1)
        preferences.edit().putInt("nextTempItemId", nextId - 1).apply()
        return nextId
    }
}
