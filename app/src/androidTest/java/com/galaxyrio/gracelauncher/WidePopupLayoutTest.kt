package com.galaxyrio.gracelauncher

import android.content.ComponentName
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.test.platform.app.InstrumentationRegistry
import com.galaxyrio.gracelauncher.data.FolderPlacement
import com.galaxyrio.gracelauncher.data.LauncherApp
import com.galaxyrio.gracelauncher.data.LauncherFolder
import com.galaxyrio.gracelauncher.data.LauncherSettings
import com.galaxyrio.gracelauncher.data.ListAppearance
import com.galaxyrio.gracelauncher.data.RightScreen
import com.galaxyrio.gracelauncher.ui.LauncherScreen
import com.galaxyrio.gracelauncher.ui.LauncherUiState
import com.galaxyrio.gracelauncher.ui.theme.GraceLauncherTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test

class WidePopupLayoutTest {
    @get:Rule val compose = createComposeRule()
    private val app = LauncherApp(ComponentName("fixture.wide.alpha", "Main"), "Alpha", null)
    private val second = LauncherApp(ComponentName("fixture.wide.atlas", "Main"), "Atlas", null)
    private val folder = LauncherFolder("tools", "Tools", listOf(app.key), FolderPlacement.Favorites)

    private fun show(list: ListAppearance = ListAppearance(), maxWidth: Dp = Dp.Infinity) {
        val config = InstrumentationRegistry.getInstrumentation().targetContext.resources.configuration
        if (maxWidth >= 600.dp) assumeTrue(config.screenWidthDp >= 600)
        val state = LauncherUiState(
            apps = listOf(app, second), folders = listOf(folder), isLoadingApps = false,
            favoriteKeys = setOf(app.key), favoriteOrder = listOf(app.key, folder.key),
            settings = LauncherSettings(listAppearance = list, clockEnabled = false, calendarAgenda = false, mediaPlayer = false),
        )
        compose.setContent {
            GraceLauncherTheme(dynamicColor = false) {
                Box(Modifier.fillMaxSize().wrapContentWidth().widthIn(max = maxWidth)) {
                    LauncherScreen(state, onDateClick = {}, onClockClick = {}, onLaunchApp = {}, onToggleFavorite = {})
                }
            }
        }
    }

    private fun bounds(tag: String) = compose.onNodeWithTag(tag, useUnmergedTree = true)
        .assertIsDisplayed().fetchSemanticsNode().boundsInRoot

    private fun checkAndDismiss(tag: String, column: Rect) {
        val popup = bounds(tag)
        assertEquals("Popup center in its source column", column.center.x, popup.center.x, 1f)
        assertTrue("Popup stays inside the column", popup.left >= column.left - 1f && popup.right <= column.right + 1f)
        compose.onNodeWithTag(tag).performSemanticsAction(SemanticsActions.Dismiss)
        compose.onNodeWithTag(tag).assertDoesNotExist()
    }

    @Test fun shortcutsAndFoldersStayInTheirHomeColumns() {
        show()
        val left = bounds("home_item:${app.key}")
        val right = bounds("home_item:${folder.key}")
        assertEquals(left.right, right.left, 1f)
        compose.onNodeWithTag("app:${app.key}").performTouchInput { swipeRight() }
        checkAndDismiss("shortcut_popup", left)
        compose.onNodeWithTag(folder.key).performTouchInput { click() }
        checkAndDismiss("folder_popup", right)
    }

    @Test fun sameAppOpensInThePaneThatReceivedTheSwipe() {
        show(ListAppearance(dualColumnHome = false, rightScreen = RightScreen.AppList))
        for (pane in listOf("home_content", "app_drawer")) {
            val column = bounds(pane)
            compose.onNode(hasTestTag("app:${app.key}") and hasAnyAncestor(hasTestTag(pane)), useUnmergedTree = true)
                .performTouchInput { swipeRight() }
            checkAndDismiss("shortcut_popup", column)
        }
    }

    @Test fun fullDrawerUsesTheTappedColumnWithCustomMargins() {
        show(ListAppearance(sidePadding = 24), maxWidth = 720.dp)
        compose.onNodeWithTag("alphabet:A").performClick()
        val drawer = bounds("app_drawer")
        compose.onNodeWithTag("app:${second.key}").performTouchInput { swipeRight() }
        checkAndDismiss("shortcut_popup", drawer.copy(left = drawer.center.x))
    }

    @Test fun compactHomeKeepsItsOriginalCenteredPopup() {
        show(maxWidth = 400.dp)
        val home = bounds("home_content")
        compose.onNodeWithTag("app:${app.key}").performTouchInput { swipeRight() }
        val inset = with(compose.density) { 32.dp.toPx() }
        assertEquals(home.width - 2 * inset, bounds("shortcut_popup").width, 1f)
        checkAndDismiss("shortcut_popup", home)
    }
}
