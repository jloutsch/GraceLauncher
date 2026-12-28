package com.galaxyrio.gracelauncher

import com.galaxyrio.gracelauncher.data.FolderPlacement
import com.galaxyrio.gracelauncher.data.GraceWidget
import com.galaxyrio.gracelauncher.data.HomeLayout
import com.galaxyrio.gracelauncher.data.LauncherFolder
import com.galaxyrio.gracelauncher.data.PopupItem
import com.galaxyrio.gracelauncher.data.WidgetStackStyle
import com.galaxyrio.gracelauncher.ui.home.homeOrder
import com.galaxyrio.gracelauncher.ui.home.homeRows
import org.junit.Assert.assertEquals
import org.junit.Test

class HomeRowsTest {
    private val clock = PopupItem(GraceWidget.ClockCalendar.key)
    private val baseline = PopupItem(GraceWidget.Baseline.key)
    private val media = PopupItem(GraceWidget.Media.key)
    private val widget = PopupItem("widget:3", HomeLayout(widgetId = 3, widgetFullWidth = true))
    private val a = PopupItem("a")
    private val b = PopupItem("b")
    private val c = PopupItem("c")

    @Test fun onlyOrdinaryAppsAndFoldersShareRows() {
        val folder = LauncherFolder("folder", "Folder", emptyList(), FolderPlacement.Favorites)
        val apps = folder.copy(id = "apps", isAppStack = true)
        val widgets = folder.copy(id = "widgets", widgetStack = WidgetStackStyle())
        val folders = listOf(folder, apps, widgets)
        val mixed = listOf(clock, a, PopupItem(folder.key), b, media, c, baseline, widget,
            PopupItem(apps.key), PopupItem(widgets.key), PopupItem("d"), PopupItem("e"), PopupItem("f"))
        val rows = homeRows(mixed, true, folders)
        assertEquals(listOf(1, 2, 1, 1, 1, 1, 1, 1, 1, 2, 1), rows.values.map { it.size })
        assertEquals(mixed, rows.values.flatten())
        assertEquals(mixed.map { listOf(it) }, homeRows(mixed, false, folders).values.toList())
    }

    @Test fun movingWidgetPastPairedRowsPreservesBothMembersAndCategoryIdentity() {
        val rows = homeRows(listOf(clock, a, b, c, widget), true, emptyList())
        assertEquals(listOf(clock.key, a.key, c.key, widget.key), rows.keys.toList())
        val drag = listOf(a.key, c.key, clock.key, widget.key)
        assertEquals(listOf(a.key, b.key, c.key, clock.key, widget.key), rows.homeOrder(drag, emptyMap()))
        assertEquals(listOf(a.key, "work", clock.key, widget.key),
            rows.homeOrder(drag, mapOf(b.key to "work", c.key to "work")))
    }
}
