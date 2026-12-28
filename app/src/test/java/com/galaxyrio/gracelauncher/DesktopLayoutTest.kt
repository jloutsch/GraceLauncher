package com.galaxyrio.gracelauncher

import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import com.galaxyrio.gracelauncher.data.ListAppearance
import com.galaxyrio.gracelauncher.data.RightScreen
import com.galaxyrio.gracelauncher.ui.components.DesktopLayout
import org.junit.Assert.assertEquals
import org.junit.Test

class DesktopLayoutTest {
    private val defaults = ListAppearance()

    @Test fun onlyWidthSelectsTheLayoutIncludingLandscapePhones() {
        val widgets = defaults.copy(dualColumnHome = false)
        val apps = widgets.copy(rightScreen = RightScreen.AppList)
        for (list in listOf(defaults, widgets, apps)) {
            assertEquals(DesktopLayout.Compact, DesktopLayout.resolve(DpSize(599.dp, 980.dp), list, true))
        }
        assertEquals(DesktopLayout.DualColumn, DesktopLayout.resolve(DpSize(600.dp, 360.dp), defaults, true))
        assertEquals(DesktopLayout.HomeAndWidgets, DesktopLayout.resolve(DpSize(800.dp, 360.dp), widgets, true))
        assertEquals(DesktopLayout.HomeAndApps, DesktopLayout.resolve(DpSize(760.dp, 800.dp), apps, true))
        assertEquals(DesktopLayout.DualColumn, DesktopLayout.resolve(DpSize(1280.dp, 800.dp), apps, false))
    }

    @Test fun doublesOnlyOuterSpaceAndCapsTheWholeColumnIncludingItsInsets() {
        val list = defaults.copy(sidePadding = 44)
        for (mode in DesktopLayout.entries.filter { it.wide }) {
            assertEquals(72.dp, mode.outerMargin(720.dp, list))
            assertEquals(288.dp, 720.dp / 2 - mode.outerMargin(720.dp, list))
            assertEquals(4.dp, mode.outerMargin(720.dp, list.copy(sidePadding = 10)))
            assertEquals(72.dp, mode.outerMargin(904.dp, list))
            assertEquals(260.dp, mode.outerMargin(1280.dp, list))
            assertEquals(380.dp, 1280.dp / 2 - mode.outerMargin(1280.dp, list))
        }
    }
}
