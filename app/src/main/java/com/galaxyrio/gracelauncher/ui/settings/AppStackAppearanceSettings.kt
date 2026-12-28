@file:OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)

package com.galaxyrio.gracelauncher.ui.settings

import android.content.ComponentName
import android.os.Build
import androidx.activity.compose.BackHandler
import androidx.compose.animation.*
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.galaxyrio.gracelauncher.R
import com.galaxyrio.gracelauncher.data.*
import com.galaxyrio.gracelauncher.data.notifications.AppNotification
import com.galaxyrio.gracelauncher.ui.LauncherActions
import com.galaxyrio.gracelauncher.ui.LauncherUiState
import com.galaxyrio.gracelauncher.ui.components.*
import com.galaxyrio.gracelauncher.ui.theme.LocalLauncherAppearance
import com.galaxyrio.gracelauncher.ui.theme.rememberLauncherAppearance
import com.galaxyrio.gracelauncher.ui.theme.rememberWallpaperBlurAvailable
import org.json.JSONObject

private val StackDraftSaver = Saver<AppStackAppearance, String>(
    save = { it.json().toString() }, restore = { AppStackAppearance.decode(JSONObject(it)) })

@Composable
internal fun AppStackAppearanceSettings(uiState: LauncherUiState, actions: LauncherActions, onBack: () -> Unit) {
    val saved = uiState.settings.listAppearance.appStack
    var draft by rememberSaveable(saved, stateSaver = StackDraftSaver) { mutableStateOf(saved) }
    var choosingColor by rememberSaveable { mutableStateOf(false) }
    val enabled = LocalSettingsStorageState.current.canEdit
    val controls = rememberLazyListState()
    // Fork: settings search scrolls this to the row it opened (#36).
    SettingsSearchScroll(controls)
    val defaults = remember { AppStackAppearance() }
    fun save(change: (AppStackAppearance) -> AppStackAppearance) {
        if (!enabled) return
        draft = change(draft)
        actions.updateSettings { settings ->
            val list = settings.listAppearance
            settings.copy(listAppearance = list.copy(appStack = change(list.appStack)))
        }
    }
    fun closeColor() {
        val shade = draft.shade
        val custom = draft.customColor
        save { it.copy(shade = shade, customColor = custom) }
        choosingColor = false
    }
    BackHandler(choosingColor) { closeColor() }
    val title = stringResource(R.string.app_stack_appearance)
    val scene = rememberNotificationShadeBlur(uiState.settings.shortcutsFolders, visible = draft.blurBackground, stack = draft)
    Box(Modifier.fillMaxSize()) {
        NotificationShadeBlurSurface(scene, Modifier.matchParentSize())
        SettingsPreviewScaffold(uiState, title, "app_stack_appearance",
            onBack = { if (choosingColor) closeColor() else onBack() }) { padding ->
            BoxWithConstraints(Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding).imePadding()) {
                val previewHeight = (maxHeight - LocalSettingsBottomInset.current).coerceAtLeast(0.dp) * .45f
                Column(Modifier.fillMaxSize()) {
                    CompositionLocalProvider(LocalNotificationShadeBlur provides scene) {
                        AppStackPreview(uiState, draft, Modifier.fillMaxWidth().heightIn(max = previewHeight)
                            .verticalScroll(rememberScrollState()).padding(horizontal = uiState.settings.listAppearance.horizontalPadding, vertical = 8.dp))
                    }
                    val spec = MaterialTheme.motionScheme.slowSpatialSpec<Rect>()
                    val bounds = remember(spec) { BoundsTransform { _, _ -> spec } }
                    val shape = ListItemDefaults.segmentedShapes(0, 1).shape
                    SharedTransitionLayout(Modifier.fillMaxWidth().weight(1f).settingsPreviewScrim()
                        .padding(start = 16.dp, top = 16.dp, end = 16.dp).clipToBounds()) {
                        AnimatedContent(choosingColor, modifier = Modifier.fillMaxSize(),
                            transitionSpec = { fadeIn(tween(200)) togetherWith fadeOut(tween(150)) }, label = "stackShadePicker") { picker ->
                            val visibility = this
                            val hero: @Composable () -> Modifier = {
                                Modifier.sharedBounds(rememberSharedContentState("app_stack_shade"), visibility,
                                    boundsTransform = bounds, clipInOverlayDuringTransition = OverlayClip(shape))
                            }
                            if (picker) {
                                IconDesignerColorPicker(stringResource(R.string.app_stack_shade), IconColor(draft.customColor),
                                    MaterialTheme.colorScheme.primary.toArgb(), default = null,
                                    onChange = { color -> if (choosingColor && enabled) {
                                        draft = if (color == null) draft.copy(shade = defaults.shade)
                                            else draft.copy(shade = AppStackShade.Custom, customColor = color.argb)
                                    } }, onClose = { if (choosingColor) closeColor() },
                                    modifier = Modifier.padding(bottom = 16.dp).then(hero()), showFixedControls = draft.shade == AppStackShade.Custom,
                                    sourceChoices = {
                                        AppStackShadeChoices(draft.shade, enabled) { draft = draft.copy(shade = it) }
                                    })
                            } else AppStackControls(draft, controls, enabled && !choosingColor, hero,
                                onPreview = { draft = it }, save = ::save, onColor = { choosingColor = true })
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AppStackControls(draft: AppStackAppearance, controls: LazyListState, enabled: Boolean,
    colorModifier: @Composable () -> Modifier, onPreview: (AppStackAppearance) -> Unit,
    save: ((AppStackAppearance) -> AppStackAppearance) -> Unit, onColor: () -> Unit) {
    val defaults = remember { AppStackAppearance() }
    val supportsBlur = Build.VERSION.SDK_INT >= Build.VERSION_CODES.CINNAMON_BUN
    val blurAvailable = supportsBlur && rememberWallpaperBlurAvailable()
    LazyColumn(Modifier.fillMaxSize().clip(settingsPreviewControlsShape()).testTag("app_stack_appearance_controls"),
        state = controls, contentPadding = PaddingValues(bottom = 24.dp + LocalSettingsBottomInset.current),
        verticalArrangement = Arrangement.spacedBy(ListItemDefaults.SegmentedGap)) {
        val layoutCount = if (draft.inheritIconSize) 3 else 4
        item("layout") { SettingsHeading(stringResource(R.string.list_layout_heading)) }
        item("inherit") {
            SettingsToggleItem(stringResource(R.string.app_stack_inherit_size), null, draft.inheritIconSize,
                0, layoutCount, "app_stack_inherit_size", enabled = enabled, defaultChecked = true) { value -> save { it.copy(inheritIconSize = value) } }
        }
        if (!draft.inheritIconSize) animatedSettingsItem("size") {
            ListSpacingSlider(stringResource(R.string.icon_designer_icon_size), draft.iconSize, defaults.iconSize,
                IconDesign.IconSizeRange, 1, layoutCount, "app_stack_icon_size", suffix = "%", enabled = enabled,
                onPreview = { onPreview(draft.copy(iconSize = it)) }) { value -> save { it.copy(iconSize = value) } }
        }
        item("alignment") {
            DesignerSegment(layoutCount - 2, layoutCount, "app_stack_alignment") {
                Text(stringResource(R.string.grace_button_alignment))
                AppStackAlignmentButtons(draft.alignment, enabled) { value -> save { it.copy(alignment = value) } }
            }
        }
        item("full_width") {
            SettingsToggleItem(stringResource(R.string.app_stack_show_full_width), null, draft.showFullWidth,
                layoutCount - 1, layoutCount, "app_stack_show_full_width", enabled = enabled, defaultChecked = defaults.showFullWidth) { value ->
                save { it.copy(showFullWidth = value) }
            }
        }
        item("background") { SettingsHeading(stringResource(R.string.popup_widget_background)) }
        val showBlurRadius = supportsBlur && draft.blurBackground
        val shadeCount = if (showBlurRadius) 4 else 3
        item("shade") {
            SettingsActionItem(stringResource(R.string.app_stack_shade), draft.shade.label(), 0, shadeCount,
                "app_stack_shade", enabled = enabled, modifier = colorModifier(), trailing = {
                    Surface(Modifier.size(24.dp), shape = MaterialTheme.shapes.small, color = draft.shadeColor()) {}
                }, onClick = onColor)
        }
        item("opacity") {
            ListSpacingSlider(stringResource(R.string.notification_shade_opacity), draft.shadeOpacity, defaults.shadeOpacity,
                0..100, 1, shadeCount, "app_stack_opacity", suffix = "%", enabled = enabled,
                onPreview = { onPreview(draft.copy(shadeOpacity = it)) }) { value -> save { it.copy(shadeOpacity = value) } }
        }
        item("blur") {
            val summary = when {
                !supportsBlur -> stringResource(R.string.notification_shade_blur_requires_android_17)
                !blurAvailable -> stringResource(R.string.settings_blur_unavailable)
                else -> null
            }
            SettingsToggleItem(stringResource(R.string.notification_shade_blur), summary, showBlurRadius, 2, shadeCount,
                "app_stack_blur", enabled = enabled && supportsBlur, defaultChecked = defaults.blurBackground) { value ->
                save { it.copy(blurBackground = value) }
            }
        }
        if (showBlurRadius) animatedSettingsItem("blur_radius") {
            ListSpacingSlider(stringResource(R.string.settings_wallpaper_blur_amount), draft.blurRadius, defaults.blurRadius,
                NotificationIndicatorStyle.ShadeBlurRange, 3, shadeCount, "app_stack_blur_radius", enabled = enabled && blurAvailable,
                onPreview = { onPreview(draft.copy(blurRadius = it)) }) { value -> save { it.copy(blurRadius = value) } }
        }
        item("notifications") { SettingsHeading(stringResource(R.string.popup_notifications_heading)) }
        item("dot") {
            SettingsToggleItem(stringResource(R.string.app_stack_show_dot), null, draft.showDot,
                0, if (draft.showDot) 2 else 1, "app_stack_show_dot", enabled = enabled, defaultChecked = defaults.showDot) { value ->
                save { it.copy(showDot = value) }
            }
        }
        if (draft.showDot) animatedSettingsItem("count") {
            SettingsToggleItem(stringResource(R.string.notification_dot_show_count), null, draft.showCount,
                1, 2, "app_stack_show_count", enabled = enabled, defaultChecked = defaults.showCount) { value -> save { it.copy(showCount = value) } }
        }
    }
}

@Composable
private fun AppStackAlignmentButtons(value: AppStackAlignment, enabled: Boolean, onSelect: (AppStackAlignment) -> Unit) {
    Row(Modifier.fillMaxWidth().selectableGroup().padding(top = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween)) {
        AppStackAlignment.entries.forEachIndexed { index, option ->
            val (icon, label) = when (option) {
                AppStackAlignment.Left -> R.drawable.ms_horizontal_align_left to R.string.grace_button_align_left
                AppStackAlignment.Right -> R.drawable.ms_horizontal_align_right to R.string.grace_button_align_right
                AppStackAlignment.Center -> R.drawable.ms_horizontal_align_center to R.string.grace_button_align_center
                AppStackAlignment.Justify -> R.drawable.ms_align_justify_space_even to R.string.app_stack_justify
            }
            ToggleButton(checked = value == option, onCheckedChange = { onSelect(option) }, enabled = enabled,
                shapes = connectedShapes(index, AppStackAlignment.entries.size), contentPadding = PaddingValues(0.dp),
                modifier = Modifier.weight(1f).testTag("app_stack_align:${option.name}").semantics {
                    selected = value == option
                    role = Role.RadioButton
                }) { Icon(painterResource(icon), stringResource(label)) }
        }
    }
}

@Composable
private fun AppStackShade.label(): String = stringResource(when (this) {
    AppStackShade.Dark -> R.string.settings_dark_mode
    AppStackShade.Light -> R.string.settings_light_mode
    AppStackShade.System -> R.string.settings_follow_system
    AppStackShade.Wallpaper -> R.string.app_stack_follow_wallpaper
    AppStackShade.Theme -> R.string.icon_designer_theme_color
    AppStackShade.Custom -> R.string.icon_designer_custom_color
})

@Composable
private fun AppStackShadeChoices(value: AppStackShade, enabled: Boolean, onSelect: (AppStackShade) -> Unit) {
    AppStackShade.entries.chunked(3).forEach { row ->
        DesignerConnectedChoices(row, value, enabled, "app_stack_shade_source", { it.label() }, topPadding = 0.dp, onSelect = onSelect)
    }
}

@Composable
private fun AppStackPreview(uiState: LauncherUiState, style: AppStackAppearance, modifier: Modifier) {
    val sources = rememberPreviewApps(uiState)
    val listSize = uiState.settings.iconDesign?.design?.iconSize ?: 100
    val appearance = rememberLauncherAppearance(uiState.textMode, uiState.themedIcons, listSize)
    val title = stringResource(R.string.app_stack_appearance)
    BoxWithConstraints(modifier.testTag("app_stack_preview")) {
        val columns = appStackColumns(maxWidth.value, LauncherRowIconSize.value)
        val iconSize = LauncherRowIconSize.value * style.iconPercent(listSize) / 100f
        val shortCount = (appStackColumns(maxWidth.value, iconSize) - 1).coerceIn(1, 3)
        // A short stack shows the width setting alongside the existing expandable example.
        val sample = remember(sources, columns, shortCount, title, uiState.settings.shortcutsFolders) {
            val apps = List(shortCount + columns + 2) { index ->
                sources[index % sources.size].copy(componentName = ComponentName("stack.preview.app$index", "Sample"))
            }
            val keys = apps.map(LauncherApp::key)
            val short = LauncherFolder("stack-preview-short", title, keys.take(shortCount), FolderPlacement.None, isAppStack = true)
            val stack = LauncherFolder("stack-preview", title, keys.drop(shortCount), FolderPlacement.None, isAppStack = true)
            val first = apps.first()
            val note = AppNotification("stack-preview", first.packageName, "", "", 0L, 0L, false, false, badgeCount = 17)
            LauncherUiState(apps = apps, folders = listOf(short, stack), notifications = mapOf(first.packageName to listOf(note)),
                settings = LauncherSettings(shortcutsFolders = uiState.settings.shortcutsFolders.copy(
                    enabled = true, normalNotifications = NotificationDisplay.Normal)))
        }
        val expansion = remember { AppStackExpansion().apply { expand(AppStackSurface.Home, sample.folders.last().key) } }
        CompositionLocalProvider(LocalLauncherAppearance provides appearance, LocalLauncherInputEnabled provides true,
            LocalPopupGestureSettings provides sample.settings.shortcutsFolders, LocalAppTransitions provides null) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                sample.folders.forEach { stack ->
                    AppStack(stack, sample, onLaunch = { _, _ -> }, onDetails = {}, onEdit = {}, style = style, expansion = expansion)
                }
            }
        }
    }
}
