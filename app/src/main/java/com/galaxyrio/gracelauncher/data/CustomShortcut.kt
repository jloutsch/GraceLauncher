package com.galaxyrio.gracelauncher.data

import java.util.UUID

/**
 * A user-made shortcut searchable by name. Target is `app:<app key>` or `url:<https URL>`.
 *
 * The id is stable across renames and restarts and is the Compose key for the
 * search row, so two shortcuts with the same name and target can never
 * produce duplicate keys. Duplicates are rejected on add and on load instead.
 */
data class CustomShortcut(
    val name: String,
    val target: String,
    val id: String = UUID.randomUUID().toString(),
) {
    val isApp: Boolean get() = target.startsWith("app:")
    val appKey: String? get() = target.removePrefix("app:").takeIf { isApp }
    val url: String? get() = target.removePrefix("url:").takeIf { target.startsWith("url:") }

    /** Two shortcuts are the same entry when they point at the same thing under the same name. */
    fun sameEntryAs(other: CustomShortcut): Boolean =
        name.trim().equals(other.name.trim(), ignoreCase = true) && target.trim() == other.target.trim()

    companion object {
        fun forApp(name: String, appKey: String) = CustomShortcut(name.trim(), "app:${appKey.trim()}")
        fun forUrl(name: String, url: String) = CustomShortcut(name.trim(), "url:${url.trim()}")

        /** A stored shortcut without an id (written by the first version) gets one on load. */
        fun fromStored(name: String, target: String, id: String?): CustomShortcut? {
            val cleanName = name.trim()
            val cleanTarget = target.trim()
            if (cleanName.isEmpty() || cleanTarget.isEmpty()) return null
            // Stored data is not trusted: only a real app key or an http(s)
            // URL with a host may be launched. Anything else (javascript:,
            // intent:, content:, ...) is dropped on load, never fired.
            when {
                cleanTarget.startsWith("app:") -> {
                    if (cleanTarget.removePrefix("app:").isBlank()) return null
                }
                cleanTarget.startsWith("url:") -> {
                    val uri = android.net.Uri.parse(cleanTarget.removePrefix("url:"))
                    if (uri.scheme != "http" && uri.scheme != "https") return null
                    if (uri.host.isNullOrBlank()) return null
                }
                else -> return null
            }
            return CustomShortcut(cleanName, cleanTarget, id?.takeIf { it.isNotBlank() } ?: UUID.randomUUID().toString())
        }
    }
}
