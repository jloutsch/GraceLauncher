package com.galaxyrio.gracelauncher

import android.content.ComponentName
import androidx.compose.runtime.*
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.material3.Text
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.galaxyrio.gracelauncher.data.*
import com.galaxyrio.gracelauncher.data.notifications.AppNotification
import com.galaxyrio.gracelauncher.ui.LauncherActions
import com.galaxyrio.gracelauncher.ui.LauncherScreen
import com.galaxyrio.gracelauncher.ui.LauncherUiState
import com.galaxyrio.gracelauncher.ui.overlays.ShortcutRevealState
import com.galaxyrio.gracelauncher.ui.overlays.SwipeRevealPanel
import com.galaxyrio.gracelauncher.ui.settings.LauncherSettingsScreen
import com.galaxyrio.gracelauncher.ui.theme.GraceLauncherTheme
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ShortcutsFoldersTest {
    @get:Rule val compose = createComposeRule()
    private val owner = LauncherApp(ComponentName("fixture.owner", "Activity"), "Owner", null)
    private val target = LauncherApp(ComponentName("fixture.target", "Activity"), "Target", null)
    private val folder = LauncherFolder("tools", "Tools", listOf(target.key), FolderPlacement.Favorites)

    @Test fun firstItemUsesDefaultOrCustomOrderAndResolvesWidgetApplication() {
        val shortcut = LauncherShortcut("first", owner.packageName, "Shortcut", null).asApp(owner)
        val state = LauncherUiState(apps = listOf(owner, target), folders = listOf(folder))
        assertEquals(shortcut, state.firstPopupApp(owner, listOf(shortcut)))
        assertEquals(target, state.firstPopupApp(folder.asApp(), emptyList()))
        fun withEntries(vararg entries: PopupItem) = state.copy(popups = mapOf(owner.key to entries.toList()))
        assertEquals(target, withEntries(PopupItem(target.key), PopupItem(shortcut.key)).firstPopupApp(owner, listOf(shortcut)))
        assertEquals(target, withEntries(PopupItem("widget:1", HomeLayout(widgetId = 1,
            widgetProvider = "fixture.target/Widget"))).firstPopupApp(owner, emptyList()))
        assertNull(withEntries().firstPopupApp(owner, listOf(shortcut)))
        assertNull(withEntries(PopupItem("missing/Activity"), PopupItem(target.key)).firstPopupApp(owner, listOf(shortcut)))
    }

    @Test fun hiddenSilentNotificationDoesNotDisplaceTheLatestVisiblePreview() {
        val ordinary = AppNotification("ordinary", owner.packageName, "Ordinary", "Body", 1, 1, true, true)
        val silent = ordinary.copy(key = "silent", postedAt = 2, silent = true)
        val state = LauncherUiState(notifications = mapOf(owner.packageName to listOf(silent, ordinary)))
        assertEquals(listOf(ordinary), state.notificationsFor(owner, expanded = false))
        val expandedOnly = state.copy(settings = state.settings.copy(shortcutsFolders = ShortcutsFoldersSettings(
            silentNotifications = NotificationDisplay.ExpandedOnly, normalNotifications = NotificationDisplay.Hidden)))
        assertTrue(expandedOnly.notificationsFor(owner, expanded = false).isEmpty())
        assertEquals(listOf(silent), expandedOnly.notificationsFor(owner, expanded = true))
    }

    @Test fun outerRowsAggregateMemberAppsWithoutDuplicatingOrRecursingIntoTheirPopups() {
        val own = AppNotification("own", owner.packageName, "Own", "Body", 1, 1, true, true)
        val child = own.copy(key = "child", packageName = target.packageName, postedAt = 2)
        val state = LauncherUiState(apps = listOf(owner, target), folders = listOf(folder),
            notifications = mapOf(owner.packageName to listOf(own), target.packageName to listOf(child)),
            popups = mapOf(owner.key to listOf(PopupItem(target.key), PopupItem(owner.key), PopupItem(target.key)),
                target.key to listOf(PopupItem(owner.key))))
        assertEquals(listOf(child, own), state.notificationsFor(owner, expanded = false))
        assertEquals(listOf(child), state.notificationsFor(folder.asApp(), expanded = false))
        assertEquals(listOf(own), state.ownNotificationsFor(owner, expanded = true))
        assertEquals(listOf(child), state.ownNotificationsFor(target, expanded = true))
        assertTrue(state.copy(notifications = emptyMap()).notificationsFor(folder.asApp(), false).isEmpty())
    }

    @Test fun multipleOuterPreviewsUseEachAppsLatestVisibleNotificationAndLeavePopupsComplete() {
        val own = AppNotification("own", owner.packageName, "Own", "Body", 1, 1, true, true)
        val child = own.copy(key = "child", packageName = target.packageName, postedAt = 2)
        val olderChild = child.copy(key = "older-child", postedAt = 0)
        val silent = child.copy(key = "silent", postedAt = 3, silent = true)
        val apps = listOf(PopupItem(owner.key), PopupItem(target.key), PopupItem(target.key))
        val state = LauncherUiState(apps = listOf(owner, target), folders = listOf(folder),
            notifications = mapOf(owner.packageName to listOf(own), target.packageName to listOf(silent, child, olderChild)),
            popups = mapOf(owner.key to apps, folder.key to apps))
        val multiple = state.copy(settings = state.settings.copy(shortcutsFolders =
            state.settings.shortcutsFolders.copy(multipleAppNotificationPreviews = true)))
        // Folder rows also name the app each preview came from; plain app rows do not.
        fun shown(row: LauncherApp, vararg notes: AppNotification) = notes.map { note ->
            if (row.folderId == null) note
            else note.copy(sourceLabel = state.apps.first { it.packageName == note.packageName }.label.ifBlank { note.packageName })
        }
        listOf(owner, folder.asApp()).forEach { row ->
            assertEquals(shown(row, child), state.notificationPreviewsFor(row))
            assertEquals(shown(row, child, own), multiple.notificationPreviewsFor(row))
            assertEquals(listOf(child, own, olderChild), multiple.notificationsFor(row, expanded = true))
            assertTrue(multiple.copy(settings = multiple.settings.copy(shortcutsFolders =
                multiple.settings.shortcutsFolders.copy(enabled = false))).notificationPreviewsFor(row).isEmpty())
        }
    }

    @Test fun memberNotificationFilteringStillRespectsModesAndProfileIdentity() {
        val silent = AppNotification("child", target.packageName, "Silent", "Body", 1, 1, true, true, silent = true)
        val shortcut = LauncherShortcut("link", target.packageName, "Shortcut", null).asApp(target)
        val workApp = target.copy(user = android.os.Process.myUserHandle(), userSerial = 10, isWorkProfile = true)
        val state = LauncherUiState(apps = listOf(owner, target, workApp), shortcutApps = listOf(shortcut),
            notifications = mapOf(target.packageName to listOf(silent)),
            settings = LauncherSettings(shortcutsFolders = ShortcutsFoldersSettings(silentNotifications = NotificationDisplay.ExpandedOnly)),
            popups = mapOf(owner.key to listOf(PopupItem(target.key))))
        assertTrue(state.notificationsFor(owner, false).isEmpty())
        assertEquals(listOf(silent), state.notificationsFor(owner, true))
        assertTrue(state.copy(settings = state.settings.copy(shortcutsFolders = ShortcutsFoldersSettings(enabled = false)))
            .notificationsFor(owner, true).isEmpty())
        val nonAppEntries = state.copy(popups = mapOf(owner.key to listOf(PopupItem(shortcut.key), PopupItem(workApp.key),
            PopupItem("widget:1", HomeLayout(widgetId = 1, widgetProvider = "fixture.target/Widget")), PopupItem("missing/Activity"))))
        assertTrue(nonAppEntries.notificationsFor(owner, true).isEmpty())
    }

    @Test fun popupModesStaySingleChoiceAndNotificationAppearanceHasItsOwnPage() {
        var state by mutableStateOf(LauncherUiState(settings = LauncherSettings(
            shortcutsFolders = ShortcutsFoldersSettings(singleLineNotificationPreviews = true))))
        compose.setContent {
            GraceLauncherTheme(dynamicColor = false) {
                LauncherSettingsScreen(state, LauncherActions(updateSettings = { change -> state = state.copy(settings = change(state.settings)) }),
                    onBack = {})
            }
        }
        fun openSetting(tag: String) {
            compose.onNodeWithTag("settings_list").performScrollToNode(hasTestTag(tag))
            compose.onNodeWithTag(tag).performClick()
        }
        compose.onNodeWithTag("notifications_access").assertDoesNotExist()
        openSetting("settings_category_shortcutsfolders")
        compose.onNodeWithTag("shortcuts_folders_enabled").assertIsOn()
        compose.onNodeWithTag("notifications_access").assertIsDisplayed()
        compose.onNodeWithTag("popup_silent").assertDoesNotExist()
        openSetting("settings_popup_notifications")
        compose.onNodeWithTag("popup_notifications_settings").assertIsDisplayed()
        compose.onNodeWithTag("notifications_access").assertDoesNotExist()
        compose.onNodeWithTag("settings_notification_appearance").assertDoesNotExist()
        compose.onNodeWithTag("settings_list").performScrollToNode(hasTestTag("popup_silent:expanded"))
        compose.onNodeWithTag("popup_silent:hidden").assertIsOn()
            .assert(hasAnyAncestor(hasTestTag("popup_silent")))
        compose.onNodeWithTag("popup_silent:expanded").performClick().assertIsOn()
        compose.onNodeWithTag("popup_silent:hidden").assertIsOff()
        // Clicking the active button must not leave a single-choice group empty.
        compose.onNodeWithTag("popup_silent:expanded").performClick().assertIsOn()
        compose.runOnIdle { assertEquals(NotificationDisplay.ExpandedOnly, state.settings.shortcutsFolders.silentNotifications) }
        compose.onNodeWithTag("settings_list").performScrollToNode(hasTestTag("popup_normal"))
        compose.onNodeWithTag("popup_single_line_previews").assertDoesNotExist()
        compose.onNodeWithTag("popup_multiple_app_previews").assertDoesNotExist()
        for (tag in listOf("popup_notification_actions", "popup_notification_direct_reply",
            "popup_notification_suggested_replies", "popup_notification_progress", "popup_hide_during_dnd")) {
            compose.onNodeWithTag("settings_list").performScrollToNode(hasTestTag(tag))
            compose.onNodeWithTag(tag).assertIsDisplayed()
        }
        compose.onNodeWithTag("popup_hide_during_dnd").assertIsOff().performClick().assertIsOn()
        compose.onNodeWithTag("settings_back").performClick()
        compose.onNodeWithTag("shortcuts_folders_settings").assertIsDisplayed()
        compose.runOnIdle { assertTrue(state.settings.shortcutsFolders.hideDuringDnd) }
        compose.onNodeWithTag("settings_back").performClick()
        openSetting("settings_category_applistsettings")
        openSetting("settings_list_appearance")
        compose.onNodeWithTag("list_appearance_controls").assertIsDisplayed()
        compose.onNodeWithTag("notification_preview:list-preview:notification-first:body", true).assertDoesNotExist()
        compose.onNodeWithTag("list_preview_folder").performScrollTo().performClick()
        compose.onNodeWithTag("folder_popup").assertIsDisplayed()
        compose.onNodeWithTag("notification_preview:list-preview:messages:body", true).assertDoesNotExist()
        compose.onNodeWithTag("folder_popup").performSemanticsAction(SemanticsActions.Dismiss)
        compose.onNodeWithTag("settings_back").performClick()
        compose.onNodeWithTag("settings_back").performClick()
        openSetting("settings_category_shortcutsfolders")
        openSetting("settings_notification_appearance")
        compose.onNodeWithTag("notification_preview:list-preview:notification-first:body", true).assertExists()
        compose.onNodeWithTag("list_notification_controls").performScrollToNode(hasTestTag("popup_single_line_previews"))
        compose.onNodeWithTag("popup_single_line_previews").assertIsOn().performClick().assertIsOff()
        compose.onNodeWithTag("list_notification_controls").performScrollToNode(hasTestTag("popup_multiple_app_previews"))
        compose.onNodeWithTag("popup_multiple_app_previews").assertIsOff().performClick().assertIsOn()
        compose.runOnIdle {
            assertFalse(state.settings.shortcutsFolders.singleLineNotificationPreviews)
            assertTrue(state.settings.shortcutsFolders.multipleAppNotificationPreviews)
            assertEquals(NotificationDisplay.ExpandedOnly, state.settings.shortcutsFolders.silentNotifications)
        }
        compose.onNodeWithTag("settings_back").performClick()
        openSetting("settings_notification_appearance")
        compose.onNodeWithTag("list_notification_controls").performScrollToNode(hasTestTag("popup_single_line_previews"))
        compose.onNodeWithTag("popup_single_line_previews").assertIsOff()
        compose.onNodeWithTag("list_notification_controls").performScrollToNode(hasTestTag("popup_multiple_app_previews"))
        compose.onNodeWithTag("popup_multiple_app_previews").assertIsOn()
    }

    @Test fun desktopAppearanceTogglesUpdateThePreviewAndPreserveCompactArrowPreference() {
        var state by mutableStateOf(LauncherUiState())
        compose.setContent {
            GraceLauncherTheme(dynamicColor = false) {
                LauncherSettingsScreen(state, LauncherActions(updateSettings = { change -> state = state.copy(settings = change(state.settings)) }),
                    onBack = {}, initialPage = "NotificationAppearance")
            }
        }
        fun toggle(tag: String): SemanticsNodeInteraction {
            compose.onNodeWithTag("list_notification_controls").performScrollToKey(tag)
            return compose.onNodeWithTag(tag)
        }
        val arrow = compose.onNodeWithTag("notification_arrow:app:list.preview.notifications/Sample", true)
        arrow.assertExists()
        toggle("notification_center_icons").assertIsOn().performClick()
        toggle("notification_absolute_time").assertIsOff().performClick()
        toggle("notification_compact_arrow").assertIsOff().performClick()
        toggle("notification_show_popup_button").assertIsOn().performClick()
        arrow.assertDoesNotExist()
        toggle("notification_compact_arrow").assertIsNotEnabled()
        toggle("notification_show_popup_button").performClick()
        toggle("notification_compact_arrow").assertIsOn().assertIsEnabled()
        arrow.assertExists()
        compose.runOnIdle {
            assertFalse(state.settings.shortcutsFolders.centerNotificationIcons)
            assertTrue(state.settings.shortcutsFolders.showAbsoluteNotificationTime)
        }
    }

    @Test fun notificationIndicatorsCanBeCombinedOrClearedInThePreview() {
        var state by mutableStateOf(LauncherUiState(settings = LauncherSettings(
            shortcutsFolders = ShortcutsFoldersSettings.decode("""{"enabled":true}"""))))
        compose.setContent {
            GraceLauncherTheme(dynamicColor = false) {
                LauncherSettingsScreen(state, LauncherActions(updateSettings = { change -> state = state.copy(settings = change(state.settings)) }),
                    onBack = {}, initialPage = "NotificationAppearance")
            }
        }
        fun button(mode: NotificationIndicator) = compose.onNodeWithTag("notification_indicator:${mode.id}")
        val sample = "list.preview.notifications/Sample"
        val arrow = compose.onNodeWithTag("notification_arrow:app:$sample", true)
        val dot = compose.onNodeWithTag("notification_dot:$sample", true)
        val frame = compose.onNodeWithTag("notification_frame:$sample", true)
        val body = compose.onNodeWithTag("notification_preview:list-preview:notification-first:body", true)
        button(NotificationIndicator.Text).assertIsOn()
        arrow.assertExists()
        body.assertExists()
        for (mode in listOf(NotificationIndicator.Dot, NotificationIndicator.Outline, NotificationIndicator.Shade)) {
            button(mode).assertIsOff().performClick().assertIsOn()
        }
        dot.assertExists()
        frame.assertExists()
        compose.onNodeWithTag("notification_dot:list.preview.app0/Sample", true).assertDoesNotExist()
        compose.runOnIdle {
            val saved = ShortcutsFoldersSettings.decode(state.settings.shortcutsFolders.encode())
            assertEquals(NotificationIndicator.entries.toSet(), saved.notificationIndicators)
        }
        button(NotificationIndicator.Text).performClick()
        dot.assertExists()
        frame.assertExists()
        arrow.assertDoesNotExist()
        body.assertDoesNotExist()
        compose.onNodeWithTag("notification_arrow:folder:list-preview", true).assertExists()
        for (mode in listOf(NotificationIndicator.Dot, NotificationIndicator.Outline, NotificationIndicator.Shade)) {
            button(mode).performClick().assertIsOff()
        }
        dot.assertDoesNotExist()
        frame.assertDoesNotExist()
        compose.runOnIdle { assertTrue(ShortcutsFoldersSettings.decode(state.settings.shortcutsFolders.encode()).notificationIndicators.isEmpty()) }
        button(NotificationIndicator.Text).performClick()
        arrow.assertExists()
        body.assertExists()
    }

    @Test fun indicatorOptionsFollowTheirModesAndResetIndependently() {
        var state by mutableStateOf(LauncherUiState())
        compose.setContent {
            GraceLauncherTheme(dynamicColor = false) {
                LauncherSettingsScreen(state, LauncherActions(updateSettings = { change -> state = state.copy(settings = change(state.settings)) }),
                    onBack = {}, initialPage = "NotificationAppearance")
            }
        }
        val controls = compose.onNodeWithTag("list_notification_controls")
        fun option(key: String, tag: String = key): SemanticsNodeInteraction {
            controls.performScrollToKey(key)
            return compose.onNodeWithTag(tag, useUnmergedTree = true)
        }
        fun toggleMode(id: String) = option("notification_indicators", "notification_indicator:$id").performClick()
        val colors = "notification_indicator_app_color"
        val numbers = "notification_dot_show_count"
        val radius = "notification_outline_radius"
        val opacity = "notification_shade_opacity"
        val blur = "notification_shade_blur"
        val strength = "notification_shade_blur_radius"
        compose.onNodeWithTag(colors).assertDoesNotExist()
        toggleMode("dot")
        option(colors).assertIsOff().performClick()
        option(numbers).assertIsOff().performClick()
        compose.onNodeWithTag(radius).assertDoesNotExist()
        toggleMode("outline")
        option(radius, "${radius}_slider").performSemanticsAction(SemanticsActions.SetProgress) { it(5f) }
        toggleMode("shade")
        option(opacity, "${opacity}_slider").performSemanticsAction(SemanticsActions.SetProgress) { it(70f) }
        compose.onNodeWithTag(strength).assertDoesNotExist()
        if (android.os.Build.VERSION.SDK_INT >= 37) {
            val blurSwitch = option(blur).assertIsOff()
            val following = compose.onNodeWithTag("popup_single_line_previews", useUnmergedTree = true)
            val before = following.fetchSemanticsNode().positionInRoot.y
            val positions = mutableListOf<Float>()
            compose.mainClock.autoAdvance = false
            try {
                blurSwitch.performClick()
                repeat(8) {
                    compose.mainClock.advanceTimeByFrame()
                    positions += following.fetchSemanticsNode().positionInRoot.y
                }
            } finally { compose.mainClock.autoAdvance = true }
            val after = following.fetchSemanticsNode().positionInRoot.y
            assertTrue("The following row should move through intermediate positions", positions.any { it > before && it < after })
            val slider = option(strength, "${strength}_slider")
            if (androidx.compose.ui.semantics.SemanticsProperties.Disabled !in slider.fetchSemanticsNode().config) {
                slider.performSemanticsAction(SemanticsActions.SetProgress) { it(32f) }
                compose.runOnIdle {
                    val style = ShortcutsFoldersSettings.decode(state.settings.shortcutsFolders.encode()).indicatorStyle
                    assertTrue(style.blurShadeBackground)
                    assertEquals(32, style.shadeBlurRadius)
                }
                toggleMode("shade")
                compose.onNodeWithTag(strength).assertDoesNotExist()
                toggleMode("shade")
                option(strength, "${strength}_slider_reset").assertIsEnabled().performClick()
            }
            option(blur, "${blur}_reset").assertIsEnabled().performClick()
            compose.onNodeWithTag(strength).assertDoesNotExist()
        } else {
            option(blur).assertIsNotEnabled()
            compose.onNodeWithText(androidx.test.platform.app.InstrumentationRegistry.getInstrumentation()
                .targetContext.getString(R.string.notification_shade_blur_requires_android_17), useUnmergedTree = true).assertExists()
        }
        compose.runOnIdle {
            val saved = ShortcutsFoldersSettings.decode(state.settings.shortcutsFolders.encode()).indicatorStyle
            assertEquals(NotificationIndicatorStyle(useAppColor = true, outlineRadiusDp = 5, showCount = true, shadeOpacity = 70), saved)
        }
        toggleMode("outline")
        compose.onNodeWithTag(radius).assertDoesNotExist()
        toggleMode("outline")
        option(radius, "${radius}_slider_reset").assertIsEnabled().performClick()
        option(opacity, "${opacity}_slider_reset").assertIsEnabled().performClick()
        option(colors, "${colors}_reset").assertIsEnabled().performClick()
        option(numbers, "${numbers}_reset").assertIsEnabled().performClick()
        compose.runOnIdle { assertEquals(NotificationIndicatorStyle(), state.settings.shortcutsFolders.indicatorStyle) }
    }

    @Test fun fontTabKeepsThePreviewAndMarkReadOnlyDismissesItsFirstSample() {
        var settings by mutableStateOf(ShortcutsFoldersSettings())
        compose.setContent {
            GraceLauncherTheme(dynamicColor = false) {
                LauncherSettingsScreen(LauncherUiState(settings = LauncherSettings(shortcutsFolders = settings)),
                    LauncherActions(performNotificationAction = { _, _, _, _, _ -> error("Preview called a live action") }),
                    onBack = {}, initialPage = "NotificationAppearance")
            }
        }
        val style = compose.onNodeWithTag("notification_tab:Style")
        val font = compose.onNodeWithTag("notification_tab:Font")
        val controls = compose.onNodeWithTag("list_notification_controls")
        style.assertIsSelected()
        controls.performScrollToNode(hasTestTag("notification_wider_details"))
        font.performClick().assertIsSelected()
        controls.assertDoesNotExist()
        compose.onNodeWithTag("list_appearance_preview").assertIsDisplayed()

        val first = "list-preview:notification-first"
        val second = "list-preview:notification-second"
        compose.onNodeWithTag("notification_arrow:app:list.preview.notifications/Sample", true).performClick()
        val action = compose.onNodeWithTag("notification_action:$first:mark-read")
        action.assertIsDisplayed()
        compose.onNodeWithTag("notification_action:$second:mark-read").assertDoesNotExist()
        compose.runOnIdle { settings = settings.copy(notificationActions = false) }
        action.assertDoesNotExist()
        compose.runOnIdle { settings = settings.copy(notificationActions = true) }
        action.performClick()
        compose.onNodeWithTag("notification:$first").assertDoesNotExist()
        compose.onNodeWithTag("notification:$second").assertIsDisplayed()
        compose.onNodeWithTag("shortcut_popup").performSemanticsAction(SemanticsActions.Dismiss)
        font.assertIsSelected()
        style.performClick().assertIsSelected()
        compose.onNodeWithTag("notification_wider_details").assertIsDisplayed()
        compose.onNodeWithTag("notification_preview:$second:body", true).assertIsDisplayed()
    }

    @Test fun masterSwitchDisablesAppPopupButDoesNotHideOrDisableFolders() {
        compose.setContent {
            GraceLauncherTheme(dynamicColor = false) {
                LauncherScreen(LauncherUiState(apps = listOf(owner, target), favoriteKeys = setOf(owner.key),
                    folders = listOf(folder), isLoadingApps = false, settings = LauncherSettings(
                        shortcutsFolders = ShortcutsFoldersSettings(enabled = false))),
                    onDateClick = {}, onClockClick = {}, onLaunchApp = {}, onToggleFavorite = {})
            }
        }
        compose.onNodeWithTag("app:${owner.key}").performTouchInput { swipeRight() }
        compose.onNodeWithTag("shortcut_popup").assertDoesNotExist()
        compose.onNodeWithTag("folder:${folder.id}").assertIsDisplayed().performTouchInput { swipeRight() }
        compose.onNodeWithTag("folder_popup").assertIsDisplayed()
    }

    @Test fun openingAndClosingEmitOneHapticEachIncludingDirectDismissal() {
        val feedback = mutableListOf<HapticFeedbackType>()
        val haptics = object : HapticFeedback {
            override fun performHapticFeedback(hapticFeedbackType: HapticFeedbackType) { feedback += hapticFeedbackType }
        }
        var visible by mutableStateOf(true)
        var reveal by mutableStateOf(ShortcutRevealState())
        compose.setContent {
            GraceLauncherTheme(dynamicColor = false) {
                CompositionLocalProvider(LocalHapticFeedback provides haptics) {
                    if (visible) SwipeRevealPanel(Rect(20f, 80f, 60f, 120f), reveal, "panel", "Panel", { visible = false }) { Text("Item") }
                }
            }
        }
        compose.runOnIdle { assertEquals(listOf(HapticFeedbackType.GestureThresholdActivate), feedback); reveal.expanded = false }
        compose.waitForIdle()
        compose.runOnIdle {
            assertEquals(listOf(HapticFeedbackType.GestureThresholdActivate, HapticFeedbackType.GestureEnd), feedback)
            reveal = ShortcutRevealState(); visible = true
        }
        compose.runOnIdle { visible = false }
        compose.runOnIdle { assertEquals(List(2) { listOf(HapticFeedbackType.GestureThresholdActivate, HapticFeedbackType.GestureEnd) }.flatten(), feedback) }
    }
}
