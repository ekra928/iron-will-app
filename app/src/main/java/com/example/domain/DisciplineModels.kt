package com.example.domain

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Diamond
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.Landscape
import androidx.compose.material.icons.rounded.LocalFireDepartment
import androidx.compose.material.icons.rounded.MilitaryTech
import androidx.compose.material.icons.rounded.Psychology
import androidx.compose.material.icons.rounded.SelfImprovement
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material.icons.rounded.WorkspacePremium
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.math.max

data class ElapsedStreakTime(
    val totalMillis: Long,
    val days: Long,
    val hours: Long,
    val minutes: Long,
    val seconds: Long
) {
    val totalHours: Long get() = totalMillis / (1000L * 60L * 60L)

    companion object {
        fun fromTimestamps(startMillis: Long, nowMillis: Long = System.currentTimeMillis()): ElapsedStreakTime {
            val diff = if (startMillis <= 0L) 0L else max(0L, nowMillis - startMillis)
            val totalSeconds = diff / 1000L
            val days = totalSeconds / 86400L
            val hours = (totalSeconds % 86400L) / 3600L
            val minutes = (totalSeconds % 3600L) / 60L
            val seconds = totalSeconds % 60L
            return ElapsedStreakTime(
                totalMillis = diff,
                days = days,
                hours = hours,
                minutes = minutes,
                seconds = seconds
            )
        }
    }
}

data class DisciplineLevel(
    val id: String,
    val name: String,
    val requiredDays: Int,
    val motto: String,
    val badgeColorHex: Long
)

data class AchievementDef(
    val id: String,
    val title: String,
    val description: String,
    val requiredHours: Long,
    val requiredJournalCount: Int = 0,
    val icon: ImageVector
) {
    val requiredDays: Int get() = (requiredHours / 24L).toInt()
}

data class BadgeIconOption(
    val id: String,
    val label: String,
    val icon: ImageVector
)

data class AppThemePalette(
    val id: String,
    val name: String,
    val subtitle: String,
    val skyTop: Color,
    val skyMid: Color,
    val skyBottom: Color,
    val surfaceCard: Color,
    val surfaceCardElevated: Color,
    val navBarBg: Color,
    val primaryAccent: Color,
    val secondaryAccent: Color,
    val ringTrack: Color
)

object DisciplineCatalog {

    val levels: List<DisciplineLevel> = listOf(
        DisciplineLevel("initiate", "Initiate", 0, "Every summit begins with a single decision.", 0xFF94A3B8),
        DisciplineLevel("beginner", "Beginner", 1, "First 24 hours conquered. Momentum awakens.", 0xFF38BDF8),
        DisciplineLevel("focused", "Focused Mind", 3, "Three days clear. Static fades, clarity rises.", 0xFF34D399),
        DisciplineLevel("strong_mind", "Strong Mind", 7, "One full week of mastery over impulse.", 0xFFA78BFA),
        DisciplineLevel("iron_will", "Iron Will", 14, "Forged in pressure. Unmoved by temptation.", 0xFFFF7A3D),
        DisciplineLevel("stoic_warrior", "Stoic Warrior", 30, "Thirty days of calm, unshakeable command.", 0xFFF59E0B),
        DisciplineLevel("titan_resolve", "Titan Resolve", 90, "Ninety days. Neural pathways rewritten.", 0xFFEC4899),
        DisciplineLevel("unbreakable", "Unbreakable", 180, "Half a year standing tall above the storm.", 0xFFFACC15),
        DisciplineLevel("immortal", "Immortal", 365, "One full orbit of absolute self-mastery.", 0xFFE2E8F0)
    )

