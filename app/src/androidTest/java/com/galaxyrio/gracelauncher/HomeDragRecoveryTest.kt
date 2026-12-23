package com.galaxyrio.gracelauncher

import android.appwidget.AppWidgetManager
import android.content.ComponentName
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.lifecycle.Lifecycle
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.galaxyrio.gracelauncher.data.HomeLayout
import com.galaxyrio.gracelauncher.data.LauncherApp
import com.galaxyrio.gracelauncher.data.WallpaperTextMode
import com.galaxyrio.gracelauncher.platform.HomeWidgetHost
import com.galaxyrio.gracelauncher.ui.LauncherScreen
import com.galaxyrio.gracelauncher.ui.LauncherUiState
import com.galaxyrio.gracelauncher.ui.theme.GraceLauncherTheme
import com.galaxyrio.gracelauncher.ui.widgets.HomeWidget
import com.galaxyrio.gracelauncher.ui.widgets.HostedWidget
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Fork (#63): a home drag must always be able to end, or Home stays unscrollable with the alphabet off until the app is killed. */
@RunWith(AndroidJUnit4::class)
class HomeDragRecoveryTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()
    private val context = InstrumentationRegistry.getInstrumentation().targetContext

    private fun hostedWidget(): HostedWidget {
        // An installed provider's info (nothing is bound): the host builds a real HomeWidgetHostView for a made-up id.
        val info = AppWidgetManager.getInstance(context).installedProviders.first()
        return HostedWidget(HomeWidgetHost(context), info, defaultHeight = 160, minHeight = 80, maxHeight = 400)
    }

    /** Hold the real widget view until its own long-press timer (real time, at least 800ms) starts the drag. */
    private fun holdWidget() {
        compose.onNodeWithTag("widget_slot").performTouchInput { down(Offset(width / 2f, 40f)) }
        Thread.sleep(1200)
        compose.waitForIdle()
    }

    // Guard for what already works: a widget taken out of composition mid-drag ends its drag as cancelled, once.
    @Test fun aWidgetThatLeavesMidDragEndsItsDragAsCancelled() {
        val starts = mutableListOf<Offset>()
        val ends = mutableListOf<Boolean>()
        var shown by mutableStateOf(true)
        val widget = hostedWidget()
        compose.setContent {
            GraceLauncherTheme(dynamicColor = false) {
                Box(Modifier.fillMaxSize().testTag("widget_slot")) {
                    if (shown) HomeWidget(HomeLayout(widgetId = 987654), widget, height = 160, editing = false,
                        enabled = true, hapticsEnabled = false, onLongPress = {},
                        onDragStart = { x, y -> starts += Offset(x, y) }, onDrag = { _, _ -> }, onDragEnd = { ends += it })
                }
            }
        }
        holdWidget()
        compose.runOnIdle { assertEquals("the widget's drag should have started", 1, starts.size) }

        compose.runOnIdle { shown = false }
        compose.waitForIdle()
        compose.runOnIdle { assertEquals("the drag must end, as cancelled, exactly once", listOf(true), ends) }
    }

    // When the owner ends the drag (Back, leaving Grace) while the widget still thinks it is held,
    // the widget lets go: its next tap is a plain tap, not the end of a drag that selects it for editing.
    @Test fun aWidgetLetsGoWhenItsOwnerEndsTheDrag() {
        val ends = mutableListOf<Boolean>()
        var dragActive by mutableStateOf(false)
        val widget = hostedWidget()
        compose.setContent {
            GraceLauncherTheme(dynamicColor = false) {
                Box(Modifier.fillMaxSize().testTag("widget_slot")) {
                    HomeWidget(HomeLayout(widgetId = 987654), widget, height = 160, editing = false,
                        enabled = true, hapticsEnabled = false, onLongPress = {},
                        onDragStart = { _, _ -> dragActive = true }, onDrag = { _, _ -> }, onDragEnd = { ends += it },
                        dragActive = dragActive)
                }
            }
        }
        holdWidget()
        compose.runOnIdle { assertEquals("the widget's drag should have started", true, dragActive) }

        // The finger's UP never arrives; the owner gives up on the drag instead.
        compose.runOnIdle { dragActive = false }
        compose.waitForIdle()
        compose.runOnIdle { assertEquals("letting go ends the held drag as cancelled", listOf(true), ends) }

        compose.onNodeWithTag("widget_slot").performTouchInput { up(); down(Offset(width / 2f, 40f)); up() }
        compose.waitForIdle()
        compose.runOnIdle { assertEquals("a later tap must not end a drag", listOf(true), ends) }
    }

    private fun showLauncher() {
        val apps = listOf("Alarm", "Camera", "Clock").map { LauncherApp(ComponentName("test.${it.lowercase()}", "$it.Activity"), it, null) }
        compose.setContent {
            GraceLauncherTheme(dynamicColor = false) {
                Box(Modifier.fillMaxSize().background(Color(0xFF152431))) {
                    LauncherScreen(
                        uiState = LauncherUiState(apps = apps, favoriteKeys = apps.mapTo(linkedSetOf(), LauncherApp::key),
                            isLoadingApps = false, textMode = WallpaperTextMode.Light),
                        onDateClick = {}, onClockClick = {}, onLaunchApp = {}, onToggleFavorite = {},
                    )
                }
            }
        }
        // While a drag is held, edge auto-scroll runs every frame; drive frames by hand so the test can go idle.
        compose.mainClock.autoAdvance = false
        compose.mainClock.advanceTimeBy(500)
        // The Grace button hides while Home is editing its content, so it shows whether a drag is running.
        compose.onNodeWithTag("launcher_fab").assertExists()
    }

    /** Long-press the clock row and keep the finger down: a Home drag that has started and not ended. */
    private fun startClockDrag() {
        compose.onNodeWithTag("home_item:grace:clock-calendar").performTouchInput { down(center) }
        compose.mainClock.advanceTimeBy(1000)
        compose.onNodeWithTag("launcher_fab").assertDoesNotExist()
    }

    // Back reaches Home's handler inside the real LauncherScreen, whose own Back handler was registered first.
    @Test fun backEndsAHomeDragStillInProgress() {
        showLauncher()
        startClockDrag()

        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        compose.mainClock.advanceTimeBy(500)
        compose.onNodeWithTag("launcher_fab").assertExists()
    }

    // Leaving Grace (a Home press pauses it first, as do screen off and Recents) ends a drag in progress.
    @Test fun leavingGraceEndsAHomeDragStillInProgress() {
        showLauncher()
        startClockDrag()

        compose.activityRule.scenario.moveToState(Lifecycle.State.STARTED)
        compose.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
        compose.mainClock.advanceTimeBy(500)
        compose.onNodeWithTag("launcher_fab").assertExists()
    }
}
