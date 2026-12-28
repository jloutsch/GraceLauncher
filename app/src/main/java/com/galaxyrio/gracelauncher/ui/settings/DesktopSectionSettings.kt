package com.galaxyrio.gracelauncher.ui.settings

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.galaxyrio.gracelauncher.R
import com.galaxyrio.gracelauncher.ui.LauncherUiState
import com.galaxyrio.gracelauncher.ui.components.LauncherIcon
import com.galaxyrio.gracelauncher.ui.components.LauncherSymbol

@Composable
internal fun AppListSettings(onBack: () -> Unit, navigate: (SettingsPage) -> Unit) {
    SettingsScaffold(stringResource(R.string.settings_folder_app_list), "app_list_settings", onBack) { padding ->
        SettingsList(padding) {
            item { Spacer(Modifier.height(24.dp)) }
            item {
                SettingsActionItem(stringResource(R.string.app_list_edit), stringResource(R.string.desktop_edit_list_summary),
                    0, 3, "app_list_edit") { navigate(SettingsPage.AppList) }
            }
            item {
                SettingsActionItem(stringResource(R.string.desktop_list_appearance), stringResource(R.string.desktop_list_appearance_summary),
                    1, 3, "settings_list_appearance") { navigate(SettingsPage.ListAppearance) }
            }
            item {
                SettingsActionItem(stringResource(R.string.settings_alphabet), stringResource(R.string.desktop_alphabet_summary),
                    2, 3, "settings_alphabet") { navigate(SettingsPage.Alphabet) }
            }
            relatedSettings(navigate,
                SettingsPage.AppCategories to R.string.app_categories_title,
                SettingsPage.HiddenApps to R.string.settings_hide_apps,
                SettingsPage.ListPopupGestures to R.string.popup_list_gesture,
                SettingsPage.DigitalWellbeing to R.string.digital_wellbeing,
                SettingsPage.HomeScreen to R.string.desktop_home_and_status_bar,
            )
        }
    }
}

@Composable
internal fun GroupSettings(uiState: LauncherUiState, onBack: () -> Unit, navigate: (SettingsPage) -> Unit) {
    val folderCount = uiState.folders.count { !it.isAppStack && !it.isWidgetStack }
    val stackCount = uiState.folders.count { it.isAppStack }
    SettingsScaffold(stringResource(R.string.settings_groups), "settings_groups", onBack) { padding ->
        SettingsList(padding) {
            item { Spacer(Modifier.height(24.dp)) }
            item {
                SettingsActionItem(stringResource(R.string.settings_folders),
                    if (folderCount == 0) stringResource(R.string.desktop_folder_summary)
                    else pluralStringResource(R.plurals.settings_folder_count, folderCount, folderCount),
                    0, 2, "settings_open_folders", leading = { LauncherIcon(LauncherSymbol.Folder) }) {
                    navigate(SettingsPage.Folders)
                }
            }
            item {
                SettingsActionItem(stringResource(R.string.app_stacks_title),
                    if (stackCount == 0) stringResource(R.string.desktop_stack_summary)
                    else pluralStringResource(R.plurals.desktop_stack_count, stackCount, stackCount),
                    1, 2, "settings_app_stacks", leading = { LauncherIcon(LauncherSymbol.Steppers) }) {
                    navigate(SettingsPage.AppStacks)
                }
            }
            item { SettingsHeading(stringResource(R.string.app_stacks_title)) }
            item {
                SettingsActionItem(stringResource(R.string.desktop_stack_layout), stringResource(R.string.desktop_stack_layout_summary),
                    0, 2, "settings_app_stack_appearance") { navigate(SettingsPage.AppStackAppearance) }
            }
            item {
                SettingsActionItem(stringResource(R.string.app_stack_gestures), stringResource(R.string.desktop_stack_gestures_summary),
                    1, 2, "open_app_stack_gesture") { navigate(SettingsPage.AppStackGestures) }
            }
            relatedSettings(navigate,
                SettingsPage.WidgetStacks to R.string.widget_stacks_title,
                SettingsPage.ListAppearance to R.string.desktop_list_appearance,
                SettingsPage.HiddenApps to R.string.settings_hide_apps,
                SettingsPage.InsidePopupGestures to R.string.popup_inside_gesture,
            )
        }
    }
}

@Composable
internal fun ProfilesSettings(uiState: LauncherUiState, onBack: () -> Unit, navigate: (SettingsPage) -> Unit) {
    SettingsScaffold(stringResource(R.string.settings_profiles), "settings_profiles", onBack) { padding ->
        SettingsList(padding) {
            item { Spacer(Modifier.height(24.dp)) }
            item {
                SettingsActionItem(stringResource(R.string.private_space_title),
                    stringResource(if (uiState.privateSpace.supported) R.string.private_space_summary else R.string.private_space_unsupported),
                    0, 2, "settings_open_private_space", leading = { LauncherIcon(LauncherSymbol.Lock) }) {
                    navigate(SettingsPage.PrivateSpace)
                }
            }
            item {
                SettingsActionItem(stringResource(R.string.work_profile_title), stringResource(R.string.work_profile_summary),
                    1, 2, "settings_open_work_profile", leading = { LauncherIcon(LauncherSymbol.Work) }) {
                    navigate(SettingsPage.WorkProfile)
                }
            }
            relatedSettings(navigate,
                SettingsPage.HiddenApps to R.string.settings_hide_apps,
                SettingsPage.Search to R.string.settings_search,
                SettingsPage.Advanced to R.string.choose_default_launcher,
            )
        }
    }
}
