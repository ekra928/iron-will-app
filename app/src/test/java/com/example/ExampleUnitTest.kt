package com.example

import com.example.data.local.GoalMilestoneEntity
import com.example.data.local.JournalEntryEntity
import com.example.data.local.StreakRecordEntity
import com.example.data.preferences.UserSettings
import com.example.domain.DailyScoreCalculator
import com.example.domain.DisciplineCatalog
import com.example.domain.ElapsedStreakTime
import com.example.ui.IronWillUiState
import java.time.LocalDate
import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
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
        assertEquals((10L * 24L) + 5L, elapsed.totalHours)
    }

    @Test
    fun elapsedStreakTime_clampsNegativeAndZeroStartTimestampsToZero() {
        val negativeElapsed = ElapsedStreakTime.fromTimestamps(2_000_000L, 1_000_000L)
        assertEquals(0L, negativeElapsed.totalMillis)
        assertEquals(0L, negativeElapsed.days)

        val uninitializedElapsed = ElapsedStreakTime.fromTimestamps(0L, 1_700_000_000_000L)
        assertEquals(0L, uninitializedElapsed.totalMillis)
        assertEquals(0L, uninitializedElapsed.seconds)
    }

    @Test
    fun disciplineLevels_unlockAndReportNextRankCorrectly() {
        assertEquals("Initiate", DisciplineCatalog.currentLevelForDays(0).name)
        assertEquals("Beginner", DisciplineCatalog.nextLevelForDays(0)?.name)
        assertEquals("Beginner", DisciplineCatalog.currentLevelForDays(1).name)
        assertEquals("Strong Mind", DisciplineCatalog.currentLevelForDays(7).name)
        assertEquals("Iron Will", DisciplineCatalog.currentLevelForDays(14).name)
        assertEquals("Unbreakable", DisciplineCatalog.currentLevelForDays(180).name)
        assertEquals("Immortal", DisciplineCatalog.currentLevelForDays(365).name)
        assertNull(DisciplineCatalog.nextLevelForDays(365))
    }

    @Test
    fun goalProgress_calculatesFractionRemainingDaysAndBestStreak() {
        val base = 1_700_000_000_000L
        val halfGoalState = IronWillUiState(
            settings = UserSettings(activeGoalDays = 10, bestStreakMillis = 2L * 86_400_000L),
            elapsed = ElapsedStreakTime.fromTimestamps(base, base + (5L * 86_400_000L) + (12L * 3_600_000L))
        )
        assertEquals(0.55f, halfGoalState.goalProgressFraction, 0.001f)
        assertEquals(5L, halfGoalState.goalRemainingDays)
        assertEquals((5L * 86_400_000L) + (12L * 3_600_000L), halfGoalState.bestStreakMillis)

        val completedGoalState = IronWillUiState(
            settings = UserSettings(activeGoalDays = 7, bestStreakMillis = 30L * 86_400_000L),
            elapsed = ElapsedStreakTime.fromTimestamps(base, base + 12L * 86_400_000L)
        )
        assertEquals(1.0f, completedGoalState.goalProgressFraction, 0.0001f)
        assertEquals(0L, completedGoalState.goalRemainingDays)
        assertEquals(30L * 86_400_000L, completedGoalState.bestStreakMillis)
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

    @Test
    fun dailyScoreCalculator_awardsHistoricalStreakPointsAndTierMessages() {
        val zone = ZoneId.systemDefault()
        val pastDay = LocalDate.now().minusDays(10)
        val archivedStreak = StreakRecordEntity(
            id = 2L,
            startTimestampMillis = pastDay.minusDays(2).atStartOfDay(zone).toInstant().toEpochMilli(),
            endTimestampMillis = pastDay.plusDays(2).atStartOfDay(zone).toInstant().toEpochMilli(),
            durationMillis = 4L * 86_400_000L,
            peakLevelName = "Focused Mind"
        )

        val pastScore = DailyScoreCalculator.calculateForDate(
            date = pastDay,
            streakStartMillis = LocalDate.now().atStartOfDay(zone).toInstant().toEpochMilli(),
            streakHistory = listOf(archivedStreak),
            journalEntries = emptyList(),
            goals = emptyList(),
            activeGoalDays = 30,
            nowMillis = System.currentTimeMillis()
        )
        assertEquals(30, pastScore.streakPoints)
        assertEquals(0, pastScore.journalPoints)
        assertEquals(0, pastScore.goalPoints)
        assertEquals(30, pastScore.totalScore)

        assertTrue(DailyScoreCalculator.motivationalMessageForScore(95).contains("Peak Iron Will"))
        assertTrue(DailyScoreCalculator.motivationalMessageForScore(75).contains("Strong Discipline"))
        assertTrue(DailyScoreCalculator.motivationalMessageForScore(50).contains("Steady Ground"))
        assertTrue(DailyScoreCalculator.motivationalMessageForScore(10).contains("Hold The Line"))
        assertTrue(DailyScoreCalculator.motivationalMessageForScore(0).contains("Fresh Hour"))
    }

    @Test
    fun dailyScoreCalculator_scalesGoalPointsLinearlyWithoutFreeBasePoints() {
        val zone = ZoneId.systemDefault()
        val today = LocalDate.now()
        val startDay0 = today.atStartOfDay(zone).toInstant().toEpochMilli()

        val zeroProgress = DailyScoreCalculator.calculateForDate(
            date = today,
            streakStartMillis = startDay0,
            streakHistory = emptyList(),
            journalEntries = emptyList(),
            goals = emptyList(),
            activeGoalDays = 30,
            nowMillis = startDay0
        )
        assertEquals(0, zeroProgress.goalPoints)

        // 6 days out of 30 days = 20% -> 5 points (previously erroneously got 15 free base points)
        val sixDaysMillis = startDay0 + (6L * 86_400_000L)
        val twentyPercent = DailyScoreCalculator.calculateForDate(
            date = today.plusDays(6),
            streakStartMillis = startDay0,
            streakHistory = emptyList(),
            journalEntries = emptyList(),
            goals = emptyList(),
            activeGoalDays = 30,
            nowMillis = sixDaysMillis
        )
        assertEquals(5, twentyPercent.goalPoints)

        // 15 days out of 30 days = 50% -> 12 points
        val fifteenDaysMillis = startDay0 + (15L * 86_400_000L)
        val halfGoal = DailyScoreCalculator.calculateForDate(
            date = today.plusDays(15),
            streakStartMillis = startDay0,
            streakHistory = emptyList(),
            journalEntries = emptyList(),
            goals = emptyList(),
            activeGoalDays = 30,
            nowMillis = fifteenDaysMillis
        )
        assertEquals(12, halfGoal.goalPoints)
    }

    @Test
    fun formatDurationReadable_formatsSecondsMinutesHoursAndDaysAccurately() {
        assertEquals("0m 0s", DisciplineCatalog.formatDurationReadable(0L))
        assertEquals("0m 0s", DisciplineCatalog.formatDurationReadable(-5_000L))
        assertEquals("0m 45s", DisciplineCatalog.formatDurationReadable(45_000L))
        assertEquals("1h 1m", DisciplineCatalog.formatDurationReadable(3_661_000L))
        assertEquals(
            "2d 3h 4m",
            DisciplineCatalog.formatDurationReadable((2L * 86_400_000L) + (3L * 3_600_000L) + (4L * 60_000L))
        )
    }
}
