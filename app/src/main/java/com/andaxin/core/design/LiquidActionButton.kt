package com.andaxin.core.design

import android.graphics.Paint as NativePaint
import android.graphics.RuntimeShader
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.max
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val ActionEase = CubicBezierEasing(0.2f, 0.8f, 0.2f, 1f)
private val CheckEase = CubicBezierEasing(0.65f, 0f, 0.35f, 1f)
private val ButtonHPad = 14.dp
private val ButtonVPad = 12.dp
private val ButtonHeight = 48.dp
private const val SWELL = 1.08f
private const val HOVER_GROW = 0.08f
/** How long the success state stays settled before the full-screen wave takes over. */
const val LiquidActionSuccessWaveDelayMs = 1_200L
private const val SUCCESS_HOLD_MS = LiquidActionSuccessWaveDelayMs + 420L

private fun smooth(a: Float, b: Float, v: Float): Float {
    val t = ((v - a) / (b - a)).coerceIn(0f, 1f)
    return t * t * (3f - 2f * t)
}

private class ButtonShaderHolder {
    private var shader: RuntimeShader? = null
    private var failed = false
    fun ensure(): RuntimeShader? {
        if (failed) return null
        shader?.let { return it }
        return try {
            RuntimeShader(BUTTON_SHADER).also { shader = it }
        } catch (_: Throwable) {
            failed = true
            null
        }
    }
}

/**
 * The primary action pill, ported natively from the Liquid Glass Action Button reference: a
 * glossy blue-glass capsule with a separate circular arrow droplet on the right. Pressing melts
 * the droplet into the body over a gooey bridge, the glass heats to cyan while the action runs,
 * and on success it swells, lights from the middle, draws the check and stretches the label
 * before settling back to blue. The caller owns pending / success; the button stays merged once
 * the action begins, as in the reference.
 */
