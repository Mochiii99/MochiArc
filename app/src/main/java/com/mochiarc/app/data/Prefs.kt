package com.mochiarc.app.data

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit

/** Small persistent preferences store; URI permissions are persisted too. */
class Prefs(context: Context) {

    private val sp: SharedPreferences =
        context.getSharedPreferences("mochiarc_prefs", Context.MODE_PRIVATE)

    var themeMode: String // "" = system, "light", "dark"
        get() = sp.getString(KEY_THEME, "").orEmpty()
        set(value) = sp.edit { putString(KEY_THEME, value) }

    var defaultDestTree: String?
        get() = sp.getString(KEY_DEST_TREE, null)
        set(value) = sp.edit { putString(KEY_DEST_TREE, value) }

    var defaultFormat: String // "7z" or "zip"
        get() = sp.getString(KEY_FORMAT, "7z").orEmpty()
        set(value) = sp.edit { putString(KEY_FORMAT, value) }

    var firstRun: Boolean
        get() = sp.getBoolean(KEY_FIRST_RUN, true)
        set(value) = sp.edit { putBoolean(KEY_FIRST_RUN, value) }

    /** Keeps recently picked archives (URI string + display name) for quick access. */
    var recentUris: List<String>
        get() = sp.getString(KEY_RECENT, "").orEmpty()
            .split('|').filter { it.isNotBlank() }.take(20)
        set(value) = sp.edit { putString(KEY_RECENT, value.joinToString("|").take(16_000)) }

    fun addRecent(uri: String) {
        val list = (listOf(uri) + recentUris).distinct().take(20)
        recentUris = list
    }

    companion object {
        private const val KEY_THEME = "theme"
        private const val KEY_DEST_TREE = "dest_tree"
        private const val KEY_FORMAT = "format"
        private const val KEY_FIRST_RUN = "first_run"
        private const val KEY_RECENT = "recent"
    }
}
