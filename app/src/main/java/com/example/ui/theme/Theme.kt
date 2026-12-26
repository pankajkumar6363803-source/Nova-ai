package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.unit.dp
import com.example.data.model.NeonAccent

val LocalNeonAccent = staticCompositionLocalOf { NeonAccent.CYAN }

private val NovaShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(32.dp)
)

@Composable
fun NovaTheme(
    accent: NeonAccent = NeonAccent.CYAN,
    content: @Composable () -> Unit
) {
    val colorScheme = darkColorScheme(
        primary = accent.primary,
        onPrimary = ObsidianDeep,
        primaryContainer = accent.primary.copy(alpha = 0.16f),
        onPrimaryContainer = TextPrimary,
        secondary = accent.secondary,
        onSecondary = ObsidianDeep,
        secondaryContainer = accent.secondary.copy(alpha = 0.18f),
        onSecondaryContainer = TextPrimary,
        tertiary = NeonEmerald,
        onTertiary = ObsidianDeep,
        background = ObsidianDeep,
        onBackground = TextPrimary,
        surface = ObsidianBase,
        onSurface = TextPrimary,
        surfaceVariant = ObsidianSurface,
        onSurfaceVariant = TextSecondary,
        outline = GlassBorder,
        outlineVariant = GlassBorderSubtle,
        error = ErrorNeon,
        onError = ObsidianDeep
    )

    CompositionLocalProvider(LocalNeonAccent provides accent) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = Typography,
            shapes = NovaShapes,
            content = content
        )
    }
}
