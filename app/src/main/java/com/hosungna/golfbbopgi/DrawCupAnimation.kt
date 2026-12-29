package com.hosungna.golfbbopgi

import android.content.Context
import android.provider.Settings
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

// ─────────────────────────────────────────────────────────────────────────────
// Golf Bbopgi v1.0.5 — draw-stick cup (뽑기 통) animation.
//
// A Masters Emerald & Gold cup drawn entirely with Compose Canvas + Animatable:
// zero image assets, zero animation libraries, zero extra dependencies. Shown
// while a draw runs (~0.65s), then hands off to the 5 mystery sticks that each
// player taps to pick their own stick (v1.0.5).
// ─────────────────────────────────────────────────────────────────────────────

/** Total length of the cup shake/spin animation (ms). */
const val DRAW_CUP_DURATION_MS = 650

/** Light haptic ticks fired while the cup shakes. */
private const val CUP_TICK_COUNT = 7

// ── Cup artwork palette (Masters Emerald & Gold) ────────────────────────────

private val CupRed = Color(0xFFC83E37)
private val CupGreen = Color(0xFF2E9A59)
private val CupJoker = Color(0xFF1C1C1E)
private val CupGold = Color(0xFFD8B86A)
private val CupGoldLight = Color(0xFFF4E3B2)
private val CupGoldDark = Color(0xFFA8823C)
private val CupEmerald = Color(0xFF0B4D31)
private val CupEmeraldDeep = Color(0xFF052A1A)
private val CupWoodLight = Color(0xFFE3B373)
private val CupWoodMid = Color(0xFFA46E3B)
private val CupWoodDark = Color(0xFF5B3A1D)
private val CupWoodDeep = Color(0xFF3A2310)
private val CupMouthDark = Color(0xFF2A190C)

/** True when the system "Remove animations" setting is on (animator duration scale = 0). */
fun prefersReducedMotion(context: Context): Boolean = runCatching {
    Settings.Global.getFloat(
        context.contentResolver,
        Settings.Global.ANIMATOR_DURATION_SCALE,
        1f
    ) == 0f
}.getOrDefault(false)

// ── Geometry (all proportional to s = min(w, h * 0.9) so one drawing fits both
//    the big 2×2-stage cup and the small resting cup on the idle card) ───────

private class CupGeometry(w: Float, h: Float) {
    val s: Float = min(w, h * 0.9f)
    val cx: Float = w / 2f
    val cy: Float = h / 2f
    val mouthY: Float = cy - 0.06f * s
    val mouthRx: Float = 0.27f * s
    val mouthRy: Float = 0.075f * s
    val rimW: Float = 0.040f * s
    val outerRx: Float = mouthRx + rimW * 0.75f
    val outerRy: Float = mouthRy + rimW * 0.30f
    val botY: Float = cy + 0.42f * s
    val botRx: Float = 0.205f * s
    val botRy: Float = 0.055f * s
    val stickW: Float = 0.060f * s
    val stickLen: Float = 0.40f * s

    /** Rocking pivot (front of the cup base) as a fraction of canvas height. */
    val pivotYFraction: Float = if (h > 0f) (cy + 0.46f * s) / h else 0.85f

    /** Half width of the bowed cup side at fraction f (0 = mouth, 1 = base). */
    fun halfWidthAt(f: Float): Float {
        val p0 = mouthRx
        val p1 = mouthRx * 0.92f
        val p2 = botRx
        val inv = 1f - f
        return inv * inv * p0 + 2f * inv * f * p1 + f * f * p2
    }
}

// ── Public composables ───────────────────────────────────────────────────────

/**
 * The 뽑기 통 artwork. Default arguments draw the calm resting cup (idle state);
 * the animation parameters are supplied by [DrawCupStage].
 */
@Composable
fun DrawCup(
    modifier: Modifier = Modifier,
    rotationDeg: Float = 0f,
    jitterFraction: Float = 0f,
    scale: Float = 1f,
    stickPop: Float = 0f,
    stickFan: Float = 0f
) {
    Canvas(
        modifier = modifier.graphicsLayer {
            val pivotY = if (size.height > 0f && size.width > 0f) {
                CupGeometry(size.width, size.height).pivotYFraction
            } else {
                0.85f
            }
            transformOrigin = TransformOrigin(0.5f, pivotY)
            rotationZ = rotationDeg
            translationX = jitterFraction * size.width
            scaleX = scale
            scaleY = scale
        }
    ) {
        drawCupArt(stickPop = stickPop, stickFan = stickFan)
    }
}

