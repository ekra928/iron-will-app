package com.example.data.local

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "streak_history")
data class StreakRecordEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val startTimestampMillis: Long,
    val endTimestampMillis: Long,
    val durationMillis: Long,
    val peakLevelName: String,
    val reasonNote: String = ""
)

@Entity(tableName = "journal_entries")
data class JournalEntryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val title: String,
    val content: String,
    val category: String,
    val mood: String,
    val streakDaysAtTime: Int,
    val createdAtMillis: Long = System.currentTimeMillis()
)

@Entity(tableName = "goal_milestones")
data class GoalMilestoneEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val targetDays: Int,
    val title: String,
    val description: String,
    val isCustom: Boolean = false,
    val isCompleted: Boolean = false,
    val completedAtMillis: Long? = null
)

@Entity(tableName = "daily_scores")
data class DailyScoreEntity(
    @PrimaryKey val dateIso: String,
    val score: Int,
    val streakPoints: Int,
    val journalPoints: Int,
    val goalPoints: Int,
    val updatedAtMillis: Long = System.currentTimeMillis()
)
