package com.galaxyrio.gracelauncher.ui.drawer

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import com.galaxyrio.gracelauncher.ui.theme.FontShadowText as Text
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.galaxyrio.gracelauncher.data.LauncherApp
import com.galaxyrio.gracelauncher.data.LauncherFolder
import com.galaxyrio.gracelauncher.data.PrivateSpaceFolderId
import com.galaxyrio.gracelauncher.data.notifications.AppNotification
import com.galaxyrio.gracelauncher.R
import com.galaxyrio.gracelauncher.ui.components.AppRowGestures
import com.galaxyrio.gracelauncher.ui.components.AppListSectionHeader
import com.galaxyrio.gracelauncher.ui.components.LauncherAppRow
import com.galaxyrio.gracelauncher.ui.components.FolderRow
import com.galaxyrio.gracelauncher.ui.components.LauncherLayout
import com.galaxyrio.gracelauncher.ui.components.LocalListAppearance
import com.galaxyrio.gracelauncher.ui.components.horizontalPadding
import com.galaxyrio.gracelauncher.ui.components.appListEndPadding
import com.galaxyrio.gracelauncher.ui.components.stableStatusBarInset
import com.galaxyrio.gracelauncher.ui.components.desktopBottomInset
import com.galaxyrio.gracelauncher.ui.theme.LocalLauncherAppearance
import com.galaxyrio.gracelauncher.ui.settings.categoryLabel
import kotlinx.coroutines.flow.first

