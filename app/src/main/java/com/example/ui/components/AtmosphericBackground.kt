package com.example.ui.components

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.domain.ElapsedStreakTime
import com.example.ui.theme.JetBrainsMonoFontFamily
import com.example.ui.theme.LocalAppPalette
import com.example.ui.theme.OutfitFontFamily
import com.example.ui.theme.TextPrimary
import com.example.ui.theme.TextSecondary
import java.util.Locale

@Composable
fun AtmosphericBackground(
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    val palette = LocalAppPalette.current
    val infiniteTransition = rememberInfiniteTransition(label = "sky_twinkle")
    val starPulse by infiniteTransition.animateFloat(
        initialValue = 0.35f,
        targetValue = 0.95f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 3600, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "star_pulse"
    )

    Box(modifier = modifier.fillMaxSize()) {
        // Generated dark mountain & night sky artwork
        Image(
            painter = painterResource(id = R.drawable.img_mountain_night_bg),
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )

        // Theme-reactive atmospheric tint overlay
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        0.0f to palette.skyTop.copy(alpha = 0.72f),
                        0.45f to palette.skyMid.copy(alpha = 0.62f),
                        0.78f to palette.skyBottom.copy(alpha = 0.78f),
                        1.0f to palette.skyBottom.copy(alpha = 0.94f)
                    )
                )
        )

        // Subtle animated night sky stars & horizon glow
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height

            // Distant horizon aura
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        palette.primaryAccent.copy(alpha = 0.14f),
                        Color.Transparent
                    ),
                    center = Offset(w * 0.5f, h * 0.42f),
                    radius = w * 0.65f
                ),
                radius = w * 0.65f,
                center = Offset(w * 0.5f, h * 0.42f)
            )

            val starPositions = listOf(
                0.12f to 0.08f, 0.28f to 0.05f, 0.44f to 0.11f,
                0.67f to 0.07f, 0.85f to 0.13f, 0.19f to 0.19f,
                0.76f to 0.21f, 0.91f to 0.26f, 0.08f to 0.29f,
                0.55f to 0.16f
            )
            starPositions.forEachIndexed { index, (xFrac, yFrac) ->
                val alpha = if (index % 2 == 0) starPulse else (1.25f - starPulse).coerceIn(0.25f, 0.9f)
                val radius = if (index % 3 == 0) 2.6f else 1.7f
                drawCircle(
                    color = Color.White.copy(alpha = alpha * 0.65f),
                    radius = radius,
                    center = Offset(w * xFrac, h * yFrac)
                )
            }
        }

        content()
    }
}

@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    elevated: Boolean = false,
    content: @Composable ColumnScope.() -> Unit
) {
    val palette = LocalAppPalette.current
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(22.dp),
        color = if (elevated) palette.surfaceCardElevated else palette.surfaceCard,
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.10f)),
        tonalElevation = if (elevated) 6.dp else 2.dp
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            content = content
        )
    }
}

@Composable
fun StatusBarTopScrim(modifier: Modifier = Modifier) {
    val palette = LocalAppPalette.current
    val statusTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(statusTop + 26.dp)
            .background(
                Brush.verticalGradient(
                    0.0f to palette.skyTop.copy(alpha = 0.92f),
                    0.55f to palette.skyTop.copy(alpha = 0.65f),
                    1.0f to Color.Transparent
                )
            )
    )
}

@Composable
fun ScrollTopFadeScrim(modifier: Modifier = Modifier) {
    val palette = LocalAppPalette.current
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(18.dp)
            .background(
                Brush.verticalGradient(
                    0.0f to palette.skyTop.copy(alpha = 0.85f),
                    1.0f to Color.Transparent
                )
            )
    )
}

