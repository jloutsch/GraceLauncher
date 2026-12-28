package com.galaxyrio.gracelauncher.ui.components

import android.content.Context
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.graphics.PorterDuff
import android.graphics.Rect as PixelRect
import android.graphics.RectF
import android.graphics.Region
import android.graphics.RegionIterator
import android.os.Build
import android.view.BlurRegion
import android.view.RoundedRectBlurRegion
import android.view.SurfaceHolder
import android.view.SurfaceView
import android.view.View
import android.view.ViewTreeObserver
import androidx.annotation.RequiresApi
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.toSize
import androidx.compose.ui.viewinterop.AndroidView
import com.galaxyrio.gracelauncher.data.NotificationIndicator
import com.galaxyrio.gracelauncher.data.AppStackAppearance
import com.galaxyrio.gracelauncher.data.ShortcutsFoldersSettings
import com.galaxyrio.gracelauncher.ui.theme.rememberWallpaperBlurAvailable
import kotlin.math.PI
import kotlin.math.roundToInt
import kotlin.math.sqrt

internal val LocalNotificationShadeBlur = staticCompositionLocalOf<NotificationShadeBlur?> { null }

internal class NotificationShadeBlur {
    internal val targets = mutableStateListOf<ShadeBlurTarget>()
    internal var host: View? = null
    fun requestUpdate() { host?.postInvalidateOnAnimation() }
}

@Composable
internal fun rememberNotificationShadeBlur(settings: ShortcutsFoldersSettings, visible: Boolean,
    stack: AppStackAppearance? = null): NotificationShadeBlur? {
    val notificationBlur = NotificationIndicator.Shade in settings.notificationIndicators &&
        settings.indicatorStyle.blurShadeBackground && settings.indicatorStyle.shadeBlurRadius > 0
    val stackBlur = stack != null && stack.blurBackground && stack.blurRadius > 0
    if (!visible || Build.VERSION.SDK_INT < Build.VERSION_CODES.CINNAMON_BUN ||
        !(notificationBlur || stackBlur) || !rememberWallpaperBlurAvailable()) return null
    return remember { NotificationShadeBlur() }
}

@Composable
internal fun NotificationShadeBlurSurface(scene: NotificationShadeBlur?, modifier: Modifier) {
    if (scene == null || Build.VERSION.SDK_INT < Build.VERSION_CODES.CINNAMON_BUN) return
    val hasTargets by remember(scene) { derivedStateOf { scene.targets.isNotEmpty() } }
    if (!hasTargets) return
    key(scene) {
        AndroidView(factory = { ShadeBlurSurface(it, scene) }, modifier = modifier)
    }
}

@Composable
internal fun Modifier.notificationShadeBlur(shape: Shape? = null, mask: ImageBitmap? = null,
    radius: Dp? = null): Modifier {
    val scene = LocalNotificationShadeBlur.current ?: return this
    val style = LocalPopupGestureSettings.current.indicatorStyle
    val activeRadius = radius ?: if (style.blurShadeBackground) style.shadeBlurRadius.dp else return this
    if (activeRadius <= 0.dp) return this
    val density = LocalDensity.current
    val direction = LocalLayoutDirection.current
    // Replacing the artwork does not necessarily place the row again.
    val placement = remember { mutableStateOf<LayoutCoordinates?>(null) }
    val target = remember(shape, mask, density, direction, activeRadius) {
        ShadeBlurTarget(mask, placement, with(density) { activeRadius.toPx().coerceIn(0f, 150f) }) { size ->
            shape?.createOutline(size.toSize(), direction, density)
        }
    }
    DisposableEffect(scene, target) {
        scene.targets.add(target)
        scene.requestUpdate()
        onDispose {
            scene.targets.remove(target)
            scene.requestUpdate()
        }
    }
    return onGloballyPositioned {
        placement.value = it
        scene.requestUpdate()
    }
}

