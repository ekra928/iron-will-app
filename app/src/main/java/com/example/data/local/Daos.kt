package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface StreakRecordDao {
    @Query("SELECT * FROM streak_history ORDER BY endTimestampMillis DESC")
    fun getAllRecords(): Flow<List<StreakRecordEntity>>

    @Query("SELECT * FROM streak_history ORDER BY endTimestampMillis DESC")
    suspend fun getAllRecordsSnapshot(): List<StreakRecordEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertRecord(record: StreakRecordEntity)

    @Query("DELETE FROM streak_history WHERE id = :id")
    suspend fun deleteRecordById(id: Long)

    @Query("DELETE FROM streak_history")
    suspend fun deleteAllRecords()
}

@Dao
interface JournalDao {
    @Query("SELECT * FROM journal_entries ORDER BY createdAtMillis DESC")
    fun getAllEntries(): Flow<List<JournalEntryEntity>>

    @Query("SELECT * FROM journal_entries ORDER BY createdAtMillis DESC")
    suspend fun getAllEntriesSnapshot(): List<JournalEntryEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertEntry(entry: JournalEntryEntity)

    @Update
    suspend fun updateEntry(entry: JournalEntryEntity)

    @Query("DELETE FROM journal_entries WHERE id = :id")
    suspend fun deleteEntryById(id: Long)

    @Query("DELETE FROM journal_entries")
    suspend fun deleteAllEntries()
}

@Dao
interface GoalDao {
    @Query("SELECT * FROM goal_milestones ORDER BY targetDays ASC")
    fun getAllGoals(): Flow<List<GoalMilestoneEntity>>

    @Query("SELECT * FROM goal_milestones ORDER BY targetDays ASC")
    suspend fun getAllGoalsSnapshot(): List<GoalMilestoneEntity>

    @Query("SELECT COUNT(*) FROM goal_milestones")
    suspend fun getGoalCount(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertGoal(goal: GoalMilestoneEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertGoals(goals: List<GoalMilestoneEntity>)

    @Update
    suspend fun updateGoal(goal: GoalMilestoneEntity)

    @Query("DELETE FROM goal_milestones WHERE id = :id")
    suspend fun deleteGoalById(id: Long)

    @Query("DELETE FROM goal_milestones")
    suspend fun deleteAllGoals()
}

@Dao
interface DailyScoreDao {
    @Query("SELECT * FROM daily_scores ORDER BY dateIso DESC")
    fun getAllScores(): Flow<List<DailyScoreEntity>>

    @Query("SELECT * FROM daily_scores ORDER BY dateIso DESC")
    suspend fun getAllScoresSnapshot(): List<DailyScoreEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertScore(score: DailyScoreEntity)

    @Query("DELETE FROM daily_scores")
    suspend fun deleteAllScores()
}

@Dao
interface MyWhyDao {
    @Query("SELECT * FROM my_why_reasons ORDER BY sortOrder ASC, id ASC")
    fun getAllReasons(): Flow<List<MyWhyEntity>>

    @Query("SELECT * FROM my_why_reasons ORDER BY sortOrder ASC, id ASC")
    suspend fun getAllReasonsSnapshot(): List<MyWhyEntity>

    @Query("SELECT COUNT(*) FROM my_why_reasons")
    suspend fun getReasonCount(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertReason(reason: MyWhyEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertReasons(reasons: List<MyWhyEntity>)

    @Update
    suspend fun updateReason(reason: MyWhyEntity)

    @Update
    suspend fun updateReasons(reasons: List<MyWhyEntity>)

    @Query("DELETE FROM my_why_reasons WHERE id = :id")
    suspend fun deleteReasonById(id: Long)

    @Query("DELETE FROM my_why_reasons")
    suspend fun deleteAllReasons()
}
