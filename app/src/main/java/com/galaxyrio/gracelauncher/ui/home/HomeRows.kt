package com.galaxyrio.gracelauncher.ui.home

import com.galaxyrio.gracelauncher.data.GraceWidget
import com.galaxyrio.gracelauncher.data.LauncherFolder
import com.galaxyrio.gracelauncher.data.PopupItem

/** Each key identifies one measured, vertically sortable row. Only ordinary app and folder
 * entries share a row. A widget, stack, or baseline always starts its own row. */
internal fun homeRows(
    items: List<PopupItem>,
    dualColumn: Boolean,
    folders: Collection<LauncherFolder>,
): Map<String, List<PopupItem>> {
    if (!dualColumn) return items.associate { it.key to listOf(it) }
    val stacks = folders.filter { it.isAppStack || it.isWidgetStack }.mapTo(mutableSetOf()) { it.key }
    fun pairable(item: PopupItem) =
        item.widget == null && GraceWidget.fromKey(item.key) == null && item.key !in stacks

    return buildMap {
        var index = 0
        while (index < items.size) {
            val first = items[index++]
            val second = items.getOrNull(index)
            if (second != null && pairable(first) && pairable(second)) {
                put(first.key, listOf(first, second))
                index++
            } else put(first.key, listOf(first))
        }
    }
}

/** Resolve the current row order back to the shared, single sequence of home items.
 * A category remains a single sortable item even when its members span multiple rows. */
internal fun Map<String, List<PopupItem>>.homeOrder(
    rowKeys: List<String>,
    owners: Map<String, String>,
): List<String> = rowKeys.flatMap { get(it).orEmpty() }.map { owners[it.key] ?: it.key }.distinct()
