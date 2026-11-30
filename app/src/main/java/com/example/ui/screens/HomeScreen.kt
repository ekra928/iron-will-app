package com.example.ui.screens

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Assessment
import androidx.compose.material.icons.rounded.CalendarMonth
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FormatQuote
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import kotlinx.coroutines.launch
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.R
import com.example.data.local.MyWhyEntity
import com.example.domain.DisciplineCatalog
import com.example.ui.IronWillUiState
import com.example.ui.LiveTimerState
import com.example.ui.components.GlassCard
import com.example.ui.components.ResetStreakConfirmationDialog
import com.example.ui.components.StreakCircularTimer
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import com.example.ui.theme.LocalAppPalette
import com.example.ui.theme.OutfitFontFamily
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import com.example.util.ClipboardHelper
import com.example.util.ShareProgressHelper

@Composable
fun HomeScreen(
    uiState: IronWillUiState,
    liveTimerStateFlow: StateFlow<LiveTimerState>,
    onOpenAchievements: () -> Unit,
    onOpenDisciplineLevels: () -> Unit,
    onOpenCalendar: () -> Unit,
    onOpenReports: () -> Unit,
    onOpenSos: () -> Unit,
    onOpenMyWhy: () -> Unit,
    onResetStreak: (String) -> Unit,
    onCustomizeBadge: (String, String) -> Unit,
    onShowMessage: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val palette = LocalAppPalette.current
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var showResetDialog by rememberSaveable { mutableStateOf(false) }
    var showBadgeDialog by rememberSaveable { mutableStateOf(false) }
    var isSharing by remember { mutableStateOf(false) }

    val sosInteractionSource = remember { MutableInteractionSource() }
    val isSosPressed by sosInteractionSource.collectIsPressedAsState()
    val sosScale by animateFloatAsState(
        targetValue = if (uiState.settings.reduceMotion || !isSosPressed) 1f else 0.97f,
        animationSpec = spring(dampingRatio = 0.7f),
        label = "sos_cta_scale"
    )

    val badgeOption = remember(uiState.settings.badgeIconId) {
        DisciplineCatalog.badgeIconById(uiState.settings.badgeIconId)
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Spacer(modifier = Modifier.statusBarsPadding())
        Spacer(modifier = Modifier.height(12.dp))
        // 1. TOP HEADER BAR
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 600.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Surface(
                shape = CircleShape,
                color = Color.White.copy(alpha = 0.10f),
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.14f))
            ) {
                IconButton(
                    onClick = onOpenAchievements,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("header_achievements_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.EmojiEvents,
                        contentDescription = "Open Achievements",
                        tint = palette.secondaryAccent
                    )
                }
            }

            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 10.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = uiState.settings.customQuote,
                    fontFamily = OutfitFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 18.sp,
                    color = TextPrimary,
                    textAlign = TextAlign.Center,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Surface(
                shape = CircleShape,
                color = Color.White.copy(alpha = 0.10f),
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.14f))
            ) {
                IconButton(
                    onClick = {
                        if (!isSharing) {
                            isSharing = true
                            scope.launch {
                                try {
                                    val timerSnapshot = liveTimerStateFlow.value
                                    ShareProgressHelper.shareProgressImage(
                                        context = context,
                                        elapsed = timerSnapshot.elapsed,
                                        levelName = timerSnapshot.currentLevel.name,
                                        badgeLabel = uiState.settings.badgeLabel,
                                        quote = uiState.settings.customQuote,
                                        goalDays = uiState.settings.activeGoalDays,
                                        theme = palette
                                    ).onFailure {
                                        onShowMessage("Unable to share progress image right now.")
                                    }
                                } finally {
                                    isSharing = false
                                }
                            }
                        }
                    },
                    enabled = !isSharing,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("header_share_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Share,
                        contentDescription = "Share Progress Image",
                        tint = TextPrimary
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        // 2. DISCIPLINE LEVEL BUTTON ("Iron Will >")
        LiveLevelPill(
            liveTimerStateFlow = liveTimerStateFlow,
            onClick = onOpenDisciplineLevels
        )

        Spacer(modifier = Modifier.height(14.dp))

        // 3. MOTIVATION BADGE
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .clip(RoundedCornerShape(16.dp))
                .clickable { showBadgeDialog = true }
                .padding(horizontal = 14.dp, vertical = 6.dp)
                .testTag("motivation_badge_button")
        ) {
            Box(
                modifier = Modifier
                    .size(54.dp)
                    .shadow(10.dp, CircleShape, ambientColor = palette.primaryAccent)
                    .clip(CircleShape)
                    .background(
                        Brush.linearGradient(
                            listOf(
                                palette.primaryAccent.copy(alpha = 0.90f),
                                palette.secondaryAccent.copy(alpha = 0.85f)
                            )
                        )
                    )
                    .border(2.dp, Color.White.copy(alpha = 0.35f), CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = badgeOption.icon,
                    contentDescription = uiState.settings.badgeLabel,
                    tint = Color.White,
                    modifier = Modifier.size(28.dp)
                )
            }
            Spacer(modifier = Modifier.height(6.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = uiState.settings.badgeLabel,
                    style = MaterialTheme.typography.labelLarge,
                    color = TextPrimary
                )
                Spacer(modifier = Modifier.width(4.dp))
                Icon(
                    imageVector = Icons.Rounded.Edit,
                    contentDescription = "Customize badge",
                    tint = TextSecondary.copy(alpha = 0.7f),
                    modifier = Modifier.size(13.dp)
                )
            }
        }

        Spacer(modifier = Modifier.height(16.dp))

        // 4. MAIN STREAK CIRCULAR TIMER (isolated 1s recomposition)
        LiveStreakCircularTimer(
            liveTimerStateFlow = liveTimerStateFlow,
            diameter = 256.dp
        )

        Spacer(modifier = Modifier.height(22.dp))

        // 5. PRIMARY SOS CTA ("I'm feeling weak") + MUTED RESET ACTION
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 600.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Button(
                onClick = onOpenSos,
                interactionSource = sosInteractionSource,
                shape = RoundedCornerShape(18.dp),
                colors = ButtonDefaults.buttonColors(containerColor = palette.primaryAccent),
                modifier = Modifier
                    .fillMaxWidth()
                    .scale(sosScale)
                    .minimumInteractiveComponentSize()
                    .shadow(
                        elevation = 12.dp,
                        shape = RoundedCornerShape(18.dp),
                        ambientColor = palette.primaryAccent,
                        spotColor = palette.primaryAccent
                    )
                    .testTag("sos_feeling_weak_button")
            ) {
                Row(
                    modifier = Modifier.padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Shield,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(24.dp)
                    )
                    Spacer(modifier = Modifier.width(12.dp))
                    Column {
                        Text(
                            text = stringResource(R.string.home_feeling_weak_cta),
                            fontFamily = OutfitFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 17.sp,
                            color = Color.White
                        )
                        Text(
                            text = stringResource(R.string.home_feeling_weak_subtitle),
                            fontSize = 12.sp,
                            color = Color.White.copy(alpha = 0.85f)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            TextButton(
                onClick = { showResetDialog = true },
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("reset_streak_button")
            ) {
                Icon(
                    imageVector = Icons.Rounded.Refresh,
                    contentDescription = null,
                    tint = TextSecondary,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = stringResource(R.string.home_reset_muted),
                    fontSize = 13.sp,
                    color = TextSecondary
                )
            }
        }

        Spacer(modifier = Modifier.height(14.dp))

        // 6. DAILY MOTIVATIONAL QUOTE & QUICK STATS
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 600.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            val dailyWhy = uiState.dailyMyWhy
            if (dailyWhy != null) {
                GlassCard(
                    modifier = Modifier
                        .clickable(onClick = onOpenMyWhy)
                        .testTag("home_daily_my_why_card")
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        if (dailyWhy.emoji.isNotBlank()) {
                            Text(
                                text = dailyWhy.emoji,
                                fontSize = 24.sp
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.Favorite,
                                contentDescription = null,
                                tint = palette.secondaryAccent,
                                modifier = Modifier.size(22.dp)
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = stringResource(R.string.my_why_home_card_label),
                                style = MaterialTheme.typography.labelLarge.copy(fontSize = 12.sp),
                                color = palette.secondaryAccent
                            )
                            Spacer(modifier = Modifier.height(2.dp))
                            Text(
                                text = dailyWhy.text,
                                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp),
                                color = TextPrimary
                            )
                        }
                        IconButton(
                            onClick = onOpenMyWhy,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("open_my_why_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Edit,
                                contentDescription = stringResource(R.string.my_why_manage_cd),
                                tint = TextSecondary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                }
            } else {
                Surface(
                    onClick = onOpenMyWhy,
                    modifier = Modifier
                        .fillMaxWidth()
                        .minimumInteractiveComponentSize()
                        .testTag("open_my_why_button"),
                    shape = RoundedCornerShape(16.dp),
                    color = palette.surfaceCard,
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.12f))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.weight(1f)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Favorite,
                                contentDescription = null,
                                tint = palette.secondaryAccent,
                                modifier = Modifier.size(20.dp)
                            )
                            Text(
                                text = stringResource(
                                    R.string.my_why_home_empty_cta,
                                    uiState.myWhyReasons.size
                                ),
                                style = MaterialTheme.typography.bodyMedium.copy(fontSize = 14.sp),
                                color = TextPrimary
                            )
                        }
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                            contentDescription = stringResource(R.string.my_why_manage_cd),
                            tint = TextSecondary
                        )
                    }
                }
            }

            GlassCard {
                Row(
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(
                        imageVector = Icons.Rounded.FormatQuote,
                        contentDescription = null,
                        tint = palette.secondaryAccent,
                        modifier = Modifier.size(22.dp)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Daily Resolve",
                            style = MaterialTheme.typography.labelSmall,
                            color = palette.secondaryAccent
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        SelectionContainer {
                            Text(
                                text = "\"${uiState.dailyQuote}\"",
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextPrimary
                            )
                        }
                    }
                    IconButton(
                        onClick = {
                            ClipboardHelper.copyText(
                                context,
                                "Daily Resolve Quote",
                                uiState.dailyQuote
                            )
                            onShowMessage("Quote copied to clipboard.")
                        },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("copy_quote_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ContentCopy,
                            contentDescription = "Copy quote",
                            tint = TextSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                }
            }

            GlassCard(elevated = true) {
                val score = uiState.todayScore
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Daily Discipline Score",
                            style = MaterialTheme.typography.labelSmall,
                            color = palette.secondaryAccent
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = score.message,
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextPrimary
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Text(
                        text = "${score.totalScore}/100",
                        fontFamily = OutfitFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 24.sp,
                        color = palette.secondaryAccent
                    )
                }
                Spacer(modifier = Modifier.height(10.dp))
                LinearProgressIndicator(
                    progress = { (score.totalScore / 100f).coerceIn(0f, 1f) },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(8.dp)
                        .clip(RoundedCornerShape(50)),
                    color = palette.primaryAccent,
                    trackColor = Color.White.copy(alpha = 0.12f)
                )
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    ScoreBreakdownTag("Streak ${score.streakPoints}/50")
                    ScoreBreakdownTag("Journal ${score.journalPoints}/25")
                    ScoreBreakdownTag("Goal ${score.goalPoints}/25")
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Surface(
                    onClick = onOpenCalendar,
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                        .testTag("open_calendar_button"),
                    shape = RoundedCornerShape(16.dp),
                    color = palette.surfaceCard,
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.12f))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 14.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CalendarMonth,
                            contentDescription = "Open Discipline Calendar",
                            tint = palette.secondaryAccent,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Calendar",
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary
                        )
                    }
                }
                Surface(
                    onClick = onOpenReports,
                    modifier = Modifier
                        .weight(1f)
                        .minimumInteractiveComponentSize()
                        .testTag("open_reports_button"),
                    shape = RoundedCornerShape(16.dp),
                    color = palette.surfaceCard,
                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.12f))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 14.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Assessment,
                            contentDescription = "Open Progress Reports",
                            tint = palette.secondaryAccent,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "Reports",
                            style = MaterialTheme.typography.titleMedium,
                            color = TextPrimary
                        )
                    }
                }
            }

            GlassCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    LiveBestStreakStat(
                        liveTimerStateFlow = liveTimerStateFlow,
                        modifier = Modifier.weight(1f)
                    )
                    StatColumn(
                        label = "Started",
                        value = DisciplineCatalog.formatDateShort(uiState.settings.streakStartTimestampMillis),
                        modifier = Modifier.weight(1f)
                    )
                    StatColumn(
                        label = "Resets",
                        value = "${uiState.settings.totalRelapses}",
                        modifier = Modifier.weight(0.7f)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(88.dp))
    }

    // RESET CONFIRMATION DIALOG
    if (showResetDialog) {
        HomeResetDialog(
            liveTimerStateFlow = liveTimerStateFlow,
            myWhyReasons = uiState.myWhyReasons,
            onDismiss = { showResetDialog = false },
            onConfirmReset = { note ->
                onResetStreak(note)
                showResetDialog = false
            }
        )
    }

    // BADGE CUSTOMIZATION DIALOG
    if (showBadgeDialog) {
        BadgeCustomizationDialog(
            currentLabel = uiState.settings.badgeLabel,
            currentIconId = uiState.settings.badgeIconId,
            onDismiss = { showBadgeDialog = false },
            onSave = { label, iconId ->
                onCustomizeBadge(label, iconId)
                showBadgeDialog = false
            }
        )
    }
}

