package com.galaxyrio.gracelauncher

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.isDisplayed
import androidx.compose.ui.test.isNotDisplayed
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.galaxyrio.gracelauncher.ui.LauncherActions
import com.galaxyrio.gracelauncher.ui.LauncherUiState
import com.galaxyrio.gracelauncher.ui.settings.LauncherSettingsScreen
import com.galaxyrio.gracelauncher.ui.theme.GraceLauncherTheme
import androidx.activity.OnBackPressedDispatcher
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.runtime.SideEffect
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Fork: settings search (#36) on the main Settings screen. */
@RunWith(AndroidJUnit4::class)
class SettingsSearchUiTest {
    @get:Rule val compose = createComposeRule()
    private val context get() = InstrumentationRegistry.getInstrumentation().targetContext

    private var closes = 0
    private lateinit var dispatcher: OnBackPressedDispatcher

    // Back goes through the app's dispatcher: a test can press back before the keyboard finishes closing.
    private fun back() = compose.runOnIdle { dispatcher.onBackPressed() }

    private fun show() {
        compose.setContent {
            val owner = requireNotNull(LocalOnBackPressedDispatcherOwner.current)
            SideEffect { dispatcher = owner.onBackPressedDispatcher }
            GraceLauncherTheme(dynamicColor = false) {
                LauncherSettingsScreen(LauncherUiState(isDefaultHome = true), LauncherActions(), onBack = { closes++ })
            }
        }
        // The first test in a run can be idle before Android shows the window (a first frame can take a second),
        // and nothing counts as displayed until then.
        compose.waitUntil(5_000) { compose.onNodeWithTag("settings_root").isDisplayed() }
    }

    @Test fun aResultShowsItsPathAndOpensThePageThatHoldsIt() {
        show()
        compose.onNodeWithTag("settings_category_homescreen").assertIsDisplayed()
        compose.onNodeWithTag("settings_search_query").performTextReplacement("screen rotation")
        compose.onNodeWithTag("settings_category_homescreen").assertDoesNotExist()
        compose.onNodeWithTag("settings_search_result:Screens")
            .assertTextContains(context.getString(R.string.settings_allow_screen_rotation))
            .assertTextContains("${context.getString(R.string.settings_tablets_foldables)} › ${context.getString(R.string.desktop_page_behavior)}")
            .performClick()
        compose.onNodeWithText(context.getString(R.string.settings_allow_screen_rotation)).assertIsDisplayed()
        compose.onNodeWithTag("settings_search_query").assertDoesNotExist()
    }

    @Test fun addWidgetStackOpensTheWidgetStacksPage() {
        show()
        compose.onNodeWithTag("settings_search_query").performTextReplacement(context.getString(R.string.widget_stack_create))
        compose.onNodeWithTag("settings_search_result:WidgetStacks").performClick()
        compose.onNodeWithTag("widget_stack_create").assertIsDisplayed()
    }

    @Test fun backFromAResultWalksUpThePathItShowed() {
        show()
        compose.onNodeWithTag("settings_search_query").performTextReplacement(context.getString(R.string.tasks_choose_lists))
        compose.onNodeWithTag("settings_search_result:TaskLists").performClick()
        back()
        compose.onNodeWithTag("tasks_enabled").assertIsDisplayed()
    }

    @Test fun aClockStyleResultOpensWithItsGroupsExpanded() {
        show()
        compose.onNodeWithTag("settings_search_query").performTextReplacement(context.getString(R.string.clock_show_seconds))
        compose.onNodeWithTag("settings_search_result:ClockStyle").performClick()
        // No manual scroll: the page scrolls itself to the row.
        compose.onNodeWithTag("clock_show_seconds").assertIsDisplayed()
    }

    // These two go together: the first shows "numbers first" starts off screen, so the second proves a scroll.
    @Test fun openedAtARowNearTheTopTheNumbersFirstRowIsOffScreen() {
        show()
        compose.onNodeWithTag("settings_search_query").performTextReplacement(context.getString(R.string.alphabet_letter_color))
        compose.onNodeWithTag("settings_search_result:Alphabet").performClick()
        compose.onNodeWithTag("alphabet_color").assertIsDisplayed()
        // A lazy list may not have composed it at all, which also counts as off screen.
        assertTrue(compose.onNodeWithTag("alphabet_numbers_first").isNotDisplayed())
    }

    @Test fun aRowFurtherDownThePageIsScrolledIntoView() {
        show()
        compose.onNodeWithTag("settings_search_query").performTextReplacement(context.getString(R.string.alphabet_numbers_first))
        compose.onNodeWithTag("settings_search_result:Alphabet").performClick()
        compose.onNodeWithTag("alphabet_numbers_first").assertIsDisplayed()
    }

    @Test fun aWordThatIsNotInTheTitleFindsTheRow() {
        show()
        // "numbers" is an extra search word for "Show # at the top".
        compose.onNodeWithTag("settings_search_query").performTextReplacement("numbers")
        compose.onNodeWithTag("settings_search_result:Alphabet")
            .assertTextContains(context.getString(R.string.alphabet_numbers_first))
            .performClick()
        compose.onNodeWithTag("alphabet_numbers_first").assertIsDisplayed()
    }

    @Test fun backClearsATypedSearchBeforeClosingSettings() {
        show()
        compose.onNodeWithTag("settings_search_query").performTextReplacement("rotation")
        compose.onNodeWithTag("settings_category_homescreen").assertDoesNotExist()
        back()
        compose.onNodeWithTag("settings_category_homescreen").assertIsDisplayed()
        compose.runOnIdle { assertEquals(0, closes) }
    }

    @Test fun noMatchSaysSoAndClearingTheQueryBringsBackTheCategories() {
        show()
        compose.onNodeWithTag("settings_search_query").performTextReplacement("zzqx")
        compose.onNodeWithText(context.getString(R.string.settings_search_none)).assertIsDisplayed()
        compose.onNodeWithTag("settings_search_query").performTextReplacement("")
        compose.onNodeWithTag("settings_category_homescreen").assertIsDisplayed()
    }
}