    val achievements: List<AchievementDef> = listOf(
        AchievementDef(
            id = "first_hour",
            title = "First Spark",
            description = "Hold the line for your very first hour.",
            requiredHours = 1,
            icon = Icons.Rounded.Bolt
        ),
        AchievementDef(
            id = "day_1",
            title = "First Day",
            description = "Complete 24 hours of uninterrupted self-control.",
            requiredHours = 24,
            icon = Icons.Rounded.LocalFireDepartment
        ),
        AchievementDef(
            id = "day_3",
            title = "Momentum Rising",
            description = "Surpass the critical 3-day threshold.",
            requiredHours = 72,
            icon = Icons.Rounded.Explore
        ),
        AchievementDef(
            id = "day_7",
            title = "7-Day Warrior",
            description = "Conquer your first full week without relapse.",
            requiredHours = 168,
            icon = Icons.Rounded.Shield
        ),
        AchievementDef(
            id = "day_14",
            title = "Fortress Mind",
            description = "Two full weeks of disciplined focus.",
            requiredHours = 336,
            icon = Icons.Rounded.Psychology
        ),
        AchievementDef(
            id = "day_21",
            title = "21-Day Discipline",
            description = "Forge new habits across three consecutive weeks.",
            requiredHours = 504,
            icon = Icons.Rounded.Verified
        ),
        AchievementDef(
            id = "day_30",
            title = "30-Day Champion",
            description = "One full month of relentless consistency.",
            requiredHours = 720,
            icon = Icons.Rounded.EmojiEvents
        ),
        AchievementDef(
            id = "day_90",
            title = "90-Day Iron Will",
            description = "Complete the legendary 90-day reboot milestone.",
            requiredHours = 2160,
            icon = Icons.Rounded.MilitaryTech
        ),
        AchievementDef(
            id = "day_180",
            title = "Half-Year Titan",
            description = "180 days of unyielding inner strength.",
            requiredHours = 4320,
            icon = Icons.Rounded.Landscape
        ),
        AchievementDef(
            id = "day_365",
            title = "365-Day Legend",
            description = "One entire year of total self-command.",
            requiredHours = 8760,
            icon = Icons.Rounded.WorkspacePremium
        ),
        AchievementDef(
            id = "chronicler",
            title = "Mindful Chronicler",
            description = "Write 5 entries in your Story progress journal.",
            requiredHours = 0,
            requiredJournalCount = 5,
            icon = Icons.Rounded.AutoAwesome
        )
    )

    val badgeIcons: List<BadgeIconOption> = listOf(
        BadgeIconOption("flame", "Ember", Icons.Rounded.LocalFireDepartment),
        BadgeIconOption("shield", "Shield", Icons.Rounded.Shield),
        BadgeIconOption("mountain", "Summit", Icons.Rounded.Landscape),
        BadgeIconOption("crown", "Crown", Icons.Rounded.WorkspacePremium),
        BadgeIconOption("bolt", "Spark", Icons.Rounded.Bolt),
        BadgeIconOption("diamond", "Diamond", Icons.Rounded.Diamond),
        BadgeIconOption("zen", "Focus", Icons.Rounded.SelfImprovement),
        BadgeIconOption("trophy", "Victor", Icons.Rounded.EmojiEvents)
    )

    val themes: List<AppThemePalette> = listOf(
        AppThemePalette(
            id = "burgundy_night",
            name = "Burgundy Night",
            subtitle = "Deep burgundy sky & twilight violet",
            skyTop = Color(0xFF310B22),
            skyMid = Color(0xFF1A0D33),
            skyBottom = Color(0xFF0A0F24),
            surfaceCard = Color(0xCC17122B),
            surfaceCardElevated = Color(0xE622193E),
            navBarBg = Color(0xFF0A0F24),
            primaryAccent = Color(0xFFFF6B2B),
            secondaryAccent = Color(0xFFF5B841),
            ringTrack = Color(0x33FFFFFF)
        ),
        AppThemePalette(
            id = "obsidian_ember",
            name = "Obsidian Ember",
            subtitle = "Volcanic crimson & molten orange",
            skyTop = Color(0xFF2B0912),
            skyMid = Color(0xFF160B18),
            skyBottom = Color(0xFF080910),
            surfaceCard = Color(0xCC191118),
            surfaceCardElevated = Color(0xE6261722),
            navBarBg = Color(0xFF090A12),
            primaryAccent = Color(0xFFFF5722),
            secondaryAccent = Color(0xFFFFB74D),
            ringTrack = Color(0x33FFFFFF)
        ),
        AppThemePalette(
            id = "royal_amethyst",
            name = "Royal Amethyst",
            subtitle = "Velvet purple & golden dawn",
            skyTop = Color(0xFF240D42),
            skyMid = Color(0xFF14092B),
            skyBottom = Color(0xFF080B1C),
            surfaceCard = Color(0xCC16102E),
            surfaceCardElevated = Color(0xE6221944),
            navBarBg = Color(0xFF090C1E),
            primaryAccent = Color(0xFFFF8A3D),
            secondaryAccent = Color(0xFFFFD54F),
            ringTrack = Color(0x33FFFFFF)
        ),
        AppThemePalette(
            id = "midnight_abyss",
            name = "Midnight Abyss",
            subtitle = "Deep storm navy & horizon amber",
            skyTop = Color(0xFF0D1B38),
            skyMid = Color(0xFF0B1329),
            skyBottom = Color(0xFF050814),
            surfaceCard = Color(0xCC0D1730),
            surfaceCardElevated = Color(0xE6152242),
            navBarBg = Color(0xFF060A18),
            primaryAccent = Color(0xFFFF7043),
            secondaryAccent = Color(0xFF38BDF8),
            ringTrack = Color(0x33FFFFFF)
        )
    )

