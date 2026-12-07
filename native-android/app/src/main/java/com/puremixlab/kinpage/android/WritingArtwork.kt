package com.puremixlab.kinpage.android

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

internal fun Modifier.pressScale(
    interactionSource: InteractionSource,
    pressedScale: Float = 0.96f,
): Modifier = composed {
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) pressedScale else 1f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioMediumBouncy,
            stiffness = Spring.StiffnessMediumLow,
        ),
        label = "press scale",
    )
    graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}

/**
 * Custom illustrated vector scene backdrops for the 3 swipeable Hero cards.
 * Supports smooth scroll-driven parallax compression.
 */
@Composable
internal fun HeroSceneArtwork(
    page: Int,
    dark: Boolean,
    parallax: Float,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier = modifier.fillMaxSize()) {
        val w = size.width
        val h = size.height
        val shift = parallax * h * 0.14f

        when (page) {
            0 -> {
                // Morning Mist & Mountain Desk Horizon
                val sky = if (dark) {
                    listOf(Color(0xff0b2b57), Color(0xff143d73), Color(0xff1b2b45))
                } else {
                    listOf(Color(0xff1a75ff), Color(0xff3b82f6), Color(0xff60a5fa))
                }
                drawRect(Brush.verticalGradient(sky))

                // Warm sun / moon glow
                val sunCenter = Offset(w * 0.80f, h * 0.28f - shift * 0.5f)
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            Color(0xfffff3c4).copy(alpha = if (dark) 0.35f else 0.55f),
                            Color(0xffffe08a).copy(alpha = 0.14f),
                            Color.Transparent,
                        ),
                        center = sunCenter,
                        radius = w * 0.34f,
                    ),
                    radius = w * 0.34f,
                    center = sunCenter,
                )
                drawCircle(
                    color = Color(0xfffff8dc).copy(alpha = if (dark) 0.48f else 0.72f),
                    radius = w * 0.068f,
                    center = sunCenter,
                )

                // Far mountain ridge
                val farRidge = Path().apply {
                    moveTo(0f, h * 0.72f + shift * 0.4f)
                    cubicTo(
                        w * 0.22f, h * 0.48f + shift * 0.4f,
                        w * 0.42f, h * 0.68f + shift * 0.4f,
                        w * 0.68f, h * 0.52f + shift * 0.4f,
                    )
                    cubicTo(
                        w * 0.82f, h * 0.44f + shift * 0.4f,
                        w * 0.92f, h * 0.58f + shift * 0.4f,
                        w, h * 0.54f + shift * 0.4f,
                    )
                    lineTo(w, h)
                    lineTo(0f, h)
                    close()
                }
                drawPath(farRidge, Color.White.copy(alpha = if (dark) 0.08f else 0.14f))

                // Near ridge
                val nearRidge = Path().apply {
                    moveTo(0f, h * 0.84f + shift)
                    cubicTo(
                        w * 0.28f, h * 0.66f + shift,
                        w * 0.58f, h * 0.92f + shift,
                        w, h * 0.70f + shift,
                    )
                    lineTo(w, h)
                    lineTo(0f, h)
                    close()
                }
                drawPath(nearRidge, Color(0xff0b254a).copy(alpha = if (dark) 0.38f else 0.16f))

                // Floating 4-point sparkles
                drawSparkle(Offset(w * 0.65f, h * 0.22f), 7.dp.toPx(), Color.White.copy(alpha = 0.62f))
                drawSparkle(Offset(w * 0.89f, h * 0.44f), 4.5.dp.toPx(), Color.White.copy(alpha = 0.45f))
                drawSparkle(Offset(w * 0.72f, h * 0.50f), 3.5.dp.toPx(), Color.White.copy(alpha = 0.35f))
            }

            1 -> {
                // Botanical Meadow & Sunbeam (Calendar Slide)
                val bg = if (dark) {
                    listOf(Color(0xff0f3524), Color(0xff174a34), Color(0xff152b21))
                } else {
                    listOf(Color(0xff177344), Color(0xff208b54), Color(0xff2da366))
                }
                drawRect(Brush.verticalGradient(bg))

                // Soft sunlit radial halo top-right
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            Color(0xffd9f99d).copy(alpha = if (dark) 0.16f else 0.28f),
                            Color.Transparent,
                        ),
                        center = Offset(w * 0.88f, h * 0.14f),
                        radius = w * 0.48f,
                    ),
                    radius = w * 0.48f,
                    center = Offset(w * 0.88f, h * 0.14f),
                )

                // Soft botanical leaf silhouette bottom-left
                val leaf = Path().apply {
                    moveTo(-w * 0.04f, h * 0.96f)
                    cubicTo(w * 0.02f, h * 0.62f, w * 0.24f, h * 0.56f, w * 0.34f, h * 0.86f)
                    cubicTo(w * 0.18f, h * 0.96f, w * 0.04f, h * 0.98f, -w * 0.04f, h * 0.96f)
                    close()
                }
                drawPath(leaf, Color.White.copy(alpha = 0.08f))

                val hill = Path().apply {
                    moveTo(0f, h * 0.86f + shift * 0.5f)
                    cubicTo(w * 0.35f, h * 0.76f + shift * 0.5f, w * 0.7f, h * 0.95f + shift * 0.5f, w, h * 0.80f + shift * 0.5f)
                    lineTo(w, h)
                    lineTo(0f, h)
                    close()
                }
                drawPath(hill, Color(0xff092b1a).copy(alpha = 0.20f))
            }

            else -> {
                // Golden Trophy Hall / Starlit Twilight (Badges Slide)
                val bg = if (dark) {
                    listOf(Color(0xff4a2d08), Color(0xff5e3a0c), Color(0xff291c0d))
                } else {
                    listOf(Color(0xffc96f00), Color(0xffe08b00), Color(0xfff59e0b))
                }
                drawRect(Brush.verticalGradient(bg))

                // Subtle sunburst glow top-center
                val burstCenter = Offset(w * 0.5f, h * 0.16f)
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            Color(0xfffffbeb).copy(alpha = if (dark) 0.22f else 0.38f),
                            Color.Transparent,
                        ),
                        center = burstCenter,
                        radius = w * 0.55f,
                    ),
                    radius = w * 0.55f,
                    center = burstCenter,
                )

                // Geometric rays
                for (i in 0 until 7) {
                    val angle = (-150.0 + i * 20.0) * PI / 180.0
                    val end = Offset(
                        burstCenter.x + (cos(angle) * w * 0.75f).toFloat(),
                        burstCenter.y + (sin(angle) * w * 0.75f).toFloat(),
                    )
                    drawLine(
                        color = Color.White.copy(alpha = 0.08f),
                        start = burstCenter,
                        end = end,
                        strokeWidth = 14.dp.toPx(),
                    )
                }

                drawSparkle(Offset(w * 0.16f, h * 0.28f), 6.dp.toPx(), Color(0xfffff8dc).copy(alpha = 0.6f))
                drawSparkle(Offset(w * 0.86f, h * 0.24f), 7.dp.toPx(), Color(0xfffff8dc).copy(alpha = 0.7f))
                drawSparkle(Offset(w * 0.78f, h * 0.62f), 4.dp.toPx(), Color.White.copy(alpha = 0.45f))
            }
        }
    }
}

