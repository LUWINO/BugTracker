package com.example.bugtracker.data

import android.content.Context
import androidx.core.content.edit

/** Remembers the highest server revision already pulled, for incremental sync. */
class SyncPrefs(context: Context) {
    private val prefs = context.getSharedPreferences("sync", Context.MODE_PRIVATE)

    var lastRevision: Long
        get() = prefs.getLong(KEY_LAST_REVISION, 0L)
        set(value) = prefs.edit { putLong(KEY_LAST_REVISION, value) }

    private companion object {
        const val KEY_LAST_REVISION = "last_revision"
    }
}