internal class ShadeBlurTarget(private val mask: ImageBitmap?, private val placement: State<LayoutCoordinates?>,
    private val radius: Float, private val outlineFor: (IntSize) -> Outline?) {
    private var size = IntSize.Zero
    private var outline: Outline? = null
    private var silhouette: ShadeBlurMask? = null

    fun geometry(surfaceX: Float, surfaceY: Float, viewport: Rect): ShadeBlurGeometry? {
        val node = placement.value?.takeIf { it.isAttached } ?: return null
        val bounds = node.boundsInWindow(clipBounds = false).translate(-surfaceX, -surfaceY)
        val clip = node.boundsInWindow().translate(-surfaceX, -surfaceY).intersect(viewport)
        if (clip.isEmpty || bounds.isEmpty) return null
        return ShadeBlurGeometry(this, node.size, bounds, clip)
    }

    @RequiresApi(37)
    fun appendRegions(geometry: ShadeBlurGeometry, output: MutableList<BlurRegion>) {
        val (_, localSize, bounds, clip) = geometry
        if (size != localSize) {
            size = localSize
            outline = outlineFor(size)
            silhouette = null
        }
        val sx = bounds.width / size.width
        val sy = bounds.height / size.height
        fun place(r: Rect) = Rect(bounds.left + r.left * sx, bounds.top + r.top * sy,
            bounds.left + r.right * sx, bounds.top + r.bottom * sy)
        fun append(rect: Rect, corner: Float = 0f) {
            if (rect.isEmpty) return
            output += RoundedRectBlurRegion().apply {
                setBounds(RectF(rect.left, rect.top, rect.right, rect.bottom))
                setCornerRadii(corner)
                blurRadius = radius
                alpha = 1f
            }
        }
        val rounded = outline as? Outline.Rounded
        when {
            outline is Outline.Rectangle -> append(clip)
            rounded != null && clip == bounds -> append(bounds, rounded.roundRect.topLeftCornerRadius.x * minOf(sx, sy))
            else -> {
                val local = silhouette ?: buildMask().also { silhouette = it }
                val outer = place(local.bounds)
                if (local.corner != null && outer.intersect(clip) == outer) {
                    append(outer, local.corner * minOf(sx, sy))
                } else {
                    for (band in local.bands) append(place(band).intersect(clip))
                }
            }
        }
    }

    private fun buildMask(): ShadeBlurMask {
        val region = Region()
        val path = outline
        if (path != null) {
            region.setPath(Path().apply { addOutline(path) }.asAndroidPath(), Region(0, 0, size.width, size.height))
        } else if (mask != null) {
            val bitmap = mask.asAndroidBitmap()
            val src = if (bitmap.config == Bitmap.Config.HARDWARE) bitmap.copy(Bitmap.Config.ARGB_8888, false) else bitmap
            val scale = minOf(size.width.toFloat() / src.width, size.height.toFloat() / src.height)
            val w = (src.width * scale).roundToInt().coerceAtLeast(1)
            val h = (src.height * scale).roundToInt().coerceAtLeast(1)
            val x = ((size.width - w) / 2f).roundToInt()
            val y = ((size.height - h) / 2f).roundToInt()
            val scaled = Bitmap.createScaledBitmap(src, w, h, true)
            val pixels = IntArray(w * h)
            scaled.getPixels(pixels, 0, w, 0, 0, w, h)
            // The blur sits under the icon's entire backplate, including transparent details inside it.
            for (row in 0 until h) {
                var left = 0
                while (left < w && (pixels[row * w + left] ushr 24) < 128) left++
                if (left == w) continue
                var right = w - 1
                while ((pixels[row * w + right] ushr 24) < 128) right--
                region.op(x + left, y + row, x + right + 1, y + row + 1, Region.Op.UNION)
            }
        }
        return ShadeBlurMask(region, bitmapBackplate = mask != null)
    }
}

