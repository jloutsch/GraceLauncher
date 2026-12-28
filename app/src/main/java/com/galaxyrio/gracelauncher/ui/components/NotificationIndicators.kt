package com.galaxyrio.gracelauncher.ui.components

import android.graphics.Paint
import android.os.Build
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asComposePath
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.colorResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.galaxyrio.gracelauncher.R
import com.galaxyrio.gracelauncher.data.AppStackInset
import com.galaxyrio.gracelauncher.data.IconDisplaySettings
import com.galaxyrio.gracelauncher.data.IconDisplayStyle
import com.galaxyrio.gracelauncher.data.IconShape
import com.galaxyrio.gracelauncher.data.LauncherApp
import com.galaxyrio.gracelauncher.data.NotificationIndicator
import com.galaxyrio.gracelauncher.data.notifications.AppNotification
import com.galaxyrio.gracelauncher.data.icons.ItemIconStore
import com.galaxyrio.gracelauncher.data.icons.iconShapePath
import com.galaxyrio.gracelauncher.ui.theme.LocalLauncherAppearance
import com.galaxyrio.gracelauncher.ui.theme.LocalLauncherPaletteMode
import com.galaxyrio.gracelauncher.ui.theme.LocalWallpaperIsDark
import kotlin.math.roundToInt

@Composable
internal fun IconDisplaySettings.dotOutlineShape(): Shape =
    remember(dotShape, dotCookieSides, dotPebbleRoundness, dotSquareCornerRadius, dotSquareAspectRatio) {
        if (dotShape == IconShape.Circle || dotShape == IconShape.None) CircleShape
        else GenericShape { bounds, _ ->
            addPath(iconShapePath(dotShape, dotCookieSides, bounds.minDimension,
                dotPebbleRoundness, dotSquareCornerRadius, dotSquareAspectRatio).asComposePath())
        }
    }

@Composable
private fun indicatorAppColors(app: LauncherApp): Pair<Int, Int>? {
    val seed = app.originalIconColor ?: return null
    if (!LocalPopupGestureSettings.current.indicatorStyle.useAppColor) return null
    val mode = LocalLauncherPaletteMode.current
    val context = LocalContext.current
    return remember(context, seed, mode.dark, mode.style) { ItemIconStore.get(context).appColors(seed, mode.dark, mode.style) }
}

@Composable
private fun themeNotificationDotColor(): Color {
    val mode = LocalLauncherPaletteMode.current
    // Launcher3's notificationDotColor uses the third system accent at tone 80 (light) or 90 (dark).
    return if (mode.dynamic && Build.VERSION.SDK_INT >= 31) {
        colorResource(if (mode.dark) android.R.color.system_accent3_100 else android.R.color.system_accent3_200)
    } else if (mode.dark) MaterialTheme.colorScheme.tertiaryFixed else MaterialTheme.colorScheme.tertiaryFixedDim
}

internal fun List<AppNotification>.notificationBadgeCount(showCount: Boolean): Int = when {
    isEmpty() -> 0
    !showCount -> 1
    else -> sumOf { it.badgeCount.coerceAtLeast(1).toLong() }.coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
}

@Composable
internal fun NotificationDot(app: LauncherApp, iconSize: Dp, count: Int, modifier: Modifier, showCount: Boolean) {
    val appColors = indicatorAppColors(app)
    val fill = appColors?.let { Color(it.first) } ?: themeNotificationDotColor()
    val badge = modifier.testTag("notification_dot:${app.key}")
    if (!showCount) {
        val diameter = (iconSize * .228f).coerceAtLeast(3.dp)
        val inset = iconSize * .032f
        Box(badge.offset(x = -inset, y = inset).size(diameter).background(fill, CircleShape))
        return
    }
    val label = stringResource(if (count > 99) R.string.notification_badge_overflow else R.string.notification_badge_number,
        count.coerceAtMost(99))
    // Launcher3 BadgeRenderer sizes the pill and the platform's regular digits relative to the icon.
    val height = iconSize * .38f
    val width = height + iconSize * (.12f * (label.length - 1))
    val textSizePx = with(LocalDensity.current) { (iconSize * .26f).toPx() }
    val ink = appColors?.let { Color(it.second) } ?: MaterialTheme.colorScheme.onTertiaryFixed
    val paint = remember(textSizePx, ink) {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textAlign = Paint.Align.CENTER
            textSize = textSizePx
            color = ink.toArgb()
        }
    }
    val digitHeight = remember(paint) { android.graphics.Rect().also { paint.getTextBounds("0", 0, 1, it) }.height() }
    // DotRenderer anchors the center on the icon's 45-degree contour. A wider count grows on both sides.
    val anchorInset = iconSize * .1464466f
    Canvas(modifier.wrapContentSize(Alignment.TopEnd, unbounded = true)
        .offset(x = width / 2 - anchorInset, y = anchorInset - height / 2)
        .size(width, height).testTag("notification_dot:${app.key}").background(fill, CircleShape)) {
        drawContext.canvas.nativeCanvas.drawText(label, size.width / 2, (size.height + digitHeight) / 2, paint)
    }
}

