package com.galaxyrio.gracelauncher.ui.settings

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.galaxyrio.gracelauncher.R
import com.galaxyrio.gracelauncher.data.NotificationDisplay
import com.galaxyrio.gracelauncher.data.PopupGesture
import com.galaxyrio.gracelauncher.data.PopupGestureAction
import com.galaxyrio.gracelauncher.data.PopupGestureActions
import com.galaxyrio.gracelauncher.data.PopupGestureScope
import com.galaxyrio.gracelauncher.data.ShortcutsFoldersSettings
import com.galaxyrio.gracelauncher.ui.LauncherActions
import com.galaxyrio.gracelauncher.ui.LauncherUiState
import com.galaxyrio.gracelauncher.ui.components.LauncherIcon
import com.galaxyrio.gracelauncher.ui.components.LauncherSymbol

@Composable
internal fun ShortcutsFoldersSettingsScreen(uiState: LauncherUiState, actions: LauncherActions, onBack: () -> Unit,
    navigate: (SettingsPage) -> Unit) {
    val settings = uiState.settings.shortcutsFolders
    var requestAccess by rememberSaveable { mutableStateOf(false) }

    SettingsScaffold(stringResource(R.string.popups_title), "shortcuts_folders_settings", onBack) { padding ->
        SettingsList(padding) {
            animatedSettingsItem("shortcuts_folders_enabled") {
                SettingsFeatureBanner(stringResource(R.string.shortcuts_folders_enable), settings.enabled, "shortcuts_folders_enabled") { value ->
                    actions.updateSettings { it.copy(shortcutsFolders = it.shortcutsFolders.copy(enabled = value)) }
                }
            }
            if (!uiState.media.hasAccess) animatedSettingsItem("notifications_access") {
                Column {
                    SettingsActionItem(stringResource(R.string.notification_allow), stringResource(R.string.media_access_required),
                        0, 1, "notifications_access", leading = { LauncherIcon(LauncherSymbol.Notifications) }) { requestAccess = true }
                    Spacer(Modifier.height(12.dp))
                }
            }
            animatedSettingsItem("notifications_heading") { SettingsHeading(stringResource(R.string.popup_notifications_heading)) }
            animatedSettingsItem("popup_notifications") {
                SettingsActionItem(stringResource(R.string.settings_popup_notifications),
                    stringResource(if (settings.enabled) R.string.settings_popup_notifications_summary
                        else R.string.settings_popup_notifications_disabled),
                    0, 2, "settings_popup_notifications", enabled = settings.enabled) {
                    navigate(SettingsPage.PopupNotifications)
                }
            }
            animatedSettingsItem("notification_appearance") {
                SettingsActionItem(stringResource(R.string.settings_popup_appearance), stringResource(R.string.settings_popup_appearance_summary),
                    1, 2, "settings_notification_appearance") { navigate(SettingsPage.NotificationAppearance) }
            }
            animatedSettingsItem("popup_gestures_heading") { SettingsHeading(stringResource(R.string.popup_gestures_heading)) }
            animatedSettingsItem("open_list_gesture") {
                SettingsActionItem(stringResource(R.string.popup_list_gesture), null, 0, 3, "open_list_gesture") {
                    navigate(SettingsPage.ListPopupGestures)
                }
            }
            animatedSettingsItem("open_inside_popup_gesture") {
                SettingsActionItem(stringResource(R.string.popup_inside_gesture), null, 1, 3, "open_inside_popup_gesture") {
                    navigate(SettingsPage.InsidePopupGestures)
                }
            }
            animatedSettingsItem("open_app_stack_gesture") {
                SettingsActionItem(stringResource(R.string.app_stack_gestures), null, 2, 3, "open_app_stack_gesture") {
                    navigate(SettingsPage.AppStackGestures)
                }
            }
            animatedSettingsItem("popup_advanced_heading") { SettingsHeading(stringResource(R.string.settings_advanced)) }
            animatedSettingsItem("popup_swipe") {
                SettingsActionItem(stringResource(R.string.settings_popup_swipe), stringResource(R.string.settings_popup_swipe_summary),
                    0, 2, "lab_open_popup") { navigate(SettingsPage.LabPopup) }
            }
            animatedSettingsItem("popup_dismiss") {
                SettingsActionItem(stringResource(R.string.lab_swipe_dismiss), stringResource(R.string.settings_dismiss_summary),
                    1, 2, "lab_open_dismiss") { navigate(SettingsPage.LabDismiss) }
            }
        }
    }
    if (requestAccess) AlertDialog(
        onDismissRequest = { requestAccess = false },
        title = { Text(stringResource(R.string.notification_allow)) },
        text = { Text(stringResource(R.string.media_access_explanation)) },
        confirmButton = {
            TextButton(onClick = { requestAccess = false; actions.requestMediaAccess() }, modifier = Modifier.testTag("media_access_continue")) {
                Text(stringResource(R.string.media_open_settings))
            }
        },
        dismissButton = {
            TextButton(onClick = { requestAccess = false }) { Text(stringResource(R.string.settings_cancel)) }
        },
    )
}