@Composable
fun LiquidSweepPill(
    label: String,
    pending: Boolean,
    success: Boolean,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    pendingLabel: String = label,
    successLabel: String = label,
    expanded: Boolean = false,
    settled: Boolean = false,
    onClick: () -> Unit,
) {
    val phase = when {
        success -> 2
        pending -> 1
        else -> 0
    }
    val shownLabel = when (phase) {
        1 -> pendingLabel
        2 -> successLabel
        else -> label
    }
    val reduced = !areSweepAnimationsEnabled()
    val density = LocalDensity.current
    val measurer = rememberTextMeasurer()
    val textStyle = remember { TextStyle(fontSize = 15.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.1.sp) }
    val labelWidth = remember(shownLabel, density, textStyle) {
        with(density) { measurer.measure(AnnotatedString(shownLabel), textStyle).size.width.toDp() }
    }
    val mergedWidth = 24.dp + labelWidth + 42.dp
    val targetWidth = if (phase == 0) mergedWidth + 36.dp else mergedWidth
    val widthState = animateDpAsState(
        targetValue = targetWidth,
        animationSpec = if (reduced) snap() else tween(300, easing = ActionEase),
        label = "liquidButtonWidth",
    )
    val buttonWidth = widthState.value

    val interaction = remember { MutableInteractionSource() }
    val pressedState = interaction.collectIsPressedAsState()
    val pressed = pressedState.value && enabled

    var pulseActive by remember { mutableStateOf(false) }
    val previousSuccess = remember { mutableStateOf(success) }
    val checkProgress = remember { Animatable(if (success) 1f else 0f) }
    val glow = remember { Animatable(0f) }

    val dropState = animateFloatAsState(
        targetValue = if (phase == 0) 1f else 0f,
        animationSpec = if (reduced) snap() else if (phase == 0) {
            spring(dampingRatio = 0.72f, stiffness = 25f)
        } else {
            spring(dampingRatio = 0.7f, stiffness = 169f)
        },
        label = "liquidDropMelt",
    )
    val pressState = animateFloatAsState(
        targetValue = if (pressed) 1f else 0f,
        animationSpec = if (reduced) snap() else spring(dampingRatio = 0.6f, stiffness = 256f),
        label = "liquidPress",
    )
    val swellTarget = if (pressed || (pulseActive && !settled)) SWELL else 1f
    val scaleState = animateFloatAsState(
        targetValue = swellTarget,
        animationSpec = if (reduced || settled) snap() else spring(dampingRatio = 0.6f, stiffness = 256f),
        label = "liquidSwell",
    )
    val growXState = animateFloatAsState(
        targetValue = if (pulseActive && !settled) 1f else 0f,
        animationSpec = if (reduced || settled) snap() else spring(dampingRatio = 0.42f, stiffness = 289f),
        label = "liquidGrowX",
    )
    val growYState = animateFloatAsState(
        targetValue = if (pulseActive && !settled) 1f else 0f,
        animationSpec = if (reduced || settled) snap() else spring(dampingRatio = 0.34f, stiffness = 144f),
        label = "liquidGrowY",
    )
    val heatState = animateFloatAsState(
        targetValue = when {
            settled -> 0f
            (pending && !success) || pulseActive || pressed -> 1f
            else -> 0f
        },
        animationSpec = if (reduced || settled) snap() else tween(if (pressed && phase == 0) 120 else 200, easing = ActionEase),
        label = "liquidHeat",
    )

    LaunchedEffect(success, settled) {
        val was = previousSuccess.value
        previousSuccess.value = success
        if (settled) {
            // 全屏波纹需要抓一张已经落定的结果页：跳过青色停留，直接给蓝色终态。
            pulseActive = false
            checkProgress.snapTo(1f)
            glow.snapTo(0f)
        } else if (success && !was) {
            if (reduced) {
                checkProgress.snapTo(1f)
            } else {
                checkProgress.snapTo(0f)
                pulseActive = true
                launch { checkProgress.animateTo(1f, tween(420, delayMillis = 120, easing = CheckEase)) }
                launch {
                    glow.snapTo(1f)
                    delay(220)
                    glow.animateTo(0f, tween(700, easing = ActionEase))
                }
                delay(SUCCESS_HOLD_MS)
                pulseActive = false
            }
        } else if (!success) {
            pulseActive = false
            glow.snapTo(0f)
            checkProgress.snapTo(0f)
        } else {
            checkProgress.snapTo(1f)
        }
    }

    val spinAngle: Float
    if (phase == 1 && !reduced) {
        val infinite = rememberInfiniteTransition(label = "liquidButtonMotion")
        spinAngle = infinite.animateFloat(
            initialValue = 0f,
            targetValue = 360f,
            animationSpec = infiniteRepeatable(tween(800, easing = LinearEasing)),
            label = "liquidSpin",
        ).value
    } else {
        spinAngle = 0f
    }
    val shaderHolder = remember { ButtonShaderHolder() }
    val nativePaint = remember { NativePaint().apply { isAntiAlias = true; style = NativePaint.Style.FILL } }

    Box(
        modifier = modifier.then(if (expanded) Modifier.fillMaxWidth() else Modifier),
        contentAlignment = Alignment.Center,
    ) {
        Box(Modifier.width(buttonWidth + ButtonHPad * 2f).height(ButtonHeight + ButtonVPad * 2f)) {
            Canvas(Modifier.matchParentSize()) {
                val wPx = buttonWidth.toPx()
                val hPx = ButtonHeight.toPx()
                val padX = ButtonHPad.toPx()
                val padY = ButtonVPad.toPx()
                val scale = scaleState.value
                val t = dropState.value.coerceIn(0f, 1.06f)
                val heat = heatState.value
                val gx = growXState.value
                val gy = growYState.value
                val alphaOut = if (!enabled && phase == 0) 0.86f else 1f

                val cx = padX + wPx / 2f
                val cy = padY + hPx / 2f
                val pull = hPx * 1.25f * t
                val rawBodyCx = padX + (wPx - pull) / 2f
                val rawBodyCy = padY + hPx / 2f
                val rawHalfX = (wPx - pull) / 2f + hPx * HOVER_GROW * gx
                val rawHalfY = hPx / 2f + hPx * HOVER_GROW * gy
                val rawDropCx = padX + wPx - hPx / 2f
                val rawDropCy = rawBodyCy
                val rawDropR = hPx / 2f + hPx * HOVER_GROW * gy
                val bodyCx = cx + (rawBodyCx - cx) * scale
                val bodyCy = cy + (rawBodyCy - cy) * scale
                val bodyHalfX = rawHalfX * scale
                val bodyHalfY = rawHalfY * scale
                val dropCx = cx + (rawDropCx - cx) * scale
                val dropCy = cy + (rawDropCy - cy) * scale
                val dropR = rawDropR * scale
                val bridge = hPx * 0.34f * smooth(0f, 0.15f, t) * (1f - smooth(0.8f, 1f, t)) * scale
                val light = max(pressState.value * 0.95f, if (pulseActive) glow.value else 0f).coerceIn(0f, 1.2f)

                val runtime = shaderHolder.ensure()
                if (runtime != null) {
                    try {
                        runtime.setFloatUniform("bodyCenter", bodyCx, bodyCy)
                        runtime.setFloatUniform("bodyHalf", bodyHalfX, bodyHalfY)
                        runtime.setFloatUniform("dropCenter", dropCx, dropCy)
                        runtime.setFloatUniform("dropRadius", dropR)
                        runtime.setFloatUniform("bridge", bridge)
                        runtime.setFloatUniform("heat", heat)
                        runtime.setFloatUniform("lightAmount", light)
                        runtime.setFloatUniform("alphaOut", alphaOut)
                        runtime.setFloatUniform("lightCenter", cx, cy)
                        nativePaint.shader = runtime
                        drawIntoCanvas { canvas ->
                            // 成功态膨胀后的投影会伸到 72dp 画布底部之外：Compose 不会按 Canvas 边界裁剪，
                            // 所以把着色器绘制的矩形向下延长，避免投影被切成一条灰色硬边。
                            val shadowRoom = hPx * 0.70f
                            canvas.nativeCanvas.drawRect(0f, 0f, size.width, size.height + shadowRoom, nativePaint)
                        }
                    } catch (_: Throwable) {
                        drawFallbackButton(bodyCx, bodyCy, bodyHalfX, bodyHalfY, dropCx, dropCy, dropR, heat, alphaOut, light, cx, cy, bridge)
                    }
                } else {
                    drawFallbackButton(bodyCx, bodyCy, bodyHalfX, bodyHalfY, dropCx, dropCy, dropR, heat, alphaOut, light, cx, cy, bridge)
                }
            }
            Box(
                modifier = Modifier
                    .align(Alignment.Center)
                    .width(buttonWidth)
                    .height(ButtonHeight)
                    .clickable(
                        interactionSource = interaction,
                        indication = null,
                        enabled = enabled,
                        role = Role.Button,
                        onClick = onClick,
                    ),
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .graphicsLayer {
                            scaleX = scaleState.value
                            scaleY = scaleState.value
                            transformOrigin = TransformOrigin.Center
                        },
                ) {
                    Crossfade(
                        targetState = shownLabel,
                        modifier = Modifier.align(Alignment.CenterStart).padding(start = 24.dp),
                        animationSpec = if (reduced) snap() else tween(220, easing = ActionEase),
                        label = "liquidButtonLabel",
                    ) { text ->
                        BasicText(text = text, style = textStyle.copy(color = Color.White), maxLines = 1, softWrap = false)
                    }
                    Box(
                        modifier = Modifier
                            .align(Alignment.CenterEnd)
                            .size(48.dp)
                            .graphicsLayer {
                                translationX = -3.dp.toPx() * (1f - dropState.value).coerceIn(0f, 1f)
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Canvas(Modifier.size(18.dp)) {
                            val unit = size.minDimension / 24f
                            when (phase) {
                                1 -> {
                                    rotate(spinAngle) {
                                        drawArc(
                                            color = Color.White,
                                            startAngle = -90f,
                                            sweepAngle = 288f,
                                            useCenter = false,
                                            topLeft = Offset(3f * unit, 3f * unit),
                                            size = Size(18f * unit, 18f * unit),
                                            style = Stroke(width = 2.4f * unit, cap = StrokeCap.Round),
                                        )
                                    }
                                }
                                2 -> drawActionCheck(checkProgress.value, unit)
                                else -> {
                                    val stroke = Stroke(width = 2.2f * unit, cap = StrokeCap.Round, join = androidx.compose.ui.graphics.StrokeJoin.Round)
                                    drawLine(Color.White, Offset(4f * unit, 12f * unit), Offset(18f * unit, 12f * unit), stroke.width, StrokeCap.Round)
                                    drawLine(Color.White, Offset(11f * unit, 5f * unit), Offset(18f * unit, 12f * unit), stroke.width, StrokeCap.Round)
                                    drawLine(Color.White, Offset(18f * unit, 12f * unit), Offset(11f * unit, 19f * unit), stroke.width, StrokeCap.Round)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun DrawScope.drawActionCheck(progress: Float, unit: Float) {
    val p0 = Offset(4.5f * unit, 12.75f * unit)
    val p1 = Offset(10.5f * unit, 18.75f * unit)
    val p2 = Offset(19.5f * unit, 5.25f * unit)
    val first = hypot((p1.x - p0.x).toDouble(), (p1.y - p0.y).toDouble()).toFloat()
    val second = hypot((p2.x - p1.x).toDouble(), (p2.y - p1.y).toDouble()).toFloat()
    val total = first + second
    val drawn = total * progress.coerceIn(0f, 1f)
    val width = 2.5f * unit
    val a = minOf(drawn, first) / first
    if (a > 0f) {
        drawLine(Color.White, p0, Offset(p0.x + (p1.x - p0.x) * a, p0.y + (p1.y - p0.y) * a), width, StrokeCap.Round)
    }
    if (drawn > first) {
        val b = ((drawn - first) / second).coerceIn(0f, 1f)
        drawLine(Color.White, p1, Offset(p1.x + (p2.x - p1.x) * b, p1.y + (p2.y - p1.y) * b), width, StrokeCap.Round)
    }
}

private fun DrawScope.drawFallbackButton(
    bodyCx: Float,
    bodyCy: Float,
    bodyHalfX: Float,
    bodyHalfY: Float,
    dropCx: Float,
    dropCy: Float,
    dropR: Float,
    heat: Float,
    alphaOut: Float,
    light: Float,
    lightCx: Float,
    lightCy: Float,
    bridge: Float,
) {
    val blue = Color(0xFF0960E8)
    val cyan = Color(0xFF12D6FE)
    val base = lerp(blue, cyan, heat)
    val shadow = Color(0xFF0A1E3D)
    val dy = bodyHalfY * 0.2f
    val h = bodyHalfY * 2f
    drawRoundRect(shadow.copy(alpha = 0.1f * alphaOut), topLeft = Offset(bodyCx - bodyHalfX, bodyCy - bodyHalfY + dy), size = Size(bodyHalfX * 2, bodyHalfY * 2), cornerRadius = CornerRadius(bodyHalfY, bodyHalfY))
    drawCircle(shadow.copy(alpha = 0.1f * alphaOut), dropR, Offset(dropCx, dropCy + dy))
    if (bridge > 1f) {
        drawCircle(base, bridge, Offset((bodyCx + bodyHalfX + dropCx) / 2f, bodyCy), alpha = alphaOut)
    }
    drawRoundRect(base, topLeft = Offset(bodyCx - bodyHalfX, bodyCy - bodyHalfY), size = Size(bodyHalfX * 2, bodyHalfY * 2), cornerRadius = CornerRadius(bodyHalfY, bodyHalfY), alpha = alphaOut)
    val overlap = bodyHalfX + dropR - abs(dropCx - bodyCx)
    val dropWarm = smooth(0.1f * h, 0.52f * h, overlap)
    drawCircle(lerp(blue, cyan, heat * dropWarm), dropR, Offset(dropCx, dropCy), alpha = alphaOut)
    val rim = lerp(Color(0xFF9BD9FF), Color(0xFFD6F6FF), heat)
    val stroke = Stroke(width = max(1.4f, bodyHalfY * 0.05f))
    val rimColor = rim.copy(alpha = (0.38f + 0.22f * heat) * alphaOut)
    drawRoundRect(rimColor, topLeft = Offset(bodyCx - bodyHalfX, bodyCy - bodyHalfY), size = Size(bodyHalfX * 2, bodyHalfY * 2), cornerRadius = CornerRadius(bodyHalfY, bodyHalfY), style = stroke)
    drawCircle(rimColor, dropR, Offset(dropCx, dropCy), style = stroke)
    val lr = (light * 0.16f).coerceIn(0f, 0.3f)
    if (lr > 0f) {
        drawCircle(Color(0xFF8FEFFF).copy(alpha = lr * alphaOut), bodyHalfY * 0.9f, Offset(lightCx, lightCy))
    }
}

private const val BUTTON_SHADER = """
uniform float2 bodyCenter;
uniform float2 bodyHalf;
uniform float2 dropCenter;
uniform float dropRadius;
uniform float bridge;
uniform float heat;
uniform float lightAmount;
uniform float alphaOut;
uniform float2 lightCenter;

float sdRoundRect(float2 p, float2 b, float r) {
    float2 q = abs(p) - b + float2(r);
    return length(max(q, float2(0.0))) + min(max(q.x, q.y), 0.0) - r;
}

float sdCircle(float2 p, float2 c, float r) {
    return length(p - c) - r;
}

float melt(float a, float b, float k) {
    float h = clamp(0.5 + 0.5 * (a - b) / max(k, 0.0001), 0.0, 1.0);
    return mix(a, b, h) - k * h * (1.0 - h);
}

float shapeSd(float2 p) {
    float body = sdRoundRect(p - bodyCenter, bodyHalf, bodyHalf.y);
    float drop = sdCircle(p, dropCenter, dropRadius);
    return melt(drop, body, max(bridge, 0.001));
}

half4 main(float2 coord) {
    float sd = shapeSd(coord);
    float inside = 1.0 - smoothstep(-0.9, 0.9, sd);

    // Flat, saturated glass with a directional bevel: the official button is NOT a plastic
    // gradient. It is one solid deep blue (or cyan when lit) with a darker rim on the
    // top-left and a crisp light-catching rim on the bottom-right, plus a soft under-shadow.
    float h = max(bodyHalf.y * 2.0, 1.0);
    float soft = max(h * 0.13, 2.0);
    float sds = shapeSd(coord - float2(0.0, h * 0.10));
    float bottom = bodyCenter.y + bodyHalf.y;
    float under = smoothstep(bottom - h * 0.42, bottom - h * 0.12, coord.y);
    float q = sds / soft;
    float shadowA = 0.058 * exp(-q * q) * under * alphaOut;
    float3 shadowCol = float3(0.02, 0.05, 0.10);

    float eps = max(h * 0.012, 1.0);
    float2 g = float2(
        shapeSd(coord + float2(eps, 0.0)) - shapeSd(coord - float2(eps, 0.0)),
        shapeSd(coord + float2(0.0, eps)) - shapeSd(coord - float2(0.0, eps))
    );
    float2 n = g / max(length(g), 0.0001);
    float facing = dot(n, float2(0.42, 0.91));
    float lit = clamp(facing * 0.86 + 0.34, 0.0, 1.0);
    float dark = clamp(-facing * 0.95 + 0.08, 0.0, 1.0);

    float depth = max(-sd, 0.0);
    float rp = 1.0 - smoothstep(0.0, max(h * 0.115, 2.0), depth);
    float thin = 1.0 - smoothstep(0.0, max(h * 0.032, 1.2), depth);

    float yBody = clamp((coord.y - (bodyCenter.y - bodyHalf.y)) / h, 0.0, 1.0);
    float3 blueTop = float3(0.040, 0.360, 0.860);
    float3 blueBot = float3(0.018, 0.385, 0.925);
    float3 blue = mix(blueTop, blueBot, smoothstep(0.0, 1.0, yBody));
    float3 blueShaded = blue;
    blueShaded = mix(blueShaded, float3(0.20, 0.41, 0.75), dark * rp * 0.75);
    blueShaded = mix(blueShaded, float3(0.42, 0.70, 1.0), lit * rp * 0.50);
    blueShaded = mix(blueShaded, float3(0.80, 0.94, 1.0), lit * thin * 0.85);

    float3 cyanShaded = float3(0.070, 0.840, 1.0);
    cyanShaded = mix(cyanShaded, float3(0.80, 0.96, 1.0), rp * (0.30 + 0.42 * lit));
    cyanShaded = mix(cyanShaded, float3(0.88, 0.98, 1.0), thin * (0.22 + 0.55 * lit));

    // The arrow droplet keeps its blue while it floats apart and only warms to cyan as it
    // melts into the lit body; once merged the whole pill reads as one cyan glass.
    float overlap = bodyHalf.x + dropRadius - abs(dropCenter.x - bodyCenter.x);
    float dropWarm = smoothstep(0.10 * h, 0.52 * h, overlap);
    float dropMask = 1.0 - smoothstep(dropRadius * 0.78, dropRadius * 1.08, length(coord - dropCenter));
    float heatHere = clamp(heat * (1.0 - dropMask * (1.0 - dropWarm)), 0.0, 1.0);
    float3 col = mix(blueShaded, cyanShaded, heatHere);

    // A gentle middle glow while the success pulse is lit; never a white hotspot.
    float2 lp = (coord - lightCenter) / max(h * 0.95, 1.0);
    float lr = exp(-dot(lp, lp) * 2.2) * lightAmount;
    col = col + float3(0.16, 0.10, 0.0) * lr * 0.22;

    float shapeAlpha = inside * alphaOut;
    float totalAlpha = shapeAlpha + shadowA * (1.0 - inside);
    float3 premul = col * shapeAlpha + shadowCol * (shadowA * (1.0 - inside));
    return half4(half(premul.r), half(premul.g), half(premul.b), half(totalAlpha));
}
"""
