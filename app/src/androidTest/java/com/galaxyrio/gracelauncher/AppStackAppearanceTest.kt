package com.galaxyrio.gracelauncher

import android.content.ComponentName
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.unit.dp
import androidx.test.platform.app.InstrumentationRegistry
import com.galaxyrio.gracelauncher.data.*
import com.galaxyrio.gracelauncher.data.notifications.AppNotification
import com.galaxyrio.gracelauncher.ui.LauncherActions
import com.galaxyrio.gracelauncher.ui.LauncherScreen
import com.galaxyrio.gracelauncher.ui.LauncherUiState
import com.galaxyrio.gracelauncher.ui.components.AppStack
import com.galaxyrio.gracelauncher.ui.settings.LauncherSettingsScreen
import com.galaxyrio.gracelauncher.ui.theme.GraceLauncherTheme
import org.json.JSONObject
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import kotlin.math.roundToInt

class AppStackAppearanceTest {
    @get:Rule val compose = createComposeRule()
    private val apps = List(12) { LauncherApp(ComponentName("stack.app$it", "Main"), "Member $it", null) }
    private val stack = LauncherFolder("inline", "Test stack", apps.dropLast(1).map(LauncherApp::key), FolderPlacement.Favorites, isAppStack = true)
    private val firstItem = PopupGestureActions(selected = setOf(PopupGestureAction.OpenFirstItem))
    private val openPopup = PopupGestureActions(selected = setOf(PopupGestureAction.OpenPopup))
    private val launches = mutableListOf<String>()

    private fun showHome(widgetItems: List<PopupItem> = emptyList()) {
        val keys = listOf(stack.key, apps.last().key)
        // Fork: these tests cover upstream's expanding stack; the fork pages stacks unless this is on.
        val popup = ShortcutsFoldersSettings(swipeLeft = openPopup, expandAppStacks = true)
            .withGesture(PopupGesture.SwipeLeft, firstItem, PopupGestureScope.AppStack)
        val state = LauncherUiState(apps = apps, folders = listOf(stack), favoriteOrder = keys, favoriteKeys = keys.toSet(),
            popups = mapOf(WidgetScreenKey to widgetItems), isLoadingApps = false,
            settings = LauncherSettings(shortcutsFolders = popup, clockEnabled = false,
                calendarAgenda = false, weatherEnabled = false, mediaPlayer = false,
                homeLayout = HomeLayout(clockCalendarEnabled = false, baselineEnabled = false, homeOrder = keys)))
        compose.setContent {
            GraceLauncherTheme(dynamicColor = false) {
                Box(Modifier.width(340.dp).fillMaxHeight()) {
                    LauncherScreen(state, onDateClick = {}, onClockClick = {}, onLaunchApp = { launches += it.key }, onToggleFavorite = {})
                }
            }
        }
    }

    private fun toggle() = compose.onNodeWithTag("app_stack_toggle:${stack.id}", true)

    private fun assertOpen(open: Boolean) {
        val res = InstrumentationRegistry.getInstrumentation().targetContext.resources
        toggle().assertContentDescriptionEquals(res.getString(if (open) R.string.app_stack_collapse else R.string.app_stack_expand))
    }

    @Test fun tapsCollapseAtReleaseWithoutSwallowingClicksAndScrollingRetainsExpansion() {
        showHome()
        toggle().performTouchInput { click() }
        assertOpen(true)
        val row = compose.onNodeWithTag("app_stack:${stack.id}", true)
        row.performTouchInput { swipe(center, center + Offset(0f, -32.dp.toPx()), 350) }
        assertOpen(true)
        compose.onNodeWithTag("home_pages").performTouchInput { click(Offset(width / 2f, height * .09f)) }
        assertOpen(false)

        toggle().performTouchInput { click() }
        compose.onNode(hasContentDescription(apps[6].label) and hasAnyAncestor(hasTestTag("app_stack:${stack.id}")), true)
            .performTouchInput { click() }
        assertOpen(false)
        toggle().performTouchInput { click() }
        compose.onNodeWithTag("app:${apps.last().key}").performTouchInput { click() }
        assertOpen(false)
        compose.runOnIdle { assertEquals(listOf(apps[6].key, apps.last().key), launches) }
    }

