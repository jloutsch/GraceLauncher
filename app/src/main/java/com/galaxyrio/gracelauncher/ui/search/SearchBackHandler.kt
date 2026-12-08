package com.galaxyrio.gracelauncher.ui.search

import android.os.Build
import android.os.CancellationSignal
import android.view.View
import androidx.activity.compose.LocalActivity
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.util.lerp
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsAnimationControlListenerCompat
import androidx.core.view.WindowInsetsAnimationControllerCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.navigationevent.NavigationEvent
import androidx.navigationevent.NavigationEventDispatcher
import androidx.navigationevent.NavigationEventHandler
import androidx.navigationevent.NavigationEventInfo
import androidx.navigationevent.compose.LocalNavigationEventDispatcherOwner
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

@Composable
internal fun rememberSearchBackProgress(onStart: () -> Unit, onDismiss: () -> Unit): Float {
    val dispatcher = checkNotNull(LocalNavigationEventDispatcherOwner.current).navigationEventDispatcher
    val view = LocalView.current
    val window = LocalActivity.current?.window
    val scope = rememberCoroutineScope()
    val keyboard by rememberUpdatedState(LocalSoftwareKeyboardController.current)
    val start by rememberUpdatedState(onStart)
    val dismiss by rememberUpdatedState(onDismiss)
    val handler = remember(view, window, scope) {
        SearchBackHandler(scope, view, window?.let { WindowCompat.getInsetsController(it, view) },
            onStart = { start() }, hideKeyboard = { keyboard?.hide() }, onDismiss = { dismiss() })
    }
    LifecycleStartEffect(dispatcher, handler) {
        // Own the gesture above the IME so one back can close both the field and its results.
        dispatcher.addHandler(handler, NavigationEventDispatcher.PRIORITY_OVERLAY)
        onStopOrDispose {
            handler.remove()
            handler.reset()
        }
    }
    return handler.progress
}

private class SearchBackHandler(
    private val scope: CoroutineScope,
    private val view: View,
    private val insets: WindowInsetsControllerCompat?,
    private val onStart: () -> Unit,
    private val hideKeyboard: () -> Unit,
    private val onDismiss: () -> Unit,
) : NavigationEventHandler<NavigationEventInfo>(NavigationEventInfo.None, isBackEnabled = true) {
    var progress by mutableFloatStateOf(0f)
        private set
    private var settleJob: Job? = null
    private var closing = false
    private var request: CancellationSignal? = null
    private var ime: WindowInsetsAnimationControllerCompat? = null

    override fun onBackStarted(event: NavigationEvent) {
        if (closing) return
        settleJob?.cancel()
        onStart()
        update(event.progress)
        val type = WindowInsetsCompat.Type.ime()
        if (Build.VERSION.SDK_INT < 30 || insets == null || request != null ||
            ViewCompat.getRootWindowInsets(view)?.isVisible(type) != true) return

        val signal = CancellationSignal()
        request = signal
        insets.controlWindowInsetsAnimation(type, -1L, null, signal, object : WindowInsetsAnimationControlListenerCompat {
            override fun onReady(controller: WindowInsetsAnimationControllerCompat, types: Int) {
                if (request !== signal) return
                ime = controller
                update(progress) // Control can arrive after the first gesture frames.
            }

            override fun onCancelled(controller: WindowInsetsAnimationControllerCompat?) {
                if (request === signal) {
                    ime = null
                    request = null
                    // Android may revoke control during the release animation.
                    // Defer the hide until the platform finishes dispatching cancellation.
                    if (closing) view.post { if (closing && view.hasWindowFocus()) hideKeyboard() }
                }
            }

            // releaseIme clears the request before calling finish().
            override fun onFinished(controller: WindowInsetsAnimationControllerCompat) = Unit
        })
    }

    override fun onBackProgressed(event: NavigationEvent) {
        if (!closing) update(event.progress)
    }

    private fun update(value: Float) {
        progress = value.coerceIn(0f, 1f)
        val controller = ime?.takeIf { it.isReady } ?: return
        val shown = controller.shownStateInsets.bottom
        val hidden = controller.hiddenStateInsets.bottom
        val bottom = lerp(shown, hidden, progress)
        // Floating keyboards have no inset to slide through.
        val alpha = if (shown == hidden) 1f - progress else 1f
        controller.setInsetsAndAlpha(Insets.of(0, 0, 0, bottom), alpha, progress)
    }

    override fun onBackCancelled() {
        if (!closing) settle(dismiss = false)
    }

    override fun onBackCompleted() {
        if (closing) return
        closing = true
        onStart() // A back button can commit without sending any progress events.
        if (ime?.isReady != true) {
            releaseIme(shown = false)
            hideKeyboard()
        }
        settle(dismiss = true)
    }

    private fun settle(dismiss: Boolean) {
        settleJob?.cancel()
        settleJob = scope.launch {
            val target = if (dismiss) 1f else 0f
            if (progress != target) {
                val duration = (180 * abs(target - progress)).roundToInt()
                animate(progress, target, animationSpec = tween(duration)) { value, _ -> update(value) }
            }
            releaseIme(shown = !dismiss)
            if (dismiss) onDismiss()
        }
    }

    private fun releaseIme(shown: Boolean) {
        val controller = ime
        val signal = request
        ime = null
        request = null
        if (controller?.isReady == true) controller.finish(shown) else signal?.cancel()
    }

    fun reset() {
        settleJob?.cancel()
        releaseIme(shown = false)
        closing = false
        progress = 0f
    }
}
