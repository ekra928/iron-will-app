package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.domain.DailyScoreCalculator
import com.example.domain.DisciplineCatalog
import com.example.ui.IronWillUiState
import com.example.ui.components.GlassCard
import com.example.ui.theme.DangerCrimson
import com.example.ui.theme.GoldAccent
import com.example.ui.theme.LocalAppPalette
import com.example.ui.theme.OutfitFontFamily
import com.example.ui.theme.SuccessEmerald
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.util.ReportSharePayload
import com.example.util.ShareProgressHelper
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter

@Composable
fun ProgressReportScreen(
    uiState: IronWillUiState,
    onBack: () -> Unit,
    onShowMessage: (String) -> Unit = {},
    modifier: Modifier = Modifier
) {
    BackHandler(onBack = onBack)

    val palette = LocalAppPalette.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var isSharing by remember { mutableStateOf(false) }
    var periodTab by rememberSaveable { mutableIntStateOf(0) } // 0 = Weekly (7d), 1 = Monthly (30d)
    val periodDays = if (periodTab == 0) 7 else 30
    val periodTitle = if (periodTab == 0) "Weekly Report (7 Days)" else "Monthly Report (30 Days)"

    val zone = remember { ZoneId.systemDefault() }
    val today = remember(uiState.todayScore.dateIso) { LocalDate.parse(uiState.todayScore.dateIso) }
    val cutoffMillis = remember(today, periodDays) {
        today.minusDays((periodDays - 1).toLong())
            .atStartOfDay(zone)
            .toInstant()
            .toEpochMilli()
    }

    val trendScores = remember(
        periodDays,
        uiState.dailyScores,
        uiState.todayScore,
        uiState.settings.streakStartTimestampMillis,
        uiState.streakHistory,
        uiState.journalEntries,
        uiState.goals
    ) {
        val storedByDate = uiState.dailyScores.associateBy { it.dateIso }
        (periodDays - 1 downTo 0).map { offset ->
            val date = today.minusDays(offset.toLong())
            val stored = storedByDate[date.toString()]
            val score = when {
                date == today -> uiState.todayScore.totalScore
                stored != null -> stored.score
                else -> DailyScoreCalculator.calculateForDate(
                    date = date,
                    streakStartMillis = uiState.settings.streakStartTimestampMillis,
                    streakHistory = uiState.streakHistory,
                    journalEntries = uiState.journalEntries,
                    goals = uiState.goals,
                    activeGoalDays = uiState.settings.activeGoalDays
                ).totalScore
            }
            date to score
        }
    }

    val avgScore = remember(trendScores) {
        if (trendScores.isEmpty()) 0 else trendScores.sumOf { it.second } / trendScores.size
    }

    val journalInPeriod = remember(uiState.journalEntries, cutoffMillis) {
        uiState.journalEntries.count { it.createdAtMillis >= cutoffMillis }
    }
    val resetsInPeriod = remember(uiState.streakHistory, cutoffMillis) {
        uiState.streakHistory.count { it.endTimestampMillis >= cutoffMillis }
    }
    val completedGoalsCount = remember(uiState.goals, uiState.elapsed.days) {
        uiState.goals.count { it.isCompleted || uiState.elapsed.days >= it.targetDays }
    }
    val cleanDaysInPeriod = remember(trendScores, uiState.streakHistory) {
        val resetDates = uiState.streakHistory.map {
            Instant.ofEpochMilli(it.endTimestampMillis).atZone(zone).toLocalDate()
        }.toSet()
        trendScores.count { (date, score) -> score >= 25 && date !in resetDates }
    }

    val currentStreakText = "${uiState.elapsed.days}d ${uiState.elapsed.hours}h"
    val bestStreakText = DisciplineCatalog.formatDurationReadable(uiState.bestStreakMillis)
    val unlockedCountText = "${uiState.unlockedAchievements.size}/${DisciplineCatalog.achievements.size}"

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
                .padding(top = 8.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("report_back_button")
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
                        text = "Progress Report",
                        style = MaterialTheme.typography.headlineMedium,
                        color = TextPrimary
                    )
                    Text(
                        text = "Real discipline analytics & trends",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary
                    )
                }
            }
            val triggerShare: () -> Unit = {
                if (!isSharing) {
                    isSharing = true
                    scope.launch {
                        try {
                            ShareProgressHelper.shareReportImage(
                                context = context,
                                payload = ReportSharePayload(
                                    periodTitle = periodTitle,
                                    currentStreakText = currentStreakText,
                                    bestStreakText = bestStreakText,
                                    totalResets = uiState.settings.totalRelapses,
                                    completedGoals = completedGoalsCount,
                                    journalCount = uiState.journalEntries.size,
                                    achievementsUnlocked = unlockedCountText,
                                    todayScore = uiState.todayScore.totalScore,
                                    averageScore = avgScore,
                                    dailyTrendScores = trendScores.map { it.second }
                                ),
                                theme = palette
                            ).onFailure {
                                onShowMessage("Unable to share report image right now.")
                            }
                        } finally {
                            isSharing = false
                        }
                    }
                }
            }
            IconButton(
                onClick = triggerShare,
                enabled = !isSharing,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("share_report_icon_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Share,
                    contentDescription = "Share Report Image",
                    tint = TextPrimary
                )
            }
        }

        // Weekly / Monthly Segmented Toggle
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 600.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            PeriodSwitchPill(
                label = "Weekly (7d)",
                selected = periodTab == 0,
                onClick = { periodTab = 0 },
                modifier = Modifier
                    .weight(1f)
                    .testTag("report_tab_weekly")
            )
            PeriodSwitchPill(
                label = "Monthly (30d)",
                selected = periodTab == 1,
                onClick = { periodTab = 1 },
                modifier = Modifier
                    .weight(1f)
                    .testTag("report_tab_monthly")
            )
        }

        Spacer(modifier = Modifier.height(12.dp))

        LazyColumn(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 600.dp)
                .weight(1f),
            contentPadding = PaddingValues(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Discipline Score Summary Card
            item {
                GlassCard(elevated = true) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = "Today's Discipline Score",
                                style = MaterialTheme.typography.labelSmall,
                                color = palette.secondaryAccent
                            )
                            Text(
                                text = "${uiState.todayScore.totalScore} / 100",
                                fontFamily = OutfitFontFamily,
                                fontWeight = FontWeight.Bold,
                                style = MaterialTheme.typography.displayMedium,
                                color = TextPrimary
                            )
                            Text(
                                text = uiState.todayScore.message,
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextSecondary
                            )
                        }
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = palette.primaryAccent.copy(alpha = 0.20f)
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text(
                                    text = "$avgScore",
                                    style = MaterialTheme.typography.titleLarge,
                                    color = palette.secondaryAccent
                                )
                                Text(
                                    text = "${periodDays}d Avg",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TextSecondary
                                )
                            }
                        }
                    }
                }
            }

            // Score Trend Chart
            item {
                GlassCard {
                    Text(
                        text = if (periodTab == 0) "Weekly Score Trend" else "Monthly Score Trend",
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "$cleanDaysInPeriod of $periodDays days with active clean discipline",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary
                    )
                    Spacer(modifier = Modifier.height(14.dp))

                    val barAccent = palette.primaryAccent
                    val barGold = palette.secondaryAccent
                    Canvas(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(130.dp)
                    ) {
                        val count = trendScores.size.coerceAtLeast(1)
                        val slotW = size.width / count.toFloat()
                        val barW = (slotW * 0.56f).coerceIn(4.dp.toPx(), 24.dp.toPx())
                        val radiusPx = 4.dp.toPx()

                        trendScores.forEachIndexed { idx, (_, score) ->
                            val cx = slotW * (idx + 0.5f)
                            val left = cx - barW / 2f

                            drawRoundRect(
                                color = Color.White.copy(alpha = 0.08f),
                                topLeft = Offset(left, 0f),
                                size = Size(barW, size.height),
                                cornerRadius = CornerRadius(radiusPx, radiusPx)
                            )

                            val h = (score.coerceIn(0, 100) / 100f) * size.height
                            if (h > 1f) {
                                drawRoundRect(
                                    color = if (score >= 75) barGold else barAccent,
                                    topLeft = Offset(left, size.height - h),
                                    size = Size(barW, h),
                                    cornerRadius = CornerRadius(radiusPx, radiusPx)
                                )
                            }
                        }
                    }

                    if (periodTab == 0) {
                        Spacer(modifier = Modifier.height(6.dp))
                        val dayFmt = DateTimeFormatter.ofPattern("E")
                        Row(modifier = Modifier.fillMaxWidth()) {
                            trendScores.forEach { (date, _) ->
                                Text(
                                    text = date.format(dayFmt).take(2),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TextSecondary,
                                    modifier = Modifier.weight(1f),
                                    textAlign = androidx.compose.ui.text.style.TextAlign.Center
                                )
                            }
                        }
                    }
                }
            }

            // Key Stats Grid
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                        ReportStatCard(
                            icon = Icons.Rounded.LocalFireDepartment,
                            tint = palette.primaryAccent,
                            label = "Current Streak",
                            value = currentStreakText,
                            modifier = Modifier.weight(1f)
                        )
                        ReportStatCard(
                            icon = Icons.Rounded.Star,
                            tint = GoldAccent,
                            label = "Best Streak",
                            value = bestStreakText,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                        ReportStatCard(
                            icon = Icons.Rounded.Flag,
                            tint = SuccessEmerald,
                            label = "Completed Goals",
                            value = "$completedGoalsCount / ${uiState.goals.size}",
                            modifier = Modifier.weight(1f)
                        )
                        ReportStatCard(
                            icon = Icons.Rounded.EmojiEvents,
                            tint = palette.secondaryAccent,
                            label = "Achievements",
                            value = unlockedCountText,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                        ReportStatCard(
                            icon = Icons.Rounded.AutoStories,
                            tint = SuccessEmerald,
                            label = "Journal (${periodDays}d / All)",
                            value = "$journalInPeriod / ${uiState.journalEntries.size}",
                            modifier = Modifier.weight(1f)
                        )
                        ReportStatCard(
                            icon = Icons.Rounded.Refresh,
                            tint = DangerCrimson,
                            label = "Resets (${periodDays}d / All)",
                            value = "$resetsInPeriod / ${uiState.settings.totalRelapses}",
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            // Period Activity Progress
            item {
                GlassCard {
                    Text(
                        text = "$periodDays-Day Consistency Rate",
                        style = MaterialTheme.typography.titleMedium,
                        color = TextPrimary
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    val consistency = (cleanDaysInPeriod.toFloat() / periodDays.toFloat()).coerceIn(0f, 1f)
                    LinearProgressIndicator(
                        progress = { consistency },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(10.dp)
                            .clip(RoundedCornerShape(50)),
                        color = SuccessEmerald,
                        trackColor = Color.White.copy(alpha = 0.12f)
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = "${(consistency * 100).toInt()}% of days in this period remained disciplined.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary
                    )
                }
            }

            // Share Report Button
            item {
                Button(
                    onClick = {
                        if (!isSharing) {
                            isSharing = true
                            scope.launch {
                                try {
                                    ShareProgressHelper.shareReportImage(
                                        context = context,
                                        payload = ReportSharePayload(
                                            periodTitle = periodTitle,
                                            currentStreakText = currentStreakText,
                                            bestStreakText = bestStreakText,
                                            totalResets = uiState.settings.totalRelapses,
                                            completedGoals = completedGoalsCount,
                                            journalCount = uiState.journalEntries.size,
                                            achievementsUnlocked = unlockedCountText,
                                            todayScore = uiState.todayScore.totalScore,
                                            averageScore = avgScore,
                                            dailyTrendScores = trendScores.map { it.second }
                                        ),
                                        theme = palette
                                    ).onFailure {
                                        onShowMessage("Unable to share report image right now.")
                                    }
                                } finally {
                                    isSharing = false
                                }
                            }
                        }
                    },
                    enabled = !isSharing,
                    colors = ButtonDefaults.buttonColors(containerColor = palette.primaryAccent),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp)
                        .testTag("share_report_button")
                ) {
                    Icon(Icons.Rounded.Share, contentDescription = null, tint = Color.White)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Export & Share Report PNG", color = Color.White)
                }
            }
        }
    }
}

@Composable
private fun PeriodSwitchPill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalAppPalette.current
    Surface(
        onClick = onClick,
        modifier = modifier.minimumInteractiveComponentSize(),
        shape = RoundedCornerShape(14.dp),
        color = if (selected) palette.primaryAccent.copy(alpha = 0.28f) else palette.surfaceCard,
        border = BorderStroke(
            1.dp,
            if (selected) palette.primaryAccent else Color.White.copy(alpha = 0.10f)
        )
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            color = if (selected) TextPrimary else TextSecondary,
            textAlign = androidx.compose.ui.text.style.TextAlign.Center,
            modifier = Modifier.padding(vertical = 12.dp, horizontal = 12.dp)
        )
    }
}

@Composable
private fun ReportStatCard(
    icon: ImageVector,
    tint: Color,
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    GlassCard(modifier = modifier) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(22.dp)
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.titleLarge,
            color = TextPrimary
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = TextSecondary
        )
    }
}
