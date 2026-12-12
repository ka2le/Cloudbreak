package dev.kalle.discgolfdrizzle

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.*
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp

/** The content reveals the indicator underneath it; navigation stays fixed. */
@Composable
internal fun WeatherPullToRefresh(
    refreshing: Boolean,
    enabled: Boolean,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit
) {
    val threshold = with(LocalDensity.current) { 80.dp.toPx() }
    val gesture = remember(threshold) { PullRefreshGesture(threshold) }
    var distance by remember { mutableFloatStateOf(0f) }
    var returning by remember { mutableStateOf(false) }
    var consumeFling by remember { mutableStateOf(false) }
    val currentRefresh by rememberUpdatedState(onRefresh)
    val busy by rememberUpdatedState(refreshing)
    val active by rememberUpdatedState(enabled)
    val offset by animateFloatAsState(distance,
        animationSpec = if (returning) spring(dampingRatio = 1f, stiffness = 550f) else snap(),
        label = "Weather pull return")
    fun release() {
        gesture.release()
        returning = true
        distance = 0f
    }
    LaunchedEffect(enabled) { if (!enabled) release() }
    val connection = remember(gesture) {
        object : NestedScrollConnection {
            fun drag(delta: Float): Offset {
                if (!active) return Offset.Zero
                val result = gesture.drag(delta, busy)
                if (result.consumed != 0f) consumeFling = true
                returning = gesture.triggered
                distance = gesture.distance
                if (result.refresh) currentRefresh()
                return Offset(0f, result.consumed)
            }
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (source != NestedScrollSource.UserInput) return Offset.Zero
                // Retract an existing pull before the child scrolls up. Leave horizontal
                // chart movement alone; fling/overscroll must never start a refresh.
                return if (gesture.triggered || (available.y < 0f && gesture.distance > 0f))
                    drag(available.y) else Offset.Zero
            }
            override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset =
                if (source == NestedScrollSource.UserInput && available.y > 0f) drag(available.y)
                else Offset.Zero
            override suspend fun onPreFling(available: Velocity): Velocity {
                val pulled = consumeFling
                consumeFling = false
                release()
                return if (pulled) Velocity(0f, available.y) else Velocity.Zero
            }
        }
    }
    Box(modifier.clipToBounds().nestedScroll(connection).pointerInput(gesture) {
        // Observe release and cancellation without stealing taps or horizontal drags.
        try {
            awaitEachGesture {
                awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
                consumeFling = false
                do {
                    val event = awaitPointerEvent(PointerEventPass.Final)
                } while (event.changes.any { it.pressed })
                release()
            }
        } finally { release() }
    }.semantics {
        if (refreshing) stateDescription = uiText("Refreshing weather", "Uppdaterar vädret")
        customActions = listOf(CustomAccessibilityAction(uiText("Refresh weather", "Uppdatera vädret")) {
            if (active && !busy) { currentRefresh(); true } else false
        })
    }) {
        if (offset > 0f || refreshing) {
            Box(Modifier.fillMaxWidth().height(80.dp), contentAlignment = Alignment.Center) {
                if (returning || refreshing) CircularProgressIndicator(
                    modifier = Modifier.size(24.dp), color = Accent, strokeWidth = 2.dp)
                else CircularProgressIndicator(progress = { (distance / threshold).coerceIn(0f, 1f) },
                    modifier = Modifier.size(24.dp), color = Accent, strokeWidth = 2.dp)
            }
        }
        Box(Modifier.fillMaxSize().graphicsLayer { translationY = offset.coerceAtLeast(0f) }.background(Ink)) {
            content()
        }
    }
}
