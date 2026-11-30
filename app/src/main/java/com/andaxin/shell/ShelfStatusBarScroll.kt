package com.andaxin.shell

import androidx.activity.compose.LocalActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlin.math.abs

@Composable
internal fun rememberShelfStatusBarScrollConnection(
    enabled: Boolean,
    viewport: BottomNavigationViewport?,
): NestedScrollConnection {
    val activity = LocalActivity.current
    val view = LocalView.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val currentEnabled = rememberUpdatedState(enabled)
    val currentViewport = rememberUpdatedState(viewport)
    val threshold = with(LocalDensity.current) { 12.dp.toPx() }
    val controller = remember(activity, view) {
        activity?.window?.let { WindowCompat.getInsetsController(it, view) }
    }
    val state = remember(controller, threshold) {
        object : NestedScrollConnection {
            var accumulated = 0f
            var hidden = false

            fun restore() {
                accumulated = 0f
                hidden = false
                controller?.show(WindowInsetsCompat.Type.statusBars())
            }

            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (!currentEnabled.value || source != NestedScrollSource.UserInput) return Offset.Zero
                val viewport = currentViewport.value ?: return Offset.Zero
                val dy = available.y
                if (dy == 0f) return Offset.Zero
                if (dy > 0f && viewport.atStart) {
                    restore()
                    return Offset.Zero
                }
                if (viewport.rangePx <= 0f) return Offset.Zero
                accumulated = if (accumulated * dy < 0f) dy else accumulated + dy
                if (abs(accumulated) >= threshold) {
                    val hide = accumulated < 0f
                    if (hide != hidden) {
                        if (hide) controller?.hide(WindowInsetsCompat.Type.statusBars())
                        else controller?.show(WindowInsetsCompat.Type.statusBars())
                        hidden = hide
                    }
                    accumulated = 0f
                }
                return Offset.Zero
            }
        }
    }
    DisposableEffect(state, enabled, viewport, lifecycleOwner) {
        state.restore()
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_STOP) state.restore()
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            state.restore()
        }
    }
    return state
}
