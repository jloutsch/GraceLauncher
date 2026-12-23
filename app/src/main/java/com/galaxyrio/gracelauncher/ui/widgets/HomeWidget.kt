package com.galaxyrio.gracelauncher.ui.widgets

import com.galaxyrio.gracelauncher.ui.theme.WithoutFontShadow

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.util.Log
import android.view.View
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.*
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import com.galaxyrio.gracelauncher.ui.theme.FontShadowText as Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.galaxyrio.gracelauncher.R
import com.galaxyrio.gracelauncher.data.HomeLayout
import com.galaxyrio.gracelauncher.platform.HomeWidgetHost
import com.galaxyrio.gracelauncher.platform.HomeWidgetHostView
import com.galaxyrio.gracelauncher.platform.heightBounds
import com.galaxyrio.gracelauncher.platform.widgetSizeOptions
import kotlinx.coroutines.delay
import kotlin.math.roundToInt

internal data class HostedWidget(
    val host: HomeWidgetHost,
    val info: AppWidgetProviderInfo?,
    val defaultHeight: Int,
    val minHeight: Int,
    val maxHeight: Int,
)

@Stable
internal class WidgetHostState(val host: HomeWidgetHost) {
    var revision by mutableIntStateOf(0)
    // Fork: one view cache per widget stack for the whole Activity, so the same stack on Home and
    // on the Widget Screen moves one view per widget between them instead of freezing one copy.
    private val stackViews = mutableMapOf<String, WidgetViewCache>()
    fun stackViews(stackId: String): WidgetViewCache = stackViews.getOrPut(stackId) { WidgetViewCache() }
    private val stackOwners = mutableMapOf<String, StackViewOwners>()
    fun stackOwners(stackId: String): StackViewOwners = stackOwners.getOrPut(stackId) { StackViewOwners() }

    // Fork: WidgetViewCache reuses a view only for the same info object, so every slot showing a widget
    // gets the same lookup until providers change (revision), not a fresh copy per slot.
    private class CachedInfo(val revision: Int, val provider: String?, val info: AppWidgetProviderInfo?)
    private val infos = mutableMapOf<Int, CachedInfo>()
    fun providerInfo(widgetId: Int, provider: String?, lookup: () -> AppWidgetProviderInfo?): AppWidgetProviderInfo? {
        infos[widgetId]?.takeIf { it.revision == revision && it.provider == provider }?.let { return it.info }
        return lookup().also { infos[widgetId] = CachedInfo(revision, provider, it) }
    }
}

internal val LocalWidgetHost = staticCompositionLocalOf<WidgetHostState?> { null }

/**
 * Fork: false inside a page that is composed but hidden (the drawer while closed, Home while the drawer or a
 * full-screen page covers it). Hidden pages are not placed, so they get no position callbacks to report with.
 */
internal val LocalWidgetSurfaceShown = compositionLocalOf { true }

/**
 * Fork: picks which copy of a widget stack hosts its widget views. The most visible copy wins; on a tie the copy
 * that became visible last wins, so a stack in a pop-up takes over from the same stack on Home behind it.
 */
@Stable
internal class StackViewOwners {
    private class Report(val visible: Float, val since: Long)
    private val reports = mutableStateMapOf<Any, Report>()
    private var sequence = 0L

    /** [visible] is the fraction of the copy inside the window; 0 removes it from the choice. */
    fun report(slot: Any, visible: Float) {
        val previous = reports[slot]
        if (visible <= 0f) { if (previous != null) reports.remove(slot); return }
        // Whole percents, so layout noise during a swipe does not trade the views back and forth.
        val rounded = (visible.coerceAtMost(1f) * 100).roundToInt() / 100f
        if (previous?.visible != rounded) reports[slot] = Report(rounded, previous?.since ?: ++sequence)
    }

    fun remove(slot: Any) { reports.remove(slot) }

    fun owner(): Any? = reports.entries.maxWithOrNull(compareBy({ it.value.visible }, { it.value.since }))?.key
}

/**
 * AppWidgetHost sends a widget's updates only to the view created last for its ID, so a second
 * view would freeze the first. Surfaces that show one widget in several slots (widget stack pages)
 * keep one view per ID here and move it into whichever slot shows it.
 */
internal class WidgetViewCache {
    private class Entry(val info: AppWidgetProviderInfo, val view: HomeWidgetHostView, var owner: Any)
    private val entries = mutableMapOf<Int, Entry>()

    /** The cached view detached from its previous slot, or null when it must be created. */
    fun take(id: Int, info: AppWidgetProviderInfo, owner: Any): HomeWidgetHostView? {
        val entry = entries[id]?.takeIf { it.info === info } ?: return null
        (entry.view.parent as? android.view.ViewGroup)?.removeView(entry.view)
        entry.owner = owner
        return entry.view
    }