    val dailyQuotes: List<String> = listOf(
        "Discipline is choosing between what you want now and what you want most.",
        "He who conquers himself is the mightiest warrior.",
        "The pain of discipline weighs ounces; the pain of regret weighs tons.",
        "Stand firm when the storm rises. Clarity waits on the other side.",
        "Your future self is watching every decision you make today.",
        "Strength does not come from winning. Your struggles develop your strengths.",
        "Master your impulses and you master your destiny.",
        "Small daily victories forge an unbreakable spirit.",
        "Do not trade your long-term peace for a fleeting distraction.",
        "Every urge defeated makes your willpower sharper than iron.",
        "Stay patient, stay humble, stay relentless.",
        "The mountain does not bow; climb until your lungs remember why you started."
    )

    val defaultGoalPresets: List<Triple<Int, String, String>> = listOf(
        Triple(7, "7-Day Reset", "Break the immediate cycle and reclaim clear mornings."),
        Triple(21, "21-Day Habit Shift", "Rewire your daily routine with consistent focus."),
        Triple(30, "30-Day Mastery", "One full month of unwavering self-command."),
        Triple(90, "90-Day Iron Reboot", "Deep mental clarity, energy, and resilience."),
        Triple(180, "180-Day Unbreakable", "Half a year of living above impulse."),
        Triple(365, "365-Day Legend", "A complete year of personal transformation.")
    )

    fun currentLevelForDays(days: Long): DisciplineLevel {
        return levels.lastOrNull { days >= it.requiredDays } ?: levels.first()
    }

    fun nextLevelForDays(days: Long): DisciplineLevel? {
        return levels.firstOrNull { days < it.requiredDays }
    }

    fun themeById(id: String): AppThemePalette {
        return themes.firstOrNull { it.id == id } ?: themes.first()
    }

    fun badgeIconById(id: String): BadgeIconOption {
        return badgeIcons.firstOrNull { it.id == id } ?: badgeIcons.first()
    }

    fun dailyQuoteForToday(): String {
        val dayOfYear = LocalDate.now().dayOfYear
        return dailyQuotes[dayOfYear % dailyQuotes.size]
    }

    fun formatDurationReadable(durationMillis: Long): String {
        val safeMillis = durationMillis.coerceAtLeast(0L)
        val totalSeconds = safeMillis / 1000L
        val days = totalSeconds / 86400L
        val hours = (totalSeconds % 86400L) / 3600L
        val minutes = (totalSeconds % 3600L) / 60L
        val seconds = totalSeconds % 60L
        return when {
            days > 0 -> "${days}d ${hours}h ${minutes}m"
            hours > 0 -> "${hours}h ${minutes}m"
            else -> "${minutes}m ${seconds}s"
        }
    }

    fun formatDateTime(millis: Long): String {
        if (millis <= 0L) return "Not set"
        val formatter = DateTimeFormatter.ofPattern("MMM d, yyyy • h:mm a")
            .withZone(ZoneId.systemDefault())
        return formatter.format(Instant.ofEpochMilli(millis))
    }

    fun formatDateShort(millis: Long): String {
        if (millis <= 0L) return "Not set"
        val formatter = DateTimeFormatter.ofPattern("MMM d, yyyy")
            .withZone(ZoneId.systemDefault())
        return formatter.format(Instant.ofEpochMilli(millis))
    }
}
