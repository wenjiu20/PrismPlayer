package com.prism.player.ui.screens

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.platform.LocalWindowInfo
import kotlinx.coroutines.CompletableDeferred
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.atomic.AtomicBoolean

// Scoped to a launcher activity, not the process. Removing a task need not kill its process.
class HomeLaunch(restored: Boolean) {
    internal val consumed = AtomicBoolean(restored)
    private val splashGone = CompletableDeferred<Unit>()

    fun onSplashRemoved() { splashGone.complete(Unit) }
    internal suspend fun awaitSplash() {
        // Some warm launches do not supply a system splash.
        withTimeoutOrNull(260L) { splashGone.await() }
    }
}

private val settle = CubicBezierEasing(.24f, .08f, .20f, 1f)
private const val DURATION_MS = 730

@Composable
internal fun rememberHomeEntrance(
    launch: HomeLaunch,
    active: Boolean,
    hasContent: Boolean,
    posterReady: Boolean,
    dragging: Boolean
): State<Float>? {
    val clock = remember(launch) { if (launch.consumed.get()) null else Animatable(0f) } ?: return null
    var finished by remember(launch) { mutableStateOf(false) }
    if (finished) return null
    val window = LocalWindowInfo.current
    val ready by rememberUpdatedState(hasContent)
    val imageReady by rememberUpdatedState(posterReady)
    LaunchedEffect(launch, active, dragging) {
        if (!active || dragging || !launch.consumed.compareAndSet(false, true)) {
            finished = true
            return@LaunchedEffect
        }
        try {
            snapshotFlow { window.isWindowFocused }.first { it }
            launch.awaitSplash()
            if (withTimeoutOrNull(1200L) { snapshotFlow { ready }.first { it } } != true) return@LaunchedEffect
            // Never hold the shelves behind a slow image request.
            withTimeoutOrNull(220L) { snapshotFlow { imageReady }.first { it } }
            repeat(2) { withFrameNanos { } }
            clock.animateTo(DURATION_MS.toFloat(), tween(DURATION_MS, easing = LinearEasing))
        } finally {
            finished = true
        }
    }
    return if (!active || dragging) null else clock.asState()
}

internal fun homeEntranceFraction(clock: State<Float>?, delayMs: Float, durationMs: Float): Float {
    val time = clock?.value ?: return 1f
    return settle.transform(((time - delayMs) / durationMs).coerceIn(0f, 1f))
}

internal fun Modifier.posterEntrance(clock: State<Float>?, row: Int, column: Int): Modifier {
    if (clock == null) return this
    val delayMs = 70f + row.coerceAtMost(3) * 26f + column.coerceAtMost(6) * 32f
    return graphicsLayer {
        val t = homeEntranceFraction(clock, delayMs, 390f)
        val remaining = 1f - t
        alpha = t
        scaleX = 1f - .24f * remaining
        scaleY = scaleX
        translationX = 22.dp.toPx() * remaining
        translationY = 14.dp.toPx() * remaining
    }
}
