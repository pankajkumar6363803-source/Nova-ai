package com.example.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import com.example.R
import com.example.data.model.AvatarState
import com.example.data.model.HologramStyle
import com.example.ui.theme.LocalNeonAccent
import com.example.ui.theme.NeonAmber
import com.example.ui.theme.NeonEmerald
import com.example.ui.theme.NeonRose
import kotlin.math.PI
import kotlin.math.acos
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

private data class Vec3(val x: Float, val y: Float, val z: Float)

private fun rotateVec(v: Vec3, yaw: Float, pitch: Float, roll: Float = 0f): Vec3 {
    // Rotate around Y (yaw)
    val cosY = cos(yaw)
    val sinY = sin(yaw)
    val x1 = v.x * cosY + v.z * sinY
    val z1 = -v.x * sinY + v.z * cosY
    val y1 = v.y

    // Rotate around X (pitch)
    val cosX = cos(pitch)
    val sinX = sin(pitch)
    val y2 = y1 * cosX - z1 * sinX
    val z2 = y1 * sinX + z1 * cosX
    val x2 = x1

    // Rotate around Z (roll)
    val cosZ = cos(roll)
    val sinZ = sin(roll)
    return Vec3(
        x = x2 * cosZ - y2 * sinZ,
        y = x2 * sinZ + y2 * cosZ,
        z = z2
    )
}

private fun project(v: Vec3, center: Offset, radius: Float): Pair<Offset, Float> {
    val perspective = 2.8f / (2.8f - v.z)
    val px = center.x + v.x * radius * perspective
    val py = center.y + v.y * radius * perspective
    val depth = ((v.z + 1f) * 0.5f).coerceIn(0f, 1f)
    return Offset(px, py) to depth
}

/**
 * Real-time 3D perspective-projected holographic AI avatar rendered in Compose Canvas.
 * Dynamically reacts to AvatarState (Idle/Listening/Thinking/Speaking/Executing/Coding)
 * and live audio amplitude from SpeechRecognizer / TextToSpeech.
 */
