@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.galaxyrio.gracelauncher.ui.settings

import com.galaxyrio.gracelauncher.ui.components.LocalNotificationShadeBlur
import com.galaxyrio.gracelauncher.ui.components.NotificationShadeBlurSurface
import com.galaxyrio.gracelauncher.ui.components.rememberNotificationShadeBlur
import androidx.activity.compose.BackHandler
import androidx.compose.animation.*
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.Saver
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.galaxyrio.gracelauncher.R
import com.galaxyrio.gracelauncher.data.*
import com.galaxyrio.gracelauncher.ui.LauncherActions
import com.galaxyrio.gracelauncher.ui.LauncherUiState
import com.galaxyrio.gracelauncher.ui.theme.LocalLauncherTypography
import com.galaxyrio.gracelauncher.ui.theme.rememberLauncherAppearance
import com.galaxyrio.gracelauncher.ui.theme.resolvedFontColor
import kotlin.math.roundToInt

private val ListAppearanceDraftSaver = Saver<ListAppearance, String>(
    save = { it.encode() }, restore = { ListAppearance.decode(it) },
)

private enum class ListTextGroup(val tag: String, val defaultSize: Int) {
    Symbol("list_symbol", 18), AppName("list", 16);

    fun text(list: ListAppearance) = if (this == Symbol) list.symbolText else list.appNameText

    fun update(list: ListAppearance, change: (ListTextAppearance) -> ListTextAppearance): ListAppearance {
        val value = change(text(list))
        return if (this == Symbol) list.copy(symbolText = value)
            else list.copy(fontId = value.fontId, fontSize = value.size, fontColor = value.color)
    }
}

