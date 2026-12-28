package com.galaxyrio.gracelauncher.ui.components

import androidx.compose.runtime.CompositionLocalProvider
import com.galaxyrio.gracelauncher.ui.theme.LocalFontShadowEnabled
import com.galaxyrio.gracelauncher.ui.theme.WithoutFontShadow

import android.os.Process
import android.os.UserHandle
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.indication
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import com.galaxyrio.gracelauncher.ui.theme.FontShadowText as Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.pluralStringResource
import com.galaxyrio.gracelauncher.R
import com.galaxyrio.gracelauncher.data.ShortcutsFoldersSettings
import com.galaxyrio.gracelauncher.data.PopupGesture
import com.galaxyrio.gracelauncher.data.PopupGestureAction
import com.galaxyrio.gracelauncher.data.CategoryIcon
import com.galaxyrio.gracelauncher.data.AppStackInset
import com.galaxyrio.gracelauncher.data.IconDisplaySettings
import com.galaxyrio.gracelauncher.data.IconDisplayStyle
import com.galaxyrio.gracelauncher.data.LauncherApp
import com.galaxyrio.gracelauncher.data.LauncherFolder
import com.galaxyrio.gracelauncher.data.NotificationIndicator
import com.galaxyrio.gracelauncher.data.NotificationTextLocation
import com.galaxyrio.gracelauncher.data.PrivateSpaceFolderId
import com.galaxyrio.gracelauncher.data.WorkProfileFolderId
import com.galaxyrio.gracelauncher.data.RecentlyInstalledFolderId
import com.galaxyrio.gracelauncher.data.notifications.AppNotification
import com.galaxyrio.gracelauncher.data.notifications.forDisplay
import com.galaxyrio.gracelauncher.data.notifications.previewTitle
import com.galaxyrio.gracelauncher.ui.theme.LocalLauncherAppearance
import com.galaxyrio.gracelauncher.ui.theme.effectiveDisplay
import com.galaxyrio.gracelauncher.ui.theme.resolvedFontColor

// Retained desktop lists keep their scroll position under full-screen pages,
// but must cancel the long press that opened the page before being unplaced.
internal val LocalLauncherInputEnabled = staticCompositionLocalOf { true }
internal val LocalPopupGestureSettings = staticCompositionLocalOf { ShortcutsFoldersSettings() }

private val FallbackIconColors = listOf(
    Color(0xFF65D5BE), Color(0xFFFFB3A7), Color(0xFFAEC6FF),
    Color(0xFFFFD18A), Color(0xFFD4B7FF),
)

private fun fallbackIconColor(key: String): Color =
    FallbackIconColors[(key.hashCode() and Int.MAX_VALUE) % FallbackIconColors.size]

internal val LauncherApp.showsProfileBadge: Boolean
    get() = (isPrivateSpace && showPrivateIndicator) || (isWorkProfile && showWorkIndicator) || isCloneProfile