/** A bitmap tray often has exactly the same contour as a native rounded rectangle. */
private class ShadeBlurMask(region: Region, bitmapBackplate: Boolean) {
    private val spans = buildList {
        val iterator = RegionIterator(region)
        val r = PixelRect()
        while (iterator.next(r)) add(Rect(r.left.toFloat(), r.top.toFloat(), r.right.toFloat(), r.bottom.toFloat()))
    }
    val bounds = region.bounds.let { Rect(it.left.toFloat(), it.top.toFloat(), it.right.toFloat(), it.bottom.toFloat()) }
    val corner = when {
        region.isEmpty || !bitmapBackplate -> null
        region.isRect -> 0f
        minOf(bounds.width, bounds.height) < 3f -> null
        else -> {
            // A filled round rect omits (4 - pi) * radius² pixels from its bounding box.
            val missing = bounds.width * bounds.height - spans.sumOf { (it.width * it.height).toDouble() }
            val radius = sqrt(missing.coerceAtLeast(0.0) / (4 - PI)).toFloat().coerceAtMost(minOf(bounds.width, bounds.height) / 2f)
            fun contour(inset: Float): Region {
                val r = (radius - inset).coerceAtLeast(0f)
                val path = android.graphics.Path().apply {
                    addRoundRect(bounds.left + inset, bounds.top + inset, bounds.right - inset, bounds.bottom - inset,
                        r, r, android.graphics.Path.Direction.CW)
                }
                return Region().apply { setPath(path, Region(region.bounds)) }
            }
            // The scaled artwork and the compositor can round an antialiased contour one pixel apart.
            radius.takeIf { !contour(1f).op(region, Region.Op.DIFFERENCE) &&
                !Region(region).op(contour(-1f), Region.Op.DIFFERENCE) }
        }
    }

    val bands: List<Rect> by lazy(LazyThreadSafetyMode.NONE) {
        if (!bitmapBackplate || spans.size <= 8) return@lazy spans
        // For a non-round outer contour, use a few broad sections of the filled backplate.
        // Submitting a separate blur region for every pixel row can disable the effect.
        buildList {
            for (i in 0 until 8) {
                val top = bounds.top + (bounds.height * i / 8).roundToInt()
                val bottom = bounds.top + (bounds.height * (i + 1) / 8).roundToInt()
                if (bottom <= top) continue
                val middle = (top + bottom - 1) / 2
                val span = spans.firstOrNull { it.top <= middle && middle < it.bottom } ?: continue
                add(Rect(span.left, top, span.right, bottom))
            }
        }
    }
}

internal data class ShadeBlurGeometry(val target: ShadeBlurTarget, val size: IntSize, val bounds: Rect, val clip: Rect)

/** One transparent surface behind the list. The system samples the actual wallpaper, including live wallpapers. */
@RequiresApi(37)
private class ShadeBlurSurface(context: Context, val scene: NotificationShadeBlur) : SurfaceView(context),
    SurfaceHolder.Callback, ViewTreeObserver.OnPreDrawListener {
    private var lastGeometry: List<ShadeBlurGeometry>? = null
    private val location = IntArray(2)

    init {
        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        holder.setFormat(PixelFormat.TRANSLUCENT)
        holder.addCallback(this)
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        scene.host = this
        viewTreeObserver.addOnPreDrawListener(this)
    }

    override fun onDetachedFromWindow() {
        if (scene.host === this) scene.host = null
        viewTreeObserver.removeOnPreDrawListener(this)
        setBlurRegions(emptyList())
        super.onDetachedFromWindow()
    }

    override fun surfaceCreated(holder: SurfaceHolder) = Unit
    override fun surfaceDestroyed(holder: SurfaceHolder) { lastGeometry = null }
    override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {
        val canvas = holder.lockCanvas() ?: return
        try { canvas.drawColor(android.graphics.Color.TRANSPARENT, PorterDuff.Mode.CLEAR) }
        finally { holder.unlockCanvasAndPost(canvas) }
        lastGeometry = null
        invalidate()
    }

    override fun onPreDraw(): Boolean {
        if (!holder.surface.isValid) return true
        getLocationInWindow(location)
        val viewport = Rect(0f, 0f, width.toFloat(), height.toFloat())
        val geometry = scene.targets.mapNotNull { it.geometry(location[0].toFloat(), location[1].toFloat(), viewport) }
        if (geometry != lastGeometry) {
            setBlurRegions(buildList { for (item in geometry) item.target.appendRegions(item, this) })
            lastGeometry = geometry
        }
        return true
    }
}
