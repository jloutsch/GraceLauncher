package com.galaxyrio.gracelauncher.data

// Fork: paged app stacks. Upstream's expanding stacks (AppStack.kt) stay as they are, behind
// ShortcutsFoldersSettings.expandAppStacks, so this file holds only what paging adds.

/** Page dots under a stack with more than one page. */
internal const val StackDotsHeight = 14f

/** One row of icons; apps beyond it go on further pages, which add the page dots below. */
internal fun pagedAppStackHeight(iconSize: Float, paged: Boolean = false): Float =
    appStackHeight(1, iconSize) + if (paged) StackDotsHeight else 0f

/**
 * Pages for a widget stack that also holds apps. Each widget is its own page; each run of
 * apps between widgets fills rows of [columns] icons. Order follows the editor.
 */
internal fun <T> stackPages(items: List<T>, isWidget: (T) -> Boolean, columns: Int): List<List<T>> {
    val pages = mutableListOf<List<T>>()
    val apps = mutableListOf<T>()
    fun flushApps() { pages += apps.chunked(columns.coerceAtLeast(1)); apps.clear() }
    items.forEach { if (isWidget(it)) { flushApps(); pages += listOf(it) } else apps += it }
    flushApps()
    return pages
}
