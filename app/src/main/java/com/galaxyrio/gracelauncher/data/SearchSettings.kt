package com.galaxyrio.gracelauncher.data

import org.json.JSONArray
import org.json.JSONObject

enum class SearchEngine(val id: String, val urlTemplate: String? = null) {
    Google("google", "https://www.google.com/search?q={query}"),
    Bing("bing", "https://www.bing.com/search?q={query}"),
    Sogou("sogou", "https://www.sogou.com/web?query={query}"),
    DuckDuckGo("duckduckgo", "https://duckduckgo.com/?q={query}"),
    Qwant("qwant", "https://www.qwant.com/?q={query}"),
    Startpage("startpage", "https://www.startpage.com/sp/search?query={query}"),
    Custom("custom"),
}

data class SearchSettings(
    val enabled: Boolean = true,
    val suggestions: Boolean = true,
    val contacts: Boolean = false,
    val fuzzy: Boolean = true,
    val internet: Boolean = false,
    val hiddenApps: Boolean = true,
    /** Off by default: shortcuts in search are opt-in, for fresh installs and older settings alike. */
    val shortcuts: Boolean = false,
    /** Off by default, like shortcuts: the calculator is opt-in, for fresh installs and older settings alike. */
    val calculator: Boolean = false,
    val recentAppKeys: List<String> = emptyList(),
    val appUseCounts: Map<String, Int> = emptyMap(),
    val customShortcuts: List<CustomShortcut> = emptyList(),
    val engine: SearchEngine = SearchEngine.Google,
    val customEngineName: String = "",
    val customEngineUrl: String = "",
) {
    fun recordApp(key: String, activityKey: String = key): SearchSettings {
        val keys = (listOf(activityKey) + recentAppKeys).distinct().take(20)
        val counts = appUseCounts + (key to ((appUseCounts[key] ?: 0) + 1))
        // Evict the lowest count, but never the app that was just launched:
        // with a plain take(100) a new app at the bottom of a full table was
        // dropped on every launch and its count never rose above zero.
        // Ties break by recency: the least recently launched entry goes first.
        val trimmed = if (counts.size > 100) {
            val rank = { entryKey: String -> keys.indexOf(entryKey).takeIf { it >= 0 } ?: Int.MAX_VALUE }
            val victim = counts.entries.filter { it.key != key }
                .minWithOrNull(compareBy({ it.value }, { -rank(it.key) }))?.key
            if (victim != null) counts - victim else counts
        } else counts
        return copy(recentAppKeys = keys, appUseCounts = trimmed)
    }

    internal fun recentApps(catalog: Map<String, LauncherApp>, visibleKeys: Set<String>): List<LauncherApp> {
        val ownersByPackage by lazy(LazyThreadSafetyMode.NONE) {
            catalog.keys.filter(::isAppKey).groupBy { it.substringBefore('/') }
        }
        return recentAppKeys.asSequence().mapNotNull { key ->
            // Older history stored shortcut IDs. Use their activity when available.
            // Otherwise only an unambiguous package in the same profile identifies the owner.
            val ownerKey = catalog[key]?.activityKey ?: run {
                val prefix = key.substringBefore('/')
                if ("shortcut:" !in prefix) return@mapNotNull null
                ownersByPackage[prefix.replace("shortcut:", "")]?.singleOrNull() ?: return@mapNotNull null
            }
            if (ownerKey in visibleKeys) catalog[ownerKey] else null
        }.distinctBy { it.key }.take(5).toList()
    }

    fun encode(): String {
        val counts = JSONObject()
        appUseCounts.forEach { (key, count) -> counts.put(key, count) }
        val custom = JSONArray()
        customShortcuts.forEach {
            custom.put(JSONObject().put("id", it.id).put("name", it.name).put("target", it.target))
        }
        return JSONObject().put("enabled", enabled).put("suggestions", suggestions)
            .put("contacts", contacts).put("fuzzy", fuzzy).put("internet", internet).put("hiddenApps", hiddenApps)
            .put("shortcuts", shortcuts).put("calculator", calculator)
            .put("recentApps", JSONArray(recentAppKeys.distinct().take(20)))
            .put("appUseCounts", counts).put("customShortcuts", custom)
            .put("engine", engine.id).put("customEngineName", customEngineName).put("customEngineUrl", customEngineUrl).toString()
    }

    companion object {
        // Each section falls back to its own default: one malformed field
        // must not reset the whole search settings, including the user's
        // custom shortcuts and use counts.
        fun decode(value: String?): SearchSettings {
            if (value == null) return SearchSettings()
            val json = runCatching { JSONObject(value) }.getOrNull() ?: return SearchSettings()
            val recent = runCatching {
                val recentArray = json.optJSONArray("recentApps") ?: JSONArray()
                (0 until recentArray.length())
                    .mapNotNull { (recentArray.opt(it) as? String)?.takeIf(String::isNotBlank) }.distinct().take(20)
            }.getOrDefault(emptyList())
            val counts = runCatching {
                val countsJson = json.optJSONObject("appUseCounts")
                val parsed = buildMap<String, Int> {
                    countsJson?.keys()?.forEach { key ->
                        countsJson.optInt(key, 0).takeIf { it > 0 }?.let { put(key, it) }
                    }
                }
                // A bloated stored table shrinks here, not one entry per launch.
                if (parsed.size <= 100) parsed else {
                    val rank = { entryKey: String -> recent.indexOf(entryKey).takeIf { it >= 0 } ?: Int.MAX_VALUE }
                    parsed.entries.sortedWith(compareBy({ -it.value }, { rank(it.key) })).take(100)
                        .associate { it.key to it.value }
                }
            }.getOrDefault(emptyMap())
            val custom = runCatching {
                val customJson = json.optJSONArray("customShortcuts") ?: JSONArray()
                (0 until customJson.length()).mapNotNull { index ->
                    val item = customJson.optJSONObject(index) ?: return@mapNotNull null
                    CustomShortcut.fromStored(
                        item.optString("name"), item.optString("target"), item.optString("id").takeIf { it.isNotBlank() },
                    )
                }.fold(mutableListOf<CustomShortcut>()) { kept, next ->
                    // Same name and target twice is one entry, even with
                    // different ids. An id collision with different content
                    // gets a fresh id instead of dropping a shortcut.
                    val entry = if (kept.any { it.id == next.id } && kept.none { it.sameEntryAs(next) }) {
                        next.copy(id = java.util.UUID.randomUUID().toString())
                    } else next
                    if (kept.none { it.sameEntryAs(entry) }) kept.add(entry)
                    kept
                }
            }.getOrDefault(emptyList())
            return SearchSettings(
                enabled = json.optBoolean("enabled", true), suggestions = json.optBoolean("suggestions", true),
                contacts = json.optBoolean("contacts", false), fuzzy = json.optBoolean("fuzzy", true),
                internet = json.optBoolean("internet", false), hiddenApps = json.optBoolean("hiddenApps", true),
                // No "shortcuts" field in older settings means off, not on.
                shortcuts = json.optBoolean("shortcuts", false),
                // Same for the calculator: no field in older settings means off.
                calculator = json.optBoolean("calculator", false),
                recentAppKeys = recent,
                appUseCounts = counts, customShortcuts = custom,
                engine = SearchEngine.entries.firstOrNull { it.id == json.optString("engine") } ?: SearchEngine.Google,
                customEngineName = json.optString("customEngineName", ""),
                customEngineUrl = json.optString("customEngineUrl", ""),
            )
        }
    }
}
