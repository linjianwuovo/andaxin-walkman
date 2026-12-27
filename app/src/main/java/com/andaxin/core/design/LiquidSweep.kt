package com.andaxin.core.design

import android.animation.Animator
import android.animation.AnimatorListenerAdapter
import android.animation.ValueAnimator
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
import android.graphics.RectF
import android.graphics.RuntimeShader
import android.graphics.Shader
import android.graphics.drawable.ColorDrawable
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.Gravity
import android.view.PixelCopy
import android.view.View
import android.view.Window
import android.view.WindowManager
import android.view.animation.LinearInterpolator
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
import androidx.core.view.WindowCompat
import java.util.concurrent.Executors
import kotlin.coroutines.resume
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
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
 * Full-window liquid glass wave used after a successful dorm check-in. It is a direct port of the
 * official centre sweep on a light page (liquidglass.onemorethink.dev, sweep.js): a slow radial
 * refraction front with a narrow progressive blur, a translucent OKLab colour band, viewport-edge
 * rim light + hairline, and 89 dark particles. [sourceHeightPx] is the visible action button height
 * in window pixels (0 falls back to 48dp).
 */
@Composable
fun LiquidSweepOverlay(
    before: Bitmap,
    after: Bitmap?,
    onFinished: () -> Unit,
    origin: Offset? = null,
    sourceHeightPx: Float = 0f,
) {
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
                    LiquidWaveView(context, before, origin, sourceHeightPx) { latestFinished.value() }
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
    // Suppress the platform dialog enter/exit transition: a fading or scaling snapshot overlay
    // cross-dissolves with the live page and reads as a ghost double image before the sweep starts.
    window.setWindowAnimations(0)
    window.setBackgroundDrawable(ColorDrawable(AndroidColor.TRANSPARENT))
    window.clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
    window.setDimAmount(0f)
    window.addFlags(
        WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
            WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
            WindowManager.LayoutParams.FLAG_DRAWS_SYSTEM_BAR_BACKGROUNDS,
    )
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
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
        window.isStatusBarContrastEnforced = false
        window.isNavigationBarContrastEnforced = false
    }
    WindowCompat.setDecorFitsSystemWindows(window, false)
    window.setLayout(WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.MATCH_PARENT)
    // Keep the real system bars transparent with dark icons over our full-screen snapshot.
    // Without the light appearance flags this dialog window paints black bar backs over the page.
    WindowCompat.getInsetsController(window, window.decorView).apply {
        isAppearanceLightStatusBars = true
        isAppearanceLightNavigationBars = true
    }
}