@Composable
internal fun PopupNotificationsSettings(uiState: LauncherUiState, actions: LauncherActions, onBack: () -> Unit) {
    val settings = uiState.settings.shortcutsFolders
    fun update(change: (ShortcutsFoldersSettings) -> ShortcutsFoldersSettings) =
        actions.updateSettings { it.copy(shortcutsFolders = change(it.shortcutsFolders)) }

    SettingsScaffold(stringResource(R.string.settings_popup_notifications), "popup_notifications_settings", onBack) { padding ->
        SettingsList(padding) {
            animatedSettingsItem("popup_silent") {
                NotificationDisplayItem(stringResource(R.string.popup_silent_notifications),
                    settings.silentNotifications, settings.enabled, 0, 7, "popup_silent") { mode ->
                    update { it.copy(silentNotifications = mode) }
                }
            }
            animatedSettingsItem("popup_normal") {
                NotificationDisplayItem(stringResource(R.string.popup_normal_notifications),
                    settings.normalNotifications, settings.enabled, 1, 7, "popup_normal") { mode ->
                    update { it.copy(normalNotifications = mode) }
                }
            }
            animatedSettingsItem("popup_notification_actions") {
                SettingsToggleItem(stringResource(R.string.popup_notification_actions), null,
                    settings.notificationActions, 2, 7, "popup_notification_actions", enabled = settings.enabled) { value ->
                    update { it.copy(notificationActions = value) }
                }
            }
            animatedSettingsItem("popup_notification_direct_reply") {
                SettingsToggleItem(stringResource(R.string.popup_notification_direct_reply), null,
                    settings.notificationDirectReply, 3, 7, "popup_notification_direct_reply", enabled = settings.enabled) { value ->
                    update { it.copy(notificationDirectReply = value) }
                }
            }
            animatedSettingsItem("popup_notification_suggested_replies") {
                SettingsToggleItem(stringResource(R.string.popup_notification_suggested_replies), null,
                    settings.notificationSuggestedReplies, 4, 7, "popup_notification_suggested_replies", enabled = settings.enabled) { value ->
                    update { it.copy(notificationSuggestedReplies = value) }
                }
            }
            animatedSettingsItem("popup_notification_progress") {
                SettingsToggleItem(stringResource(R.string.popup_notification_progress), null,
                    settings.notificationProgress, 5, 7, "popup_notification_progress", enabled = settings.enabled) { value ->
                    update { it.copy(notificationProgress = value) }
                }
            }
            animatedSettingsItem("popup_hide_during_dnd") {
                SettingsToggleItem(stringResource(R.string.popup_hide_during_dnd), stringResource(R.string.popup_hide_during_dnd_summary),
                    settings.hideDuringDnd, 6, 7, "popup_hide_during_dnd", enabled = settings.enabled) { value ->
                    update { it.copy(hideDuringDnd = value) }
                }
            }
        }
    }
}

