package com.galaxyrio.gracelauncher.ui.components

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.statusBarsIgnoringVisibility
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import com.galaxyrio.gracelauncher.data.ListAppearance
import com.galaxyrio.gracelauncher.data.ListTextAppearance
import com.galaxyrio.gracelauncher.data.NotificationTextAppearance
import com.galaxyrio.gracelauncher.data.NotificationTextLocation
import com.galaxyrio.gracelauncher.ui.theme.LocalLauncherAppearance
import com.galaxyrio.gracelauncher.ui.theme.rememberAppFontFamily
import com.galaxyrio.gracelauncher.ui.theme.resolvedFontColor

internal val LocalListAppearance = staticCompositionLocalOf { ListAppearance() }

// Rows add their own content inset. Keep the shared/home column centered on the screen.
internal val ListAppearance.horizontalPadding: Dp
    get() = (sidePadding.dp - LauncherLayout.ContentInset).coerceAtLeast(0.dp)
// Only the app list reserves extra space for the alphabet rail, at logical End in RTL too.
internal val ListAppearance.appListEndPadding: Dp get() = horizontalPadding + 20.dp

@Composable
internal fun listLabelStyle(
    onWallpaper: Boolean = true,
    text: ListTextAppearance = LocalListAppearance.current.appNameText,
): TextStyle {
    val wallpaper = LocalLauncherAppearance.current
    // List color overrides belong to wallpaper rows; Surface-backed labels always use onSurface.
    val color = if (onWallpaper) resolvedFontColor(text.color, onWallpaper = true)
        else MaterialTheme.colorScheme.onSurface
    return MaterialTheme.typography.bodyLarge.copy(fontFamily = rememberAppFontFamily(text.fontId),
        fontSize = text.size.sp, lineHeight = (text.size * 1.5f).sp, fontWeight = FontWeight.Normal,
        color = color, letterSpacing = 0.2.sp, shadow = if (onWallpaper) wallpaper.textShadow else null)
}

@Composable
internal fun NotificationTextAppearance.displayColor(location: NotificationTextLocation, body: Boolean): Color =
    resolvedFontColor(colorAt(location), fallback = location.defaultColor(body))
        .copy(alpha = opacityAt(location) / 100f)

@Composable
internal fun NotificationTextAppearance.displayStyle(location: NotificationTextLocation, body: Boolean, base: TextStyle): TextStyle {
    val text = typographyAt(location)
    val lineHeight = if (location == NotificationTextLocation.Popup) base.lineHeight * (text.size / base.fontSize.value)
        else ((text.size + 2) * 1.5f).sp
    return base.copy(fontFamily = rememberAppFontFamily(text.fontId), fontSize = text.size.sp,
        lineHeight = lineHeight, color = displayColor(location, body))
}

/** Shared desktop columns, including the otherwise invisible touch surfaces. */
internal object LauncherLayout {
    val ContentInset = 8.dp
    // Pop-up rows and hosted widgets share the same icon-leading edge.
    val PopupOuterInset = 6.dp
    val PopupContentInset = 12.dp
    val PopupIconInset = PopupOuterInset + PopupContentInset
    val AgendaContentInset = 30.dp
    val IconLabelGap = 20.dp
    val RowMinHeight = 56.dp
    val RowShape = RoundedCornerShape(18.dp)
    // Roughly two status bars tall; keep the fade independent of inset variations.
    val TopFadeHeight = 56.dp
}

/** Reserve one stable top safe area, whether the status bar is currently shown or not. */
@Composable
@OptIn(ExperimentalLayoutApi::class)
internal fun stableStatusBarInset(): Dp {
    val density = LocalDensity.current
    return with(density) {
        maxOf(WindowInsets.statusBarsIgnoringVisibility.getTop(density), WindowInsets.displayCutout.getTop(density)).toDp()
    }
}

/** The retained desktop keeps its scroll geometry while an overlay owns the keyboard. */
@Composable
internal fun desktopBottomInset(): Dp =
    WindowInsets.systemBars.union(WindowInsets.displayCutout).asPaddingValues().calculateBottomPadding()

/** Fade only foreground content, never paint a status-bar-colored strip over the wallpaper. */
internal fun Modifier.statusBarContentFade(height: Dp = LauncherLayout.TopFadeHeight): Modifier =
    if (height <= 0.dp) this else graphicsLayer {
        compositingStrategy = CompositingStrategy.Offscreen
    }.drawWithCache {
        val fadeHeight = height.toPx().coerceAtMost(size.height)
        val mask = Brush.verticalGradient(
            colors = listOf(Color.Transparent, Color.Black),
            startY = 0f,
            endY = fadeHeight,
        )
        onDrawWithContent {
            drawContent()
            drawRect(mask, size = Size(size.width, fadeHeight), blendMode = BlendMode.DstIn)
        }
    }