private class LiquidWaveView(
    context: Context,
    initialBefore: Bitmap,
    origin: Offset?,
    sourceHeightPx: Float,
    private val onFinished: () -> Unit,
) : FrameLayout(context) {
    private val surface = WaveSurface(context, initialBefore, origin, sourceHeightPx, onFinished)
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

// ── Official centre-sweep constants (sweep.js defaultStyle('center') + lightStyle) ─────────────
private const val SWEEP_DURATION_S = 4.18f                 // .25 + max(3.43*.6, -.35+2.51, -.35+.96+3, 3.93)
private const val SWEEP_DURATION_MS = 4180L
private const val SWEEP_ANTICIPATION = 0.25f
private const val SWEEP_TRAVEL = 3.43f
private const val SWEEP_LINGER = -0.35f
private const val SWEEP_RIM_FADE = 2.51f
private const val SWEEP_HAIRLINE_LINGER = 0.96f
private const val SWEEP_HAIRLINE_FADE = 3.0f
private const val SWEEP_PULL = 14.4f
private const val SWEEP_INHALE = 33.6f
private const val SWEEP_SETTLE_START = 0.2f
private const val SWEEP_SETTLE_END = 0.55f
private const val SWEEP_RELEASE = 0.22f
private const val SWEEP_SWELL = 13.2f
private const val SWEEP_COVER_ZONE = 60f
private const val SWEEP_OVERSHOOT = 100f
private const val SWEEP_RIM_SOFTNESS = 205.8f
private const val SWEEP_STRENGTH = 0.36f                // .6 * LIGHT2.colour .6
private const val SWEEP_RIM_STRENGTH = 0.36f             // .6 * .6
private const val SWEEP_RIM_WIDTH = 14f
private const val SWEEP_RIM_UNEVEN = 1f
private const val SWEEP_RIM_PULSE = 0.6f
private const val SWEEP_HAIRLINE_WIDTH = 1.5f
private const val SWEEP_HAIRLINE_OPACITY = 0.54f         // .9 * .6
private const val SWEEP_HAIRLINE_WHITE = 0.95f
private const val SWEEP_AMPLITUDE = 20.4f
private const val SWEEP_LENS_WIDTH = 90f
private const val SWEEP_NEAR = 7f
private const val SWEEP_BLUR_AHEAD = 54f
private const val SWEEP_BLUR_BEHIND = 72f                // 144 * LIGHT2.trail .5
private const val SWEEP_LEAD = 78f
private const val SWEEP_TAIL = 180f
private const val SWEEP_PHONE_AREA = 393f * 852f
private const val SWEEP_PARTICLE_COUNT = 89
private const val SWEEP_PARTICLE_SIZE = 1.8f
private const val SWEEP_PARTICLE_LIFE = 3.93f
private const val SWEEP_PARTICLE_SPREAD = 0.64f

private fun sweepSmooth2(a: Float, b: Float, x: Float): Float {
    val t = ((x - a) / (b - a)).coerceIn(0f, 1f)
    return t * t * (3f - 2f * t)
}

// bezierEase from sweep.js:3849-3866 (24-step bisection on x, then cubic y).
private fun sweepBezierEase(x: Float, x1: Float, y1: Float, x2: Float, y2: Float): Float {
    fun b(s: Double, a: Double, c: Double): Double {
        val r = 1.0 - s
        return 3.0 * r * r * s * a + 3.0 * r * s * s * c + s * s * s
    }
    val xd = x.toDouble()
    if (xd <= 0.0) return 0f
    if (xd >= 1.0) return 1f
    var lo = 0.0
    var hi = 1.0
    repeat(24) {
        val mid = (lo + hi) * 0.5
        if (b(mid, x1.toDouble(), x2.toDouble()) < xd) lo = mid else hi = mid
    }
    return b((lo + hi) * 0.5, y1.toDouble(), y2.toDouble()).toFloat()
}

// ── Exact AGSL port of the official light-page centre wave shader ────────────────────────────
private const val WAVE_SHADER = """
uniform shader beforeSharp;
uniform shader afterSharp;
uniform shader beforeNear;
uniform shader afterNear;
uniform float2 uSize;            // logical size (W/k, H/k)
uniform float2 uOrigin;          // wave origin in logical units
uniform float uLogicalPerPx;     // 1 / (density * k)
uniform float uPxPerLogical;     // density * k, for sampling the captured bitmaps
uniform float uHold;             // start radius (startRadius)
uniform float uHairW;            // 1.5 / sqrt(k)
uniform float uTime;             // front.time (seconds)
uniform float uRadius;
uniform float uClearRadius;
uniform float uHairClearRadius;
uniform float uEnergy;
uniform float uSwell;
uniform float uGravity;
uniform float uGlow;
uniform float uRim;
uniform float uLaunched;
uniform float uCleared;
uniform float uLens;
uniform float3 uLump0;
uniform float3 uLump1;
uniform float3 uLump2;
uniform float3 uLump3;
uniform float3 uLump4;
uniform float3 uLump5;
uniform float3 uLump6;
uniform float3 uPal0;
uniform float3 uPal1;
uniform float3 uPal2;
uniform float3 uPal3;
uniform float3 uPal4;
uniform float3 uPal5;
uniform float3 uPal6;
uniform float3 uAhead;
uniform float3 uBehind;

const float PI = 3.14159265;

float3 sampleBeforeSharp(float2 p) {
    float2 q = clamp(p, float2(0.5, 0.5), uSize - float2(0.5, 0.5));
    half4 c = beforeSharp.eval(q * uPxPerLogical);
    return float3(c.r, c.g, c.b);
}
float3 sampleBeforeNear(float2 p) {
    float2 q = clamp(p, float2(0.5, 0.5), uSize - float2(0.5, 0.5));
    half4 c = beforeNear.eval(q * uPxPerLogical);
    return float3(c.r, c.g, c.b);
}
float3 sampleAfterSharp(float2 p) {
    float2 q = clamp(p, float2(0.5, 0.5), uSize - float2(0.5, 0.5));
    half4 c = afterSharp.eval(q * uPxPerLogical);
    return float3(c.r, c.g, c.b);
}
float3 sampleAfterNear(float2 p) {
    float2 q = clamp(p, float2(0.5, 0.5), uSize - float2(0.5, 0.5));
    half4 c = afterNear.eval(q * uPxPerLogical);
    return float3(c.r, c.g, c.b);
}

float dither(float2 p) {
    return fract(52.9829189 * fract(dot(p, float2(0.06711056, 0.00583715)))) - 0.5;
}

float3 palAt(int i) {
    if (i == 0) return uPal0;
    if (i == 1) return uPal1;
    if (i == 2) return uPal2;
    if (i == 3) return uPal3;
    if (i == 4) return uPal4;
    if (i == 5) return uPal5;
    return uPal6;
}

float3 paletteAt(float u) {
    float x = fract(u) * 7.0;
    int i = int(min(x, 6.0));
    float m = fract(x);
    m = m * m * (3.0 - 2.0 * m);
    if (i == 6) { return mix(uPal6, uPal0, m); }
    return mix(palAt(i), palAt(i + 1), m);
}

float3 oklabToSRGB(float3 c) {
    float l = c.x + 0.3963377774 * c.y + 0.2158037573 * c.z;
    float m = c.x - 0.1055613458 * c.y - 0.0638541728 * c.z;
    float s = c.x - 0.0894841775 * c.y - 1.2914855480 * c.z;
    l = l * l * l; m = m * m * m; s = s * s * s;
    float3 lin = clamp(float3(
        4.0767416621 * l - 3.3077115913 * m + 0.2309699292 * s,
        -1.2684380046 * l + 2.6097574011 * m - 0.3413193965 * s,
        -0.0041960863 * l - 0.7034186147 * m + 1.7076147010 * s), 0.0, 1.0);
    float3 lo = 12.92 * lin;
    float3 hi = 1.055 * pow(lin, float3(0.4166666666666667)) - 0.055;
    return mix(lo, hi, step(float3(0.0031308), lin));
}

float lumpTerm(float s, float P, float3 l) {
    float ds = s - l.x;
    ds -= P * floor(ds / P + 0.5);
    float k = ds / l.y;
    return l.z * exp(-k * k);
}

float rimThickness(float s, float P) {
    float t = 0.08;
    t += lumpTerm(s, P, uLump0);
    t += lumpTerm(s, P, uLump1);
    t += lumpTerm(s, P, uLump2);
    t += lumpTerm(s, P, uLump3);
    t += lumpTerm(s, P, uLump4);
    t += lumpTerm(s, P, uLump5);
    t += lumpTerm(s, P, uLump6);
    return t / 1.0498;
}

half4 opaque(float3 c) {
    return half4(c.r, c.g, c.b, 1.0);
}

half4 main(float2 coord) {
    float2 p = coord * uLogicalPerPx;
    float2 fc = float2(coord.x, uSize.y * uPxPerLogical - coord.y);

    // fieldAt(p), centre ring: raw = p - origin, tilt 0, spine 0, squash 1.
    float2 raw = p - uOrigin;
    float len = max(length(raw), 1e-3);
    float turn = atan(raw.y, raw.x);
    float bend = 0.62 * sin(2.0 * turn + uTime * 1.1) + 0.38 * sin(3.0 * turn - uTime * 1.5 + 1.7);
    float d = (len - uRadius) + uSwell * bend;
    float2 n = raw / len;
    float held = smoothstep(uHold * 0.9, uHold * 1.8, len);

    // waveLens: radial refraction + gather gravity pull.
    float2 s = p;
    if (uLens > 0.5) {
        float lu = d / (90.0 * (d > 0.0 ? 0.85 : 1.5));
        float lift = exp(-lu * lu);
        float r = max(length(raw), 1.0);
        float2 swollen = n * uEnergy * 20.4 * lift * held;
        float2 inward = raw / r;
        s = p - swollen + inward * uGravity * exp(-r / 900.0) * held;
    }

    // Progressive blur: uBlur = max(3.78, NEAR=7) = 7, uNear = 7, so only the near sigma is used.
    float bu = d / (d > 0.0 ? 54.0 : 72.0);
    float blurRadius = uEnergy * 7.0 * exp(-bu * bu) * held;
    float tn = clamp(blurRadius / 7.0, 0.0, 1.0);
    tn = tn * tn * (3.0 - 2.0 * tn);

    // Screen hand-over: ahead of the front (d>0) shows the pre-action page, behind shows the result.
    float cover = 1.0;
    if (uCleared < 0.5 && uLaunched > 0.5) cover = smoothstep(-60.0, 60.0, d);
    if (uCleared > 0.5) cover = 0.0;
    float afterW = 0.0;
    if (uLaunched > 0.5) afterW = 1.0 - cover;
    float3 col = mix(sampleBeforeSharp(s), sampleBeforeNear(s), tn);
    if (afterW > 0.0) {
        float3 afterCol = mix(sampleAfterSharp(s), sampleAfterNear(s), tn);
        col = mix(col, afterCol, afterW);
    }

    // ── waveBand colour ──
    float2 c = p - uSize * 0.5;
    float inset = max(min(uSize.x * 0.5 - abs(c.x), uSize.y * 0.5 - abs(c.y)), 0.0);
    bool nearEdge = uRim > 0.0 && inset < max(14.0 * 2.2 * (1.0 + 1.9 * 1.0), uHairW * 0.5 + 0.75);
    if (uGlow <= 0.0 && !nearEdge) {
        return opaque(col + dither(fc) / 255.0);
    }
    float lobes = 0.5 + 0.5 * sin(2.0 * turn + uTime * 1.4) * cos(turn - uTime * 0.7 + 1.2);
    float bandA = 0.0;
    if (uGlow > 0.0 && d < 78.0) {
        if (d >= 0.0) {
            float k = 1.0 - d / 78.0;
            bandA = k * k * k * (k * (k * 6.0 - 15.0) + 10.0);
        } else {
            bandA = pow(1.0 - clamp(-d / (180.0 * mix(0.6, 1.3, lobes)), 0.0, 1.0), 2.3);
        }
        bandA *= uGlow * 0.36 * mix(0.6, 1.0, exp(-inset / 140.0)) * held;
    }
    float aroundA = atan(c.y / uSize.y, c.x / uSize.x);
    float rimA = 0.0;
    float hairA = 0.0;
    float shimmer = 0.5;
    if (nearEdge) {
        // perimeterAt(c, uSize/2, cornerRadius=0)
        float ex = uSize.x * 0.5;
        float ey = uSize.y * 0.5;
        float P = 4.0 * (ex + ey);
        float ax = abs(c.x);
        float ay = abs(c.y);
        bool sideHit = (ex - ax) < (ey - ay);
        float perim;
        if (sideHit) {
            perim = c.x >= 0.0 ? ex + (c.y + ey) : 3.0 * ex + 2.0 * ey + (ey - c.y);
        } else {
            perim = c.y < 0.0 ? (c.x >= 0.0 ? c.x : P + c.x) : ex + 2.0 * ey + (ex - c.x);
        }
        float thickness = rimThickness(perim, P);
        float hk = inset / (14.0 * thickness);
        float hug = exp(-hk * hk);
        float reached = 1.0 - smoothstep(-78.0 * 0.7, 78.0 * 0.5, d);
        float kept = smoothstep(-205.8, 205.8, d + (uRadius - uClearRadius));
        shimmer = 0.5 + 0.5 * sin(uTime * 3.4 - perim / P * 4.0 * PI);
        rimA = hug * reached * kept * uRim * mix(1.0, 0.7 + 0.3 * shimmer, 0.6);
        if (uHairW > 0.0) {
            float line = 1.0 - smoothstep(uHairW * 0.5, uHairW * 0.5 + 0.75, inset);
            float hairKept = smoothstep(-205.8, 205.8, d + (uRadius - uHairClearRadius));
            hairA = line * reached * hairKept * uRim * 0.54
                * mix(0.5, 1.0, smoothstep(0.1, 1.5, thickness))
                * mix(1.0, 0.55 + 0.45 * shimmer, 0.6);
        }
    }
    float a = 1.0 - (1.0 - bandA) * (1.0 - rimA);
    float total = 1.0 - (1.0 - a) * (1.0 - hairA);
    if (total <= 0.0005) {
        return opaque(col + dither(fc) / 255.0);
    }
    float flow = 0.62 + turn / (2.0 * PI) + uTime * 0.13 + d * 0.0015;
    float3 lab = paletteAt(flow);
    lab = mix(lab, uAhead, 0.5 * exp(-pow(abs((d - 30.0) / 50.0), 2.0)));
    lab = mix(lab, uBehind, 0.5 * exp(-pow(abs((d + 84.0) / 72.0), 2.0)));
    lab = float3(lab.x, lab.y * 1.22, lab.z * 1.22);
    float3 rimLab = paletteAt(aroundA / (2.0 * PI) + uTime * (0.12 + 0.25 * 0.6) + inset * 0.0012);
    rimLab = float3(rimLab.x, rimLab.y * 1.1, rimLab.z * 1.1);
    lab = mix(lab, rimLab, rimA / (rimA + bandA + 1e-4));
    float3 rgb = oklabToSRGB(lab);
    if (hairA > 0.0) {
        float3 hair = mix(oklabToSRGB(rimLab), float3(0.05, 0.05, 0.05), 0.95 * (0.5 + 0.5 * shimmer));
        rgb = (rgb * a * (1.0 - hairA) + hair * hairA) / total;
    }
    float noise = dither(fc) * 2.0 / 255.0;
    float over = clamp(total + noise, 0.0, 1.0);
    float3 finalRgb = col * (1.0 - over) + clamp(rgb + noise, float3(0.0, 0.0, 0.0), float3(1.0, 1.0, 1.0)) * over;
    return opaque(finalRgb);
}
"""

private class WaveSurface(
    context: Context,
    initialBefore: Bitmap,
    private val requestedOrigin: Offset?,
    private val requestedSourceHeight: Float,
    private val onFinished: () -> Unit,
) : View(context) {
    private class Particle(
        val heading: Float,
        val pace: Float,
        val drift: Float,
        val sway: Float,
        val swayRate: Float,
        val twinkleRate: Float,
        val phase: Float,
        val life: Float,
        val size: Float,
        val brightness: Float,
    )

    private class Front {
        var radius = 0f
        var energy = 0f
        var swell = 0f
        var gravity = 0f
        var glow = 0f
        var clearRadius = 0f
        var hairClearRadius = 0f
        var rim = 0f
        var time = 0f
        var flying = 0f
        var launched = false
        var hasCleared = false
    }

    private var before: Bitmap = initialBefore
    private var after: Bitmap? = null
    private val front = Front()
    private var progress = 0f
    private var started = false
    private var finished = false
    private var detached = false
    private var cancelling = false
    private var animator: ValueAnimator? = null
    private val mainHandler = Handler(Looper.getMainLooper())
    // Two threads: the before and after near-blurs are independent once the after snapshot lands,
    // so the sweep must not wait for the before blur to drain before the after blur can start.
    private val blurExecutor = Executors.newFixedThreadPool(2) { r ->
        Thread(r, "andaxin-sweep-blur").apply { isDaemon = true }
    }

    // Near-blur bitmaps (official 7pt Gaussian after area downsample), owned by this view.
    private var nearBefore: Bitmap? = null
    private var nearAfter: Bitmap? = null
    private var beforeNearReady = false
    private var afterNearReady = false
    private var beforeGen = 0
    private var afterGen = 0

    // View geometry in logical units.
    private var viewWidth = 0
    private var viewHeight = 0
    private var density = 1f
    private var geomK = 1f
    private var logicalWidth = 1f
    private var logicalHeight = 1f
    private var pxPerLogical = 1f
    private var logicalPerPx = 1f
    private var originLogicalX = 0f
    private var originLogicalY = 0f
    private var startRadius = 0f
    private var reach = 0f
    private var crossed = 0f
    private var keptHalfDiagonalPx = 0f
    private var hairlines: List<Particle> = emptyList()

    private var shader: RuntimeShader? = null
    private var shaderAttempted = false
    private var shaderBeforeSharp: BitmapShader? = null
    private var shaderAfterSharp: BitmapShader? = null
    private var shaderBeforeNear: BitmapShader? = null
    private var shaderAfterNear: BitmapShader? = null

    private val shaderPaint = Paint().apply {
        isAntiAlias = true
        isFilterBitmap = true
        isDither = false
    }
    private val bitmapPaint = Paint().apply {
        isAntiAlias = false
        isFilterBitmap = false
        isDither = false
    }
    private val dotPaint = Paint().apply {
        isAntiAlias = true
        color = AndroidColor.rgb(13, 13, 13)
        style = Paint.Style.FILL
    }
    private val maskPath = Path()
    private val maskRect = RectF()
    private val dstRect = RectF()

    init {
        setBackgroundColor(AndroidColor.TRANSPARENT)
        isFocusable = false
        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
        if (viewWidth > 0 && viewHeight > 0) prepareNearBefore()
    }

    fun updateFrames(newBefore: Bitmap, newAfter: Bitmap?, restart: Boolean, invalidateBefore: Boolean) {
        val beforeChanged = newBefore !== before
        val afterChanged = newAfter !== after
        if (beforeChanged) {
            before = newBefore
            prepareNearBefore()
        }
        if (afterChanged) {
            after = newAfter
            if (newAfter != null) {
                restartWave()
                prepareNearAfter()
            } else {
                restartWave()
                afterGen++
                afterNearReady = false
                dropShader()
                nearAfter?.recycle()
                nearAfter = null
            }
        } else if (restart && newAfter != null) {
            restartWave()
            if (nearAfter == null) prepareNearAfter()
        }
        if (invalidateBefore && after == null) invalidate()
        maybeStartAnimation()
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        if (w <= 0 || h <= 0) return
        viewWidth = w
        viewHeight = h
        updateGeometry()
        dropShader()
        nearBefore?.recycle()
        nearBefore = null
        beforeNearReady = false
        nearAfter?.recycle()
        nearAfter = null
        afterNearReady = false
        hairlines = makeParticles(geomK)
        if (after != null) restartWave()
        prepareNearBefore()
        if (after != null) prepareNearAfter()
        invalidate()
    }

    private fun updateGeometry() {
        density = resources.displayMetrics.density.coerceAtLeast(0.1f)
        val wDp = viewWidth / density
        val hDp = viewHeight / density
        geomK = sqrt(wDp * hDp / SWEEP_PHONE_AREA).coerceIn(0.6f, 2.2f)
        logicalWidth = wDp / geomK
        logicalHeight = hDp / geomK
        pxPerLogical = viewWidth / logicalWidth
        logicalPerPx = logicalWidth / viewWidth
        val originPxX = requestedOrigin?.x?.coerceIn(0f, viewWidth.toFloat()) ?: (viewWidth * 0.5f)
        val originPxY = requestedOrigin?.y?.coerceIn(0f, viewHeight.toFloat()) ?: (viewHeight * 0.5f)
        originLogicalX = originPxX * logicalPerPx
        originLogicalY = originPxY * logicalPerPx
        val visibleHeightPx = if (requestedSourceHeight > 0f) requestedSourceHeight else 48f * density
        startRadius = (visibleHeightPx * 0.5f) * logicalPerPx
        val maxX = max(originLogicalX, logicalWidth - originLogicalX)
        val maxY = max(originLogicalY, logicalHeight - originLogicalY)
        reach = hypot(maxX, maxY)
        crossed = reach + (SWEEP_SWELL + SWEEP_COVER_ZONE)
        // Official keptFade uses the kept button rect's half-diagonal (sweep.js:5563).
        keptHalfDiagonalPx = KEPT_BUTTON_HALF_DIAGONAL_DP * density
        dstRect.set(0f, 0f, viewWidth.toFloat(), viewHeight.toFloat())
        // Covers the whole swollen success pill and its shadow; bottom stays above the sheet edge.
        val halfW = 78f * density
        val halfH = 42f * density
        maskRect.set(originPxX - halfW, originPxY - halfH, originPxX + halfW, originPxY + halfH)
        maskPath.reset()
        maskPath.addRoundRect(maskRect, halfH, halfH, Path.Direction.CW)
    }

    // makeParticles(style) from sweep.js:4017-4045, fields used by the launched ring particles.
    private fun makeParticles(k: Float): List<Particle> {
        val out = ArrayList<Particle>(SWEEP_PARTICLE_COUNT)
        val baseSize = SWEEP_PARTICLE_SIZE / sqrt(k)
        for (index in 0 until SWEEP_PARTICLE_COUNT) {
            val i = index + 1
            fun scatter(step: Double): Double = (i * step) % 1.0
            val small = scatter(0.5497004779)
            val heading = scatter(0.7548776662) * 2.0 * Math.PI
            val pace = 0.35 + 0.72 * sqrt(scatter(0.8191725134))
            val drift = 15.0 + 50.0 * scatter(0.6710436067)
            val sway = 3.0 + 11.0 * scatter(0.4142135624)
            val swayRate = 2.5 + 3.5 * scatter(0.7320508076)
            val twinkleRate = 8.0 + 12.0 * scatter(0.2360679775)
            val phase = scatter(0.6180339887) * 2.0 * Math.PI
            val life = SWEEP_PARTICLE_LIFE * (0.4 + 0.6 * scatter(0.6457513111))
            val size = baseSize * (0.55 + 0.45 * small * small)
            val brightness = 0.3 + 0.7 * scatter(0.6055512755)
            out.add(
                Particle(
                    heading = heading.toFloat(),
                    pace = pace.toFloat(),
                    drift = drift.toFloat(),
                    sway = sway.toFloat(),
                    swayRate = swayRate.toFloat(),
                    twinkleRate = twinkleRate.toFloat(),
                    phase = phase.toFloat(),
                    life = life.toFloat(),
                    size = size.toFloat(),
                    brightness = brightness.toFloat(),
                )
            )
        }
        return out
    }

    private fun prepareNearBefore() {
        if (viewWidth <= 0 || viewHeight <= 0) return
        val gen = ++beforeGen
        val source = before
        val w = viewWidth
        val h = viewHeight
        val scale = pxPerLogical
        beforeNearReady = false
        try {
            blurExecutor.execute {
                val blurred = SweepBlur.makeNear(source, w, h, scale)
                mainHandler.post {
                    if (detached || gen != beforeGen) {
                        blurred?.recycle()
                        return@post
                    }
                    dropShader()
                    if (nearBefore !== blurred) nearBefore?.recycle()
                    nearBefore = blurred
                    beforeNearReady = true
                    invalidate()
                    maybeStartAnimation()
                }
            }
        } catch (_: Throwable) {
            beforeNearReady = true
            invalidate()
            maybeStartAnimation()
        }
    }

    private fun prepareNearAfter() {
        val source = after ?: return
        if (viewWidth <= 0 || viewHeight <= 0) return
        val gen = ++afterGen
        val w = viewWidth
        val h = viewHeight
        val scale = pxPerLogical
        afterNearReady = false
        try {
            blurExecutor.execute {
                val blurred = SweepBlur.makeNear(source, w, h, scale)
                mainHandler.post {
                    if (detached || gen != afterGen) {
                        blurred?.recycle()
                        return@post
                    }
                    dropShader()
                    if (nearAfter !== blurred) nearAfter?.recycle()
                    nearAfter = blurred
                    afterNearReady = true
                    invalidate()
                    maybeStartAnimation()
                }
            }
        } catch (_: Throwable) {
            afterNearReady = true
            invalidate()
            maybeStartAnimation()
        }
    }

    private fun restartWave() {
        cancelling = true
        animator?.cancel()
        cancelling = false
        animator = null
        started = false
        finished = false
        progress = 0f
        invalidate()
    }

    private fun maybeStartAnimation() {
        if (detached || started || after == null || viewWidth <= 0 || viewHeight <= 0) return
        if (!beforeNearReady || !afterNearReady) return
        dropShader()
        val animation = ValueAnimator.ofFloat(0f, 1f)
        animation.duration = SWEEP_DURATION_MS
        animation.interpolator = LinearInterpolator()
        animation.addUpdateListener { a ->
            if (a !== animator) return@addUpdateListener
            progress = (a.animatedValue as Float).coerceIn(0f, 1f)
            invalidate()
        }
        animation.addListener(object : AnimatorListenerAdapter() {
            override fun onAnimationEnd(animation: Animator) {
                if (detached || cancelling || animator !== animation) return
                progress = 1f
                invalidate()
                if (!finished) {
                    finished = true
                    onFinished()
                }
            }
        })
        started = true
        animator = animation
        animation.start()
    }

    private fun computeFront(progressValue: Float) {
        val p = progressValue.coerceIn(0f, 1f)
        val dur = SWEEP_DURATION_S
        val t = p * dur
        val since = t - SWEEP_ANTICIPATION
        val gathered = sweepSmooth2(0f, max(SWEEP_ANTICIPATION, 1e-3f), t)
        val x = (since / SWEEP_TRAVEL).coerceIn(0f, 1f)
        val moved = sweepBezierEase(x, 0.22f, 1f, 0.36f, 1f)
        val settling = 1f - sweepSmooth2(SWEEP_SETTLE_START, SWEEP_SETTLE_END, x)
        val launchRadius = startRadius
        val radius = if (since < 0f) {
            launchRadius + SWEEP_INHALE * (1f - gathered)
        } else {
            launchRadius + (crossed + SWEEP_OVERSHOOT - launchRadius) * moved
        }
        val clearStart = startRadius - SWEEP_RIM_SOFTNESS
        val clearEnd = reach + (SWEEP_RIM_SOFTNESS + SWEEP_SWELL)
        val clearT = (since - SWEEP_LINGER) / max(SWEEP_RIM_FADE, 0.01f)
        val hairT = (since - SWEEP_LINGER - SWEEP_HAIRLINE_LINGER) / max(SWEEP_HAIRLINE_FADE, 0.01f)
        front.radius = radius
        front.clearRadius = clearStart + (clearEnd - clearStart) * sweepBezierEase(clearT, 0.42f, 0f, 0.58f, 1f)
        front.hairClearRadius = clearStart + (clearEnd - clearStart) * sweepBezierEase(hairT, 0.42f, 0f, 0.58f, 1f)
        front.energy = sweepSmooth2(0f, 0.05f, x) * settling
        front.swell = SWEEP_SWELL * sweepSmooth2(0f, 0.3f, moved)
        front.gravity = SWEEP_PULL * gathered * (1f - sweepSmooth2(0f, SWEEP_RELEASE, since))
        front.glow = if (since < 0f) 0f else sweepSmooth2(0f, 0.07f, x) * settling
        front.rim = SWEEP_RIM_STRENGTH * sweepSmooth2(0f, 0.1f, x) * (1f - sweepSmooth2(0.9f, 1f, t / dur))
        front.flying = max(since, 0f)
        front.launched = since > 0f
        front.hasCleared = radius > crossed
        front.time = t
    }

    private fun dropShader() {
        shader = null
        shaderAttempted = false
        shaderBeforeSharp = null
        shaderAfterSharp = null
        shaderBeforeNear = null
        shaderAfterNear = null
        shaderPaint.shader = null
    }

    private fun bitmapShaderOf(bitmap: Bitmap): BitmapShader {
        val shader = BitmapShader(bitmap, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP)
        if (bitmap.width != viewWidth || bitmap.height != viewHeight) {
            val matrix = Matrix()
            matrix.setScale(viewWidth / bitmap.width.toFloat(), viewHeight / bitmap.height.toFloat())
            shader.setLocalMatrix(matrix)
        }
        return shader
    }

    private fun ensureShader(): RuntimeShader? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return null
        if (!shaderAttempted) {
            shaderAttempted = true
            shader = try {
                buildShader()
            } catch (t: Throwable) {
                Log.w("LiquidSweep", "AGSL wave shader failed to build: ${t.javaClass.simpleName}: ${t.message}", t)
                null
            }
        }
        return shader
    }

    private fun buildShader(): RuntimeShader? {
        val afterBitmap = after ?: return null
        if (viewWidth <= 0 || viewHeight <= 0) return null
        val runtime = RuntimeShader(WAVE_SHADER)
        val beforeSharp = bitmapShaderOf(before)
        val afterSharp = bitmapShaderOf(afterBitmap)
        val beforeNearBitmap = nearBefore ?: before
        val afterNearBitmap = nearAfter ?: afterBitmap
        val beforeNear = if (beforeNearBitmap === before) beforeSharp else bitmapShaderOf(beforeNearBitmap)
        val afterNear = if (afterNearBitmap === afterBitmap) afterSharp else bitmapShaderOf(afterNearBitmap)
        shaderBeforeSharp = beforeSharp
        shaderAfterSharp = afterSharp
        shaderBeforeNear = beforeNear
        shaderAfterNear = afterNear
        runtime.setInputShader("beforeSharp", beforeSharp)
        runtime.setInputShader("afterSharp", afterSharp)
        runtime.setInputShader("beforeNear", beforeNear)
        runtime.setInputShader("afterNear", afterNear)
        runtime.setFloatUniform("uSize", logicalWidth, logicalHeight)
        runtime.setFloatUniform("uOrigin", originLogicalX, originLogicalY)
        runtime.setFloatUniform("uLogicalPerPx", logicalPerPx)
        runtime.setFloatUniform("uPxPerLogical", pxPerLogical)
        runtime.setFloatUniform("uHold", startRadius)
        runtime.setFloatUniform("uHairW", SWEEP_HAIRLINE_WIDTH / sqrt(geomK))
        // OKLab palette: [vivid, light, deep, pale, vivid, blend(light,pale,.5), blend(vivid,deep,.5)]
        runtime.setFloatUniform("uPal0", 0.575700236f, -0.039051956f, -0.229908319f)
        runtime.setFloatUniform("uPal1", 0.722496536f, -0.045109958f, -0.141187861f)
        runtime.setFloatUniform("uPal2", 0.426460808f, -0.023498164f, -0.195706318f)
        runtime.setFloatUniform("uPal3", 0.926699348f, -0.011145777f, -0.034463775f)
        runtime.setFloatUniform("uPal4", 0.575700236f, -0.039051956f, -0.229908319f)
        runtime.setFloatUniform("uPal5", 0.821165531f, -0.029493913f, -0.087527787f)
        runtime.setFloatUniform("uPal6", 0.501992869f, -0.031402199f, -0.213168747f)
        runtime.setFloatUniform("uAhead", 0.926699348f, -0.011145777f, -0.034463775f)
        runtime.setFloatUniform("uBehind", 0.426460808f, -0.023498164f, -0.195706318f)
        return runtime
    }

    private fun updateDynamicUniforms(runtime: RuntimeShader) {
        runtime.setFloatUniform("uTime", front.time)
        runtime.setFloatUniform("uRadius", front.radius)
        runtime.setFloatUniform("uClearRadius", front.clearRadius)
        runtime.setFloatUniform("uHairClearRadius", front.hairClearRadius)
        runtime.setFloatUniform("uEnergy", front.energy)
        runtime.setFloatUniform("uSwell", front.swell)
        runtime.setFloatUniform("uGravity", front.gravity)
        runtime.setFloatUniform("uGlow", front.glow)
        runtime.setFloatUniform("uRim", front.rim)
        runtime.setFloatUniform("uLaunched", if (front.launched) 1f else 0f)
        runtime.setFloatUniform("uCleared", if (front.hasCleared) 1f else 0f)
        runtime.setFloatUniform("uLens", if (front.energy > 0f || front.gravity > 0f) 1f else 0f)
        val pulse = SWEEP_RIM_PULSE.toDouble()
        val perimeter = 2.0 * (logicalWidth + logicalHeight)
        val time = front.time.toDouble()
        for (i in 0 until 7) {
            val a = lumpHash(i, 12.9898, 1.3)
            val b = lumpHash(i, 78.233, 4.1)
            val c = lumpHash(i, 39.425, 2.7)
            val centre = perimeter * (i + 0.35 * a) / 7.0 + time * (-22.0 + 44.0 * b) * (1.0 + 2.0 * pulse)
            val length = perimeter / 7.0 * (0.2 + 0.25 * c)
            val breath = (0.25 + 0.3 * pulse) * sin(time * (1.1 + 1.2 * a) * (1.0 + pulse) + i * 2.4)
            val value = (0.2 + 2.6 * b) * (1.0 + breath)
            runtime.setFloatUniform("uLump$i", centre.toFloat(), length.toFloat(), value.toFloat())
        }
    }

    private fun drawFullBitmap(canvas: Canvas, bitmap: Bitmap) {
        if (bitmap.width == viewWidth && bitmap.height == viewHeight) {
            canvas.drawBitmap(bitmap, 0f, 0f, bitmapPaint)
        } else {
            canvas.drawBitmap(bitmap, null, dstRect, bitmapPaint)
        }
    }

    // Kept old button fade from sweep.js:5532/5613: the old button stays crisp above the reveal
    // and fades over the first 0.3*height px of front travel after the front leaves the button.
    private fun keptButtonAlpha(): Float {
        val span = 0.3f * viewHeight
        if (span <= 0f) return 0f
        val s = ((front.radius * pxPerLogical - keptHalfDiagonalPx - 24f * density) / span).coerceIn(0f, 1f)
        return 1f - sweepSmooth2(0f, 1f, s)
    }

    private fun drawCrispButton(canvas: Canvas, beforeBitmap: Bitmap) {
        if (requestedOrigin == null || maskPath.isEmpty) return
        val alpha = keptButtonAlpha()
        if (alpha <= 0f) return
        val save = canvas.save()
        canvas.clipPath(maskPath)
        bitmapPaint.alpha = (alpha * 255f).roundToInt().coerceIn(0, 255)
        drawFullBitmap(canvas, beforeBitmap)
        bitmapPaint.alpha = 255
        canvas.restoreToCount(save)
    }

    // particleAt(p, front, src, style, spot) ring branch after launch; dots packed floor(size*10)+alpha.
    private fun drawParticles(canvas: Canvas) {
        if (!front.launched) return
        val flying = front.flying
        val time = front.time
        for (particle in hairlines) {
            val twinkle = 0.5f + 0.5f * sin(time * particle.twinkleRate + particle.phase)
            val glint = particle.brightness * (0.7f + 0.3f * twinkle)
            val burning = 1f - sweepSmooth2(particle.life * 0.55f, particle.life, flying)
            val alpha = burning * glint
            if (alpha <= 0.002f) continue
            val swaying = particle.sway * sin(particle.swayRate * flying + particle.phase) * min(flying / 0.25f, 1f)
            val edge = startRadius
            val dist = edge + ((front.radius - edge) * particle.pace + particle.drift * flying) * SWEEP_PARTICLE_SPREAD
            val x = originLogicalX + cos(particle.heading) * dist - sin(particle.heading) * swaying
            val y = originLogicalY + sin(particle.heading) * dist + cos(particle.heading) * swaying
            val px = x * pxPerLogical
            val py = y * pxPerLogical
            if (px < -8f || px > viewWidth + 8f || py < -8f || py > viewHeight + 8f) continue
            val quantized = floor(particle.size * 10f) / 10f
            val radiusPx = quantized * pxPerLogical * 0.5f
            dotPaint.alpha = (alpha * 255f).roundToInt().coerceIn(0, 255)
            canvas.drawCircle(px, py, radiusPx, dotPaint)
        }
    }

    private fun drawFallback(canvas: Canvas, afterBitmap: Bitmap) {
        drawFullBitmap(canvas, before)
        val radiusPx = max(0.5f, front.radius * pxPerLogical)
        val save = canvas.save()
        val reveal = Path()
        reveal.addCircle(originLogicalX * pxPerLogical, originLogicalY * pxPerLogical, radiusPx, Path.Direction.CW)
        canvas.clipPath(reveal)
        drawFullBitmap(canvas, afterBitmap)
        canvas.restoreToCount(save)
        drawParticles(canvas)
        drawCrispButton(canvas, before)
    }

    override fun onDraw(canvas: Canvas) {
        if (viewWidth <= 0 || viewHeight <= 0) return
        val afterBitmap = after
        if (afterBitmap == null || !started) {
            drawFullBitmap(canvas, before)
            return
        }
        if (progress >= 1f) {
            drawFullBitmap(canvas, afterBitmap)
            return
        }
        computeFront(progress)
        val runtime = ensureShader()
        if (runtime != null) {
            try {
                updateDynamicUniforms(runtime)
                shaderPaint.shader = runtime
                canvas.drawRect(dstRect, shaderPaint)
            } catch (t: Throwable) {
                Log.w("LiquidSweep", "AGSL wave shader failed to draw: ${t.javaClass.simpleName}: ${t.message}", t)
                shaderAttempted = true
                shader = null
                shaderPaint.shader = null
                drawFallback(canvas, afterBitmap)
                return
            }
            drawParticles(canvas)
            drawCrispButton(canvas, before)
        } else {
            drawFallback(canvas, afterBitmap)
        }
    }

    override fun onDetachedFromWindow() {
        detached = true
        cancelling = true
        animator?.cancel()
        cancelling = false
        animator = null
        try { blurExecutor.shutdownNow() } catch (_: Throwable) { }
        dropShader()
        nearBefore?.recycle()
        nearBefore = null
        nearAfter?.recycle()
        nearAfter = null
        super.onDetachedFromWindow()
    }

    companion object {
        // Half-diagonal of the old success pill (measured 145.5dp x 60.4dp swollen body).
        private const val KEPT_BUTTON_HALF_DIAGONAL_DP = 78.7f
        // lumpHash from sweep.js:3995-3998, evaluated in double precision like the browser.
        private fun lumpHash(i: Int, a: Double, b: Double): Double {
            val v = sin(i * a + b) * 43758.5453
            return v - floor(v)
        }
    }
}

