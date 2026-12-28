package com.galaxyrio.gracelauncher

import androidx.compose.runtime.*
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.v2.createComposeRule
import com.galaxyrio.gracelauncher.ui.LauncherActions
import com.galaxyrio.gracelauncher.ui.LauncherUiState
import com.galaxyrio.gracelauncher.ui.settings.LauncherSettingsScreen
import com.galaxyrio.gracelauncher.ui.theme.GraceLauncherTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class SearchScopeSettingsTest {
    @get:Rule val compose = createComposeRule()

    private fun setting(tag: String): SemanticsNodeInteraction {
        compose.onNodeWithTag("settings_list").performScrollToNode(hasTestTag(tag))
        return compose.onNodeWithTag(tag)
    }

    @Test fun searchScopeKeepsItsChoicesWhenSearchIsTurnedOffAndBackOn() {
        var state by mutableStateOf(LauncherUiState())
        val original = state.settings.search
        val actions = LauncherActions(updateSettings = { update -> state = state.copy(settings = update(state.settings)) })
        compose.setContent {
            GraceLauncherTheme(dynamicColor = false) {
                LauncherSettingsScreen(state, actions, onBack = {})
            }
        }
        setting("settings_category_search").performClick()
        setting("search_files").assertIsNotEnabled()
        setting("search_internet").assertIsEnabled()
        setting("search_shortcuts").assertIsEnabled()
        setting("settings_search_appearance").assertIsDisplayed()
        setting("related_hiddenapps").assertIsDisplayed()
        setting("search_scope").performClick()
        compose.onNodeWithTag("settings_search_scope").assertIsDisplayed()
        setting("search_suggestions").assertIsOn().performClick()
        setting("search_contacts").assertIsOff()
        setting("search_fuzzy").assertIsOn().performClick()
        setting("search_hidden_apps").assertIsOn().performClick()
        setting("search_calculator").assertIsOff().performClick()
        compose.onNodeWithTag("settings_back").performClick()
        setting("search_enabled").performClick().assertIsOff()
        setting("search_scope").assertIsNotEnabled()
        setting("search_enabled").performClick().assertIsOn()
        setting("search_scope").performClick()
        setting("search_hidden_apps").assertIsOff()
        setting("search_calculator").assertIsOn()
        compose.runOnIdle {
            assertEquals(original.copy(suggestions = false, fuzzy = false, hiddenApps = false, calculator = true),
                state.settings.search)
        }
    }
}
