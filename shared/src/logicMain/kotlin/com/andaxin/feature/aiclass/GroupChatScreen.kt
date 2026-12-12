package com.andaxin.feature.aiclass

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.andaxin.core.design.Gap
import com.andaxin.core.design.LocalInk
import com.andaxin.core.design.Type
import com.andaxin.feature.brief.ScaffoldPage

/**
 * 课程群聊那一屏：按安卓**稳定版**基线对齐（capabilities.json 规则「Android stable baseline only」）。
 * 环信（Hyphenate）SDK 是安卓 Beta flavor 才接的（betaImplementation hyphenate-chat:5.2.1），
 * 稳定版给的就是一句「未接入」的说明屏 —— iOS 保持同款，会话 id 有就写出来，等真接 SDK 时从这儿进。
 */
@Composable
fun GroupChatScreen(imGroupId: String, title: String, onBack: () -> Unit) {
    val ink = LocalInk.current
    ScaffoldPage(title = title.ifBlank { "群聊" }, onBack = onBack) {
        Text("群聊在 Android Beta 版提供，iOS 版还没接入环信。", fontSize = Type.body, color = ink.body)
        if (imGroupId.isNotBlank()) {
            Spacer(Modifier.height(Gap.sm))
            Text("会话 ID：$imGroupId", fontSize = Type.meta, color = ink.faint)
        }
    }
}
