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
import android.graphics.Rect
import android.graphics.RadialGradient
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
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import kotlin.coroutines.resume
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.roundToInt
import kotlinx.coroutines.suspendCancellableCoroutine

// The primary action button lives in LiquidActionButton.kt; this file owns the full-screen
// success wave and the window-capture helpers both animations share.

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
fun LiquidSweepOverlay(before: Bitmap, after: Bitmap?, onFinished: () -> Unit, origin: Offset? = null) {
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
                    LiquidWaveView(context, before, origin) { latestFinished.value() }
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
    origin: Offset?,
    private val onFinished: () -> Unit,
) : FrameLayout(context) {
    private val surface = WaveSurface(context, initialBefore, origin, onFinished)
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
    private val requestedOrigin: Offset?,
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
    private var shaderFrostBefore: BitmapShader? = null
    private var shaderFrostAfter: BitmapShader? = null
    private var shaderBeforeBitmap: Bitmap? = null
    private var shaderAfterBitmap: Bitmap? = null
    private var frostedBefore: Bitmap? = null
    private var frostedAfter: Bitmap? = null
    private val bitmapPaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val shaderPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val fallbackPaint = Paint(Paint.ANTI_ALIAS_FLAG)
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
            shaderFrostBefore = null
            shaderFrostAfter = null
            shader = null
            shaderAttempted = false
        }
        if (beforeChanged) {
            frostedBefore?.recycle()
            frostedBefore = null
        }
        if (afterChanged) {
            frostedAfter?.recycle()
            frostedAfter = null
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
            duration = 1_040L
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
        originX = requestedOrigin?.x?.coerceIn(0f, w.toFloat()) ?: (w / 2f)
        originY = requestedOrigin?.y?.coerceIn(0f, h.toFloat()) ?: (h / 2f)
        maxRadiusPx = (hypot(max(originX, w - originX).toDouble(), max(originY, h - originY).toDouble()) + 28f * resources.displayMetrics.density).toFloat()
        updateRadius()
        shaderBefore = null
        shaderAfter = null
        shaderFrostBefore = null
        shaderFrostAfter = null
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
                val frostBefore = frostedBefore ?: makeFrosted(before)?.also { frostedBefore = it }
                val frostAfter = frostedAfter ?: makeFrosted(next)?.also { frostedAfter = it }
                val fb = frostBefore?.let { bitmap ->
                    BitmapShader(bitmap, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).also { it.setLocalMatrix(bitmapMatrix(bitmap)) }
                } ?: b
                val fa = frostAfter?.let { bitmap ->
                    BitmapShader(bitmap, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).also { it.setLocalMatrix(bitmapMatrix(bitmap)) }
                } ?: a
                shaderBefore = b
                shaderAfter = a
                shaderFrostBefore = fb
                shaderFrostAfter = fa
                runtime.setInputShader("beforeImg", b)
                runtime.setInputShader("afterImg", a)
                runtime.setInputShader("frostBefore", fb)
                runtime.setInputShader("frostAfter", fa)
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
                val frostBefore = frostedBefore ?: makeFrosted(before)?.also { frostedBefore = it }
                val frostAfter = frostedAfter ?: makeFrosted(next)?.also { frostedAfter = it }
                val fb = frostBefore?.let { bitmap ->
                    BitmapShader(bitmap, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).also { it.setLocalMatrix(bitmapMatrix(bitmap)) }
                } ?: b
                val fa = frostAfter?.let { bitmap ->
                    BitmapShader(bitmap, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).also { it.setLocalMatrix(bitmapMatrix(bitmap)) }
                } ?: a
                shaderBefore = b
                shaderAfter = a
                shaderFrostBefore = fb
                shaderFrostAfter = fa
                runtime.setInputShader("beforeImg", b)
                runtime.setInputShader("afterImg", a)
                runtime.setInputShader("frostBefore", fb)
                runtime.setInputShader("frostAfter", fa)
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

    /** A progressive pyramid blur: the band blurs the page behind it like frosted liquid glass. */
    private fun makeFrosted(source: Bitmap): Bitmap? {
        return try {
            val levels = ArrayList<Bitmap>()
            var current = source
            var w = source.width
            var h = source.height
            val minW = max(1, source.width / 16)
            while (w / 2 >= minW && h / 2 >= 1) {
                val nextW = max(1, w / 2)
                val nextH = max(1, h / 2)
                val next = Bitmap.createScaledBitmap(current, nextW, nextH, true)
                levels.add(next)
                current = next
                w = nextW
                h = nextH
            }
            var out = current
            for (i in levels.lastIndex - 1 downTo 0) {
                val target = levels[i]
                val dst = Bitmap.createBitmap(target.width, target.height, Bitmap.Config.ARGB_8888)
                val canvas = Canvas(dst)
                canvas.drawBitmap(out, null, RectF(0f, 0f, dst.width.toFloat(), dst.height.toFloat()), bitmapPaint)
                if (out !== source && out !== target) out.recycle()
                out = dst
            }
            val result = Bitmap.createBitmap(source.width, source.height, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(result)
            canvas.drawBitmap(out, null, RectF(0f, 0f, result.width.toFloat(), result.height.toFloat()), bitmapPaint)
            if (out !== source) out.recycle()
            for (level in levels) {
                if (level !== out) level.recycle()
            }
            result
        } catch (_: Throwable) {
            null
        }
    }

    private fun bitmapMatrix(bitmap: Bitmap): Matrix = Matrix().apply {
        setScale(viewWidth.toFloat() / bitmap.width.toFloat(), viewHeight.toFloat() / bitmap.height.toFloat())
    }

    private fun updateShaderUniforms(runtime: RuntimeShader) {
        runtime.setFloatUniform("origin", originX, originY)
        runtime.setFloatUniform("resolution", viewWidth.toFloat(), viewHeight.toFloat())
        runtime.setFloatUniform("radius", max(radiusPx, 0.1f))
        runtime.setFloatUniform("progress", progress.coerceIn(0f, 1f))
        runtime.setFloatUniform("waveWidth", max(160f, max(viewWidth, viewHeight) * 0.215f))
        val density = resources.displayMetrics.density
        if (requestedOrigin != null) {
            runtime.setFloatUniform("underHalf", 70f * density, 32f * density)
        } else {
            runtime.setFloatUniform("underHalf", 0f, 0f)
        }
    }

    private fun drawFallback(canvas: Canvas, next: Bitmap) {
        drawBitmapFull(canvas, before, bitmapPaint)
        val r = radiusPx.coerceAtLeast(0.1f)
        path.reset()
        path.addCircle(originX, originY, r, Path.Direction.CW)
        val save = canvas.save()
        canvas.clipPath(path)
        drawBitmapFull(canvas, next, bitmapPaint)
        canvas.restoreToCount(save)

        fun fade(a: Float, b: Float, v: Float): Float {
            val t = ((v - a) / (b - a)).coerceIn(0f, 1f)
            return t * t * (3f - 2f * t)
        }
        val env = fade(0f, 0.06f, progress) * (1f - fade(0.84f, 1f, progress))
        if (env <= 0.001f) return
        val wakeW = max(160f, max(viewWidth, viewHeight) * 0.215f)
        val gradRadius = r + wakeW * 0.36f
        val positions = ArrayList<Float>()
        val colors = ArrayList<Int>()
        fun addStop(q: Float, alpha: Float, red: Int, green: Int, blue: Int) {
            val radiusAt = r - q * wakeW
            if (radiusAt <= 0f || radiusAt >= gradRadius) return
            val pos = radiusAt / gradRadius
            val color = AndroidColor.argb((alpha.coerceIn(0f, 1f) * 255f).roundToInt(), red, green, blue)
            if (positions.isNotEmpty() && pos <= positions.last()) {
                colors[colors.lastIndex] = color
            } else {
                positions.add(pos)
                colors.add(color)
            }
        }
        addStop(1.25f, 0f, 11, 63, 184)
        addStop(0.95f, 0.03f * env, 11, 63, 184)
        addStop(0.70f, 0.09f * env, 14, 84, 224)
        addStop(0.50f, 0.16f * env, 18, 100, 246)
        addStop(0.36f, 0.26f * env, 10, 108, 255)
        addStop(0.25f, 0.37f * env, 38, 128, 255)
        addStop(0.16f, 0.39f * env, 60, 148, 255)
        addStop(0.10f, 0.30f * env, 90, 169, 255)
        addStop(0.04f, 0.18f * env, 160, 200, 255)
        addStop(0.0f, 0.08f * env, 214, 233, 255)
        addStop(-0.045f, 0.64f * env, 204, 230, 255)
        addStop(-0.12f, 0.04f * env, 11, 63, 184)
        addStop(-0.36f, 0f, 11, 63, 184)
        if (positions.isEmpty() || positions.first() > 0.0001f) {
            positions.add(0, 0f)
            colors.add(0, AndroidColor.TRANSPARENT)
        }
        if (positions.last() < 0.9999f) {
            positions.add(1f)
            colors.add(AndroidColor.TRANSPARENT)
        }
        fallbackPaint.shader = RadialGradient(
            originX,
            originY,
            gradRadius,
            colors.toIntArray(),
            positions.toFloatArray(),
            Shader.TileMode.CLAMP,
        )
        canvas.drawCircle(originX, originY, gradRadius, fallbackPaint)

        // A filled action button stays in front of the ring, never tinted or warped by it.
        if (requestedOrigin != null) {
            val density = resources.displayMetrics.density
            val halfW = 70f * density
            val halfH = 32f * density
            path.reset()
            path.addRoundRect(
                RectF(originX - halfW, originY - halfH, originX + halfW, originY + halfH),
                halfH,
                halfH,
                Path.Direction.CW,
            )
            val keepSave = canvas.save()
            canvas.clipPath(path)
            drawBitmapFull(canvas, next, bitmapPaint)
            canvas.restoreToCount(keepSave)
        }
    }

    companion object {
        // A broad four-blue liquid wake opens from under the action button: a pale expanding crest,
        // a soft trailing blue band, a light haze ahead, and frosted refraction near the front.
private const val WAVE_SHADER = """
uniform shader beforeImg;
uniform shader afterImg;
uniform shader frostBefore;
uniform shader frostAfter;
uniform float2 origin;
uniform float2 resolution;
uniform float radius;
uniform float progress;
uniform float waveWidth;
uniform float2 underHalf;

half4 main(float2 coord) {
    float2 d = coord - origin;
    float dist = length(d);
    float2 dir = d / max(dist, 0.001);
    float2 tangent = float2(-dir.y, dir.x);
    float delta = dist - radius;
    float wakeW = max(waveWidth, 1.0);
    float phase = progress * 4.2;
    float uneven = 1.0 + 0.14 * sin(dir.x * 3.0 + dir.y * 5.0 + phase) + 0.07 * sin(dir.y * 7.0 - dir.x * 4.0 - phase * 0.7);
    uneven = clamp(uneven, 0.72, 1.32);
    float s = delta / (wakeW * uneven);
    float lensQ = (s + 0.10) / 0.28;
    float lens = exp(-lensQ * lensQ);
    float bend = lens * wakeW * 0.032;
    float spread = lens * wakeW * 0.018;
    float2 basePos = coord - dir * bend;
    float inside = 1.0 - smoothstep(radius - 1.5, radius + 1.5, dist);
    half4 sharp;
    half4 frosted;
    if (inside > 0.5) {
        sharp = afterImg.eval(coord);
        frosted = frostAfter.eval(basePos) * half(0.36) + frostAfter.eval(basePos + tangent * spread) * half(0.32) + frostAfter.eval(basePos - tangent * spread) * half(0.32);
    } else {
        sharp = beforeImg.eval(coord);
        frosted = frostBefore.eval(basePos) * half(0.36) + frostBefore.eval(basePos + tangent * spread) * half(0.32) + frostBefore.eval(basePos - tangent * spread) * half(0.32);
    }
    float env = smoothstep(0.0, 0.06, progress) * (1.0 - smoothstep(0.84, 1.0, progress));
    float q = clamp(-s, 0.0, 1.4);
    float frostBand = smoothstep(-0.01, 0.065, q) * (1.0 - smoothstep(0.72, 1.06, q));
    half4 base = mix(sharp, frosted, half(clamp(frostBand * env, 0.0, 1.0) * 0.95));
    half4 color = half4(base.rgb, 1.0);

    float keep = 0.0;
    if (underHalf.x > 0.5) {
        float fw = max(16.0, resolution.y * 0.006);
        float rr = underHalf.y;
        float qx = abs(d.x) - (underHalf.x - rr);
        float qy = abs(d.y) - (underHalf.y - rr);
        float sd = length(max(float2(qx, qy), float2(0.0, 0.0))) + min(max(qx, qy), 0.0) - rr;
        keep = 1.0 - smoothstep(-fw, fw, sd);
    }

    half3 cDeep = half3(0.043, 0.247, 0.722);
    half3 cBlue = half3(0.039, 0.424, 1.0);
    half3 cLight = half3(0.353, 0.663, 1.0);
    half3 cPale = half3(0.839, 0.914, 1.0);
    half3 wakeCol = cDeep;
    if (q < 0.14) {
        wakeCol = mix(cPale, cLight, half(q / 0.14));
    } else if (q < 0.36) {
        wakeCol = mix(cLight, cBlue, half((q - 0.14) / 0.22));
    } else {
        wakeCol = mix(cBlue, cDeep, half(clamp((q - 0.36) / 0.60, 0.0, 1.0)));
    }
    float wakeA = smoothstep(0.0, 0.16, q) * (0.30 * exp(-max(q - 0.22, 0.0) * 2.5) + 0.085 * (1.0 - smoothstep(0.25, 1.0, q)));
    color.rgb = mix(color.rgb, wakeCol, half(wakeA * env));

    float ahead = max(delta, 0.0) / (wakeW * 0.24);
    float hazeGate = smoothstep(-2.0, 4.0, delta);
    float hazeA = 0.06 * exp(-ahead * ahead * 1.8) * hazeGate;
    color.rgb = mix(color.rgb, cDeep, half(hazeA * env));

    float lineW = max(10.0, resolution.y * 0.0075);
    float crestQ = delta / lineW;
    float crest = exp(-crestQ * crestQ);
    color.rgb = mix(color.rgb, half3(0.80, 0.90, 1.0), half(clamp(crest * 0.68 * env, 0.0, 0.72)));

    if (underHalf.x > 0.5) {
        half4 keepColor = mix(beforeImg.eval(coord), afterImg.eval(coord), half(inside));
        color.rgb = mix(color.rgb, keepColor.rgb, half(keep));
    }
    return color;
}
"""
    }
}
