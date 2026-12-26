package com.familyconnect.util

import android.content.Context

object Prefs {
    private const val FILE = "family_connect_prefs"
    private const val KEY_NAME = "display_name"

    fun getDisplayName(context: Context): String =
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE)
            .getString(KEY_NAME, "") ?: ""

    fun setDisplayName(context: Context, name: String) {
        context.getSharedPreferences(FILE, Context.MODE_PRIVATE)
            .edit().putString(KEY_NAME, name).apply()
    }
}
