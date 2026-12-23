package com.andaxin.feature.settings

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.andaxin.core.design.Gap
import com.andaxin.core.design.LocalInk
import com.andaxin.core.design.Type
import com.andaxin.feature.brief.ScaffoldPage
import com.andaxin.shell.Route
import com.andaxin.shell.RowLine
import com.andaxin.shell.SectionTitle
import com.andaxin.shell.Sheet

/**
 * The single entry point for preferences.  The existing preference pages stay
 * separate so each one keeps its state and back-stack semantics, but users no
 * longer need to discover them in three different places.
 */
@Composable
fun SettingsScreen(
    open: (String) -> Unit,
    onBack: () -> Unit,
) {
    val ink = LocalInk.current
    ScaffoldPage(title = "设置", onBack = onBack) {
        androidx.compose.material3.Text(
            "首页、外观、通知和应用信息都在这里。",
            fontSize = Type.meta,
            lineHeight = Type.metaLine,
            color = ink.muted,
        )
        SectionTitle("偏好")
        Sheet {
            RowLine("首页设置", sub = "卡片显示、单双列与排序", onClick = { open(Route.HOME_SETTINGS) })
            RowLine("主题", sub = "材质、明暗与玻璃效果", onClick = { open(Route.THEME) })
            RowLine("通知", sub = "上课提醒与实时更新", onClick = { open(Route.NOTIFY) })
        }
        Spacer(Modifier.height(Gap.lg))
        SectionTitle("应用")
        Sheet {
            RowLine("关于安大信", sub = "版本、更新、开源许可", onClick = { open(Route.ABOUT) })
        }
    }
}
