package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.domain.AchievementDef
import com.example.domain.DisciplineCatalog
import com.example.ui.IronWillUiState
import com.example.ui.components.GlassCard
import com.example.ui.components.ScrollTopFadeScrim
import com.example.ui.theme.GoldAccent
import com.example.ui.theme.LocalAppPalette
import com.example.ui.theme.SuccessEmerald
import com.example.ui.theme.TextMuted
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary

@Composable
fun AchievementsScreen(
    uiState: IronWillUiState,
    modifier: Modifier = Modifier
) {
    val palette = LocalAppPalette.current
    val unlockedIds = uiState.unlockedAchievements
    val totalCount = DisciplineCatalog.achievements.size
    val unlockedCount = unlockedIds.size
    val bestHours = maxOf(
        uiState.elapsed.totalHours,
        uiState.settings.bestStreakMillis / (1000L * 60L * 60L)
    )

    Column(
        modifier = modifier
            .fillMaxSize()
            .statusBarsPadding()
            .padding(horizontal = 20.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 600.dp)
                .padding(top = 12.dp, bottom = 8.dp)
        ) {
            Text(
                text = "Achievements",
                style = MaterialTheme.typography.headlineMedium,
                color = TextPrimary
            )
            Text(
                text = "Unlock badges as your willpower compounds",
                style = MaterialTheme.typography.bodyMedium,
                color = TextSecondary
            )
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .widthIn(max = 600.dp)
                .weight(1f)
        ) {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(top = 8.dp, bottom = 88.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
            item {
                GlassCard(elevated = true) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(50.dp)
                                .clip(CircleShape)
                                .background(
                                    Brush.linearGradient(
                                        listOf(palette.primaryAccent, GoldAccent)
                                    )
                                ),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.EmojiEvents,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(28.dp)
                            )
                        }
                        Spacer(modifier = Modifier.width(14.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "$unlockedCount of $totalCount Unlocked",
                                style = MaterialTheme.typography.titleLarge,
                                color = TextPrimary
                            )
                            Text(
                                text = if (unlockedCount == totalCount) {
                                    "Every Iron Will badge conquered!"
                                } else {
                                    "Keep pushing — your next milestone is within reach."
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextSecondary
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                    LinearProgressIndicator(
                        progress = { (unlockedCount.toFloat() / totalCount.toFloat()).coerceIn(0f, 1f) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(8.dp)
                            .clip(RoundedCornerShape(50)),
                        color = GoldAccent,
                        trackColor = Color.White.copy(alpha = 0.12f)
                    )
                }
            }

            items(DisciplineCatalog.achievements, key = { it.id }) { achievement ->
                val isUnlocked = achievement.id in unlockedIds
                val progress = if (achievement.requiredJournalCount > 0) {
                    (uiState.journalEntries.size.toFloat() / achievement.requiredJournalCount.toFloat())
                        .coerceIn(0f, 1f)
                } else {
                    (bestHours.toFloat() / achievement.requiredHours.coerceAtLeast(1L).toFloat())
                        .coerceIn(0f, 1f)
                }

                AchievementCard(
                    achievement = achievement,
                    isUnlocked = isUnlocked,
                    progress = progress
                )
            }
        }
        ScrollTopFadeScrim(modifier = Modifier.align(Alignment.TopCenter))
    }
    }
}

@Composable
private fun AchievementCard(
    achievement: AchievementDef,
    isUnlocked: Boolean,
    progress: Float
) {
    val palette = LocalAppPalette.current
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = if (isUnlocked) palette.surfaceCardElevated else palette.surfaceCard,
        border = BorderStroke(
            width = if (isUnlocked) 1.5.dp else 1.dp,
            color = if (isUnlocked) GoldAccent.copy(alpha = 0.65f) else Color.White.copy(alpha = 0.08f)
        )
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .clip(CircleShape)
                        .background(
                            if (isUnlocked) {
                                Brush.linearGradient(listOf(palette.primaryAccent, GoldAccent))
                            } else {
                                Brush.linearGradient(
                                    listOf(
                                        Color.White.copy(alpha = 0.08f),
                                        Color.White.copy(alpha = 0.04f)
                                    )
                                )
                            }
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (isUnlocked) achievement.icon else Icons.Rounded.Lock,
                        contentDescription = null,
                        tint = if (isUnlocked) Color.White else TextMuted,
                        modifier = Modifier.size(24.dp)
                    )
                }

                Spacer(modifier = Modifier.width(14.dp))

                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = achievement.title,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = if (isUnlocked) TextPrimary else TextSecondary
                        )
                        if (isUnlocked) {
                            Icon(
                                imageVector = Icons.Rounded.CheckCircle,
                                contentDescription = "Unlocked",
                                tint = SuccessEmerald,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(2.dp))
                    Text(
                        text = achievement.description,
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary
                    )
                }

                Spacer(modifier = Modifier.width(8.dp))

                val reqText = when {
                    achievement.requiredJournalCount > 0 -> "${achievement.requiredJournalCount} notes"
                    achievement.requiredHours < 24 -> "${achievement.requiredHours}h"
                    else -> "${achievement.requiredDays}d"
                }
                Surface(
                    shape = RoundedCornerShape(50),
                    color = if (isUnlocked) {
                        SuccessEmerald.copy(alpha = 0.16f)
                    } else {
                        Color.White.copy(alpha = 0.07f)
                    }
                ) {
                    Text(
                        text = if (isUnlocked) "UNLOCKED" else reqText,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (isUnlocked) SuccessEmerald else TextMuted,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                    )
                }
            }

            if (!isUnlocked) {
                Spacer(modifier = Modifier.height(10.dp))
                LinearProgressIndicator(
                    progress = { progress },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(RoundedCornerShape(50)),
                    color = palette.primaryAccent,
                    trackColor = Color.White.copy(alpha = 0.08f)
                )
            }
        }
    }
}
