package com.galaxyrio.gracelauncher.ui.components

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.animateIntOffsetAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.*
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.galaxyrio.gracelauncher.R
import com.galaxyrio.gracelauncher.data.*
import com.galaxyrio.gracelauncher.ui.LauncherUiState
import com.galaxyrio.gracelauncher.ui.theme.LocalLauncherAppearance

internal fun appStackCornerRadius(iconSize: Dp) = iconSize / 2 + AppStackInset.dp

@Composable
internal fun appStackBackground(onWallpaper: Boolean) =
    MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = if (onWallpaper) 0.25f else 1f)

/** One inline container for home, drawer, folders and the widget grid. No visible name. */
@OptIn(ExperimentalMaterial3ExpressiveApi::class)
@Composable
internal fun AppStack(
    stack: LauncherFolder, uiState: LauncherUiState,
    onLaunch: (LauncherApp, Rect) -> Unit, onDetails: (LauncherApp) -> Unit, onEdit: () -> Unit,
    modifier: Modifier = Modifier, enabled: Boolean = true, gridManaged: Boolean = false,
    expanded: Boolean? = null, onExpandedChange: ((Boolean) -> Unit)? = null,
    iconSize: Dp = 40.dp, onWallpaper: Boolean = true,
    gestures: AppRowGestures? = null,
) {
    // Fork: every surface that places a stack (home, drawer, folders, Widget Screen) shows widget stacks here too.
    if (stack.isWidgetStack) {
        WidgetStack(stack, uiState, onEdit, modifier, enabled = enabled, onWallpaper = onWallpaper, fillHeight = gridManaged,
            onLaunch = onLaunch, onDetails = if (gridManaged) null else onDetails, iconSize = iconSize)
        return
    }
    // Fork: app stacks page sideways unless the user picked upstream's expanding stacks.
    if (!uiState.settings.shortcutsFolders.expandAppStacks) {
        PagedAppStack(stack, uiState, onLaunch, onDetails, onEdit, modifier, enabled, gridManaged, iconSize, onWallpaper, gestures)
        return
    }
    val inputEnabled = enabled && LocalLauncherInputEnabled.current
    val appearance = LocalLauncherAppearance.current
    val displayedIconSize = iconSize * (appearance.iconSize / 100f)
    val symbolColor = if (onWallpaper) appearance.text else LocalContentColor.current
    val apps = uiState.popupItems(uiState.folderItem(stack), emptyList()).mapNotNull { entry ->
        if (entry.widget != null) null else uiState.findItem(entry.key)?.takeIf { it.folderId == null }
    }
    var localExpanded by rememberSaveable(stack.id) { mutableStateOf(false) }
    val open = expanded ?: localExpanded
    val expandLabel = stringResource(if (open) R.string.app_stack_collapse else R.string.app_stack_expand)
    val editLabel = stringResource(R.string.app_stack_edit)
    val popupSettings = LocalPopupGestureSettings.current
    val owner = uiState.folderItem(stack)
    var anchor by remember(stack.id) { mutableStateOf(Rect.Zero) }
    var pull by remember(stack.id) { mutableFloatStateOf(0f) }
    var dragging by remember(stack.id) { mutableStateOf(false) }
    val resistance = with(LocalDensity.current) { 72.dp.toPx() }
    val anchorInset = with(LocalDensity.current) { AppStackInset.dp.toPx() }
    val anchorSize = with(LocalDensity.current) { displayedIconSize.toPx() }
    val offset by animateFloatAsState(resistedSignedPopupPull(pull, resistance),
        animationSpec = if (dragging) snap() else spring(dampingRatio = .58f, stiffness = 420f), label = "stackPull")
    val gestureEnabled = inputEnabled && onWallpaper && !gridManaged && gestures?.onGesture != null
    val doubleTap: (() -> Unit)? = if (gestureEnabled && popupSettings.doubleTap.selected.isNotEmpty())
        ({ gestures.onGesture(owner, PopupGesture.DoubleTap, anchor, null) }) else null
    BoxWithConstraints(modifier.fillMaxWidth().testTag("app_stack:${stack.id}")
        .onGloballyPositioned {
            val bounds = it.boundsInWindow()
            anchor = Rect(bounds.left + anchorInset, bounds.top + anchorInset,
                bounds.left + anchorInset + anchorSize, bounds.top + anchorInset + anchorSize)
        }
        .popupRowGestureInput("stack:${stack.id}", gestureEnabled, popupSettings,
            resolve = { gestures?.resolveGesture?.invoke(owner, it, null) },
            perform = { gestures?.onGesture?.invoke(owner, it, anchor, null) }, prepare = {},
            onPopupDrag = { gestures?.onDrag?.invoke(owner, anchor, it) },
            onPopupDragEnd = { gestures?.onDragEnd?.invoke(it) },
            onPull = { distance, active -> pull = distance; dragging = active })) {
        val density = LocalDensity.current
        val columns = appStackColumns(maxWidth.value, displayedIconSize.value)
        val inset = AppStackInset.dp
        // Anchor the first icon's LEFT edge, rather than centering it in a wide cell.
        val step = (maxWidth - inset * 2 - displayedIconSize) / (columns - 1)
        val rowStep = displayedIconSize + AppStackRowGap.dp
        val overflow = apps.size > columns
        val rows = appStackRows(apps.size, columns, open)
        val height by animateDpAsState(appStackHeight(rows, displayedIconSize.value).dp,
            MaterialTheme.motionScheme.defaultSpatialSpec(), label = "stackHeight")
        val radius by animateDpAsState(if (open && overflow) 16.dp else appStackCornerRadius(displayedIconSize),
            MaterialTheme.motionScheme.defaultSpatialSpec(), label = "stackShape")
        Box(Modifier.fillMaxWidth().height(height).graphicsLayer { translationX = offset }.clip(RoundedCornerShape(radius))
            .background(appStackBackground(onWallpaper))
            .then(if (gridManaged) Modifier else Modifier.combinedClickable(enabled = inputEnabled,
                onClick = {}, onLongClick = onEdit, onDoubleClick = doubleTap))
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
                Box(Modifier.offset(x = inset + step * (index % columns), y = inset + rowStep * (index / columns))
                    .size(displayedIconSize).graphicsLayer { this.alpha = alpha }
                    .then(if (!visible) Modifier.clearAndSetSemantics {} else Modifier)
                    .combinedClickable(enabled = inputEnabled && visible,
                        interactionSource = interactions, indication = null,
                        onClick = { onLaunch(app, bounds) },
                        onDoubleClick = doubleTap,
                        onLongClick = if (gridManaged) null else ({ onDetails(app) }))
                    .semantics { if (visible) contentDescription = app.label },
                    contentAlignment = Alignment.Center) {
                    AppIcon(app, Modifier.onGloballyPositioned { bounds = it.boundsInWindow() }, size = iconSize)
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
                val target = with(density) { IntOffset((inset + step * (columns - 1)).roundToPx(),
                    (inset + rowStep * (rows - 1)).roundToPx()) }
                val arrow by animateIntOffsetAsState(target, MaterialTheme.motionScheme.defaultSpatialSpec(), label = "stackArrow")
                val rotation by animateFloatAsState(if (open) 180f else 0f,
                    MaterialTheme.motionScheme.defaultSpatialSpec(), label = "stackChevron")
                IconButton(onClick = { localExpanded = !open; onExpandedChange?.invoke(!open) }, enabled = inputEnabled,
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
