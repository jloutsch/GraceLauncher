package com.galaxyrio.gracelauncher

import android.content.ComponentName
import androidx.compose.runtime.*
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createComposeRule
import com.galaxyrio.gracelauncher.data.*
import com.galaxyrio.gracelauncher.ui.LauncherActions
import com.galaxyrio.gracelauncher.ui.LauncherUiState
import com.galaxyrio.gracelauncher.ui.overlays.LauncherOverlay
import com.galaxyrio.gracelauncher.ui.overlays.LauncherOverlays
import com.galaxyrio.gracelauncher.ui.settings.LauncherSettingsScreen
import com.galaxyrio.gracelauncher.ui.theme.GraceLauncherTheme
import com.materialkolor.PaletteStyle
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test

class AppManagementSettingsTest {
    @get:Rule val compose = createComposeRule()
    private val apps = listOf("Alpha", "Beta").map { LauncherApp(ComponentName("test.${it.lowercase()}", "Activity"), it, null) }

    private fun setting(tag: String): SemanticsNodeInteraction {
        compose.onNodeWithTag("settings_list").performScrollToNode(hasTestTag(tag))
        return compose.onNodeWithTag(tag)
    }

    @Test fun homeNameTogglePreservesAppListVisibilityAndLinksToPreview() {
        var state by mutableStateOf(LauncherUiState(isLoadingApps = false))
        compose.setContent {
            GraceLauncherTheme(dynamicColor = false) {
                LauncherSettingsScreen(state, LauncherActions(updateSettings = { state = state.copy(settings = it(state.settings)) }),
                    onBack = {}, initialPage = "HomeScreen")
            }
        }
        setting("home_show_names").assertIsOn().performClick()
        setting("home_names_in_folders").assertIsOff().performClick()
        compose.runOnIdle {
            assertEquals(AppNameVisibility.AppList, state.settings.listAppearance.names)
            assertTrue(state.settings.listAppearance.applyNameVisibilityToFolders)
        }
        setting("related_listappearance").performClick()
        compose.onNodeWithTag("list_appearance_controls").performScrollToNode(hasTestTag("list_names_home"))
        compose.onNodeWithTag("list_names_home").assertIsOff()
        compose.onNodeWithTag("list_names_app_list").assertIsOn().performClick()
        compose.onNodeWithTag("settings_back").performClick()
        setting("home_show_names").assertIsOff().performClick()
        compose.runOnIdle { assertEquals(AppNameVisibility.Favorites, state.settings.listAppearance.names) }
    }

    @Test fun hiddenSelectionsSurviveVisitingRelatedSettingsWithoutSaving() {
        var saved: Set<String>? = null
        val state = LauncherUiState(apps = apps, isLoadingApps = false)
        compose.setContent {
            GraceLauncherTheme(dynamicColor = false) {
                LauncherSettingsScreen(state, LauncherActions(setHiddenApps = { saved = it }),
                    onBack = {}, initialPage = "HiddenApps")
            }
        }
        val appTag = "hidden_app:${apps.first().key}"
        setting(appTag).performClick()
        setting("hidden_apps_search_settings").performClick()
        compose.onNodeWithTag("settings_search").assertExists()
        compose.onNodeWithTag("settings_back").performClick()
        setting("hidden_apps_groups_settings").performClick()
        compose.onNodeWithTag("settings_groups").assertExists()
        compose.onNodeWithTag("settings_back").performClick()
        setting(appTag).assertIsOn()
        compose.runOnIdle { assertNull(saved) }
        compose.onNodeWithTag("hidden_apps_save").performClick()
        compose.runOnIdle { assertEquals(setOf(apps.first().key), saved) }
    }

    @Test fun hiddenListLocksFolderSourcesAndSaveDoesNotConvertThemIntoManualHides() {
        val folder = LauncherFolder("one", "One", apps.map { it.key }, FolderPlacement.None, autoHideApps = true)
        var state by mutableStateOf(LauncherUiState(apps = apps, isLoadingApps = false,
            hiddenAppKeys = setOf(apps[0].key), folders = listOf(folder)))
        compose.setContent {
            GraceLauncherTheme(dynamicColor = false) {
                LauncherSettingsScreen(state, LauncherActions(setHiddenApps = { state = state.copy(hiddenAppKeys = it) }),
                    onBack = {}, initialPage = "HiddenApps")
            }
        }
        apps.forEach { setting("hidden_app:${it.key}").assertIsOn().assertIsNotEnabled() }
        compose.onNodeWithTag("hidden_apps_save").performClick()
        compose.runOnIdle {
            assertEquals(setOf(apps[0].key), state.hiddenAppKeys)
            state = state.copy(folders = emptyList())
            assertEquals(setOf(apps[0].key), state.effectiveHiddenAppKeys)
        }
        compose.onNodeWithTag("hidden_app:${apps[0].key}").assertIsOn().assertIsEnabled()
        compose.onNodeWithTag("hidden_app:${apps[1].key}").assertIsOff().assertIsEnabled()
    }

