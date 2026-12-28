package com.galaxyrio.gracelauncher.ui.settings

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.galaxyrio.gracelauncher.R
import com.galaxyrio.gracelauncher.data.IconDesignerSource
import com.galaxyrio.gracelauncher.data.icons.IconPackStatus
import com.galaxyrio.gracelauncher.ui.LauncherActions
import com.galaxyrio.gracelauncher.ui.LauncherUiState

@Composable
internal fun IconsFontsSettings(
    uiState: LauncherUiState, actions: LauncherActions, onBack: () -> Unit,
    navigate: (SettingsPage) -> Unit,
) {
    val settings = uiState.settings
    SettingsScaffold(stringResource(R.string.settings_icons_fonts), "settings_icons_fonts", onBack) { padding ->
        SettingsList(padding) {
            item { SettingsHeading(stringResource(R.string.settings_icons)) }
            item {
                val designer = stringResource(R.string.icon_designer_title)
                val summary = when {
                    settings.enabledIconPackPackages.isEmpty() -> stringResource(R.string.icon_pack_system)
                    uiState.iconPackStatus == IconPackStatus.Unavailable -> stringResource(R.string.icon_pack_unavailable)
                    else -> settings.iconSourceOrder.joinToString(" → ") { source ->
                        if (source == IconDesignerSource) designer
                        else uiState.iconPacks.firstOrNull { it.packageName == source }?.label ?: source
                    }
                }
                SettingsActionItem(stringResource(R.string.settings_icon_pack), summary, 0, 2, "settings_icon_pack") {
                    navigate(SettingsPage.IconPacks)
                    actions.refreshIconPacks()
                }
            }
            item {
                SettingsActionItem(stringResource(R.string.icon_designer_title), stringResource(R.string.settings_icon_designer_summary),
                    1, 2, "settings_icon_designer") {
                    navigate(SettingsPage.IconDesigner)
                    actions.refreshIconPacks()
                }
            }
            item { SettingsHeading(stringResource(R.string.settings_font)) }
            item {
                val fonts = settings.fontLibrary.selected.map { appFontLabel(it) }
                val systemFont = stringResource(R.string.font_system)
                SettingsActionItem(stringResource(R.string.settings_manage_fonts), fonts.joinToString(" → ").ifEmpty { systemFont },
                    0, 3, "settings_font") { navigate(SettingsPage.Fonts) }
            }
            item {
                SettingsActionItem(stringResource(R.string.list_font_color), stringResource(R.string.settings_font_colors_summary),
                    1, 3, "settings_font_colors") { navigate(SettingsPage.FontColors) }
            }
            item {
                SettingsActionItem(stringResource(R.string.clock_font_shadow), settings.fontShadow.preset.label(),
                    2, 3, "settings_font_shadow") { navigate(SettingsPage.FontShadow) }
            }
            relatedSettings(navigate, SettingsPage.ListAppearance to R.string.desktop_list_appearance)
        }
    }
}
