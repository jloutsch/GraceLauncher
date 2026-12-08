package com.galaxyrio.gracelauncher.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import com.galaxyrio.gracelauncher.ui.theme.FontShadowText as Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.constrainHeight
import androidx.compose.ui.unit.constrainWidth
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.galaxyrio.gracelauncher.data.CategoryIcon

/** The real drawer and appearance preview share one offset for every section heading. */
@Composable
internal fun AppListSectionHeader(label: String, modifier: Modifier = Modifier, icon: CategoryIcon? = null) {
    val list = LocalListAppearance.current
    // Keep the drawer's section anchor, but remove the heading's entire height in both surfaces.
    if (list.hideSymbol) return
    val lineHeight = (list.symbolText.size * 4f / 3f).sp
    val style = listLabelStyle(text = list.symbolText).copy(lineHeight = lineHeight, letterSpacing = 0.sp)
    val headerModifier = modifier.heightIn(min = 44.dp)
        .absoluteOffset(x = list.symbolHorizontalOffset.dp)
        .padding(start = LauncherLayout.ContentInset, end = LauncherLayout.ContentInset, top = 12.dp)
        .semantics { heading() }
    if (icon == null) Text(label, headerModifier, style = style)
    else {
        val letterSize = rememberTextMeasurer().measure("C", style = style, maxLines = 1).size
        val iconSize = with(LocalDensity.current) { lineHeight.toDp() }
        Box(headerModifier) {
            // Preserve the letter column when a wider symbol replaces its glyph.
            CategoryIndicator(icon, Modifier.layout { measurable, constraints ->
                val indicator = measurable.measure(constraints)
                val width = constraints.constrainWidth(letterSize.width)
                val height = constraints.constrainHeight(maxOf(letterSize.height, indicator.height))
                layout(width, height) {
                    indicator.placeRelative((width - indicator.width) / 2, (height - indicator.height) / 2)
                }
            }.size(iconSize), tint = style.color, contentDescription = label)
        }
    }
}
