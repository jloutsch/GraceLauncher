package com.galaxyrio.gracelauncher.ui.components

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateIntOffsetAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.indication
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.galaxyrio.gracelauncher.R
import com.galaxyrio.gracelauncher.data.*
import com.galaxyrio.gracelauncher.ui.LauncherUiState
import com.galaxyrio.gracelauncher.ui.theme.LocalLauncherAppearance
import com.galaxyrio.gracelauncher.ui.theme.LocalWallpaperIsDark

internal fun appStackCornerRadius(iconSize: Dp) = iconSize / 2 + AppStackInset.dp

@Composable
internal fun AppStackAppearance.shadeColor(): Color = when (shade) {
    AppStackShade.Dark -> Color.Black
    AppStackShade.Light -> Color.White
    AppStackShade.System -> if (isSystemInDarkTheme()) Color.Black else Color.White
    AppStackShade.Wallpaper -> if (LocalWallpaperIsDark.current) Color.Black else Color.White
    AppStackShade.Theme -> MaterialTheme.colorScheme.primary
    AppStackShade.Custom -> Color(customColor)
}

internal fun LauncherUiState.stackApps(stack: LauncherFolder) =
    popupItems(folderItem(stack), emptyList()).mapNotNull { entry ->
        if (entry.widget == null) findItem(entry.key)?.takeIf { it.folderId == null } else null
    }