private fun DrawScope.drawSparkle(center: Offset, radius: Float, color: Color) {
    val inner = radius * 0.28f
    val path = Path().apply {
        moveTo(center.x, center.y - radius)
        quadraticTo(center.x + inner, center.y - inner, center.x + radius, center.y)
        quadraticTo(center.x + inner, center.y + inner, center.x, center.y + radius)
        quadraticTo(center.x - inner, center.y + inner, center.x - radius, center.y)
        quadraticTo(center.x - inner, center.y - inner, center.x, center.y - radius)
        close()
    }
    drawPath(path, color)
}

internal fun badgeAccentColor(id: BadgeId): Color = when (id) {
    BadgeId.FirstDraft -> Color(0xff007aff)
    BadgeId.ThousandChars -> Color(0xffd97706)
    BadgeId.ThreeDayStreak -> Color(0xffea580c)
    BadgeId.SevenDayStreak -> Color(0xff7c3aed)
    BadgeId.VisualStory -> Color(0xff0d9488)
    BadgeId.FirstPublish -> Color(0xff16a34a)
}

/**
 * Custom vector medal artwork for each of the 6 writing achievements.
 * Unlocked: multi-ring enamel disc with crisp white vector emblem.
 * Locked: refined dashed blueprint ring with muted vector silhouette.
 */
