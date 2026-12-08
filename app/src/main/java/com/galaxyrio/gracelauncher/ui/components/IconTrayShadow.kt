package com.galaxyrio.gracelauncher.ui.components

import android.graphics.Color as AndroidColor
import android.graphics.drawable.AdaptiveIconDrawable
import android.graphics.drawable.ColorDrawable
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.dropShadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asComposePath
import androidx.compose.ui.graphics.shadow.Shadow
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp
import com.galaxyrio.gracelauncher.data.IconDesign
import com.galaxyrio.gracelauncher.data.IconShape
import com.galaxyrio.gracelauncher.data.icons.iconShapePath
import com.galaxyrio.gracelauncher.ui.theme.LocalFontColors
import com.galaxyrio.gracelauncher.ui.theme.LocalWallpaperFontColor
import kotlin.math.roundToInt

/** A shadow is drawn behind the artwork, outside its clip, without resizing the icon or its touch target. */
@Composable
internal fun Modifier.iconTrayShadow(design: IconDesign?, previewScale: Float = 1f): Modifier {
    if (design == null) return this
    val shape = remember(design.shape, design.cookieSides, design.pebbleRoundness, design.squareCornerRadius,
        design.squareAspectRatio, LocalConfiguration.current) {
        if (design.shape == IconShape.None) {
            val adaptive = AdaptiveIconDrawable(ColorDrawable(AndroidColor.BLACK), null)
            GenericShape { bounds, _ ->
                adaptive.setBounds(0, 0, bounds.width.roundToInt(), bounds.height.roundToInt())
                addPath(adaptive.iconMask.asComposePath())
            }
        } else GenericShape { bounds, _ ->
            addPath(iconShapePath(design.shape, design.cookieSides, bounds.minDimension, design.pebbleRoundness,
                design.squareCornerRadius, design.squareAspectRatio).asComposePath())
        }
    }
    val shadow = design.trayShadow
    val scheme = MaterialTheme.colorScheme
    val color = Color(shadow.color.resolve(scheme.primary.toArgb(), colorScheme = scheme, fontColors = LocalFontColors.current,
        wallpaperColor = LocalWallpaperFontColor.current.toArgb()))
    return dropShadow(shape, Shadow(radius = (shadow.blur * previewScale).dp, spread = (shadow.spread * previewScale).dp,
        color = color.copy(alpha = color.alpha * shadow.opacity / 100f),
        offset = DpOffset((shadow.offsetX * previewScale).dp, (shadow.offsetY * previewScale).dp)))
}
