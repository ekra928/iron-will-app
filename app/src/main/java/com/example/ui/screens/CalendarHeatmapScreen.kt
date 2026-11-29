package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.local.DailyScoreEntity
import com.example.data.local.GoalMilestoneEntity
import com.example.data.local.JournalEntryEntity
import com.example.data.local.StreakRecordEntity
import com.example.domain.DisciplineCatalog
import com.example.ui.IronWillUiState
import com.example.ui.components.GlassCard
import com.example.ui.theme.DangerCrimson
import com.example.ui.theme.GoldAccent
import com.example.ui.theme.LocalAppPalette
import com.example.ui.theme.SuccessEmerald
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit

private data class DayCalendarStatus(
    val date: LocalDate,
    val isActiveStreakDay: Boolean,
    val streakDayNumber: Int,
    val hasMilestone: Boolean,
    val milestoneLabels: List<String>,
    val journalEntries: List<JournalEntryEntity>,
    val resetsOnDay: List<StreakRecordEntity>,
    val dailyScore: DailyScoreEntity?
)

@Composable
fun CalendarHeatmapScreen(
    uiState: IronWillUiState,
    onBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)

    val palette = LocalAppPalette.current
    val today = remember(uiState.todayScore.dateIso) { LocalDate.parse(uiState.todayScore.dateIso) }
    var currentMonthOffset by rememberSaveable { mutableStateOf(0) }
    val displayedMonth = remember(today, currentMonthOffset) {
        YearMonth.from(today).plusMonths(currentMonthOffset.toLong())
    }
    var selectedDateIso by rememberSaveable { mutableStateOf<String?>(null) }

    val zone = remember { ZoneId.systemDefault() }
    val monthFormatter = remember { DateTimeFormatter.ofPattern("MMMM yyyy") }
    val dayDetailFormatter = remember { DateTimeFormatter.ofPattern("EEEE, MMM d, yyyy") }

    val dayStatuses = remember(
        displayedMonth,
        uiState.settings.streakStartTimestampMillis,
        uiState.streakHistory,
        uiState.journalEntries,
        uiState.goals,
        uiState.dailyScores
    ) {
        val scoresByDate = uiState.dailyScores.associateBy { it.dateIso }
        val journalsByDate = uiState.journalEntries.groupBy {
            Instant.ofEpochMilli(it.createdAtMillis).atZone(zone).toLocalDate()
        }
        val resetsByDate = uiState.streakHistory.groupBy {
            Instant.ofEpochMilli(it.endTimestampMillis).atZone(zone).toLocalDate()
        }
        val completedGoalsByDate = uiState.goals
            .filter { it.completedAtMillis != null }
            .groupBy { Instant.ofEpochMilli(it.completedAtMillis!!).atZone(zone).toLocalDate() }

        val activeStartDate = if (uiState.settings.streakStartTimestampMillis > 0L) {
            Instant.ofEpochMilli(uiState.settings.streakStartTimestampMillis).atZone(zone).toLocalDate()
        } else {
            today
        }
        val milestoneDaysSet = setOf(1, 3, 7, 14, 21, 30, 90, 180, 365)

        (1..displayedMonth.lengthOfMonth()).associateWith { dayNum ->
            val date = displayedMonth.atDay(dayNum)
            val isFuture = date.isAfter(today)

            var streakDayNumber = 0
            var activeStreakDay = false

            if (!isFuture) {
                if (!date.isBefore(activeStartDate)) {
                    activeStreakDay = true
                    streakDayNumber = ChronoUnit.DAYS.between(activeStartDate, date).toInt()
                } else {
                    // Check archived streaks spanning this date
                    val matchingArchive = uiState.streakHistory.firstOrNull { rec ->
                        val sDate = Instant.ofEpochMilli(rec.startTimestampMillis).atZone(zone).toLocalDate()
                        val eDate = Instant.ofEpochMilli(rec.endTimestampMillis).atZone(zone).toLocalDate()
                        !date.isBefore(sDate) && !date.isAfter(eDate)
                    }
                    if (matchingArchive != null) {
                        activeStreakDay = true
                        val sDate = Instant.ofEpochMilli(matchingArchive.startTimestampMillis)
                            .atZone(zone)
                            .toLocalDate()
                        streakDayNumber = ChronoUnit.DAYS.between(sDate, date).toInt()
                    }
                }
            }

            val milestoneLabels = mutableListOf<String>()
            if (activeStreakDay && streakDayNumber in milestoneDaysSet) {
                milestoneLabels.add("Day $streakDayNumber Streak Milestone")
            }
            completedGoalsByDate[date]?.forEach { goal ->
                milestoneLabels.add("Completed Goal: ${goal.title}")
            }

            DayCalendarStatus(
                date = date,
                isActiveStreakDay = activeStreakDay,
                streakDayNumber = streakDayNumber,
                hasMilestone = milestoneLabels.isNotEmpty(),
                milestoneLabels = milestoneLabels,
                journalEntries = journalsByDate[date].orEmpty(),
                resetsOnDay = resetsByDate[date].orEmpty(),
                dailyScore = scoresByDate[date.toString()]
            )
        }
    }

    val cleanDaysInMonth = remember(dayStatuses) {
        dayStatuses.values.count { it.isActiveStreakDay && it.resetsOnDay.isEmpty() }
    }
    val journalDaysInMonth = remember(dayStatuses) {
        dayStatuses.values.count { it.journalEntries.isNotEmpty() }
    }
    val milestonesInMonth = remember(dayStatuses) {
        dayStatuses.values.count { it.hasMilestone }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(horizontal = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 600.dp)
                .padding(top = 8.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(
                onClick = onBack,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("calendar_back_button")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = "Back",
                    tint = TextPrimary
                )
            }
            Spacer(modifier = Modifier.width(6.dp))
            Column {
                Text(
                    text = "Discipline Calendar",
                    style = MaterialTheme.typography.headlineMedium,
                    color = TextPrimary
                )
                Text(
                    text = "Tap any day to inspect activity & milestones",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary
                )
            }
        }

        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 600.dp)
                .weight(1f),
            contentPadding = PaddingValues(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Month Summary
            item {
                GlassCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        CalendarSummaryMetric("Clean Days", "$cleanDaysInMonth", Modifier.weight(1f))
                        CalendarSummaryMetric("Journal Days", "$journalDaysInMonth", Modifier.weight(1f))
                        CalendarSummaryMetric("Milestones", "$milestonesInMonth", Modifier.weight(1f))
                    }
                }
            }

            // Monthly Heatmap Grid
            item {
                GlassCard(elevated = true) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = { currentMonthOffset -= 1 },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("calendar_prev_month")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                                contentDescription = "Previous Month",
                                tint = TextPrimary
                            )
                        }
                        Text(
                            text = displayedMonth.format(monthFormatter),
                            style = MaterialTheme.typography.titleLarge,
                            color = TextPrimary
                        )
                        IconButton(
                            onClick = { if (currentMonthOffset < 0) currentMonthOffset += 1 },
                            enabled = currentMonthOffset < 0,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("calendar_next_month")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                contentDescription = "Next Month",
                                tint = if (currentMonthOffset < 0) TextPrimary else TextMuted
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    // Weekday headers (Mon - Sun)
                    Row(modifier = Modifier.fillMaxWidth()) {
                        listOf("M", "T", "W", "T", "F", "S", "S").forEach { dayLabel ->
                            Text(
                                text = dayLabel,
                                style = MaterialTheme.typography.labelSmall,
                                color = TextSecondary,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    val firstDayOffset = displayedMonth.atDay(1).dayOfWeek.value - 1 // 0..6 (Mon..Sun)
                    val totalDays = displayedMonth.lengthOfMonth()
                    val totalCells = firstDayOffset + totalDays
                    val rowCount = (totalCells + 6) / 7

                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        for (row in 0 until rowCount) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                for (col in 0 until 7) {
                                    val cellIndex = row * 7 + col
                                    val dayNumber = cellIndex - firstDayOffset + 1
                                    if (dayNumber in 1..totalDays) {
                                        val status = dayStatuses[dayNumber]!!
                                        CalendarDayCell(
                                            dayNumber = dayNumber,
                                            status = status,
                                            isToday = status.date == today,
                                            onClick = { selectedDateIso = status.date.toString() },
                                            modifier = Modifier.weight(1f)
                                        )
                                    } else {
                                        Spacer(
                                            modifier = Modifier
                                                .weight(1f)
                                                .aspectRatio(1f)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Legend
            item {
                GlassCard {
                    Text(
                        text = "Legend",
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        LegendSwatch(
                            color = palette.primaryAccent.copy(alpha = 0.72f),
                            label = "Streak Day",
                            modifier = Modifier.weight(1f)
                        )
                        LegendSwatch(
                            color = GoldAccent,
                            label = "Milestone",
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        LegendSwatch(
                            color = SuccessEmerald,
                            label = "Journaled",
                            modifier = Modifier.weight(1f)
                        )
                        LegendSwatch(
                            color = DangerCrimson,
                            label = "Streak Reset",
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }
    }

    // Selected Date Detail Dialog
    val selectedDayStatus = remember(selectedDateIso, dayStatuses) {
        selectedDateIso?.let { iso ->
            dayStatuses.values.firstOrNull { it.date.toString() == iso }
        }
    }
    selectedDayStatus?.let { status ->
        AlertDialog(
            onDismissRequest = { selectedDateIso = null },
            containerColor = palette.surfaceCardElevated,
            titleContentColor = TextPrimary,
            textContentColor = TextSecondary,
            title = {
                Text(
                    text = status.date.format(dayDetailFormatter),
                    style = MaterialTheme.typography.titleLarge
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (status.date.isAfter(today)) {
                        Text(
                            text = "Upcoming day — keep building toward it one decision at a time.",
                            style = MaterialTheme.typography.bodyMedium
                        )
                    } else {
                        DetailRow(
                            icon = Icons.Rounded.LocalFireDepartment,
                            tint = if (status.isActiveStreakDay) palette.primaryAccent else TextMuted,
                            title = if (status.isActiveStreakDay) {
                                "Active Discipline (Day ${status.streakDayNumber})"
                            } else {
                                "No recorded streak on this date"
                            }
                        )

                        status.dailyScore?.let { score ->
                            DetailRow(
                                icon = Icons.Rounded.EmojiEvents,
                                tint = GoldAccent,
                                title = "Discipline Score: ${score.score}/100 (Streak ${score.streakPoints} • Journal ${score.journalPoints} • Goal ${score.goalPoints})"
                            )
                        }

                        if (status.milestoneLabels.isNotEmpty()) {
                            status.milestoneLabels.forEach { label ->
                                DetailRow(
                                    icon = Icons.Rounded.EmojiEvents,
                                    tint = GoldAccent,
                                    title = label
                                )
                            }
                        }

                        if (status.journalEntries.isNotEmpty()) {
                            val isJournalLocked = uiState.settings.journalLockEnabled && !uiState.isJournalUnlocked
                            val journalLabel = if (isJournalLocked) {
                                "${status.journalEntries.size} Private Journal ${if (status.journalEntries.size == 1) "Entry" else "Entries"} (Locked)"
                            } else {
                                "${status.journalEntries.size} Journal ${if (status.journalEntries.size == 1) "Entry" else "Entries"}: ${status.journalEntries.joinToString { it.title }}"
                            }
                            DetailRow(
                                icon = Icons.Rounded.AutoStories,
                                tint = SuccessEmerald,
                                title = journalLabel
                            )
                        }

                        if (status.resetsOnDay.isNotEmpty()) {
                            status.resetsOnDay.forEach { reset ->
                                DetailRow(
                                    icon = Icons.Rounded.Refresh,
                                    tint = DangerCrimson,
                                    title = "Reset after ${DisciplineCatalog.formatDurationReadable(reset.durationMillis)}" +
                                        if (reset.reasonNote.isNotBlank()) " — \"${reset.reasonNote}\"" else ""
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { selectedDateIso = null }) {
                    Text("Close", color = palette.primaryAccent)
                }
            }
        )
    }
}

@Composable
private fun CalendarSummaryMetric(label: String, value: String, modifier: Modifier = Modifier) {
    Column(modifier = modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(text = value, style = MaterialTheme.typography.titleLarge, color = TextPrimary)
        Text(text = label, style = MaterialTheme.typography.labelSmall, color = TextSecondary)
    }
}

@Composable
private fun CalendarDayCell(
    dayNumber: Int,
    status: DayCalendarStatus,
    isToday: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalAppPalette.current

    val cellFill = when {
        status.resetsOnDay.isNotEmpty() -> DangerCrimson.copy(alpha = 0.30f)
        status.isActiveStreakDay -> {
            val intensity = when {
                status.streakDayNumber >= 30 -> 0.78f
                status.streakDayNumber >= 14 -> 0.58f
                status.streakDayNumber >= 7 -> 0.44f
                status.streakDayNumber >= 1 -> 0.32f
                else -> 0.22f
            }
            palette.primaryAccent.copy(alpha = intensity)
        }
        status.journalEntries.isNotEmpty() -> SuccessEmerald.copy(alpha = 0.20f)
        else -> Color.White.copy(alpha = 0.05f)
    }

    val borderColor = when {
        isToday -> palette.secondaryAccent
        status.hasMilestone -> GoldAccent.copy(alpha = 0.8f)
        else -> Color.White.copy(alpha = 0.08f)
    }

    Box(
        modifier = modifier
            .aspectRatio(1f)
            .clip(RoundedCornerShape(10.dp))
            .background(cellFill)
            .border(
                width = if (isToday || status.hasMilestone) 1.5.dp else 1.dp,
                color = borderColor,
                shape = RoundedCornerShape(10.dp)
            )
            .clickable(onClick = onClick)
            .padding(3.dp)
    ) {
        Text(
            text = "$dayNumber",
            fontSize = 12.sp,
            fontWeight = if (isToday) FontWeight.Bold else FontWeight.Medium,
            color = if (status.isActiveStreakDay || isToday) TextPrimary else TextSecondary,
            modifier = Modifier.align(Alignment.Center)
        )

        Row(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 1.dp),
            horizontalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            if (status.hasMilestone) {
                Box(
                    modifier = Modifier
                        .size(4.dp)
                        .clip(CircleShape)
                        .background(GoldAccent)
                )
            }
            if (status.journalEntries.isNotEmpty()) {
                Box(
                    modifier = Modifier
                        .size(4.dp)
                        .clip(CircleShape)
                        .background(SuccessEmerald)
                )
            }
            if (status.resetsOnDay.isNotEmpty()) {
                Box(
                    modifier = Modifier
                        .size(4.dp)
                        .clip(CircleShape)
                        .background(DangerCrimson)
                )
            }
        }
    }
}

@Composable
private fun LegendSwatch(color: Color, label: String, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(
            modifier = Modifier
                .size(12.dp)
                .clip(CircleShape)
                .background(color)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = TextSecondary
        )
    }
}

@Composable
private fun DetailRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    tint: Color,
    title: String
) {
    Row(
        verticalAlignment = Alignment.Top,
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(18.dp)
        )
        Text(
            text = title,
            style = MaterialTheme.typography.bodyMedium,
            color = TextPrimary
        )
    }
}