@Composable
internal fun BadgeMedalGraphic(
    id: BadgeId,
    unlocked: Boolean,
    size: Dp = 44.dp,
    modifier: Modifier = Modifier,
) {
    val accent = badgeAccentColor(id)
    val lockedRing = MaterialTheme.colorScheme.outline.copy(alpha = 0.45f)
    val lockedFill = MaterialTheme.colorScheme.surfaceContainer
    val lockedGlyph = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f)

    Canvas(modifier.size(size)) {
        val w = this.size.width
        val h = this.size.height
        val cx = w / 2f
        val cy = h / 2f
        val r = minOf(w, h) / 2f

        if (unlocked) {
            // Outer halo
            drawCircle(accent.copy(alpha = 0.16f), radius = r, center = Offset(cx, cy))
            // Metallic/enamel disc
            drawCircle(
                brush = Brush.linearGradient(
                    colors = listOf(accent.copy(alpha = 0.88f), accent),
                    start = Offset(0f, 0f),
                    end = Offset(w, h),
                ),
                radius = r * 0.84f,
                center = Offset(cx, cy),
            )
            // Crisp inner highlight rim
            drawCircle(
                color = Color.White.copy(alpha = 0.45f),
                radius = r * 0.74f,
                center = Offset(cx, cy),
                style = Stroke(width = 1.2.dp.toPx()),
            )
        } else {
            drawCircle(lockedFill, radius = r * 0.84f, center = Offset(cx, cy))
            drawCircle(
                color = lockedRing,
                radius = r * 0.84f,
                center = Offset(cx, cy),
                style = Stroke(
                    width = 1.3.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 5f)),
                ),
            )
        }

        val glyphColor = if (unlocked) Color.White else lockedGlyph
        val u = r * 0.44f
        val stroke = Stroke(width = (r * 0.09f).coerceAtLeast(1.4.dp.toPx()), cap = StrokeCap.Round, join = StrokeJoin.Round)

        when (id) {
            BadgeId.FirstDraft -> {
                // Fountain pen nib
                val nib = Path().apply {
                    moveTo(cx, cy - u * 1.05f)
                    lineTo(cx + u * 0.72f, cy + u * 0.15f)
                    lineTo(cx + u * 0.36f, cy + u * 0.92f)
                    lineTo(cx - u * 0.36f, cy + u * 0.92f)
                    lineTo(cx - u * 0.72f, cy + u * 0.15f)
                    close()
                }
                drawPath(nib, glyphColor, style = stroke)
                drawLine(glyphColor, Offset(cx, cy - u * 0.95f), Offset(cx, cy + u * 0.1f), strokeWidth = stroke.width)
                drawCircle(glyphColor, radius = u * 0.16f, center = Offset(cx, cy + u * 0.15f))
            }

            BadgeId.ThousandChars -> {
                // Stacked manuscript pages
                drawRoundRect(
                    color = glyphColor.copy(alpha = 0.55f),
                    topLeft = Offset(cx - u * 0.55f, cy - u * 0.95f),
                    size = Size(u * 1.25f, u * 1.55f),
                    cornerRadius = CornerRadius(u * 0.18f),
                    style = stroke,
                )
                drawRoundRect(
                    color = glyphColor,
                    topLeft = Offset(cx - u * 0.78f, cy - u * 0.65f),
                    size = Size(u * 1.25f, u * 1.55f),
                    cornerRadius = CornerRadius(u * 0.18f),
                    style = stroke,
                )
                drawLine(glyphColor, Offset(cx - u * 0.45f, cy - u * 0.15f), Offset(cx + u * 0.18f, cy - u * 0.15f), stroke.width, StrokeCap.Round)
                drawLine(glyphColor, Offset(cx - u * 0.45f, cy + u * 0.25f), Offset(cx + u * 0.18f, cy + u * 0.25f), stroke.width, StrokeCap.Round)
                drawLine(glyphColor, Offset(cx - u * 0.45f, cy + u * 0.60f), Offset(cx - u * 0.05f, cy + u * 0.60f), stroke.width, StrokeCap.Round)
            }

            BadgeId.ThreeDayStreak -> {
                // Stylized streak flame
                val flame = Path().apply {
                    moveTo(cx + u * 0.08f, cy - u * 1.05f)
                    cubicTo(cx + u * 0.85f, cy - u * 0.35f, cx + u * 0.92f, cy + u * 0.75f, cx, cy + u * 0.98f)
                    cubicTo(cx - u * 0.92f, cy + u * 0.75f, cx - u * 0.82f, cy - u * 0.15f, cx - u * 0.25f, cy - u * 0.48f)
                    cubicTo(cx - u * 0.35f, cy - u * 0.05f, cx - u * 0.08f, cy - u * 0.32f, cx + u * 0.08f, cy - u * 1.05f)
                    close()
                }
                if (unlocked) {
                    drawPath(flame, glyphColor)
                    drawCircle(accent, radius = u * 0.28f, center = Offset(cx, cy + u * 0.42f))
                } else {
                    drawPath(flame, glyphColor, style = stroke)
                }
            }

            BadgeId.SevenDayStreak -> {
                // 3-peak crown
                val crown = Path().apply {
                    moveTo(cx - u * 0.92f, cy + u * 0.62f)
                    lineTo(cx - u * 0.98f, cy - u * 0.35f)
                    lineTo(cx - u * 0.42f, cy + u * 0.08f)
                    lineTo(cx, cy - u * 0.78f)
                    lineTo(cx + u * 0.42f, cy + u * 0.08f)
                    lineTo(cx + u * 0.98f, cy - u * 0.35f)
                    lineTo(cx + u * 0.92f, cy + u * 0.62f)
                    close()
                }
                if (unlocked) {
                    drawPath(crown, glyphColor)
                } else {
                    drawPath(crown, glyphColor, style = stroke)
                }
                drawCircle(glyphColor, radius = u * 0.14f, center = Offset(cx, cy - u * 0.92f))
            }

            BadgeId.VisualStory -> {
                // Polaroid / mountain photo frame
                drawRoundRect(
                    color = glyphColor,
                    topLeft = Offset(cx - u * 0.92f, cy - u * 0.80f),
                    size = Size(u * 1.84f, u * 1.60f),
                    cornerRadius = CornerRadius(u * 0.24f),
                    style = stroke,
                )
                drawCircle(glyphColor, radius = u * 0.18f, center = Offset(cx - u * 0.38f, cy - u * 0.28f))
                val mtn = Path().apply {
                    moveTo(cx - u * 0.75f, cy + u * 0.62f)
                    lineTo(cx - u * 0.18f, cy + u * 0.02f)
                    lineTo(cx + u * 0.18f, cy + u * 0.36f)
                    lineTo(cx + u * 0.48f, cy + u * 0.08f)
                    lineTo(cx + u * 0.78f, cy + u * 0.62f)
                }
                drawPath(mtn, glyphColor, style = stroke)
            }

            BadgeId.FirstPublish -> {
                // Origami paper plane
                val plane = Path().apply {
                    moveTo(cx + u * 0.96f, cy - u * 0.82f)
                    lineTo(cx - u * 0.96f, cy - u * 0.06f)
                    lineTo(cx - u * 0.18f, cy + u * 0.22f)
                    lineTo(cx + u * 0.16f, cy + u * 0.94f)
                    close()
                }
                drawPath(plane, glyphColor, style = stroke)
                drawLine(glyphColor, Offset(cx + u * 0.88f, cy - u * 0.76f), Offset(cx - u * 0.18f, cy + u * 0.22f), stroke.width, StrokeCap.Round)
            }
        }
    }
}

