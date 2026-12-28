package com.galaxyrio.gracelauncher

import androidx.compose.ui.test.*
import androidx.compose.runtime.*
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.galaxyrio.gracelauncher.data.RightScreen
import com.galaxyrio.gracelauncher.ui.LauncherActions
import com.galaxyrio.gracelauncher.ui.LauncherUiState
import com.galaxyrio.gracelauncher.ui.settings.LauncherSettingsScreen
import com.galaxyrio.gracelauncher.ui.theme.GraceLauncherTheme
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SettingsStructureTest {
    @get:Rule val compose = createComposeRule()
    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext

    private fun show(actions: LauncherActions = LauncherActions()) {
        compose.setContent {
            GraceLauncherTheme(dynamicColor = false) {
                LauncherSettingsScreen(LauncherUiState(itemRevision = 1), actions, onBack = {})
            }
        }
    }

    private fun setting(tag: String): SemanticsNodeInteraction {
        compose.onNodeWithTag("settings_list").performScrollToNode(hasTestTag(tag))
        return compose.onNodeWithTag(tag)
    }

    @Test fun instantAccessUsesPopupTitleAndDescriptiveSubtitles() {
        show()
        setting("settings_category_gracebutton").assertTextContains(context.getString(R.string.settings_grace_button_summary))
        setting("settings_category_shortcutsfolders")
            .assertTextContains(context.getString(R.string.popups_title))
            .assertTextContains(context.getString(R.string.settings_popup_description)).performClick()
        compose.onNodeWithTag("shortcuts_folders_settings").assertIsDisplayed()
        compose.onNodeWithText(context.getString(R.string.popups_title)).assertIsDisplayed()
    }

    @Test fun gesturesContainHapticsAndWellbeingOpensDirectly() {
        show()
        setting("settings_category_gestures").performClick()
        setting("allow_haptics").assertIsDisplayed()
        compose.onNodeWithTag("settings_back").performClick()
        setting("settings_category_digitalwellbeing").performClick()
        compose.onNodeWithTag("digital_wellbeing").assertIsDisplayed()
    }

    @Test fun agendaOpensFromRootAndRelatedGlanceReturnsToThePanel() {
        show(LauncherActions(discardAgendaWidgetDraft = { true }))
        setting("settings_category_agendaappearance").performClick()
        compose.onNodeWithTag("agenda_appearance_controls").performScrollToNode(hasTestTag("related_glance"))
        compose.onNodeWithTag("related_glance").performClick()
        compose.onNodeWithTag("settings_glance").assertIsDisplayed()
        compose.onNodeWithTag("settings_back").performClick()
        compose.onNodeWithTag("agenda_appearance_controls").assertIsDisplayed()
        compose.onNodeWithTag("settings_back").performClick()
        compose.onNodeWithTag("settings_root").assertIsDisplayed()
    }

    @Test fun returningViaRelatedSettingsResumesAnUnsavedAgendaDraft() {
        show()
        setting("settings_category_agendaappearance").performClick()
        val controls = compose.onNodeWithTag("agenda_appearance_controls")
        controls.performScrollToNode(hasTestTag("agenda_daily_content_switch"))
        compose.onNodeWithTag("agenda_daily_content_switch").assertIsOn().performClick().assertIsOff()
        controls.performScrollToNode(hasTestTag("related_glance"))
        compose.onNodeWithTag("related_glance").performClick()
        setting("calendar_agenda").performClick()
        setting("related_agendaappearance").performClick()
        controls.performScrollToNode(hasTestTag("agenda_daily_content_switch"))
        compose.onNodeWithTag("agenda_daily_content_switch").assertIsOff()
        compose.onNodeWithTag("settings_back").performClick()
        compose.onNodeWithTag("agenda_appearance_unsaved").assertIsDisplayed()
    }

    @Test fun tabletsAndFoldablesRememberTheRightScreenWhenSwitchingLayouts() {
        var state by mutableStateOf(LauncherUiState())
        val actions = LauncherActions(updateSettings = { change -> state = state.copy(settings = change(state.settings)) })
        compose.setContent {
            GraceLauncherTheme(dynamicColor = false) {
                LauncherSettingsScreen(state, actions, onBack = {})
            }
        }

        setting("settings_category_tabletsfoldables").performClick()
        compose.onNodeWithTag("tablets_foldables_settings").assertIsDisplayed()
        compose.onNodeWithTag("right_screen").assertDoesNotExist()
        compose.onNodeWithTag("dual_column_home").assertIsOn().performClick().assertIsOff()
        setting("right_screen").assertTextContains(context.getString(R.string.widget_screen_title)).performClick()
        compose.onNodeWithTag("right_screen:Widget").assertIsSelected()
        compose.onNodeWithTag("right_screen:Feed").assertIsNotEnabled()
        compose.onNodeWithTag("right_screen:Status").assertIsNotEnabled()
        compose.onNodeWithTag("right_screen:AppList").performScrollTo().performClick()
        compose.runOnIdle { assertEquals(RightScreen.AppList, state.settings.listAppearance.rightScreen) }
        setting("dual_column_home").performClick().assertIsOn()
        compose.onNodeWithTag("right_screen").assertDoesNotExist()
        setting("dual_column_home").performClick()
        setting("right_screen").assertTextContains(context.getString(R.string.settings_folder_app_list)).performClick()
        compose.onNodeWithTag("right_screen:AppList").assertIsSelected()
        compose.onNodeWithTag("right_screen:Widget").performClick()
        compose.runOnIdle { assertEquals(RightScreen.Widget, state.settings.listAppearance.rightScreen) }
    }

    @Test fun listAndInsidePopupEditorsStoreIndependentActions() {
        var state by mutableStateOf(LauncherUiState())
        val actions = LauncherActions(updateSettings = { change -> state = state.copy(settings = change(state.settings)) })
        compose.setContent {
            GraceLauncherTheme(dynamicColor = false) {
                LauncherSettingsScreen(state, actions, onBack = {}, initialPage = "ShortcutsFolders")
            }
        }
        val item = "popup_gesture_swipeLeft_selected:OpenFirstItem"
        setting("open_inside_popup_gesture").performClick()
        compose.onNodeWithTag(item).performScrollTo().assertIsOff().performClick()
        compose.onNodeWithTag("settings_back").performClick()
        setting("open_list_gesture").performClick()
        compose.onNodeWithTag(item).performScrollTo().assertIsOn().performClick()
        compose.onNodeWithTag("settings_back").performClick()
        setting("open_inside_popup_gesture").performClick()
        compose.onNodeWithTag(item).performScrollTo().assertIsOn()
    }

    @Test fun homepageEditorPlacesHeightActionBetweenBannerAndSelected() {
        var adjustments = 0
        show(LauncherActions(moveWidget = { adjustments++ }))
        setting("settings_category_homescreen").assertTextContains(context.getString(R.string.settings_home_screen)).performClick()
        compose.onNodeWithTag("settings_move_widget").assertDoesNotExist()
        setting("home_screen_edit").performClick()
        compose.onNodeWithText(context.getString(R.string.edit_homepage)).assertIsDisplayed()
        val banner = compose.onNodeWithTag("favorites_lock_editing").fetchSemanticsNode().boundsInRoot
        val action = compose.onNodeWithTag("homepage_adjust_height").assertIsDisplayed()
        val selected = compose.onNodeWithTag("favorites_selected").fetchSemanticsNode().boundsInRoot
        assertTrue(banner.bottom < action.fetchSemanticsNode().boundsInRoot.top)
        assertTrue(action.fetchSemanticsNode().boundsInRoot.bottom <= selected.top)
        action.assertTextContains(context.getString(R.string.homepage_adjust_height)).performClick()
        compose.runOnIdle { assertEquals(1, adjustments) }
    }
}