    @Test fun configuredStackSwipeUsesItsOwnActionsAndChangingPageCollapses() {
        showHome()
        toggle().performTouchInput { click() }
        compose.onNodeWithTag("app_stack:${stack.id}").performTouchInput { swipeLeft() }
        compose.runOnIdle { assertEquals(listOf(apps.first().key), launches) }
        assertOpen(false)
        toggle().performTouchInput { click() }
        compose.onNodeWithTag("home_pages").performTouchInput { swipe(Offset(width * .8f, height * .09f), Offset(width * .2f, height * .09f), 300) }
        compose.onNodeWithTag("widget_screen").assertIsDisplayed()
        compose.onNodeWithTag("home_pages").performTouchInput { swipe(Offset(width * .2f, height * .09f), Offset(width * .8f, height * .09f), 300) }
        assertOpen(false)
    }

    @Test fun stackAppearanceUsesTheSharedPickerAndKeepsListSettingsIndependent() {
        var state by mutableStateOf(LauncherUiState(settings = LauncherSettings(shortcutsFolders = ShortcutsFoldersSettings(expandAppStacks = true))))
        val actions = LauncherActions(updateSettings = { update -> state = state.copy(settings = update(state.settings)) })
        compose.setContent {
            GraceLauncherTheme(dynamicColor = false) {
                LauncherSettingsScreen(state, actions, {}, initialPage = "Groups")
            }
        }
        compose.onNodeWithTag("settings_list").performScrollToNode(hasTestTag("settings_app_stack_appearance"))
        compose.onNodeWithTag("settings_app_stack_appearance").performClick()
        fun control(tag: String): SemanticsNodeInteraction {
            compose.onNodeWithTag("app_stack_appearance_controls").performScrollToNode(hasTestTag(tag))
            return compose.onNodeWithTag(tag)
        }
        val preview = compose.onNodeWithTag("app_stack:stack-preview-short", true)
        val fullWidth = preview.fetchSemanticsNode().boundsInRoot.width
        control("app_stack_show_full_width").assertIsOn().performClick().assertIsOff()
        assertTrue(preview.fetchSemanticsNode().boundsInRoot.width < fullWidth)
        control("app_stack_inherit_size").performClick()
        control("app_stack_icon_size_slider").performSemanticsAction(SemanticsActions.SetProgress) { it(40f) }
        control("app_stack_align:Center").performClick()
        control("app_stack_opacity_slider").performSemanticsAction(SemanticsActions.SetProgress) { it(57f) }
        if (android.os.Build.VERSION.SDK_INT >= 37) {
            control("app_stack_blur").performClick()
            val radius = control("app_stack_blur_radius_slider").assertIsDisplayed()
            val context = InstrumentationRegistry.getInstrumentation().targetContext
            if (context.getSystemService(android.view.WindowManager::class.java).isCrossWindowBlurEnabled) {
                radius.performSemanticsAction(SemanticsActions.SetProgress) { it(23f) }
                compose.runOnIdle { assertEquals(23, state.settings.listAppearance.appStack.blurRadius) }
            }
        }
        control("app_stack_show_dot").performClick()
        control("app_stack_show_count").performClick()
        compose.onNodeWithTag("notification_dot:stack.preview.app0/Sample", true).assertIsDisplayed()
        control("app_stack_shade").performClick()
        compose.onNodeWithTag("icon_designer_color_picker").assertIsDisplayed()
        compose.onNodeWithTag("app_stack_shade_source:Custom").performScrollTo().performClick()
        compose.onNodeWithTag("icon_designer_hex").performScrollTo().performTextReplacement("123456")
        compose.onNodeWithTag("icon_designer_color_done").performScrollTo().performClick()
        compose.runOnIdle {
            val appearance = state.settings.listAppearance
            val style = appearance.appStack
            assertFalse(style.inheritIconSize)
            assertFalse(style.showFullWidth)
            assertEquals(40, style.iconPercent(100))
            assertEquals(AppStackAlignment.Center, style.alignment)
            assertEquals(AppStackShade.Custom, style.shade)
            assertEquals(0xff123456.toInt(), style.customColor)
            assertEquals(57, style.shadeOpacity)
            assertEquals(android.os.Build.VERSION.SDK_INT >= 37, style.blurBackground)
            assertEquals(NotificationIndicatorStyle().shadeOpacity, state.settings.shortcutsFolders.indicatorStyle.shadeOpacity)
            assertTrue(style.showCount)
            assertEquals(appearance, ListAppearance.decode(appearance.encode()))
            assertEquals(100, state.settings.iconDesign?.design?.iconSize ?: 100)
            assertFalse(state.settings.shortcutsFolders.indicatorStyle.showCount)
        }
        compose.onNodeWithTag("settings_back").performClick()
        compose.onNodeWithTag("settings_list").performScrollToNode(hasTestTag("related_listappearance"))
        compose.onNodeWithTag("related_listappearance").performClick()
        compose.onNodeWithTag("list_icon_size_slider").performSemanticsAction(SemanticsActions.SetProgress) { it(40f) }
        compose.runOnIdle {
            assertEquals(40, state.settings.iconDesign?.design?.iconSize)
            assertFalse(state.settings.listAppearance.appStack.inheritIconSize)
        }
    }