    fun keep(id: Int, info: AppWidgetProviderInfo, owner: Any, view: HomeWidgetHostView) { entries[id] = Entry(info, view, owner) }

    /** A slot releasing a view another slot already took must leave its callbacks alone. */
    fun owns(id: Int, owner: Any) = entries[id]?.owner.let { it == null || it === owner }

    /** Drops views for widgets no longer in the stack, handing each to [release] (the host's copy bookkeeping). */
    fun retain(ids: Collection<Int>, release: (HomeWidgetHostView) -> Unit = {}) {
        val keep = ids.toSet()
        entries.entries.removeAll { (id, entry) -> (id !in keep).also { gone -> if (gone) release(entry.view) } }
    }
}

/** Only one listener per Activity/host ID, shared by HOME and pop-up widgets. */
@Composable
internal fun rememberWidgetHost(): WidgetHostState {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val state = remember(context) { WidgetHostState(HomeWidgetHost(context)) }
    val host = state.host
    DisposableEffect(host, lifecycle) {
        fun start() { state.revision++; runCatching { host.startListening() } }
        host.onProvidersUpdated = { state.revision++ }
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> start()
                Lifecycle.Event.ON_STOP -> runCatching { host.stopListening() }
                else -> Unit
            }
        }
        lifecycle.addObserver(observer)
        if (lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) start()
        onDispose { lifecycle.removeObserver(observer); host.onProvidersUpdated = null; runCatching { host.stopListening() } }
    }
    return state
}

@Composable
internal fun rememberHostedWidget(layout: HomeLayout): HostedWidget {
    val context = LocalContext.current
    val density = LocalDensity.current.density
    val state = LocalWidgetHost.current ?: rememberWidgetHost()
    val host = state.host
    val info = remember(layout.widgetId, layout.widgetProvider, state.revision) {
        state.providerInfo(layout.widgetId, layout.widgetProvider) {
            runCatching { AppWidgetManager.getInstance(context).getAppWidgetInfo(layout.widgetId) }
                .getOrNull()?.takeIf { it.provider.flattenToString() == layout.widgetProvider }
        }
    }
    return remember(host, info, density) {
        val bounds = info?.heightBounds(0f, density, 1600, 48)
        HostedWidget(host, info, bounds?.initial ?: 160, bounds?.min ?: 48, bounds?.max ?: 1600)
    }
}

