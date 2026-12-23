package com.andaxin.core.design

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color as AndroidColor
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RadialGradient
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.graphics.drawable.ColorDrawable
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.PixelCopy
import android.view.View
import android.view.Window
import android.view.WindowManager
import android.widget.FrameLayout
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import kotlin.coroutines.resume
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.sin
import kotlinx.coroutines.suspendCancellableCoroutine

private val SweepEase = CubicBezierEasing(0.2f, 0.8f, 0.2f, 1f)
private val IdleStart = Color(0xFF3B95FF)
private val IdleMid = Color(0xFF0A6CFF)
private val IdleEnd = Color(0xFF0757D8)
private val GlowBlue = Color(0xFF8BC7FF)

/**
 * The primary action pill from the local Demo: a compact 48dp blue-glass capsule whose
 * arrow droplet travels into the glass while the content shrinks from idle to pending
 * and then settles on a drawn check. The width / gap / droplet motion follows
 * cubic-bezier(.2,.8,.2,1) over 300ms. The caller owns the actual pending/success state.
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
    val density = LocalDensity.current
    val measurer = rememberTextMeasurer()
    val textStyle = remember { TextStyle(fontSize = 15.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.1.sp) }
    val textWidth = remember(shownLabel, density, textStyle) {
        with(density) { measurer.measure(androidx.compose.ui.text.AnnotatedString(shownLabel), textStyle).size.width.toDp() }
    }
    val compactWidth = maxOf(24.dp + 42.dp + textWidth, 108.dp)
    val targetWidth = if (phase == 0) compactWidth + 36.dp else compactWidth
    val width by animateDpAsState(targetValue = targetWidth, animationSpec = tween(durationMillis = 300, easing = SweepEase), label = "liquidPillWidth")
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val pressScale by animateFloatAsState(
        targetValue = if (pressed && enabled) 0.955f else 1f,
        animationSpec = tween(if (pressed) 110 else 220, easing = SweepEase),
        label = "liquidPillPress",
    )
    val spin by rememberInfiniteTransition(label = "liquidSpin").animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(760, easing = LinearEasing)),
        label = "liquidSpinAngle",
    )
    val checkProgress by animateFloatAsState(
        targetValue = if (phase == 2) 1f else 0f,
        animationSpec = tween(260, easing = SweepEase),
        label = "liquidCheckDraw",
    )
    val dropletX by animateDpAsState(targetValue = if (phase == 0) 0.dp else (-3).dp, animationSpec = tween(durationMillis = 300, easing = SweepEase), label = "liquidDropX")
    Box(modifier.height(51.dp), contentAlignment = Alignment.Center) {
        Box(
            modifier = Modifier
                .then(if (expanded) Modifier.fillMaxWidth() else Modifier.width(width))
                .height(48.dp)
                .graphicsLayer {
                    scaleX = pressScale
                    scaleY = pressScale
                    alpha = if (!enabled && phase == 0) 0.5f else 1f
                }
                .drawBehind {
                    val r = CornerRadius(size.height / 2f, size.height / 2f)
                    drawRoundRect(
                        brush = Brush.linearGradient(
                            colors = listOf(Color(0xFF42A0FF), IdleMid, IdleEnd),
                            start = Offset(0f, 0f),
                            end = Offset(size.width, size.height),
                        ),
                        cornerRadius = r,
                    )
                    drawRoundRect(
                        brush = Brush.verticalGradient(
                            colors = listOf(Color.White.copy(alpha = 0.34f), Color.White.copy(alpha = 0.03f)),
                            startY = 0f,
                            endY = size.height * 0.58f,
                        ),
                        cornerRadius = r,
                    )
                    drawRoundRect(
                        brush = Brush.verticalGradient(
                            colors = listOf(Color.White.copy(alpha = 0.86f), Color.White.copy(alpha = 0.18f)),
                            startY = 0f,
                            endY = size.height,
                        ),
                        cornerRadius = r,
                        style = Stroke(width = 1.dp.toPx()),
                    )
                    drawRoundRect(
                        color = Color(0xFF043D9E).copy(alpha = 0.26f),
                        topLeft = Offset(2.dp.toPx(), size.height - 3.dp.toPx()),
                        size = androidx.compose.ui.geometry.Size(size.width - 4.dp.toPx(), 2.dp.toPx()),
                        cornerRadius = CornerRadius(1.dp.toPx(), 1.dp.toPx()),
                    )
                }
                .clickable(
                    interactionSource = interaction,
                    indication = null,
                    enabled = enabled,
                    role = Role.Button,
                    onClick = onClick,
                ),
        ) {
            Row(
                modifier = Modifier.fillMaxSize().padding(start = if (expanded) 48.dp else 24.dp, end = if (expanded) 48.dp else 0.dp),
                horizontalArrangement = if (expanded) androidx.compose.foundation.layout.Arrangement.Center else androidx.compose.foundation.layout.Arrangement.Start,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Crossfade(targetState = shownLabel, animationSpec = tween(160), label = "liquidPillLabel") { text ->
                    BasicText(
                        text = text,
                        style = textStyle.copy(color = Color.White),
                        maxLines = 1,
                    )
                }
            }
            Box(
                modifier = Modifier
                    .align(Alignment.CenterEnd)
                    .size(48.dp)
                    .graphicsLayer { translationX = with(density) { dropletX.toPx() } }
                    .drawBehind {
                        if (expanded) return@drawBehind
                        val r = CornerRadius(size.minDimension / 2f, size.minDimension / 2f)
                        drawRoundRect(
                            brush = Brush.linearGradient(
                                colors = listOf(Color(0xFF8AC9FF), Color(0xFF2C8DFF), Color(0xFF0862E5)),
                                start = Offset(0f, 0f),
                                end = Offset(size.width, size.height),
                            ),
                            cornerRadius = r,
                        )
                        drawRoundRect(
                            brush = Brush.verticalGradient(
                                colors = listOf(Color.White.copy(alpha = 0.44f), Color.White.copy(alpha = 0.02f)),
                                startY = 0f,
                                endY = size.height * 0.62f,
                            ),
                            cornerRadius = r,
                        )
                        drawRoundRect(
                            brush = Brush.linearGradient(
                                colors = listOf(Color.White.copy(alpha = 0.92f), Color.White.copy(alpha = 0.32f)),
                                start = Offset(0f, 0f),
                                end = Offset(size.width, size.height),
                            ),
                            cornerRadius = r,
                            style = Stroke(width = 1.dp.toPx()),
                        )
                    },
                contentAlignment = Alignment.Center,
            ) {
                Canvas(Modifier.size(22.dp)) {
                    val unit = size.minDimension / 24f
                    val stroke = 2.15f * unit
                    when (phase) {
                        1 -> {
                            rotate(spin) {
                                drawArc(
                                    color = Color.White,
                                    startAngle = -90f,
                                    sweepAngle = 288f,
                                    useCenter = false,
                                    topLeft = Offset(2.2f * unit, 2.2f * unit),
                                    size = androidx.compose.ui.geometry.Size(19.6f * unit, 19.6f * unit),
                                    style = Stroke(width = 2.5f * unit, cap = StrokeCap.Round),
                                )
                            }
                        }
                        2 -> {
                            val p0 = Offset(4.5f * unit, 12.75f * unit)
                            val p1 = Offset(10.5f * unit, 18.75f * unit)
                            val p2 = Offset(19.5f * unit, 5.25f * unit)
                            val first = hypot((p1.x - p0.x).toDouble(), (p1.y - p0.y).toDouble()).toFloat()
                            val second = hypot((p2.x - p1.x).toDouble(), (p2.y - p1.y).toDouble()).toFloat()
                            val total = first + second
                            val drawn = total * checkProgress
                            val firstEnd = minOf(drawn, first) / first
                            if (firstEnd > 0f) {
                                drawLine(
                                    Color.White,
                                    p0,
                                    Offset(p0.x + (p1.x - p0.x) * firstEnd, p0.y + (p1.y - p0.y) * firstEnd),
                                    strokeWidth = 2.5f * unit,
                                    cap = StrokeCap.Round,
                                )
                            }
                            if (drawn > first) {
                                val secondEnd = ((drawn - first) / second).coerceIn(0f, 1f)
                                drawLine(
                                    Color.White,
                                    p1,
                                    Offset(p1.x + (p2.x - p1.x) * secondEnd, p1.y + (p2.y - p1.y) * secondEnd),
                                    strokeWidth = 2.5f * unit,
                                    cap = StrokeCap.Round,
                                )
                            }
                        }
                        else -> {
                            drawLine(Color.White, Offset(4f * unit, 12f * unit), Offset(18f * unit, 12f * unit), stroke, StrokeCap.Round)
                            drawLine(Color.White, Offset(11f * unit, 5f * unit), Offset(18f * unit, 12f * unit), stroke, StrokeCap.Round)
                            drawLine(Color.White, Offset(18f * unit, 12f * unit), Offset(11f * unit, 19f * unit), stroke, StrokeCap.Round)
                        }
                    }
                }
            }
        }
    }
}

/** Host activity for a window-snapshot capture; null in previews or isolated contexts. */
fun Context.findHostActivity(): Activity? {
    var cursor: Context? = this
    while (cursor is ContextWrapper) {
        if (cursor is Activity) return cursor
        cursor = cursor.baseContext
    }
    return null
}