@Composable
internal fun PopupGestureSettingsScreen(uiState: LauncherUiState, actions: LauncherActions, onBack: () -> Unit,
    scope: PopupGestureScope) {
    val settings = uiState.settings.shortcutsFolders
    val title = when (scope) {
        PopupGestureScope.List -> R.string.popup_list_gesture
        PopupGestureScope.InsidePopup -> R.string.popup_inside_gesture
        PopupGestureScope.AppStack -> R.string.app_stack_gestures
    }
    fun update(gesture: PopupGesture, change: (PopupGestureActions) -> PopupGestureActions) = actions.updateSettings {
        val current = it.shortcutsFolders
        it.copy(shortcutsFolders = current.withGesture(gesture, change(current.gesture(gesture, scope)), scope))
    }
    SettingsScaffold(stringResource(title), "popup_gestures_${scope.name}", onBack) { padding ->
        SettingsList(padding) {
            scope.gestures.forEach { gesture ->
                animatedSettingsItem("popup_gesture:${gesture.id}") {
                    val options = settings.gesture(gesture, scope).normalized()
                    val order = if (scope == PopupGestureScope.InsidePopup) options.order
                        else options.order - PopupGestureAction.DismissNotification
                    // The list height is fixed, so follow the confirm row's real height when text wraps or scales.
                    val density = LocalDensity.current
                    var confirmHeight by remember { mutableStateOf(80.dp) }
                    val showConfirm = PopupGestureAction.DismissAllNotifications in options.selected
                    val confirmSpace by animateDpAsState(if (showConfirm) confirmHeight else 0.dp,
                        MaterialTheme.motionScheme.defaultSpatialSpec(), label = "dismissConfirmationHeight")
                    Column {
                        Text(stringResource(when (gesture) {
                            PopupGesture.SwipeLeft -> R.string.grace_button_swipe_left
                            PopupGesture.SwipeRight -> R.string.grace_button_swipe_right
                            PopupGesture.DoubleTap -> R.string.grace_button_double_tap
                        }), Modifier.padding(start = 4.dp, top = 16.dp, bottom = 8.dp), style = MaterialTheme.typography.titleMedium)
                        ClockFieldOrder(order, options.selected, LocalSettingsStorageState.current.canEdit,
                            uiState.settings.allowHapticFeedback, "popup_gesture_${gesture.id}",
                            label = { action -> stringResource(when (action) {
                                PopupGestureAction.OpenPopup -> R.string.popup_action_open
                                PopupGestureAction.OpenFirstItem -> R.string.popup_action_first_item
                                PopupGestureAction.OpenFirstNotification -> R.string.popup_action_first_notification
                                PopupGestureAction.DismissFirstNotification -> R.string.popup_action_dismiss_first
                                PopupGestureAction.DismissAllNotifications -> R.string.popup_action_dismiss_all
                                PopupGestureAction.DismissNotification -> R.string.popup_action_dismiss_notification
                            }) },
                            onSelect = { action, checked -> update(gesture) { value ->
                                value.copy(selected = if (checked) value.selected + action else value.selected - action)
                            } },
                            onReorder = { order -> update(gesture) { it.copy(order = order) } },
                            modifier = Modifier.height(64.dp * order.size + 2.dp * (order.size - 1) + confirmSpace),
                            containerColor = MaterialTheme.colorScheme.surfaceBright,
                            fieldSupportingContent = { action ->
                                if (action == PopupGestureAction.DismissAllNotifications) AnimatedVisibility(showConfirm) {
                                    Box(Modifier.heightIn(min = 80.dp).onSizeChanged { confirmHeight = with(density) { it.height.toDp() } }
                                        .padding(start = 40.dp, end = 8.dp),
                                        contentAlignment = androidx.compose.ui.Alignment.Center) {
                                        SettingsToggleItem(stringResource(R.string.popup_confirm_multiple_apps), null,
                                            options.confirmDismissAll, 0, 1, "popup_confirm_multiple_apps_${gesture.id}") { confirm ->
                                            update(gesture) { it.copy(confirmDismissAll = confirm) }
                                        }
                                    }
                                }
                            })
                        if (gesture == PopupGesture.DoubleTap) AnimatedVisibility(options.selected.isNotEmpty()) {
                            Text(stringResource(R.string.popup_double_tap_delay),
                                Modifier.padding(horizontal = 4.dp, vertical = 8.dp).testTag("popup_double_tap_delay"),
                                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }
    }
}

@Composable
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
private fun NotificationDisplayItem(title: String, selected: NotificationDisplay, enabled: Boolean,
    index: Int, count: Int, tag: String, onSelect: (NotificationDisplay) -> Unit) {
    val canEdit = enabled && LocalSettingsStorageState.current.canEdit
    val highlight = rememberSearchHighlight(title)
    SegmentedListItem(
        shapes = ListItemDefaults.segmentedShapes(index, count),
        colors = ListItemDefaults.segmentedColors(containerColor = highlight.containerColor(MaterialTheme.colorScheme.surfaceBright)),
        enabled = canEdit,
        modifier = highlight.modifier.testTag(tag),
        content = {
            Column(Modifier.padding(vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(title)
                // M3 connected buttons have asymmetric end shapes and animate to
                // the checked shape, rather than sharing a segmented outline.
                Row(
                    Modifier.fillMaxWidth().height(IntrinsicSize.Min).selectableGroup(),
                    horizontalArrangement = Arrangement.spacedBy(ButtonGroupDefaults.ConnectedSpaceBetween),
                ) {
                    NotificationDisplay.entries.forEachIndexed { buttonIndex, mode ->
                        ToggleButton(
                            checked = selected == mode,
                            onCheckedChange = { onSelect(mode) },
                            enabled = canEdit,
                            shapes = when (buttonIndex) {
                                0 -> ButtonGroupDefaults.connectedLeadingButtonShapes()
                                NotificationDisplay.entries.lastIndex -> ButtonGroupDefaults.connectedTrailingButtonShapes()
                                else -> ButtonGroupDefaults.connectedMiddleButtonShapes()
                            },
                            modifier = Modifier.weight(1f).fillMaxHeight().heightIn(min = 48.dp)
                                .testTag("$tag:${mode.id}").semantics { role = Role.RadioButton },
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp),
                        ) {
                            Text(stringResource(when (mode) {
                                NotificationDisplay.Normal -> R.string.popup_notification_normal
                                NotificationDisplay.ExpandedOnly -> R.string.popup_notification_expanded
                                NotificationDisplay.Hidden -> R.string.popup_notification_hidden
                            }), style = MaterialTheme.typography.labelMedium, textAlign = TextAlign.Center)
                        }
                    }
                }
            }
        },
    )
}
