package com.andaxin.feature.modules

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.andaxin.app.LocalAppGraph
import com.andaxin.core.design.Gap
import com.andaxin.core.design.LocalInk
import com.andaxin.core.design.SecondaryActionButton
import com.andaxin.core.design.SecondaryTextField
import com.andaxin.core.design.Type
import com.andaxin.core.design.appearanceError
import com.andaxin.data.capture.OfficialApi
import com.andaxin.feature.brief.ScaffoldPage
import com.andaxin.feature.web.encodeUrl
import com.andaxin.shell.Chip
import com.andaxin.shell.RowLine
import com.andaxin.shell.SectionTitle
import com.andaxin.shell.Sheet
import kotlinx.coroutines.launch
import org.json.JSONObject

private fun openWeb(open: (String) -> Unit, url: String) {
    if (url.isBlank()) return
    open("web/" + encodeUrl(url))
}

@Composable
private fun Hint(text: String, bad: Boolean = false) {
    if (text.isBlank()) return
    val ink = LocalInk.current
    Text(
        text = text,
        fontSize = Type.meta,
        color = if (bad) appearanceError() else ink.muted,
        modifier = Modifier.fillMaxWidth().padding(vertical = Gap.xs),
    )
}

@Composable
private fun ActionRow(text: String, onClick: () -> Unit, enabled: Boolean = true, destructive: Boolean = false) {
    SecondaryActionButton(onClick = onClick, enabled = enabled, destructive = destructive, modifier = Modifier.fillMaxWidth()) {
        Text(text, fontSize = Type.meta)
    }
}

/**
 * 搜索出来的用户卡片：点姓名行就地展开 queryFriendDetail 资料卡。
 * [action] 是卡片底部的业务按钮（如加好友），展开资料卡不会触发它。
 */
@Composable
private fun SearchUserCard(
    title: String,
    sub: String,
    right: String,
    userCode: String,
    userType: String,
    action: @Composable () -> Unit = {},
) {
    val graph = LocalAppGraph.current
    val scope = rememberCoroutineScope()
    var open by remember { mutableStateOf(false) }
    var profile by remember { mutableStateOf<OfficialApi.FriendProfile?>(null) }
    var profileBusy by remember { mutableStateOf(false) }
    var profileWhy by remember { mutableStateOf("") }
    fun toggle() {
        if (open) { open = false; return }
        if (userCode.isBlank()) { profileWhy = "这个结果没有用户编号"; open = true; return }
        open = true; profile = null; profileWhy = ""; profileBusy = true
        scope.launch {
            val detailResult = graph.official.friendDetail(userCode, userType)
            if (!open) return@launch
            profile = detailResult.getOrNull() ?: graph.official.friendProfile(userCode).getOrNull()
            profileWhy = detailResult.exceptionOrNull()?.message.orEmpty()
            profileBusy = false
        }
    }
    Sheet(modifier = Modifier.fillMaxWidth().padding(bottom = Gap.xs)) {
        RowLine(title = title, sub = sub, right = right, onClick = { toggle() })
        if (open) {
            val d = profile
            when {
                profileBusy -> Hint("正在加载资料卡…")
                d != null -> {
                    SectionTitle("资料卡")
                    listOf(
                        "姓名" to d.name, "昵称" to d.nickname, "学号" to d.code.ifBlank { d.userCode },
                        "分组" to d.groupName, "手机" to d.phone, "学院" to d.college,
                        "性别" to d.gender, "班级职务" to d.title, "邮箱" to d.email,
                    ).filter { it.second.isNotBlank() }.forEach { RowLine(title = it.first, sub = it.second) }
                }
                else -> Hint(profileWhy.ifBlank { "资料卡没取到" }, bad = true)
            }
        }
        action()
    }
}