fun areSweepAnimationsEnabled(): Boolean =
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) android.animation.ValueAnimator.areAnimatorsEnabled() else true

/** Captures the host activity's own window (not a dialog on top of it) for the sweep endpoints. */
suspend fun captureWindowSnapshot(context: Context): Bitmap? {
    val activity = context.findHostActivity() ?: return null
    val window = activity.window ?: return null
    val decor = window.decorView
    val width = decor.width.takeIf { it > 0 } ?: activity.resources.displayMetrics.widthPixels
    val height = decor.height.takeIf { it > 0 } ?: activity.resources.displayMetrics.heightPixels
    if (width <= 0 || height <= 0) return null
    val bitmap = try {
        Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    } catch (_: Throwable) {
        return null
    }
    return suspendCancellableCoroutine { continuation ->
        try {
            PixelCopy.request(
                window,
                bitmap,
                { result ->
                    if (continuation.isActive) {
                        if (result == PixelCopy.SUCCESS) {
                            continuation.resume(bitmap)
                        } else {
                            bitmap.recycle()
                            continuation.resume(null)
                        }
                    }
                },
                Handler(Looper.getMainLooper()),
            )
        } catch (_: Throwable) {
            bitmap.recycle()
            if (continuation.isActive) continuation.resume(null)
        }
    }
}

