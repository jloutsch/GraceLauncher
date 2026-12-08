package com.galaxyrio.gracelauncher

import android.content.ComponentName
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.galaxyrio.gracelauncher.data.PopupItem
import com.galaxyrio.gracelauncher.data.FolderPlacement
import com.galaxyrio.gracelauncher.data.LauncherApp
import com.galaxyrio.gracelauncher.data.LauncherFolder
import com.galaxyrio.gracelauncher.data.LauncherSettings
import com.galaxyrio.gracelauncher.data.ShortcutsFoldersSettings
import com.galaxyrio.gracelauncher.ui.LauncherUiState
import com.galaxyrio.gracelauncher.ui.components.AppStack
import com.galaxyrio.gracelauncher.ui.theme.GraceLauncherTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AppStackPagingTest {
    @get:Rule val compose = createComposeRule()
    private val stack = LauncherFolder("s", "Stack", emptyList(), FolderPlacement.Favorites, isAppStack = true)
    private fun apps(count: Int) = (1..count).map { LauncherApp(ComponentName("test.app$it", "App$it.Activity"), "App $it", null) }

    private fun show(apps: List<LauncherApp>, expand: Boolean = false, onLaunch: (LauncherApp) -> Unit = {}) = compose.setContent {
        GraceLauncherTheme(dynamicColor = false) {
            // 280dp fits five 40dp icons per page.
            Surface(Modifier.width(280.dp)) {
                AppStack(stack, LauncherUiState(apps = apps, folders = listOf(stack), popups = mapOf(stack.key to apps.map { PopupItem(it.key) }),
                    settings = LauncherSettings(shortcutsFolders = ShortcutsFoldersSettings(expandAppStacks = expand))),
                    onLaunch = { app, _ -> onLaunch(app) }, onDetails = {}, onEdit = {})
            }
        }
    }

    @Test fun appsBeyondOneRowAreOnLaterPagesInsteadOfAnExpandArrow() {
        val launched = mutableListOf<String>()
        show(apps(7)) { launched += it.label }
        compose.onNodeWithContentDescription("App 5").assertIsDisplayed()
        compose.onNodeWithContentDescription("App 6").assertDoesNotExist()
        compose.onNodeWithContentDescription("Page 1 of 2").assertExists()
        compose.onNodeWithContentDescription("Expand app stack").assertDoesNotExist()

        compose.onNodeWithTag("app_stack:s").performTouchInput { swipeLeft(startX = right * 0.9f, endX = right * 0.1f) }
        compose.onNodeWithContentDescription("Page 2 of 2").assertExists()
        compose.onNodeWithContentDescription("App 6").assertIsDisplayed().performClick()
        compose.runOnIdle { assertEquals(listOf("App 6"), launched) }
    }

    @Test fun oneRowOfAppsHasNoPageDots() {
        show(apps(3))
        compose.onNodeWithContentDescription("App 3").assertIsDisplayed()
        compose.onNodeWithContentDescription("Page 1 of 1").assertDoesNotExist()
    }

    @Test fun expandSettingUsesUpstreamsExpandingStack() {
        val launched = mutableListOf<String>()
        show(apps(7), expand = true) { launched += it.label }
        // The last slot of the row holds the chevron, so four apps show and the rest wait for it.
        compose.onNodeWithContentDescription("App 4").assertIsDisplayed()
        compose.onNodeWithContentDescription("App 5").assertDoesNotExist()
        compose.onNodeWithContentDescription("Page 1 of 2").assertDoesNotExist()

        compose.onNodeWithContentDescription("Expand app stack").performClick()
        compose.onNodeWithContentDescription("Collapse app stack").assertExists()
        compose.onNodeWithContentDescription("App 7").assertIsDisplayed().performClick()
        compose.runOnIdle { assertEquals(listOf("App 7"), launched) }
    }
}
