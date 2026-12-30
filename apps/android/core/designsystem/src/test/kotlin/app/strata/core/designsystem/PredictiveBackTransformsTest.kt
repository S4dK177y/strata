package app.strata.core.designsystem

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PredictiveBackTransformsTest {
    @Test
    fun `zero progress keeps identity frame with scrim`() {
        val frame = computePredictiveBackFrame(progress = 0f, swipeEdge = 0)
        assertEquals(1f, frame.scale, 1e-5f)
        assertEquals(0f, frame.translationXFraction, 1e-5f)
        assertEquals(0f, frame.cornerRadiusDp, 1e-5f)
        assertEquals(0.38f, frame.scrimAlpha, 1e-5f)
    }

    @Test
    fun `left edge swipe shifts content right and rounds corners`() {
        val frame = computePredictiveBackFrame(progress = 0.5f, swipeEdge = 0)
        assertTrue(frame.scale in 0.92f..0.98f)
        assertTrue(frame.translationXFraction > 0f)
        assertTrue(frame.cornerRadiusDp > 10f && frame.cornerRadiusDp < 28f)
        assertEquals(0.19f, frame.scrimAlpha, 1e-5f)
    }

    @Test
    fun `right edge swipe mirrors translation left`() {
        val left = computePredictiveBackFrame(progress = 0.6f, swipeEdge = 0)
        val right = computePredictiveBackFrame(progress = 0.6f, swipeEdge = 1)
        assertEquals(left.scale, right.scale, 1e-5f)
        assertEquals(-left.translationXFraction, right.translationXFraction, 1e-5f)
        assertEquals(left.cornerRadiusDp, right.cornerRadiusDp, 1e-5f)
    }

    @Test
    fun `full progress reaches end state and clears scrim`() {
        val frame = computePredictiveBackFrame(progress = 1f, swipeEdge = 0)
        assertEquals(0.92f, frame.scale, 1e-5f)
        assertEquals(0.085f, frame.translationXFraction, 1e-5f)
        assertEquals(28f, frame.cornerRadiusDp, 1e-5f)
        assertEquals(0f, frame.scrimAlpha, 1e-5f)
    }

    @Test
    fun `out of range progress is clamped`() {
        val low = computePredictiveBackFrame(progress = -0.5f, swipeEdge = 0)
        val high = computePredictiveBackFrame(progress = 2.0f, swipeEdge = 1)
        assertEquals(1f, low.scale, 1e-5f)
        assertEquals(0.38f, low.scrimAlpha, 1e-5f)
        assertEquals(0.92f, high.scale, 1e-5f)
        assertEquals(-0.085f, high.translationXFraction, 1e-5f)
        assertEquals(0f, high.scrimAlpha, 1e-5f)
    }
}