@Composable
fun HologramAvatar(
    state: AvatarState,
    style: HologramStyle,
    audioAmplitude: Float,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val accent = LocalNeonAccent.current
    val avatarCd = stringResource(R.string.cd_hologram_avatar)

    val activePrimary = when (state) {
        AvatarState.IDLE -> accent.primary
        AvatarState.LISTENING -> NeonEmerald
        AvatarState.THINKING -> accent.secondary
        AvatarState.SPEAKING -> accent.primary
        AvatarState.EXECUTING -> NeonAmber
        AvatarState.CODING -> NeonRose
    }
    val activeSecondary = when (state) {
        AvatarState.LISTENING -> accent.primary
        AvatarState.THINKING -> NeonAmber
        AvatarState.CODING -> accent.primary
        else -> accent.secondary
    }

    val smoothAmp by animateFloatAsState(
        targetValue = audioAmplitude.coerceIn(0f, 1f),
        animationSpec = spring(dampingRatio = 0.6f, stiffness = 400f),
        label = "amp"
    )

    val infinite = rememberInfiniteTransition(label = "holo")
    val spin by infinite.animateFloat(
        initialValue = 0f,
        targetValue = (2f * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 11000, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "spin"
    )
    val fastSpin by infinite.animateFloat(
        initialValue = 0f,
        targetValue = (2f * PI).toFloat(),
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 4800, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "fast_spin"
    )
    val breathe by infinite.animateFloat(
        initialValue = 0.94f,
        targetValue = 1.06f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2200),
            repeatMode = RepeatMode.Reverse
        ),
        label = "breathe"
    )
    val scan by infinite.animateFloat(
        initialValue = -1f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 2800, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "scan"
    )

    val fibonacciPoints = remember {
        val count = 68
        val golden = PI * (3.0 - sqrt(5.0))
        List(count) { i ->
            val y = 1f - (i.toFloat() / (count - 1).toFloat()) * 2f
            val r = sqrt((1f - y * y).coerceAtLeast(0f))
            val theta = golden * i
            Vec3(
                x = (cos(theta) * r).toFloat(),
                y = y,
                z = (sin(theta) * r).toFloat()
            )
        }
    }

    val pointIsPrimary = remember(fibonacciPoints) {
        BooleanArray(fibonacciPoints.size) { i ->
            acos(fibonacciPoints[i].y.coerceIn(-1f, 1f)) % 1.0 < 0.5
        }
    }

    val scratchPath = remember { Path() }

    val octaVertices = remember {
        listOf(
            Vec3(0f, -1f, 0f),
            Vec3(1f, 0f, 0f),
            Vec3(0f, 0f, 1f),
            Vec3(-1f, 0f, 0f),
            Vec3(0f, 0f, -1f),
            Vec3(0f, 1f, 0f)
        )
    }

    val octaEdges = remember {
        listOf(
            0 to 1, 0 to 2, 0 to 3, 0 to 4,
            5 to 1, 5 to 2, 5 to 3, 5 to 4,
            1 to 2, 2 to 3, 3 to 4, 4 to 1
        )
    }

    val speedAngle = when (state) {
        AvatarState.IDLE -> spin
        AvatarState.LISTENING -> fastSpin * 0.7f
        AvatarState.THINKING -> fastSpin * 1.4f
        AvatarState.SPEAKING -> fastSpin * 0.9f
        AvatarState.EXECUTING -> fastSpin * 1.6f
        AvatarState.CODING -> fastSpin * 1.1f
    }

    val reactiveScale = breathe + smoothAmp * 0.16f

    Box(
        modifier = modifier
            .aspectRatio(1f)
            .semantics { contentDescription = avatarCd }
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = ripple(bounded = false, color = activePrimary),
                role = Role.Button,
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val center = Offset(size.width / 2f, size.height / 2f)
            val maxR = size.minDimension * 0.44f
            val coreR = maxR * 0.62f * reactiveScale

            // 1. Volumetric atmospheric aura
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        activePrimary.copy(alpha = 0.30f + smoothAmp * 0.25f),
                        activeSecondary.copy(alpha = 0.12f),
                        Color.Transparent
                    ),
                    center = center,
                    radius = maxR * 1.25f
                ),
                radius = maxR * 1.25f,
                center = center
            )

            // 2. Audio-reactive equalizer halo bars around perimeter
            val bars = 48
            val innerHalo = maxR * 0.86f
            for (i in 0 until bars) {
                val angle = (i.toFloat() / bars) * (2f * PI.toFloat()) + speedAngle * 0.15f
                val wave = when (state) {
                    AvatarState.LISTENING, AvatarState.SPEAKING ->
                        (0.28f + smoothAmp * 0.95f) * (0.55f + 0.45f * sin(angle * 6f + fastSpin * 2f))
                    AvatarState.THINKING, AvatarState.CODING ->
                        0.22f + 0.28f * sin(angle * 5f - fastSpin * 2f).let { if (it > 0) it else 0f }
                    else -> 0.08f + 0.08f * sin(angle * 4f + spin)
                }
                val barLen = maxR * 0.20f * wave
                val start = Offset(
                    center.x + cos(angle) * innerHalo,
                    center.y + sin(angle) * innerHalo
                )
                val end = Offset(
                    center.x + cos(angle) * (innerHalo + barLen),
                    center.y + sin(angle) * (innerHalo + barLen)
                )
                drawLine(
                    color = if (i % 2 == 0) activePrimary.copy(alpha = 0.5f + wave * 0.45f)
                    else activeSecondary.copy(alpha = 0.4f + wave * 0.4f),
                    start = start,
                    end = end,
                    strokeWidth = 3f,
                    cap = StrokeCap.Round
                )
            }

            // 3. Outer holographic precision ring
            drawCircle(
                color = activePrimary.copy(alpha = 0.25f),
                radius = maxR * 0.83f,
                center = center,
                style = Stroke(width = 1.5f)
            )

            // 4. Tilted 3D gyroscopic orbital rings
            drawOrbitalRing(
                path = scratchPath,
                center = center,
                radius = maxR * 0.78f * reactiveScale,
                yaw = speedAngle * 0.7f,
                pitch = 1.15f,
                roll = 0.35f,
                color = activePrimary.copy(alpha = 0.78f),
                stroke = 2.6f
            )
            drawOrbitalRing(
                path = scratchPath,
                center = center,
                radius = maxR * 0.72f * reactiveScale,
                yaw = -speedAngle * 0.9f,
                pitch = -0.95f,
                roll = 1.1f,
                color = activeSecondary.copy(alpha = 0.65f),
                stroke = 2.0f
            )
            if (state != AvatarState.IDLE) {
                drawOrbitalRing(
                    path = scratchPath,
                    center = center,
                    radius = maxR * 0.86f,
                    yaw = speedAngle * 1.25f,
                    pitch = 0.5f,
                    roll = -0.8f,
                    color = activePrimary.copy(alpha = 0.45f),
                    stroke = 1.6f
                )
            }

            // 5. Inner style-specific 3D geometry
            when (style) {
                HologramStyle.ORBITAL_CORE -> {
                    drawSpherePoints(
                        path = scratchPath,
                        points = fibonacciPoints,
                        pointIsPrimary = pointIsPrimary,
                        center = center,
                        radius = coreR,
                        yaw = speedAngle,
                        pitch = 0.35f + sin(spin) * 0.15f,
                        primary = activePrimary,
                        secondary = activeSecondary,
                        amp = smoothAmp
                    )
                }

                HologramStyle.NEURAL_LATTICE -> {
                    val projected = fibonacciPoints.map { p ->
                        project(rotateVec(p, speedAngle, 0.42f, sin(spin) * 0.1f), center, coreR * 1.05f)
                    }
                    // Synaptic connections
                    for (i in projected.indices) {
                        val (a, dA) = projected[i]
                        if (dA < 0.3f) continue
                        val j = (i + 5) % projected.size
                        val (b, dB) = projected[j]
                        if (dB > 0.3f) {
                            drawLine(
                                color = activePrimary.copy(alpha = ((dA + dB) * 0.25f).coerceIn(0.08f, 0.55f)),
                                start = a,
                                end = b,
                                strokeWidth = 1.4f
                            )
                        }
                    }
                    projected.forEach { (pt, depth) ->
                        drawCircle(
                            color = (if (depth > 0.55f) activePrimary else activeSecondary)
                                .copy(alpha = 0.2f + depth * 0.78f),
                            radius = (2.2f + depth * 4.5f) * (1f + smoothAmp * 0.3f),
                            center = pt
                        )
                    }
                }

                HologramStyle.CYBER_PRISM -> {
                    val transformed = octaVertices.map { v ->
                        project(
                            rotateVec(v, speedAngle * 1.2f, 0.55f + sin(spin) * 0.25f, speedAngle * 0.4f),
                            center,
                            coreR * 1.1f
                        )
                    }
                    // Inner smaller prism
                    val inner = octaVertices.map { v ->
                        project(
                            rotateVec(v, -speedAngle * 1.4f, -0.45f, speedAngle * 0.5f),
                            center,
                            coreR * 0.58f
                        )
                    }
                    octaEdges.forEach { (i, j) ->
                        val (p1, d1) = transformed[i]
                        val (p2, d2) = transformed[j]
                        drawLine(
                            color = activePrimary.copy(alpha = (0.3f + (d1 + d2) * 0.35f).coerceIn(0.25f, 0.95f)),
                            start = p1,
                            end = p2,
                            strokeWidth = 3.2f,
                            cap = StrokeCap.Round
                        )
                        val (ip1, _) = inner[i]
                        val (ip2, _) = inner[j]
                        drawLine(
                            color = activeSecondary.copy(alpha = 0.75f),
                            start = ip1,
                            end = ip2,
                            strokeWidth = 2.0f,
                            cap = StrokeCap.Round
                        )
                    }
                    transformed.forEach { (pt, depth) ->
                        drawCircle(
                            color = Color.White.copy(alpha = 0.4f + depth * 0.6f),
                            radius = 3.5f + depth * 3.5f,
                            center = pt
                        )
                    }
                }
            }

            // 6. Luminous crystalline inner energy core
            val innerCoreR = coreR * (0.38f + smoothAmp * 0.14f)
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(
                        Color.White.copy(alpha = 0.92f),
                        activePrimary.copy(alpha = 0.78f),
                        activeSecondary.copy(alpha = 0.25f),
                        Color.Transparent
                    ),
                    center = center,
                    radius = innerCoreR * 1.6f
                ),
                radius = innerCoreR * 1.6f,
                center = center
            )

            // 7. Holographic horizontal scanline sweep
            val scanY = center.y + scan * coreR * 1.1f
            val scanHalfWidth = sqrt(
                ((coreR * 1.12f) * (coreR * 1.12f) - (scanY - center.y) * (scanY - center.y))
                    .coerceAtLeast(0f)
            )
            if (scanHalfWidth > 4f) {
                drawLine(
                    brush = Brush.horizontalGradient(
                        colors = listOf(Color.Transparent, Color.White.copy(alpha = 0.55f), Color.Transparent),
                        startX = center.x - scanHalfWidth,
                        endX = center.x + scanHalfWidth
                    ),
                    start = Offset(center.x - scanHalfWidth, scanY),
                    end = Offset(center.x + scanHalfWidth, scanY),
                    strokeWidth = 2f
                )
            }

            // 8. Orbiting energy satellites
            for (s in 0 until 3) {
                val theta = fastSpin * (if (s % 2 == 0) 1f else -1.2f) + s * 2.1f
                val orbV = rotateVec(
                    Vec3(cos(theta) * 1.05f, sin(theta) * 0.25f, sin(theta) * 1.05f),
                    yaw = s * 0.6f,
                    pitch = 0.7f - s * 0.3f
                )
                val (pt, depth) = project(orbV, center, maxR * 0.74f)
                drawCircle(
                    color = (if (s == 1) activeSecondary else Color.White)
                        .copy(alpha = 0.35f + depth * 0.65f),
                    radius = 3.5f + depth * 4f,
                    center = pt
                )
            }
        }
    }
}

