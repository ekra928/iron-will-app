package com.example.domain

import com.example.data.local.MyWhyEntity
import java.time.LocalDate
import kotlin.random.Random

enum class BreathingPhase {
    INHALE,
    HOLD,
    EXHALE
}

data class BreathingStepState(
    val phase: BreathingPhase,
    val phaseSecondsRemaining: Int,
    val targetRadiusFraction: Float,
    val sessionSecondsRemaining: Int,
    val isFinished: Boolean
)

object SosBreathingCalculator {
    const val SESSION_DURATION_SECONDS = 60
    const val SESSION_DURATION_MILLIS = SESSION_DURATION_SECONDS * 1000L
    const val INHALE_SECONDS = 4
    const val HOLD_SECONDS = 4
    const val EXHALE_SECONDS = 6
    const val CYCLE_SECONDS = INHALE_SECONDS + HOLD_SECONDS + EXHALE_SECONDS

    private const val INHALE_MS = INHALE_SECONDS * 1000L
    private const val HOLD_MS = HOLD_SECONDS * 1000L
    private const val EXHALE_MS = EXHALE_SECONDS * 1000L
    private const val CYCLE_MS = CYCLE_SECONDS * 1000L

    fun calculateStep(elapsedMillis: Long, reduceMotion: Boolean): BreathingStepState {
        val clampedElapsed = elapsedMillis.coerceIn(0L, SESSION_DURATION_MILLIS)
        val remainingMillis = (SESSION_DURATION_MILLIS - clampedElapsed).coerceAtLeast(0L)
        val sessionSecondsRemaining = ((remainingMillis + 999L) / 1000L).toInt()
        val isFinished = clampedElapsed >= SESSION_DURATION_MILLIS

        if (isFinished) {
            return BreathingStepState(
                phase = BreathingPhase.EXHALE,
                phaseSecondsRemaining = 0,
                targetRadiusFraction = if (reduceMotion) 0.78f else 0.56f,
                sessionSecondsRemaining = 0,
                isFinished = true
            )
        }

        val cyclePosMs = clampedElapsed % CYCLE_MS
        val phase: BreathingPhase
        val phaseRemainingMs: Long
        val animatedFraction: Float

        when {
            cyclePosMs < INHALE_MS -> {
                phase = BreathingPhase.INHALE
                phaseRemainingMs = INHALE_MS - cyclePosMs
                val progress = (cyclePosMs.toFloat() / INHALE_MS.toFloat()).coerceIn(0f, 1f)
                animatedFraction = 0.56f + (0.44f * progress)
            }
            cyclePosMs < INHALE_MS + HOLD_MS -> {
                phase = BreathingPhase.HOLD
                phaseRemainingMs = (INHALE_MS + HOLD_MS) - cyclePosMs
                animatedFraction = 1.0f
            }
            else -> {
                phase = BreathingPhase.EXHALE
                phaseRemainingMs = CYCLE_MS - cyclePosMs
                val exhaleElapsed = cyclePosMs - INHALE_MS - HOLD_MS
                val progress = (exhaleElapsed.toFloat() / EXHALE_MS.toFloat()).coerceIn(0f, 1f)
                animatedFraction = 1.0f - (0.44f * progress)
            }
        }

        val phaseSecondsRemaining = ((phaseRemainingMs + 999L) / 1000L).toInt().coerceAtLeast(1)
        return BreathingStepState(
            phase = phase,
            phaseSecondsRemaining = phaseSecondsRemaining,
            targetRadiusFraction = if (reduceMotion) 0.78f else animatedFraction,
            sessionSecondsRemaining = sessionSecondsRemaining,
            isFinished = false
        )
    }
}

object MyWhySelector {
    const val MAX_MY_WHY_REASONS = 10

    fun selectDailyReason(
        reasons: List<MyWhyEntity>,
        date: LocalDate = LocalDate.now()
    ): MyWhyEntity? {
        if (reasons.isEmpty()) return null
        val ordered = reasons.sortedWith(compareBy<MyWhyEntity> { it.sortOrder }.thenBy { it.id })
        if (ordered.size == 1) return ordered.first()
        val seed = date.toEpochDay() * 6364136223846793005L + 1442695040888963407L
        val index = Random(seed).nextInt(ordered.size)
        return ordered[index]
    }
}
