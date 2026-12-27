package com.example.cyberpunktcg.update

import android.content.Context

internal interface UpdateMemory {
    var automatic: Boolean
    var lastCheck: Long
    var rejectedFile: String?
}

internal class UpdatePreferences(context: Context) : UpdateMemory {
    private val preferences = context.getSharedPreferences("app_updates", Context.MODE_PRIVATE)

    override var automatic: Boolean
        get() = preferences.getBoolean("automatic", true)
        set(value) = preferences.edit().putBoolean("automatic", value).apply()

    override var lastCheck: Long
        get() = preferences.getLong("last_check", 0)
        set(value) = preferences.edit().putLong("last_check", value).apply()

    override var rejectedFile: String?
        get() = preferences.getString("rejected_file", null)
        set(value) = preferences.edit().putString("rejected_file", value).apply()
}