/** 首页内容：Banner、头条、社区推荐、活动弹窗。对应官方 getBannerList / getNewsThree / findCommunityRecommend / getActivityPopWinList。 */
@Composable
fun CampusFeedScreen(open: (String) -> Unit, onBack: () -> Unit) {
    val graph = LocalAppGraph.current
    val scope = rememberCoroutineScope()
    var feed by remember { mutableStateOf<OfficialApi.HomeContent?>(null) }
    var ad by remember { mutableStateOf<JSONObject?>(null) }
    var bottom by remember { mutableStateOf<List<OfficialApi.BottomService>>(emptyList()) }
    var activity by remember { mutableStateOf<OfficialApi.ActivityBrief?>(null) }
    var why by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    suspend fun load() {
        busy = true
        val r = graph.official.homeContent()
        if (r.isSuccess) { feed = r.getOrThrow(); why = feed?.error.orEmpty() } else why = r.exceptionOrNull()?.message ?: "首页内容没拉到"
        ad = graph.official.advertisement().getOrNull()
        bottom = graph.official.bottomServices().getOrDefault(emptyList())
        activity = graph.official.newActivity().getOrNull()
        busy = false
    }
    LaunchedEffect(Unit) { load() }
    ScaffoldPage("校园资讯", onBack, onRefresh = { load() }) {
        if (busy && feed == null) { Hint("加载中…") }
        Hint(why, bad = true)
        val f = feed
        if (f != null) {
            if (f.popup != null && f.popup.target.isNotBlank()) {
                SectionTitle("活动")
                Sheet(onClick = { openWeb(open, f.popup.target) }) {
                    RowLine(title = f.popup.title.ifBlank { "活动弹窗" }, sub = f.popup.target)
                }
            }
            val adUrl = ad?.optString("imgUrl").orEmpty().ifBlank { ad?.optString("url").orEmpty() }
            if (adUrl.isNotBlank()) {
                SectionTitle("推广")
                Sheet { RowLine(title = ad?.optString("title").orEmpty().ifBlank { "推广位" }, sub = adUrl, onClick = { openWeb(open, adUrl) }) }
            }
            activity?.takeIf { it.name.isNotBlank() }?.let { a ->
                SectionTitle("考勤活动")
                Sheet { RowLine(title = a.name, sub = if (a.reserveState.isNotBlank()) "预约状态 " + a.reserveState else "考勤平台最新活动", right = a.id) }
            }
            if (f.banners.isNotEmpty()) {
                SectionTitle("轮播图")
                f.banners.forEach { b ->
                    Sheet(modifier = Modifier.fillMaxWidth().padding(bottom = Gap.xs)) {
                        RowLine(title = b.title.ifBlank { "Banner" }, sub = b.target, onClick = if (b.target.isNotBlank()) ({ openWeb(open, b.target) }) else null)
                    }
                }
            }
            if (f.news.isNotEmpty()) {
                SectionTitle("头条")
                f.news.forEach { n ->
                    Sheet(modifier = Modifier.fillMaxWidth().padding(bottom = Gap.xs)) {
                        RowLine(title = n.title, sub = listOf(n.source, n.publishedAt).filter { it.isNotBlank() }.joinToString(" · "), onClick = if (n.url.isNotBlank()) ({ openWeb(open, n.url) }) else null)
                    }
                    if (n.summary.isNotBlank()) Text(n.summary, fontSize = Type.meta, color = LocalInk.current.muted, modifier = Modifier.padding(horizontal = Gap.sm, vertical = 2.dp))
                }
            }
            if (f.posts.isNotEmpty()) {
                SectionTitle("社区推荐")
                f.posts.forEach { p ->
                    Sheet(modifier = Modifier.fillMaxWidth().padding(bottom = Gap.xs)) {
                        RowLine(title = p.title, sub = listOf(p.author, p.groupName, p.publishedAt).filter { it.isNotBlank() }.joinToString(" · "), right = if (p.likes > 0) "赞 ${p.likes}" else "")
                        if (p.summary.isNotBlank()) Text(p.summary, fontSize = Type.meta, color = LocalInk.current.muted)
                        if (p.type.isNotBlank()) {
                            ActionRow(if (p.liked) "已赞 · ${p.likes}" else "点赞 · ${p.likes}", {
                                scope.launch {
                                    val me = graph.session.identity()?.userCode.orEmpty()
                                    if (me.isBlank()) { why = "先登录再点赞"; return@launch }
                                    val like = graph.official.likePost(p.id, p.type, me)
                                    if (like.isSuccess) why = "已提交点赞" else why = like.exceptionOrNull()?.message ?: "点赞没成"
                                }
                            })
                        }
                    }
                }
            }
            if (bottom.isNotEmpty()) {
                SectionTitle("服务入口")
                bottom.forEach { b ->
                    Sheet(modifier = Modifier.fillMaxWidth().padding(bottom = Gap.xs)) {
                        RowLine(
                            title = b.name.ifBlank { "服务" },
                            sub = listOf(b.typeNo, b.activityNum).filter { it.isNotBlank() }.joinToString(" · "),
                            right = if (b.newFlag == "1") "新" else "",
                            onClick = if (b.jumpUrl.isNotBlank()) ({ openWeb(open, b.jumpUrl) }) else null,
                        )
                    }
                }
            }
            if (f.banners.isEmpty() && f.news.isEmpty() && f.posts.isEmpty() && bottom.isEmpty()) Hint("这一屏暂时没有内容")
        }
    }
}

