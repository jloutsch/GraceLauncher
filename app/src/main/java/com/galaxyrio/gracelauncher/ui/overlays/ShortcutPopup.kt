package com.galaxyrio.gracelauncher.ui.overlays

import androidx.compose.animation.core.Animatable
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import com.galaxyrio.gracelauncher.ui.components.LocalLauncherInputEnabled
import com.galaxyrio.gracelauncher.data.PopupGesture
import com.galaxyrio.gracelauncher.data.PopupGestureScope
import com.galaxyrio.gracelauncher.ui.performPopupGesture
import com.galaxyrio.gracelauncher.ui.popupGestureScope
import com.galaxyrio.gracelauncher.ui.resolvePopupGesture
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import com.galaxyrio.gracelauncher.ui.theme.FontShadowText as Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.dismiss
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import androidx.compose.ui.zIndex
import com.galaxyrio.gracelauncher.R
import com.galaxyrio.gracelauncher.data.HomeLayout
import com.galaxyrio.gracelauncher.data.LauncherApp
import com.galaxyrio.gracelauncher.data.LauncherFolder
import com.galaxyrio.gracelauncher.data.PrivateSpaceFolderId
import com.galaxyrio.gracelauncher.data.ShortcutResult
import com.galaxyrio.gracelauncher.data.ShortcutStatus
import com.galaxyrio.gracelauncher.data.notifications.AppNotification
import com.galaxyrio.gracelauncher.ui.LauncherActions
import com.galaxyrio.gracelauncher.ui.LauncherUiState
import com.galaxyrio.gracelauncher.ui.components.AppStack
import com.galaxyrio.gracelauncher.ui.components.AppStackSurface
import com.galaxyrio.gracelauncher.ui.components.AppRowGestures
import com.galaxyrio.gracelauncher.ui.components.DesktopLayout
import com.galaxyrio.gracelauncher.ui.components.LocalAppStackExpansion
import com.galaxyrio.gracelauncher.ui.components.LocalListAppearance
import com.galaxyrio.gracelauncher.ui.components.LauncherIcon
import com.galaxyrio.gracelauncher.ui.components.LauncherLayout
import com.galaxyrio.gracelauncher.ui.components.LauncherSymbol
import kotlin.math.roundToInt
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.launch
import kotlinx.coroutines.isActive

// Only launcher popups have a source column. Standalone panels and settings previews stay centered.
internal val LocalPopupDesktopLayout = staticCompositionLocalOf { DesktopLayout.Compact }

@Stable
class ShortcutRevealState(expanded: Boolean = true, dragging: Boolean = false, val animationsEnabled: Boolean = true,
    /** Window y for the panel's top edge, so a folder opened from a pop-up lines up with it; null centres on the anchor. */
    val alignTop: Float? = null) {
    var dragging by mutableStateOf(dragging)
    var expanded by mutableStateOf(expanded)
    /** Where this panel's top edge was last placed, in window coordinates. Layout output, not state. */
    var placedTop: Float? = null

    fun requestDismiss() {
        dragging = false
        expanded = false
    }
}

/** Folders differ only in their owner and initial contents, not their popup UI. */
@Composable
fun FolderPopup(
    folder: LauncherFolder, apps: List<LauncherApp>, anchor: Rect, onDismiss: () -> Unit,
    onLaunchApp: (LauncherApp, Rect) -> Unit, onEdit: (() -> Unit)?,
    reveal: ShortcutRevealState = remember { ShortcutRevealState() },
    uiState: LauncherUiState = LauncherUiState(apps = apps, folders = listOf(folder)),
    actions: LauncherActions = LauncherActions(), onDetails: (LauncherApp) -> Unit = {},
    showNames: Boolean = true,
    onOpenAppPopup: ((LauncherApp, Rect) -> Unit)? = null,
    onBack: (() -> Unit)? = null,
) = ShortcutPopup(
    app = uiState.folderItem(folder), anchor = anchor, hasAccess = uiState.hasShortcutAccess,
    actions = actions, onLaunchApp = {}, onDismiss = onDismiss, reveal = reveal,
    uiState = uiState, onEdit = onEdit, onDetails = onDetails, onLaunchItem = onLaunchApp,
    showNames = showNames, onOpenAppPopup = onOpenAppPopup, onBack = onBack,
)