@Composable
private fun LiveLevelPill(
    liveTimerStateFlow: StateFlow<LiveTimerState>,
    onClick: () -> Unit
) {
    val level by remember(liveTimerStateFlow) {
        liveTimerStateFlow.map { it.currentLevel }.distinctUntilChanged()
    }.collectAsStateWithLifecycle(initialValue = liveTimerStateFlow.value.currentLevel)

    Surface(
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(50))
            .clickable(onClick = onClick)
            .testTag("discipline_level_button"),
        shape = RoundedCornerShape(50),
        color = Color.White.copy(alpha = 0.12f),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.18f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 18.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(Color(level.badgeColorHex))
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = level.name,
                style = MaterialTheme.typography.titleMedium,
                color = TextPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(modifier = Modifier.width(4.dp))
            Icon(
                imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                contentDescription = "View Discipline Levels",
                tint = TextSecondary,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

@Composable
private fun LiveStreakCircularTimer(
    liveTimerStateFlow: StateFlow<LiveTimerState>,
    diameter: androidx.compose.ui.unit.Dp
) {
    val liveTimer by liveTimerStateFlow.collectAsStateWithLifecycle()
    StreakCircularTimer(
        elapsed = liveTimer.elapsed,
        goalDays = liveTimer.activeGoalDays,
        goalProgressFraction = liveTimer.goalProgressFraction,
        diameter = diameter
    )
}

@Composable
private fun LiveBestStreakStat(
    liveTimerStateFlow: StateFlow<LiveTimerState>,
    modifier: Modifier = Modifier
) {
    val bestMillis by remember(liveTimerStateFlow) {
        liveTimerStateFlow.map { it.bestStreakMillis }.distinctUntilChanged()
    }.collectAsStateWithLifecycle(initialValue = liveTimerStateFlow.value.bestStreakMillis)
    StatColumn(
        label = "Best Streak",
        value = DisciplineCatalog.formatDurationReadable(bestMillis),
        modifier = modifier
    )
}

@Composable
private fun HomeResetDialog(
    liveTimerStateFlow: StateFlow<LiveTimerState>,
    myWhyReasons: List<MyWhyEntity>,
    onDismiss: () -> Unit,
    onConfirmReset: (String) -> Unit
) {
    val liveTimer by liveTimerStateFlow.collectAsStateWithLifecycle()
    ResetStreakConfirmationDialog(
        elapsed = liveTimer.elapsed,
        myWhyReasons = myWhyReasons,
        onDismiss = onDismiss,
        onConfirmReset = onConfirmReset
    )
}

@Composable
private fun ScoreBreakdownTag(text: String) {
    Surface(
        shape = RoundedCornerShape(50),
        color = Color.White.copy(alpha = 0.08f)
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelSmall,
            color = TextSecondary,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
        )
    }
}

@Composable
private fun StatColumn(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = TextSecondary
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium,
            color = TextPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun BadgeCustomizationDialog(
    currentLabel: String,
    currentIconId: String,
    onDismiss: () -> Unit,
    onSave: (String, String) -> Unit
) {
    val palette = LocalAppPalette.current
    var label by rememberSaveable { mutableStateOf(currentLabel) }
    var selectedIconId by rememberSaveable { mutableStateOf(currentIconId) }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = palette.surfaceCardElevated,
        titleContentColor = TextPrimary,
        textContentColor = TextSecondary,
        title = { Text("Customize Badge", style = MaterialTheme.typography.titleLarge) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                OutlinedTextField(
                    value = label,
                    onValueChange = { if (it.length <= 24) label = it },
                    label = { Text("Motivational Badge Label") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Text("Select Emblem Icon", style = MaterialTheme.typography.labelLarge, color = TextPrimary)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    items(DisciplineCatalog.badgeIcons) { option ->
                        val isSelected = option.id == selectedIconId
                        Surface(
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clip(RoundedCornerShape(14.dp))
                                .clickable { selectedIconId = option.id },
                            shape = RoundedCornerShape(14.dp),
                            color = if (isSelected) palette.primaryAccent.copy(alpha = 0.25f) else Color.White.copy(alpha = 0.06f),
                            border = BorderStroke(
                                1.5.dp,
                                if (isSelected) palette.primaryAccent else Color.White.copy(alpha = 0.12f)
                            )
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Icon(
                                    imageVector = option.icon,
                                    contentDescription = option.label,
                                    tint = if (isSelected) palette.secondaryAccent else TextPrimary,
                                    modifier = Modifier.size(24.dp)
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = option.label,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TextPrimary
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(label.trim().ifEmpty { "Firm Believer" }, selectedIconId) },
                colors = ButtonDefaults.buttonColors(containerColor = palette.primaryAccent)
            ) {
                Text("Save Badge", color = Color.White)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = TextSecondary)
            }
        }
    )
}
