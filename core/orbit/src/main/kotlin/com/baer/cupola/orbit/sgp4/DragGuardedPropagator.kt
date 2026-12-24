package com.baer.cupola.orbit.sgp4

import kotlin.math.abs

/**
 * Plain SGP4 within [freezeAfterMinutes] of the TLE epoch, before or after it. Outside, the drag terms (tempa,
 * tempe) keep their value at the nearer edge and mean anomaly, perigee and node advance linearly with their full
 * rates there, so an old TLE or a wrong device clock holds the altitude at that edge instead of drifting without bound.
 */
class DragGuardedPropagator(
    private val sgp4: Sgp4,
    val freezeAfterMinutes: Double = DEFAULT_FREEZE_AFTER_MINUTES,
) {
    init {
        require(freezeAfterMinutes.isFinite() && freezeAfterMinutes >= 0.0) {
            "freezeAfterMinutes must be finite and >= 0, was $freezeAfterMinutes"
        }
    }

    private val frozenAfter = sgp4.secular(freezeAfterMinutes)
    private val ratesAfter = sgp4.secularRates(freezeAfterMinutes)
    private val frozenBefore = sgp4.secular(-freezeAfterMinutes)
    private val ratesBefore = sgp4.secularRates(-freezeAfterMinutes)

    fun propagate(minutesSinceEpoch: Double): PropagationResult {
        if (abs(minutesSinceEpoch) <= freezeAfterMinutes) return sgp4.propagate(minutesSinceEpoch)
        val before = minutesSinceEpoch < 0.0
        val frozen = if (before) frozenBefore else frozenAfter
        val rates = if (before) ratesBefore else ratesAfter
        val dt = minutesSinceEpoch - if (before) -freezeAfterMinutes else freezeAfterMinutes
        return sgp4.periodics(
            frozen.copy(
                mm = frozen.mm + rates.mm * dt,
                argpm = frozen.argpm + rates.argpm * dt,
                nodem = frozen.nodem + rates.nodem * dt,
            ),
        )
    }

    companion object {
        const val DEFAULT_FREEZE_AFTER_MINUTES = 14.0 * 1440.0
    }
}
