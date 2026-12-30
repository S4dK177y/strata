package app.strata.core.model

enum class SpotlightStepId {
    HERO_BALANCE,
    PRIVACY_BLUR,
    QUICK_ADD,
    CAPITAL_TAB,
    SETTINGS_PUSH
}

data class SpotlightTourState(
    val active: Boolean = false,
    val stepIndex: Int = 0,
    val dismissedThisSession: Boolean = false
) {
    val totalSteps: Int
        get() = ORDERED_STEPS.size

    fun currentStep(): SpotlightStepId = ORDERED_STEPS[stepIndex.coerceIn(0, ORDERED_STEPS.lastIndex)]

    fun start(): SpotlightTourState = copy(active = true, stepIndex = 0)

    fun next(): SpotlightTourState {
        if (!active) return this
        return if (stepIndex >= ORDERED_STEPS.lastIndex) {
            finish()
        } else {
            copy(stepIndex = stepIndex + 1)
        }
    }

    fun previous(): SpotlightTourState {
        if (!active) return this
        return copy(stepIndex = (stepIndex - 1).coerceAtLeast(0))
    }

    fun finish(): SpotlightTourState = SpotlightTourState(
        active = false,
        stepIndex = 0,
        dismissedThisSession = true
    )

    fun shouldAutoStart(userId: String, tourCompletedAt: String?, isOverviewTab: Boolean): Boolean = !active &&
        !dismissedThisSession &&
        userId.isNotBlank() &&
        tourCompletedAt.isNullOrBlank() &&
        isOverviewTab

    companion object {
        val ORDERED_STEPS: List<SpotlightStepId> =
            listOf(
                SpotlightStepId.HERO_BALANCE,
                SpotlightStepId.PRIVACY_BLUR,
                SpotlightStepId.QUICK_ADD,
                SpotlightStepId.CAPITAL_TAB,
                SpotlightStepId.SETTINGS_PUSH
            )
    }
}
