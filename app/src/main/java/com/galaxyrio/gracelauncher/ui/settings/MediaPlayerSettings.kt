package com.galaxyrio.gracelauncher.ui.settings

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.galaxyrio.gracelauncher.R
import com.galaxyrio.gracelauncher.ui.LauncherActions
import com.galaxyrio.gracelauncher.ui.LauncherUiState

@Composable
internal fun MediaPlayerSettings(
    uiState: LauncherUiState, actions: LauncherActions, onBack: () -> Unit,
    navigate: (SettingsPage) -> Unit,
) {
    val settings = uiState.settings
    var requestAccess by rememberSaveable { mutableStateOf(false) }
    SettingsScaffold(stringResource(R.string.settings_media_player), "settings_media_player_page", onBack) { padding ->
        SettingsList(padding) {
            item {
                SettingsFeatureBanner(stringResource(R.string.media_enable), settings.mediaPlayer, "media_enabled") { enabled ->
                    actions.updateSettings { it.copy(mediaPlayer = enabled) }
                    if (enabled && !uiState.media.hasAccess) requestAccess = true
                }
            }
            item {
                SettingsToggleItem(stringResource(R.string.media_keep_while_playing), stringResource(R.string.media_keep_while_playing_summary),
                    settings.mediaAlwaysVisible || settings.mediaKeepWhilePlaying, 0, 3, "media_keep_while_playing",
                    enabled = !settings.mediaAlwaysVisible) { value ->
                    actions.updateSettings { it.copy(mediaKeepWhilePlaying = value) }
                }
            }
            item {
                SettingsToggleItem(stringResource(R.string.media_always_visible), stringResource(R.string.media_always_visible_summary),
                    settings.mediaAlwaysVisible, 1, 3, "media_always_visible") { value ->
                    actions.updateSettings { it.copy(mediaAlwaysVisible = value) }
                }
            }
            item {
                SettingsActionItem(stringResource(R.string.settings_media_appearance), stringResource(R.string.settings_media_appearance_summary),
                    2, 3, "settings_media_appearance") { navigate(SettingsPage.MediaPlayerAppearance) }
            }
            item { Spacer(Modifier.height(12.dp)) }
            val actionCount = if (uiState.media.hasAccess) 1 else 2
            if (!uiState.media.hasAccess) item {
                SettingsActionItem(stringResource(R.string.media_allow_controls), stringResource(R.string.media_access_required),
                    0, actionCount, "media_access") { requestAccess = true }
            }
            item {
                SettingsActionItem(stringResource(R.string.media_fallback_app), mediaAppSummary(uiState),
                    actionCount - 1, actionCount, "media_fallback_app") { navigate(SettingsPage.MediaPlayerApp) }
            }
            relatedSettings(navigate, SettingsPage.LabDismiss to R.string.lab_swipe_dismiss)
        }
    }
    if (requestAccess) AlertDialog(onDismissRequest = { requestAccess = false },
        title = { Text(stringResource(R.string.media_allow_controls)) },
        text = { Text(stringResource(R.string.media_access_explanation)) },
        confirmButton = { TextButton(onClick = { requestAccess = false; actions.requestMediaAccess() }) { Text(stringResource(R.string.media_open_settings)) } },
        dismissButton = { TextButton(onClick = { requestAccess = false }) { Text(stringResource(R.string.settings_cancel)) } })
}

@Composable
private fun mediaAppSummary(uiState: LauncherUiState): String {
    val key = uiState.settings.mediaAppKey ?: return stringResource(R.string.settings_none)
    return uiState.allApps.firstOrNull { it.key == key }?.label ?: stringResource(when {
        uiState.isLoadingApps -> R.string.clock_apps_loading
        uiState.appLoadFailed -> R.string.clock_apps_load_failed
        else -> R.string.clock_selected_unavailable
    })
}

@Composable
internal fun MediaPlayerAppSettings(uiState: LauncherUiState, actions: LauncherActions, onBack: () -> Unit) {
    AppSelectionSettings(
        uiState, actions, onBack, title = stringResource(R.string.icon_designer_choose_app), tag = "media_fallback",
        selectedKey = uiState.settings.mediaAppKey, excludeOwnApp = false,
        showDefault = true, defaultLabel = stringResource(R.string.settings_none),
        onSelect = { key -> actions.updateSettings { it.copy(mediaAppKey = key) } },
    )
}
