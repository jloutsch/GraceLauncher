package com.galaxyrio.gracelauncher.ui.settings

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.galaxyrio.gracelauncher.R
import com.galaxyrio.gracelauncher.data.AppNameVisibility
import com.galaxyrio.gracelauncher.ui.LauncherActions
import com.galaxyrio.gracelauncher.ui.LauncherUiState

@Composable
internal fun HomeScreenSettings(uiState: LauncherUiState, actions: LauncherActions, onBack: () -> Unit, navigate: (SettingsPage) -> Unit) {
    val home = uiState.settings.homeLayout
    val appearance = uiState.settings.listAppearance
    SettingsScaffold(stringResource(R.string.settings_home_screen), "home_screen_settings", onBack) { padding ->
        SettingsList(padding) {
            item {
                SettingsFeatureBanner(stringResource(R.string.home_screen_enable), home.enabled, "home_screen_enabled") { enabled ->
                    actions.updateSettings { it.copy(homeLayout = it.homeLayout.copy(enabled = enabled)) }
                }
            }
            item {
                SettingsActionItem(stringResource(R.string.edit_homepage), stringResource(R.string.desktop_edit_home_summary),
                    0, 1, "home_screen_edit") { navigate(SettingsPage.Homepage) }
            }
            item { SettingsHeading(stringResource(R.string.list_app_name_heading)) }
            item {
                SettingsToggleItem(stringResource(R.string.desktop_show_home_names), null,
                    appearance.showNames(favorites = true), 0, 2, "home_show_names") { show ->
                    actions.updateSettings { current ->
                        val list = current.listAppearance
                        val showInList = list.showNames(favorites = false)
                        val names = when {
                            show && showInList -> AppNameVisibility.Both
                            show -> AppNameVisibility.Favorites
                            showInList -> AppNameVisibility.AppList
                            else -> AppNameVisibility.Neither
                        }
                        current.copy(listAppearance = list.copy(names = names))
                    }
                }
            }
            item {
                SettingsToggleItem(stringResource(R.string.list_names_in_folders), stringResource(R.string.desktop_folder_names_summary),
                    appearance.applyNameVisibilityToFolders, 1, 2, "home_names_in_folders") { enabled ->
                    actions.updateSettings { it.copy(listAppearance = it.listAppearance.copy(applyNameVisibilityToFolders = enabled)) }
                }
            }
            item { SettingsHeading(stringResource(R.string.desktop_page_behavior)) }
            item {
                SettingsToggleItem(stringResource(R.string.home_disable_scrolling), stringResource(R.string.home_disable_scrolling_summary),
                    home.disableScrolling, 0, 3, "home_disable_scrolling") { disabled ->
                    actions.updateSettings { it.copy(homeLayout = it.homeLayout.copy(disableScrolling = disabled)) }
                }
            }
            item {
                SettingsToggleItem(stringResource(R.string.home_disable_stretch), null,
                    home.disableStretch, 1, 3, "home_disable_stretch") { disabled ->
                    actions.updateSettings { it.copy(homeLayout = it.homeLayout.copy(disableStretch = disabled)) }
                }
            }
            item {
                SettingsToggleItem(stringResource(R.string.settings_hide_status_bar), stringResource(R.string.settings_hide_status_bar_summary),
                    uiState.settings.hideStatusBar, 2, 3, "settings_hide_status_bar") { hidden ->
                    actions.updateSettings { it.copy(hideStatusBar = hidden) }
                }
            }
            relatedSettings(navigate,
                SettingsPage.ListAppearance to R.string.desktop_list_appearance,
                SettingsPage.Glance to R.string.settings_glance,
                SettingsPage.Gestures to R.string.desktop_home_gestures,
                SettingsPage.TabletsFoldables to R.string.settings_tablets_foldables,
            )
        }
    }
}
