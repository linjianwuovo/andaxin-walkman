package com.andaxin.state

import androidx.compose.runtime.Immutable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.andaxin.core.schedule.Periods
import com.andaxin.core.store.Store
import com.andaxin.data.Dashboard
import com.andaxin.data.DashboardFeed
import com.andaxin.data.MessageFeed
import com.andaxin.data.MessageItem
import com.andaxin.data.NoticeBody
import com.andaxin.data.NoticeFeed
import com.andaxin.data.NoticeItem
import com.andaxin.data.TimetableFeed
import com.andaxin.data.TimetableSlot
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/*
 * UiState 一律 @Immutable：Compose 靠这个决定要不要重绘，标错了就是白屏或掉帧。
 * 一次出：加载态只在"第一次什么都没有"时占位，刷新期间保留旧数据，别整屏闪一下骨架。
 */

@Immutable
data class HomeUiState(
    val firstLoad: Boolean = true,
    val data: Dashboard? = null,
    /** 屏幕上这批数字是上一份快照、正在换新的。界面据此写"更新中"，不把旧数字冒充成刚拉的。 */
    val refreshing: Boolean = false,
    val today: List<TimetableSlot> = emptyList(),
    /** 今天这份课表拿到了没有。没拿到就别把"今天没课"的壁纸摆出来 —— 那不是"没课"，是"没拉到"。 */
    val todayKnown: Boolean = false,
    val error: String? = null,
)

/**
 * 首页。
 *
 * 一次出：仪表数据和今天的课两路并发取，都回来了才落一次 state ——
 * 不许一路加载一路蹦（他验收过的手感）。
 */
class HomeModel(
    private val feed: DashboardFeed,
    private val timetable: TimetableFeed,
) : ViewModel() {
    private val _state = MutableStateFlow(HomeUiState())
    val state: StateFlow<HomeUiState> = _state.asStateFlow()

    init {
        // 冷启动先用上一次的数字垫屏：六条并行接口回来之前，屏幕不再是一片空白
        _state.value = _state.value.copy(data = feed.cached())
        /*
         * 顶卡那一块以前只能等课表那一发回来（3~8 秒），所以每次大退重开都写着
         * "课表还在拉，稍等一下" —— 他 10-27 那句「明明课程表信息都在本地又存档，
         * 为什么不可以先加载缓存然后刷新」。本周那份现在本机存着（`snap_week.json`，
         * 认周一，跨周自动作废），直接先摆：`todayKnown=true` 让顶卡走"下一节"或"今天没课"
         * 那两条，网络回来整块换。同一周内换到别的日子也不会摆错（按今天筛）；
         * 学校临时调课那几十秒会旧一下 —— 那一行本来就写着"更新中…"。
         */
        val cached = runCatching { timetable.cachedWeek() }.getOrDefault(emptyList())
        if (cached.isNotEmpty()) {
            _state.value = _state.value.copy(
                today = cached.filter { it.day == Periods.today() && it.startPeriod >= 1 },
                todayKnown = true,
            )
        }
        reload()
    }

    fun reload() {
        viewModelScope.launch { refresh() }
    }

    /**
     * 挂起版：下拉刷新要等这一趟真回来才收指示器，
     * 所以给一个能等的（[reload] 是后台起协程，不等）。
     */
    suspend fun refresh() {
        _state.value = _state.value.copy(refreshing = true)
        val dash = try { feed.snapshot() } catch (e: Exception) { Result.failure(e) }
        val slots = try { timetable.week(0) } catch (e: Exception) { Result.failure(e) }
        val list = slots.getOrDefault(emptyList())
        val dash0 = dash.getOrNull()
        // 冷启动那一路已经把消息列表拉了一遍（为了首页那一格"未读几条"），
        // 顺手把底栏的角标填上 —— 不然要等他点进「消息」那一格才看得到有未读
        dash0?.let { com.andaxin.core.store.Unread.messages.value = it.unreadMessages }
        _state.value = HomeUiState(
            firstLoad = false,
            data = dash0 ?: _state.value.data,
            // 今天星期几由 Periods 说，跟周网格、首页"几节课"同一张表 —— 这儿原来写死 ==1，
            // 周一看着对，周二起就把周一的课当今天显示（10-20 上午装机读屏撞中的就是这个）。
            // `startPeriod >= 1` 是"这是课"的闸：校方那条 `ksjc=0` 的阳光晨跑是活动占位，不算课。
            today = list.filter { it.day == Periods.today() && it.startPeriod >= 1 },
            todayKnown = slots.isSuccess,
            error = (dash.exceptionOrNull() ?: slots.exceptionOrNull())?.message,
            refreshing = false,
        )
    }
}