    @Test fun paletteStyleIsThirdAndSavesTheChosenStyle() {
        var state by mutableStateOf(LauncherUiState(isLoadingApps = false))
        compose.setContent {
            GraceLauncherTheme(dynamicColor = false) {
                LauncherSettingsScreen(state, LauncherActions(updateSettings = { state = state.copy(settings = it(state.settings)) }),
                    onBack = {})
            }
        }
        setting("settings_category_themes").performClick()
        compose.onNodeWithTag("settings_palette_style").performScrollTo()
        val dynamic = compose.onNodeWithTag("settings_dynamic_colors").fetchSemanticsNode().boundsInRoot
        val style = compose.onNodeWithTag("settings_palette_style").fetchSemanticsNode().boundsInRoot
        val dark = compose.onNodeWithTag("settings_theme_mode").fetchSemanticsNode().boundsInRoot
        assertTrue(dynamic.bottom <= style.top && style.bottom <= dark.top)
        compose.onNodeWithTag("settings_palette_style").performClick()
        compose.onNodeWithTag("palette_style:Expressive").performScrollTo().performClick()
        compose.runOnIdle { assertEquals(PaletteStyle.Expressive, state.settings.paletteStyle) }
    }

    @Test fun appListDetailsPassTheCurrentAppToFavorites() {
        var requested: LauncherOverlay? = null
        compose.setContent {
            GraceLauncherTheme(dynamicColor = false) {
                LauncherOverlays(LauncherOverlay.AppDetails(apps[0], fromAppList = true),
                    LauncherUiState(apps = apps, isLoadingApps = false), LauncherActions(),
                    onChange = { requested = it }, onLaunchApp = {}, onToggleFavorite = {}, onRequestCalendar = {})
            }
        }
        compose.onNodeWithTag("edit_favorites").performClick()
        compose.runOnIdle { assertEquals(LauncherOverlay.Homepage(apps[0].key), requested) }
    }

    @Test fun advancedHideActionPrecedesThePackageRowAndHidesTheCurrentApp() {
        var hidden: LauncherApp? = null
        compose.setContent {
            GraceLauncherTheme(dynamicColor = false) {
                LauncherOverlays(LauncherOverlay.AppDetails(apps[0]), LauncherUiState(apps = apps, isLoadingApps = false),
                    LauncherActions(hideApp = { hidden = it }), onChange = {}, onLaunchApp = {},
                    onToggleFavorite = {}, onRequestCalendar = {})
            }
        }
        compose.onNodeWithTag("advanced").performScrollTo().performClick()
        compose.onNodeWithTag("app_details_hide").performScrollTo()
        assertTrue(compose.onNodeWithTag("app_details_hide").fetchSemanticsNode().boundsInRoot.bottom <=
            compose.onNodeWithTag("app_details_package").fetchSemanticsNode().boundsInRoot.top)
        compose.onNodeWithTag("app_details_hide").performClick()
        compose.runOnIdle { assertEquals(apps[0], hidden) }
    }

    @Test fun shortcutRemovalIsOfferedForSavedOrPinnedItemsAndNeverUninstallsTheirOwner() {
        val published = LauncherShortcut("site", apps[0].packageName, "Website", null)
        var item by mutableStateOf(published.asApp(apps[0]))
        var state by mutableStateOf(LauncherUiState(apps = apps, isLoadingApps = false))
        var removed: String? = null
        compose.setContent {
            GraceLauncherTheme(dynamicColor = false) {
                LauncherOverlays(LauncherOverlay.AppDetails(item), state, LauncherActions(
                    removeShortcut = { removed = it.key; true }, uninstall = { fail("Tried to uninstall the browser") },
                ), onChange = {}, onLaunchApp = {}, onToggleFavorite = {}, onRequestCalendar = {})
            }
        }
        compose.onNodeWithTag("remove_shortcut").assertDoesNotExist()
        compose.runOnIdle { item = published.copy(isPinned = true).asApp(apps[0]) }
        compose.onNodeWithTag("remove_shortcut").assertExists()
        compose.runOnIdle {
            item = published.asApp(apps[0])
            state = state.copy(savedShortcutKeys = setOf(item.key))
        }
        compose.onNodeWithTag("remove_shortcut").performScrollTo().performClick()
        compose.runOnIdle { assertNull(removed) }
        compose.onNodeWithTag("shortcut_confirm_remove").performClick()
        compose.runOnIdle { assertEquals(item.key, removed) }
    }
}
