package com.andaxin.shell

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.andaxin.core.design.Gap
import com.andaxin.core.design.LocalInk
import com.andaxin.core.design.SecondaryActionButton
import com.andaxin.core.design.Type
import com.andaxin.core.design.appearanceError
import com.andaxin.core.store.Session
import com.andaxin.feature.brief.BriefEnv
import kotlinx.coroutines.launch

/**
 * 「为什么这段是空的」。平移自 app shell/Bits.kt 的 LoadWhy：
 * 没登录那一档是灰字 + 「去登录」（宽版一颗主按钮、窄版一行可点的字），
 * 其余失败走错误红。判据不问协议层 —— 屏这一层本来就知道 `session.loggedIn`。
 * [wide] 给整屏空着的那种用；行内、卡片里那种给 false。
 */
@Composable
fun LoadWhy(why: String?, modifier: Modifier = Modifier, wide: Boolean = true) {
    if (why.isNullOrBlank()) return
    val ink = LocalInk.current
    val scope = rememberCoroutineScope()
    val session by BriefEnv.session.state.collectAsState(Session())
    val needsLogin = !session.loggedIn
    Column(modifier) {
        Text(
            text = why,
            fontSize = Type.meta,
            lineHeight = Type.metaLine,
            color = if (needsLogin) ink.muted else appearanceError(),
        )
        if (needsLogin) {
            Spacer(Modifier.height(if (wide) Gap.lg else Gap.sm))
            if (wide) {
                SecondaryActionButton(
                    onClick = { scope.launch { BriefEnv.session.leaveBrowsing() } },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("去登录", fontSize = Type.title, fontWeight = FontWeight.Medium)
                }
            } else {
                Text(
                    text = "去登录",
                    fontSize = Type.meta,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.pressClick { scope.launch { BriefEnv.session.leaveBrowsing() } }
                        .heightIn(min = 48.dp).wrapContentHeight(Alignment.CenterVertically),
                )
            }
        }
    }
}
