package com.example

import com.example.data.local.GoalMilestoneEntity
import com.example.data.local.JournalEntryEntity
import com.example.data.local.StreakRecordEntity
import com.example.domain.DailyScoreCalculator
import com.example.domain.DisciplineCatalog
import com.example.domain.ElapsedStreakTime
import java.time.LocalDate
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ExampleUnitTest {

    @Test
    fun elapsedStreakTime_calculatesDaysHoursMinutesSecondsAccurately() {
        val start = 1_700_000_000_000L
        val offset = ((10L * 86400L) + (5L * 3600L) + (42L * 60L) + 19L) * 1000L
        val elapsed = ElapsedStreakTime.fromTimestamps(start, start + offset)

        assertEquals(10L, elapsed.days)
        assertEquals(5L, elapsed.hours)
        assertEquals(42L, elapsed.minutes)
        assertEquals(19L, elapsed.seconds)
    }

    @Test
    fun elapsedStreakTime_clampsNegativeDurationToZero() {
        val elapsed = ElapsedStreakTime.fromTimestamps(2_000_000L, 1_000_000L)
        assertEquals(0L, elapsed.totalMillis)
        assertEquals(0L, elapsed.days)
    }

    @Test
    fun disciplineLevels_unlockCorrectlyByDays() {
        assertEquals("Initiate", DisciplineCatalog.currentLevelForDays(0).name)
        assertEquals("Beginner", DisciplineCatalog.currentLevelForDays(1).name)
        assertEquals("Strong Mind", DisciplineCatalog.currentLevelForDays(7).name)
        assertEquals("Iron Will", DisciplineCatalog.currentLevelForDays(14).name)
        assertEquals("Unbreakable", DisciplineCatalog.currentLevelForDays(180).name)
        assertEquals("Immortal", DisciplineCatalog.currentLevelForDays(365).name)
    }

    @Test
    fun dailyScoreCalculator_deduplicatesJournalAndCapsAt100() {
        val zone = ZoneId.systemDefault()
        val today = LocalDate.now()
        val todayNoon = today.atTime(12, 0).atZone(zone).toInstant().toEpochMilli()
        val startMillis = today.minusDays(10).atStartOfDay(zone).toInstant().toEpochMilli()

        val duplicateJournals = listOf(
            JournalEntryEntity(1L, "Entry 1", "Body 1", "Note", "Focused", 10, todayNoon),
            JournalEntryEntity(2L, "Entry 2", "Body 2", "Victory", "Resilient", 10, todayNoon + 5000L)
        )
        val goals = listOf(
            GoalMilestoneEntity(
                id = 1L,
                targetDays = 7,
                title = "7-Day",
                description = "Week",
                isCustom = false,
                isCompleted = true,
                completedAtMillis = todayNoon
            )
        )

        val breakdown = DailyScoreCalculator.calculateForDate(
            date = today,
            streakStartMillis = startMillis,
            streakHistory = emptyList(),
            journalEntries = duplicateJournals,
            goals = goals,
            activeGoalDays = 7,
            nowMillis = todayNoon
        )

        assertEquals(50, breakdown.streakPoints)
        assertEquals(25, breakdown.journalPoints)
        assertEquals(25, breakdown.goalPoints)
        assertEquals(100, breakdown.totalScore)
    }

    @Test
    fun dailyScoreCalculator_reducesStreakPointsOnRelapseDay() {
        val zone = ZoneId.systemDefault()
        val today = LocalDate.now()
        val todayNoon = today.atTime(12, 0).atZone(zone).toInstant().toEpochMilli()
        val resetRecord = StreakRecordEntity(
            id = 1L,
            startTimestampMillis = today.minusDays(4).atStartOfDay(zone).toInstant().toEpochMilli(),
            endTimestampMillis = todayNoon,
            durationMillis = 4L * 86_400_000L,
            peakLevelName = "Rising",
            reasonNote = "Slip"
        )

        val breakdown = DailyScoreCalculator.calculateForDate(
            date = today,
            streakStartMillis = todayNoon + 1000L,
            streakHistory = listOf(resetRecord),
            journalEntries = emptyList(),
            goals = emptyList(),
            activeGoalDays = 30,
            nowMillis = todayNoon + 2000L
        )

        assertTrue(breakdown.streakPoints <= 15)
        assertTrue(breakdown.totalScore in 0..100)
    }
}
