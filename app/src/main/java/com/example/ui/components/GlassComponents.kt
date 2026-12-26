package com.example.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.ui.theme.GlassBorder
import com.example.ui.theme.GlassFill
import com.example.ui.theme.GlassFillStrong
import com.example.ui.theme.LocalNeonAccent
import com.example.ui.theme.ObsidianBase
import com.example.ui.theme.ObsidianDeep
import kotlin.math.cos
import kotlin.math.sin

/**
 * Full-bleed dark futuristic aurora backdrop with subtle drifting neon orbs
 * and precision grid lines that give frosted glass surfaces rich depth.
 */
@Composable
fun AnimatedCosmicBackground(
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit
) {
    val accent = LocalNeonAccent.current
    val transition = rememberInfiniteTransition(label = "cosmic_bg")
    val drift by transition.animateFloat(
        initialValue = 0f,
        targetValue = (Math.PI * 2).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 22000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "drift"
    )

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(ObsidianDeep, ObsidianBase, Color(0xFF060B18))
                )
            )
    ) {
        // Cached static cyber grid & horizon arc so lines aren't recomputed every animation frame
        Spacer(
            modifier = Modifier
                .fillMaxSize()
                .drawWithCache {
                    val w = size.width
                    val h = size.height
                    val step = 72.dp.toPx()
                    val gridColor = Color.White.copy(alpha = 0.028f)
                    val arcColor = accent.primary.copy(alpha = 0.06f)
                    onDrawBehind {
                        var x = 0f
                        while (x < w) {
                            drawLine(gridColor, Offset(x, 0f), Offset(x, h), strokeWidth = 1f)
                            x += step
                        }
                        var y = 0f
                        while (y < h) {
                            drawLine(gridColor, Offset(0f, y), Offset(w, y), strokeWidth = 1f)
                            y += step
                        }
                        drawCircle(
                            color = arcColor,
                            radius = w * 0.9f,
                            center = Offset(w * 0.5f, -w * 0.45f),
                            style = Stroke(width = 1.5f)
                        )
                    }
                }
        )
        Canvas(modifier = Modifier.fillMaxSize()) {
            val w = size.width
            val h = size.height

            // Primary neon aurora orb
            val orb1Center = Offset(
                x = w * (0.22f + 0.14f * cos(drift)),
                y = h * (0.18f + 0.06f * sin(drift))
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(accent.primary.copy(alpha = 0.22f), Color.Transparent),
                    center = orb1Center,
                    radius = w * 0.72f
                ),
                radius = w * 0.72f,
                center = orb1Center
            )

            // Secondary neon aurora orb
            val orb2Center = Offset(
                x = w * (0.82f + 0.10f * sin(drift + 1.2f)),
                y = h * (0.48f + 0.10f * cos(drift * 0.8f))
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(accent.secondary.copy(alpha = 0.20f), Color.Transparent),
                    center = orb2Center,
                    radius = w * 0.68f
                ),
                radius = w * 0.68f,
                center = orb2Center
            )

            // Bottom ambient glow
            val orb3Center = Offset(
                x = w * 0.5f,
                y = h * 0.94f
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(accent.glow.copy(alpha = 0.14f), Color.Transparent),
                    center = orb3Center,
                    radius = w * 0.62f
                ),
                radius = w * 0.62f,
                center = orb3Center
            )
        }
        content()
    }
}

/**
 * Frosted glassmorphism container with translucent layered fill and specular border.
 */
@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(24.dp),
    highlighted: Boolean = false,
    accentBorder: Color? = null,
    onClick: (() -> Unit)? = null,
    contentPadding: Dp = 16.dp,
    content: @Composable BoxScope.() -> Unit
) {
    val accent = LocalNeonAccent.current
    val fillBrush = if (highlighted) {
        Brush.linearGradient(
            colors = listOf(
                accent.primary.copy(alpha = 0.18f),
                GlassFillStrong,
                accent.secondary.copy(alpha = 0.12f)
            )
        )
    } else {
        Brush.linearGradient(
            colors = listOf(
                Color.White.copy(alpha = 0.11f),
                GlassFill,
                Color(0xFF0A1124).copy(alpha = 0.55f)
            )
        )
    }

    val borderBrush = if (accentBorder != null || highlighted) {
        val c = accentBorder ?: accent.primary
        Brush.linearGradient(
            colors = listOf(
                c.copy(alpha = 0.72f),
                Color.White.copy(alpha = 0.16f),
                accent.secondary.copy(alpha = 0.45f)
            )
        )
    } else {
        Brush.linearGradient(
            colors = listOf(
                GlassBorder,
                Color.White.copy(alpha = 0.10f),
                Color.White.copy(alpha = 0.20f)
            )
        )
    }

    val baseMod = modifier
        .clip(shape)
        .background(fillBrush)
        .border(width = 1.dp, brush = borderBrush, shape = shape)

    val clickMod = if (onClick != null) {
        baseMod.clickable(
            interactionSource = remember { MutableInteractionSource() },
            indication = ripple(color = accent.primary),
            onClick = onClick
        )
    } else {
        baseMod
    }

    Box(
        modifier = clickMod.padding(contentPadding),
        content = content
    )
}

@Composable
fun GlassPill(
    modifier: Modifier = Modifier,
    selected: Boolean = false,
    accentColor: Color? = null,
    onClick: (() -> Unit)? = null,
    content: @Composable RowScope.() -> Unit
) {
    val accent = LocalNeonAccent.current
    val active = accentColor ?: accent.primary
    val bg = if (selected) active.copy(alpha = 0.22f) else Color.White.copy(alpha = 0.08f)
    val border = if (selected) active.copy(alpha = 0.85f) else Color.White.copy(alpha = 0.18f)

    val mod = modifier
        .let { m -> if (onClick != null) m.minimumInteractiveComponentSize() else m }
        .clip(CircleShape)
        .background(bg)
        .border(1.dp, border, CircleShape)
        .let { m ->
            if (onClick != null) {
                m.clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = ripple(color = active),
                    onClick = onClick
                )
            } else {
                m
            }
        }
        .padding(horizontal = 14.dp, vertical = 10.dp)

    Row(
        modifier = mod,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        content = content
    )
}

@Composable
fun NeonPulseDot(
    color: Color,
    active: Boolean = true,
    size: Dp = 8.dp
) {
    val transition = rememberInfiniteTransition(label = "pulse_dot")
    val alpha by transition.animateFloat(
        initialValue = if (active) 0.45f else 0.7f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(if (active) 800 else 1800),
            repeatMode = RepeatMode.Reverse
        ),
        label = "dot_alpha"
    )
    Box(
        modifier = Modifier
            .size(size)
            .clip(CircleShape)
            .background(color.copy(alpha = alpha))
    )
}

@Composable
fun SectionHeader(
    title: String,
    modifier: Modifier = Modifier
) {
    androidx.compose.material3.Text(
        text = title.uppercase(),
        style = MaterialTheme.typography.labelMedium,
        color = LocalNeonAccent.current.primary.copy(alpha = 0.9f),
        modifier = modifier.padding(horizontal = 4.dp, vertical = 4.dp)
    )
}