@Immutable
data class TimetableUiState(
    val firstLoad: Boolean = true,
    val weekOffset: Int = 0,
    val loadingWeekOffset: Int? = null,
    val slotsWeekOffset: Int = 0,
    val slots: List<TimetableSlot> = emptyList(),
    val error: String? = null,
    /** 校方那一学期给出的周次。 */
    val weeks: List<Int> = emptyList(),
    /** 现在第几周。0 = 还没拿到。 */
    val now: Int = 0,
    /**
     * 课名 → 色号（第几颗颜色，界面那边再对表取色）。
     *
     * 这张表本机存着，**换周不许改色** —— 他 10-24 晚指出：同一门课第八周是绿的、
     * 第九周变紫。根因是色号以前按"这一周里恰好有哪几门课"排序发，课一多一少就全体错位。
     */
    val courseColors: Map<String, Int> = emptyMap(),
)

class TimetableModel(private val feed: TimetableFeed, private val store: Store) : ViewModel() {
    private val _state = MutableStateFlow(TimetableUiState())
    val state: StateFlow<TimetableUiState> = _state.asStateFlow()

    /** 内存里那份色号表，进屏时从本机读回来，之后只增不改。 */
    private var palette: Map<String, Int> = emptyMap()
    private val paletteReady = CompletableDeferred<Unit>(viewModelScope.coroutineContext[Job])
    private var latestRequest = Any()

    init {
        val initialRequest = latestRequest
        // 课程表这一屏也一样：先把本机那份本周摆上（认周一，跨周自动作废），
        // 再等这一发回来整块换 —— 大退重开不该先空着网格。
        // 色号这一步故意不在这里做：`palette` 还没从本机读回来，先编号会把老课的色打乱。
        runCatching { feed.cachedWeek() }.getOrNull()?.takeIf { it.isNotEmpty() }?.let {
            _state.value = _state.value.copy(slots = it)
        }
        viewModelScope.launch {
            val w = runCatching { feed.weeks() }.getOrNull()
            if (w != null && w.weeks.isNotEmpty()) {
                _state.value = _state.value.copy(weeks = w.weeks, now = w.now)
            }
        }
        viewModelScope.launch {
            try {
                val storedPalette = parsePalette(runCatching { store.text(KEY_PALETTE).first() }.getOrNull())
                currentCoroutineContext().ensureActive()
                palette = storedPalette
                _state.value = _state.value.copy(courseColors = palette)
            } finally {
                paletteReady.complete(Unit)
            }
            refresh(0, initialRequest)
        }
    }

    fun load(offset: Int) {
        val request = Any().also { latestRequest = it }
        _state.value = _state.value.copy(loadingWeekOffset = offset)
        viewModelScope.launch { refresh(offset, request) }
    }

    /** 挂起版给下拉刷新用：等这一发回来才收指示器。 */
    suspend fun refresh(offset: Int = _state.value.loadingWeekOffset ?: _state.value.weekOffset) {
        val request = Any().also { latestRequest = it }
        refresh(offset, request)
    }

