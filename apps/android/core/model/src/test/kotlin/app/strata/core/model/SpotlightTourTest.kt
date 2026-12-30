package app.strata.core.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SpotlightTourTest {
    @Test
    fun stepsAdvanceAndFinishAtLastStep() {
        var state = SpotlightTourState().start()
        assertTrue(state.active)
        assertEquals(0, state.stepIndex)
        assertEquals(SpotlightStepId.HERO_BALANCE, state.currentStep())

        state = state.next()
        assertEquals(SpotlightStepId.PRIVACY_BLUR, state.currentStep())
        state = state.next()
        assertEquals(SpotlightStepId.QUICK_ADD, state.currentStep())
        state = state.next()
        assertEquals(SpotlightStepId.CAPITAL_TAB, state.currentStep())
        state = state.next()
        assertEquals(SpotlightStepId.SETTINGS_PUSH, state.currentStep())

        state = state.next()
        assertFalse(state.active)
        assertTrue(state.dismissedThisSession)
        assertEquals(0, state.stepIndex)
    }

    @Test
    fun previousClampsAtZero() {
        var state = SpotlightTourState().start()
        state = state.previous()
        assertEquals(0, state.stepIndex)
        state = state.next().next().previous()
        assertEquals(1, state.stepIndex)
    }

    @Test
    fun shouldAutoStartRespectsCompletedAtTabAndSessionDismissal() {
        val fresh = SpotlightTourState()
        assertTrue(fresh.shouldAutoStart("u-1", null, isOverviewTab = true))
        assertTrue(fresh.shouldAutoStart("u-1", "   ", isOverviewTab = true))
        assertFalse(fresh.shouldAutoStart("", null, isOverviewTab = true))
        assertFalse(fresh.shouldAutoStart("u-1", "2026-12-30T00:00:00Z", isOverviewTab = true))
        assertFalse(fresh.shouldAutoStart("u-1", null, isOverviewTab = false))
        assertFalse(fresh.finish().shouldAutoStart("u-1", null, isOverviewTab = true))
    }
}