/**
 * Full-window liquid glass wave used after a successful dorm check-in. The dialog paints the
 * captured pre-action frame until [after] lands; then an AGSL shader grows a circular blue-glass
 * wave from the screen centre, refracting the new page inside the rim. If AGSL is unavailable
 * (or compilation fails) the view falls back to a clipped circular reveal so check-in still ends.
 */
@Composable
fun LiquidSweepOverlay(before: Bitmap, after: Bitmap?, onFinished: () -> Unit) {
    val latestFinished = rememberUpdatedState(onFinished)
    Dialog(
        onDismissRequest = {},
        properties = DialogProperties(
            dismissOnBackPress = false,
            dismissOnClickOutside = false,
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
        ),
    ) {
        val view = LocalView.current
        val window = remember(view) { dialogWindowOf(view) }
        DisposableEffect(window) {
            if (window != null) configureSweepWindow(window)
            onDispose { }
        }
        Box(Modifier.fillMaxSize()) {
            AndroidView(
                modifier = Modifier.fillMaxSize(),
                factory = { context ->
                    LiquidWaveView(context, before) { latestFinished.value() }
                },
                update = { waveView ->
                    waveView.setFrames(before = before, after = after)
                },
            )
        }
    }
}

private fun dialogWindowOf(view: View): Window? {
    var current: View? = view
    while (current != null) {
        val parent = current.parent
        if (parent is DialogWindowProvider) return parent.window
        current = parent as? View
    }
    return null
}

