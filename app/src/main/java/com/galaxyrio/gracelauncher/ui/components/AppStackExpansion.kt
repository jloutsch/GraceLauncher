package com.galaxyrio.gracelauncher.ui.components

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput

internal enum class AppStackSurface { Home, Drawer, WidgetScreen, Popup }

internal class AppStackExpansion {
    var openStack by mutableStateOf<Pair<AppStackSurface, String>?>(null)
        private set

    fun isOpen(surface: AppStackSurface, key: String) = openStack?.let { it.first == surface && it.second == key } == true
    fun expand(surface: AppStackSurface, key: String) { openStack = surface to key }
    fun collapse() { openStack = null }
}

internal val LocalAppStackExpansion = staticCompositionLocalOf<AppStackExpansion?> { null }

/** Observe taps even on native widgets and consumed buttons. Leave the target's click and scroll handlers in charge. */
internal fun Modifier.collapseAppStackOnTap(expansion: AppStackExpansion) = pointerInput(expansion) {
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
        val openAtDown = expansion.openStack ?: return@awaitEachGesture
        do {
            val event = awaitPointerEvent(PointerEventPass.Initial)
            val change = event.changes.singleOrNull() ?: return@awaitEachGesture
            if (change.id != down.id || (change.position - down.position).getDistance() > viewConfiguration.touchSlop)
                return@awaitEachGesture
            if (!change.pressed) {
                // The release can open a different stack or close this one. Let that click run first.
                awaitPointerEvent(PointerEventPass.Final)
                if (expansion.openStack == openAtDown) expansion.collapse()
                break
            }
        } while (true)
    }
}
