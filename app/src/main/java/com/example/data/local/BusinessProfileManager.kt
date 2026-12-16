package com.example.data.local

import android.content.Context

object BusinessProfileManager {
    private const val PREFS_NAME = "silver_erp_prefs"
    private const val KEY_BUSINESS_NAME = "business_name"

    const val DEFAULT_BUSINESS_NAME = "Silver ERP"

    fun getBusinessName(context: Context): String {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val raw = prefs.getString(KEY_BUSINESS_NAME, "")?.trim().orEmpty()
        return raw.ifBlank { DEFAULT_BUSINESS_NAME }
    }

    fun hasCustomBusinessName(context: Context): Boolean {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        return !prefs.getString(KEY_BUSINESS_NAME, "")?.trim().isNullOrEmpty()
    }

    fun setBusinessName(context: Context, name: String): String {
        val clean = name.trim()
        val editor = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit()
        if (clean.isBlank()) {
            editor.remove(KEY_BUSINESS_NAME)
        } else {
            editor.putString(KEY_BUSINESS_NAME, clean)
        }
        editor.apply()
        return clean.ifBlank { DEFAULT_BUSINESS_NAME }
    }

    fun clearBusinessName(context: Context) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit()
            .remove(KEY_BUSINESS_NAME)
            .apply()
    }
}