/** 全局搜索：queryHome 三类结果 + oneKeyHelp + whetherClick 服务前置检查。 */
@Composable
fun CampusSearchScreen(open: (String) -> Unit, onBack: () -> Unit) {
    val graph = LocalAppGraph.current
    val scope = rememberCoroutineScope()
    var q by remember { mutableStateOf("") }
    var result by remember { mutableStateOf<OfficialApi.SearchResult?>(null) }
    var searchType by remember { mutableStateOf(0) }
    var helpType by remember { mutableStateOf("1") }
    var help by remember { mutableStateOf("") }
    var why by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    fun search() {
        val key = q.trim()
        if (key.isBlank()) { why = "先输关键词"; return }
        scope.launch {
            busy = true; why = ""
            val r = if (searchType == 0) graph.official.search(key) else graph.official.searchOne(key, searchType)
            if (r.isSuccess) result = r.getOrThrow() else why = r.exceptionOrNull()?.message ?: "没搜到"
            busy = false
        }
    }
    fun callHelp() {
        if (helpType.isBlank()) return
        scope.launch {
            val r = graph.official.oneKeyHelp(helpType.trim())
            help = r.getOrNull()?.phone?.takeIf { it.isNotBlank() } ?: (r.exceptionOrNull()?.message ?: "没返回号码")
        }
    }
    fun openService(s: OfficialApi.ServiceHit) {
        scope.launch {
            val gate = graph.official.whetherClick(0)
            if (gate.isSuccess) {
                val g = gate.getOrThrow()
                if (!g.passed) { why = g.message.ifBlank { "这个服务现在不能点" }; return@launch }
                openWeb(open, g.followUpUrl.ifBlank { s.target })
            } else openWeb(open, s.target)
        }
    }
    ScaffoldPage("全局搜索", onBack) {
        Row(horizontalArrangement = Arrangement.spacedBy(Gap.xs), modifier = Modifier.fillMaxWidth()) {
            SecondaryTextField(value = q, onValueChange = { q = it }, placeholder = "姓名 / 学号 / 服务 / 新闻", modifier = Modifier.weight(1f))
            SecondaryActionButton(onClick = { search() }, enabled = !busy, modifier = Modifier.weight(0.3f)) { Text("搜索", fontSize = Type.meta) }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(Gap.xs), modifier = Modifier.fillMaxWidth()) {
            listOf(0 to "全部", 1 to "联系人", 2 to "服务", 3 to "新闻").forEach { (type, label) ->
                Chip(label, searchType == type, onClick = { searchType = type })
            }
        }
        Hint(if (busy) "搜索中…" else why, bad = why.isNotBlank())
        val r = result
        if (r != null) {
            if (r.contacts.isNotEmpty()) {
                SectionTitle("联系人")
                r.contacts.forEach { c ->
                    SearchUserCard(
                        title = c.name,
                        sub = listOf(c.college, c.className, c.title).filter { it.isNotBlank() }.joinToString(" · "),
                        right = c.phone,
                        userCode = c.userCode,
                        userType = c.userType,
                    )
                }
            }
            if (r.services.isNotEmpty()) {
                SectionTitle("服务")
                r.services.forEach { s ->
                    Sheet(modifier = Modifier.fillMaxWidth().padding(bottom = Gap.xs), onClick = { openService(s) }) {
                        RowLine(title = s.name, sub = s.target)
                    }
                }
            }
            if (r.news.isNotEmpty()) {
                SectionTitle("新闻")
                r.news.forEach { n ->
                    Sheet(modifier = Modifier.fillMaxWidth().padding(bottom = Gap.xs), onClick = if (n.url.isNotBlank()) ({ openWeb(open, n.url) }) else null) {
                        RowLine(title = n.title, sub = listOf(n.source, n.publishedAt).filter { it.isNotBlank() }.joinToString(" · "))
                    }
                }
            }
            if (r.contacts.isEmpty() && r.services.isEmpty() && r.news.isEmpty()) Hint("没有结果")
        }
        SectionTitle("一键帮助")
        Sheet {
            RowLine(title = "按类型取联系电话", sub = "typeCode 由官方服务项带入，默认 1")
            Row(horizontalArrangement = Arrangement.spacedBy(Gap.xs), modifier = Modifier.fillMaxWidth()) {
                SecondaryTextField(value = helpType, onValueChange = { helpType = it }, placeholder = "typeCode", modifier = Modifier.weight(1f))
                SecondaryActionButton(onClick = { callHelp() }, modifier = Modifier.weight(0.3f)) { Text("获取", fontSize = Type.meta) }
            }
            if (help.isNotBlank()) Text(help, fontSize = Type.meta, color = LocalInk.current.strong)
        }
    }
}

