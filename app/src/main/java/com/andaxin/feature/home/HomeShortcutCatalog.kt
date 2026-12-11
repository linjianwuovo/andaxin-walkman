package com.andaxin.feature.home

import com.andaxin.R
import com.andaxin.core.settings.HomeShortcutId
import com.andaxin.shell.Route

/** 首页「常用入口」的显示资料；设置页和首页共用这一份，避免两边标题/图标走散。 */
internal data class HomeShortcutItem(
    val id: HomeShortcutId,
    val title: String,
    val subtitle: String,
    val route: String,
    val icon: Int,
    val accentIcon: Int,
)

internal val HOME_SHORTCUTS: List<HomeShortcutItem> = listOf(
    HomeShortcutItem(HomeShortcutId.Sport, "运动", "开始与记录", Route.SPORT, R.drawable.ic_entry_sport, R.drawable.ic_entry_sport_accent),
    HomeShortcutItem(HomeShortcutId.Dorm, "查寝签到", "记录与详情", Route.DORM, R.drawable.ic_entry_dorm, R.drawable.ic_entry_dorm_accent),
    HomeShortcutItem(HomeShortcutId.Card, "校园卡", "余额与流水", Route.CARD, R.drawable.ic_entry_card, R.drawable.ic_entry_card_accent),
    HomeShortcutItem(HomeShortcutId.Repair, "报修", "单据与新建", Route.REPAIR, R.drawable.ic_entry_repair, R.drawable.ic_entry_repair_accent),
    HomeShortcutItem(HomeShortcutId.AiClass, "AI 课堂", "课件与签到", Route.AICLASS, R.drawable.ic_entry_aiclass, R.drawable.ic_entry_aiclass_accent),
    HomeShortcutItem(HomeShortcutId.Affair, "待办事务", "申请与已办", Route.AFFAIR, R.drawable.ic_entry_todo, R.drawable.ic_entry_todo_accent),
    HomeShortcutItem(HomeShortcutId.CampusFeed, "校园资讯", "头条与社区", Route.CAMPUS_FEED, R.drawable.ic_entry_theme, R.drawable.ic_entry_theme_accent),
    HomeShortcutItem(HomeShortcutId.CampusSearch, "全局搜索", "人、服务、新闻", Route.CAMPUS_SEARCH, R.drawable.ic_entry_more, R.drawable.ic_entry_more_accent),
)