@Composable
internal fun HomeWidget(
    layout: HomeLayout, widget: HostedWidget, height: Int, editing: Boolean,
    enabled: Boolean, hapticsEnabled: Boolean, onLongPress: () -> Unit,
    onDrag: ((Float, Float) -> Unit)? = null, onDragEnd: ((Boolean) -> Unit)? = null,
    onDragStart: ((Float, Float) -> Unit)? = null,
    contentScale: Float = 1f,
    editGesturesEnabled: Boolean = true,
    viewCache: WidgetViewCache? = null,
    previewOnly: Boolean = false,
    /** Fork (#63): when the owner ends the drag (Back, leaving Grace), a widget still held lets go instead of swallowing the next touch. */
    dragActive: Boolean = true,
) = WidgetLongPressConfiguration {
    val density = LocalDensity.current.density
    val slot = remember { Any() }
    val latestLongPress by rememberUpdatedState(onLongPress)
    val latestDragStart by rememberUpdatedState(onDragStart)
    val latestDrag by rememberUpdatedState(onDrag)
    val latestDragEnd by rememberUpdatedState(onDragEnd)
    var size by remember { mutableStateOf(IntSize.Zero) }
    var coordinates by remember { mutableStateOf<LayoutCoordinates?>(null) }
    var view by remember(layout.widgetId) { mutableStateOf<HomeWidgetHostView?>(null) }
    var creationFailed by remember(layout.widgetId, widget.info) { mutableStateOf(false) }
    val scale = contentScale.coerceIn(.5f, 1.5f)
    // The slot never changes size. Measure RemoteViews in inverse-scaled space,
    // then scale its entire contents (including touch coordinates) into that slot.
    val modifier = Modifier.fillMaxWidth().height(height.dp).clipToBounds().onSizeChanged { size = it }.layout { measurable, constraints ->
        val width = constraints.maxWidth
        val outerHeight = constraints.maxHeight
        val child = measurable.measure(Constraints.fixed(
            (width / scale).roundToInt().coerceAtLeast(1), (outerHeight / scale).roundToInt().coerceAtLeast(1)))
        layout(width, outerHeight) {
            child.placeWithLayer(0, 0) {
                scaleX = scale; scaleY = scale; transformOrigin = TransformOrigin(0f, 0f)
            }
        }
    }.onGloballyPositioned { coordinates = it }
    if (widget.info == null || creationFailed) {
        // A failed RemoteViews must still finish/cancel its grid drag. Other surfaces
        // retain their existing tap/hold menu rather than entering a drag without UP.
        val fallback = if (!editGesturesEnabled) modifier else if (onDrag != null) modifier.pointerInput(layout.widgetId, enabled, editing) {
            var previous = Offset.Zero
            if (enabled && !editing) detectDragGesturesAfterLongPress(
                onDragStart = {
                    previous = coordinates?.localToRoot(it) ?: it
                    latestDragStart?.invoke(it.x, it.y) ?: latestLongPress()
                }, onDragEnd = { latestDragEnd?.invoke(false) },
                onDragCancel = { latestDragEnd?.invoke(true) },
            ) { change, _ ->
                val root = coordinates?.localToRoot(change.position) ?: change.position
                change.consume()
                latestDrag?.invoke(root.x - previous.x, root.y - previous.y)
                previous = root
            }
        } else modifier.combinedClickable(enabled = enabled && !editing, onClick = onLongPress, onLongClick = onLongPress)
        Surface(fallback,
            shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceContainer) {
            WithoutFontShadow {
                Text(stringResource(R.string.widget_unavailable), Modifier.padding(20.dp))
            }
        }
    } else key(layout.widgetId, widget.info.provider) {
        AndroidView(
            modifier = modifier,
            factory = { context ->
                viewCache?.take(layout.widgetId, widget.info, slot)?.also { view = it }
                    // A provider may be removed/updated between lookup and creation.
                    ?: runCatching { widget.host.createView(context, layout.widgetId, widget.info) as HomeWidgetHostView }
                    .onSuccess { viewCache?.keep(layout.widgetId, widget.info, slot, it) }
                    .getOrElse {
                        Log.e("GraceWidgetHost", "create failed id=${layout.widgetId} provider=${layout.widgetProvider}", it)
                        creationFailed = true; HomeWidgetHostView(context)
                    }
                    .also { view = it }
            },
            update = {
                it.onWidgetLongPress = if (editGesturesEnabled) ({ latestLongPress() }) else null
                it.onWidgetDragStart = if (!editGesturesEnabled || onDragStart == null) null else { x, y -> latestDragStart?.invoke(x, y) }
                it.onWidgetDrag = { x, y -> latestDrag?.invoke(x, y) }
                it.onWidgetDragEnd = { cancelled -> latestDragEnd?.invoke(cancelled) }
                val interactive = enabled && !editing && !previewOnly
                val becomingInteractive = interactive && !it.interactionEnabled
                it.interactionEnabled = interactive
                if (becomingInteractive) widget.host.promoteView(it)
                it.importantForAccessibility = if (previewOnly) View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
                    else View.IMPORTANT_FOR_ACCESSIBILITY_AUTO
                it.hapticsEnabled = hapticsEnabled
                if (it.paddingLeft != 0 || it.paddingTop != 0 || it.paddingRight != 0 || it.paddingBottom != 0) {
                    it.setPadding(0, 0, 0, 0)
                }
            },
            onRelease = {
                if (viewCache?.owns(layout.widgetId, slot) != false) {
                    it.onWidgetLongPress = null; it.onWidgetDragStart = null; it.onWidgetDrag = null; it.onWidgetDragEnd = null
                }
                // A stack's cached view moves to its next slot (fork); it is released when the cache drops it.
                if (viewCache == null) widget.host.releaseView(it)
                if (view === it) view = null
            },
        )
    }
    LaunchedEffect(view, dragActive) { if (!dragActive) view?.cancelHeldDrag() }
    LaunchedEffect(view, size, editing, density, scale, creationFailed, previewOnly) {
        // A smaller settings preview must not change the provider's size for placed copies.
        if (previewOnly || size.width == 0 || size.height == 0 || creationFailed || widget.info == null) return@LaunchedEffect
        // Avoid flooding providers with RemoteViews rebuilds on every drag frame.
        if (editing) delay(100)
        val hostView = view ?: return@LaunchedEffect
        // Report the actual scaled content space; the container owns all spacing.
        // AppWidgetHostView.updateAppWidgetSize subtracts platform defaults instead;
        // updating the manager directly avoids reporting a width smaller than the view.
        val widthDp = ((size.width / scale).roundToInt() - hostView.paddingLeft - hostView.paddingRight) / density
        val heightDp = ((size.height / scale).roundToInt() - hostView.paddingTop - hostView.paddingBottom) / density
        runCatching {
            val manager = AppWidgetManager.getInstance(hostView.context)
            val options = widgetSizeOptions(widthDp, heightDp)
            val previous = manager.getAppWidgetOptions(layout.widgetId)
            @Suppress("DEPRECATION")
            val changed = options.keySet().any { options.get(it) != previous.get(it) }
            if (changed) manager.updateAppWidgetOptions(layout.widgetId, options)
        }.onFailure { Log.e("GraceWidgetHost", "resize failed id=${layout.widgetId} provider=${layout.widgetProvider} size=${widthDp}x$heightDp", it) }
    }
}