@Composable
private fun ActionRowPlaceholder() { Spacer(Modifier.height(0.dp)) }

/** 官方旧课表：appService/timeTable.do。现有课表来自 zhxy-csh，这个口保留作官方数据核对。 */
@Composable
fun OfficialTimetableScreen(onBack: () -> Unit) {
    val graph = LocalAppGraph.current
    var data by remember { mutableStateOf<OfficialApi.OfficialTimetable?>(null) }
    var why by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(true) }
    suspend fun load() {
        busy = true
        val r = graph.official.officialTimetable()
        if (r.isSuccess) { data = r.getOrThrow(); why = "" } else why = r.exceptionOrNull()?.message ?: "官方课表没拉到"
        busy = false
    }
    LaunchedEffect(Unit) { load() }
    ScaffoldPage("官方旧课表", onBack, onRefresh = { load() }) {
        Hint(if (busy) "加载中…" else why, bad = why.isNotBlank())
        val d = data
        if (d != null) {
            if (d.week.isNotBlank() || d.classWeek.isNotBlank()) {
                Text(listOf(d.week, d.classWeek).filter { it.isNotBlank() }.joinToString(" · "), fontSize = Type.meta, color = LocalInk.current.muted)
            }
            if (d.slots.isEmpty()) Hint("官方旧课表没有返回课程")
            d.slots.forEach { slot ->
                Sheet(modifier = Modifier.fillMaxWidth().padding(bottom = Gap.xs)) {
                    RowLine(
                        title = slot.course.ifBlank { slot.name.ifBlank { "课程" } },
                        sub = listOf(slot.name, slot.time, slot.teacher, slot.address).filter { it.isNotBlank() }.joinToString(" · "),
                        right = if (slot.startSection.isNotBlank() || slot.endSection.isNotBlank()) slot.startSection + "-" + slot.endSection + "节" else "",
                    )
                }
            }
        }
    }
}

