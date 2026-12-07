package app.form.model

import kotlin.math.abs

sealed interface PlausibilityOutcome {
    data object Plausible : PlausibilityOutcome
    data class SuspiciousWeightJump(
        val previousWeightKg: Double,
        val newWeightKg: Double,
        val deltaKg: Double,
        val daysBetween: Long,
    ) : PlausibilityOutcome
}

object PlausibilityGuard {
    const val MAX_PLAUSIBLE_DELTA_KG = 8.0
    const val WINDOW_DAYS = 30L
    private const val MS_PER_DAY = 86_400_000L

    fun check(
        newWeightKg: Double,
        newEpochMs: Long,
        previousWeightKg: Double?,
        previousEpochMs: Long?,
    ): PlausibilityOutcome {
        if (previousWeightKg == null || previousEpochMs == null) {
            return PlausibilityOutcome.Plausible
        }
        val daysBetween = abs(newEpochMs - previousEpochMs) / MS_PER_DAY
        val delta = newWeightKg - previousWeightKg
        return if (daysBetween <= WINDOW_DAYS && abs(delta) > MAX_PLAUSIBLE_DELTA_KG) {
            PlausibilityOutcome.SuspiciousWeightJump(
                previousWeightKg = previousWeightKg,
                newWeightKg = newWeightKg,
                deltaKg = delta,
                daysBetween = daysBetween,
            )
        } else {
            PlausibilityOutcome.Plausible
        }
    }
}