@Composable
internal fun NotificationFrame(app: LauncherApp, display: IconDisplaySettings, indicators: Set<NotificationIndicator>,
    iconSize: Dp, iconOnly: Boolean, outlineRadius: Dp?, modifier: Modifier) {
    val outline = NotificationIndicator.Outline in indicators
    val shade = NotificationIndicator.Shade in indicators
    val stroke = 2.dp
    val appColor = indicatorAppColors(app)?.let { Color(it.first) }
    val primary = appColor ?: themeNotificationDotColor()
    val shadeBase = appColor ?: if (LocalWallpaperIsDark.current) Color.Black else Color.White
    val fill = shadeBase.copy(alpha = LocalPopupGestureSettings.current.indicatorStyle.shadeOpacity / 100f)
    val appearance = LocalLauncherAppearance.current
    val frame = Modifier.testTag("notification_frame:${app.key}")
    @Composable
    fun Modifier.frameShape(shape: Shape) =
        then(if (shade) Modifier.notificationShadeBlur(shape).background(fill, shape) else Modifier)
            .then(if (outline) Modifier.border(stroke, primary, shape) else Modifier)

    if (!iconOnly) {
        Box(modifier.then(frame).frameShape(RoundedCornerShape(outlineRadius ?: appStackCornerRadius(iconSize))))
        return
    }
    if (display.style == IconDisplayStyle.Dot) {
        val dotSize = display.dotSize.dp * (appearance.iconSize / 100f)
        Box(modifier, contentAlignment = Alignment.Center) {
            Box(frame.size(dotSize + AppStackInset.dp * 2).frameShape(outlineRadius?.let { RoundedCornerShape(it) } ?: display.dotOutlineShape()))
        }
        return
    }
    val mask = app.icon.takeUnless { appearance.themedIcons && app.monochromeIcon != null }
    if (outlineRadius != null) {
        Box(modifier, contentAlignment = Alignment.Center) {
            Box(frame.aspectRatio(mask?.let { it.width.toFloat() / it.height } ?: 1f).frameShape(RoundedCornerShape(outlineRadius)))
        }
        return
    }
    if (mask == null) {
        Box(modifier.then(frame).frameShape(CircleShape))
        return
    }
    // Like the stack ripple, use the finished artwork's alpha so packs and per-app designs retain their silhouette.
    // Isolate the cutout from the wallpaper and the actual icon, which is drawn by the row above this frame.
    Box(modifier.then(frame)
        .then(if (shade) Modifier.notificationShadeBlur(mask = mask) else Modifier)
        .then(if (outline) Modifier.graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen } else Modifier)
        .drawWithCache {
            // AppIcon's Image uses ContentScale.Fit, including for non-square pack artwork.
            val scale = minOf(size.width / mask.width, size.height / mask.height)
            val outer = IntSize((mask.width * scale).roundToInt(), (mask.height * scale).roundToInt())
            val origin = IntOffset(((size.width - outer.width) / 2).roundToInt(), ((size.height - outer.height) / 2).roundToInt())
            val inset = stroke.roundToPx().coerceAtMost(minOf(outer.width, outer.height) / 2)
            val inner = IntSize(outer.width - inset * 2, outer.height - inset * 2)
            val outlineTint = ColorFilter.tint(primary)
            val shadeTint = ColorFilter.tint(fill)
            onDrawBehind {
                if (outline) {
                    drawImage(mask, dstOffset = origin, dstSize = outer, colorFilter = outlineTint)
                    drawImage(mask, dstOffset = origin + IntOffset(inset, inset), dstSize = inner, blendMode = BlendMode.DstOut)
                }
                if (shade) drawImage(mask, dstOffset = origin, dstSize = outer, colorFilter = shadeTint,
                    blendMode = if (outline) BlendMode.DstOver else BlendMode.SrcOver)
            }
        })
}