/** 站内消息旧口：msgList / read / notReadCount。 */
@Composable
fun SiteMessageScreen(open: (String) -> Unit, onBack: () -> Unit) {
    val graph = LocalAppGraph.current
    val scope = rememberCoroutineScope()
    var items by remember { mutableStateOf<List<OfficialApi.SiteMessage>>(emptyList()) }
    var pageInfo by remember { mutableStateOf<OfficialApi.MessagePage?>(null) }
    var why by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var serverCounts by remember { mutableStateOf<Pair<Int?, Int?>?>(null) }
    suspend fun load(reset: Boolean) {
        busy = true
        val next = if (reset) 1 else (pageInfo?.currentPage ?: 0) + 1
        serverCounts = graph.official.messageCount().getOrNull()?.count to graph.official.pushCount().getOrNull()
        val r = graph.official.siteMessages(next)
        if (r.isSuccess) {
            val p = r.getOrThrow(); pageInfo = p
            items = if (reset) p.items else items + p.items
            why = ""
        } else why = r.exceptionOrNull()?.message ?: "消息没拉到"
        busy = false
    }
    LaunchedEffect(Unit) { load(true) }
    ScaffoldPage("站内消息", onBack, onRefresh = { load(true) }) {
        Hint(if (busy) "加载中…" else why, bad = why.isNotBlank())
        serverCounts?.let { (oldCount, push) ->
            val bits = buildList {
                oldCount?.let { add("旧消息中心未读 $it 条") }
                push?.let { add("推送未读 $it 条") }
            }
            if (bits.isNotEmpty()) Text(bits.joinToString(" · "), fontSize = Type.meta, color = LocalInk.current.muted)
        }
        if (items.isEmpty() && !busy) Hint("暂时没有站内消息")
        items.forEach { m ->
            Sheet(modifier = Modifier.fillMaxWidth().padding(bottom = Gap.xs), onClick = {
                scope.launch {
                    if (!m.read) graph.official.readSiteMessage(m.id)
                    if (m.extend.startsWith("http")) {
                        val gate = graph.official.groupMsgAuthority(m.extend)
                        if (gate.getOrNull() == true) openWeb(open, m.extend) else why = gate.exceptionOrNull()?.message ?: "这条消息没有打开权限"
                    }
                }
            }) {
                RowLine(title = m.title, sub = m.content, right = if (m.read) "" else "未读")
            }
        }
        if (pageInfo?.hasNextPage == true) {
            ActionRow(if (busy) "加载中…" else "加载更多", { scope.launch { load(false) } }, enabled = !busy)
        }
    }
}

