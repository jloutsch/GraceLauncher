@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.galaxyrio.gracelauncher.ui.settings

import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.compose.animation.*
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.galaxyrio.gracelauncher.R
import com.galaxyrio.gracelauncher.data.FontColors
import com.galaxyrio.gracelauncher.data.IconColor
import com.galaxyrio.gracelauncher.data.ListAppearance
import com.galaxyrio.gracelauncher.data.NotificationIndicator
import com.galaxyrio.gracelauncher.data.NotificationIndicatorStyle
import com.galaxyrio.gracelauncher.data.NotificationTextAppearance
import com.galaxyrio.gracelauncher.data.NotificationTextLocation
import com.galaxyrio.gracelauncher.data.ShortcutsFoldersSettings
import com.galaxyrio.gracelauncher.ui.LauncherActions
import com.galaxyrio.gracelauncher.ui.LauncherUiState
import com.galaxyrio.gracelauncher.ui.components.displayColor
import com.galaxyrio.gracelauncher.ui.components.LauncherRowIconSize
import com.galaxyrio.gracelauncher.ui.components.appStackCornerRadius
import com.galaxyrio.gracelauncher.ui.theme.rememberWallpaperBlurAvailable
import org.json.JSONObject
import kotlin.math.roundToInt

private enum class NotificationAppearanceTab { Style, Font, Color }

private enum class NotificationTextField(val location: NotificationTextLocation, val body: Boolean) {
    ListTitle(NotificationTextLocation.AppList, false), ListBody(NotificationTextLocation.AppList, true),
    MemberTitle(NotificationTextLocation.AppsInPopups, false), MemberBody(NotificationTextLocation.AppsInPopups, true),
    PopupTitle(NotificationTextLocation.Popup, false), PopupBody(NotificationTextLocation.Popup, true);

    val label get() = if (body) R.string.notification_body_label else R.string.notification_title_label
    val defaultSize get() = if (this == PopupTitle) 16 else 14
    fun line(list: ListAppearance) = if (body) list.notificationBody else list.notificationTitle
    fun change(list: ListAppearance, update: (NotificationTextAppearance) -> NotificationTextAppearance): ListAppearance =
        if (body) list.copy(notificationBody = update(list.notificationBody)) else list.copy(notificationTitle = update(list.notificationTitle))
}

private val DraftColorSaver = Saver<IconColor?, String>(
    save = { it?.json()?.toString().orEmpty() },
    restore = { it.takeIf(String::isNotEmpty)?.let { json -> IconColor.decode(JSONObject(json)) } },
)

