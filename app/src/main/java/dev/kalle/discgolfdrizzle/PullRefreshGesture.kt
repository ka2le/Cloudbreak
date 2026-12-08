package dev.kalle.discgolfdrizzle

/** Receives only vertical drag left unconsumed by the weather's scroll container. */
internal class PullRefreshGesture(private val threshold: Float) {
    var distance = 0f
        private set
    var triggered = false
        private set

    data class Drag(val consumed: Float, val refresh: Boolean = false)

    fun drag(delta: Float, refreshing: Boolean): Drag {
        // Latch until release, even if a cached refresh finishes while the finger is down.
        if (triggered) return Drag(delta)
        if (refreshing) return Drag(0f)
        val before = distance
        distance = (distance + delta * .5f).coerceIn(0f, threshold)
        val consumed = (distance - before) * 2f
        if (distance >= threshold) {
            distance = 0f
            triggered = true
            return Drag(delta, refresh = true)
        }
        return Drag(consumed)
    }

    fun release() {
        distance = 0f
        triggered = false
    }
}