@Composable
fun AppDrawerScreen(
    model: AppListModel,
    listState: LazyListState,
    selectedLetter: String?,
    topSpace: Dp,
    onLaunchApp: (LauncherApp) -> Unit,
    onAppDetails: (LauncherApp) -> Unit,
    onAppShortcuts: (LauncherApp, Rect) -> Unit,
    modifier: Modifier = Modifier,
    rowGestures: AppRowGestures = AppRowGestures(),
    highlightedAppKey: String? = null,
    onOpenFolder: (LauncherFolder, Rect) -> Unit = { _, _ -> },
    onEditFolder: (LauncherFolder) -> Unit = {},
    onFolderDrag: (LauncherFolder, Rect, Boolean) -> Unit = { _, _, _ -> },
    onFolderDragEnd: (Boolean) -> Unit = {},
    notificationsFor: (LauncherApp) -> List<AppNotification> = { emptyList() },
    folderApps: Map<String, LauncherApp> = emptyMap(),
    appStackContent: (@Composable (LauncherFolder) -> Unit)? = null,
    privateExpanded: Boolean = false,
    privateAppsPublic: Boolean = false,
    privateLoading: Boolean = false,
    privateFailed: Boolean = false,
    onPrivateSpaceSettings: () -> Unit = {},
    onRetryPrivateSpace: () -> Unit = {},
    workExpanded: Boolean = false,
    onWorkProfileSettings: () -> Unit = {},
    folderNotificationPreviews: (LauncherApp) -> List<AppNotification> = notificationsFor,
    wideLayout: Boolean = false,
    dualColumn: Boolean = false,
) {
    val appearance = LocalLauncherAppearance.current
    val listAppearance = LocalListAppearance.current
    val density = LocalDensity.current
    val bottomInset = desktopBottomInset()
    val safeTop = with(density) { (stableStatusBarInset() + 12.dp)
        .coerceAtLeast(LauncherLayout.TopFadeHeight).roundToPx() }
    val rows = model.rows(dualColumn)
    // LazyListState restores a row index across rotation. Keep the same leading
    // app or heading even if it moves to the second cell of a differently packed row.
    var previousDualColumn by rememberSaveable { mutableStateOf(dualColumn) }
    if (previousDualColumn != dualColumn && rows.isNotEmpty()) {
        val previousIndex = listState.firstVisibleItemIndex
        val offset = listState.firstVisibleItemScrollOffset
        val anchor = model.rows(previousDualColumn).getOrNull(previousIndex)?.first?.key
        val target = rows.indexOfFirst { it.first.key == anchor || it.second?.key == anchor }
        SideEffect {
            previousDualColumn = dualColumn
            if (anchor != null && target >= 0) listState.requestScrollToItem(target, offset)
        }
    }
    val currentRows by rememberUpdatedState(rows)
    val currentPrivateLoading by rememberUpdatedState(privateLoading)
    var lastSelectedLetter by remember { mutableStateOf(selectedLetter) }
    SideEffect { if (selectedLetter != null) lastSelectedLetter = selectedLetter }
    // Share one fade clock across all rows, including those composed after
    // release. The selected section stays opaque and every row keeps its height.
    val releasedItemsAlpha = animateFloatAsState(
        targetValue = if (selectedLetter == null) 1f else 0f,
        animationSpec = if (selectedLetter == null) tween(180) else snap(),
        label = "alphabetReleaseFade",
    )
    LaunchedEffect(privateExpanded, workExpanded) {
        if (!privateExpanded && !workExpanded) return@LaunchedEffect
        val expandedId = if (workExpanded) com.galaxyrio.gracelauncher.data.WorkProfileFolderId else PrivateSpaceFolderId
        withFrameNanos { }
        // Position this opening once, after its initial contents have been laid
        // out. Later package/icon refreshes must leave the user's scroll alone.
        snapshotFlow {
            (workExpanded || !currentPrivateLoading || currentRows.any { it.first is DrawerItem.PrivateApp }) &&
                listState.layoutInfo.totalItemsCount == currentRows.size &&
                listState.layoutInfo.viewportEndOffset > listState.layoutInfo.viewportStartOffset
        }.first { it }
        val expandedRows = currentRows
        val index = expandedRows.indexOfFirst {
            val item = it.first
            item is DrawerItem.Folder && item.section == FolderSection && item.folder.id == expandedId
        }
        if (index < 0) return@LaunchedEffect
        val viewport = listState.layoutInfo.viewportEndOffset - listState.layoutInfo.viewportStartOffset
        val rowHeight = listState.layoutInfo.visibleItemsInfo.firstOrNull { it.key == expandedRows[index].first.key }?.size
            ?: with(density) { LauncherLayout.RowMinHeight.roundToPx() }
        val blockSize = 1 + expandedRows.drop(index + 1).takeWhile {
            it.first.section == FolderSection && it.first !is DrawerItem.Folder
        }.size
        val blockHeight = rowHeight * blockSize
        val desiredTop = (viewport - blockHeight - with(density) { (24.dp + bottomInset).roundToPx() }).coerceAtLeast(safeTop)
        // Short lists settle against the real bottom inset; tall lists start with
        // the Private row in view and continue below it in this same LazyColumn.
        listState.animateScrollToItem(index, with(density) { topSpace.roundToPx() } - desiredTop)
    }
    LazyColumn(
        state = listState,
        modifier = modifier
            .fillMaxSize()
            .testTag("app_drawer"),
        // Scrollable leading space, not padding on the viewport: earlier groups
        // may occupy this area after jumping to a later letter. The small, real
        // bottom inset lets LazyColumn naturally clamp sections near the end
        // without clipping scrolling rows above the navigation bar.
        contentPadding = PaddingValues(
            start = if (wideLayout) 0.dp else listAppearance.horizontalPadding,
            end = if (wideLayout) 0.dp else listAppearance.appListEndPadding,
            top = topSpace,
            bottom = 24.dp + bottomInset,
        ),
        userScrollEnabled = selectedLetter == null,
    ) {
        items(
            items = rows,
            key = { it.first.key },
            contentType = { when (it.first) {
                is DrawerItem.Header -> "header"
                is DrawerItem.App, is DrawerItem.PrivateApp -> "app"
                is DrawerItem.Folder -> "folder"
                DrawerItem.PrivateStatus, DrawerItem.WorkStatus -> "status"
            } },
        ) { row ->
            // Keep every row's key and measured height. Hiding a group must
            // not change scroll bounds or move the selected header on release.
            val section = row.first.section
            DrawerCells(row, dualColumn, Modifier.retainItemSpace(selectedLetter == null || section == selectedLetter)
                .then(if (row.first is DrawerItem.PrivateApp) Modifier.animateItem(fadeOutSpec = null) else Modifier)
                .graphicsLayer {
                    alpha = if (selectedLetter == null && section != lastSelectedLetter) releasedItemsAlpha.value else 1f
                }) { item ->
                when (item) {
                    is DrawerItem.Header -> {
                        val category = model.categorySections[item.section]
                        AppListSectionHeader(
                            label = if (category != null) categoryLabel(category) else when (item.section) {
                                FolderSection -> stringResource(R.string.drawer_folders)
                                GraceSection -> stringResource(R.string.app_name)
                                else -> item.section
                            },
                            modifier = Modifier.testTag("section:${item.section}")
                                .then(if (dualColumn) Modifier.fillMaxWidth() else Modifier), icon = category?.icon,
                        )
                    }
                    is DrawerItem.App -> LauncherAppRow(
                        showLabel = listAppearance.showNames(favorites = false, insideFolder = item.section == FolderSection),
                        app = item.app,
                        onClick = { onLaunchApp(item.app) },
                        onLongClick = { onAppDetails(item.app) },
                        onSwipeRight = { onAppShortcuts(item.app, it) },
                        gestures = rowGestures,
                        highlighted = highlightedAppKey == item.app.key,
                        notifications = notificationsFor(item.app),
                    )
                    is DrawerItem.Folder -> if ((item.folder.isAppStack || item.folder.isWidgetStack) && appStackContent != null) appStackContent(item.folder) else FolderRow(
                        showLabel = listAppearance.showNames(favorites = false),
                        folder = item.folder,
                        app = folderApps[item.folder.id] ?: item.folder.asApp(),
                        notifications = folderNotificationPreviews(folderApps[item.folder.id] ?: item.folder.asApp()),
                        highlighted = highlightedAppKey == item.folder.key,
                        onOpen = { onOpenFolder(item.folder, it) },
                        onLongClick = { onEditFolder(item.folder) },
                        onDrag = { bounds, expanded -> onFolderDrag(item.folder, bounds, expanded) },
                        onDragEnd = onFolderDragEnd,
                        gestures = rowGestures,
                    )
                    is DrawerItem.PrivateApp -> LauncherAppRow(
                        showLabel = listAppearance.showNames(favorites = false, insideFolder = true),
                        app = item.app, onClick = { onLaunchApp(item.app) }, onLongClick = { onAppDetails(item.app) },
                        onSwipeRight = { if (privateAppsPublic) onAppShortcuts(item.app, it) },
                        gestures = if (privateAppsPublic) rowGestures else AppRowGestures(onLaunchAt = rowGestures.onLaunchAt, popupsEnabled = false),
                        highlighted = highlightedAppKey == item.app.key,
                    )
                    DrawerItem.WorkStatus -> Column(Modifier.padding(start = LauncherLayout.ContentInset, bottom = 12.dp)) {
                        Text(stringResource(R.string.work_profile_no_apps), Modifier.padding(vertical = 12.dp), color = appearance.text,
                            style = MaterialTheme.typography.bodyMedium.copy(shadow = appearance.textShadow))
                        TextButton(onClick = onWorkProfileSettings) { Text(stringResource(R.string.work_profile_setup), color = appearance.text) }
                    }
                    DrawerItem.PrivateStatus -> Column(Modifier.padding(start = LauncherLayout.ContentInset, bottom = 12.dp)) {
                        Text(stringResource(when { privateLoading -> R.string.private_space_loading
                            privateFailed -> R.string.private_space_unavailable; else -> R.string.private_space_empty }),
                            Modifier.padding(vertical = 12.dp), color = appearance.text,
                            style = MaterialTheme.typography.bodyMedium.copy(shadow = appearance.textShadow))
                        if (!privateLoading) TextButton(onClick = if (privateFailed) onRetryPrivateSpace else onPrivateSpaceSettings) {
                            Text(stringResource(if (privateFailed) R.string.retry else R.string.private_space_setup), color = appearance.text)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DrawerCells(row: DrawerRow, dualColumn: Boolean, modifier: Modifier, content: @Composable (DrawerItem) -> Unit) {
    if (!dualColumn || row.first is DrawerItem.Header) {
        Box(modifier) { content(row.first) }
        return
    }
    Row(modifier.fillMaxWidth()) {
        Box(Modifier.weight(1f)) { content(row.first) }
        // Reserve the right cell even at an odd section end. Both cells keep
        // their own row inset, and the tallest determines the next row's origin.
        Box(Modifier.weight(1f)) {
            row.second?.let { item -> key(item.key) { content(item) } }
        }
    }
}

private fun Modifier.retainItemSpace(visible: Boolean): Modifier =
    // Unlike alpha=0, not placing a child also removes its invisible hit targets.
    // Clear descendants from TalkBack while retaining the complete list geometry.
    then(if (visible) Modifier else Modifier.clearAndSetSemantics {}).layout { measurable, constraints ->
        val placeable = measurable.measure(constraints)
        layout(placeable.width, placeable.height) {
            if (visible) placeable.placeRelative(0, 0)
        }
    }