    @Test fun compactBackgroundHugsTheOuterIconsAndKeepsTheFullRowGrid() {
        val legacy = ListAppearance.decode("""{"appStack":{"alignment":"Left"}}""").appStack
        assertTrue(legacy.showFullWidth)
        var style by mutableStateOf(legacy.copy(shade = AppStackShade.Dark, shadeOpacity = 100))
        var count by mutableIntStateOf(3)
        compose.setContent {
            GraceLauncherTheme(dynamicColor = false) {
                val group = stack.copy(appKeys = stack.appKeys.take(count))
                val state = LauncherUiState(apps = apps, folders = listOf(group), settings = LauncherSettings(shortcutsFolders = ShortcutsFoldersSettings(expandAppStacks = true)))
                Box(Modifier.width(280.dp).background(Color.White).testTag("stack_frame")) {
                    AppStack(group, state, onLaunch = { _, _ -> }, onDetails = {}, onEdit = {}, style = style)
                }
            }
        }
        val frame = compose.onNodeWithTag("stack_frame")
        fun checkRow(left: Int, right: Int) {
            val image = frame.captureToImage().asAndroidBitmap()
            val row = 0 until image.width
            fun painted(x: Int) = image.getPixel(x, image.height / 2) != Color.White.toArgb()
            val scale = image.width / 280f
            assertEquals(left * scale, row.first(::painted).toFloat(), 1.5f)
            assertEquals(right * scale, row.last(::painted) + 1f, 1.5f)
        }
        checkRow(0, 280)
        compose.runOnIdle { style = style.copy(showFullWidth = false) }
        // Five slots at 56dp pitch. The tray leaves 8dp around the outer 40dp icons.
        checkRow(0, 168)
        compose.runOnIdle { style = style.copy(alignment = AppStackAlignment.Right) }
        checkRow(112, 280)
        compose.runOnIdle { style = style.copy(alignment = AppStackAlignment.Center) }
        checkRow(56, 224)
        val first = compose.onNodeWithContentDescription(apps.first().label, useUnmergedTree = true)
        assertEquals(64f, (first.getUnclippedBoundsInRoot().left - frame.getUnclippedBoundsInRoot().left).value, .6f)
        compose.runOnIdle { count = 1 }
        checkRow(112, 168)
        compose.runOnIdle { count = 5 }
        checkRow(0, 280)
        compose.runOnIdle {
            count = 3
            style = style.copy(alignment = AppStackAlignment.Justify)
        }
        checkRow(0, 280)
    }

    @Test fun popupsSettingsOpensAnIndependentTwoSwipeEditor() {
        var state by mutableStateOf(LauncherUiState())
        val actions = LauncherActions(updateSettings = { update -> state = state.copy(settings = update(state.settings)) })
        compose.setContent { GraceLauncherTheme(dynamicColor = false) {
            LauncherSettingsScreen(state, actions, {}, initialPage = "ShortcutsFolders")
        } }
        compose.onNodeWithTag("settings_list").performScrollToNode(hasTestTag("open_app_stack_gesture"))
        compose.onNodeWithTag("open_app_stack_gesture").performClick()
        compose.onNodeWithTag("popup_gesture_swipeLeft_selected:OpenFirstItem", true).performClick()
        compose.onNodeWithTag("settings_list").performScrollToNode(hasTestTag("popup_gesture_swipeRight_list"))
        compose.onNodeWithTag("popup_gesture_doubleTap_list").assertDoesNotExist()
        compose.runOnIdle {
            val settings = state.settings.shortcutsFolders
            assertTrue(settings.gesture(PopupGesture.SwipeLeft, PopupGestureScope.AppStack).selected.isEmpty())
            assertEquals(firstItem, settings.swipeLeft)
        }
    }