    private suspend fun refresh(offset: Int, request: Any) {
        if (request !== latestRequest) return
        val r = try {
            feed.week(offset)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
        val failure = r.exceptionOrNull()
        if (failure is CancellationException) throw failure
        val context = currentCoroutineContext()
        context.ensureActive()
        if (request !== latestRequest) return
        val slots = r.getOrDefault(_state.value.slots)
        paletteReady.await()
        context.ensureActive()
        if (request !== latestRequest) return
        val colors = withNewCourses(slots.map { it.course })
        context.ensureActive()
        if (request !== latestRequest) return
        // 用 copy：整份 new 会把刚拿到的周次表冲掉，那一行会闪回「本周/下周」两颗
        _state.value = _state.value.copy(
            firstLoad = false,
            weekOffset = offset,
            loadingWeekOffset = null,
            slotsWeekOffset = if (r.isSuccess) offset else _state.value.slotsWeekOffset,
            slots = slots,
            courseColors = colors,
            error = failure?.message,
        )
    }

    /**
     * 给这一周里没见过的新课名各编一个号，落本机。
     *
     * 取的是"最小没用过的号"，所以十二颗以内一门一色；老课永远拿它第一次那个号 ——
     * 换周、翻学期、某一周围绕的课少了两门，都不会把已有课的颜色挪走。
     */
    private suspend fun withNewCourses(names: List<String>): Map<String, Int> {
        val fresh = names.filter { it.isNotBlank() }.distinct().sorted().filterNot { palette.containsKey(it) }
        if (fresh.isEmpty()) return palette
        val next = palette.toMutableMap()
        val taken = palette.values.toMutableSet()
        fresh.forEach { n ->
            var i = 0
            while (taken.contains(i)) i++
            taken += i
            next[n] = i
        }
        palette = next
        store.setText(KEY_PALETTE, writePalette(next))
        return next
    }

    private companion object {
        const val KEY_PALETTE = "timetable.courseColors"
    }
}

/** 色号表本机就存一个 JSON 对象：`{"体育":0,"高等数学":1}`。坏了当没有，不拦着上课。 */
private fun parsePalette(s: String?): Map<String, Int> {
    if (s.isNullOrBlank()) return emptyMap()
    return runCatching {
        val o = org.json.JSONObject(s)
        o.keys().asSequence().map { it to o.optInt(it) }.toMap()
    }.getOrDefault(emptyMap())
}

private fun writePalette(m: Map<String, Int>): String =
    org.json.JSONObject().apply { m.forEach { (k, v) -> put(k, v) } }.toString()

@Immutable
data class MessageUiState(
    val firstLoad: Boolean = true,
    val items: List<MessageItem> = emptyList(),
    val error: String? = null,
    /** 标已读失败的原因。跟列表失败分开：列表好好的、只有这一条没标上，是两种事。 */
    val readError: String? = null,
    /** 一键已读进行中：按钮暂时禁点，防止重复提交。 */
    val readAllBusy: Boolean = false,
)

class MessageModel(private val feed: MessageFeed) : ViewModel() {
    private val _state = MutableStateFlow(MessageUiState())
    val state: StateFlow<MessageUiState> = _state.asStateFlow()

    // 刷新与写入串行，避免先发出的列表请求覆盖刚确认的已读状态。
    private val operations = Mutex()
    private val reading = MutableStateFlow<Set<String>>(emptySet())

    init { reload() }

    fun reload() {
        viewModelScope.launch { refresh() }
    }

    private suspend fun <T> request(block: suspend () -> Result<T>): Result<T> {
        currentCoroutineContext().ensureActive()
        val result = try { block() } catch (e: Exception) { Result.failure(e) }
        currentCoroutineContext().ensureActive()
        result.exceptionOrNull()?.let { if (it is CancellationException) throw it }
        return result
    }

    suspend fun refresh() = operations.withLock {
        val result = request { feed.page(0) }
        val items = result.getOrDefault(_state.value.items)
        _state.update { it.copy(
            firstLoad = false, items = items, error = result.exceptionOrNull()?.message,
            readError = it.readError.takeIf { items.any { item -> item.unread } },
        ) }
        com.andaxin.core.store.Unread.messages.value = items.count { it.unread }
    }

    fun markRead(id: String) = mark(listOf(id), all = false)

    /** 只处理当前列表：批量接口没有已验证的载荷，逐条提交 id。 */
    fun markAllRead() = mark(_state.value.items.filter { it.unread }.map { it.id }, all = true)

