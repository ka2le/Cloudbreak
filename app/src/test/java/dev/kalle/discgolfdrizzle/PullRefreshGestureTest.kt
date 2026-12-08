package dev.kalle.discgolfdrizzle

import org.junit.Assert.*
import org.junit.Test

class PullRefreshGestureTest {
    @Test fun shortPullThenReleaseDoesNotRefresh() {
        val gesture = PullRefreshGesture(80f)
        assertFalse(gesture.drag(100f, false).refresh)
        assertEquals(50f, gesture.distance, 0f)
        gesture.release()
        assertEquals(0f, gesture.distance, 0f)
        assertFalse(gesture.triggered)
    }

    @Test fun thresholdRefreshesImmediatelyAndOnlyOnceUntilRelease() {
        val gesture = PullRefreshGesture(80f)
        assertFalse(gesture.drag(100f, false).refresh)
        assertTrue(gesture.drag(60f, false).refresh)
        assertEquals(0f, gesture.distance, 0f)
        assertTrue(gesture.triggered)
        // A fast cached response can finish before this gesture ends.
        assertFalse(gesture.drag(200f, false).refresh)
        assertFalse(gesture.drag(-200f, false).refresh)
        gesture.release()
        assertTrue(gesture.drag(160f, false).refresh)
    }

    @Test fun retractingConsumesOnlyThePullAndLeavesRestForNormalScrolling() {
        val gesture = PullRefreshGesture(80f)
        gesture.drag(60f, false)
        assertEquals(-60f, gesture.drag(-100f, false).consumed, 0f)
        assertEquals(0f, gesture.distance, 0f)
        assertFalse(gesture.triggered)
        assertEquals(0f, gesture.drag(-20f, false).consumed, 0f)
    }

    @Test fun reversingBelowThresholdKeepsRemainingPull() {
        val gesture = PullRefreshGesture(80f)
        gesture.drag(120f, false)
        assertFalse(gesture.drag(-40f, false).refresh)
        assertEquals(40f, gesture.distance, 0f)
        assertFalse(gesture.drag(60f, false).refresh)
        assertTrue(gesture.drag(20f, false).refresh)
    }

    @Test fun ongoingRefreshDoesNotStartAnotherOrConsumeNormalScrolling() {
        val gesture = PullRefreshGesture(80f)
        assertEquals(0f, gesture.drag(500f, true).consumed, 0f)
        assertEquals(0f, gesture.distance, 0f)
        assertFalse(gesture.triggered)
        assertTrue(gesture.drag(160f, false).refresh)
    }

    @Test fun cancellationResetsPartialAndTriggeredGestures() {
        val gesture = PullRefreshGesture(80f)
        gesture.drag(150f, false)
        gesture.release()
        assertFalse(gesture.drag(10f, false).refresh)
        gesture.release()
        assertTrue(gesture.drag(200f, false).refresh)
        gesture.release()
        assertEquals(0f, gesture.distance, 0f)
        assertFalse(gesture.triggered)
        assertFalse(gesture.drag(100f, false).refresh)
    }
}