@Composable
fun StreakCircularTimer(
    elapsed: ElapsedStreakTime,
    goalDays: Int,
    goalProgressFraction: Float,
    modifier: Modifier = Modifier,
    diameter: Dp = 258.dp
) {
    val palette = LocalAppPalette.current
    val infiniteTransition = rememberInfiniteTransition(label = "ring_glow")
    val glowAlpha by infiniteTransition.animateFloat(
        initialValue = 0.18f,
        targetValue = 0.36f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2400, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "glow_alpha"
    )

    // Daily 24h cycle progress for inner subtle ring
    val dailySeconds = (elapsed.hours * 3600L + elapsed.minutes * 60L + elapsed.seconds).toFloat()
    val dailyFraction = (dailySeconds / 86400f).coerceIn(0.01f, 1f)
    val outerProgress = goalProgressFraction.coerceIn(0.02f, 1f)

    Box(
        modifier = modifier.size(diameter),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val strokePx = 13.dp.toPx()
            val inset = strokePx / 2f + 10.dp.toPx()
            val arcSize = Size(size.width - inset * 2, size.height - inset * 2)
            val topLeft = Offset(inset, inset)

            // Ambient radial glow behind the dial
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        palette.primaryAccent.copy(alpha = glowAlpha),
                        palette.skyMid.copy(alpha = 0.35f),
                        Color.Transparent
                    )
                ),
                radius = size.minDimension * 0.50f
            )

            // Dark translucent inner disc
            drawCircle(
                color = palette.skyBottom.copy(alpha = 0.62f),
                radius = (size.minDimension / 2f) - inset - 4.dp.toPx()
            )

            // Outer track
            drawArc(
                color = palette.ringTrack,
                startAngle = 0f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = strokePx, cap = StrokeCap.Round)
            )

            // Outer goal progress sweep
            drawArc(
                brush = Brush.sweepGradient(
                    colors = listOf(
                        palette.primaryAccent,
                        palette.secondaryAccent,
                        palette.primaryAccent
                    )
                ),
                startAngle = -90f,
                sweepAngle = 360f * outerProgress,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = strokePx, cap = StrokeCap.Round)
            )

            // Inner subtle 24-hour cycle ring
            val innerInset = inset + 16.dp.toPx()
            val innerArcSize = Size(size.width - innerInset * 2, size.height - innerInset * 2)
            drawArc(
                color = Color.White.copy(alpha = 0.08f),
                startAngle = 0f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = Offset(innerInset, innerInset),
                size = innerArcSize,
                style = Stroke(width = 3.dp.toPx())
            )
            drawArc(
                color = Color.White.copy(alpha = 0.45f),
                startAngle = -90f,
                sweepAngle = 360f * dailyFraction,
                useCenter = false,
                topLeft = Offset(innerInset, innerInset),
                size = innerArcSize,
                style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round)
            )
        }

        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(horizontal = 24.dp)
        ) {
            Text(
                text = "It has been",
                style = MaterialTheme.typography.bodyMedium,
                color = TextSecondary,
                letterSpacing = 0.6.sp
            )
            Spacer(modifier = Modifier.height(2.dp))
            val dayWord = if (elapsed.days == 1L) "day" else "days"
            Text(
                text = "${elapsed.days} $dayWord",
                fontFamily = OutfitFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 42.sp,
                lineHeight = 46.sp,
                color = TextPrimary,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                text = String.format(
                    Locale.getDefault(),
                    "%02d | %02d | %02d",
                    elapsed.hours,
                    elapsed.minutes,
                    elapsed.seconds
                ),
                fontFamily = JetBrainsMonoFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 19.sp,
                color = palette.secondaryAccent,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = "Hours   |   Minutes   |   Seconds",
                style = MaterialTheme.typography.labelSmall,
                color = TextSecondary.copy(alpha = 0.8f),
                fontSize = 10.sp
            )
            Spacer(modifier = Modifier.height(10.dp))
            Surface(
                shape = RoundedCornerShape(50),
                color = Color.White.copy(alpha = 0.08f)
            ) {
                val pct = (goalProgressFraction * 100f).toInt().coerceIn(0, 100)
                Text(
                    text = "Goal ${goalDays}d • $pct%",
                    style = MaterialTheme.typography.labelSmall,
                    color = TextPrimary.copy(alpha = 0.9f),
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                )
            }
        }
    }
}