/** 好友与好友分组：newFriendList / friendsList / myGroupList / queryNewFriends / addFriend / deleteFriend / newMyGroup / removeMyGroup。 */
@Composable
fun FriendsScreen(onBack: () -> Unit) {
    val graph = LocalAppGraph.current
    val scope = rememberCoroutineScope()
    var tab by remember { mutableStateOf(0) }
    var groups by remember { mutableStateOf<List<OfficialApi.FriendGroup>>(emptyList()) }
    var friendsByGroup by remember { mutableStateOf<Map<String, List<OfficialApi.FriendUser>>>(emptyMap()) }
    var requests by remember { mutableStateOf<List<OfficialApi.FriendUser>>(emptyList()) }
    var requestCount by remember { mutableStateOf(0) }
    var results by remember { mutableStateOf<List<OfficialApi.FriendUser>>(emptyList()) }
    var keyword by remember { mutableStateOf("") }
    var newGroup by remember { mutableStateOf("") }
    var why by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var selected by remember { mutableStateOf<OfficialApi.FriendUser?>(null) }
    var profile by remember { mutableStateOf<OfficialApi.FriendProfile?>(null) }
    var detail by remember { mutableStateOf<OfficialApi.FriendProfile?>(null) }
    var confirmDelete by remember { mutableStateOf(false) }
    suspend fun load() {
        busy = true; why = ""
        val gr = graph.official.friendGroups()
        if (gr.isSuccess) {
            groups = gr.getOrThrow()
            val map = mutableMapOf<String, List<OfficialApi.FriendUser>>()
            groups.forEach { g ->
                val fr = graph.official.friends(g.id)
                if (fr.isSuccess) map[g.id] = fr.getOrThrow().map { it.copy(groupId = g.id, groupName = g.name) }
            }
            friendsByGroup = map
        } else why = gr.exceptionOrNull()?.message ?: "好友分组没拉到"
        requests = graph.official.friendRequests().getOrDefault(emptyList())
        requestCount = graph.official.newFriendCount().getOrDefault(0)
        busy = false
    }
    fun search() {
        val key = keyword.trim()
        if (key.isBlank()) { why = "先输姓名或学号"; return }
        scope.launch { busy = true; val r = graph.official.searchFriends(key); results = r.getOrDefault(emptyList()); why = r.exceptionOrNull()?.message.orEmpty(); busy = false }
    }
    LaunchedEffect(Unit) { load() }
    ScaffoldPage("好友与分组", onBack, onRefresh = { load() }) {
        Row(horizontalArrangement = Arrangement.spacedBy(Gap.xs), modifier = Modifier.fillMaxWidth()) {
            Chip("好友", tab == 0, onClick = { tab = 0 })
            Chip("申请" + if (requestCount > 0) " $requestCount" else "", tab == 1, onClick = { tab = 1 })
            Chip("找人", tab == 2, onClick = { tab = 2 })
            Chip("分组", tab == 3, onClick = { tab = 3 })
        }
        Hint(if (busy) "处理中…" else why, bad = why.isNotBlank())
        if (tab == 0) {
            val all = groups.flatMap { g -> friendsByGroup[g.id].orEmpty() }
            if (all.isEmpty() && !busy) Hint("还没有好友")
            all.forEach { friend ->
                Sheet(modifier = Modifier.fillMaxWidth().padding(bottom = Gap.xs), onClick = {
                    selected = friend; confirmDelete = false
                    scope.launch {
                        profile = graph.official.friendProfile(friend.userCode).getOrNull()
                        detail = graph.official.friendDetail(friend.userCode, friend.userType).getOrNull()
                    }
                }) { RowLine(title = friend.name, sub = listOf(friend.groupName, friend.department, friend.nickname).filter { it.isNotBlank() }.joinToString(" · "), right = if (friend.newFriend) "新" else "") }
            }
            val sel = selected
            if (sel != null) {
                SectionTitle("好友设置")
                Sheet {
                    RowLine(title = sel.name, sub = profile?.let { listOf(it.groupName, it.nickname).filter { v -> v.isNotBlank() }.joinToString(" · ") }.orEmpty(), right = sel.userCode)
                    detail?.let { d ->
                        listOf(d.phone, d.college, d.gender, d.title, d.email).filter { it.isNotBlank() }.forEach { RowLine(title = it) }
                    }
                    groups.filter { it.id != sel.groupId }.forEach { g ->
                        ActionRow("移到分组：${g.name}", {
                            scope.launch {
                                val r = graph.official.moveFriend(sel.userCode, sel.groupId, g.id, g.name)
                                why = r.exceptionOrNull()?.message.orEmpty()
                                if (r.isSuccess) load()
                            }
                        })
                    }
                    ActionRow(if (confirmDelete) "再点一次确认删除" else "删除好友", {
                        if (!confirmDelete) { confirmDelete = true; return@ActionRow }
                        scope.launch {
                            val r = graph.official.deleteFriend(sel.userCode)
                            why = r.exceptionOrNull()?.message.orEmpty()
                            if (r.isSuccess) { selected = null; load() }
                        }
                    }, destructive = true)
                }
            }
        }
        if (tab == 1) {
            if (requests.isEmpty()) Hint("没有新的好友申请")
            requests.forEach { r ->
                Sheet(modifier = Modifier.fillMaxWidth().padding(bottom = Gap.xs)) {
                    RowLine(title = r.name, sub = listOf(r.department, r.nickname).filter { it.isNotBlank() }.joinToString(" · "), right = r.userCode)
                    ActionRow("同意申请", {
                        scope.launch {
                            val res = graph.official.acceptFriend(r.userCode, r.userType, r.groupId)
                            why = res.exceptionOrNull()?.message.orEmpty()
                            if (res.isSuccess) load()
                        }
                    })
                }
            }
        }
        if (tab == 2) {
            Row(horizontalArrangement = Arrangement.spacedBy(Gap.xs), modifier = Modifier.fillMaxWidth()) {
                SecondaryTextField(value = keyword, onValueChange = { keyword = it }, placeholder = "姓名或学号", modifier = Modifier.weight(1f))
                SecondaryActionButton(onClick = { search() }, enabled = !busy, modifier = Modifier.weight(0.3f)) { Text("查找", fontSize = Type.meta) }
            }
            results.forEach { u ->
                SearchUserCard(
                    title = u.name,
                    sub = listOf(u.department, u.nickname).filter { it.isNotBlank() }.joinToString(" · "),
                    right = u.userCode,
                    userCode = u.userCode,
                    userType = u.userType,
                ) {
                    ActionRow("加好友", { scope.launch { val res = graph.official.applyFriend(u.userCode, u.userType); why = res.exceptionOrNull()?.message ?: "已发送申请"; } })
                }
            }
        }
        if (tab == 3) {
            groups.forEach { g ->
                Sheet(modifier = Modifier.fillMaxWidth().padding(bottom = Gap.xs)) {
                    RowLine(title = g.name, sub = g.id)
                    ActionRow("删除这个分组", { scope.launch { val r = graph.official.deleteFriendGroup(g.id); why = r.exceptionOrNull()?.message.orEmpty(); if (r.isSuccess) load() } }, destructive = true)
                }
            }
            SectionTitle("新建分组")
            Sheet {
                SecondaryTextField(value = newGroup, onValueChange = { newGroup = it }, placeholder = "分组名称")
                ActionRow("新建", { scope.launch { val r = graph.official.addFriendGroup(newGroup.trim()); why = r.exceptionOrNull()?.message.orEmpty(); if (r.isSuccess) { newGroup = ""; load() } } }, enabled = newGroup.isNotBlank())
            }
        }
    }
}

