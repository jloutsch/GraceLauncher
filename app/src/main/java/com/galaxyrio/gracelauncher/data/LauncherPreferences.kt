package com.galaxyrio.gracelauncher.data

import android.content.Context
import androidx.core.content.edit

enum class WallpaperTextMode { Auto, Light, Dark }

/** Small, local-only preferences; app keys are flattened activity component names. */
class LauncherPreferences(context: Context) {
    companion object {
        const val FILE_NAME = "launcher_appearance"
    }

    private val preferences = context.getSharedPreferences(FILE_NAME, Context.MODE_PRIVATE)

    val textMode: WallpaperTextMode
        get() = WallpaperTextMode.entries.firstOrNull { it.name == preferences.getString("text_mode", null) }
            ?: WallpaperTextMode.Auto

    val themedIcons: Boolean get() = preferences.getBoolean("themed_icons", false)

    fun textMode(mode: WallpaperTextMode) = preferences.edit { putString("text_mode", mode.name) }
    fun themedIcons(enabled: Boolean) = preferences.edit { putBoolean("themed_icons", enabled) }

    fun renames(): Map<String, String> = values("label:")
    fun customLabel(key: String): String? = preferences.getString("label:$key", null)
    fun categories(): Map<String, String> = values("category:")

    fun rename(key: String, label: String) = preferences.edit {
        if (label.isBlank()) remove("label:$key") else putString("label:$key", label.trim())
    }

    fun categorize(key: String, category: String?) = preferences.edit {
        if (category.isNullOrBlank()) remove("category:$key") else putString("category:$key", category.trim())
    }

    /** Custom names and categories follow an app whose launcher activity an update renamed. */
    fun renameApps(renames: Map<String, String>) = preferences.edit {
        preferences.all.forEach { (key, value) ->
            val prefix = listOf("label:", "category:").firstOrNull(key::startsWith) ?: return@forEach
            val renamed = renames[key.removePrefix(prefix)] ?: return@forEach
            if (value is String) {
                remove(key)
                putString(prefix + renamed, value)
            }
        }
    }

    private fun values(prefix: String): Map<String, String> = preferences.all.mapNotNull { (key, value) ->
        if (key.startsWith(prefix) && value is String) key.removePrefix(prefix) to value else null
    }.toMap()
}
