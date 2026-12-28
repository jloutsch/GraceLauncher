package com.galaxyrio.gracelauncher

import android.content.ComponentName
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.unit.dp
import androidx.test.platform.app.InstrumentationRegistry
import com.galaxyrio.gracelauncher.data.GraceWidget
import com.galaxyrio.gracelauncher.data.LauncherApp
import com.galaxyrio.gracelauncher.data.LauncherSettings
import com.galaxyrio.gracelauncher.data.ListAppearance
import com.galaxyrio.gracelauncher.data.PopupItem
import com.galaxyrio.gracelauncher.data.RightScreen
import com.galaxyrio.gracelauncher.data.WidgetScreenKey
import com.galaxyrio.gracelauncher.ui.LauncherScreen
import com.galaxyrio.gracelauncher.ui.LauncherUiState
import com.galaxyrio.gracelauncher.ui.theme.GraceLauncherTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test

class WideHomeLayoutTest {
    @get:Rule val compose = createComposeRule()

    // Two entries at each end of a long drawer make both column count and A–Z jumps observable.
    private val apps = (listOf("Alpha", "Atlas", "Beta", "Echo") +
        List(48) { "Map $it" } + listOf("Zebra", "Zen")).mapIndexed { index, name ->
        LauncherApp(ComponentName("fixture.wide.app$index", "Main"), name, null)
    }

    private fun show(list: ListAppearance = ListAppearance(), requireTablet: Boolean = true, longPages: Boolean = false) {
        val config = InstrumentationRegistry.getInstrumentation().targetContext.resources.configuration
        if (requireTablet) assumeTrue("Requires a wide tablet or unfolded display",
            config.screenWidthDp >= 600 && config.screenHeightDp >= 480)
        val favorites = (if (longPages) apps else apps.take(4)).map { it.key }
        val state = LauncherUiState(
            apps = apps, isLoadingApps = false, favoriteKeys = favorites.toSet(), favoriteOrder = favorites,
            popups = if (longPages) mapOf(WidgetScreenKey to favorites.map { PopupItem(it) }) else emptyMap(),
            settings = LauncherSettings(listAppearance = list, calendarAgenda = false, mediaPlayer = false),
        )
        compose.setContent {
            GraceLauncherTheme(dynamicColor = false) {
                LauncherScreen(state, onDateClick = {}, onClockClick = {}, onLaunchApp = {}, onToggleFavorite = {})
            }
        }
    }

    private fun bounds(tag: String) = compose.onNodeWithTag(tag, useUnmergedTree = true)
        .assertIsDisplayed().fetchSemanticsNode().boundsInRoot

    private fun icon(index: Int, parent: String = "home_content") = compose.onNode(
        hasTestTag("app:${apps[index].key}:icon") and hasAnyAncestor(hasTestTag(parent)),
        useUnmergedTree = true,
    ).assertIsDisplayed().fetchSemanticsNode().boundsInRoot

    @Test fun appListPreferenceOnlyPinsAtMediumWidthEvenWhenHeightIsCompact() {
        show(ListAppearance(dualColumnHome = false, rightScreen = RightScreen.AppList), requireTablet = false)
        val screen = bounds("home_pages")
        val home = bounds("home_content")
        val config = InstrumentationRegistry.getInstrumentation().targetContext.resources.configuration
        if (config.screenWidthDp < 600) {
            compose.onNodeWithTag("app_drawer").assertIsNotDisplayed()
            assertEquals(screen.width, home.width, 1f)
            assertEquals(screen.left + with(compose.density) { 44.dp.toPx() }, icon(0).left, 1f)
            compose.onNodeWithTag("alphabet:A").performClick()
            assertEquals(screen.width, bounds("app_drawer").width, 1f)
        } else {
            val drawer = bounds("app_drawer")
            assertEquals(screen.center.x, home.right, 1f)
            assertEquals(home.right, drawer.left, 1f)
            assertEquals(home.width, drawer.width, 1f)
        }
    }

