package com.shoppinglist.mobile.data.local

import android.content.Context

class UpdatePreferences(context: Context) {
    private val preferences = context.getSharedPreferences("shopping-list-updates", Context.MODE_PRIVATE)

    fun dismissVersion(version: String) {
        preferences.edit().putString(KEY_DISMISSED_VERSION, version).apply()
    }

    fun isDismissed(version: String): Boolean {
        return preferences.getString(KEY_DISMISSED_VERSION, null) == version
    }

    companion object {
        private const val KEY_DISMISSED_VERSION = "dismissedUpdateVersion"
    }
}