private fun DrawScope.drawOrbitalRing(
    path: Path,
    center: Offset,
    radius: Float,
    yaw: Float,
    pitch: Float,
    roll: Float,
    color: Color,
    stroke: Float
) {
    val segments = 56
    path.reset()
    for (i in 0..segments) {
        val a = (i.toFloat() / segments) * (2f * PI.toFloat())
        val v = rotateVec(Vec3(cos(a), 0f, sin(a)), yaw, pitch, roll)
        val (pt, _) = project(v, center, radius)
        if (i == 0) path.moveTo(pt.x, pt.y) else path.lineTo(pt.x, pt.y)
    }
    drawPath(path = path, color = color, style = Stroke(width = stroke, cap = StrokeCap.Round))
}

private fun DrawScope.drawSpherePoints(
    path: Path,
    points: List<Vec3>,
    pointIsPrimary: BooleanArray,
    center: Offset,
    radius: Float,
    yaw: Float,
    pitch: Float,
    primary: Color,
    secondary: Color,
    amp: Float
) {
    // Subtle wireframe latitude rings
    for (lat in listOf(-0.5f, 0f, 0.5f)) {
        val ringR = sqrt((1f - lat * lat).coerceAtLeast(0f))
        path.reset()
        for (i in 0..32) {
            val a = (i / 32f) * (2f * PI.toFloat())
            val v = rotateVec(Vec3(cos(a) * ringR, lat, sin(a) * ringR), yaw, pitch)
            val (pt, _) = project(v, center, radius)
            if (i == 0) path.moveTo(pt.x, pt.y) else path.lineTo(pt.x, pt.y)
        }
        drawPath(
            path = path,
            color = primary.copy(alpha = 0.16f + amp * 0.14f),
            style = Stroke(width = 1.1f)
        )
    }

    // Glowing holographic particle shell
    points.forEachIndexed { idx, p ->
        val rot = rotateVec(p, yaw, pitch)
        val (pt, depth) = project(rot, center, radius)
        val dotColor = if (pointIsPrimary[idx]) primary else secondary
        val r = (1.6f + depth * 3.8f) * (1f + amp * 0.35f)
        drawCircle(
            color = dotColor.copy(alpha = (0.14f + depth * 0.80f).coerceIn(0f, 1f)),
            radius = r,
            center = pt
        )
        if (idx % 12 == 0 && depth > 0.6f) {
            drawCircle(
                color = Color.White.copy(alpha = 0.85f),
                radius = r * 0.45f,
                center = pt
            )
        }
    }
}
