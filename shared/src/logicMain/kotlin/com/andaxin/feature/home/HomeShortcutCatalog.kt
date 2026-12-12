package com.andaxin.feature.home

import com.andaxin.core.settings.HomeShortcutId

/**
 * 「常用入口」那八格的目录。平移自 app feature/home/HomeShortcutCatalog.kt：
 * 没有 R.drawable —— iOS 那端没有资源 id 这回事，格子里不画图标（纯字排版）。
 * [route] 是裸路由串，和 MoreScreen 那张表同一套口径。
 */
internal data class HomeShortcutItem(
    val id: HomeShortcutId,
    val title: String,
    val subtitle: String,
    val route: String,
)

internal val HOME_SHORTCUTS: List<HomeShortcutItem> = listOf(
    HomeShortcutItem(HomeShortcutId.Sport, "运动", "开始与记录", "sport"),
    HomeShortcutItem(HomeShortcutId.Dorm, "查寝签到", "", "dorm"),
    HomeShortcutItem(HomeShortcutId.Card, "校园卡", "", "card"),
    HomeShortcutItem(HomeShortcutId.Repair, "报修", "", "repair"),
    HomeShortcutItem(HomeShortcutId.AiClass, "AI 课堂", "", "aiclass"),
    HomeShortcutItem(HomeShortcutId.Affair, "待办事务", "", "affair"),
    HomeShortcutItem(HomeShortcutId.CampusFeed, "校园资讯", "", "campus/feed"),
    HomeShortcutItem(HomeShortcutId.CampusSearch, "全局搜索", "", "campus/search"),
)