@Composable
internal fun NotificationAppearanceSettings(uiState: LauncherUiState, actions: LauncherActions, onBack: () -> Unit,
    onAppList: () -> Unit, onManageFonts: () -> Unit) {
    val settings = uiState.settings
    val saved = settings.listAppearance
    val enabled = LocalSettingsStorageState.current.canEdit
    var tab by rememberSaveable { mutableStateOf(NotificationAppearanceTab.Style) }
    val styleList = rememberLazyListState()
    val fontList = rememberLazyListState()
    val colorList = rememberLazyListState()
    // Fork: settings search scrolls the Style tab, which the page opens on, to the row it opened (#36).
    SettingsSearchScroll(styleList)
    var fontField by rememberSaveable { mutableStateOf<NotificationTextField?>(null) }
    var colorField by rememberSaveable { mutableStateOf<NotificationTextField?>(null) }
    var draftColor by rememberSaveable(stateSaver = DraftColorSaver) { mutableStateOf<IconColor?>(null) }
    var slider by remember { mutableStateOf<Pair<NotificationTextField, Int>?>(null) }
    var radiusDraft by remember(tab, settings.shortcutsFolders.notificationIndicators) { mutableStateOf<Int?>(null) }
    var opacityDraft by remember(tab, settings.shortcutsFolders.notificationIndicators) { mutableStateOf<Int?>(null) }
    val savedIndicators = settings.shortcutsFolders.indicatorStyle
    val shadeSelected = NotificationIndicator.Shade in settings.shortcutsFolders.notificationIndicators
    val blurAvailable = tab == NotificationAppearanceTab.Style && shadeSelected &&
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.CINNAMON_BUN && rememberWallpaperBlurAvailable()
    var blurDraft by remember(tab, shadeSelected, savedIndicators.blurShadeBackground) { mutableStateOf<Int?>(null) }
    val indicatorPreview = savedIndicators.copy(outlineRadiusDp = radiusDraft ?: savedIndicators.outlineRadiusDp,
        shadeOpacity = opacityDraft ?: savedIndicators.shadeOpacity, shadeBlurRadius = blurDraft ?: savedIndicators.shadeBlurRadius)
    val previewState = if (indicatorPreview == savedIndicators) uiState else uiState.copy(
        settings = settings.copy(shortcutsFolders = settings.shortcutsFolders.copy(indicatorStyle = indicatorPreview)))
    val iconSize = settings.iconDesign?.design?.iconSize ?: 100

    fun save(field: NotificationTextField, update: (NotificationTextAppearance) -> NotificationTextAppearance) {
        if (enabled) actions.updateSettings { it.copy(listAppearance = field.change(it.listAppearance, update)) }
    }
    val editingOpacity = tab == NotificationAppearanceTab.Color
    fun NotificationTextAppearance.withSliderValue(field: NotificationTextField, value: Int) =
        if (editingOpacity) withOpacity(field.location, value) else withTypography(field.location) { it.copy(size = value) }

    // Only overlay the active edit. Changes from storage or the font manager remain visible in other fields.
    val preview = colorField?.let { field -> field.change(saved) { it.withColor(field.location, draftColor) } }
        ?: slider?.let { (field, value) -> field.change(saved) { it.withSliderValue(field, value) } } ?: saved
    fun changeNumber(field: NotificationTextField, value: Int, commit: Boolean) {
        if (commit) {
            save(field) { it.withSliderValue(field, value) }
            slider = null
        } else slider = field to value
    }
    fun closeColor() {
        val field = colorField ?: return
        val value = draftColor
        if (value != field.line(saved).colorAt(field.location)) save(field) { it.withColor(field.location, value) }
        colorField = null
    }
    BackHandler(colorField != null) { closeColor() }
    fontField?.let { field ->
        FontPickerDialog(settings.fontLibrary, field.line(saved).typographyAt(field.location).fontId,
            onSelect = { id -> save(field) { it.withTypography(field.location) { text -> text.copy(fontId = id) } }; fontField = null },
            onManage = { fontField = null; onManageFonts() }, onDismiss = { fontField = null },
            tag = "notification_font_picker")
    }
    ListPreviewScaffold(previewState, preview, iconSize, showNotifications = true,
        onBack = { if (colorField != null) closeColor() else onBack() }) {
        Box(Modifier.fillMaxSize()) {
            when (tab) {
                NotificationAppearanceTab.Style -> NotificationControls("list_notification_controls", styleList) {
                    notificationAppearanceControls(settings.shortcutsFolders, actions, indicatorPreview,
                        appStackCornerRadius(LauncherRowIconSize * (iconSize / 100f)).value.roundToInt(),
                        blurAvailable, onPreviewRadius = { radiusDraft = it }, onPreviewOpacity = { opacityDraft = it },
                        onPreviewBlur = { blurDraft = it })
                }
                NotificationAppearanceTab.Font -> NotificationControls("notification_font_controls", fontList) {
                    for (location in listOf(NotificationTextLocation.AppList, NotificationTextLocation.Popup)) {
                        notificationHeading(location)
                        val list = location == NotificationTextLocation.AppList
                        val count = if (list) 5 else 4
                        if (list) item("app_name") {
                            SettingsActionItem(stringResource(R.string.list_app_name_heading),
                                stringResource(R.string.notification_app_name_settings), 0, count, "notification_app_name", onClick = onAppList)
                        }
                        NotificationTextField.entries.filter { it.location == location }.forEachIndexed { index, field ->
                            val first = index * 2 + if (list) 1 else 0
                            val text = field.line(preview).typographyAt(location)
                            item("font:${field.name}") {
                                SettingsActionItem(stringResource(if (field.body) R.string.notification_body_font else R.string.notification_title_font),
                                    appFontLabel(text.fontId), first, count, "notification_font:${field.name}") { fontField = field }
                            }
                            item("size:${field.name}") {
                                ListSpacingSlider(stringResource(if (field.body) R.string.notification_body_size else R.string.notification_title_size),
                                    text.size, field.defaultSize, 8..32, first + 1, count, "notification_size:${field.name}",
                                    onPreview = { changeNumber(field, it, false) }, suffix = "sp", onCommit = { changeNumber(field, it, true) })
                            }
                        }
                    }
                }
                NotificationAppearanceTab.Color -> NotificationColorsPane(preview, settings.fontColors, colorList, colorField,
                    onOpen = { field -> draftColor = field.line(saved).colorAt(field.location); colorField = field },
                    onColor = { draftColor = it }, onClose = ::closeColor, onOpacity = ::changeNumber)
            }
            if (colorField == null) SettingsModeToolbar(
                labels = listOf(stringResource(R.string.clock_tab_style), stringResource(R.string.settings_font), stringResource(R.string.icon_designer_color)),
                selectedIndex = tab.ordinal, enabled = true, tag = "notification_appearance_toolbar",
                itemTags = NotificationAppearanceTab.entries.map { "notification_tab:${it.name}" },
                modifier = Modifier.align(Alignment.BottomCenter)
                    .padding(bottom = FloatingToolbarDefaults.ScreenOffset + LocalSettingsBottomInset.current),
            ) { slider = null; tab = NotificationAppearanceTab.entries[it] }
        }
    }
}

