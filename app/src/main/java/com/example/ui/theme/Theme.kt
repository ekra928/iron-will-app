package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.example.domain.AppThemePalette
import com.example.domain.DisciplineCatalog

val LocalAppPalette = staticCompositionLocalOf { DisciplineCatalog.themes.first() }

private val IronWillShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(32.dp)
)

@Composable
fun IronWillTheme(
    palette: AppThemePalette = DisciplineCatalog.themes.first(),
    content: @Composable () -> Unit
) {
    val colorScheme = darkColorScheme(
        primary = palette.primaryAccent,
        onPrimary = Color.White,
        primaryContainer = palette.surfaceCardElevated,
        onPrimaryContainer = TextPrimary,
        secondary = palette.secondaryAccent,
        onSecondary = Color(0xFF140D05),
        secondaryContainer = palette.surfaceCard,
        onSecondaryContainer = TextPrimary,
        tertiary = GoldAccent,
        background = palette.skyBottom,
        onBackground = TextPrimary,
        surface = palette.surfaceCard,
        onSurface = TextPrimary,
        surfaceVariant = palette.surfaceCardElevated,
        onSurfaceVariant = TextSecondary,
        outline = CardDarkOutline,
        error = DangerCrimson,
        onError = Color.White
    )

    CompositionLocalProvider(LocalAppPalette provides palette) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = IronWillTypography,
            shapes = IronWillShapes,
            content = content
        )
    }
}