@Composable
internal fun ListAppearanceSettings(uiState: LauncherUiState, actions: LauncherActions, onBack: () -> Unit, onManageFonts: () -> Unit) {
    val settings = uiState.settings
    var draft by rememberSaveable(settings.listAppearance, stateSaver = ListAppearanceDraftSaver) { mutableStateOf(settings.listAppearance) }
    val savedSize = settings.iconDesign?.design?.iconSize ?: 100
    var iconSize by remember(savedSize) { mutableIntStateOf(savedSize) }
    var fontTarget by rememberSaveable { mutableStateOf<ListTextGroup?>(null) }
    var colorTarget by rememberSaveable { mutableStateOf<ListTextGroup?>(null) }
    // Keep the source row in place while its color picker occupies the controls pane.
    val controlsState = rememberLazyListState()
    // Fork: settings search scrolls this to the row it opened (#36).
    SettingsSearchScroll(controlsState)
    val enabled = LocalSettingsStorageState.current.canEdit
    val wallpaper = rememberLauncherAppearance(uiState.textMode, uiState.themedIcons, iconSize)
    val primary = MaterialTheme.colorScheme.primary
    val heroSpec = MaterialTheme.motionScheme.slowSpatialSpec<Rect>()
    val heroBounds = remember(heroSpec) { BoundsTransform { _, _ -> heroSpec } }
    val heroShape = ListItemDefaults.segmentedShapes(0, 1).shape
    val controlsShape = settingsPreviewControlsShape()
    fun change(transform: (ListAppearance) -> ListAppearance) {
        draft = transform(draft).normalized()
        actions.updateSettings { it.copy(listAppearance = transform(it.listAppearance).normalized()) }
    }
    fun saveSize() {
        val value = iconSize
        actions.updateSettings { current ->
            val defaults = IconDesign.defaults(uiState.themedIcons)
            val icon = current.iconDesign ?: ItemIcon.Theme
            // Change only this property: per-app designs and every other All option are retained.
            current.copy(iconDesign = icon.copy(design = (icon.design?.withThemeDefaults(defaults) ?: defaults).copy(iconSize = value)))
        }
    }
    fun closeColor() {
        val target = colorTarget ?: return
        val color = target.text(draft).color
        if (enabled) change { list -> target.update(list) { it.copy(color = color) } }
        colorTarget = null
    }
    fun LazyListScope.textControls(group: ListTextGroup, first: Int, editable: Boolean, colorModifier: @Composable (ListTextGroup) -> Modifier) {
        val tag = group.tag
        item("${tag}_font") {
            SettingsActionItem(stringResource(R.string.settings_font), appFontLabel(group.text(draft).fontId),
                first, 5, "${tag}_font", enabled = editable) { fontTarget = group }
        }
        item("${tag}_font_size") {
            ListSpacingSlider(stringResource(R.string.clock_size), group.text(draft).size, group.defaultSize, 10..32,
                first + 1, 5, "${tag}_font_size", suffix = "sp", enabled = editable,
                onPreview = { size -> draft = group.update(draft) { it.copy(size = size) } },
                onCommit = { size -> change { list -> group.update(list) { it.copy(size = size) } } })
        }
        item("${tag}_font_color") {
            val text = group.text(draft)
            SettingsActionItem(stringResource(R.string.list_font_color), fontColorSummary(text.color, onWallpaper = true),
                first + 2, 5, "${tag}_font_color", enabled = editable, modifier = colorModifier(group), trailing = {
                    Surface(Modifier.size(24.dp), shape = MaterialTheme.shapes.small,
                        color = resolvedFontColor(text.color, onWallpaper = true)) {}
                }) { colorTarget = group }
        }
    }

    BackHandler(colorTarget != null) { closeColor() }
    fontTarget?.let { target ->
        FontPickerDialog(settings.fontLibrary, target.text(draft).fontId,
            onSelect = { id -> change { list -> target.update(list) { it.copy(fontId = id) } }; fontTarget = null },
            onManage = { fontTarget = null; onManageFonts() }, onDismiss = { fontTarget = null }, tag = "${target.tag}_font_picker")
    }
    ListPreviewScaffold(uiState, draft, iconSize, showNotifications = false,
        onBack = { if (colorTarget != null) closeColor() else onBack() }) {
        SharedTransitionLayout(Modifier.fillMaxSize()) {
            AnimatedContent(colorTarget, modifier = Modifier.fillMaxSize(),
                transitionSpec = { fadeIn(tween(200)) togetherWith fadeOut(tween(150)) }, label = "listAppearanceColorHero") { activeColor ->
                val visibility = this
                val colorModifier: @Composable (ListTextGroup) -> Modifier = { field ->
                    Modifier.sharedBounds(rememberSharedContentState("list_color:$field"), visibility,
                        boundsTransform = heroBounds, clipInOverlayDuringTransition = OverlayClip(heroShape))
                }
                if (activeColor != null) {
                    IconDesignerColorPicker(stringResource(R.string.list_font_color), activeColor.text(draft).color, primary.toArgb(), null,
                        onChange = { color -> if (enabled && activeColor == colorTarget) {
                            draft = activeColor.update(draft) { it.copy(color = color) }
                        } }, onClose = { if (activeColor == colorTarget) closeColor() },
                        modifier = Modifier.padding(bottom = 16.dp).then(colorModifier(activeColor)), fallback = wallpaper.text.toArgb(),
                        fontColors = settings.fontColors)
                } else LazyColumn(Modifier.fillMaxSize().clip(controlsShape)
                    .testTag("list_appearance_controls"), state = controlsState,
                    contentPadding = PaddingValues(bottom = 24.dp + LocalSettingsBottomInset.current), verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap)) {
                    item("layout_heading") { SettingsHeading(stringResource(R.string.list_layout_heading)) }
                    item("icon_size") {
                        DesignerSegment(0, 4, "list_icon_size") {
                            Text(stringResource(R.string.icon_designer_icon_size_title))
                            DesignerSlider(stringResource(R.string.icon_designer_icon_size), iconSize.toFloat(), 100f, 80f..150f,
                                enabled, "list_icon_size_slider", onFinished = { saveSize() }) { iconSize = it.roundToInt() }
                        }
                    }
                    item("app_spacing") {
                        ListSpacingSlider(stringResource(R.string.list_app_spacing), draft.appSpacing, 16, 0..64, 1, 4, "list_app_spacing",
                            { draft = draft.copy(appSpacing = it) }) { value -> change { it.copy(appSpacing = value) } }
                    }
                    item("side_padding") {
                        ListSpacingSlider(stringResource(R.string.list_side_padding), draft.sidePadding, 44, 8..80, 2, 4, "list_side_padding",
                            { draft = draft.copy(sidePadding = it) }) { value -> change { it.copy(sidePadding = value) } }
                    }
                    item("icon_gap") {
                        ListSpacingSlider(stringResource(R.string.list_icon_name_gap), draft.iconNameGap, 20, 0..64, 3, 4, "list_icon_name_gap",
                            { draft = draft.copy(iconNameGap = it) }) { value -> change { it.copy(iconNameGap = value) } }
                    }
                    item("symbol_heading") { SettingsHeading(stringResource(R.string.list_symbol_heading)) }
                    item("hide_symbol") {
                        SettingsToggleItem(stringResource(R.string.list_hide_symbol), null,
                            draft.hideSymbol, 0, 5, "list_hide_symbol", enabled = enabled) { value ->
                            change { it.copy(hideSymbol = value) }
                        }
                    }
                    item("symbol_offset") {
                        ListSpacingSlider(stringResource(R.string.list_symbol_horizontal_offset), draft.symbolHorizontalOffset,
                            0, -16..16, 1, 5, "list_symbol_horizontal_offset", { draft = draft.copy(symbolHorizontalOffset = it) },
                            centered = true, enabled = !draft.hideSymbol) { value -> change { it.copy(symbolHorizontalOffset = value) } }
                    }
                    textControls(ListTextGroup.Symbol, 2, enabled && !draft.hideSymbol, colorModifier)
                    item("app_name_heading") { SettingsHeading(stringResource(R.string.list_app_name_heading)) }
                    textControls(ListTextGroup.AppName, 0, enabled, colorModifier)
                    item("names") {
                        DesignerSegment(3, 5, "list_show_names") {
                            Text(stringResource(R.string.list_show_names))
                            Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min).padding(top = 12.dp),
                                horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween)) {
                                listOf(true, false).forEach { home ->
                                    ToggleButton(checked = draft.showNames(favorites = home), enabled = enabled,
                                        onCheckedChange = { checked -> change { current ->
                                            val homeNames = if (home) checked else current.showNames(favorites = true)
                                            val appListNames = if (!home) checked else current.showNames(favorites = false)
                                            current.copy(names = when {
                                                homeNames && appListNames -> AppNameVisibility.Both
                                                homeNames -> AppNameVisibility.Favorites
                                                appListNames -> AppNameVisibility.AppList
                                                else -> AppNameVisibility.Neither
                                            })
                                        } }, shapes = if (home) ButtonGroupDefaults.connectedLeadingButtonShapes()
                                            else ButtonGroupDefaults.connectedTrailingButtonShapes(),
                                        modifier = Modifier.weight(1f).fillMaxHeight().heightIn(min = 48.dp)
                                            .testTag(if (home) "list_names_home" else "list_names_app_list"),
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp)) {
                                        Text(stringResource(if (home) R.string.settings_home_screen else R.string.settings_folder_app_list))
                                    }
                                }
                            }
                        }
                    }
                    item("names_in_folders") {
                        SettingsToggleItem(stringResource(R.string.list_names_in_folders), null,
                            draft.applyNameVisibilityToFolders, 4, 5, "list_names_in_folders", enabled = enabled) { value ->
                            change { it.copy(applyNameVisibilityToFolders = value) }
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun ListPreviewScaffold(uiState: LauncherUiState, list: ListAppearance, iconSize: Int, showNotifications: Boolean,
    onBack: () -> Unit, controls: @Composable () -> Unit) = Box(Modifier.fillMaxSize()) {
    val preview = remember(showNotifications) { ListAppearancePreviewState(showNotifications) }
    val popupSettings = uiState.settings.shortcutsFolders
    val shadeBlur = rememberNotificationShadeBlur(popupSettings, visible = showNotifications)
    NotificationShadeBlurSurface(shadeBlur, popupSettings.indicatorStyle.shadeBlurRadius.dp, Modifier.matchParentSize())
    val title = if (showNotifications) R.string.settings_notification_appearance else R.string.settings_favorites_app_list
    SettingsPreviewScaffold(uiState, stringResource(title),
        if (showNotifications) "notification_appearance" else "list_appearance", onBack) { padding ->
        BoxWithConstraints(Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding).imePadding()) {
            val previewMaxHeight = (maxHeight - LocalSettingsBottomInset.current).coerceAtLeast(0.dp) * .45f
            Column(Modifier.fillMaxSize()) {
                CompositionLocalProvider(LocalNotificationShadeBlur provides shadeBlur) {
                    ListAppearancePreview(uiState, list, iconSize,
                        Modifier.padding(top = 8.dp).fillMaxWidth().heightIn(max = previewMaxHeight)
                            .animateContentSize(MaterialTheme.motionScheme.defaultSpatialSpec()), popupState = preview)
                }
                Box(Modifier.weight(1f).fillMaxWidth().settingsPreviewScrim()
                    .padding(start = 16.dp, top = 16.dp, end = 16.dp).clipToBounds()) { controls() }
            }
        }
    }
    MaterialTheme(typography = LocalLauncherTypography.current) {
        ListAppearancePreviewPopup(uiState, list, iconSize, preview)
    }
}

@Composable
internal fun ListSpacingSlider(label: String, value: Int, default: Int, range: IntRange, index: Int, count: Int, tag: String,
    onPreview: (Int) -> Unit, suffix: String = "dp", centered: Boolean = false, enabled: Boolean = true, onCommit: (Int) -> Unit) {
    DesignerSegment(index, count, tag) {
        DesignerSlider(label, value.toFloat(), default.toFloat(), range.first.toFloat()..range.last.toFloat(),
            LocalSettingsStorageState.current.canEdit && enabled, "${tag}_slider", suffix, centered = centered,
            onFinished = { onCommit(it.roundToInt()) }, onChange = { onPreview(it.roundToInt()) })
    }
}
