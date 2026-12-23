package com.andaxin.shell

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp

/**
 * 冷启动遮罩：沿用 0.9.76-beta-chat 的蓝底 + 尖顶 A，
 * 不画标题和副标题；等偏好读完、首页能画第一帧后再整体淡出。
 *
 * 颜色由调用方按当前桌面 alias 解析（蓝/纸白/墨/青/靛都能对上），
 * 这里只负责画，不读主题，保证首帧不依赖任何业务状态。
 */
@Composable
fun StartupCurtain(
    alpha: Float,
    background: Color,
    ink: Color,
    bar: Color,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier
            .fillMaxSize()
            .graphicsLayer { this.alpha = alpha }
            .background(background)
            // 淡出的最后半秒也别让手指穿透到下面首页。
            .pointerInput(Unit) {
                awaitPointerEventScope {
                    while (true) {
                        awaitPointerEvent().changes.forEach { it.consume() }
                    }
                }
            },
    ) {
        Canvas(Modifier.align(Alignment.Center).size(285.dp)) {
            // 和 ic_launcher_fg_blue.xml 同一组坐标；只换颜色，不另画一套形状。
            // 285dp 的画布让尖顶 A 的可见宽度约 114dp，和 beta 系统启动页一致。
            val s = size.minDimension / 108f
            val stroke = 9.4f * s
            fun p(x: Float, y: Float) = Offset(x * s, y * s)
            drawLine(ink, p(36.42f, 71.11f), p(54f, 36.57f), stroke, StrokeCap.Round)
            drawLine(ink, p(54f, 36.57f), p(70.25f, 71.11f), stroke, StrokeCap.Round)
            drawLine(bar, p(45.02f, 57.92f), p(62.98f, 57.92f), stroke, StrokeCap.Round)
        }
    }
}