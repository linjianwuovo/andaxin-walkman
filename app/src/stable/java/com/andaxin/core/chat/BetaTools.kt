package com.andaxin.core.chat

import androidx.compose.runtime.Composable
import com.andaxin.core.store.SessionStore

/**
 * 稳定版（stable flavor）的 Beta 工具清单：**空的**。
 *
 * 这一份和 beta 那条线上的同名文件（`src/beta/.../BetaTools.kt`）同名同签名，
 * 两个 flavor 各编一份 —— 稳定版这边压根没有 Beta 功能可列：
 * 那几样 Beta 专属功能只在 Beta 提供，稳定版的源集里既没有实现，也没有占位页。
 *
 * 所以 stable 编出来的包里搜不到那几条 Beta 路由，
 * 也搜不到那些屏的任何字样 —— 不是被 if 挡住，是根本没编进来。
 */
object BetaTools {

    /** Beta 专属入口（标题 + 路由）。稳定版没有，列表恒为空。 */
    val entries: List<Entry> = emptyList()

    /** Beta 专属入口在不在。稳定版没有，恒为 false。 */
    const val hasGroupChat: Boolean = false

    /** 同上。稳定版没有，恒为 false。 */
    const val hasRealtimeChat: Boolean = false

    /** 同上。稳定版没有，恒为 false。 */
    const val hasWorkbench: Boolean = false

    /**
     * 短信验证码登录入口在不在。
     *
     * 验证码登录在正式版也提供：登录页会画出「密码登录 / 验证码登录」切换，
     * 复用主源集里的 AuthFeed，不依赖任何 Beta 专属实现。
     */
    const val hasSmsLogin: Boolean = true

    /**
     * Beta 专属的路由串。
     *
     * 稳定版没有这些功能，路由压根不注册，所以这里给的是空串 ——
     * 稳定版的包里连那两条 Beta 路由串都搜不到。
     */
    const val routeWorkbench: String = ""
    const val routeRealtimeChat: String = ""
    const val routeGroupChat: String = ""

    /** 群聊路由的前缀（导航时拼 id 用）。稳定版没有，恒为空串。 */
    const val routeGroupChatPrefix: String = ""

    /** Beta 工具的分组标题。稳定版用不到（清单恒空），留空串是为了两边同名同签名。 */
    const val sectionTitle: String = ""

    /**
     * Beta 专属那一屏的入口。稳定版没有，所以这里没有任何实现 ——
     * 路由压根不注册，界面上也没有能点到它的格子。
     */
    @Composable
    fun workbenchScreen(session: SessionStore, onBack: () -> Unit) = Unit

    /** 同上：那几屏之一。稳定版没有。 */
    @Composable
    fun realtimeChatScreen(session: SessionStore, onBack: () -> Unit) = Unit

    /** 同上：那几屏之一。稳定版没有。 */
    @Composable
    fun courseGroupChatScreen(imGroupId: String, title: String, onBack: () -> Unit) = Unit

    /**
     * 群聊入口那一行的副标题。稳定版不生成群聊条目，所以这里给的是空串 ——
     * 正式版的包里连那句提示都搜不到。
     */
    const val groupChatSubtitle: String = ""

    /** 群聊入口那一行的标题兜底。稳定版不生成群聊条目，给空串。 */
    const val groupChatTitle: String = ""
    /** 群还没开通会话时那一行的副标题。稳定版给空串。 */
    const val groupChatNoSessionSub: String = ""
    /** 群还没开通会话时那一行右侧的字。稳定版给空串。 */
    const val groupChatNoSessionRight: String = ""
    /** 群已开通时那一行右侧的字。稳定版给空串。 */
    const val groupChatRight: String = ""

    /** 一条 Beta 入口。 */
    data class Entry(val title: String, val route: String, val icon: Int, val accentIcon: Int)
}