/**
 * Emerald & gold stage that replaces the stage while the cup shakes.
 * Plays one ~0.65s wobble/jitter/stick-pop animation for every [drawToken], then
 * calls [onAnimationEnd] exactly once (also fired immediately when the system
 * animator scale is 0, so the draw never waits on a suppressed animation).
 */
@Composable
fun DrawCupStage(
    drawToken: Int,
    onAnimationEnd: () -> Unit,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    val progress = remember { Animatable(0f) }
    val endCallback by rememberUpdatedState(onAnimationEnd)

    LaunchedEffect(drawToken) {
        progress.snapTo(0f)
        val ticks = launch {
            repeat(CUP_TICK_COUNT) {
                delay(DRAW_CUP_DURATION_MS.toLong() / CUP_TICK_COUNT)
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            }
        }
        progress.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = DRAW_CUP_DURATION_MS, easing = LinearEasing)
        )
        ticks.cancel()
        endCallback()
    }

    val t = progress.value.coerceIn(0f, 1f)
    val decay = 1f - t
    // Fast playful wobble: ±14° decaying back to upright.
    val rotationDeg = 14f * sin(t * PI * 7.0).toFloat() * decay
    // Side-to-side jitter that settles with the wobble.
    val jitterFraction = 0.042f * sin(t * PI * 9.0).toFloat() * decay
    // Sticks bounce a little up and down inside the cup.
    val pop = (0.5f - 0.5f * cos(t * PI * 8.0).toFloat()) * (0.55f + 0.45f * decay)
    // Sticks fan outward and back in as the cup twists.
    val fan = sin(t * PI * 5.0).toFloat() * decay
    // Tiny swell, ending exactly at 1.0 so the hand-off to the cards is seamless.
    val scale = 0.94f + 0.06f * t + 0.06f * sin(t * PI).toFloat()

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(20.dp))
            .background(Brush.verticalGradient(listOf(CupEmerald, CupEmeraldDeep)))
            .border(2.dp, CupGold, RoundedCornerShape(20.dp)),
        contentAlignment = Alignment.Center
    ) {
        // Soft gold spotlight behind the cup
        Canvas(Modifier.fillMaxSize()) {
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(CupGold.copy(alpha = 0.22f), Color.Transparent),
                    center = Offset(size.width / 2f, size.height * 0.52f),
                    radius = size.height * 0.62f
                ),
                radius = size.height * 0.62f,
                center = Offset(size.width / 2f, size.height * 0.52f)
            )
        }
        DrawCup(
            modifier = Modifier.fillMaxSize().padding(vertical = 6.dp),
            rotationDeg = rotationDeg,
            jitterFraction = jitterFraction,
            scale = scale,
            stickPop = pop,
            stickFan = fan
        )
    }
}

// ── Artwork ──────────────────────────────────────────────────────────────────

private class StickArt(val color: Color, val angleDeg: Float, val popWeight: Float)

private val CupSticks = listOf(
    StickArt(CupRed, -24f, 0.82f),
    StickArt(CupGreen, -12f, 1.00f),
    StickArt(CupJoker, 0f, 1.12f),
    StickArt(CupGreen, 12f, 1.00f),
    StickArt(CupRed, 24f, 0.82f)
)