/** 群详情 / 成员 / 公告管理。群 ID 必须从班级群列表带进来，空 imGroupId 不猜。 */
@Composable
fun GroupManageScreen(groupId: String, groupType: String, imGroupId: String, initialName: String, onBack: () -> Unit) {
    val graph = LocalAppGraph.current
    val scope = rememberCoroutineScope()
    var detail by remember { mutableStateOf<OfficialApi.GroupDetail?>(null) }
    var notices by remember { mutableStateOf<List<OfficialApi.GroupNotice>>(emptyList()) }
    var why by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var nameDraft by remember { mutableStateOf(initialName) }
    var noticeDraft by remember { mutableStateOf("") }
    var memberCode by remember { mutableStateOf("") }
    var memberType by remember { mutableStateOf("1") }
    var expanded by remember { mutableStateOf<OfficialApi.GroupNotice?>(null) }
    var confirmExit by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    suspend fun load() {
        busy = true; why = ""
        val d = graph.official.groupDetail(groupId, groupType, imGroupId)
        if (d.isSuccess) {
            var value = d.getOrThrow()
            if (value.members.isEmpty()) value = value.copy(members = graph.official.queryGroupMembers(groupId, groupType).getOrDefault(emptyList()))
            if (value.groupName.isBlank() && imGroupId.isNotBlank()) {
                val info = graph.official.groupInfo(imGroupId).getOrNull()
                val n = info?.optString("groupName").orEmpty()
                if (n.isNotBlank()) value = value.copy(groupName = n)
            }
            detail = value
            if (nameDraft.isBlank()) nameDraft = value.groupName
        } else why = d.exceptionOrNull()?.message ?: "群详情没拉到"
        notices = graph.official.groupNotices(groupId).getOrDefault(emptyList())
        busy = false
    }
    LaunchedEffect(groupId, groupType, imGroupId) { load() }
    ScaffoldPage(detail?.groupName?.takeIf { it.isNotBlank() } ?: initialName.ifBlank { "群详情" }, onBack, onRefresh = { load() }) {
        Hint(if (busy) "加载中…" else why, bad = why.isNotBlank())
        val d = detail
        if (d != null) {
            SectionTitle("群信息")
            Sheet {
                RowLine(title = d.groupName.ifBlank { initialName }, sub = "群号 ${d.groupId.ifBlank { groupId }}", right = "类型 ${d.groupType.ifBlank { groupType }}")
                if (d.ownerName.isNotBlank()) RowLine(title = "群主", sub = d.ownerName)
                if (d.deptName.isNotBlank()) RowLine(title = "部门", sub = d.deptName)
                RowLine(title = "建群", sub = listOf(d.createUserName, d.createDate).filter { it.isNotBlank() }.joinToString(" · "))
                if (d.notice.isNotBlank()) Text(d.notice, fontSize = Type.meta, color = LocalInk.current.body)
            }
            SectionTitle("改名")
            Sheet {
                SecondaryTextField(value = nameDraft, onValueChange = { nameDraft = it }, placeholder = "群名称")
                ActionRow("保存群名", { scope.launch { val r = graph.official.updateGroupName(groupId, groupType, imGroupId, nameDraft.trim()); why = r.exceptionOrNull()?.message.orEmpty(); if (r.isSuccess) load() } }, enabled = nameDraft.isNotBlank())
            }
            SectionTitle("群公告")
            Sheet {
                SecondaryTextField(value = noticeDraft, onValueChange = { noticeDraft = it }, placeholder = "写一条群公告")
                ActionRow("发布公告", { scope.launch { val r = graph.official.createGroupNotice(groupId, noticeDraft.trim()); why = r.exceptionOrNull()?.message.orEmpty(); if (r.isSuccess) { noticeDraft = ""; load() } } }, enabled = noticeDraft.isNotBlank())
            }
            notices.forEach { n ->
                Sheet(modifier = Modifier.fillMaxWidth().padding(bottom = Gap.xs)) {
                    RowLine(title = n.content.take(60), sub = listOf(n.createUserName, n.createDate).filter { it.isNotBlank() }.joinToString(" · "), onClick = { scope.launch { expanded = graph.official.groupNoticeDetail(n.id).getOrNull() } })
                    if (expanded?.id == n.id) Text(expanded?.content.orEmpty(), fontSize = Type.meta, color = LocalInk.current.body)
                    ActionRow("删除公告", { scope.launch { val r = graph.official.deleteGroupNotice(n.id); why = r.exceptionOrNull()?.message.orEmpty(); if (r.isSuccess) load() } }, destructive = true)
                }
            }
            SectionTitle("成员 ${d.members.size}")
            d.members.forEach { m ->
                Sheet(modifier = Modifier.fillMaxWidth().padding(bottom = Gap.xs)) {
                    RowLine(title = m.name, sub = listOf(m.roleName, m.nickname, m.userCode).filter { it.isNotBlank() }.joinToString(" · "), right = if (m.isOwner) "群主" else "")
                    if (!m.isOwner) Row(horizontalArrangement = Arrangement.spacedBy(Gap.xs), modifier = Modifier.fillMaxWidth()) {
                        Chip(if (m.role == "2") "取消管理员" else "设为管理员", false) { scope.launch { val r = graph.official.setGroupAdmin(m.userCode, groupId, groupType, imGroupId, m.role != "2"); why = r.exceptionOrNull()?.message.orEmpty(); if (r.isSuccess) load() } }
                        Chip("移出", false) { scope.launch { val r = graph.official.removeGroupMember(groupId, groupType, imGroupId, listOf(m.userCode to m.userType)); why = r.exceptionOrNull()?.message.orEmpty(); if (r.isSuccess) load() } }
                    }
                }
            }
            SectionTitle("加成员")
            Sheet {
                Row(horizontalArrangement = Arrangement.spacedBy(Gap.xs), modifier = Modifier.fillMaxWidth()) {
                    SecondaryTextField(value = memberCode, onValueChange = { memberCode = it }, placeholder = "学号/工号", modifier = Modifier.weight(1f))
                    SecondaryTextField(value = memberType, onValueChange = { memberType = it }, placeholder = "userType", modifier = Modifier.weight(0.4f))
                }
                ActionRow("加入本群", { scope.launch { val r = graph.official.addGroupMember(groupId, groupType, imGroupId, listOf(memberCode.trim() to memberType.trim())); why = r.exceptionOrNull()?.message.orEmpty(); if (r.isSuccess) { memberCode = ""; load() } } }, enabled = memberCode.isNotBlank())
            }
            SectionTitle("退出 / 解散")
            Sheet {
                ActionRow(if (confirmExit) "再点一次确认退群" else "退出本群", { if (!confirmExit) { confirmExit = true; return@ActionRow }; scope.launch { val r = graph.official.leaveGroup(groupId, groupType, imGroupId); why = r.exceptionOrNull()?.message.orEmpty(); if (r.isSuccess) onBack() } }, destructive = true)
                ActionRow(if (confirmDelete) "再点一次确认解散" else "解散本群", { if (!confirmDelete) { confirmDelete = true; return@ActionRow }; scope.launch { val r = graph.official.deleteGroup(groupId, groupType, imGroupId); why = r.exceptionOrNull()?.message.orEmpty(); if (r.isSuccess) onBack() } }, destructive = true)
            }
        }
    }
}
