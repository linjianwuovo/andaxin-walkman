package com.andaxin.feature.modules

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import com.andaxin.core.design.LocalInk
import com.andaxin.core.design.Type
import com.andaxin.feature.brief.ScaffoldPage

/**
 * 趣智校园那一屏的占位。安卓那套是独立 qzxy-lite 库（洗澡/饮水/账单/钱包，
 * 依赖支付宝 SDK、paho MQTT 长连接、security-crypto），全是原生件；
 * iOS 侧要接得有支付宝 iOS SDK 和 KMP 版 MQTT 客户端 —— 还没进来，先把入口和边界写清楚。
 */
@Composable
fun QzxyScreen(onBack: () -> Unit) {
    val ink = LocalInk.current
    ScaffoldPage(title = "趣智校园", onBack = onBack) {
        Text("趣智校园（洗澡/饮水/账单）依赖支付宝与设备长连接，iOS 版还没搬进来。", fontSize = Type.body, color = ink.body)
    }
}