private fun configureSweepWindow(window: Window) {
    window.setBackgroundDrawable(ColorDrawable(AndroidColor.TRANSPARENT))
    window.clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
    window.setDimAmount(0f)
    window.addFlags(WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN)
    window.attributes = window.attributes.apply {
        gravity = Gravity.TOP or Gravity.START
        x = 0
        y = 0
        width = WindowManager.LayoutParams.MATCH_PARENT
        height = WindowManager.LayoutParams.MATCH_PARENT
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
        }
    }
    @Suppress("DEPRECATION")
    run {
        window.statusBarColor = AndroidColor.TRANSPARENT
        window.navigationBarColor = AndroidColor.TRANSPARENT
    }
    window.setLayout(WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT)
}

private class LiquidWaveView(
    context: Context,
    initialBefore: Bitmap,
    private val onFinished: () -> Unit,
) : FrameLayout(context) {
    private val surface = WaveSurface(context, initialBefore, onFinished)
    private var currentBefore: Bitmap? = null
    private var currentAfter: Bitmap? = null

    init {
        setBackgroundColor(AndroidColor.TRANSPARENT)
        isFocusable = false
        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
        addView(surface, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.MATCH_PARENT))
        setFrames(initialBefore, null)
    }

    fun setFrames(before: Bitmap, after: Bitmap?) {
        val afterChanged = currentAfter !== after
        val beforeChanged = currentBefore !== before
        currentBefore = before
        currentAfter = after
        surface.updateFrames(before, after, restart = afterChanged && after != null, invalidateBefore = beforeChanged && after == null)
    }
}