/** One inline container for home, drawer, folders and the widget grid. No visible name. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun AppStack(
    stack: LauncherFolder, uiState: LauncherUiState,
    onLaunch: (LauncherApp, Rect) -> Unit, onDetails: (LauncherApp) -> Unit, onEdit: () -> Unit,
    modifier: Modifier = Modifier, enabled: Boolean = true, surface: AppStackSurface = AppStackSurface.Home,
    expansion: AppStackExpansion = LocalAppStackExpansion.current ?: remember { AppStackExpansion() },
    style: AppStackAppearance = uiState.settings.listAppearance.appStack,
    gestures: AppRowGestures? = null,
) {
    // Fork: every surface that places a stack (home, drawer, folders, Widget Screen) shows widget stacks here too.
    if (stack.isWidgetStack) {
        WidgetStack(stack, uiState, onEdit, modifier, enabled = enabled, onWallpaper = surface != AppStackSurface.Popup,
            fillHeight = surface == AppStackSurface.WidgetScreen,
            onLaunch = onLaunch, onDetails = if (surface == AppStackSurface.WidgetScreen) null else onDetails,
            iconSize = if (surface == AppStackSurface.Popup) 36.dp else 40.dp)
        return
    }
    // Fork: app stacks page sideways unless the user picked upstream's expanding stacks.
    // Paging owns the left and right swipe, so upstream's stack swipe gestures apply only to expanding stacks.
    if (!uiState.settings.shortcutsFolders.expandAppStacks) {
        PagedAppStack(stack, uiState, onLaunch, onDetails, onEdit, modifier, enabled,
            gridManaged = surface == AppStackSurface.WidgetScreen, iconSize = LauncherRowIconSize,
            onWallpaper = surface != AppStackSurface.Popup, gestures = gestures, style = style)
        return
    }
    val inputEnabled = enabled && LocalLauncherInputEnabled.current
    val onWallpaper = surface != AppStackSurface.Popup
    val gridManaged = surface == AppStackSurface.WidgetScreen
    val appearance = LocalLauncherAppearance.current
    val displayedIconSize = LauncherRowIconSize * (style.iconPercent(appearance.iconSize) / 100f)
    val symbolColor = if (onWallpaper) appearance.text else LocalContentColor.current
    val apps = uiState.stackApps(stack)
    val open = expansion.isOpen(surface, stack.key)
    val expandLabel = stringResource(if (open) R.string.app_stack_collapse else R.string.app_stack_expand)
    val editLabel = stringResource(R.string.app_stack_edit)
    val popupSettings = LocalPopupGestureSettings.current
    val owner = uiState.folderItem(stack)
    var anchor by remember(stack.id) { mutableStateOf(Rect.Zero) }
    var pull by remember(stack.id) { mutableFloatStateOf(0f) }
    var dragging by remember(stack.id) { mutableStateOf(false) }
    val resistance = with(LocalDensity.current) { 72.dp.toPx() }
    val offset by animateFloatAsState(resistedSignedPopupPull(pull, resistance),
        animationSpec = if (dragging) snap() else spring(dampingRatio = .58f, stiffness = 420f), label = "stackPull")
    val gestureEnabled = inputEnabled && gestures?.onGesture != null
    val rowInput = Modifier.testTag("app_stack:${stack.id}")
        .onGloballyPositioned { if (apps.isEmpty()) anchor = it.boundsInWindow() }
        .popupRowGestureInput("stack:${stack.id}", gestureEnabled, popupSettings,
            resolve = { gestures?.resolveGesture?.invoke(owner, it, null) },
            perform = { expansion.collapse(); gestures?.onGesture?.invoke(owner, it, anchor, null) },
            // The widget grid loses input when a panel opens, so finish its swipe before opening the panel.
            onPopupDrag = if (onWallpaper && !gridManaged && gestures != null) ({ gestures.onDrag(owner, anchor, it) }) else null,
            onPopupDragEnd = { gestures?.onDragEnd?.invoke(it) },
            onPull = { distance, active -> pull = distance; dragging = active })
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val density = LocalDensity.current
        val columns = appStackColumns(maxWidth.value, displayedIconSize.value)
        val inset = AppStackInset.dp
        val rowStep = displayedIconSize + AppStackRowGap.dp
        val overflow = apps.size > columns
        val rows = appStackRows(apps.size, columns, open)
        val slots = if (overflow && !open) columns else apps.size + if (overflow) 1 else 0
        // The setting describes a physical edge. Place the items on it in the locale's reading order.
        val alignment = if (LocalLayoutDirection.current == LayoutDirection.Ltr) style.alignment else when (style.alignment) {
            AppStackAlignment.Left -> AppStackAlignment.Right
            AppStackAlignment.Right -> AppStackAlignment.Left
            else -> style.alignment
        }
        fun slotX(index: Int, toggle: Boolean = false): Dp {
            val occupied = (slots - index / columns * columns).coerceIn(1, columns)
            return appStackSlotX(maxWidth.value, displayedIconSize.value, columns, occupied,
                index % columns, alignment, toggle).dp
        }
        // Keep the full row's grid. Trim only the unused space outside the first and last icons.
        val compact = !style.showFullWidth && alignment != AppStackAlignment.Justify && apps.size in 1 until columns
        val start = if (compact) slotX(0) - inset else 0.dp
        val width = if (compact) slotX(apps.lastIndex) + displayedIconSize + inset - start else maxWidth
        val height by animateDpAsState(appStackHeight(rows, displayedIconSize.value).dp,
            MaterialTheme.motionScheme.defaultSpatialSpec(), label = "stackHeight")
        val shape = RoundedCornerShape(appStackCornerRadius(displayedIconSize))
        Box(Modifier.offset(x = start).width(width).height(height).then(rowInput).graphicsLayer { translationX = offset }
            .then(if (style.blurBackground) Modifier.notificationShadeBlur(shape, radius = style.blurRadius.dp) else Modifier)
            .clip(shape).background(style.shadeColor().copy(alpha = style.shadeOpacity / 100f))
            .then(if (gridManaged) Modifier else Modifier.combinedClickable(enabled = inputEnabled,
                onClick = {}, onLongClick = onEdit))
            .semantics {
                contentDescription = stack.name
                customActions = listOf(CustomAccessibilityAction(editLabel) { if (inputEnabled) onEdit(); inputEnabled })
            }) {
            apps.forEachIndexed { index, app -> key(app.key) {
                val visible = open || !overflow || index < columns - 1
                val alpha by animateFloatAsState(if (visible) 1f else 0f,
                    MaterialTheme.motionScheme.defaultEffectsSpec(), label = "stackIcon")
                var bounds by remember { mutableStateOf(Rect.Zero) }
                val interactions = remember { MutableInteractionSource() }
                val rippleMask = app.icon.takeUnless { appearance.themedIcons && app.monochromeIcon != null }
                val count = if (visible && style.showDot) uiState.ownNotificationsFor(app, expanded = (open && overflow) || !onWallpaper)
                    .notificationBadgeCount(style.showCount) else 0
                val badgeDescription = when {
                    count == 0 -> null
                    style.showCount -> pluralStringResource(R.plurals.notification_badge_count, count, count)
                    else -> stringResource(R.string.app_has_notifications)
                }
                Box(Modifier.offset(x = slotX(index) - start, y = inset + rowStep * (index / columns))
                    .size(displayedIconSize).graphicsLayer { this.alpha = alpha }
                    .then(if (!visible) Modifier.clearAndSetSemantics {} else Modifier)
                    .combinedClickable(enabled = inputEnabled && visible,
                        interactionSource = interactions, indication = null,
                        onClick = { expansion.collapse(); onLaunch(app, bounds) },
                        onLongClick = if (gridManaged) null else ({ onDetails(app) }))
                    .semantics {
                        if (visible) contentDescription = app.label
                        if (badgeDescription != null) stateDescription = badgeDescription
                    },
                    contentAlignment = Alignment.Center) {
                    AppIcon(app, Modifier.onGloballyPositioned {
                        bounds = it.boundsInWindow()
                        if (index == 0) anchor = bounds
                    }, size = displayedIconSize, applyDisplaySize = false, notificationCount = count,
                        showNotificationCount = style.showCount)
                    // Mask only the feedback, not the icon or its profile badges. The rendered
                    // bitmap preserves custom shapes and icon-pack silhouettes as well.
                    Box(Modifier.matchParentSize()
                        .then(if (rippleMask == null) Modifier.clip(CircleShape) else Modifier
                            .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                            .drawWithContent {
                                drawContent()
                                drawImage(rippleMask, dstSize = IntSize(size.width.toInt(), size.height.toInt()),
                                    blendMode = BlendMode.DstIn)
                            })
                        .indication(interactions, ripple()))
                }
            } }
            if (overflow) {
                val target = with(density) { IntOffset(slotX(slots - 1, toggle = true).roundToPx(),
                    (inset + rowStep * (rows - 1)).roundToPx()) }
                val arrow by animateIntOffsetAsState(target, MaterialTheme.motionScheme.defaultSpatialSpec(), label = "stackArrow")
                val rotation by animateFloatAsState(if (open) 180f else 0f,
                    MaterialTheme.motionScheme.defaultSpatialSpec(), label = "stackChevron")
                IconButton(onClick = { if (open) expansion.collapse() else expansion.expand(surface, stack.key) }, enabled = inputEnabled,
                    modifier = Modifier.offset { arrow }.size(displayedIconSize).testTag("app_stack_toggle:${stack.id}")
                        .semantics { contentDescription = expandLabel }) {
                    LauncherIcon(LauncherSymbol.Chevron, Modifier.graphicsLayer { rotationZ = rotation }, tint = symbolColor)
                }
            }
            if (apps.isEmpty()) IconButton(onClick = onEdit, enabled = inputEnabled,
                modifier = Modifier.align(Alignment.Center).semantics { contentDescription = editLabel }) {
                LauncherIcon(LauncherSymbol.Plus, tint = symbolColor)
            }
        }
    }
}