    @Test fun widgetPageReflowsAfterTapAndCanOpenAStackPopup() {
        val other = apps.last()
        showHome(widgetItems = listOf(PopupItem(stack.key), PopupItem(other.key)))
        compose.onNodeWithTag("home_pages").performTouchInput {
            swipe(Offset(width * .8f, height * .09f), Offset(width * .2f, height * .09f), 300)
        }
        val grid = hasAnyAncestor(hasTestTag("widget_screen_grid"))
        fun widget(tag: String) = compose.onNode(hasTestTag(tag) and grid, true)
        val next = widget("widget_screen_item:${other.key}")
        val top = next.fetchSemanticsNode().boundsInRoot.top
        widget("app_stack_toggle:${stack.id}").performTouchInput { click() }
        assertTrue(next.fetchSemanticsNode().boundsInRoot.top > top)
        next.performTouchInput { click() }
        assertEquals(top, next.fetchSemanticsNode().boundsInRoot.top, 1f)
        compose.runOnIdle { assertEquals(listOf(other.key), launches) }
        widget("app_stack:${stack.id}").performTouchInput {
            swipe(Offset(width * .32f, centerY), Offset(width * .78f, centerY), 300)
        }
        compose.onNodeWithTag("folder_popup").assertIsDisplayed()
    }

    @Test fun oldGesturePlansAreCopiedOnceAndStackHasOnlyTwoDirections() {
        val legacy = JSONObject(ShortcutsFoldersSettings(swipeLeft = openPopup).encode()).apply { remove("appStackGestures") }
        val migrated = ShortcutsFoldersSettings.decode(legacy.toString())
        val scope = PopupGestureScope.AppStack
        assertEquals(openPopup, migrated.gesture(PopupGesture.SwipeLeft, scope))
        val separate = migrated.withGesture(PopupGesture.SwipeLeft, firstItem).withGesture(PopupGesture.SwipeRight, firstItem, scope)
        assertEquals(openPopup, separate.gesture(PopupGesture.SwipeLeft, scope))
        assertEquals(openPopup, separate.gesture(PopupGesture.SwipeRight))
        assertEquals(separate, ShortcutsFoldersSettings.decode(separate.encode()))
        assertEquals(listOf(PopupGesture.SwipeLeft, PopupGesture.SwipeRight), scope.gestures)
        assertTrue(separate.gesture(PopupGesture.DoubleTap, scope).selected.isEmpty())
        assertEquals(AppStackAppearance(), ListAppearance.decode("{}").appStack)
    }

    @Test fun expandedCornersMatchTheSingleRowAndCountPaintsOutsideTheIcon() {
        val first = apps.first()
        val note = AppNotification("note", first.packageName, "", "", 0, 0, false, false, badgeCount = 17)
        val state = LauncherUiState(apps = apps, folders = listOf(stack), notifications = mapOf(first.packageName to listOf(note)),
            settings = LauncherSettings(shortcutsFolders = ShortcutsFoldersSettings(expandAppStacks = true)))
        val style = AppStackAppearance(shade = AppStackShade.Dark, shadeOpacity = 100, showDot = true, showCount = true)
        var density = 1f
        var badgeColor = 0
        compose.setContent {
            GraceLauncherTheme(dynamicColor = false) {
                density = LocalDensity.current.density
                badgeColor = MaterialTheme.colorScheme.tertiaryFixed.toArgb()
                Box(Modifier.width(240.dp).background(Color.White).testTag("stack_pixels")) {
                    AppStack(stack, state, onLaunch = { _, _ -> }, onDetails = {}, onEdit = {}, style = style)
                }
            }
        }
        fun checkPixels() {
            val image = compose.onNodeWithTag("stack_pixels").captureToImage().asAndroidBitmap()
            fun pixel(x: Float, y: Float) = image.getPixel((x * density).roundToInt(), (y * density).roundToInt())
            assertEquals(Color.White.toArgb(), pixel(6f, 6f))
            assertEquals(Color.Black.toArgb(), pixel(28f, 3f))
            // The icon spans x=8..48dp, y=8..48dp. The two-digit pill extends beyond both edges.
            assertEquals(badgeColor, pixel(49.5f, 14f))
            assertEquals(badgeColor, pixel(42f, 7f))
        }
        checkPixels()
        toggle().performTouchInput { click() }
        assertOpen(true)
        checkPixels()
    }
}