private fun DrawScope.drawCupArt(stickPop: Float, stickFan: Float) {
    val g = CupGeometry(size.width, size.height)
    val cx = g.cx

    // 1. Soft table shadow under the cup
    drawOval(
        color = Color.Black.copy(alpha = 0.20f),
        topLeft = Offset(cx - g.botRx * 1.45f, g.botY + g.botRy * 0.55f),
        size = Size(g.botRx * 2.9f, g.botRy * 1.3f)
    )

    // 2. Rounded base (lower half of the bottom ellipse)
    drawOval(
        brush = Brush.horizontalGradient(
            colors = listOf(CupWoodDeep, CupWoodDark, CupWoodMid, CupWoodDark, CupWoodDeep),
            startX = cx - g.botRx,
            endX = cx + g.botRx
        ),
        topLeft = Offset(cx - g.botRx, g.botY - g.botRy),
        size = Size(g.botRx * 2f, g.botRy * 2f)
    )

    // 3. Tapered wooden body with gently bowed sides
    val body = Path().apply {
        moveTo(cx - g.mouthRx, g.mouthY)
        quadraticBezierTo(
            cx - g.mouthRx * 0.92f,
            (g.mouthY + g.botY) * 0.5f,
            cx - g.botRx,
            g.botY
        )
        lineTo(cx + g.botRx, g.botY)
        quadraticBezierTo(
            cx + g.mouthRx * 0.92f,
            (g.mouthY + g.botY) * 0.5f,
            cx + g.mouthRx,
            g.mouthY
        )
        close()
    }
    drawPath(
        path = body,
        brush = Brush.horizontalGradient(
            0.00f to CupWoodDeep,
            0.14f to CupWoodDark,
            0.34f to CupWoodLight,
            0.48f to CupWoodMid,
            0.78f to CupWoodDark,
            1.00f to CupWoodDeep,
            startX = cx - g.mouthRx,
            endX = cx + g.mouthRx
        )
    )

    // 4. Gold band with an emerald inlay around the upper body
    drawCylinderBand(
        g = g,
        fromFraction = 0.17f,
        toFraction = 0.33f,
        brush = Brush.verticalGradient(
            colors = listOf(CupGoldDark, CupGold, CupGoldLight, CupGold, CupGoldDark),
            startY = g.mouthY + 0.17f * (g.botY - g.mouthY),
            endY = g.mouthY + 0.33f * (g.botY - g.mouthY)
        )
    )
    drawCylinderBand(
        g = g,
        fromFraction = 0.225f,
        toFraction = 0.275f,
        brush = Brush.verticalGradient(
            colors = listOf(CupEmerald, CupEmeraldDeep),
            startY = g.mouthY + 0.225f * (g.botY - g.mouthY),
            endY = g.mouthY + 0.275f * (g.botY - g.mouthY)
        )
    )

    // 5. Small gold crest dot on the lower body
    val crestY = g.mouthY + 0.62f * (g.botY - g.mouthY)
    drawCircle(color = CupGold.copy(alpha = 0.92f), radius = 0.030f * g.s, center = Offset(cx, crestY))
    drawCircle(color = CupEmeraldDeep, radius = 0.013f * g.s, center = Offset(cx, crestY))

    // 6. Brushed-gold rim (outer ellipse)
    drawOval(
        brush = Brush.verticalGradient(
            colors = listOf(CupGoldLight, CupGold, CupGoldDark),
            startY = g.mouthY - g.outerRy,
            endY = g.mouthY + g.outerRy
        ),
        topLeft = Offset(cx - g.outerRx, g.mouthY - g.outerRy),
        size = Size(g.outerRx * 2f, g.outerRy * 2f)
    )
    // Glossy sheen on the back-left of the rim
    drawArc(
        color = Color.White.copy(alpha = 0.55f),
        startAngle = 205f,
        sweepAngle = 55f,
        useCenter = false,
        topLeft = Offset(cx - (g.outerRx - g.rimW * 0.34f), g.mouthY - (g.outerRy - g.rimW * 0.12f)),
        size = Size((g.outerRx - g.rimW * 0.34f) * 2f, (g.outerRy - g.rimW * 0.12f) * 2f),
        style = Stroke(width = g.rimW * 0.28f, cap = StrokeCap.Round)
    )

    // 7. Dark mouth opening
    drawOval(
        brush = Brush.radialGradient(
            colors = listOf(Color(0xFF3E2712), CupMouthDark, Color(0xFF150C05)),
            center = Offset(cx, g.mouthY + g.mouthRy * 0.2f),
            radius = g.mouthRx
        ),
        topLeft = Offset(cx - g.mouthRx, g.mouthY - g.mouthRy),
        size = Size(g.mouthRx * 2f, g.mouthRy * 2f)
    )

    // 8. The five sticks — clipped at the front inner lip so their bases stay inside the cup
    val frontLipClip = Path().apply {
        moveTo(0f, 0f)
        lineTo(size.width, 0f)
        lineTo(size.width, g.mouthY)
        lineTo(cx + g.mouthRx, g.mouthY)
        arcTo(
            rect = Rect(cx - g.mouthRx, g.mouthY - g.mouthRy, cx + g.mouthRx, g.mouthY + g.mouthRy),
            startAngleDegrees = 0f,
            sweepAngleDegrees = 180f,
            forceMoveTo = false
        )
        lineTo(0f, g.mouthY)
        close()
    }
    clipPath(frontLipClip) {
        drawCupSticks(g, stickPop, stickFan)
    }

    // 9. Front lip (lower half of the gold ring) drawn over the stick bases
    val lipRx = g.mouthRx + g.rimW * 0.38f
    val lipRy = g.mouthRy + g.rimW * 0.15f
    drawArc(
        color = CupGold,
        startAngle = 0f,
        sweepAngle = 180f,
        useCenter = false,
        topLeft = Offset(cx - lipRx, g.mouthY - lipRy),
        size = Size(lipRx * 2f, lipRy * 2f),
        style = Stroke(width = g.rimW * 0.72f, cap = StrokeCap.Round)
    )
    drawArc(
        color = CupGoldLight.copy(alpha = 0.85f),
        startAngle = 30f,
        sweepAngle = 65f,
        useCenter = false,
        topLeft = Offset(cx - lipRx, g.mouthY - lipRy + g.rimW * 0.10f),
        size = Size(lipRx * 2f, lipRy * 2f),
        style = Stroke(width = g.rimW * 0.22f, cap = StrokeCap.Round)
    )
}