    private fun mark(ids: List<String>, all: Boolean) {
        if (ids.isEmpty()) return
        val active = reading.value
        val pending = if (all) ids.toSet() else ids.toSet() - active
        if (pending.isEmpty() || _state.value.readAllBusy) return
        if (all) {
            val state = _state.value
            if (state.readAllBusy || !_state.compareAndSet(state, state.copy(readAllBusy = true))) return
        } else if (!reading.compareAndSet(active, active + pending)) return
        viewModelScope.launch {
            try {
                operations.withLock {
                    _state.update { it.copy(readError = null) }
                    var done = 0
                    var failed = 0
                    var firstWhy: String? = null
                    for (id in pending) {
                        val current = _state.value.items.firstOrNull { it.id == id }
                        if (current?.unread == false || (all && current == null)) continue
                        val result = request { feed.markRead(id) }
                        if (result.isSuccess) {
                            val next = _state.value.items.map { if (it.id == id) it.copy(unread = false) else it }
                            _state.update { it.copy(items = next) }
                            com.andaxin.core.store.Unread.messages.value = next.count { it.unread }
                            done++
                        } else {
                            failed++
                            if (firstWhy == null) firstWhy = result.exceptionOrNull()?.message
                                ?.takeIf { it.isNotBlank() } ?: "服务端未确认"
                        }
                    }
                    if (failed > 0) {
                        val error = if (all) "已读 $done 条，$failed 条失败：$firstWhy。可再次点一键已读重试"
                            else "标记已读失败：$firstWhy"
                        _state.update { it.copy(readError = error) }
                    }
                }
            } finally {
                if (!all) reading.update { it - pending }
                if (all) _state.update { it.copy(readAllBusy = false) }
            }
        }
    }
}

@Immutable
data class NoticeUiState(
    val firstLoad: Boolean = true,
    val items: List<NoticeItem> = emptyList(),
    /** 当前选中的分类；存在 Model 里，进详情再返回不会被重置成“全部”。 */
    val category: String? = null,
    val hasMore: Boolean = false,
    val loadingMore: Boolean = false,
    val loadMoreError: String? = null,
    val error: String? = null,
)

class NoticeModel(private val feed: NoticeFeed) : ViewModel() {
    private val _state = MutableStateFlow(NoticeUiState())
    val state: StateFlow<NoticeUiState> = _state.asStateFlow()

    /** 下一次要拉第几页（从 1 起）；刷新后回到 2。 */
    private var cursor = 1

    /** 刷新会让在途的“加载更多”结果作废，避免旧页拼到新列表上。 */
    private var epoch = 0

    init {
        reload()
    }

    fun reload() {
        viewModelScope.launch { refresh() }
    }

    /** 下拉刷新：重拉第 1 页，保留下来的分类由界面校验是否还存在。 */
    suspend fun refresh() {
        val my = ++epoch
        val r = try { feed.page(1) } catch (e: Exception) { Result.failure(e) }
        if (my != epoch) return
        val cur = _state.value
        r.fold(
            onSuccess = { pg ->
                cursor = 2
                _state.value = cur.copy(
                    firstLoad = false,
                    items = pg.items,
                    hasMore = pg.hasMore,
                    loadingMore = false,
                    loadMoreError = null,
                    error = null,
                )
            },
            onFailure = { e ->
                _state.value = cur.copy(
                    firstLoad = false,
                    loadingMore = false,
                    error = e.message,
                )
            },
        )
    }

    /** 只换筛选，不重新发请求。 */
    fun selectCategory(category: String?) {
        if (_state.value.category == category) return
        _state.value = _state.value.copy(category = category)
    }

    /** 翻到底自动续页；同一时间只允许一发。 */
    fun loadMore() {
        val cur = _state.value
        if (cur.firstLoad || cur.loadingMore || !cur.hasMore) return
        val my = epoch
        val page = cursor
        _state.value = cur.copy(loadingMore = true, loadMoreError = null)
        viewModelScope.launch {
            val r = try { feed.page(page) } catch (e: Exception) { Result.failure(e) }
            if (my != epoch) return@launch
            val now = _state.value
            r.fold(
                onSuccess = { pg ->
                    if (pg.items.isEmpty()) {
                        _state.value = now.copy(loadingMore = false, hasMore = false)
                    } else {
                        cursor = page + 1
                        _state.value = now.copy(
                            items = mergeNotices(now.items, pg.items),
                            loadingMore = false,
                            hasMore = pg.hasMore,
                            loadMoreError = null,
                        )
                    }
                },
                onFailure = { e ->
                    _state.value = now.copy(
                        loadingMore = false,
                        loadMoreError = e.message ?: "这一页没拉到",
                    )
                },
            )
        }
    }

    private fun mergeNotices(old: List<NoticeItem>, new: List<NoticeItem>): List<NoticeItem> {
        val seen = HashSet<String>()
        val out = ArrayList<NoticeItem>(old.size + new.size)
        for (item in old + new) {
            val key = item.id.ifBlank { item.title + "|" + item.publishedAt }
            if (seen.add(key)) out += item
        }
        return out.sortedByDescending { it.publishedAt }
    }

    // 详情不再挂在这份状态上：10-22 深夜那条「公告点进去、系统返回手势把整个应用退了」
    // 就是因为详情是列表页就地换内容，导航栈里没有第二页可弹。
    // 现在详情走 Route.NOTICE_DETAIL，自己按 id 取正文（NoticeDetailScreen）。
}