private fun LazyListScope.notificationAppearanceControls(settings: ShortcutsFoldersSettings, actions: LauncherActions,
    preview: NotificationIndicatorStyle, automaticRadius: Int, blurAvailable: Boolean,
    onPreviewRadius: (Int?) -> Unit, onPreviewOpacity: (Int?) -> Unit, onPreviewBlur: (Int?) -> Unit) {
    val selected = settings.notificationIndicators
    val graphical = selected.count { it != NotificationIndicator.Text }
    val shade = NotificationIndicator.Shade in selected
    val supportsRegionBlur = Build.VERSION.SDK_INT >= Build.VERSION_CODES.CINNAMON_BUN
    val blurChecked = supportsRegionBlur && settings.indicatorStyle.blurShadeBackground
    val showBlurSlider = shade && blurChecked
    val groupSize = 8 + graphical + listOf(graphical > 0, shade, showBlurSlider).count { it }
    var next = 1
    fun toggle(tag: String, title: Int, checked: Boolean, summary: Int? = null, enabled: Boolean = true,
        count: Int = groupSize, defaultChecked: Boolean? = null,
        change: ShortcutsFoldersSettings.(Boolean) -> ShortcutsFoldersSettings) {
        val index = next++
        animatedSettingsItem(tag) {
            SettingsToggleItem(stringResource(title), summary?.let { stringResource(it) }, checked, index, count, tag,
                enabled = settings.enabled && enabled, defaultChecked = defaultChecked) { value ->
                actions.updateSettings { it.copy(shortcutsFolders = it.shortcutsFolders.change(value)) }
            }
        }
    }
    animatedSettingsItem("notification_heading") { SettingsHeading(stringResource(R.string.list_appearance_tab_notification)) }
    animatedSettingsItem("notification_indicators") {
        NotificationIndicatorButtons(selected, groupSize, settings.enabled && LocalSettingsStorageState.current.canEdit) { indicator, checked ->
            actions.updateSettings { current ->
                val popup = current.shortcutsFolders
                val selection = if (checked) popup.notificationIndicators + indicator else popup.notificationIndicators - indicator
                current.copy(shortcutsFolders = popup.copy(notificationIndicators = selection))
            }
        }
    }
    if (graphical > 0) toggle("notification_indicator_app_color", R.string.notification_indicator_app_color,
        settings.indicatorStyle.useAppColor, defaultChecked = false) { copy(indicatorStyle = indicatorStyle.copy(useAppColor = it)) }
    if (NotificationIndicator.Outline in selected) {
        val index = next++
        animatedSettingsItem("notification_outline_radius") {
            fun commit(radius: Int?) {
                actions.updateSettings { it.copy(shortcutsFolders = it.shortcutsFolders.copy(
                    indicatorStyle = it.shortcutsFolders.indicatorStyle.copy(outlineRadiusDp = radius))) }
                onPreviewRadius(null)
            }
            DesignerSegment(index, groupSize, "notification_outline_radius") {
                val range = NotificationIndicatorStyle.RadiusRange
                DesignerSlider(stringResource(R.string.notification_outline_radius), (preview.outlineRadiusDp ?: automaticRadius).toFloat(),
                    automaticRadius.toFloat(), range.first.toFloat()..range.last.toFloat(), settings.enabled && LocalSettingsStorageState.current.canEdit,
                    "notification_outline_radius_slider", suffix = "dp",
                    valueText = if (preview.outlineRadiusDp == null) stringResource(R.string.text_auto) else null,
                    resetEnabled = preview.outlineRadiusDp != null, onReset = { commit(null) },
                    onFinished = { commit(it.roundToInt()) }, onChange = { onPreviewRadius(it.roundToInt()) })
            }
        }
    }
    if (NotificationIndicator.Dot in selected) toggle("notification_dot_show_count", R.string.notification_dot_show_count,
        settings.indicatorStyle.showCount, defaultChecked = false) { copy(indicatorStyle = indicatorStyle.copy(showCount = it)) }
    if (shade) {
        val index = next++
        animatedSettingsItem("notification_shade_opacity") {
            ListSpacingSlider(stringResource(R.string.notification_shade_opacity), preview.shadeOpacity, NotificationIndicatorStyle.DefaultShadeOpacity,
                0..100, index, groupSize, "notification_shade_opacity", onPreview = onPreviewOpacity, suffix = "%", enabled = settings.enabled) { value ->
                actions.updateSettings { it.copy(shortcutsFolders = it.shortcutsFolders.copy(
                    indicatorStyle = it.shortcutsFolders.indicatorStyle.copy(shadeOpacity = value))) }
                onPreviewOpacity(null)
            }
        }
        val blurSummary = when {
            !supportsRegionBlur -> R.string.notification_shade_blur_requires_android_17
            !blurAvailable -> R.string.settings_blur_unavailable
            else -> null
        }
        toggle("notification_shade_blur", R.string.notification_shade_blur, blurChecked,
            summary = blurSummary, enabled = supportsRegionBlur, defaultChecked = false) {
            copy(indicatorStyle = indicatorStyle.copy(blurShadeBackground = it))
        }
        if (showBlurSlider) {
            val blurIndex = next++
            animatedSettingsItem("notification_shade_blur_radius") {
                ListSpacingSlider(stringResource(R.string.settings_wallpaper_blur_amount), preview.shadeBlurRadius,
                    NotificationIndicatorStyle.DefaultShadeBlurRadius, NotificationIndicatorStyle.ShadeBlurRange,
                    blurIndex, groupSize, "notification_shade_blur_radius", onPreview = onPreviewBlur,
                    enabled = settings.enabled && blurAvailable) { value ->
                    actions.updateSettings { it.copy(shortcutsFolders = it.shortcutsFolders.copy(
                        indicatorStyle = it.shortcutsFolders.indicatorStyle.copy(shadeBlurRadius = value))) }
                    onPreviewBlur(null)
                }
            }
        }
    }
    toggle("popup_single_line_previews", R.string.popup_single_line_previews, settings.singleLineNotificationPreviews,
        R.string.popup_single_line_previews_summary) { copy(singleLineNotificationPreviews = it) }
    toggle("popup_multiple_app_previews", R.string.popup_multiple_app_previews, settings.multipleAppNotificationPreviews,
        R.string.popup_multiple_app_previews_summary) { copy(multipleAppNotificationPreviews = it) }
    toggle("notification_reduce_repeated_senders", R.string.notification_reduce_repeated_senders, settings.reduceRepeatedSenders) {
        copy(reduceRepeatedSenders = it)
    }
    toggle("notification_center_icons", R.string.notification_center_icons, settings.centerNotificationIcons) {
        copy(centerNotificationIcons = it)
    }
    toggle("notification_absolute_time", R.string.notification_absolute_time, settings.showAbsoluteNotificationTime) {
        copy(showAbsoluteNotificationTime = it)
    }
    toggle("notification_show_popup_button", R.string.notification_show_popup_button, settings.showNotificationPopupButton) {
        copy(showNotificationPopupButton = it)
    }
    toggle("notification_compact_arrow", R.string.notification_compact_arrow, settings.compactNotificationArrow,
        R.string.notification_compact_arrow_summary, enabled = settings.showNotificationPopupButton) { copy(compactNotificationArrow = it) }
    animatedSettingsItem("popups_heading") { SettingsHeading(stringResource(R.string.notification_popups_heading)) }
    next = 0
    toggle("notification_wider_details", R.string.notification_wider_details, settings.widerNotificationDetails,
        R.string.notification_wider_details_summary, count = 1) { copy(widerNotificationDetails = it) }
}