    @Test fun mergedHomeKeepsTheClockInOneColumnAndFillsFavoritesAcrossThenDown() {
        show()
        val screen = bounds("home_pages")
        val home = bounds("home_content")
        val clock = bounds("home_item:${GraceWidget.ClockCalendar.key}")
        val margin = maxOf(with(compose.density) { 72.dp.toPx() }, screen.width / 2 - with(compose.density) { 380.dp.toPx() })
        val inset = with(compose.density) { 8.dp.toPx() }
        assertEquals(margin, home.left - screen.left, 1f)
        assertEquals(margin, screen.right - home.right, 1f)
        assertEquals(home.left, clock.left, 1f)
        assertEquals(home.width / 2, clock.width, 1f)
        val (a, b, c, d) = (0..3).map { icon(it) }
        assertEquals(home.left + inset, a.left, 1f)
        assertEquals(home.center.x + inset, b.left, 1f)
        assertEquals(a.left, c.left, 1f)
        assertEquals(b.left, d.left, 1f)
        assertEquals(a.top, b.top, 1f)
        assertEquals(c.top, d.top, 1f)
        assertTrue(a.top >= clock.bottom && c.top > a.top)
        assertTrue(bounds("alphabet_rail").left >= home.right)
    }

    @Test fun widgetsSitBesideSingleColumnFavoritesAndTheDrawerUsesBothColumns() {
        show(ListAppearance(dualColumnHome = false, rightScreen = RightScreen.Widget))
        val home = bounds("home_content")
        val widgets = bounds("widget_screen")
        assertEquals(home.right, widgets.left, 1f)
        assertEquals(home.width, widgets.width, 1f)
        assertEquals(icon(0).left, icon(1).left, 1f)
        assertTrue(icon(1).top > icon(0).top)

        compose.onNodeWithTag("alphabet:A").performClick()
        val header = bounds("section:A")
        assertEquals(home.left, header.left, 1f)
        assertEquals(widgets.right, header.right, 1f)
        val first = icon(0, "app_drawer")
        val second = icon(1, "app_drawer")
        assertEquals(first.top, second.top, 1f)
        assertEquals(home.width, second.left - first.left, 1f)
    }

    @Test fun alphabetScrubsOnlyThePinnedSingleColumnAppList() {
        show(ListAppearance(dualColumnHome = false, rightScreen = RightScreen.AppList))
        val home = bounds("home_content")
        val firstFavorite = icon(0)
        val first = icon(0, "app_drawer")
        val second = icon(1, "app_drawer")
        assertEquals(home.right, bounds("app_drawer").left, 1f)
        assertEquals(first.left, second.left, 1f)
        assertTrue(first.top < second.top)
        val rail = compose.onNodeWithTag("alphabet_rail")
        val origin = bounds("alphabet_rail").top
        val a = bounds("alphabet:A").center.y - origin
        val z = bounds("alphabet:Z").center.y - origin
        rail.performTouchInput { down(Offset(centerX, a)) }
        rail.performTouchInput { moveTo(Offset(centerX, z), delayMillis = 250) }
        compose.onAllNodesWithTag("app_drawer", useUnmergedTree = true).assertCountEquals(1)
        compose.onNodeWithTag("section:Z").assertIsDisplayed()
        assertEquals(firstFavorite, icon(0))
        rail.performTouchInput { up() }
        val zebra = icon(apps.lastIndex - 1, "app_drawer")
        val zen = icon(apps.lastIndex, "app_drawer")
        assertEquals(first.left, zebra.left, 1f)
        assertEquals(zebra.left, zen.left, 1f)
        assertTrue(zebra.top < zen.top)
        assertEquals(firstFavorite, icon(0))
    }

    @Test fun movingOnePageLeavesTheOtherPageAtItsOwnScrollPosition() {
        show(ListAppearance(dualColumnHome = false), longPages = true)
        val home = compose.onNodeWithTag("home_content")
        val widgets = compose.onNodeWithTag("widget_screen_grid")
        fun widgetOffset() = widgets.fetchSemanticsNode().config[SemanticsProperties.VerticalScrollAxisRange].value()
        val start = icon(0)
        val range = widgets.fetchSemanticsNode().config[SemanticsProperties.VerticalScrollAxisRange]
        assertTrue("The widget grid must overflow this viewport", range.maxValue() > 0f)
        widgets.performTouchInput { swipeUp() }
        compose.waitForIdle()
        val offset = widgetOffset()
        assertTrue("Swiping the right pane should scroll its widget grid", offset > 0f)
        assertEquals(start, icon(0))
        home.performScrollToIndex(12)
        compose.waitForIdle()
        assertEquals(offset, widgetOffset(), 1f)
    }
}