/** Curved band hugging the cylinder body between two fractions (0 = mouth, 1 = base). */
private fun DrawScope.drawCylinderBand(
    g: CupGeometry,
    fromFraction: Float,
    toFraction: Float,
    brush: Brush
) {
    val y1 = g.mouthY + fromFraction * (g.botY - g.mouthY)
    val y2 = g.mouthY + toFraction * (g.botY - g.mouthY)
    val x1 = g.halfWidthAt(fromFraction)
    val x2 = g.halfWidthAt(toFraction)
    val bow = 0.050f * g.s
    val band = Path().apply {
        moveTo(g.cx - x1, y1)
        quadraticBezierTo(g.cx, y1 + bow, g.cx + x1, y1)
        lineTo(g.cx + x2, y2)
        quadraticBezierTo(g.cx, y2 + bow, g.cx - x2, y2)
        close()
    }
    drawPath(path = band, brush = brush)
}

private fun DrawScope.drawCupSticks(g: CupGeometry, stickPop: Float, stickFan: Float) {
    val pivot = Offset(g.cx, g.mouthY)
    val half = g.stickW * 0.5f
    CupSticks.forEach { st ->
        val fanExtra = when {
            st.angleDeg < 0f -> -stickFan * 9f
            st.angleDeg > 0f -> stickFan * 9f
            else -> 0f
        }
        rotate(degrees = st.angleDeg + fanExtra, pivot = pivot) {
            val lift = stickPop * g.s * 0.075f * st.popWeight
            val top = g.mouthY - g.stickLen - lift
            val bottom = g.mouthY + g.mouthRy * 1.8f
            drawRoundRect(
                color = st.color,
                topLeft = Offset(g.cx - half, top),
                size = Size(g.stickW, bottom - top),
                cornerRadius = CornerRadius(half, half)
            )
            // Soft highlight along the left edge of each stick
            drawRoundRect(
                color = Color.White.copy(alpha = if (st.color == CupJoker) 0.16f else 0.26f),
                topLeft = Offset(g.cx - half * 0.62f, top + half * 0.95f),
                size = Size(g.stickW * 0.24f, (bottom - top) - half * 2.2f),
                cornerRadius = CornerRadius(g.stickW * 0.10f, g.stickW * 0.10f)
            )
            // Tiny gold star on the black Joker stick
            if (st.color == CupJoker) {
                drawPath(
                    path = starPath(
                        cx = g.cx,
                        cy = top + g.stickW * 1.15f,
                        outerR = g.stickW * 0.42f
                    ),
                    color = CupGold
                )
            }
        }
    }
}

private fun starPath(
    cx: Float,
    cy: Float,
    outerR: Float,
    innerR: Float = outerR * 0.42f,
    points: Int = 5
): Path {
    val path = Path()
    val step = PI / points
    var angle = -PI / 2
    for (i in 0 until points * 2) {
        val r = if (i % 2 == 0) outerR else innerR
        val x = cx + (r * cos(angle)).toFloat()
        val y = cy + (r * sin(angle)).toFloat()
        if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        angle += step
    }
    path.close()
    return path
}