/**
 * The near blurred screen of the official renderer: area-box downsample by the rounded blur
 * factor, separable Gaussian with sigma = 7*density*k / factor (radius ceil(3*sigma), clamped
 * edge), then bilinear upsample to the captured window size. Runs on the sweep blur thread.
 */
private object SweepBlur {
    fun makeNear(source: Bitmap, width: Int, height: Int, pxPerLogical: Float): Bitmap? {
        if (width <= 0 || height <= 0 || source.width <= 0 || source.height <= 0) return null
        return try {
            val sigmaPx = SWEEP_NEAR * pxPerLogical
            val factor = max(1, (sigmaPx / 5f).roundToInt())
            val dw = max(1, (width.toFloat() / factor).roundToInt())
            val dh = max(1, (height.toFloat() / factor).roundToInt())
            val srcW = source.width
            val srcH = source.height
            val src = IntArray(srcW * srcH)
            source.getPixels(src, 0, srcW, 0, 0, srcW, srcH)
            val small = IntArray(dw * dh)
            for (y in 0 until dh) {
                val y0 = ((y.toLong() * srcH) / dh).toInt()
                val y1 = max(y0 + 1, (((y + 1).toLong() * srcH) / dh).toInt()).coerceAtMost(srcH)
                for (x in 0 until dw) {
                    val x0 = ((x.toLong() * srcW) / dw).toInt()
                    val x1 = max(x0 + 1, (((x + 1).toLong() * srcW) / dw).toInt()).coerceAtMost(srcW)
                    var r = 0L
                    var g = 0L
                    var b = 0L
                    var count = 0
                    for (yy in y0 until y1) {
                        val row = yy * srcW
                        for (xx in x0 until x1) {
                            val pixel = src[row + xx]
                            r += (pixel ushr 16) and 0xFF
                            g += (pixel ushr 8) and 0xFF
                            b += pixel and 0xFF
                            count++
                        }
                    }
                    if (count == 0) count = 1
                    val ri = (r / count).toInt()
                    val gi = (g / count).toInt()
                    val bi = (b / count).toInt()
                    small[y * dw + x] = (0xFF shl 24) or (ri shl 16) or (gi shl 8) or bi
                }
            }
            val sigma = sigmaPx / factor
            val kernelRadius = min(48, ceil(3.0 * sigma).toInt()).coerceAtLeast(0)
            val weights = FloatArray(kernelRadius * 2 + 1)
            var weightSum = 0.0
            for (i in -kernelRadius..kernelRadius) {
                val w = exp(-0.5 * i * i / (sigma.toDouble() * sigma.toDouble()))
                weights[i + kernelRadius] = w.toFloat()
                weightSum += w
            }
            for (i in weights.indices) weights[i] = (weights[i] / weightSum).toFloat()
            val count = dw * dh
            val tmpR = FloatArray(count)
            val tmpG = FloatArray(count)
            val tmpB = FloatArray(count)
            for (y in 0 until dh) {
                val row = y * dw
                for (x in 0 until dw) {
                    var r = 0f
                    var g = 0f
                    var b = 0f
                    for (i in -kernelRadius..kernelRadius) {
                        val sx = (x + i).coerceIn(0, dw - 1)
                        val pixel = small[row + sx]
                        val w = weights[i + kernelRadius]
                        r += ((pixel ushr 16) and 0xFF) * w
                        g += ((pixel ushr 8) and 0xFF) * w
                        b += (pixel and 0xFF) * w
                    }
                    tmpR[row + x] = r
                    tmpG[row + x] = g
                    tmpB[row + x] = b
                }
            }
            val result = IntArray(count)
            for (y in 0 until dh) {
                val row = y * dw
                for (x in 0 until dw) {
                    var r = 0f
                    var g = 0f
                    var b = 0f
                    for (i in -kernelRadius..kernelRadius) {
                        val sy = (y + i).coerceIn(0, dh - 1)
                        val index = sy * dw + x
                        val w = weights[i + kernelRadius]
                        r += tmpR[index] * w
                        g += tmpG[index] * w
                        b += tmpB[index] * w
                    }
                    val ri = r.roundToInt().coerceIn(0, 255)
                    val gi = g.roundToInt().coerceIn(0, 255)
                    val bi = b.roundToInt().coerceIn(0, 255)
                    result[row + x] = (0xFF shl 24) or (ri shl 16) or (gi shl 8) or bi
                }
            }
            val smallBitmap = Bitmap.createBitmap(dw, dh, Bitmap.Config.ARGB_8888)
            smallBitmap.setPixels(result, 0, dw, 0, 0, dw, dh)
            val out = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(out)
            val paint = Paint().apply { isFilterBitmap = true; isDither = false }
            canvas.drawBitmap(smallBitmap, null, Rect(0, 0, width, height), paint)
            smallBitmap.recycle()
            out
        } catch (t: Throwable) {
            Log.w("LiquidSweep", "near blur failed: ${t.javaClass.simpleName}: ${t.message}")
            null
        }
    }
}