@Composable
private fun NotificationIndicatorButtons(selected: Set<NotificationIndicator>, count: Int, enabled: Boolean,
    onChange: (NotificationIndicator, Boolean) -> Unit) {
    SegmentedListItem(
        shapes = ListItemDefaults.segmentedShapes(0, count),
        colors = ListItemDefaults.segmentedColors(containerColor = MaterialTheme.colorScheme.surfaceBright),
        content = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.notification_indicators))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween)) {
                    NotificationIndicator.entries.forEachIndexed { index, indicator ->
                        val (drawable, label) = when (indicator) {
                            NotificationIndicator.Text -> R.drawable.ms_text_fields to R.string.notification_indicator_text
                            NotificationIndicator.Dot -> R.drawable.ms_app_badging to R.string.notification_indicator_dot
                            NotificationIndicator.Outline -> R.drawable.ms_circle to R.string.notification_indicator_outline
                            NotificationIndicator.Shade -> R.drawable.ms_edit_attributes to R.string.notification_indicator_shade
                        }
                        ToggleButton(checked = indicator in selected, onCheckedChange = { onChange(indicator, it) }, enabled = enabled,
                            shapes = connectedShapes(index, NotificationIndicator.entries.size), contentPadding = PaddingValues(0.dp),
                            modifier = Modifier.weight(1f).testTag("notification_indicator:${indicator.id}")) {
                            Icon(painterResource(drawable), contentDescription = stringResource(label))
                        }
                    }
                }
            }
        })
}