private val StickerPalette = listOf(
    Color(0xffffd166), // warm sun yellow
    Color(0xff93c5fd), // soft sky blue
    Color(0xfffda4af), // coral pink
    Color(0xffc4b5fd), // soft lavender
    Color(0xff6ee7b7), // mint green
)

/**
 * Expressive sticker-style marker for active calendar days.
 */
@Composable
internal fun CalendarDaySticker(
    dayOfMonth: Int,
    seed: Int,
    isToday: Boolean,
    modifier: Modifier = Modifier,
) {
    val stickerColor = StickerPalette[seed.mod(StickerPalette.size)]
    Box(modifier.size(25.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val r = size.minDimension / 2f
            if (isToday) {
                drawCircle(Color.White, radius = r, style = Stroke(width = 1.6.dp.toPx()))
            }
            drawCircle(stickerColor, radius = if (isToday) r * 0.82f else r * 0.92f)
            // Tiny sticker shine dot top-left
            drawCircle(
                Color.White.copy(alpha = 0.55f),
                radius = r * 0.16f,
                center = Offset(size.width * 0.30f, size.height * 0.26f),
            )
        }
        Text(
            dayOfMonth.toString(),
            style = MaterialTheme.typography.labelSmall.copy(fontSize = 10.5.sp),
            color = Color(0xff14261c),
            fontWeight = FontWeight.Bold,
        )
    }
}
