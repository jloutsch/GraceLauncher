package com.galaxyrio.gracelauncher.ui.components

import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.window.core.layout.WindowSizeClass
import androidx.window.core.layout.computeWindowSizeClass
import com.galaxyrio.gracelauncher.data.ListAppearance
import com.galaxyrio.gracelauncher.data.RightScreen

internal enum class DesktopLayout {
    Compact, DualColumn, HomeAndWidgets, HomeAndApps;

    val wide get() = this != Compact
    val dualColumnDrawer get() = wide && this != HomeAndApps

    companion object {
        fun resolve(window: DpSize, list: ListAppearance, homeEnabled: Boolean): DesktopLayout {
            val sizeClass = WindowSizeClass.BREAKPOINTS_V1.computeWindowSizeClass(
                window.width.value, window.height.value)
            if (!sizeClass.isWidthAtLeastBreakpoint(WindowSizeClass.WIDTH_DP_MEDIUM_LOWER_BOUND)) return Compact
            if (!homeEnabled || list.dualColumnHome) return DualColumn
            return when (list.rightScreen) {
                RightScreen.Widget -> HomeAndWidgets
                RightScreen.AppList -> HomeAndApps
            }
        }
    }

    // Side padding includes the row's own inset. Double only the space outside the list.
    // At twice the phone width each column then has exactly the original list width.
    fun outerMargin(availableWidth: Dp, list: ListAppearance): Dp {
        if (!wide) return 0.dp
        return maxOf(list.horizontalPadding * 2, availableWidth / 2 - 380.dp)
    }
}
