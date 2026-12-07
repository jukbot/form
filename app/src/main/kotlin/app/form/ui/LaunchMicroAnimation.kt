package app.form.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.form.theme.FormColors
import app.form.theme.IbmPlexSansThai
import app.form.theme.SpaceGrotesk
import app.form.ui.kit.FormMotion
import app.form.ui.kit.rememberReducedMotion
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Composed one-shot startup sequence (~950 ms total) using FORM's warm instrument aesthetic.
 * Driven exclusively through `graphicsLayer` (zero relayout per frame) and unmounted completely
 * once finished so it holds zero idle CPU/GPU resources.
 */
@Composable
fun LaunchMicroAnimation(
    isEn: Boolean = false,
    onFinished: () -> Unit = {},
) {
    val reduceMotion = rememberReducedMotion()
    var visible by remember { mutableStateOf(true) }

    val emblemProgress = remember { Animatable(0f) }
    val textProgress = remember { Animatable(0f) }
    val barProgress = remember { Animatable(0f) }
    val overlayAlpha = remember { Animatable(1f) }

    LaunchedEffect(reduceMotion) {
        if (reduceMotion) {
            visible = false
            onFinished()
            return@LaunchedEffect
        }
        coroutineScope {
            launch {
                emblemProgress.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(durationMillis = 260, easing = FormMotion.EaseOutStrong),
                )
            }
            launch {
                delay(80)
                textProgress.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(durationMillis = 240, easing = FormMotion.EaseOutStrong),
                )
            }
            launch {
                delay(140)
                barProgress.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(durationMillis = 520, easing = FormMotion.EaseOutStrong),
                )
            }
        }
        delay(80)
        overlayAlpha.animateTo(
            targetValue = 0f,
            animationSpec = tween(durationMillis = 200, easing = FormMotion.EaseOutStrong),
        )
        visible = false
        onFinished()
    }

    if (!visible) return

    Box(
        modifier = Modifier
            .fillMaxSize()
            .graphicsLayer {
                val a = overlayAlpha.value
                alpha = a
                val exitScale = 1f + (1f - a) * 0.015f
                scaleX = exitScale
                scaleY = exitScale
            }
            .background(FormColors.CreamBg),
    ) {
        // Center brand & instrument readiness stack
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier
                .align(Alignment.Center)
                .padding(horizontal = 32.dp),
        ) {
            // Concentric emblem frame: outer 28.dp radius - 8.dp padding = inner 20.dp radius
            Box(
                modifier = Modifier
                    .size(104.dp)
                    .graphicsLayer {
                        val p = emblemProgress.value
                        val s = 0.94f + 0.06f * p
                        scaleX = s
                        scaleY = s
                        alpha = p
                    }
                    .clip(RoundedCornerShape(28.dp))
                    .background(FormColors.SurfaceWhite)
                    .border(2.dp, FormColors.CharcoalInk, RoundedCornerShape(28.dp))
                    .padding(8.dp),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .clip(RoundedCornerShape(20.dp))
                        .background(FormColors.CharcoalInk),
                    contentAlignment = Alignment.Center,
                ) {
                    FormPrecisionEmblemMark(modifier = Modifier.size(48.dp))
                }
            }

            Spacer(Modifier.height(22.dp))

            // Wordmark + descriptor lockup (tight 4.dp internal rhythm)
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier.graphicsLayer {
                    val p = textProgress.value
                    alpha = p
                    translationY = (1f - p) * 10.dp.toPx()
                },
            ) {
                Text(
                    text = "FORM",
                    fontFamily = SpaceGrotesk,
                    fontWeight = FontWeight.Bold,
                    fontSize = 36.sp,
                    color = FormColors.CharcoalInk,
                    letterSpacing = 6.sp,
                    modifier = Modifier.padding(start = 6.dp),
                )
                Text(
                    text = "BODY COMPOSITION ANALYZER",
                    fontFamily = SpaceGrotesk,
                    fontWeight = FontWeight.Medium,
                    fontSize = 12.sp,
                    color = FormColors.InkSecondary,
                    letterSpacing = 2.4.sp,
                )
            }

            Spacer(Modifier.height(40.dp))

            // Precision progress track + calm status caption
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.graphicsLayer { alpha = textProgress.value },
            ) {
                Box(
                    modifier = Modifier
                        .width(248.dp)
                        .height(10.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .background(FormColors.SurfaceWhite)
                        .border(1.5.dp, FormColors.CharcoalInk, RoundedCornerShape(999.dp)),
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(10.dp)
                            .graphicsLayer {
                                scaleX = barProgress.value
                                transformOrigin = TransformOrigin(0f, 0.5f)
                            }
                            .clip(RoundedCornerShape(999.dp))
                            .background(FormColors.YellowPrimary),
                    )
                }

                Text(
                    text = if (isEn) "Preparing system & sensors..." else "กำลังเตรียมระบบและเซ็นเซอร์...",
                    fontFamily = IbmPlexSansThai,
                    fontWeight = FontWeight.Medium,
                    fontSize = 14.sp,
                    color = FormColors.InkSecondary,
                )
            }
        }

        // Quiet hardware specification footer
        Text(
            text = "FORM KIOSK · 8-ELECTRODE BIA",
            fontFamily = SpaceGrotesk,
            fontWeight = FontWeight.Medium,
            fontSize = 11.sp,
            letterSpacing = 2.sp,
            color = FormColors.InkMuted,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 32.dp)
                .graphicsLayer { alpha = textProgress.value },
        )
    }
}

/**
 * Geometric FORM monogram drawn on Canvas so the emblem renders with exact stroke weight
 * and optical balance rather than a raw text glyph.
 */
@Composable
private fun FormPrecisionEmblemMark(modifier: Modifier = Modifier) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        val bar = w * 0.21f
        val r = CornerRadius(bar * 0.35f, bar * 0.35f)
        val left = w * 0.14f
        val top = h * 0.12f
        val height = h * 0.76f
        val topWidth = w * 0.72f
        val midWidth = w * 0.50f

        // Vertical stem
        drawRoundRect(
            color = FormColors.YellowPrimary,
            topLeft = Offset(left, top),
            size = Size(bar, height),
            cornerRadius = r,
        )
        // Top crossbar
        drawRoundRect(
            color = FormColors.YellowPrimary,
            topLeft = Offset(left, top),
            size = Size(topWidth, bar),
            cornerRadius = r,
        )
        // Mid calibration crossbar (contrasting warm white for optical hierarchy)
        drawRoundRect(
            color = FormColors.SurfaceWhite,
            topLeft = Offset(left + bar + w * 0.06f, top + height * 0.40f),
            size = Size(midWidth - bar - w * 0.04f, bar * 0.88f),
            cornerRadius = r,
        )
        // Bottom-right calibration index dot
        drawCircle(
            color = FormColors.YellowPrimary,
            radius = bar * 0.42f,
            center = Offset(left + topWidth - bar * 0.45f, top + height - bar * 0.45f),
        )
    }
}
