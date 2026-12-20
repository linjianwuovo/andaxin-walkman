package com.andaxin.core.chat

import androidx.compose.runtime.Composable
import com.andaxin.R
import com.andaxin.core.store.SessionStore

/**
 * Beta 专属工具的清单。这一份只编进 Beta flavor。
 *
 * 和 `src/stable/.../BetaTools.kt` 同名同签名，两个 flavor 各编一份 ——
 * stable 那边的清单是空的，所以稳定版既不显示这些入口，也没有对应路由；
 * Beta 这边照旧把它们列出来，入口和路由都还在。
 */
object BetaTools {

    /** Beta 专属入口（标题 + 路由）。 */
    val entries: List<Entry> = listOf(
        Entry("官方接口工作台（Beta）", "beta-api-workbench", R.drawable.ic_entry_theme, R.drawable.ic_entry_theme_accent),
        Entry("实时聊天（Beta）", "beta-chat", R.drawable.ic_entry_group, R.drawable.ic_entry_group_accent),
    )

    /** 课程群聊（环信）入口在不在。Beta 有。 */
    const val hasGroupChat: Boolean = true

    /** 实时聊天（NIM 云信）入口在不在。Beta 有。 */
    const val hasRealtimeChat: Boolean = true

    /** 官方接口工作台入口在不在。Beta 有。 */
    const val hasWorkbench: Boolean = true

    /** 短信验证码登录入口在不在。Beta 有。 */
    const val hasSmsLogin: Boolean = true

    /** Beta 专属的路由串。 */
    const val routeWorkbench: String = "beta-api-workbench"
    const val routeRealtimeChat: String = "beta-chat"
    const val routeGroupChat: String = "aiclass/groupchat/{id}?title={title}"

    /** 群聊路由的前缀（导航时拼 id 用）。 */
    const val routeGroupChatPrefix: String = "aiclass/groupchat/"

    /** Beta 工具的分组标题。 */
    const val sectionTitle: String = "Beta 工具"

    /** 官方接口工作台那一屏。 */
    @Composable
    fun workbenchScreen(session: SessionStore, onBack: () -> Unit) {
        OfficialApiWorkbenchFactory.Screen(session, onBack)
    }

    /** 实时聊天（NIM 云信）那一屏。 */
    @Composable
    fun realtimeChatScreen(session: SessionStore, onBack: () -> Unit) {
        BetaRealtimeChatFactory.Screen(session, onBack)
    }

    /** 课程群聊（环信）那一屏。 */
    @Composable
    fun courseGroupChatScreen(imGroupId: String, title: String, onBack: () -> Unit) {
        CourseGroupChatFactory.Screen(imGroupId, title, onBack)
    }

    /** 群聊入口那一行的副标题。 */
    const val groupChatSubtitle: String = "环信群 · 点击进入"

    /** 群聊入口那一行的标题兜底。 */
    const val groupChatTitle: String = "群聊"
    /** 群还没开通会话时那一行的副标题。 */
    const val groupChatNoSessionSub: String = "群还没开通会话 ID"
    /** 群还没开通会话时那一行右侧的字。 */
    const val groupChatNoSessionRight: String = "未开通"
    /** 群已开通时那一行右侧的字。 */
    const val groupChatRight: String = "进入"

    /** 一条 Beta 入口。 */
    data class Entry(val title: String, val route: String, val icon: Int, val accentIcon: Int)
}