private class WaveSurface(
    context: Context,
    initialBefore: Bitmap,
    private val onFinished: () -> Unit,
) : View(context) {
    private var before: Bitmap = initialBefore
    private var after: Bitmap? = null
    private var progress = 0f
    private var animator: android.animation.ValueAnimator? = null
    private var finished = false
    private var radiusPx = 0f
    private var maxRadiusPx = 0f
    private var originX = 0f
    private var originY = 0f
    private var viewWidth = 0
    private var viewHeight = 0
    private var shader: RuntimeShader? = null
    private var shaderAttempted = false
    private var shaderBefore: BitmapShader? = null
    private var shaderAfter: BitmapShader? = null
    private var shaderBeforeBitmap: Bitmap? = null
    private var shaderAfterBitmap: Bitmap? = null
    private val bitmapPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val shaderPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val fallbackPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val ringPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val outerGlowPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val path = Path()
    private val srcRect = Rect()
    private val dstRect = RectF()

    init {
        setBackgroundColor(AndroidColor.TRANSPARENT)
        isFocusable = false
        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
    }

    fun updateFrames(newBefore: Bitmap, newAfter: Bitmap?, restart: Boolean, invalidateBefore: Boolean) {
        val beforeChanged = before !== newBefore
        val afterChanged = after !== newAfter
        before = newBefore
        after = newAfter
        if (beforeChanged || afterChanged) {
            shaderBefore = null
            shaderAfter = null
            shader = null
            shaderAttempted = false
        }
        if (restart && newAfter != null) {
            startWave()
        } else if (invalidateBefore || beforeChanged) {
            invalidate()
        }
    }

    private fun startWave() {
        animator?.cancel()
        finished = false
        progress = 0f
        if (!android.animation.ValueAnimator.areAnimatorsEnabled()) {
            progress = 1f
            radiusPx = maxRadiusPx
            invalidate()
            post { finishOnce() }
            return
        }
        animator = android.animation.ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 920L
            interpolator = android.view.animation.PathInterpolator(0.2f, 0.74f, 0.16f, 1f)
            addUpdateListener {
                progress = it.animatedValue as Float
                updateRadius()
                invalidate()
            }
            addListener(object : android.animation.AnimatorListenerAdapter() {
                override fun onAnimationEnd(animation: android.animation.Animator) {
                    progress = 1f
                    updateRadius()
                    invalidate()
                    post { finishOnce() }
                }
                override fun onAnimationCancel(animation: android.animation.Animator) {
                    // The owner is leaving; do not signal completion for a cancelled run.
                }
            })
        }
        animator?.start()
    }

    private fun finishOnce() {
        if (finished) return
        finished = true
        onFinished()
    }

    override fun onDetachedFromWindow() {
        animator?.cancel()
        animator = null
        super.onDetachedFromWindow()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        viewWidth = w
        viewHeight = h
        originX = w / 2f
        originY = h / 2f
        maxRadiusPx = (hypot(max(originX, w - originX).toDouble(), max(originY, h - originY).toDouble()) + 28f * resources.displayMetrics.density).toFloat()
        updateRadius()
        shaderBefore = null
        shaderAfter = null
        shader = null
        shaderAttempted = false
    }

    private fun updateRadius() {
        radiusPx = maxRadiusPx * progress.coerceIn(0f, 1f)
    }

    override fun onDraw(canvas: Canvas) {
        if (viewWidth <= 0 || viewHeight <= 0) return
        dstRect.set(0f, 0f, viewWidth.toFloat(), viewHeight.toFloat())
        val next = after
        if (next == null || progress <= 0.001f) {
            drawBitmapFull(canvas, before, bitmapPaint)
            return
        }
        if (progress >= 0.999f) {
            drawBitmapFull(canvas, next, bitmapPaint)
            return
        }
        val activeShader = ensureShader(next)
        if (activeShader != null) {
            updateShaderUniforms(activeShader)
            shaderPaint.shader = activeShader
            canvas.drawRect(dstRect, shaderPaint)
        } else {
            drawFallback(canvas, next)
        }
    }

    private fun drawBitmapFull(canvas: Canvas, bitmap: Bitmap, paint: Paint) {
        srcRect.set(0, 0, bitmap.width, bitmap.height)
        canvas.drawBitmap(bitmap, srcRect, dstRect, paint)
    }

    private fun ensureShader(next: Bitmap): RuntimeShader? {
        if (!shaderAttempted) {
            shaderAttempted = true
            shader = try {
                val runtime = RuntimeShader(WAVE_SHADER)
                val b = BitmapShader(before, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).also {
                    it.setLocalMatrix(bitmapMatrix(before))
                }
                val a = BitmapShader(next, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).also {
                    it.setLocalMatrix(bitmapMatrix(next))
                }
                shaderBefore = b
                shaderAfter = a
                runtime.setInputShader("beforeImg", b)
                runtime.setInputShader("afterImg", a)
                runtime.setFloatUniform("resolution", viewWidth.toFloat(), viewHeight.toFloat())
                runtime
            } catch (_: Throwable) {
                null
            }
        } else if (shader != null && (shaderBeforeBitmap !== before || shaderAfterBitmap !== next)) {
            try {
                val runtime = shader!!
                val b = BitmapShader(before, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).also { it.setLocalMatrix(bitmapMatrix(before)) }
                val a = BitmapShader(next, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).also { it.setLocalMatrix(bitmapMatrix(next)) }
                shaderBefore = b
                shaderAfter = a
                runtime.setInputShader("beforeImg", b)
                runtime.setInputShader("afterImg", a)
            } catch (_: Throwable) {
                shader = null
            }
        }
        if (shader != null) {
            shaderBeforeBitmap = before
            shaderAfterBitmap = next
        }
        return shader
    }

    private fun bitmapMatrix(bitmap: Bitmap): Matrix = Matrix().apply {
        setScale(viewWidth.toFloat() / bitmap.width.toFloat(), viewHeight.toFloat() / bitmap.height.toFloat())
    }

    private fun updateShaderUniforms(runtime: RuntimeShader) {
        runtime.setFloatUniform("origin", originX, originY)
        runtime.setFloatUniform("resolution", viewWidth.toFloat(), viewHeight.toFloat())
        runtime.setFloatUniform("radius", max(radiusPx, 0.1f))
        runtime.setFloatUniform("progress", progress.coerceIn(0f, 1f))
        runtime.setFloatUniform("waveWidth", max(viewWidth, viewHeight) * 0.145f)
    }

    private fun drawFallback(canvas: Canvas, next: Bitmap) {
        drawBitmapFull(canvas, before, bitmapPaint)
        val r = radiusPx.coerceAtLeast(0.1f)
        val waveWidth = max(viewWidth, viewHeight) * 0.145f
        path.reset()
        path.addCircle(originX, originY, r, Path.Direction.CW)
        val save = canvas.save()
        canvas.clipPath(path)
        drawBitmapFull(canvas, next, bitmapPaint)
        fallbackPaint.style = Paint.Style.FILL
        fallbackPaint.shader = null
        fallbackPaint.color = AndroidColor.argb((38f * (1f - progress)).toInt().coerceIn(0, 255), 10, 108, 255)
        canvas.drawCircle(originX, originY, r, fallbackPaint)
        canvas.restoreToCount(save)
        outerGlowPaint.style = Paint.Style.STROKE
        outerGlowPaint.strokeWidth = 22f * resources.displayMetrics.density
        outerGlowPaint.color = AndroidColor.argb(48, 90, 169, 255)
        canvas.drawCircle(originX, originY, r + 8f * resources.displayMetrics.density, outerGlowPaint)
        ringPaint.style = Paint.Style.STROKE
        ringPaint.strokeWidth = 3f * resources.displayMetrics.density
        ringPaint.color = AndroidColor.argb(215, 214, 233, 255)
        canvas.drawCircle(originX, originY, r, ringPaint)
        if (waveWidth > 0f) {
            ringPaint.strokeWidth = waveWidth * 0.55f
            ringPaint.shader = RadialGradient(
                originX, originY, max(r, 1f),
                intArrayOf(AndroidColor.TRANSPARENT, AndroidColor.argb(46, 10, 108, 255), AndroidColor.argb(88, 90, 169, 255), AndroidColor.TRANSPARENT),
                floatArrayOf(0f, 0.72f, 0.93f, 1f),
                Shader.TileMode.CLAMP,
            )
            canvas.drawCircle(originX, originY, r * 0.82f, ringPaint)
            ringPaint.shader = null
        }
    }

    companion object {
        // Liquid blue glass wave. The wavefront bends incoming pixels, splits colour slightly,
        // and lays a soft blue glass film + crisp specular rim over the new page.
        private const val WAVE_SHADER = """
uniform shader beforeImg;
uniform shader afterImg;
uniform float2 origin;
uniform float2 resolution;
uniform float radius;
uniform float progress;
uniform float waveWidth;

half4 main(float2 coord) {
    float2 d = coord - origin;
    float dist = length(d);
    float2 dir = d / max(dist, 0.001);
    float delta = dist - radius;
    float q = delta / max(waveWidth, 1.0);
    float band = exp(-q * q * 2.6);
    float bend = band * waveWidth * 0.27 * (1.0 - 0.55 * progress);
    float2 samplePos = coord - dir * bend;
    float2 dispersion = dir * (band * 5.5);
    half4 cR = afterImg.eval(samplePos + dispersion);
    half4 cG = afterImg.eval(samplePos);
    half4 cB = afterImg.eval(samplePos - dispersion);
    half4 insideColor = half4(cR.r, cG.g, cB.b, cG.a);
    half3 tint = half3(0.039, 0.361, 1.0);
    float film = clamp(band * (0.22 + 0.10 * (1.0 - progress)), 0.0, 1.0);
    insideColor.rgb = mix(insideColor.rgb, tint, half(film));
    float rq = (delta + 2.5) / 3.6;
    float rim = exp(-rq * rq);
    float sq = (delta + 5.0) / 11.0;
    float soft = exp(-sq * sq);
    float rimAmount = clamp(rim * 0.56 + soft * 0.13, 0.0, 1.0);
    insideColor.rgb = mix(insideColor.rgb, half3(0.78, 0.91, 1.0), half(rimAmount));
    half4 oldColor = beforeImg.eval(coord);
    float ahead = (1.0 - smoothstep(radius, radius + 54.0, dist)) * smoothstep(radius - 2.0, radius + 1.5, dist);
    oldColor.rgb = mix(oldColor.rgb, tint, half(clamp(ahead * 0.22, 0.0, 1.0)));
    float inside = 1.0 - smoothstep(radius - 1.5, radius + 1.5, dist);
    return mix(oldColor, insideColor, half(clamp(inside, 0.0, 1.0)));
}
"""
    }
}
