package com.galaxyrio.gracelauncher

import android.content.ComponentName
import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.SdkSuppress
import androidx.test.platform.app.InstrumentationRegistry
import com.galaxyrio.gracelauncher.data.*
import com.galaxyrio.gracelauncher.data.notifications.AppNotification
import com.galaxyrio.gracelauncher.ui.LauncherActions
import com.galaxyrio.gracelauncher.ui.LauncherScreen
import com.galaxyrio.gracelauncher.ui.LauncherUiState
import com.galaxyrio.gracelauncher.ui.components.LauncherAppRow
import com.galaxyrio.gracelauncher.ui.components.FolderRow
import com.galaxyrio.gracelauncher.ui.components.LocalPopupGestureSettings
import com.galaxyrio.gracelauncher.ui.components.LocalNotificationShadeBlur
import com.galaxyrio.gracelauncher.ui.components.NotificationShadeBlurSurface
import com.galaxyrio.gracelauncher.ui.components.rememberNotificationShadeBlur
import com.galaxyrio.gracelauncher.ui.theme.GraceLauncherTheme
import java.io.File
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AppNotificationUiTest {
    @get:Rule val compose = createComposeRule()
    private val app = LauncherApp(ComponentName("fixture.chat", "ChatActivity"), "Messages", null)
    private val browser = LauncherApp(ComponentName("fixture.browser", "BrowserActivity"), "Chrome", null)
    private val message = AppNotification("message-1", app.packageName, "Two new messages",
        "My computer: This is a longer message preview. ".repeat(4).trim(), System.currentTimeMillis(), 1, true, true)
    private var notifications by mutableStateOf(listOf(message))
    private val dismissed = mutableListOf<String>()
    private val opened = mutableListOf<String>()
    private var launchedApps = 0
    private var others: Map<String, List<AppNotification>> = emptyMap()
    private var popupSettings by mutableStateOf(ShortcutsFoldersSettings())

    private fun show(drawer: Boolean = false, shortcutAccess: Boolean = true, folders: List<LauncherFolder> = emptyList(),
        shortcutsFolders: ShortcutsFoldersSettings = ShortcutsFoldersSettings(),
        otherNotifications: Map<String, List<AppNotification>> = emptyMap(), listAppearance: ListAppearance = ListAppearance()) {
        others = otherNotifications
        popupSettings = shortcutsFolders
        val shortcuts = ShortcutResult(if (shortcutAccess) ShortcutStatus.Ready else ShortcutStatus.DefaultLauncherRequired,
            if (shortcutAccess) listOf(LauncherShortcut("compose", app.packageName, "Compose", null),
                LauncherShortcut("inbox", app.packageName, "Inbox", null)) else emptyList())
        compose.setContent {
            GraceLauncherTheme(dynamicColor = false) {
                Box(Modifier.fillMaxSize().background(Color(0xFF25302F))) {
                    LauncherScreen(
                        LauncherUiState(apps = listOf(browser, app), favoriteKeys = setOf(browser.key, app.key), folders = folders,
                            isLoadingApps = false, hasShortcutAccess = shortcutAccess, textMode = WallpaperTextMode.Light,
                            notifications = mapOf(app.packageName to notifications) + otherNotifications,
                            settings = LauncherSettings(shortcutsFolders = popupSettings, listAppearance = listAppearance)),
                        onDateClick = {}, onClockClick = {}, onToggleFavorite = {}, onLaunchApp = { launchedApps++ },
                        initialDrawerOpen = drawer,
                        actions = LauncherActions(
                            shortcuts = { shortcuts }, cachedShortcuts = { shortcuts },
                            dismissNotification = { key, revision ->
                                val current = (notifications + others.values.flatten()).firstOrNull { it.key == key && it.revision == revision }
                                if (current == null) false else {
                                    dismissed += key
                                    notifications = notifications.filterNot { it.key == key }
                                    true
                                }
                            },
                            openNotification = { key, _ -> opened += key; true },
                        ),
                    )
                }
            }
        }
    }

    @Test fun textOffKeepsTheAppSwipeAndFolderNotificationArrows() {
        val folder = LauncherFolder("mail", "Mail", listOf(app.key), FolderPlacement.Favorites)
        show(folders = listOf(folder), shortcutsFolders = ShortcutsFoldersSettings(
            notificationIndicators = setOf(NotificationIndicator.Dot, NotificationIndicator.Shade)))
        val row = "app:${app.key}"
        fun home(tag: String) = compose.onNode(hasTestTag(tag) and hasAnyAncestor(hasTestTag("home_content")), true)
        home("notification_arrow:$row").assertDoesNotExist()
        home("$row:label").assertTextEquals(app.label)
        home("notification_dot:${app.key}").assertIsDisplayed()
        home("notification_arrow:${folder.key}").assertIsDisplayed()
        home(row).performTouchInput { swipeRight() }
        compose.onNodeWithTag("notification:${message.key}").assertIsDisplayed()
        compose.onNodeWithTag("shortcut_popup").performSemanticsAction(SemanticsActions.Dismiss)
        home(folder.key).performClick()
        val member = hasAnyAncestor(hasTestTag("folder_app:${app.key}"))
        compose.onNode(member and hasTestTag("notification_preview:${message.key}:body"), true).assertIsDisplayed()
        compose.onNode(member and hasTestTag("notification_dot:${app.key}"), true).assertDoesNotExist()
        compose.onNode(member and hasTestTag("notification_frame:${app.key}"), true).assertDoesNotExist()
        compose.onNodeWithTag("popup_notification_arrow:${app.key}").assertIsDisplayed()
        compose.runOnIdle { popupSettings = popupSettings.copy(showNotificationPopupButton = false) }
        compose.onNodeWithTag("popup_notification_arrow:${app.key}").assertDoesNotExist()
        compose.onNode(member and hasTestTag("notification_preview:${message.key}:body"), true).assertIsDisplayed()
    }

    @Test fun drawerFrameFitsTheIconUntilTextIsEnabledAndDisappearsWithTheNotification() {
        show(drawer = true, shortcutsFolders = ShortcutsFoldersSettings(notificationIndicators = setOf(NotificationIndicator.Outline)),
            listAppearance = ListAppearance(names = AppNameVisibility.Neither))
        val appInDrawer = hasAnyAncestor(hasTestTag("app_drawer")) and hasAnyAncestor(hasTestTag("app:${app.key}"))
        fun drawer(tag: String) = compose.onNode(hasTestTag(tag) and appInDrawer, true)
        val frame = drawer("notification_frame:${app.key}")
        val icon = drawer("app:${app.key}:icon").fetchSemanticsNode().boundsInRoot
        val outline = frame.fetchSemanticsNode().boundsInRoot
        assertEquals(icon.width + with(compose.density) { 16.dp.toPx() }, outline.width, 1f)
        assertEquals(outline.width, outline.height, 1f)
        assertEquals(icon.center.x, outline.center.x, 1f)
        assertEquals(icon.center.y, outline.center.y, 1f)
        compose.runOnIdle { popupSettings = popupSettings.copy(notificationIndicators = setOf(NotificationIndicator.Shade)) }
        assertEquals(outline, frame.fetchSemanticsNode().boundsInRoot)
        compose.runOnIdle { popupSettings = popupSettings.copy(notificationIndicators = setOf(NotificationIndicator.Text, NotificationIndicator.Shade)) }
        assertTrue(frame.fetchSemanticsNode().boundsInRoot.width > outline.width)
        drawer("notification_preview:${message.key}:body").assertIsDisplayed()
        compose.runOnIdle { notifications = emptyList() }
        frame.assertDoesNotExist()
    }

    @Test fun iconOnlyFrameFollowsNonSquareArtworkAndLayersShadeBehindTheOutline() {
        val art = Bitmap.createBitmap(80, 40, Bitmap.Config.ARGB_8888).apply { eraseColor(android.graphics.Color.WHITE) }
        val rectangular = app.copy(icon = art.asImageBitmap())
        val backdrop = Color(0xFF808080)
        var wallpaper by mutableStateOf(WallpaperBrightness.Dark)
        popupSettings = popupSettings.copy(notificationIndicators = setOf(NotificationIndicator.Outline))
        compose.setContent {
            GraceLauncherTheme(darkTheme = false, dynamicColor = false, fontColors = FontColors(wallpaperBrightness = wallpaper)) {
                CompositionLocalProvider(LocalPopupGestureSettings provides popupSettings) {
                    Box(Modifier.fillMaxSize().background(backdrop)) {
                        LauncherAppRow(rectangular, {}, {}, showLabel = false, notifications = listOf(message))
                    }
                }
            }
        }
        val frame = compose.onNodeWithTag("notification_frame:${app.key}", true)
        fun Bitmap.at(x: Float, y: Float) = getPixel((width * x).toInt(), (height * y).toInt())
        val outline = frame.captureToImage().asAndroidBitmap()
        val outside = outline.at(.5f, .1f)
        val stroke = outline.at(.02f, .5f)
        assertEquals(backdrop.toArgb(), outside)
        assertNotEquals(outside, stroke)
        assertEquals(outside, outline.at(.07f, .5f))
        compose.runOnIdle { popupSettings = popupSettings.copy(notificationIndicators = popupSettings.notificationIndicators + NotificationIndicator.Shade) }
        val combined = frame.captureToImage().asAndroidBitmap()
        assertEquals(outside, combined.at(.5f, .1f))
        assertEquals(stroke, combined.at(.02f, .5f))
        assertEquals(Color.Black.copy(alpha = .25f).compositeOver(backdrop).toArgb(), combined.at(.07f, .5f))
        compose.runOnIdle { wallpaper = WallpaperBrightness.Light }
        val lightShade = Color.White.copy(alpha = .25f).compositeOver(backdrop).toArgb()
        assertEquals(lightShade, frame.captureToImage().asAndroidBitmap().at(.07f, .5f))
        compose.runOnIdle { popupSettings = popupSettings.copy(indicatorStyle = popupSettings.indicatorStyle.copy(useAppColor = true)) }
        assertEquals(lightShade, frame.captureToImage().asAndroidBitmap().at(.07f, .5f))
    }

    @Test fun drawerBadgeCountsAllVisibleMessagesEvenWithOneTextPreview() {
        notifications = listOf(message.copy(badgeCount = 4), message.copy(key = "older", postedAt = message.postedAt - 1),
            message.copy(key = "silent", silent = true, badgeCount = 100))
        show(drawer = true, shortcutsFolders = ShortcutsFoldersSettings(notificationIndicators = setOf(NotificationIndicator.Text, NotificationIndicator.Dot),
            indicatorStyle = NotificationIndicatorStyle(showCount = true)))
        val inDrawer = hasAnyAncestor(hasTestTag("app_drawer"))
        val row = compose.onNode(hasTestTag("app:${app.key}") and inDrawer, true)
        val resources = InstrumentationRegistry.getInstrumentation().targetContext.resources
        fun assertCount(n: Int) = row.assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription,
            resources.getQuantityString(R.plurals.notification_badge_count, n, n)))
        assertCount(5)
        compose.onNode(hasTestTag("notification_preview:older:body") and inDrawer, true).assertDoesNotExist()
        compose.runOnIdle { notifications = listOf(message.copy(badgeCount = 102)) }
        assertCount(102)
        compose.runOnIdle { notifications = emptyList() }
        compose.onNode(hasTestTag("notification_dot:${app.key}") and inDrawer, true).assertDoesNotExist()
    }

    @SdkSuppress(minSdkVersion = 37)
    @Test fun shadeBlursOnlyTheBackdropInsideTheNotificationRow() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val manager = instrumentation.targetContext.getSystemService(android.view.WindowManager::class.java)
        org.junit.Assume.assumeTrue(manager.isCrossWindowBlurEnabled)
        var row = Rect.Zero
        var rowTop by mutableStateOf(72.dp)
        var showName by mutableStateOf(true)
        val disc = Bitmap.createBitmap(96, 96, Bitmap.Config.ARGB_8888).apply {
            android.graphics.Canvas(this).drawCircle(48f, 48f, 48f, android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG))
        }
        var sample by mutableStateOf(app.copy(icon = disc.asImageBitmap()))
        popupSettings = popupSettings.copy(notificationIndicators = setOf(NotificationIndicator.Shade),
            indicatorStyle = NotificationIndicatorStyle(shadeOpacity = 0))
        compose.setContent {
            GraceLauncherTheme(dynamicColor = false) {
                Box(Modifier.fillMaxSize()) {
                    // A striped surface stands in for the system wallpaper without changing the device wallpaper.
                    AndroidView(factory = { context -> android.view.SurfaceView(context).apply {
                        compositionOrder = -3
                        holder.addCallback(object : android.view.SurfaceHolder.Callback {
                            override fun surfaceCreated(holder: android.view.SurfaceHolder) = Unit
                            override fun surfaceDestroyed(holder: android.view.SurfaceHolder) = Unit
                            override fun surfaceChanged(holder: android.view.SurfaceHolder, format: Int, width: Int, height: Int) {
                                val canvas = holder.lockCanvas()
                                try {
                                    canvas.drawColor(android.graphics.Color.WHITE)
                                    val ink = android.graphics.Paint().apply { color = android.graphics.Color.BLACK }
                                    for (x in 0 until width step 8) canvas.drawRect(x.toFloat(), 0f, x + 4f, height.toFloat(), ink)
                                } finally { holder.unlockCanvasAndPost(canvas) }
                            }
                        })
                    } }, modifier = Modifier.matchParentSize())
                    val scene = rememberNotificationShadeBlur(popupSettings, visible = true)
                    NotificationShadeBlurSurface(scene, popupSettings.indicatorStyle.shadeBlurRadius.dp, Modifier.matchParentSize())
                    CompositionLocalProvider(LocalNotificationShadeBlur provides scene, LocalPopupGestureSettings provides popupSettings) {
                        LauncherAppRow(sample, {}, {}, Modifier.padding(start = 24.dp, top = rowTop).width(248.dp)
                            .onGloballyPositioned { node ->
                                val origin = node.localToScreen(Offset.Zero)
                                row = Rect(origin.x, origin.y, origin.x + node.size.width, origin.y + node.size.height)
                            }, showLabel = showName, notifications = listOf(message))
                    }
                }
            }
        }
        compose.waitForIdle()
        fun visibleContrast(blurred: Boolean, alsoClearAt: Int? = null,
            probe: Offset = Offset(row.left + row.width * .65f, row.center.y)): Boolean {
            val image = instrumentation.uiAutomation.takeScreenshot() ?: return false
            try {
                fun contrast(y: Int): Int {
                    val x = probe.x.toInt() - 12
                    val samples = (x until x + 24).map { android.graphics.Color.red(image.getPixel(it, y)) }
                    return samples.max() - samples.min()
                }
                val inside = contrast(probe.y.toInt())
                return contrast(row.top.toInt() - 12) > 180 && (alsoClearAt == null || contrast(alsoClearAt) > 180) &&
                    (if (blurred) inside < 70 else inside > 180)
            } finally { image.recycle() }
        }
        compose.waitUntil(5_000) { visibleContrast(blurred = false) }
        compose.runOnIdle { popupSettings = popupSettings.copy(indicatorStyle = popupSettings.indicatorStyle.copy(blurShadeBackground = true)) }
        compose.waitUntil(5_000) { visibleContrast(blurred = true) }
        val oldCenter = row.center.y.toInt()
        compose.runOnIdle { rowTop = 168.dp }
        compose.waitUntil(5_000) { visibleContrast(blurred = true, alsoClearAt = oldCenter) }
        compose.runOnIdle { popupSettings = popupSettings.copy(indicatorStyle = popupSettings.indicatorStyle.copy(shadeBlurRadius = 0)) }
        compose.waitUntil(5_000) { visibleContrast(blurred = false) }
        compose.runOnIdle {
            showName = false
            popupSettings = popupSettings.copy(indicatorStyle = popupSettings.indicatorStyle.copy(
                shadeOpacity = NotificationIndicatorStyle.DefaultShadeOpacity))
        }
        fun bounds(tag: String) = compose.onNodeWithTag(tag, true).fetchSemanticsNode().boundsInWindow
        val windowOrigin = row.topLeft - bounds("app:${app.key}").topLeft
        val frame = bounds("notification_frame:${app.key}").translate(windowOrigin)
        val icon = bounds("app:${app.key}:icon").translate(windowOrigin)
        val rim = Offset(frame.center.x, (frame.top + icon.top) / 2)
        compose.waitUntil(5_000) { visibleContrast(blurred = false, probe = rim) }
        compose.runOnIdle { popupSettings = popupSettings.copy(indicatorStyle = popupSettings.indicatorStyle.copy(shadeBlurRadius = 16)) }
        compose.waitUntil(5_000) { visibleContrast(blurred = true, probe = rim) }
        // Transparent artwork reveals the blurred center of the same circular backplate.
        val ring = disc.copy(Bitmap.Config.ARGB_8888, true)
        android.graphics.Canvas(ring).drawCircle(48f, 48f, 20f, android.graphics.Paint().apply {
            xfermode = android.graphics.PorterDuffXfermode(android.graphics.PorterDuff.Mode.CLEAR)
        })
        compose.runOnIdle { sample = sample.copy(icon = ring.asImageBitmap()) }
        compose.waitUntil(5_000) { visibleContrast(blurred = true, probe = icon.center) }
    }

    @SdkSuppress(minSdkVersion = 31)
    @Test fun dotAndOutlineShareLauncherColorsAndShadeUsesAppTrayWithItsOwnOpacity() {
        val seed = 0xff207241.toInt()
        val sample = app.copy(originalIconColor = seed)
        val palette = com.materialkolor.PaletteStyle.Vibrant
        var dark by mutableStateOf(false)
        popupSettings = popupSettings.copy(notificationIndicators = setOf(NotificationIndicator.Dot, NotificationIndicator.Outline, NotificationIndicator.Shade))
        compose.setContent {
            GraceLauncherTheme(darkTheme = dark, dynamicColor = true, paletteStyle = palette) {
                CompositionLocalProvider(LocalPopupGestureSettings provides popupSettings) {
                    Box(Modifier.fillMaxSize().background(Color.Black)) {
                        LauncherAppRow(sample, {}, {}, Modifier.width(280.dp), notifications = listOf(message))
                    }
                }
            }
        }
        val dot = compose.onNodeWithTag("notification_dot:${sample.key}", true)
        val frame = compose.onNodeWithTag("notification_frame:${sample.key}", true)
        fun Bitmap.at(x: Float, y: Float) = getPixel((width * x).toInt(), (height * y).toInt())
        fun assertColors(color: Int) {
            assertEquals(color, dot.captureToImage().asAndroidBitmap().at(.5f, .5f))
            assertEquals(color, frame.captureToImage().asAndroidBitmap().at(.5f, .015f))
        }
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        assertColors(context.getColor(android.R.color.system_accent3_200))
        compose.runOnIdle { dark = true }
        assertColors(context.getColor(android.R.color.system_accent3_100))
        compose.runOnIdle { popupSettings = popupSettings.copy(indicatorStyle = NotificationIndicatorStyle(useAppColor = true, shadeOpacity = 100)) }
        val tray = launcherIconColors(seed, true, palette).first
        assertColors(tray)
        val rounded = frame.captureToImage().asAndroidBitmap()
        assertEquals(tray, rounded.at(.8f, .5f))
        assertEquals(android.graphics.Color.BLACK, rounded.getPixel(2, 2))
        compose.runOnIdle { popupSettings = popupSettings.copy(indicatorStyle = popupSettings.indicatorStyle.copy(outlineRadiusDp = 0, shadeOpacity = 0)) }
        val square = frame.captureToImage().asAndroidBitmap()
        assertEquals(tray, square.getPixel(1, 1))
        assertEquals(android.graphics.Color.BLACK, square.at(.8f, .5f))
    }

    @Test fun homePreviewArrowOpensNotificationAboveShortcutsAndLeftSwipeClearsOnlyIt() {
        show()
        compose.onNode(hasText("Two new messages") and hasAnyAncestor(hasTestTag("home_content")), useUnmergedTree = true).assertIsDisplayed()
        screenshot("notifications-home.png")
        compose.onNodeWithTag("notification_arrow:app:${app.key}").performClick()
        val notification = compose.onNodeWithTag("notification:${message.key}").assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        val shortcut = compose.onNodeWithTag("shortcut:compose").assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        assertTrue(notification.bottom <= shortcut.top)
        screenshot("notifications-popup.png")
        compose.onNodeWithTag("notification:${message.key}").performTouchInput { swipeLeft() }
        compose.onNodeWithTag("notification:${message.key}").assertDoesNotExist()
        compose.onNodeWithTag("shortcut:compose").assertIsDisplayed()
        compose.runOnIdle { assertEquals(listOf(message.key), dismissed); assertEquals(0, launchedApps); assertTrue(opened.isEmpty()) }
    }

    @Test fun folderPopupRowLeftSwipeDismissesItsAppWithoutConfirmationWhenDismissIsChosen() {
        val folder = LauncherFolder(id = "chats", name = "Chats", appKeys = listOf(app.key), placement = FolderPlacement.Favorites)
        show(folders = listOf(folder), shortcutsFolders = ShortcutsFoldersSettings().withGesture(PopupGesture.SwipeLeft,
            PopupGestureActions(selected = setOf(PopupGestureAction.DismissAllNotifications)), PopupGestureScope.InsidePopup))
        compose.onNodeWithTag("folder:${folder.id}").performClick()
        compose.onNodeWithTag("folder_app:${app.key}").assertIsDisplayed().performTouchInput { swipeLeft() }
        compose.onNodeWithTag("notification:${message.key}").assertDoesNotExist()
        compose.runOnIdle { assertEquals(listOf(message.key), dismissed); assertEquals(0, launchedApps) }
    }

    @Test fun reopeningFolderAfterViewingMemberNotificationAlwaysStartsAtFolder() {
        val folder = LauncherFolder("mail", "Mail", listOf(app.key, browser.key), FolderPlacement.Favorites)
        show(folders = listOf(folder))
        val folderRow = compose.onNodeWithTag(folder.key)
        val summary = compose.onNode(hasTestTag("notification_gesture:${message.key}") and
            hasAnyAncestor(hasTestTag(folder.key)), useUnmergedTree = true)
        val member = compose.onNodeWithTag("folder_app:${app.key}")
        val child = compose.onNodeWithTag("shortcut_popup")
        folderRow.performClick()
        // Enter through the member arrow, leave the unread notification in place, then reopen from its summary.
        compose.onNodeWithTag("popup_notification_arrow:${app.key}").performClick()
        child.assertIsDisplayed().performSemanticsAction(SemanticsActions.Dismiss)
        child.assertDoesNotExist()
        summary.performTouchInput { swipeRight() }
        member.assertIsDisplayed()
        child.assertDoesNotExist()
        // Re-enter using the member's gesture and reopen using the folder's arrow.
        member.performTouchInput { swipeRight() }
        child.assertIsDisplayed().performSemanticsAction(SemanticsActions.Dismiss)
        child.assertDoesNotExist()
        compose.onNodeWithTag("notification_arrow:${folder.key}").performClick()
        member.assertIsDisplayed()
        child.assertDoesNotExist()
        compose.runOnIdle { assertTrue(opened.isEmpty()); assertTrue(dismissed.isEmpty()) }
    }

    @Test fun insideRightSwipeDismissesOnlyTouchedCardAndInsideDoubleTapOpensMember() {
        val folder = LauncherFolder("mail", "Mail", listOf(app.key), FolderPlacement.Favorites)
        val second = message.copy(key = "second", title = "Second")
        notifications = listOf(message, second)
        val right = PopupGestureActions(order = listOf(PopupGestureAction.OpenPopup, PopupGestureAction.DismissNotification),
            selected = setOf(PopupGestureAction.OpenPopup, PopupGestureAction.DismissNotification))
        show(folders = listOf(folder), shortcutsFolders = ShortcutsFoldersSettings()
            .withGesture(PopupGesture.SwipeRight, right, PopupGestureScope.InsidePopup)
            .withGesture(PopupGesture.DoubleTap, PopupGestureActions(selected = setOf(PopupGestureAction.OpenPopup)),
                PopupGestureScope.InsidePopup))
        compose.onNodeWithTag(folder.key).performClick()
        compose.onNodeWithTag("folder_app:${app.key}").performTouchInput { doubleClick() }
        compose.onNodeWithTag("notification:${second.key}").assertIsDisplayed().performTouchInput { swipeRight() }
        compose.onNodeWithTag("notification:${second.key}").assertDoesNotExist()
        compose.onNodeWithTag("notification:${message.key}").assertIsDisplayed()
        compose.runOnIdle { assertEquals(listOf(second.key), dismissed); assertEquals(0, launchedApps) }
    }

    @Test fun homeFolderSwipeAsksBeforeClearingSeveralAppsAndCancelClearsNothing() {
        val browserMessage = message.copy(key = "browser-1", packageName = browser.packageName, title = "Download finished")
        val folder = LauncherFolder(id = "mixed", name = "Mixed", appKeys = listOf(app.key, browser.key), placement = FolderPlacement.Favorites)
        // Previews are hidden so the swipe lands on the folder row itself, not a notification preview.
        show(folders = listOf(folder), otherNotifications = mapOf(browser.packageName to listOf(browserMessage)),
            shortcutsFolders = ShortcutsFoldersSettings(normalNotifications = NotificationDisplay.Hidden,
                swipeLeft = PopupGestureActions(selected = setOf(PopupGestureAction.DismissAllNotifications), confirmDismissAll = true)))
        compose.onNodeWithTag("folder:${folder.id}").performTouchInput { swipeLeft() }
        compose.onNodeWithTag("dismiss_notifications_confirm").assertIsDisplayed()
        compose.onNodeWithText("Cancel").performClick()
        compose.onNodeWithTag("dismiss_notifications_confirm").assertDoesNotExist()
        compose.runOnIdle { assertTrue(dismissed.isEmpty()); assertEquals(0, launchedApps) }

        compose.onNodeWithTag("folder:${folder.id}").performTouchInput { swipeLeft() }
        compose.onNodeWithTag("dismiss_notifications_confirm").assertIsDisplayed().performClick()
        compose.waitUntil(5_000) { dismissed.size == 2 }
        compose.runOnIdle { assertEquals(setOf(message.key, browserMessage.key), dismissed.toSet()); assertEquals(0, launchedApps) }
    }

    @Test fun homeFolderSwipeWithOneAppNotificationClearsWithoutAsking() {
        val folder = LauncherFolder(id = "solo", name = "Solo", appKeys = listOf(app.key), placement = FolderPlacement.Favorites)
        show(folders = listOf(folder), shortcutsFolders = ShortcutsFoldersSettings(normalNotifications = NotificationDisplay.Hidden,
            swipeLeft = PopupGestureActions(selected = setOf(PopupGestureAction.DismissAllNotifications))))
        compose.onNodeWithTag("folder:${folder.id}").performTouchInput { swipeLeft() }
        compose.waitUntil(5_000) { dismissed.size == 1 }
        compose.onNodeWithTag("dismiss_notifications_confirm").assertDoesNotExist()
        compose.runOnIdle { assertEquals(listOf(message.key), dismissed) }
    }

    @Test fun drawerRightSwipeOpensSamePanelAndOnlyLeftDismissesKeepingOtherMessages() {
        notifications = listOf(message, message.copy(key = "message-2", title = "Another message", revision = 2))
        show(drawer = true, shortcutsFolders = ShortcutsFoldersSettings().withGesture(PopupGesture.SwipeRight,
            PopupGestureActions(selected = setOf(PopupGestureAction.OpenPopup)), PopupGestureScope.InsidePopup))
        compose.onNodeWithTag("app:${app.key}").performTouchInput { swipeRight() }
        // The list opens the panel. Its card has no action assigned to a right swipe.
        compose.onNodeWithTag("notification:${message.key}").assertIsDisplayed().performTouchInput { swipeRight() }
        compose.onNodeWithTag("notification:${message.key}").assertIsDisplayed()
        compose.runOnIdle { assertTrue(dismissed.isEmpty()) }
        compose.onNodeWithTag("notification:${message.key}").performTouchInput { swipeLeft() }
        compose.onNodeWithTag("notification:${message.key}").assertDoesNotExist()
        compose.onNodeWithTag("notification:message-2").assertIsDisplayed()
        compose.runOnIdle { assertEquals(listOf(message.key), dismissed); assertEquals(0, launchedApps) }
    }

    @Test fun ongoingNotificationsAndCancelledDragsAreNotDismissedOrOpened() {
        notifications = listOf(message.copy(canDismiss = false))
        show()
        compose.onNodeWithTag("notification_arrow:app:${app.key}").performClick()
        screenshot("notifications-ongoing-before.png")
        compose.onNodeWithTag("notification:${message.key}").assertIsDisplayed()
        compose.onNodeWithTag("notification:${message.key}").performTouchInput { swipeLeft() }
        screenshot("notifications-ongoing-after.png")
        compose.onNodeWithTag("notification:${message.key}").assertIsDisplayed()
        compose.runOnIdle { notifications = listOf(message.copy(revision = 2)) }
        compose.onNodeWithTag("notification:${message.key}").performTouchInput {
            down(center); moveBy(Offset(-50f, 0f), 250); moveBy(Offset.Zero, 250); up()
        }
        compose.onNodeWithTag("notification:${message.key}").assertIsDisplayed()
        compose.runOnIdle { assertTrue(dismissed.isEmpty()); assertTrue(opened.isEmpty()) }
    }

    @Test fun notificationWorksWithoutShortcutHostPermissionAndClickUsesItsIntent() {
        show(shortcutAccess = false)
        compose.onNodeWithTag("notification_arrow:app:${app.key}").performClick()
        compose.onNodeWithTag("notification:${message.key}").assertIsDisplayed().performTouchInput { click() }
        compose.onNodeWithTag("shortcut_popup").assertDoesNotExist()
        compose.runOnIdle { assertEquals(listOf(message.key), opened); assertEquals(0, launchedApps); assertTrue(dismissed.isEmpty()) }
    }

    @Test fun swipeBackgroundFollowsTheFingerAndANewRevisionResetsTheGesture() {
        show()
        compose.onNodeWithTag("notification_arrow:app:${app.key}").performClick()
        val row = compose.onNodeWithTag("notification:${message.key}")
        row.performTouchInput { down(center); moveBy(Offset(-width * 0.4f, 0f), 250) }
        screenshot("notifications-swipe.png")
        compose.runOnIdle { notifications = listOf(message.copy(title = "Updated notification", revision = 2)) }
        row.performTouchInput { up() }
        row.assertIsDisplayed()
        compose.onNodeWithText("Updated notification", substring = true).assertIsDisplayed()
        compose.runOnIdle { assertTrue(dismissed.isEmpty()); assertTrue(opened.isEmpty()) }
    }

    @Test fun longNotificationCanScrollToShortcutsWithoutHorizontalDismissal() {
        notifications = listOf(message.copy(text = "A long message that must remain readable. ".repeat(160)))
        show()
        compose.onNodeWithTag("notification_arrow:app:${app.key}").performClick()
        compose.onNodeWithTag("shortcut_list").performScrollToNode(hasTestTag("shortcut:compose"))
        compose.onNodeWithTag("shortcut:compose").assertIsDisplayed()
        compose.runOnIdle { assertTrue(dismissed.isEmpty()); assertTrue(opened.isEmpty()) }
    }

    @Test fun searchDoesNotInheritNotificationArrowsWithoutAShortcutHost() {
        show()
        compose.onNodeWithTag("notification_arrow:app:${app.key}").assertIsDisplayed()
        compose.onNodeWithTag("launcher_fab").performClick()
        compose.onAllNodesWithTag("notification_arrow:app:${app.key}").assertCountEquals(0)
        compose.onNodeWithTag("app_search_query").performTextReplacement(app.label)
        compose.waitUntil(5_000) { compose.onAllNodesWithTag("app:${app.key}").fetchSemanticsNodes().isNotEmpty() }
        compose.onNodeWithTag("app:${app.key}").assertIsDisplayed().performClick()
        compose.runOnIdle { assertEquals(1, launchedApps); assertTrue(opened.isEmpty()) }
    }

    @Test fun previewsDefaultToTwoLinesAndCanSwitchToASingleLineWithoutLineBreaks() {
        var settings by mutableStateOf(ShortcutsFoldersSettings())
        val first = message.copy(text = "First\nSecond\nThird")
        val second = message.copy(key = "browser", packageName = browser.packageName, title = "Browser update", text = "Another app")
        compose.setContent {
            GraceLauncherTheme(dynamicColor = false) {
                CompositionLocalProvider(LocalPopupGestureSettings provides settings) {
                    LauncherAppRow(app, {}, {}, modifier = Modifier.width(280.dp),
                        notifications = listOf(first, second))
                }
            }
        }
        val body = compose.onNodeWithTag("notification_preview:${first.key}:body", useUnmergedTree = true)
        fun bodyLayout(): TextLayoutResult {
            val layouts = mutableListOf<TextLayoutResult>()
            body.performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
            return layouts.single()
        }
        body.assertTextEquals(first.text)
        assertEquals(2, bodyLayout().lineCount)
        assertEquals("First\n".length, bodyLayout().getLineStart(1))
        assertTrue(bodyLayout().isLineEllipsized(1))
        compose.onNodeWithText(second.title, useUnmergedTree = true).assertDoesNotExist()
        compose.runOnIdle { settings = settings.copy(singleLineNotificationPreviews = true, multipleAppNotificationPreviews = true) }
        body.assertTextEquals("First Second Third")
        assertEquals(1, bodyLayout().lineCount)
        compose.onNodeWithText(second.title, useUnmergedTree = true).assertIsDisplayed()
        compose.onAllNodesWithTag("notification_arrow:app:${app.key}").assertCountEquals(1)
    }

    @Test fun desktopNotificationAlignmentTimeAndArrowUseTheAvailableWidth() {
        var settings by mutableStateOf(ShortcutsFoldersSettings())
        var openedFrom: Rect? = null
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        compose.setContent {
            GraceLauncherTheme(dynamicColor = false) {
                CompositionLocalProvider(LocalPopupGestureSettings provides settings) {
                    LauncherAppRow(app, {}, {}, Modifier.width(300.dp), onSwipeRight = { openedFrom = it },
                        notifications = listOf(message))
                }
            }
        }
        val icon = compose.onNodeWithTag("app:${app.key}:icon", true)
        val title = compose.onNodeWithTag("app:${app.key}:label", true)
        val body = compose.onNodeWithTag("notification_preview:${message.key}:body", true)
        val arrow = compose.onNodeWithTag("notification_arrow:app:${app.key}")
        fun SemanticsNodeInteraction.bounds() = fetchSemanticsNode().boundsInWindow
        val regularBody = body.bounds()
        val regularArrow = arrow.bounds()
        assertTrue(icon.bounds().top > title.bounds().top)
        title.assertTextEquals("${app.label} · ${context.getString(R.string.notification_now)}")

        compose.runOnIdle { settings = settings.copy(centerNotificationIcons = false, showAbsoluteNotificationTime = true) }
        assertEquals(title.bounds().top, icon.bounds().top, 1f)
        val clockText = android.text.format.DateFormat.getTimeFormat(context).format(java.util.Date(message.postedAt))
        val titleText = title.fetchSemanticsNode().config[SemanticsProperties.Text].single().text
        fun String.normalizedSpaces() = replace('\u202f', ' ').replace('\u00a0', ' ')
        assertEquals("${app.label} · $clockText".normalizedSpaces(), titleText.normalizedSpaces())

        compose.runOnIdle { settings = settings.copy(compactNotificationArrow = true) }
        assertTrue(arrow.bounds().height < regularArrow.height)
        assertTrue(arrow.bounds().bottom <= title.bounds().bottom + 1f)
        val compactBody = body.bounds()
        assertTrue(compactBody.width > regularBody.width)
        assertEquals(arrow.bounds().right, compactBody.right, 1f)
        arrow.performClick()
        assertEquals(icon.bounds(), openedFrom)

        compose.runOnIdle { settings = settings.copy(showNotificationPopupButton = false, compactNotificationArrow = false) }
        arrow.assertDoesNotExist()
        assertEquals(compactBody.width, body.bounds().width, 1f)
    }

    @Test fun favoriteNotificationTimeShrinksOnlyWhenScreenTimeIsVisible() {
        var usage by mutableStateOf(UsageSnapshot(hasAccess = true, updatedAt = message.postedAt))
        compose.setContent {
            GraceLauncherTheme(dynamicColor = false) {
                LauncherScreen(LauncherUiState(apps = listOf(app), favoriteKeys = setOf(app.key), usage = usage,
                    isLoadingApps = false, notifications = mapOf(app.packageName to listOf(message)),
                    settings = LauncherSettings(digitalWellbeing = DigitalWellbeingSettings(enabled = true))),
                    onDateClick = {}, onClockClick = {}, onToggleFavorite = {}, onLaunchApp = {})
            }
        }
        val title = compose.onNode(hasTestTag("app:${app.key}:label") and hasAnyAncestor(hasTestTag("home_content")),
            useUnmergedTree = true)
        fun measuredTitle() = mutableListOf<TextLayoutResult>().also { results ->
            title.performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(results) }
        }.single().layoutInput

        // Usage access and the preference are already on, but the day's zero duration is hidden.
        val regular = measuredTitle()
        val regularTime = regular.text.spanStyles.single().item
        assertEquals(16.sp, regular.style.fontSize)
        assertEquals(16.sp, regularTime.fontSize)
        compose.runOnIdle { usage = usage.copy(day = mapOf(app.packageName to 15 * 60_000L)) }
        val withUsage = measuredTitle()
        val time = withUsage.text.spanStyles.single { it.end == withUsage.text.length }.item
        val duration = withUsage.text.spanStyles.single { it.end < withUsage.text.length }.item
        assertEquals(16.sp, withUsage.style.fontSize)
        assertEquals(13.sp, time.fontSize)
        assertEquals(regularTime.color, time.color)
        assertEquals(time.color.copy(alpha = time.color.alpha * 0.65f), duration.color)
    }

    @Test fun notificationTextSharesListFontsAndResolvesEachSurfacesColorsIndependently() {
        val folder = LauncherFolder("mail", "Mail", listOf(app.key), FolderPlacement.Favorites)
        val red = IconColor(0xFFAA3322.toInt())
        val green = IconColor(0xFF40985D.toInt())
        val blue = IconColor(0xFF4466AA.toInt())
        val appearance = ListAppearance(
            notificationTitle = NotificationTextAppearance(ListTextAppearance("system", 19, red),
                ListTextAppearance(size = 26, color = green), blue, listOpacity = 60, popupAppOpacity = 45, popupOpacity = 80),
            notificationBody = NotificationTextAppearance(ListTextAppearance(size = 15, color = green),
                ListTextAppearance("system", 20, blue), red, listOpacity = 70, popupAppOpacity = 30, popupOpacity = 55),
        )
        assertEquals(appearance, ListAppearance.decode(appearance.encode()))
        show(folders = listOf(folder), listAppearance = appearance)
        fun layout(tag: String, parent: String): TextLayoutResult {
            val layouts = mutableListOf<TextLayoutResult>()
            compose.onNode(hasTestTag(tag) and hasAnyAncestor(hasTestTag(parent)), true)
                .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
            return layouts.single()
        }
        val prefix = "notification_preview:${message.key}"
        val desktop = layout("$prefix:title", folder.key).layoutInput.style
        assertEquals(19.sp, desktop.fontSize)
        assertEquals(FontFamily.Default, desktop.fontFamily)
        assertEquals(Color(red.argb).copy(alpha = .60f), desktop.color)
        assertEquals(Color(green.argb).copy(alpha = .70f), layout("$prefix:body", folder.key).layoutInput.style.color)
        compose.onNodeWithTag(folder.key).performClick()
        val member = "folder_app:${app.key}"
        val memberTitle = layout("$prefix:title", member).layoutInput.style
        assertEquals(desktop.fontFamily, memberTitle.fontFamily)
        assertEquals(desktop.fontSize, memberTitle.fontSize)
        assertEquals(Color(blue.argb).copy(alpha = .45f), memberTitle.color)
        val memberBody = layout("$prefix:body", member).layoutInput.style
        assertEquals(15.sp, memberBody.fontSize)
        assertEquals(Color(red.argb).copy(alpha = .30f), memberBody.color)

        compose.onNodeWithTag("popup_notification_arrow:${app.key}").performClick()
        val header = layout("notification_header:${message.key}", "shortcut_list").layoutInput
        val title = header.text.spanStyles.single()
        assertEquals(message.title, header.text.substring(title.start, title.end))
        assertEquals(26.sp, title.item.fontSize)
        assertEquals(Color(green.argb).copy(alpha = .80f), title.item.color)
        assertEquals(16.sp, header.style.fontSize)
        assertTrue(title.end < header.text.length)
        fun assertDetailBody() {
            val body = layout("notification_body:${message.key}", "shortcut_list").layoutInput.style
            assertEquals(20.sp, body.fontSize)
            assertEquals(FontFamily.Default, body.fontFamily)
            assertEquals(Color(blue.argb).copy(alpha = .55f), body.color)
        }
        assertDetailBody()
        compose.runOnIdle { popupSettings = popupSettings.copy(widerNotificationDetails = true) }
        assertDetailBody()
    }

    @Test fun compactFolderArrowUsesFirstVisibleNotificationLineWithNamesHiddenInRtl() {
        val folder = LauncherFolder("mail", "Mail", listOf(app.key), FolderPlacement.Favorites)
        var notice by mutableStateOf(message)
        var opens = 0
        compose.setContent {
            GraceLauncherTheme(dynamicColor = false) {
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Rtl,
                    LocalPopupGestureSettings provides ShortcutsFoldersSettings(compactNotificationArrow = true)) {
                    FolderRow(folder, { opens++ }, null, Modifier.width(300.dp), showLabel = false, notifications = listOf(notice))
                }
            }
        }
        val arrow = compose.onNodeWithTag("notification_arrow:${folder.key}")
        val title = compose.onNodeWithText(message.title, useUnmergedTree = true).fetchSemanticsNode().boundsInRoot
        val headerButton = arrow.fetchSemanticsNode().boundsInRoot
        assertTrue(headerButton.right <= title.left)
        assertEquals(title.top, headerButton.top, 1f)

        compose.runOnIdle { notice = message.copy(title = "", originalTitle = "") }
        val body = compose.onNodeWithTag("notification_preview:${message.key}:body", true).fetchSemanticsNode().boundsInRoot
        val bodyButton = arrow.fetchSemanticsNode().boundsInRoot
        assertTrue(bodyButton.right <= body.left)
        assertEquals(body.top, bodyButton.top, 1f)
        arrow.performClick()
        compose.runOnIdle { assertEquals(1, opens) }
    }

    @Test fun folderMemberUsesNotificationAppearanceAndKeepsItsSwipeWhenTheArrowIsHidden() {
        val folder = LauncherFolder("mail", "Mail", listOf(app.key), FolderPlacement.Favorites)
        val notice = message.copy(text = "First line\n" + "A long second line. ".repeat(8).trim())
        notifications = listOf(notice)
        show(folders = listOf(folder))
        val folderRow = compose.onNodeWithTag(folder.key)
        folderRow.performClick()

        val memberTag = "folder_app:${app.key}"
        val member = compose.onNodeWithTag(memberTag)
        val icon = compose.onNodeWithTag("$memberTag:icon", useUnmergedTree = true)
        val title = compose.onNodeWithTag("$memberTag:label", useUnmergedTree = true)
        val body = compose.onNode(hasTestTag("notification_preview:${notice.key}:body") and
            hasAnyAncestor(hasTestTag(memberTag)), useUnmergedTree = true)
        val arrow = compose.onNodeWithTag("popup_notification_arrow:${app.key}")
        fun SemanticsNodeInteraction.bounds() = fetchSemanticsNode().boundsInRoot
        val regularArrow = arrow.bounds()
        val regularBodyWidth = body.bounds().width
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        title.assertTextEquals("${app.label} · ${context.getString(R.string.notification_now)}")
        body.assertTextEquals(notice.text)
        assertTrue(icon.bounds().top > title.bounds().top)

        compose.runOnIdle { popupSettings = popupSettings.copy(
            centerNotificationIcons = false, showAbsoluteNotificationTime = true, compactNotificationArrow = true) }
        assertEquals(title.bounds().top, icon.bounds().top, 1f)
        fun SemanticsNodeInteraction.timeText() = fetchSemanticsNode().config[SemanticsProperties.Text]
            .single().text.substringAfterLast(" · ").replace('\u202f', ' ').replace('\u00a0', ' ')
        val clockText = android.text.format.DateFormat.getTimeFormat(context).format(java.util.Date(notice.postedAt))
            .replace('\u202f', ' ').replace('\u00a0', ' ')
        assertEquals(clockText, title.timeText())
        assertTrue(arrow.bounds().height < regularArrow.height)
        assertTrue(arrow.bounds().bottom <= title.bounds().bottom + 1f)
        val fullBodyWidth = body.bounds().width
        assertTrue(fullBodyWidth > regularBodyWidth)
        assertEquals(body.bounds().right, arrow.bounds().right, 1f)
        arrow.performClick()
        val detail = compose.onNodeWithTag("notification_header:${notice.key}", useUnmergedTree = true)
        assertEquals(clockText, detail.timeText())
        compose.onNodeWithTag("shortcut_popup").performSemanticsAction(SemanticsActions.Dismiss)

        compose.runOnIdle { popupSettings = popupSettings.copy(
            showNotificationPopupButton = false, compactNotificationArrow = false, singleLineNotificationPreviews = true) }
        folderRow.performClick()
        member.assertIsDisplayed()
        arrow.assertDoesNotExist()
        body.assertTextEquals(notice.text.replace('\n', ' '))
        assertEquals(fullBodyWidth, body.bounds().width, 1f)
        member.performTouchInput { swipeRight() }
        detail.assertIsDisplayed()
    }

    private fun screenshot(name: String) {
        val context = InstrumentationRegistry.getInstrumentation().targetContext
        val directory = requireNotNull(context.getExternalFilesDir("ui-verification")).also { it.mkdirs() }
        File(directory, name).outputStream().use {
            compose.onRoot().captureToImage().asAndroidBitmap().compress(Bitmap.CompressFormat.PNG, 100, it)
        }
    }
}
