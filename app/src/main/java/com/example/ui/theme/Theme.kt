package com.example.ui.theme

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

val ViboShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(28.dp),
    extraLarge = RoundedCornerShape(36.dp),
)

@Composable
fun ViboTheme(
    accentPrimary: Color = MoltenAmber,
    accentSecondary: Color = OrchidGlow,
    ambientBackground: Color = ObsidianBase,
    content: @Composable () -> Unit,
) {
    val animatedPrimary by animateColorAsState(
        targetValue = accentPrimary,
        animationSpec = tween(durationMillis = 700),
        label = "primary_accent",
    )
    val animatedSecondary by animateColorAsState(
        targetValue = accentSecondary,
        animationSpec = tween(durationMillis = 700),
        label = "secondary_accent",
    )
    val animatedBg by animateColorAsState(
        targetValue = ambientBackground,
        animationSpec = tween(durationMillis = 800),
        label = "ambient_bg",
    )

    val colorScheme = darkColorScheme(
        primary = animatedPrimary,
        onPrimary = ObsidianBase,
        primaryContainer = animatedPrimary.copy(alpha = 0.22f),
        onPrimaryContainer = WarmIvory,
        secondary = animatedSecondary,
        onSecondary = ObsidianBase,
        secondaryContainer = animatedSecondary.copy(alpha = 0.18f),
        onSecondaryContainer = WarmIvory,
        tertiary = RoseMist,
        onTertiary = ObsidianBase,
        background = animatedBg,
        onBackground = WarmIvory,
        surface = SanctuarySurface,
        onSurface = WarmIvory,
        surfaceVariant = SanctuarySurfaceHigh,
        onSurfaceVariant = MutedLilac,
        surfaceContainerLowest = ObsidianBase,
        surfaceContainerLow = SanctuarySurface,
        surfaceContainer = SanctuarySurfaceHigh,
        surfaceContainerHigh = SanctuarySurfaceHighest,
        surfaceContainerHighest = SanctuaryOutline,
        outline = SanctuaryOutline,
        outlineVariant = SanctuaryOutlineSubtle,
        error = ErrorCoral,
        onError = ObsidianBase,
        errorContainer = ErrorContainerDark,
        onErrorContainer = WarmIvory,
    )

    MaterialTheme(
        colorScheme = colorScheme,
        typography = ViboTypography,
        shapes = ViboShapes,
        content = content,
    )
}