@Composable
internal fun IconBadge(app: LauncherApp, badgeSize: Dp, modifier: Modifier = Modifier) {
    val (profile, symbol) = when {
        app.isWorkProfile -> "work" to LauncherSymbol.Work
        app.isPrivateSpace -> "private" to LauncherSymbol.Encrypted
        else -> "clone" to LauncherSymbol.SplitscreenLandscape
    }
    Box(modifier.size(badgeSize).testTag("${profile}_indicator:${app.key}")
        .background(MaterialTheme.colorScheme.surface, CircleShape)
        .border(1.dp, MaterialTheme.colorScheme.onSurface.copy(alpha = 0.2f), CircleShape), contentAlignment = Alignment.Center) {
        LauncherIcon(symbol,
            Modifier.size(badgeSize * 0.68f), MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
fun AppIcon(app: LauncherApp, modifier: Modifier = Modifier, size: Dp = 38.dp, applyDisplaySize: Boolean = true,
    display: IconDisplaySettings = IconDisplaySettings(), notificationCount: Int = 0,
    showNotificationCount: Boolean = LocalPopupGestureSettings.current.indicatorStyle.showCount) {
    val appearance = LocalLauncherAppearance.current
    val displaySize = size * if (applyDisplaySize) appearance.iconSize / 100f else 1f
    val style = display.style
    val iconModifier = if (app.folderId == null) modifier.launcherAnimationTarget(
        listOf(app.componentName), user = app.user ?: Process.myUserHandle()) else modifier
    val showBadge = app.showsProfileBadge
    Box(iconModifier.size(displaySize)) {
        when {
            style == IconDisplayStyle.Hidden -> Unit
            style == IconDisplayStyle.Dot -> {
                val dotSize = (display.dotSize * if (applyDisplaySize) appearance.iconSize / 100f else 1f).dp
                // Decorative only; rows keep their own label semantics.
                val dotColor = Color(display.color.resolve(MaterialTheme.colorScheme.primary.toArgb(), app.originalIconColor,
                    colorScheme = MaterialTheme.colorScheme))
                Box(Modifier.align(Alignment.Center).size(dotSize)) {
                    Box(Modifier.fillMaxSize().background(dotColor, display.dotOutlineShape()))
                    if (showBadge) IconBadge(app, (dotSize * 0.55f).coerceAtLeast(9.dp), Modifier.align(Alignment.BottomEnd))
                    if (notificationCount > 0) NotificationDot(app, dotSize, notificationCount, Modifier.align(Alignment.TopEnd), showNotificationCount)
                }
            }
            appearance.themedIcons && app.monochromeIcon != null -> {
                Box(Modifier.size(displaySize).clip(CircleShape).background(MaterialTheme.colorScheme.primaryContainer), contentAlignment = Alignment.Center) {
                    Image(
                        bitmap = app.monochromeIcon,
                        contentDescription = null,
                        colorFilter = ColorFilter.tint(MaterialTheme.colorScheme.onPrimaryContainer),
                        // Adaptive monochrome drawables include the platform's safe-zone inset.
                        modifier = Modifier.size(displaySize).graphicsLayer { scaleX = app.monochromeScale; scaleY = app.monochromeScale },
                    )
                }
            }
            app.icon != null -> {
                Image(bitmap = app.icon, contentDescription = null, modifier = Modifier.size(displaySize).iconTrayShadow(app.trayShadowDesign))
            }
            app.folderId != null -> {
                FolderIcon(Modifier, displaySize, when (app.folderId) {
                    PrivateSpaceFolderId -> LauncherSymbol.Lock
                    WorkProfileFolderId -> LauncherSymbol.Work
                    RecentlyInstalledFolderId -> LauncherSymbol.History2
                    else -> if (app.isWidgetStack) LauncherSymbol.Widgets else if (app.isAppStack) LauncherSymbol.Steppers else LauncherSymbol.Folder
                })
            }
            else -> {
                val color = remember(app.key) { fallbackIconColor(app.key) }
                Box(
                    modifier = Modifier.size(displaySize).background(color, CircleShape),
                    contentAlignment = Alignment.Center,
                ) {
                    WithoutFontShadow {
                        Text(
                            text = app.label.firstOrNull()?.uppercase().orEmpty(),
                            color = Color(0xFF13201E),
                            fontSize = (displaySize.value * 0.43f).sp,
                            fontWeight = FontWeight.Medium,
                        )
                    }
                }
            }
        }
        if (showBadge && style != IconDisplayStyle.Dot && style != IconDisplayStyle.Hidden) {
            IconBadge(app, displaySize * 0.42f, Modifier.align(Alignment.BottomEnd))
        }
        if (notificationCount > 0 && style == IconDisplayStyle.Full) NotificationDot(app, displaySize, notificationCount,
            Modifier.align(Alignment.TopEnd), showNotificationCount)
    }
}

@Composable
fun FolderIcon(modifier: Modifier = Modifier, size: Dp = 40.dp, symbol: LauncherSymbol = LauncherSymbol.Folder) {
    Box(
        modifier.size(size).clip(CircleShape).background(MaterialTheme.colorScheme.primaryContainer),
        contentAlignment = Alignment.Center,
    ) {
        LauncherIcon(
            symbol,
            modifier = Modifier.size(size * 0.6f),
            tint = MaterialTheme.colorScheme.onPrimaryContainer,
        )
    }
}

@Composable
fun LauncherAppRow(
    app: LauncherApp,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier,
    onSwipeRight: (Rect) -> Unit = {},
    gestures: AppRowGestures = AppRowGestures(),
    highlighted: Boolean = false,
    notifications: List<AppNotification> = emptyList(),
    showLabel: Boolean = true,
    usageText: String? = null,
    categoryIcon: CategoryIcon = CategoryIcon.None,
) {
    val display = app.effectiveDisplay(LocalLauncherAppearance.current)
    val settings = LocalPopupGestureSettings.current
    val visible = if (app.shortcut == null && app.user == null) notifications else emptyList()
    val indicators = if (visible.isNotEmpty() && app.folderId == null) settings.notificationIndicators else emptySet()
    val previews = if (NotificationIndicator.Text in indicators || app.folderId != null) settings.previewNotifications(visible) else emptyList()
    val badgeCount = if (NotificationIndicator.Dot in indicators) visible.notificationBadgeCount(settings.indicatorStyle.showCount) else 0
    LauncherRow(
        rowKey = "app:${app.key}",
        label = app.label,
        onClick = { _, iconBounds -> gestures.onLaunchAt?.invoke(app, iconBounds) ?: onClick() },
        onLongClick = onLongClick,
        onOpen = onSwipeRight,
        onPrepare = { gestures.onPrepare(app) },
        onDrag = { bounds, expanded -> gestures.onDrag(app, bounds, expanded) },
        onDragEnd = gestures.onDragEnd,
        popupsEnabled = gestures.popupsEnabled,
        gestureOwner = app, gestureActions = gestures,
        onSwipeLeft = gestures.onOpenFirst?.let { open -> { bounds -> open(app, bounds) } },
        openDescription = stringResource(R.string.app_shortcuts),
        detailsDescription = stringResource(R.string.app_actions),
        modifier = modifier,
        highlighted = highlighted,
        notifications = previews,
        notificationIndicators = indicators,
        notificationBadgeCount = badgeCount,
        usageText = usageText,
        categoryIcon = categoryIcon,
        showLabel = showLabel,
        animationComponents = listOf(app.componentName),
        animationUser = app.user ?: Process.myUserHandle(),
        display = display,
    ) { iconModifier -> AppIcon(app, modifier = iconModifier, size = LauncherRowIconSize, display = display,
        notificationCount = badgeCount) }
}

@Composable
fun FolderRow(
    folder: LauncherFolder,
    onOpen: (Rect) -> Unit,
    onLongClick: (() -> Unit)?,
    modifier: Modifier = Modifier,
    onDrag: (Rect, Boolean) -> Unit = { _, _ -> },
    onDragEnd: (Boolean) -> Unit = {},
    onSwipeLeft: ((Rect) -> Unit)? = null,
    highlighted: Boolean = false,
    showLabel: Boolean = true,
    app: LauncherApp = folder.asApp(),
    trailing: (@Composable () -> Unit)? = null,
    notifications: List<AppNotification> = emptyList(),
    categoryIcon: CategoryIcon = CategoryIcon.None,
    gestures: AppRowGestures = AppRowGestures(),
) {
    val display = app.effectiveDisplay(LocalLauncherAppearance.current)
    // Return contracts currently support the personal user only. A foreign installation must
    // not make its folder a target for the personal installation of the same package.
    val animationComponents = remember(folder.appKeys) {
        folder.appKeys.filterNot { it.startsWith("profile:") }
            .mapNotNull(android.content.ComponentName::unflattenFromString)
    }
    LauncherRow(
        rowKey = "folder:${folder.id}",
        label = folder.name,
        onClick = { _, iconBounds -> onOpen(iconBounds) },
        onLongClick = onLongClick,
        onOpen = onOpen,
        onPrepare = {},
        onDrag = onDrag,
        onDragEnd = onDragEnd,
        onSwipeLeft = onSwipeLeft,
        gestureOwner = app, gestureActions = gestures,
        openDescription = stringResource(R.string.open_folder),
        detailsDescription = stringResource(R.string.folder_actions),
        modifier = modifier,
        highlighted = highlighted,
        showLabel = showLabel,
        trailing = trailing,
        notifications = notifications,
        categoryIcon = categoryIcon,
        animationComponents = animationComponents,
        animationFolder = true,
        display = display,
    ) { iconModifier ->
        AppIcon(app, modifier = iconModifier.launcherAnimationTarget(
            animationComponents, folder = true),
            size = LauncherRowIconSize, display = display)
    }
}

/** Apps and folders share hit targets, ripple clipping, and one swipe recognizer. */
@Composable
private fun LauncherRow(
    rowKey: String,
    label: String,
    onClick: (rowBounds: Rect, iconBounds: Rect) -> Unit,
    onLongClick: (() -> Unit)?,
    onOpen: (Rect) -> Unit,
    onPrepare: () -> Unit,
    onDrag: (Rect, Boolean) -> Unit,
    onDragEnd: (Boolean) -> Unit,
    openDescription: String,
    detailsDescription: String,
    modifier: Modifier,
    highlighted: Boolean,
    gestureOwner: LauncherApp,
    gestureActions: AppRowGestures,
    popupsEnabled: Boolean = true,
    onSwipeLeft: ((Rect) -> Unit)? = null,
    notifications: List<AppNotification> = emptyList(),
    showLabel: Boolean = true,
    trailing: (@Composable () -> Unit)? = null,
    animationComponents: List<android.content.ComponentName> = emptyList(),
    animationFolder: Boolean = false,
    animationUser: UserHandle = Process.myUserHandle(),
    display: IconDisplaySettings,
    notificationIndicators: Set<NotificationIndicator> = emptySet(),
    notificationBadgeCount: Int = 0,
    usageText: String? = null,
    categoryIcon: CategoryIcon = CategoryIcon.None,
    icon: @Composable (Modifier) -> Unit,
) {
    val appearance = LocalLauncherAppearance.current
    val inputEnabled = LocalLauncherInputEnabled.current
    val popupSettings = LocalPopupGestureSettings.current
    val list = LocalListAppearance.current
    val leftDescription = stringResource(R.string.grace_button_swipe_left)
    val rightDescription = stringResource(R.string.grace_button_swipe_right)
    var bounds by remember { mutableStateOf(Rect.Zero) }
    val notificationBounds = remember(rowKey) { mutableMapOf<String, Rect>() }
    var iconCoordinates by remember { mutableStateOf<LayoutCoordinates?>(null) }
    // Query at activation time: a graphics-layer translation need not trigger layout.
    fun iconBounds(): Rect = iconCoordinates?.takeIf { it.isAttached }?.boundsInWindow() ?: Rect.Zero
    var dragging by remember(rowKey) { mutableStateOf(false) }
    var pull by remember(rowKey) { mutableFloatStateOf(0f) }
    val resistanceDistance = with(LocalDensity.current) { 72.dp.toPx() }
    val pullOffset by animateFloatAsState(
        targetValue = resistedSignedPopupPull(pull, resistanceDistance),
        animationSpec = if (dragging) snap() else spring(dampingRatio = 0.58f, stiffness = 420f),
        label = "launcherRowPull",
    )
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    // A row whose icon is hidden (global or per-app) must keep its label —
    // otherwise hideFavoriteNames would leave an invisible, tappable app.
    val hideIcon = display.style == IconDisplayStyle.Hidden
    val labelVisible = showLabel || hideIcon
    val framed = NotificationIndicator.Outline in notificationIndicators || NotificationIndicator.Shade in notificationIndicators
    val iconOnly = !labelVisible && notifications.isEmpty()
    val scaledIconSize = LauncherRowIconSize * (appearance.iconSize / 100f)
    val frameSize = scaledIconSize + AppStackInset.dp * 2
    val outlineRadius = popupSettings.indicatorStyle.outlineRadiusDp?.takeIf { NotificationIndicator.Outline in notificationIndicators }?.dp
    val rowPadding = (list.appSpacing / 2f).dp
    val status = when {
        !hideIcon && notificationBadgeCount > 0 && popupSettings.indicatorStyle.showCount ->
            pluralStringResource(R.plurals.notification_badge_count, notificationBadgeCount, notificationBadgeCount)
        notifications.isEmpty() && (framed || (!hideIcon && NotificationIndicator.Dot in notificationIndicators)) ->
            stringResource(R.string.app_has_notifications)
        else -> null
    }
    val highlight by animateColorAsState(
        // Keep the long-press state layer while a left action is being pulled.
        if (highlighted || pull != 0f) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.12f) else Color.Transparent,
        animationSpec = tween(100), label = "launcherRowPressSurface",
    )
    fun resolve(gesture: PopupGesture, notification: AppNotification? = null): PopupGestureAction? {
        val resolver = gestureActions.resolveGesture
        if (resolver != null) return resolver(gestureOwner, gesture, notification)
        return popupSettings.gesture(gesture).enabledActions.firstOrNull {
            it == PopupGestureAction.OpenPopup || (it == PopupGestureAction.OpenFirstItem && onSwipeLeft != null)
        }
    }
    fun perform(gesture: PopupGesture, notification: AppNotification? = null) {
        val anchor = iconBounds()
        val handler = gestureActions.onGesture
        if (handler != null) handler(gestureOwner, gesture, anchor, notification)
        else when (resolve(gesture, notification)) {
            PopupGestureAction.OpenPopup -> onOpen(anchor)
            PopupGestureAction.OpenFirstItem -> onSwipeLeft?.invoke(anchor)
            else -> Unit
        }
    }
    // The hit area stays still; only the surface below follows the finger.
    Box(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .testTag(rowKey)
            .onGloballyPositioned { bounds = it.boundsInWindow() }
            .popupRowGestureInput(rowKey, inputEnabled && popupsEnabled, popupSettings,
                resolve = { resolve(it) }, perform = { perform(it) }, prepare = onPrepare,
                onPopupDrag = { onDrag(iconBounds(), it) }, onPopupDragEnd = onDragEnd,
                onPull = { distance, active -> pull = distance; dragging = active },
                canStart = { position ->
                    gestureActions.onGesture == null || notifications.none {
                        notificationBounds[it.key]?.contains(position + bounds.topLeft) == true
                    }
                })
            .semantics {
                // Visual labels may be hidden, but TalkBack must still identify
                // favorites and expose their existing launch/shortcut actions.
                if (!labelVisible) contentDescription = label
                if (status != null) stateDescription = status
                selected = pressed || highlighted
                customActions = buildList {
                    if (popupsEnabled) add(CustomAccessibilityAction(openDescription) { onOpen(iconBounds()); true })
                    if (popupsEnabled && resolve(PopupGesture.SwipeLeft) != null)
                        add(CustomAccessibilityAction(leftDescription) { perform(PopupGesture.SwipeLeft); true })
                    if (popupsEnabled && resolve(PopupGesture.SwipeRight) != null)
                        add(CustomAccessibilityAction(rightDescription) { perform(PopupGesture.SwipeRight); true })
                    if (onLongClick != null) add(CustomAccessibilityAction(detailsDescription) { onLongClick(); true })
                }
            }
            .combinedClickable(
                enabled = inputEnabled,
                interactionSource = interactionSource, indication = null,
                onClick = { onClick(bounds, iconBounds()) },
                onLongClick = onLongClick,
                onDoubleClick = if (popupsEnabled && popupSettings.doubleTap.selected.isNotEmpty())
                    ({ perform(PopupGesture.DoubleTap) }) else null,
            ),
    ) {
        Box(Modifier.fillMaxWidth().graphicsLayer { translationX = pullOffset }
            .then(if (framed) Modifier.padding(vertical = (rowPadding - AppStackInset.dp / 2).coerceAtLeast(0.dp)) else Modifier),
            contentAlignment = Alignment.CenterStart) {
            if (framed) {
                NotificationFrame(gestureOwner, display, notificationIndicators, scaledIconSize, iconOnly, outlineRadius,
                    if (iconOnly) Modifier.size(frameSize) else Modifier.matchParentSize())
            }
            Row(
                modifier = Modifier.fillMaxWidth().heightIn(min = if (framed) frameSize else 48.dp)
                    .testTag("$rowKey:surface")
                    .clip(if (framed && !iconOnly) RoundedCornerShape(outlineRadius ?: appStackCornerRadius(scaledIconSize)) else LauncherLayout.RowShape)
                    .background(highlight)
                    .indication(interactionSource, ripple(bounded = true, color = appearance.text))
                    .padding(horizontal = LauncherLayout.ContentInset, vertical = if (framed) AppStackInset.dp else rowPadding),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                AppNotificationRowContent(label, notifications, labelVisible,
                    icon = if (hideIcon) null else { iconModifier ->
                        icon(iconModifier.testTag("$rowKey:icon").onGloballyPositioned { iconCoordinates = it })
                    },
                    onOpenPopup = { onPrepare(); onOpen(iconBounds()) },
                    buttonEnabled = inputEnabled, buttonTag = "notification_arrow:$rowKey", openDescription = openDescription,
                    usageText = usageText,
                    labelModifier = Modifier.testTag("$rowKey:label").then(
                        if (hideIcon) Modifier.onGloballyPositioned { iconCoordinates = it }
                            .then(if (animationComponents.isNotEmpty())
                                Modifier.launcherAnimationTarget(animationComponents, animationFolder, animationUser) else Modifier)
                        else Modifier),
                    categoryIcon = if (showLabel) categoryIcon else CategoryIcon.None,
                    trailing = trailing,
                    notificationContent = { notification, content ->
                        if (gestureActions.onGesture == null) content()
                        else PopupNotificationGesturePreview(
                            notification.key, notification.revision, inputEnabled && popupsEnabled, popupSettings,
                            resolve = { resolve(it, notification) },
                            perform = { gesture -> perform(gesture, notification) },
                            onDrag = { expanded -> onDrag(iconBounds(), expanded) }, onDragEnd = onDragEnd,
                            onBoundsChanged = { notificationBounds[notification.key] = it },
                            onClick = { onClick(bounds, iconBounds()) }, onLongClick = onLongClick,
                            content = content)
                    })
            }
        }
    }
}

internal val LauncherRowIconSize = 40.dp

/** Shared by wallpaper rows and the app rows inside a pop-up/folder. */
@Composable
internal fun RowScope.AppNotificationRowContent(
    label: String,
    notifications: List<AppNotification>,
    showLabel: Boolean,
    icon: (@Composable (Modifier) -> Unit)?,
    onOpenPopup: (() -> Unit)?,
    buttonEnabled: Boolean,
    buttonTag: String,
    openDescription: String,
    labelModifier: Modifier = Modifier,
    onWallpaper: Boolean = true,
    maxLines: Int = 1,
    usageText: String? = null,
    categoryIcon: CategoryIcon = CategoryIcon.None,
    trailing: (@Composable () -> Unit)? = null,
    notificationContent: @Composable (AppNotification, @Composable () -> Unit) -> Unit = { _, content -> content() },
) = CompositionLocalProvider(LocalFontShadowEnabled provides (LocalFontShadowEnabled.current && onWallpaper)) {
    val style = listLabelStyle(onWallpaper)
    val list = LocalListAppearance.current
    // The metadata beside the app name has its own appearance.
    val secondaryStyle = if (notifications.isEmpty() && usageText == null) style else listLabelStyle(onWallpaper,
        if (onWallpaper) list.notificationText else list.notificationText.copy(color = null))
    val settings = LocalPopupGestureSettings.current
    val contentAlignment = if (notifications.isNotEmpty() && !settings.centerNotificationIcons) Alignment.Top
        else Alignment.CenterVertically
    val popupButton: (@Composable (Modifier) -> Unit)? =
        if (notifications.isNotEmpty() && settings.showNotificationPopupButton && onOpenPopup != null) {
            { buttonModifier ->
                IconButton(onClick = onOpenPopup, enabled = buttonEnabled,
                    modifier = buttonModifier.testTag(buttonTag).semantics { contentDescription = openDescription }) {
                    LauncherIcon(LauncherSymbol.Chevron,
                        Modifier.rotate(if (LocalLayoutDirection.current == LayoutDirection.Ltr) -90f else 90f),
                        tint = if (onWallpaper) LocalLauncherAppearance.current.text else LocalContentColor.current)
                }
            }
        } else null
    val titleButton = if (settings.compactNotificationArrow) popupButton else null
    val notificationBodyLines = if (settings.singleLineNotificationPreviews) 1 else 2
    if (icon != null) {
        icon(Modifier.align(contentAlignment))
        if (showLabel || notifications.isNotEmpty() || trailing != null) Spacer(Modifier.width(list.iconNameGap.dp))
    }
    Column(Modifier.weight(1f).align(contentAlignment)) {
        if (showLabel) {
            val notificationTimeText = notifications.firstOrNull()?.let { " · ${notificationTime(it.postedAt)}" }.orEmpty()
            val labelContent: @Composable (Modifier) -> Unit = { contentModifier ->
                if (usageText == null && notificationTimeText.isEmpty()) {
                    Text(label, modifier = contentModifier.then(labelModifier), style = style,
                        maxLines = maxLines, overflow = TextOverflow.Ellipsis)
                } else {
                    val labelText = buildAnnotatedString {
                        append(label)
                        val metadata = SpanStyle(color = secondaryStyle.color, fontFamily = secondaryStyle.fontFamily,
                            fontSize = if (usageText == null) secondaryStyle.fontSize else (list.notificationText.size - 3).sp)
                        withStyle(metadata) {
                            if (usageText != null) withStyle(SpanStyle(color = secondaryStyle.color.copy(alpha = secondaryStyle.color.alpha * 0.65f))) {
                                append(" · $usageText")
                            }
                            append(notificationTimeText)
                        }
                    }
                    if (usageText == null) Text(labelText, modifier = contentModifier.then(labelModifier), style = style,
                        maxLines = maxLines, overflow = TextOverflow.Ellipsis)
                    else Box(contentModifier.testTag("favorite_usage")) {
                        Text(labelText, modifier = labelModifier, style = style,
                            maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis)
                    }
                }
            }
            NotificationTitleLine(titleButton, style.lineHeight) {
                if (categoryIcon == CategoryIcon.None) labelContent(Modifier)
                else Row(verticalAlignment = Alignment.CenterVertically) {
                    labelContent(Modifier.weight(1f, fill = false))
                    Spacer(Modifier.width(4.dp))
                    val badgeSize = with(LocalDensity.current) { (list.symbolText.size * 16f / 18f).sp.toDp() }
                    CategoryIndicator(categoryIcon, Modifier.size(badgeSize).testTag("category_indicator:${categoryIcon.name}"),
                        tint = resolvedFontColor(list.symbolText.color, onWallpaper = onWallpaper))
                }
            }
        }
        if (notifications.isEmpty()) return@Column
        val location = if (onWallpaper) NotificationTextLocation.AppList else NotificationTextLocation.AppsInPopups
        val titleStyle = list.notificationTitle.displayStyle(location, body = false, base = secondaryStyle)
        val bodyStyle = list.notificationBody.displayStyle(location, body = true, base = secondaryStyle)
        val reduceRepeatedSenders = settings.reduceRepeatedSenders
        notifications.forEachIndexed { index, original ->
            val notification = remember(original, reduceRepeatedSenders) { original.forDisplay(reduceRepeatedSenders) }
            key(notification.key) {
                if (index > 0) Spacer(Modifier.height(6.dp))
                else if (showLabel) Spacer(Modifier.height(2.dp))
                notificationContent(notification) {
                    Column {
                        val title = previewTitle(notification.sourceLabel, notification.title, notification.text, reduceRepeatedSenders,
                            appName = notification.sourceLabel.ifBlank { if (showLabel) label else "" })
                        val firstButton = if (!showLabel && index == 0) titleButton else null
                        if (title.isNotBlank() || (firstButton != null && notification.text.isBlank())) {
                            NotificationTitleLine(firstButton, titleStyle.lineHeight) {
                                Text(title, Modifier.testTag("notification_preview:${notification.key}:title"),
                                    style = titleStyle, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                        if (notification.text.isNotBlank()) {
                            NotificationTitleLine(if (title.isBlank()) firstButton else null, bodyStyle.lineHeight) {
                                Text(text = if (notificationBodyLines > 1) notification.text else notification.text.replace('\n', ' '),
                                    modifier = Modifier.testTag("notification_preview:${notification.key}:body"),
                                    style = bodyStyle.copy(lineHeight = TextUnit.Unspecified),
                                    maxLines = notificationBodyLines, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                }
            }
        }
    }
    trailing?.invoke()
    if (!settings.compactNotificationArrow) popupButton?.invoke(Modifier.size(48.dp))
}

@Composable
private fun NotificationTitleLine(button: (@Composable (Modifier) -> Unit)?, textHeight: TextUnit, content: @Composable () -> Unit) {
    if (button == null) {
        content()
        return
    }
    val lineHeight = with(LocalDensity.current) { textHeight.toDp() }
    val buttonWidth = lineHeight.coerceAtLeast(28.dp)
    Box(Modifier.fillMaxWidth()) {
        Box(Modifier.padding(end = buttonWidth)) { content() }
        // Measure the title first so the button cannot increase the height of its line.
        Box(Modifier.matchParentSize(), contentAlignment = Alignment.TopEnd) {
            button(Modifier.size(width = buttonWidth, height = lineHeight))
        }
    }
}

data class AppRowGestures(
    val onPrepare: (LauncherApp) -> Unit = {},
    val onDrag: (LauncherApp, Rect, Boolean) -> Unit = { _, _, _ -> },
    val onDragEnd: (Boolean) -> Unit = {},
    val onLaunchAt: ((LauncherApp, Rect) -> Unit)? = null,
    val popupsEnabled: Boolean = true,
    val onOpenFirst: ((LauncherApp, Rect) -> Unit)? = null,
    val resolveGesture: ((LauncherApp, PopupGesture, AppNotification?) -> PopupGestureAction?)? = null,
    val onGesture: ((LauncherApp, PopupGesture, Rect, AppNotification?) -> Unit)? = null,
)
