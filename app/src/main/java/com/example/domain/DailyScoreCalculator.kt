package com.example.domain

import com.example.data.local.DailyScoreEntity
import com.example.data.local.GoalMilestoneEntity
import com.example.data.local.JournalEntryEntity
import com.example.data.local.StreakRecordEntity
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.min

data class DailyScoreBreakdown(
    val dateIso: String,
    val totalScore: Int,
    val streakPoints: Int,
    val journalPoints: Int,
    val goalPoints: Int,
    val message: String
)

object DailyScoreCalculator {

    fun calculateForDate(
        date: LocalDate = LocalDate.now(),
        streakStartMillis: Long,
        streakHistory: List<StreakRecordEntity>,
        journalEntries: List<JournalEntryEntity>,
        goals: List<GoalMilestoneEntity>,
        activeGoalDays: Int,
        nowMillis: Long = System.currentTimeMillis()
    ): DailyScoreBreakdown {
        val zone = ZoneId.systemDefault()
        val dayStartMillis = date.atStartOfDay(zone).toInstant().toEpochMilli()
        val dayEndMillis = date.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli() - 1L
        val effectiveEnd = min(nowMillis, dayEndMillis)

        // 1. Streak Consistency (0..50 pts)
        val hasResetOnDate = streakHistory.any { rec ->
            val endDate = Instant.ofEpochMilli(rec.endTimestampMillis).atZone(zone).toLocalDate()
            endDate == date
        }

        val elapsedCurrent = ElapsedStreakTime.fromTimestamps(streakStartMillis, effectiveEnd)
        val activeStartDate = if (streakStartMillis > 0L) {
            Instant.ofEpochMilli(streakStartMillis).atZone(zone).toLocalDate()
        } else {
            date
        }

        val streakActiveOnDate = streakStartMillis in 1..effectiveEnd && !activeStartDate.isAfter(date)
        val pastStreakCoveredDate = streakHistory.any { rec ->
            rec.startTimestampMillis <= dayEndMillis && rec.endTimestampMillis >= dayStartMillis
        }

        val streakPoints = when {
            hasResetOnDate -> {
                // Fair score if user relapsed today: partial points only for clean hours since reset
                val hoursSinceReset = elapsedCurrent.totalHours.coerceIn(0L, 24L)
                ((hoursSinceReset / 24.0) * 20.0).toInt().coerceIn(0, 20)
            }
            streakActiveOnDate -> {
                val basePoints = if (activeStartDate == date) {
                    val hoursToday = elapsedCurrent.totalHours.coerceIn(0L, 24L)
                    ((hoursToday / 24.0) * 30.0).toInt().coerceIn(5, 30)
                } else {
                    30
                }
                val depthBonus = (elapsedCurrent.days.toInt() * 2).coerceIn(0, 20)
                (basePoints + depthBonus).coerceIn(0, 50)
            }
            pastStreakCoveredDate -> 30
            else -> 0
        }

        // 2. Journal Activity (0 or 25 pts — deduplicated per day)
        val journaledOnDate = journalEntries.any { entry ->
            Instant.ofEpochMilli(entry.createdAtMillis).atZone(zone).toLocalDate() == date
        }
        val journalPoints = if (journaledOnDate) 25 else 0

        // 3. Goal Progress / Milestone Completion (0..25 pts — deduplicated per day)
        val targetMillis = activeGoalDays.coerceAtLeast(1) * 86_400_000.0
        val goalFraction = if (streakActiveOnDate) {
            (elapsedCurrent.totalMillis.toDouble() / targetMillis).coerceIn(0.0, 1.0)
        } else {
            0.0
        }
        val completedGoalOnDate = goals.any { g ->
            g.completedAtMillis != null &&
                Instant.ofEpochMilli(g.completedAtMillis).atZone(zone).toLocalDate() == date
        }
        val goalPoints = when {
            completedGoalOnDate || goalFraction >= 1.0 -> 25
            streakActiveOnDate && goalFraction > 0.0 -> 15 + (goalFraction * 10.0).toInt().coerceIn(0, 9)
            else -> 0
        }

        val totalScore = (streakPoints + journalPoints + goalPoints).coerceIn(0, 100)
        return DailyScoreBreakdown(
            dateIso = date.toString(),
            totalScore = totalScore,
            streakPoints = streakPoints,
            journalPoints = journalPoints,
            goalPoints = goalPoints,
            message = motivationalMessageForScore(totalScore)
        )
    }

    fun motivationalMessageForScore(score: Int): String {
        return when {
            score >= 90 -> "Peak Iron Will — Total mastery today."
            score >= 70 -> "Strong Discipline — Momentum is on your side."
            score >= 45 -> "Steady Ground — Reflect in Story to lock in focus."
            score >= 1 -> "Hold The Line — Every clean hour rebuilds strength."
            else -> "Fresh Hour — Stand firm and claim your first point."
        }
    }

    fun toEntity(breakdown: DailyScoreBreakdown, timestampMillis: Long = System.currentTimeMillis()): DailyScoreEntity {
        return DailyScoreEntity(
            dateIso = breakdown.dateIso,
            score = breakdown.totalScore,
            streakPoints = breakdown.streakPoints,
            journalPoints = breakdown.journalPoints,
            goalPoints = breakdown.goalPoints,
            updatedAtMillis = timestampMillis
        )
    }
}