@Composable
private fun NotificationControls(tag: String, state: LazyListState, content: LazyListScope.() -> Unit) {
    LazyColumn(Modifier.fillMaxSize().clip(settingsPreviewControlsShape()).testTag(tag),
        state = state, contentPadding = PaddingValues(bottom = 96.dp + LocalSettingsBottomInset.current),
        verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap), content = content)
}

private fun LazyListScope.notificationHeading(location: NotificationTextLocation) = item(location.name) {
    SettingsHeading(stringResource(when (location) {
        NotificationTextLocation.AppList -> R.string.settings_favorites_app_list
        NotificationTextLocation.AppsInPopups -> R.string.notification_apps_in_popups
        NotificationTextLocation.Popup -> R.string.notification_popup_heading
    }))
}

@Composable
private fun NotificationColorsPane(list: ListAppearance, colors: FontColors, state: LazyListState, editing: NotificationTextField?,
    onOpen: (NotificationTextField) -> Unit, onColor: (IconColor?) -> Unit, onClose: () -> Unit,
    onOpacity: (NotificationTextField, Int, Boolean) -> Unit) {
    val spec = MaterialTheme.motionScheme.slowSpatialSpec<Rect>()
    val bounds = remember(spec) { BoundsTransform { _, _ -> spec } }
    val shape = ListItemDefaults.segmentedShapes(0, 1).shape
    SharedTransitionLayout(Modifier.fillMaxSize()) {
        AnimatedContent(editing, modifier = Modifier.fillMaxSize(),
            transitionSpec = { fadeIn(tween(200)) togetherWith fadeOut(tween(150)) }, label = "notificationColor") { active ->
            val visibility = this
            val colorModifier: @Composable (NotificationTextField) -> Modifier = { field ->
                Modifier.sharedBounds(rememberSharedContentState("notification_color:${field.name}"), visibility,
                    boundsTransform = bounds, clipInOverlayDuringTransition = OverlayClip(shape))
            }
            if (active != null) {
                IconDesignerColorPicker(stringResource(active.label), active.line(list).colorAt(active.location),
                    MaterialTheme.colorScheme.primary.toArgb(), default = null,
                    onChange = { if (editing == active) onColor(it) }, onClose = { if (editing == active) onClose() },
                    modifier = Modifier.padding(bottom = 16.dp).then(colorModifier(active)), fontColors = colors,
                    inheritedFontColor = active.location.defaultColor(active.body))
            } else NotificationControls("notification_color_controls", state) {
                NotificationTextLocation.entries.forEach { location ->
                    notificationHeading(location)
                    NotificationTextField.entries.filter { it.location == location }.forEachIndexed { index, field ->
                        val line = field.line(list)
                        item("color:${field.name}") {
                            val choice = line.colorAt(location) ?: location.defaultColor(field.body)
                            SettingsActionItem(stringResource(field.label), fontColorSummary(choice), index * 2, 4,
                                "notification_color:${field.name}", enabled = editing == null, modifier = colorModifier(field), trailing = {
                                    Surface(Modifier.size(24.dp), shape = MaterialTheme.shapes.small,
                                        color = line.displayColor(location, field.body)) {}
                                }) { onOpen(field) }
                        }
                        item("opacity:${field.name}") {
                            ListSpacingSlider(stringResource(if (field.body) R.string.notification_body_opacity else R.string.notification_title_opacity),
                                line.opacityAt(location), location.defaultOpacity, 0..100, index * 2 + 1, 4,
                                "notification_opacity:${field.name}", onPreview = { onOpacity(field, it, false) },
                                suffix = "%", enabled = editing == null, onCommit = { onOpacity(field, it, true) })
                        }
                    }
                }
            }
        }
    }
}
