package com.andaxin.core.design

import kotlin.math.PI
import kotlin.math.floor
import kotlin.math.sin

internal const val MascotIdleCycleSeconds = 6.4f
internal const val MascotIdleMotionSeconds = 2.4f

internal data class MascotIdlePose(
    val scaleX: Float = 1f,
    val scaleY: Float = 1f,
    val lift: Float = 0f,
    val tilt: Float = 0f,
    val gazeX: Float = 0f,
    val gazeY: Float = 0f,
    val blink: Float = 1f,
)

private val StillIdlePose = MascotIdlePose()

internal fun mascotIdlePose(seconds: Float, enabled: Boolean): MascotIdlePose {
    if (!enabled || !seconds.isFinite() || seconds <= 0f) return StillIdlePose
    val phase = seconds % MascotIdleCycleSeconds
    if (phase >= MascotIdleMotionSeconds) return StillIdlePose
    val progress = phase / MascotIdleMotionSeconds
    val envelope = sin(PI.toFloat() * progress).let { it * it }
    val wave = sin(2f * PI.toFloat() * progress) * envelope
    val direction = if (floor(seconds / MascotIdleCycleSeconds).toInt() % 2 == 0) 1f else -1f
    val blinkProgress = (phase - 1.05f) / 0.18f
    val blink = if (blinkProgress in 0f..1f) 1f - 0.92f * sin(PI.toFloat() * blinkProgress) else 1f
    return MascotIdlePose(
        scaleX = 1f + 0.012f * wave,
        scaleY = 1f - 0.014f * wave,
        lift = -3.2f * envelope,
        tilt = 1.8f * wave * direction,
        gazeX = 4.8f * wave * direction,
        gazeY = -2f * envelope,
        blink = blink,
    )
}
