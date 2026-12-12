package com.andaxin.core.settings

import androidx.compose.runtime.Immutable
import com.andaxin.core.store.Store
import kotlinx.coroutines.CoroutineScope
import com.andaxin.core.concurrency.ioDispatcher
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/**
 * 首页「常用入口」里的卡片身份。
 *
 * 这里只放稳定键，不放标题和图标：标题以后改了也不会把用户存下来的顺序弄丢。
 * 新增卡片时只能往后加，默认顺序会自动把它补在末尾。
 */
enum class HomeShortcutId {
    Sport,
    Dorm,
    Card,
    Repair,
    AiClass,
    Affair,
    CampusFeed,
    CampusSearch,
}

/**
 * 首页常用入口的显示偏好。
 *
 * [columns] 只允许 1 或 2：1 = 每个入口一条横卡，2 = 两个入口并排。
 * [visible] 用 Set 而不是把隐藏项从 [order] 里删掉 —— 关掉再打开时还能回到原来的位置。
 */
@Immutable
data class HomeSettings(
    val columns: Int = 1,
    val visible: Set<HomeShortcutId> = HomeShortcutId.values().toSet(),
    val order: List<HomeShortcutId> = HomeShortcutId.values().toList(),
)

/** 首选项里存的是逗号分隔的枚举名，坏值/旧值一律回默认，不让首页因一条脏数据空掉。 */
internal fun parseHomeSettings(
    orderRaw: String?,
    visibleRaw: String?,
    columnsRaw: String?,
): HomeSettings {
    val known = HomeShortcutId.values().associateBy { it.name }
    val parsedOrder = orderRaw
        ?.split(',')
        ?.mapNotNull { known[it.trim()] }
        ?.distinct()
        .orEmpty()
    val order = parsedOrder + HomeShortcutId.values().filterNot { it in parsedOrder }
    val visible = if (visibleRaw == null) {
        HomeShortcutId.values().toSet()
    } else {
        visibleRaw.split(',')
            .mapNotNull { known[it.trim()] }
            .toSet()
    }
    return HomeSettings(
        columns = columnsRaw?.toIntOrNull()?.coerceIn(1, 2) ?: 1,
        visible = visible,
        order = order,
    )
}

/**
 * 首页卡片设置。和 [AppearanceStore] 共用同一份首选项文件，读侧只订阅一条 Flow。
 */
class HomeSettingsStore(private val store: Store) {

    private val writer = CoroutineScope(SupervisorJob() + ioDispatcher)

    val state: Flow<HomeSettings> = store.raw.map(::fromPreferences)

    fun fromPreferences(p: androidx.datastore.preferences.core.Preferences): HomeSettings =
        parseHomeSettings(
            orderRaw = store.peekString(p, KEY_ORDER),
            visibleRaw = store.peekString(p, KEY_VISIBLE),
            columnsRaw = store.peekString(p, KEY_COLUMNS),
        )

    suspend fun save(settings: HomeSettings) {
        store.setMany(
            KEY_ORDER to settings.order.joinToString(",") { it.name },
            KEY_VISIBLE to settings.visible.joinToString(",") { it.name },
            KEY_COLUMNS to settings.columns.coerceIn(1, 2).toString(),
        )
    }

    /** 设置页点一下就写；界面退出不取消这次写盘。 */
    fun saveInBackground(settings: HomeSettings) {
        writer.launch { save(settings) }
    }

    suspend fun reset() = save(HomeSettings())

    private companion object {
        const val KEY_ORDER = "home.shortcuts.order"
        const val KEY_VISIBLE = "home.shortcuts.visible"
        const val KEY_COLUMNS = "home.shortcuts.columns"
    }
}
