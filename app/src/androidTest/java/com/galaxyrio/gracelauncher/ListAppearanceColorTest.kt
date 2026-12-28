package com.galaxyrio.gracelauncher

import android.content.ComponentName
import androidx.compose.runtime.*
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.sp
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.galaxyrio.gracelauncher.data.IconColor
import com.galaxyrio.gracelauncher.data.FontColorEntry
import com.galaxyrio.gracelauncher.data.FontColors
import com.galaxyrio.gracelauncher.data.LauncherApp
import com.galaxyrio.gracelauncher.data.LauncherShortcut
import com.galaxyrio.gracelauncher.data.ListAppearance
import com.galaxyrio.gracelauncher.data.LauncherSettings
import com.galaxyrio.gracelauncher.data.MaterialColorRole
import com.galaxyrio.gracelauncher.ui.LauncherActions
import com.galaxyrio.gracelauncher.ui.LauncherUiState
import com.galaxyrio.gracelauncher.ui.components.LauncherAppRow
import com.galaxyrio.gracelauncher.ui.components.LocalListAppearance
import com.galaxyrio.gracelauncher.ui.overlays.PopupAppRow
import com.galaxyrio.gracelauncher.ui.settings.LauncherSettingsScreen
import com.galaxyrio.gracelauncher.ui.settings.WallpaperEffectItem
import com.galaxyrio.gracelauncher.ui.theme.GraceLauncherTheme
import com.galaxyrio.gracelauncher.ui.theme.LocalWallpaperFontColor
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ListAppearanceColorTest {
    @get:Rule val compose = createComposeRule()
    private var state by mutableStateOf(LauncherUiState())

    @Test fun changingListColorsOnlyTintsWallpaperRowsAndPopupLabelsFollowTheSurfaceTheme() {
        val app = LauncherApp(ComponentName("fixture.colors", "Activity"), "App", null)
        val shortcut = LauncherShortcut("compose", app.packageName, "Compose", null).asApp(app)
        val fixed = IconColor(0xFFFF3355.toInt())
        val savedId = "test-primary"
        val palette = FontColors().let { colors -> colors.copy(entries = colors.entries.map {
            if (it.id == FontColors.DefaultId) it.copy(color = fixed) else it
        } + FontColorEntry(savedId, "Primary", IconColor(0, materialRole = MaterialColorRole.Primary))) }
        var choice by mutableStateOf<IconColor?>(null)
        var dark by mutableStateOf(false)
        var onSurface = Color.Unspecified
        var primary = Color.Unspecified
        var wallpaper = Color.Unspecified
        compose.setContent {
            GraceLauncherTheme(darkTheme = dark, dynamicColor = false, fontColors = palette) {
                onSurface = MaterialTheme.colorScheme.onSurface
                primary = MaterialTheme.colorScheme.primary
                wallpaper = LocalWallpaperFontColor.current
                CompositionLocalProvider(LocalListAppearance provides ListAppearance(fontSize = 22, fontColor = choice)) {
                    Column {
                        LauncherAppRow(app, {}, {})
                        Surface(color = MaterialTheme.colorScheme.surface) {
                            Column {
                                PopupAppRow(shortcut, folder = false, showNames = true, notification = null,
                                    enabled = false, resolve = { null }, perform = { _, _ -> },
                                    onOpenPopup = null, onLaunch = {}, onDetails = {})
                                PopupAppRow(app, folder = true, showNames = true, notification = null,
                                    enabled = false, resolve = { null }, perform = { _, _ -> },
                                    onOpenPopup = null, onLaunch = {}, onDetails = {})
                            }
                        }
                    }
                }
            }
        }
        for (darkMode in listOf(false, true)) {
            compose.runOnIdle { dark = darkMode }
            for (color in listOf(null, fixed, IconColor(0, fontColorId = savedId))) {
                compose.runOnIdle { choice = color }
                val desktop = nodeText("app:${app.key}:label").layoutInput.style
                assertEquals(when (color) { null -> wallpaper; fixed -> Color(fixed.argb); else -> primary }, desktop.color)
                for (tag in listOf("shortcut:compose:label", "folder_app:${app.key}:label")) {
                    val popup = nodeText(tag).layoutInput.style
                    assertEquals(onSurface, popup.color)
                    assertEquals(desktop.fontSize, popup.fontSize)
                    assertEquals(desktop.fontFamily, popup.fontFamily)
                }
            }
        }
    }

    @Test fun listSymbolAndNameEditsLeaveNotificationTextIndependent() {
        val old = ListAppearance.decode("""{"fontId":"system","fontSize":20,"fontColor":{"argb":-1}}""")
        assertEquals(old.appNameText, old.notificationText)
        assertEquals(old.appNameText.copy(size = 18), old.symbolText)
        state = state.copy(settings = state.settings.copy(listAppearance = old))
        showSettings("Root")
        scrollTo("settings_category_applistsettings", "settings_list").performClick()
        scrollTo("settings_list_appearance", "settings_list").performClick()

        fun listControl(tag: String) = scrollTo(tag, "list_appearance_controls")
        val category = compose.onNode(SemanticsMatcher.keyIsDefined(SemanticsProperties.ContentDescription) and
            hasAnyAncestor(hasTestTag("list_preview_category")), useUnmergedTree = true)
        val originalIconSize = category.fetchSemanticsNode().boundsInRoot.width
        listControl("list_symbol_font_size_slider").performSemanticsAction(SemanticsActions.SetProgress) { it(28f) }
        assertTrue(category.fetchSemanticsNode().boundsInRoot.width > originalIconSize)
        listControl("list_symbol_font").performClick()
        val josefin = InstrumentationRegistry.getInstrumentation().targetContext.getString(R.string.font_josefin)
        compose.onNode(hasText(josefin) and hasAnyAncestor(hasTestTag("list_symbol_font_picker"))).performClick()
        listControl("list_symbol_font_color").performClick()
        compose.onNodeWithTag("icon_designer_color_source:Fixed", true).performClick()
        compose.onNodeWithTag("icon_designer_hex").performTextReplacement("FF0055")
        compose.onNodeWithTag("settings_back").performClick()
        val symbolColor = Color(0xFFFF0055)
        val letter = nodeText("list_preview_section").layoutInput.style
        assertEquals(28.sp, letter.fontSize)
        assertEquals(symbolColor, letter.color)
        val pixels = category.performScrollTo().captureToImage().toPixelMap()
        assertTrue((0 until pixels.height).any { y -> (0 until pixels.width).any { x -> pixels[x, y].toArgb() == symbolColor.toArgb() } })
        listControl("list_font_size_slider").performSemanticsAction(SemanticsActions.SetProgress) { it(30f) }
        val saved = compose.runOnIdle { state.settings.listAppearance }
        assertEquals(30, saved.fontSize)
        assertEquals("josefin_sans", saved.symbolText.fontId)
        assertEquals(old.notificationText, saved.notificationText)
        assertEquals(saved, ListAppearance.decode(saved.encode()))

        compose.onNodeWithTag("settings_back").performClick()
        compose.onNodeWithTag("settings_back").performClick()
        scrollTo("settings_category_shortcutsfolders", "settings_list").performClick()
        scrollTo("settings_notification_appearance", "settings_list").performClick()
        val title = nodeText("app:list.preview.notifications/Sample:label").layoutInput
        assertEquals(30.sp, title.style.fontSize)
        assertEquals(20.sp, title.text.spanStyles.single().item.fontSize)
        val body = nodeText("notification_preview:list-preview:notification-first:body").layoutInput.style
        assertEquals(18.sp, body.fontSize)
        assertEquals(Color.White.copy(alpha = 0.88f), body.color)
        assertNotEquals(letter.fontFamily, body.fontFamily)
    }

    @Test fun notificationFontAndColorControlsStyleOnlyTheSelectedText() {
        showSettings("NotificationAppearance")
        val font = compose.onNodeWithTag("notification_tab:Font")
        font.performClick()
        scrollTo("notification_app_name", "notification_font_controls").performClick()
        compose.onNodeWithTag("list_appearance_controls").assertExists()
        compose.onNodeWithTag("settings_back").performClick()
        font.assertIsSelected()

        fun setSlider(controls: String, tag: String, value: Float) {
            scrollTo(tag, controls).performSemanticsAction(SemanticsActions.SetProgress) { it(value) }
        }
        scrollTo("notification_font:ListTitle", "notification_font_controls").performClick()
        val josefin = InstrumentationRegistry.getInstrumentation().targetContext.getString(R.string.font_josefin)
        compose.onNode(hasText(josefin) and hasAnyAncestor(hasTestTag("notification_font_picker"))).performClick()
        setSlider("notification_font_controls", "notification_size:ListTitle_slider", 23f)
        setSlider("notification_font_controls", "notification_size:ListBody_slider", 18f)
        val sample = "notification_preview:list-preview:notification-first"
        assertEquals(23.sp, nodeText("$sample:title").layoutInput.style.fontSize)
        assertEquals(18.sp, nodeText("$sample:body").layoutInput.style.fontSize)

        compose.onNodeWithTag("notification_tab:Color").performClick()
        // Fork: on shorter screens a minimal scroll leaves this row under the floating tab bar; bring it to the top.
        compose.onNodeWithTag("notification_color_controls").performScrollToKey("color:ListBody")
        compose.onNodeWithTag("notification_color:ListBody").performClick()
        compose.onNodeWithTag("icon_designer_color_source:Fixed", true).performClick()
        compose.onNodeWithTag("icon_designer_hex").performTextReplacement("F15C42")
        compose.onNodeWithTag("settings_back").performClick()
        setSlider("notification_color_controls", "notification_opacity:ListBody_slider", 36f)
        val bodyColor = Color(0xFFF15C42).copy(alpha = .36f)
        assertEquals(bodyColor, nodeText("$sample:body").layoutInput.style.color)
        assertNotEquals(bodyColor, nodeText("$sample:title").layoutInput.style.color)
        val appName = nodeText("app:list.preview.notifications/Sample:label").layoutInput
        assertEquals(16.sp, appName.style.fontSize)
        assertEquals(16.sp, appName.text.spanStyles.single().item.fontSize)
        compose.runOnIdle {
            val saved = state.settings.listAppearance
            assertEquals(saved, ListAppearance.decode(saved.encode()))
            assertEquals("josefin_sans", saved.notificationTitle.list.fontId)
            assertEquals(ListAppearance().notificationBody.popup, saved.notificationBody.popup)
            assertNull(saved.notificationBody.popupAppColor)
        }
        scrollTo("notification_opacity:ListBody_slider_reset", "notification_color_controls").performClick()
        assertEquals(Color(0xFFF15C42).copy(alpha = .88f), nodeText("$sample:body").layoutInput.style.color)
    }

    @Test fun overlayColorRoundTripsIndependentlyAndOldSettingsKeepAutomaticTint() {
        assertNull(ListAppearance.decode(null).wallpaperDimColor)
        assertNull(ListAppearance.decode("""{"fontSize":20,"fontColor":{"argb":-1}}""").wallpaperDimColor)
        listOf(null, IconColor(0xFF274B62.toInt()), IconColor.Theme).forEach { color ->
            val original = ListAppearance(fontColor = IconColor(-1), fontSize = 20, wallpaperDimColor = color)
            assertEquals(original, ListAppearance.decode(original.encode()))
        }
        assertFalse(ListAppearance.decode(null).wallpaperEffectsOnHome)
        assertTrue(ListAppearance.decode(ListAppearance(wallpaperEffectsOnHome = true).encode()).wallpaperEffectsOnHome)
        val legacy = ListAppearance.decode("""{"fontColor":{"argb":-1,"dynamic":true},"wallpaperDimColor":{"argb":-1,"dynamic":true}}""")
        assertEquals(IconColor.Theme, legacy.fontColor)
        assertEquals(IconColor.Theme, legacy.wallpaperDimColor)
    }

    @Test fun dimSwitchRevealsSliderAndColorWhilePreservingTheChoiceWhenDisabled() {
        showSettings()
        scrollTo("settings_dim_wallpaper")
        compose.onNodeWithTag("settings_dim_wallpaper_amount").assertDoesNotExist()
        compose.onNodeWithTag("settings_dim_wallpaper_color").assertDoesNotExist()
        compose.onNodeWithTag("settings_dim_wallpaper").performClick()
        scrollTo("settings_dim_wallpaper_color")
        compose.onNodeWithTag("settings_dim_wallpaper_amount").assertExists()
        compose.onNodeWithTag("settings_dim_wallpaper_color").performClick()
        compose.onNodeWithTag("wallpaper_settings").assertIsDisplayed()
        compose.onNodeWithTag("icon_designer_color_source:FromApp", useUnmergedTree = true).assertDoesNotExist()
        compose.onNodeWithTag("icon_designer_color_source:Theme", useUnmergedTree = true).performClick()
        compose.onNodeWithTag("icon_designer_color_plane").assertDoesNotExist()
        compose.onNodeWithTag("icon_designer_hex").assertDoesNotExist()
        compose.onNodeWithTag("icon_designer_brightness_shift").performScrollTo()
            .performSemanticsAction(androidx.compose.ui.semantics.SemanticsActions.SetProgress) { it(-15f) }
        compose.onNodeWithTag("icon_designer_color_source:Fixed", useUnmergedTree = true).performScrollTo()
        compose.onNodeWithTag("icon_designer_color_source:Fixed", useUnmergedTree = true).performClick()
        compose.onNodeWithTag("icon_designer_hex").performTextReplacement("274B62")
        compose.onNodeWithTag("icon_designer_color_close").performClick()
        // The source row is still in view after the hero returns to the list.
        compose.onNodeWithTag("settings_dim_wallpaper_color").assertIsDisplayed()
        compose.runOnIdle {
            assertEquals(IconColor(0xFF274B62.toInt()), state.settings.listAppearance.wallpaperDimColor)
            assertNull(state.settings.listAppearance.fontColor)
        }
        scrollTo("settings_dim_wallpaper")
        compose.onNodeWithTag("settings_dim_wallpaper").performClick()
        compose.onNodeWithTag("settings_dim_wallpaper_color").assertDoesNotExist()
        compose.runOnIdle { assertEquals(IconColor(0xFF274B62.toInt()), state.settings.listAppearance.wallpaperDimColor) }
    }

    @Test fun bothColorPickersSaveOnBackAndResetIndependently() {
        state = state.copy(settings = state.settings.copy(dimWallpaper = true,
            listAppearance = ListAppearance(wallpaperDimColor = IconColor(0xFF274B62.toInt()))))
        showSettings("Root")
        scrollTo("settings_category_applistsettings", "settings_list").performClick()
        scrollTo("settings_list_appearance", "settings_list").performClick()
        scrollTo("list_font_color", "list_appearance_controls")
        compose.onNodeWithTag("list_font_color").performClick()
        compose.onNodeWithTag("list_appearance_preview").assertIsDisplayed()
        compose.onNodeWithTag("icon_designer_color_source:FromApp", useUnmergedTree = true).assertDoesNotExist()
        compose.onNodeWithTag("icon_designer_color_source:Fixed", useUnmergedTree = true).performClick()
        compose.onNodeWithTag("icon_designer_hex").performTextReplacement("FFCC00")
        compose.onNodeWithTag("settings_back").performClick()
        compose.onNodeWithTag("list_font_color").assertIsDisplayed()
        compose.runOnIdle { assertEquals(IconColor(0xFFFFCC00.toInt()), state.settings.listAppearance.fontColor) }
        compose.onNodeWithTag("settings_back").performClick()
        compose.onNodeWithTag("settings_back").performClick()
        scrollTo("settings_category_themes", "settings_list").performClick()
        scrollTo("settings_wallpaper", "settings_list").performClick()
        scrollTo("settings_dim_wallpaper_color")
        compose.onNodeWithTag("settings_dim_wallpaper_color").performClick()
        compose.onNodeWithTag("icon_designer_color_reset").performScrollTo().performClick()
        compose.onNodeWithTag("settings_dim_wallpaper_color").assertIsDisplayed()
        compose.runOnIdle {
            assertNull(state.settings.listAppearance.wallpaperDimColor)
            assertEquals(IconColor(0xFFFFCC00.toInt()), state.settings.listAppearance.fontColor)
        }
    }

    @Test fun wallpaperEffectResetsRestoreOnlyTheirStrengthAndDisableAtDefault() {
        val defaults = LauncherSettings()
        val customColor = IconColor(0xFF274B62.toInt())
        state = state.copy(settings = state.settings.copy(dimWallpaper = true, wallpaperDimAmount = 73,
            blurWallpaper = true, wallpaperBlurRadius = 37, listAppearance = ListAppearance(wallpaperDimColor = customColor)))
        // Exercise blur controls independently of the test device's system blur support.
        compose.setContent {
            GraceLauncherTheme(dynamicColor = false) {
                Column {
                    WallpaperEffectItem("Dim", "", state.settings.dimWallpaper, state.settings.wallpaperDimAmount, 0..100,
                        "Opacity", 0, "dim", defaults.wallpaperDimAmount, onToggle = {},
                        onAmount = { state = state.copy(settings = state.settings.copy(wallpaperDimAmount = it)) })
                    WallpaperEffectItem("Blur", "", state.settings.blurWallpaper, state.settings.wallpaperBlurRadius, 0..48,
                        "Blur", 1, "blur", defaults.wallpaperBlurRadius, suffix = "dp", onToggle = {},
                        onAmount = { state = state.copy(settings = state.settings.copy(wallpaperBlurRadius = it)) })
                }
            }
        }
        compose.onNodeWithTag("dim_amount_reset").assertIsEnabled().performClick().assertIsNotEnabled()
        compose.onNodeWithTag("blur_amount_reset").assertIsEnabled().performClick().assertIsNotEnabled()
        compose.runOnIdle {
            assertEquals(defaults.wallpaperDimAmount, state.settings.wallpaperDimAmount)
            assertEquals(defaults.wallpaperBlurRadius, state.settings.wallpaperBlurRadius)
            assertEquals(customColor, state.settings.listAppearance.wallpaperDimColor)
            assertTrue(state.settings.dimWallpaper)
            assertTrue(state.settings.blurWallpaper)
        }
    }

    private fun nodeText(tag: String): TextLayoutResult {
        val layouts = mutableListOf<TextLayoutResult>()
        compose.onNodeWithTag(tag, useUnmergedTree = true).performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(layouts) }
        return layouts.single()
    }

    private fun scrollTo(tag: String, controls: String = "wallpaper_controls"): SemanticsNodeInteraction {
        compose.onNodeWithTag(controls).performScrollToNode(hasTestTag(tag))
        return compose.onNodeWithTag(tag)
    }

    private fun showSettings(initialPage: String = "Wallpaper") {
        compose.setContent {
            GraceLauncherTheme(dynamicColor = false) {
                LauncherSettingsScreen(state, LauncherActions(updateSettings = { state = state.copy(settings = it(state.settings)) }),
                    onBack = {}, initialPage = initialPage)
            }
        }
    }
}