/** Same-window overlay: adding a popup window during DOWN would cancel the row's drag. */
@Composable
fun ShortcutPopup(
    app: LauncherApp,
    anchor: Rect,
    hasAccess: Boolean,
    actions: LauncherActions,
    onLaunchApp: () -> Unit,
    onDismiss: () -> Unit,
    reveal: ShortcutRevealState = remember { ShortcutRevealState() },
    notifications: List<AppNotification> = emptyList(),
    uiState: LauncherUiState = LauncherUiState(),
    onEdit: (() -> Unit)? = {},
    onDetails: (LauncherApp) -> Unit = {},
    showNames: Boolean = true,
    onOpenAppPopup: ((LauncherApp, Rect) -> Unit)? = null,
    onLaunchItem: (LauncherApp, Rect) -> Unit = { item, bounds ->
        item.shortcut?.let { actions.launchShortcutAt?.invoke(it, bounds) ?: actions.launchShortcut(it) }
    },
    /** Fork: shown as a back arrow in the header of a folder opened from another pop-up. */
    onBack: (() -> Unit)? = null,
) = key(app.key, reveal) {
    val isFolder = app.folderId != null
    val isPrivateFolder = app.folderId == PrivateSpaceFolderId
    val gestureScope = rememberCoroutineScope()
    val gestureLock = remember { Mutex() }
    val stackExpansion = LocalAppStackExpansion.current
    val gesturesEnabled = LocalLauncherInputEnabled.current && reveal.expanded && !reveal.dragging
    val inputEnabled by rememberUpdatedState(gesturesEnabled)
    val latestState by rememberUpdatedState(uiState)
    val launch by rememberUpdatedState(onLaunchItem)
    val openAppPopup by rememberUpdatedState(onOpenAppPopup)
    val dismiss by rememberUpdatedState(onDismiss)
    val latestActions by rememberUpdatedState(actions)
    var confirmation by remember { mutableStateOf<Pair<Int, CompletableDeferred<Boolean>>?>(null) }
    confirmation?.let { (count, answer) ->
        DismissNotificationsDialog(count, onConfirm = { answer.complete(true) }, onDismiss = { answer.complete(false) })
    }
    fun canOpenChild(item: LauncherApp) = item.key != app.key && item.shortcut == null &&
        (item.folderId != null || (openAppPopup != null && latestState.settings.shortcutsFolders.enabled))
    fun openChild(item: LauncherApp, bounds: Rect): Boolean {
        if (!canOpenChild(item)) return false
        if (item.folderId != null) launch(item, bounds) else openAppPopup?.invoke(item, bounds)
        return true
    }
    fun launchItem(item: LauncherApp, bounds: Rect): Boolean {
        launch(item, bounds)
        if (!isPrivateFolder && item.folderId == null) dismiss()
        return true
    }
    fun resolve(item: LauncherApp, gesture: PopupGesture, note: AppNotification? = null) =
        uiState.resolvePopupGesture(item, gesture, note, item.popupGestureScope(PopupGestureScope.InsidePopup),
            canOpenPopup = canOpenChild(item), cachedShortcuts = actions.cachedShortcuts)

    suspend fun perform(item: LauncherApp, gesture: PopupGesture, bounds: Rect, note: AppNotification? = null): Boolean {
        if (!gestureLock.tryLock()) return false
        stackExpansion?.collapse()
        try {
            return performPopupGesture(item, gesture, note, state = { latestState }, actions = { latestActions },
                canContinue = { inputEnabled && gestureScope.isActive && reveal.expanded && !reveal.dragging },
                openPopup = { openChild(it, bounds) }, launchItem = { launchItem(it, bounds) },
                confirmDismiss = { found ->
                    val answer = CompletableDeferred<Boolean>()
                    confirmation = found.size to answer
                    try { answer.await() } finally { confirmation = null }
                }, scope = item.popupGestureScope(PopupGestureScope.InsidePopup), canOpenPopup = canOpenChild(item),
                onNotificationOpened = { dismiss() })
        } finally {
            gestureLock.unlock()
        }
    }
    var retry by remember { mutableIntStateOf(0) }
    val loadShortcuts by rememberUpdatedState(actions.shortcuts)
    val initialResult = remember(app.key, hasAccess) {
        if (isFolder) ShortcutResult(ShortcutStatus.Ready) else actions.cachedShortcuts(app) ?: ShortcutResult(ShortcutStatus.Loading)
    }
    val result by produceState(initialResult, app, hasAccess, retry, uiState.itemRevision, uiState.settings) {
        // Keep cached content while refreshing; never insert a progress indicator.
        if (!isFolder) value = loadShortcuts(app)
    }
    val shortcuts = result.asApps(app).map { uiState.findItem(it.key) ?: it }
    val customItems = uiState.popups[app.key]
    val entries = uiState.popupItems(app, shortcuts)
    val list = rememberLazyListState()
    var editingWidget by remember(app.key) { mutableStateOf<String?>(null) }
    var resizingWidget by remember(app.key) { mutableStateOf(false) }
    var widgetDragMoved by remember(app.key) { mutableStateOf(false) }
    val drafts = remember(app.key) { mutableStateMapOf<String, HomeLayout>() }
    val updateWidget: (String, HomeLayout, Boolean) -> Unit = { key, layout, save ->
        drafts[key] = layout
        if (save) actions.updatePopup(app, shortcuts) { current ->
            current.map { if (it.key == key && it.widget != null) it.copy(widget = layout) else it }
        }
    }
    val saveWidget by rememberUpdatedState(updateWidget)
    val saveOrder by rememberUpdatedState<(List<String>) -> Unit>({ keys ->
        actions.updatePopup(app, shortcuts) { current ->
            val byKey = current.associateBy { it.key }
            keys.mapNotNull(byKey::get) + current.filterNot { it.key in keys }
        }
    })
    val haptics by rememberUpdatedState(LocalHapticFeedback.current)
    val reorder = remember(app.key, list) {
        FavoritesReorderState(list, entries.map { it.key }, { saveOrder(it) }) {
            haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        }
    }
    LaunchedEffect(entries) {
        reorder.synchronize(entries.map { it.key })
        drafts.keys.toList().forEach { key ->
            if (entries.none { it.key == key } || entries.firstOrNull { it.key == key }?.widget == drafts[key]) drafts.remove(key)
        }
        if (entries.none { it.key == editingWidget && it.widget != null }) editingWidget = null
    }
    val density = LocalDensity.current
    LaunchedEffect(reorder.draggingKey, density) {
        if (reorder.draggingKey == null) return@LaunchedEffect
        val edge = with(density) { 48.dp.toPx() }
        val speed = with(density) { 480.dp.toPx() }
        var previous = withFrameNanos { it }
        while (isActive && reorder.draggingKey != null) {
            val frame = withFrameNanos { it }
            if (widgetDragMoved) reorder.autoScroll(edge, speed * ((frame - previous) / 1_000_000_000f).coerceIn(0f, .032f))
            previous = frame
        }
    }
    val finishEditing = {
        editingWidget?.let { key -> drafts[key]?.let { saveWidget(key, it, true) } }
        editingWidget = null
    }
    BackHandler {
        // Fork: a folder opened from another pop-up steps back to it instead of closing.
        if (editingWidget != null) finishEditing() else onBack?.invoke() ?: reveal.requestDismiss()
    }
    val selectedLayout = editingWidget?.let { key -> drafts[key] ?: entries.firstOrNull { it.key == key }?.widget }
    var editingControlsHeight by remember { mutableStateOf(0.dp) }
    val entriesByKey = entries.associateBy { it.key }
    SwipeRevealPanel(
        anchor = anchor,
        reveal = reveal,
        panelTag = if (isFolder) "folder_popup" else "shortcut_popup",
        title = if (isFolder) app.label else stringResource(R.string.app_shortcuts),
        onDismiss = onDismiss,
        edgeToEdgeContent = true,
    ) { maxListHeight ->
        if (selectedLayout != null) Box(Modifier.onSizeChanged { editingControlsHeight = with(density) { it.height.toDp() } }) {
            PopupWidgetControls(selectedLayout,
            onChange = { layout, save -> editingWidget?.let { updateWidget(it, layout, save) } },
            onDone = finishEditing, onDelete = {
                editingWidget?.let { key ->
                    drafts.remove(key)
                    editingWidget = null
                    actions.updatePopup(app, shortcuts) { current -> current.filterNot { it.key == key } }
                }
            })
        }
        else {
        Row(
            Modifier.fillMaxWidth().padding(horizontal = 6.dp)
                .heightIn(min = 48.dp)
                .testTag("shortcut_header")
                .clip(RoundedCornerShape(16.dp))
                .combinedClickable(enabled = !isFolder || onEdit != null,
                    onLongClick = { onDetails(app) }, onClick = { if (isFolder) onDetails(app) else onLaunchApp() })
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            // Fork: a folder opened from another pop-up can step back to it.
            if (onBack != null) Box(Modifier.size(36.dp).clip(CircleShape).clickable(onClick = onBack).testTag("folder_back"),
                contentAlignment = Alignment.Center) {
                Icon(painterResource(R.drawable.ms_arrow_back), stringResource(R.string.settings_back), Modifier.size(20.dp))
            }
            else LauncherIcon(LauncherSymbol.Outbound, Modifier.size(19.dp))
            Spacer(Modifier.width(if (onBack != null) 4.dp else 10.dp))
            Text(app.label, Modifier.weight(1f), fontWeight = FontWeight.SemiBold, fontSize = 17.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        }
        LazyColumn(Modifier.heightIn(max = (maxListHeight - if (selectedLayout != null) editingControlsHeight else 0.dp)
            .coerceAtLeast(48.dp)).testTag(if (isFolder) "folder_members" else "shortcut_list"),
            state = list, userScrollEnabled = reorder.draggingKey == null && !resizingWidget) {
            items(notifications, key = { "notification:${it.key}" }) { notification ->
                NotificationPopupItem(
                    app, notification,
                    onOpen = { if (actions.openNotification(notification.key, notification.revision)) onDismiss() },
                    onDismiss = { actions.dismissNotification(notification.key, notification.revision) },
                    modifier = Modifier.animateItem().padding(horizontal = 6.dp),
                    gesturesEnabled = gesturesEnabled,
                    resolveGesture = { resolve(app, it, notification) },
                    performGesture = { perform(app, it, Rect.Zero, notification) },
                    dismissResistance = uiState.settings.dismissResistance,
                    dismissThresholdDp = uiState.settings.dismissThresholdDp,
                    onAction = { action, text, choice ->
                        actions.performNotificationAction(notification.key, notification.revision, action.id, text, choice).also {
                            if (it == com.galaxyrio.gracelauncher.data.notifications.NotificationActionResult.Sent && action.opensActivity) onDismiss()
                        }
                    },
                )
            }
        if (isFolder && entries.isEmpty()) item {
            if (isPrivateFolder && uiState.privateAppsLoading) {
                Text(stringResource(R.string.private_space_loading), Modifier.padding(12.dp), style = MaterialTheme.typography.bodyMedium)
            } else if (isPrivateFolder) {
                Text(stringResource(if (uiState.privateAppsFailed) R.string.private_space_unavailable else R.string.private_space_empty),
                    Modifier.testTag("private_space_empty").padding(horizontal = 12.dp, vertical = 18.dp), style = MaterialTheme.typography.bodyMedium)
                TextButton(onClick = if (uiState.privateAppsFailed) ({ actions.requestPrivateSpace(true, actions.refreshApps) }) else actions.openPrivateSpaceSettings) {
                    Text(stringResource(if (uiState.privateAppsFailed) R.string.retry else R.string.private_space_setup))
                }
            } else if (app.folderId == com.galaxyrio.gracelauncher.data.WorkProfileFolderId) {
                Text(stringResource(R.string.work_profile_no_apps), Modifier.padding(horizontal = 12.dp, vertical = 18.dp), style = MaterialTheme.typography.bodyMedium)
                TextButton(onClick = actions.openWorkProfileSettings) { Text(stringResource(R.string.work_profile_setup)) }
            } else {
                Text(stringResource(R.string.folder_contents_empty), Modifier.testTag("folder_empty").padding(horizontal = 12.dp, vertical = 18.dp), style = MaterialTheme.typography.bodyMedium)
                if (onEdit != null) TextButton(onClick = onEdit, modifier = Modifier.testTag("folder_edit")) { Text(stringResource(R.string.settings_folder_edit)) }
            }
        }
        if (!isFolder && customItems == null) when (result.status) {
            // Cold apps may need one binder query; keep the layout quiet.
            ShortcutStatus.Loading -> if (notifications.isEmpty()) item { Spacer(Modifier.height(56.dp)) }
            ShortcutStatus.DefaultLauncherRequired -> item {
                Column {
                Text(stringResource(R.string.shortcut_permission), Modifier.padding(horizontal = 12.dp, vertical = 12.dp), style = MaterialTheme.typography.bodyMedium)
                TextButton(onClick = actions.requestDefaultHome) { Text(stringResource(R.string.set_default_launcher)) }
                }
            }
            ShortcutStatus.Error -> item {
                Column {
                Text(stringResource(R.string.shortcut_error), Modifier.padding(horizontal = 12.dp, vertical = 12.dp))
                TextButton(onClick = { retry++ }) { Text(stringResource(R.string.retry)) }
                }
            }
            ShortcutStatus.Ready -> {
                if (result.shortcuts.isEmpty() && notifications.isEmpty()) item {
                    Text(stringResource(R.string.no_shortcuts), Modifier.padding(horizontal = 12.dp, vertical = 18.dp), style = MaterialTheme.typography.bodyMedium)
                }
            }
        }
        items(reorder.keys.mapNotNull(entriesByKey::get), key = { FavoritesReorderState.itemKey(it.key) }) { entry ->
            val widget = drafts[entry.key] ?: entry.widget
            val dragging = reorder.draggingKey == entry.key
            val offset by rememberReorderTranslation(reorder, entry.key)
            val itemApp = uiState.findItem(entry.key) ?: shortcuts.firstOrNull { it.key == entry.key }
            val stack = uiState.folders.firstOrNull { it.id == itemApp?.folderId && it.isAppStack }
            val widgetStack = uiState.folders.firstOrNull { it.id == itemApp?.folderId && it.isWidgetStack }
            Box(Modifier.fillMaxWidth().then(if (dragging) Modifier else Modifier.animateItem())
                .zIndex(if (dragging || reorder.drop?.key == entry.key) 3f else if (editingWidget == entry.key) 2f else 0f)
                .graphicsLayer { translationY = offset }
                .padding(horizontal = if (widget == null) LauncherLayout.PopupOuterInset else 0.dp)) {
            when {
                widgetStack != null -> com.galaxyrio.gracelauncher.ui.widgets.WidgetStack(widgetStack, uiState,
                    enabled = !reveal.dragging && reveal.expanded,
                    onLongPress = { onDetails(uiState.folderItem(widgetStack)) },
                    onLaunch = { item, bounds -> onLaunchItem(item, bounds); if (!isPrivateFolder) onDismiss() },
                    onDetails = onDetails, onWallpaper = false,
                    modifier = Modifier.padding(horizontal = LauncherLayout.PopupContentInset, vertical = 4.dp))
                stack != null -> AppStack(stack, uiState, onLaunch = { item, bounds ->
                    onLaunchItem(item, bounds); if (!isPrivateFolder) onDismiss()
                }, onDetails = onDetails, onEdit = { onDetails(uiState.folderItem(stack)) },
                    enabled = !reveal.dragging && reveal.expanded,
                    surface = AppStackSurface.Popup,
                    gestures = AppRowGestures(resolveGesture = ::resolve, onGesture = { owner, gesture, bounds, note ->
                        gestureScope.launch { perform(owner, gesture, bounds, note) }
                    }),
                    modifier = Modifier.padding(horizontal = (12f - com.galaxyrio.gracelauncher.data.AppStackInset).dp, vertical = 4.dp))
                widget != null -> {
                    PopupWidgetItem(widget, selected = editingWidget == entry.key,
                        enabled = !reveal.dragging && reveal.expanded && !uiState.isLoadingSettings && !uiState.settingsLoadFailed,
                        haptics = uiState.settings.allowHapticFeedback,
                        maxHeight = (maxListHeight.value - 16).roundToInt(),
                        onChange = { layout, save -> updateWidget(entry.key, layout, save) },
                        onResizing = { resizingWidget = it },
                        onDragStart = { widgetDragMoved = false; reorder.start(entry.key) },
                        onDrag = { delta -> if (delta != 0f) widgetDragMoved = true; reorder.drag(delta) },
                        onDragEnd = { cancelled ->
                            reorder.finish(cancelled)
                            if (!cancelled) editingWidget = entry.key
                        })
                }
                itemApp != null -> PopupAppRow(
                    item = itemApp, folder = isFolder, showNames = showNames,
                    notification = uiState.ownNotificationsFor(itemApp, expanded = true).firstOrNull(),
                    enabled = gesturesEnabled,
                    resolve = { resolve(itemApp, it) },
                    perform = { gesture, bounds -> gestureScope.launch { perform(itemApp, gesture, bounds) } },
                    onOpenPopup = if (canOpenChild(itemApp)) ({ bounds -> openChild(itemApp, bounds) }) else null,
                    onLaunch = { bounds -> launchItem(itemApp, bounds) },
                    onDetails = { onDetails(itemApp) },
                )
                else -> Text(stringResource(R.string.popup_item_unavailable), Modifier.fillMaxWidth().clickable(enabled = onEdit != null, onClick = { onEdit?.invoke() }).padding(16.dp),
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            }
        }
        }
    }
}

/** One same-window reveal/positioning implementation for app shortcuts and folders. */
@Composable
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
internal fun SwipeRevealPanel(
    anchor: Rect,
    reveal: ShortcutRevealState,
    panelTag: String,
    title: String,
    onDismiss: () -> Unit,
    edgeToEdgeContent: Boolean = false,
    content: @Composable ColumnScope.(maxListHeight: Dp) -> Unit,
) {
    val windowSize = LocalWindowInfo.current.containerSize
    val desktop = LocalPopupDesktopLayout.current
    val list = LocalListAppearance.current
    val density = LocalDensity.current
    val margin = with(density) { 32.dp.roundToPx() }
    val maxListHeight = with(density) { windowSize.height.toDp() } * 0.55f
    val currentOnDismiss by rememberUpdatedState(onDismiss)
    val haptics by rememberUpdatedState(LocalHapticFeedback.current)
    var feedbackExpanded by remember(reveal) { mutableStateOf(false) }
    LaunchedEffect(reveal) {
        snapshotFlow { reveal.expanded }.collect { expanded ->
            if (expanded != feedbackExpanded) {
                haptics.performHapticFeedback(if (expanded) HapticFeedbackType.GestureThresholdActivate else HapticFeedbackType.GestureEnd)
                feedbackExpanded = expanded
            }
        }
    }
    DisposableEffect(reveal) {
        // Launching an item or opening its details can remove the panel directly.
        onDispose { if (feedbackExpanded) haptics.performHapticFeedback(HapticFeedbackType.GestureEnd) }
    }
    val spatial = remember(reveal) { Animatable(if (!reveal.animationsEnabled && reveal.expanded) 1f else 0f) }
    val effects = remember(reveal) { Animatable(spatial.value) }
    val spatialSpec = MaterialTheme.motionScheme.defaultSpatialSpec<Float>()
    val effectsSpec = MaterialTheme.motionScheme.defaultEffectsSpec<Float>()
    LaunchedEffect(reveal, spatialSpec, effectsSpec) {
        snapshotFlow { reveal.expanded }.collect { expanded ->
            val destination = if (expanded) 1f else 0f
            // Let Animatable interrupt its previous animateTo. Cancelling the
            // owning effect on every target change would reset its velocity.
            launch { if (reveal.animationsEnabled) effects.animateTo(destination, effectsSpec) else effects.snapTo(destination) }
            launch { if (reveal.animationsEnabled) spatial.animateTo(destination, spatialSpec) else spatial.snapTo(destination) }
        }
    }
    val finishedClosing = !reveal.dragging && !reveal.expanded && !spatial.isRunning && spatial.value == 0f
    LaunchedEffect(reveal, finishedClosing) {
        // Keep the original gesture alive at zero so a rightward reversal can
        // reopen the same panel without lifting the finger.
        if (finishedClosing) currentOnDismiss()
    }
    var origin by remember { mutableStateOf(Offset.Zero) }
    Box(Modifier.fillMaxSize().imePadding()) {
        Box(Modifier.matchParentSize().clickable(
            interactionSource = remember { MutableInteractionSource() }, indication = null,
            onClick = reveal::requestDismiss,
        ).clearAndSetSemantics {})
        Layout(
            // Match the desktop's horizontal safe area without narrowing the outside-dismiss target.
            modifier = Modifier.fillMaxSize()
                .then(if (desktop.wide) Modifier.windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal))
                    else Modifier)
                .onGloballyPositioned { origin = it.boundsInWindow().topLeft },
            content = {
                LauncherPanelTheme {
                    Surface(
                        modifier = Modifier.testTag(panelTag).semantics {
                            paneTitle = title
                            dismiss { reveal.requestDismiss(); true }
                            progressBarRangeInfo = ProgressBarRangeInfo(spatial.value.coerceIn(0f, 1f), 0f..1f)
                        }.graphicsLayer { alpha = (spatial.value * 12f).coerceIn(0f, 1f) },
                        shape = PopupContainerShape(anchor, spatial.value),
                        color = MaterialTheme.colorScheme.surface,
                        shadowElevation = 16.dp * spatial.value.coerceIn(0f, 1f),
                    ) {}
                    CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onSurface) {
                        Column(Modifier.padding(horizontal = if (edgeToEdgeContent) 0.dp else 6.dp, vertical = 12.dp)) {
                            content(maxListHeight)
                        }
                    }
                }
            },
        ) { measurables, constraints ->
            val source = anchor.translate(-origin)
            val width = constraints.maxWidth
            val panelWidth: Int
            val left: Int
            if (desktop.wide) {
                // The same app can be visible in both panes. Use the actual icon that opened this panel.
                val outer = desktop.outerMargin(width.toDp(), list).roundToPx()
                panelWidth = (width / 2 - outer).coerceAtLeast(1)
                left = if (source.center.x < width / 2f) outer else width - outer - panelWidth
            } else {
                panelWidth = (width - margin * 2).coerceIn(1, 440.dp.roundToPx())
                left = (width - panelWidth) / 2
            }
            // Measure content at its final size: only the container/clip morphs,
            // so neither text nor icons are stretched during the hero transition.
            val panel = measurables[1].measure(Constraints(
                minWidth = panelWidth, maxWidth = panelWidth,
                maxHeight = (constraints.maxHeight - margin * 2).coerceAtLeast(1),
            ))
            val top = (reveal.alignTop?.let { it - origin.y } ?: (source.center.y - panel.height / 2f)).roundToInt()
                .coerceIn(margin, (constraints.maxHeight - panel.height - margin).coerceAtLeast(margin))
            reveal.placedTop = top + origin.y
            val target = Rect(left.toFloat(), top.toFloat(), (left + panel.width).toFloat(), (top + panel.height).toFloat())
            val frame = popupMorphFrame(source, target, spatial.value, 24.dp.toPx())
            val container = measurables[0].measure(Constraints.fixed(
                frame.bounds.width.roundToInt().coerceAtLeast(1), frame.bounds.height.roundToInt().coerceAtLeast(1),
            ))
            layout(constraints.maxWidth, constraints.maxHeight) {
                container.place(frame.bounds.left.roundToInt(), frame.bounds.top.roundToInt())
                panel.placeWithLayer(left, top) {
                    shape = PopupContentClip(frame.bounds.translate(-target.topLeft), frame.radius)
                    clip = true
                    alpha = effects.value * ((spatial.value - 0.15f) / 0.85f).coerceIn(0f, 1f)
                }
            }
        }
    }
}

/** The source is always circular, regardless of the actual icon pack's outline. */
private class PopupContainerShape(private val anchor: Rect, private val progress: Float) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val start = minOf(anchor.width, anchor.height).coerceAtLeast(1f) / 2f
        val radius = androidx.compose.ui.util.lerp(start, with(density) { 24.dp.toPx() }, progress.coerceAtLeast(0f))
            .coerceIn(0f, size.minDimension / 2f)
        return Outline.Rounded(RoundRect(Rect(Offset.Zero, size), CornerRadius(radius)))
    }
}

private class PopupContentClip(private val bounds: Rect, private val radius: Float) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline =
        Outline.Rounded(RoundRect(bounds, CornerRadius(radius)))
}
