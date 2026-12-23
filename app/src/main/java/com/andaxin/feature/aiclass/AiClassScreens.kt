package com.andaxin.feature.aiclass

import com.andaxin.core.design.SecondaryTextField
import com.andaxin.core.design.SecondaryActionButton
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import kotlinx.coroutines.launch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import kotlinx.coroutines.delay
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.andaxin.shell.LoadWhy
import com.andaxin.shell.pressClick
import com.andaxin.app.LocalAppGraph
import com.andaxin.core.chat.BetaTools
import com.andaxin.core.design.Gap
import com.andaxin.core.design.appearanceError
import com.andaxin.core.design.appearanceOnPrimary
import com.andaxin.core.design.appearancePrimary
import com.andaxin.core.design.appearanceSurfaceVariant
import com.andaxin.core.design.LocalInk
import com.andaxin.core.design.Palette
import com.andaxin.core.design.Radius
import com.andaxin.core.net.RemoteImage
import com.andaxin.data.capture.AiAttendance
import com.andaxin.data.capture.AiCourse
import com.andaxin.data.capture.AiHomeworkDetail
import com.andaxin.data.capture.AiItem
import com.andaxin.data.capture.AiStudentWork
import com.andaxin.data.capture.GroupId
import com.andaxin.feature.brief.ScaffoldPage
import com.andaxin.shell.Hairline
import com.andaxin.shell.Sheet
import com.andaxin.shell.Chip
import com.andaxin.core.design.Type
import io.github.neoruaa.glasmio.icons.GlasmioIcon

/*
 * AI 课堂的两屏：课程列表 + 课堂详情（课件 / 直录播 / 考勤 / 上课 / 小组）。
 *
 * 这一屏以前是四栏编出来的假条目（「第 3 讲 · 直播回看 42:10」「随堂投票 · 未开始」），
 * 其中**投票那一栏 FIF 根本没有这个接口** —— 那是凭空多出来的一格，整个删了。
 * 现在每一栏都真去发请求：先过 FIF 的单点登录，再按栏拉，谁先回来谁先落状态；
 * 拉不到就把服务端/网络给的原话显示在那一栏里，不拿占位条目填空。
 */

@Immutable
private data class Load(
    val busy: Boolean = true,
    val items: List<AiItem> = emptyList(),
    val why: String? = null,
    /** 直录播那一栏是按周次拉的，缓存要连着周次一起记 —— 不然切了周次还显示上一周那批。 */
    val week: String = "",
)

private const val TAB_COURSEWARE = 0
private const val TAB_LIVE = 1
private const val TAB_SIGN = 2
private const val TAB_CLASS = 3
private const val TAB_GROUP = 4
private const val TAB_OTHER = 5
private const val TAB_MEMBER = 6
private const val TAB_NOTE = 7
private const val TAB_CHAPTER = 8
private const val TAB_HOMEWORK = 9

/**
 * 拉不到的原因写成一句人话。
 *
 * 我们自己抛的那些本来就带中文（"单点登录没回 token…"），直接原话显示；
 * 剩下没 message 的那些（网络、线程、JSON）光秃秃一个英文类名摆在那儿，谁看得懂。
 */
private fun whyOf(t: Throwable): String =
    t.message?.takeIf { it.isNotBlank() } ?: "没连上 AI 课堂平台（${t.javaClass.simpleName}）"

/** 服务端作业正文是 HTML；没有富文本渲染器，先把它还原成干净的纯文本再摆出来。 */
private fun hwPlain(html: String): String =
    html.replace("<br>", "\n").replace("<br/>", "\n").replace("<br />", "\n")
        .replace(Regex("</p>", RegexOption.IGNORE_CASE), "\n")
        .replace(Regex("<[^>]*>"), "")
        .replace("&nbsp;", " ").replace("&lt;", "<").replace("&gt;", ">")
        .replace("&quot;", "\"").replace("&#39;", "'").replace("&amp;", "&")
        .trim()

/**
 * 一个群聊入口。只从服务端真给的 [GroupId.imGroupId] 开聊；
 * 群没开通会话就把状态写清楚，不挂一个点了没反应的按钮。
 */
private fun chatItem(g: GroupId, label: String): AiItem {
    val im = g.imGroupId
    return AiItem(
        id = "chat:" + g.id,
        title = "$label · ${g.name.ifBlank { BetaTools.groupChatTitle }}",
        // 这一行的文案归 flavor：稳定版不生成群聊条目，那几句话也不该进正式版的包。
        sub = if (im.isNullOrBlank()) BetaTools.groupChatNoSessionSub else BetaTools.groupChatSubtitle,
        right = if (im.isNullOrBlank()) BetaTools.groupChatNoSessionRight else BetaTools.groupChatRight,
        extra = buildMap {
            put("info", "true")
            if (!im.isNullOrBlank()) {
                put("chatId", im)
                put("chatTitle", g.name)
            }
        },
    )
}

/**
 * FIF 那几发**首发回空是常态** —— 他的原话：「如果 null 了退出来刷新一下就好了，这很正常」。
 * 既然重进一次就好，那就不该让人退出去重进：回空或者失败就自己再拉一次，只多这一次。
 *
 * 三条边界：① 只重试一次，别做成轮询（真没内容时会白烧流量）；② 这里全是读口，
 * 写口一律不走这条路；③ 第二次还是空，就照第一次的结论说 —— 空和挂的措辞由调用方定，
 * 这一层只负责"别拿一次抽风当结论"。
 */
private suspend fun loadPastFirstBlip(
    once: suspend () -> Result<List<AiItem>>,
): Result<List<AiItem>> {
    val first = once()
    if (first.getOrNull()?.isNotEmpty() == true) return first
    delay(700)
    val second = once()
    return if (second.getOrNull()?.isNotEmpty() == true) second
    else if (first.isSuccess) first else second
}

@Composable
fun CourseDetailScreen(courseId: String, open: (String) -> Unit, onBack: () -> Unit) {
    val graph = LocalAppGraph.current
    val ink = LocalInk.current
    var tab by remember { mutableIntStateOf(TAB_COURSEWARE) }
    val loads = remember { mutableStateMapOf<Int, Load>() }
    var course by remember { mutableStateOf<AiCourse?>(null) }
    // 考勤那一栏除了记录还要五个计数，单独存一份，别把它们塞进 AiItem 的标题里凑数
    var att by remember { mutableStateOf<AiAttendance?>(null) }
    /**
     * 直录播的周次筛选。候选来自 `getWeekList`（实测 22 个整数 + currentWeek=8），
     * `week` 空串就是"全部周"—— 那才是抓包里官方一直发的值，默认必须停在它上面。
     */
    var weeks by remember { mutableStateOf<List<Int>>(emptyList()) }
    var week by remember { mutableStateOf("") }
    // 章节那一栏点开某一节之后，"这一节挂了什么"放在这里
    var picked by remember { mutableStateOf<AiItem?>(null) }
    var sectionItems by remember { mutableStateOf<List<AiItem>?>(null) }
    var sectionWhy by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(courseId, tab, week) {
        val cached = loads[tab]
        // 直录播换了周次必须重发：拿上一周那批当缓存，界面看着就是"筛选生效了但其实没有"
        if (cached?.items?.isNotEmpty() == true && (tab != TAB_LIVE || cached.week == week)) return@LaunchedEffect
        loads[tab] = Load(busy = true, week = week)
        val c = course ?: graph.aiCourses.find(courseId).also { course = it }
        if (c == null) {
            loads[tab] = Load(busy = false, why = "课表里没找到这门课，回列表重进一次。")
            return@LaunchedEffect
        }
        val emptyWhy = when (tab) {
            TAB_COURSEWARE -> "这一门没有课件。"
            TAB_LIVE -> "这一门没有直录播记录。"
            TAB_SIGN -> "这门课没有签到。"
            TAB_CLASS -> "这个学期还没有开课记录。"
            TAB_OTHER -> "没有其他资源。"
            TAB_MEMBER -> "没有成员信息。"
            TAB_NOTE -> "还没有笔记。"
            TAB_CHAPTER -> "这一门没有章节。"
            TAB_HOMEWORK -> "这一门没有作业。"
            else -> "这门课还没建小组。"
        }
        loads[tab] = loadPastFirstBlip {
            when (tab) {
                TAB_HOMEWORK -> graph.fifApi.homeworkList(c.courseId, c.teachClassId).map { list ->
                    list.map { hw ->
                        AiItem(
                            id = hw.id,
                            title = hw.title.ifBlank { "未命名作业" },
                            sub = hw.endTime,
                            right = hw.statusText,
                            extra = mapOf("teachClassId" to c.teachClassId),
                        )
                    }
                }

                TAB_COURSEWARE -> graph.fif.ensure().mapCatching { ids ->
                    graph.fifApi.courseware(c.courseId, c.teachClassId, ids.memberUserId)
                }

                // 「其他资源」和「教学课件」是同一条口，只有 resourceType 不同（1 / 2）—— 现打定的
                TAB_OTHER -> graph.fif.ensure().mapCatching { ids ->
                    graph.fifApi.courseware(c.courseId, c.teachClassId, ids.memberUserId, resourceType = "2")
                }

                TAB_NOTE -> graph.fif.ensure().mapCatching { ids ->
                    // 笔记在**独立域名 + 独立信封**（status 是 int 1），所以单独一个 client
                    graph.notes.notes(ids.memberUserId, ids.schoolId).getOrThrow().first.map {
                        AiItem(it.id, it.title, it.sub, it.right)
                    }
                }

                TAB_MEMBER -> graph.fif.ensure().mapCatching {
                    // 教师和学生是两套条目形状（教师多 userId、学生多 phone/email），所以分两发再拼
                    graph.fifApi.members(c.teachClassId, student = false) +
                        graph.fifApi.members(c.teachClassId, student = true)
                }

                TAB_LIVE -> graph.fif.ensure().mapCatching {
                    if (weeks.isEmpty()) weeks = graph.fifApi.weekList().second
                    // termId 要 FIF 那侧 32 位学期 id，从学期列表里 selected 那条拿
                    graph.fifApi.liveRecords(
                        c.courseId, c.teachClassId, graph.aiCourses.currentTerm()?.id ?: "", weekNum = week,
                    )
                }

                TAB_CHAPTER -> graph.fif.ensure().mapCatching {
                    // 章节树两层（章 / 节），键名与坑见 `FifApi.chapters` 顶上那段取证
                    graph.fifApi.chapters(c.teachClassId).map { ch ->
                        AiItem(
                            id = ch.id,
                            title = ch.title,
                            sub = when {
                                ch.level == 1 -> ""
                                ch.relCourseId.isNotBlank() -> "资源课号 ${ch.relCourseId}"
                                else -> ""
                            },
                            right = when {
                                ch.locked -> "没解锁"
                                ch.items > 0 -> "${ch.learned}/${ch.items}"
                                ch.finished -> "学完"
                                else -> ""
                            },
                            // level 与 leaf 带着渲染用：章不加缩进、节才能点开
                            extra = mapOf("level" to ch.level.toString(), "leaf" to (ch.level > 1).toString()),
                        )
                    }
                }

                TAB_SIGN -> graph.fif.ensure().mapCatching { ids ->
                    // 签到这一族要的是 8 位短学号 + 19 位班号，跟课件那族用的 32 位成员 id 不是一回事
                    att = graph.fifApi.attendance(ids.studentId, c.teachClassId)
                    att?.records.orEmpty()
                }

                TAB_CLASS -> graph.fif.ensure().mapCatching { ids ->
                    // 开课记录那发要 termId（32 位学期 id），跟直录播用的是同一个
                    graph.fifApi.courseRecords(c.teachClassId, graph.aiCourses.currentTerm()?.id ?: "", ids.memberUserId)
                }

                else -> graph.fif.ensure().mapCatching { ids ->
                    val gs = graph.fifApi.groups(c.teachClassId)
                    // 群聊只认服务端给的稳定 id：课程班号、以及每个活动小组自己的 id。
                    // 对不上就明确写「暂未关联」，绝不拿名字去猜归属。
                    val chatRes = graph.im.chatIndex()
                    val chats = chatRes.getOrDefault(emptyMap())
                    buildList {
                        // 群聊整块是 Beta 专属（那一屏走环信）：稳定版不生成**任何**群聊条目 ——
                        // 连「群聊 · 暂未关联」那条说明都不列，正式版的 AI 课堂里没有群聊这一类。
                        if (BetaTools.hasGroupChat) {
                            chats[c.teachClassId]?.let { add(chatItem(it, "课程群聊")) }
                            gs.forEach { g -> chats[g.id]?.let { add(chatItem(it, "小组群聊 · ${g.title}")) } }
                            if (none { it.extra["chatId"] != null }) {
                                add(
                                    AiItem(
                                        id = "chat:none",
                                        title = if (chatRes.isFailure) "群聊 · 读取失败" else "群聊 · 暂未关联",
                                        sub = if (chatRes.isFailure) {
                                            "群聊数据没拉到，稍后重进小组页再试"
                                        } else {
                                            "服务端没有给出与本课程或小组对应的稳定群 ID"
                                        },
                                        extra = mapOf("info" to "true"),
                                    ),
                                )
                            }
                        }
                        if (gs.isNotEmpty()) {
                            val (mine, members) = graph.fifApi.myGroup(c.teachClassId, ids.memberUserId, gs.first().id)
                            mine?.let { add(AiItem(it.id, "我的小组 · ${it.title}", it.sub, it.right, extra = mapOf("info" to "true"))) }
                            addAll(members)
                        }
                    }
                }
            }
            }.fold(
                onSuccess = { list ->
                    Load(
                        busy = false,
                        items = list,
                        week = if (tab == TAB_LIVE) week else "",
                        why = when {
                            list.isNotEmpty() -> null
                            tab == TAB_SIGN && att?.evidenced == false ->
"这次没拿到签到统计，别当缺勤看。"
                            else -> emptyWhy
                        },
                    )
                },
                onFailure = { Load(busy = false, why = whyOf(it)) },
            )
    }

    /**
     * 点开某一节，才去问这一节挂了什么。
     *
     * 那五发（课件 / 微课 / 试卷 / 话题 / 直录播 id）**响应全没有实样** —— 现存抓包里每一条都回 `data:""`，
     * 所以字段名是按候选键轮的，见 `FifApi.subsectionItems`。
     * 也正因为这样，这一发只在人主动点开时发，不在进课程那一屏时预拉。
     */
    LaunchedEffect(picked?.id) {
        val p = picked ?: return@LaunchedEffect
        val c = course ?: return@LaunchedEffect
        sectionWhy = null
        graph.fif.ensure().mapCatching { ids ->
            graph.fifApi.subsectionItems(
                c.courseId, c.teachClassId, p.id,
                graph.aiCourses.currentTerm()?.id ?: "", ids.memberUserId,
            )
        }.fold(
            onSuccess = { sectionItems = it },
            onFailure = { sectionWhy = it.message ?: "这一节那五发没通" },
        )
    }

    ScaffoldPage(title = course?.name ?: "课堂详情", onBack = onBack) {
        // 九个 tab 一排放不下，横向可滑；顺序照官方那套（课件在前、成员与笔记殿后、章节最后）
        Row(
            horizontalArrangement = Arrangement.spacedBy(Gap.sm),
            modifier = Modifier.horizontalScroll(rememberScrollState()),
        ) {
            listOf("课件", "直录播", "考勤", "上课", "小组", "其他资源", "成员", "笔记", "章节", "作业").forEachIndexed { i, name ->
                Chip(name, i == tab) { tab = i }
            }
        }
        Spacer(Modifier.height(Gap.md))

        /*
         * 周次那一排只在直录播这一栏出现。「全部」必须留在第一个并且是默认 ——
         * 抓包里官方自己发的 `weekNum` 一直是空串，那才是它验证过的档位；
         * 选具体某一周是我们加的用法，服务端认不认，得装机看了才知道。
         */
        if (tab == TAB_LIVE && weeks.isNotEmpty()) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(Gap.sm),
                modifier = Modifier.horizontalScroll(rememberScrollState()),
            ) {
                Chip("全部", week == "") { week = "" }
                weeks.forEach { w -> Chip("第 $w 周", week == w.toString()) { week = w.toString() } }
            }
            Spacer(Modifier.height(Gap.md))
        }

        val state = loads[tab] ?: Load()

        if (tab == TAB_SIGN && att != null) {
            SignCounts(att!!)
            Spacer(Modifier.height(Gap.md))
        }

        when {
            state.busy -> Text("正在拉…", fontSize = Type.body, color = ink.faint)
            state.items.isNotEmpty() -> state.items.forEach { item ->
                // 能点进去的只有两栏：直录播进播放器、章节里的"节"展开它挂的内容。
                // 其余栏的条目没有下一步，给它们挂个不会响的 clickable 比不挂更坏（点了没反应看着像坏了）
                val live = tab == TAB_LIVE
                val homework = tab == TAB_HOMEWORK
                val section = tab == TAB_CHAPTER && item.extra["leaf"] == "true"
                // 课件/其他资源：点进去看页 —— 一条 PPT 在官方那边是"一页一图"（`viewCoursewareTeacher`）。
                // 原文件那条直链（列表这一发就带着）顺手递一手，进去才有"下载原文件"那颗按钮 ——
                // 10-27 他一句「为什么不提供 ppt 下载按钮」，当时我只做了页图那条，把下载整条漏了。
                val paper = (tab == TAB_COURSEWARE || tab == TAB_OTHER) &&
                    !item.extra["resourceId"].isNullOrBlank()
                // Beta 专属：群聊那一格在稳定版压根不列出来，所以这里也不会有 chatId。
                val chatId = if (BetaTools.hasGroupChat) item.extra["chatId"].orEmpty() else ""
                Sheet(
                    modifier = Modifier
                        .padding(bottom = Gap.sm)
                        .then(
                            when {
                                homework -> Modifier.pressClick {
                                    open(
                                        "aiclass/homework/" + android.net.Uri.encode(item.id) +
                                            "/" + android.net.Uri.encode(item.extra["teachClassId"].orEmpty())
                                    )
                                }
                                chatId.isNotBlank() -> Modifier.pressClick {
                                    open(
                                        BetaTools.routeGroupChatPrefix +
                                            android.net.Uri.encode(chatId) +
                                            "?title=" + android.net.Uri.encode(item.extra["chatTitle"].orEmpty()),
                                    )
                                }
                                live -> Modifier.pressClick { open("aiclass/play/${item.id}") }
                                paper -> Modifier.pressClick {
                                    val rid = item.extra["resourceId"].orEmpty()
                                    val cid = item.extra["coursewareId"].orEmpty()
                                    val tcid = course?.teachClassId.orEmpty()
                                    graph.coursewareFile.value =
                                        (item.extra["url"].orEmpty() to item.extra["isDownload"].orEmpty())
                                    open(
                                        "aiclass/paper/$rid/$cid/$tcid?title=" +
                                            android.net.Uri.encode(item.title)
                                    )
                                }
                                section -> Modifier.pressClick {
                                    picked = if (picked?.id == item.id) null else item
                                    sectionItems = null
                                    sectionWhy = null
                                }
                                else -> Modifier
                            }
                        ),
                ) {
                    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Gap.xs)) {
                        Column(Modifier.fillMaxWidth()) {
                            // 章顶格、节缩进一格：层级就靠这一下看出来，不靠我们自己编号
                            Text(
                                text = item.title,
                                lineHeight = Type.bodyLine,
                                fontSize = if (item.extra["level"] == "1") Type.title else Type.body,
                                fontWeight = if (item.extra["level"] == "1") FontWeight.Medium else FontWeight.Normal,
                                color = ink.strong,
                                modifier = Modifier.padding(
                                    start = if (item.extra["level"] == "1") 0.dp else Gap.md,
                                ),
                            )
                            if (item.sub.isNotBlank()) {
                                Spacer(Modifier.height(Gap.xs))
                                Text(
                                    text = item.sub,
                                    fontSize = Type.meta,
                                    color = ink.muted,
                                    modifier = Modifier.padding(start = if (item.extra["level"] == "1") 0.dp else Gap.md),
                                )
                            }
                            // 点开了就把这一节的内容直接长在它下面，不另开一屏
                            if (section && picked?.id == item.id) {
                                Spacer(Modifier.height(Gap.sm))
                                when {
                                    sectionItems == null && sectionWhy == null -> Text("…", fontSize = Type.meta, color = ink.faint)
                                    sectionWhy != null -> Text(sectionWhy!!, fontSize = Type.meta, color = appearanceError())
                                    sectionItems!!.isEmpty() -> Text(
                                        "这一节没有内容。",
                                        fontSize = Type.meta, color = ink.faint,
                                    )
                                    else -> sectionItems!!.forEach { s ->
                                        Column(Modifier.fillMaxWidth().padding(vertical = Gap.xs), verticalArrangement = Arrangement.spacedBy(Gap.xxs)) {
                                            Text(s.title, fontSize = Type.body, color = ink.body)
                                            if (s.right.isNotBlank()) Text(s.right, fontSize = Type.meta, color = ink.muted)
                                        }
                                    }
                                }
                            }
                        }
                        if (item.right.isNotBlank()) {
                            Text(item.right, fontSize = Type.meta,
                                    color = if (ink.dark) Palette.NightTeal else Palette.TealInk)
                        }
                    }
                }
            }
            else -> Text(state.why ?: "这一栏是空的。", fontSize = Type.body, color = ink.faint)
        }

        Spacer(Modifier.height(Gap.md))
    }
}


/**
 * 考勤那五个数。键名用的是服务端自己的四个拼音（`chuqin/chidao/kuangke/qingjia`），
 * 「应签」是 `total`。
 *
 * 【取证】清点表 C20：抓到 5 次，回 `data{}` 五个整数，样例 `total=7 chuqin=7 chidao=0 kuangke=0 qingjia=0`。
 * 这一发我们**还没现打过**，所以五个数一起摆 —— 万一服务端少给一个键，界面上是 0，
 * 而不是整栏消失（整栏消失会让人以为接口没接）。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SignCounts(a: AiAttendance) {
    val ink = LocalInk.current
    val cells = listOf(
        "应签" to a.total,
        "出勤" to a.present,
        "迟到" to a.late,
        "旷课" to a.absent,
        "请假" to a.leave,
    )
    FlowRow(
        Modifier.fillMaxWidth(),
        maxItemsInEachRow = if (LocalDensity.current.fontScale > 1.3f) 2 else 5,
        horizontalArrangement = Arrangement.spacedBy(Gap.sm),
        verticalArrangement = Arrangement.spacedBy(Gap.sm),
    ) {
        cells.forEach { (name, n) ->
            Column(
                Modifier
                    .weight(1f)
                    .background(appearanceSurfaceVariant(), Radius.tag)
                    .padding(vertical = Gap.md),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(
                    text = "$n",
                    fontSize = Type.title,
                    fontWeight = FontWeight.Medium,
                    // 旷课/迟到只要不是 0 就该扎眼一点，出勤那两格不跟着变色
                    color = if (n > 0 && (name == "旷课" || name == "迟到")) appearanceError() else ink.strong,
                )
                Spacer(Modifier.height(Gap.xxs))
                Text(name, fontSize = Type.micro, color = ink.muted)
            }
        }
    }
}

@Composable
fun HomeworkDetailScreen(cwId: String, teachClassId: String, onBack: () -> Unit) {
    val graph = LocalAppGraph.current
    val ink = LocalInk.current
    val accent = appearancePrimary()
    val controlHeight = maxOf(48.dp, 24.dp * LocalDensity.current.fontScale + 24.dp)
    var detail by remember { mutableStateOf<AiHomeworkDetail?>(null) }
    var detailWhy by remember { mutableStateOf<String?>(null) }
    var detailBusy by remember { mutableStateOf(true) }
    var reload by remember { mutableIntStateOf(0) }
    var works by remember { mutableStateOf<List<AiStudentWork>>(emptyList()) }
    var worksPage by remember { mutableIntStateOf(1) }
    var worksHasMore by remember { mutableStateOf(false) }
    var worksWhy by remember { mutableStateOf<String?>(null) }
    var worksBusy by remember { mutableStateOf(false) }
    var worksReload by remember { mutableIntStateOf(0) }
    var text by remember { mutableStateOf("") }
    var submitBusy by remember { mutableStateOf(false) }
    var submitMsg by remember { mutableStateOf<String?>(null) }
    var submitOk by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    LaunchedEffect(cwId, teachClassId, reload) {
        detailBusy = true
        detailWhy = null
        detail = null
        graph.fifApi.homeworkDetail(cwId, teachClassId).fold(
            onSuccess = { detail = it },
            onFailure = { detailWhy = whyOf(it) },
        )
        detailBusy = false
    }

    LaunchedEffect(detail?.teaCwId, worksReload) {
        val d = detail ?: return@LaunchedEffect
        worksBusy = true
        worksWhy = null
        graph.fifApi.studentWorks(cwId, teachClassId, d.cwDeadlineFormat, 1).fold(
            onSuccess = { list ->
                works = list
                worksPage = 2
                worksHasMore = list.size >= 10
            },
            onFailure = {
                works = emptyList()
                worksHasMore = false
                worksWhy = whyOf(it)
            },
        )
        worksBusy = false
    }

    fun loadMoreWorks() {
        if (worksBusy || !worksHasMore) return
        val d = detail ?: return
        worksBusy = true
        worksWhy = null
        val page = worksPage
        scope.launch {
            graph.fifApi.studentWorks(cwId, teachClassId, d.cwDeadlineFormat, page).fold(
                onSuccess = { list ->
                    works = (works + list).distinctBy { it.stuCwId }
                    worksPage = page + 1
                    worksHasMore = list.size >= 10
                },
                onFailure = { worksWhy = whyOf(it) },
            )
            worksBusy = false
        }
    }

    fun submit() {
        val content = text.trim()
        if (content.isEmpty()) {
            submitOk = false
            submitMsg = "作业内容不能为空"
            return
        }
        if (submitBusy) return
        submitBusy = true
        submitMsg = null
        scope.launch {
            graph.fifApi.submitHomework(cwId, teachClassId, content).fold(
                onSuccess = {
                    submitOk = true
                    submitMsg = it
                    text = ""
                    worksReload++
                },
                onFailure = {
                    submitOk = false
                    submitMsg = it.message ?: "提交失败"
                },
            )
            submitBusy = false
        }
    }

    ScaffoldPage(title = detail?.title?.takeIf { it.isNotBlank() } ?: "作业详情", onBack = onBack) {
        when {
            detailBusy && detail == null -> Sheet {
                Text("正在加载作业…", fontSize = Type.body, color = ink.muted)
            }
            detailWhy != null -> Sheet {
                Text("作业暂不可用", fontSize = Type.body, fontWeight = FontWeight.Medium, color = ink.strong)
                Spacer(Modifier.height(Gap.xs))
                Text(detailWhy.orEmpty(), fontSize = Type.meta, lineHeight = Type.metaLine, color = ink.muted)
                Spacer(Modifier.height(Gap.sm))
                SecondaryActionButton(
                    onClick = { reload++ },
                    sampleBackdrop = false,
                    modifier = Modifier.heightIn(min = controlHeight),
                ) { Text("重新加载", fontSize = Type.body, color = ink.strong) }
            }
            detail != null -> {
                val d = detail!!
                Sheet {
                    Text(
                        d.title.ifBlank { "未命名作业" },
                        fontSize = Type.title,
                        lineHeight = Type.bodyLine,
                        fontWeight = FontWeight.SemiBold,
                        color = ink.strong,
                    )
                    val meta = listOf(
                        if (d.teacherName.isNotBlank()) "老师：${d.teacherName}" else "",
                        if (d.startTime.isNotBlank()) "开始：${d.startTime}" else "",
                        if (d.deadline.isNotBlank()) "截止：${d.deadline}" else "",
                    ).filter { it.isNotBlank() }
                    if (meta.isNotEmpty()) {
                        Spacer(Modifier.height(Gap.xs))
                        meta.forEach { line ->
                            Text(line, fontSize = Type.meta, lineHeight = Type.metaLine, color = ink.muted)
                        }
                    }
                    val body = hwPlain(d.htmlContent)
                    if (body.isNotBlank()) {
                        Spacer(Modifier.height(Gap.md))
                        Text(body, fontSize = Type.body, lineHeight = Type.bodyLine, color = ink.body)
                    }
                }
                Spacer(Modifier.height(Gap.md))
                Sheet {
                    Text("提交作业", fontSize = Type.title, fontWeight = FontWeight.SemiBold, color = ink.strong)
                    Spacer(Modifier.height(Gap.sm))
                    SecondaryTextField(
                        value = text,
                        onValueChange = { text = it; submitMsg = null },
                        placeholder = "写下你的作业内容",
                        singleLine = false,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 120.dp),
                    )
                    Spacer(Modifier.height(Gap.md))
                    val canSubmit = !submitBusy && text.isNotBlank()
                    SecondaryActionButton(
                        onClick = { submit() },
                        enabled = canSubmit,
                        sampleBackdrop = false,
                        navigationSurfaceColor = accent,
                        modifier = Modifier.fillMaxWidth().heightIn(min = controlHeight),
                    ) {
                        Text(
                            if (submitBusy) "正在提交…" else "提交作业",
                            fontSize = Type.body,
                            fontWeight = FontWeight.Medium,
                            textAlign = TextAlign.Center,
                            color = if (canSubmit) appearanceOnPrimary() else ink.faint,
                        )
                    }
                    submitMsg?.let {
                        Spacer(Modifier.height(Gap.md))
                        Text(
                            it,
                            fontSize = Type.meta,
                            lineHeight = Type.metaLine,
                            color = if (submitOk) (if (ink.dark) Palette.NightTeal else Palette.TealInk)
                            else appearanceError(),
                        )
                    }
                }
                Spacer(Modifier.height(Gap.xl))
                Text("同学提交", fontSize = Type.title, fontWeight = FontWeight.SemiBold, color = ink.strong)
                Spacer(Modifier.height(Gap.md))
                when {
                    worksBusy && works.isEmpty() -> Sheet {
                        Text("正在加载同学提交…", fontSize = Type.body, color = ink.muted)
                    }
                    worksWhy != null && works.isEmpty() -> Sheet {
                        Text("同学提交没拉到", fontSize = Type.body, fontWeight = FontWeight.Medium, color = ink.strong)
                        Spacer(Modifier.height(Gap.xs))
                        Text(worksWhy.orEmpty(), fontSize = Type.meta, lineHeight = Type.metaLine, color = ink.muted)
                        Spacer(Modifier.height(Gap.sm))
                        SecondaryActionButton(
                            onClick = { worksReload++ },
                            sampleBackdrop = false,
                            modifier = Modifier.heightIn(min = controlHeight),
                        ) { Text("重新加载", fontSize = Type.body, color = ink.strong) }
                    }
                    works.isEmpty() -> Sheet {
                        Text("还没有同学提交。", fontSize = Type.body, color = ink.faint)
                    }
                    else -> {
                        works.forEach { w ->
                            Sheet(modifier = Modifier.padding(bottom = Gap.sm)) {
                                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        w.studentName.ifBlank { "同学" },
                                        fontSize = Type.body,
                                        fontWeight = FontWeight.Medium,
                                        color = ink.strong,
                                        modifier = Modifier.weight(1f),
                                    )
                                    if (w.score.isNotBlank() && w.score != "null") {
                                        Text(w.score + "分", fontSize = Type.meta, color = if (ink.dark) Palette.NightTeal else Palette.TealInk)
                                    }
                                }
                                if (w.submitTime.isNotBlank()) {
                                    Spacer(Modifier.height(Gap.xxs))
                                    Text(w.submitTime, fontSize = Type.meta, color = ink.muted)
                                }
                                val c = hwPlain(w.showContent)
                                if (c.isNotBlank()) {
                                    Spacer(Modifier.height(Gap.xs))
                                    Text(c, fontSize = Type.body, lineHeight = Type.bodyLine, color = ink.body)
                                }
                            }
                        }
                        if (worksWhy != null) {
                            Spacer(Modifier.height(Gap.xs))
                            Text(worksWhy.orEmpty(), fontSize = Type.meta, lineHeight = Type.metaLine, color = appearanceError())
                        }
                        if (worksHasMore) {
                            Spacer(Modifier.height(Gap.xs))
                            SecondaryActionButton(
                                onClick = { loadMoreWorks() },
                                enabled = !worksBusy,
                                sampleBackdrop = false,
                                modifier = Modifier.fillMaxWidth().heightIn(min = controlHeight),
                            ) { Text(if (worksBusy) "正在加载…" else "加载更多", fontSize = Type.body, color = ink.strong) }
                        } else if (worksWhy == null) {
                            Spacer(Modifier.height(Gap.xs))
                            Text("没有更多了", fontSize = Type.meta, color = ink.faint)
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(Gap.md))
    }
}

/** 列表那一屏：扫码入口 + FIF 那侧我上的课。 */
@Composable
fun AiClassListScreen(open: (String) -> Unit, onBack: () -> Unit) {
    val graph = LocalAppGraph.current
    val ink = LocalInk.current
    var courses by remember { mutableStateOf<List<AiCourse>>(emptyList()) }
    var why by remember { mutableStateOf<String?>(null) }
    var loading by remember { mutableStateOf(true) }
    var retry by remember { mutableIntStateOf(0) }
    var unread by remember { mutableIntStateOf(0) }
    var unreadChecked by remember { mutableStateOf(false) }
    var unreadBusy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(retry) {
        loading = true
        why = null
        graph.aiCourses.courses(force = retry > 0).fold(
            onSuccess = { courses = it },
            onFailure = { why = whyOf(it) },
        )
        unread = graph.fifApi.unread()
        unreadChecked = true
        loading = false
    }

    /*
     * 签到码直接摆在这一屏上，不再点进二级页面（他 10-3x：「签到码不要搞二级界面，
     * 我要用最少的操作步骤做最准的事」）。进 AI 课堂 → 输六位 → 按一下，就完了。
     */
    var code by remember { mutableStateOf("") }
    var codeBusy by remember { mutableStateOf(false) }
    var codeMsg by remember { mutableStateOf<String?>(null) }
    var codeOk by remember { mutableStateOf(false) }

    val accent = appearancePrimary()
    val controlHeight = maxOf(48.dp, 24.dp * LocalDensity.current.fontScale + 24.dp)
    ScaffoldPage(title = "AI 课堂", onBack = onBack) {
        Sheet(contentPadding = Gap.lg) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Gap.md)) {
                Box(
                    Modifier.size(40.dp).clip(Radius.field).background(accent.copy(alpha = 0.10f)),
                    contentAlignment = Alignment.Center,
                ) {
                    GlasmioIcon("textformat.123", contentDescription = null, tint = accent, size = 22.dp)
                }
                Column(Modifier.weight(1f)) {
                    Text("课堂签到", fontSize = Type.title, fontWeight = FontWeight.SemiBold, color = ink.strong)
                    Text("输入老师提供的 6 位数字", fontSize = Type.meta, lineHeight = Type.metaLine, color = ink.muted)
                }
            }
            Spacer(Modifier.height(Gap.lg))
            SecondaryTextField(
                value = code,
                onValueChange = { raw ->
                    code = raw.filter { it.isDigit() }.take(6)
                    codeMsg = null
                },
                placeholder = "输入 6 位签到码",
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
                modifier = Modifier.fillMaxWidth().heightIn(min = controlHeight),
            )
            Spacer(Modifier.height(Gap.md))
            val codeReady = !codeBusy && code.length == 6
            SecondaryActionButton(
                onClick = {
                    codeBusy = true
                    codeMsg = null
                    codeOk = false
                    scope.launch {
                        graph.fifApi.signByCode(code).fold(
                            onSuccess = { codeOk = true; codeMsg = it },
                            onFailure = { codeOk = false; codeMsg = it.message ?: "没签上" },
                        )
                        codeBusy = false
                    }
                },
                enabled = codeReady,
                sampleBackdrop = false,
                navigationSurfaceColor = accent,
                modifier = Modifier.fillMaxWidth().heightIn(min = controlHeight),
            ) {
                Text(
                    if (codeBusy) "正在签到…" else "确认签到",
                    fontSize = Type.body,
                    fontWeight = FontWeight.Medium,
                    textAlign = TextAlign.Center,
                    color = if (codeReady) appearanceOnPrimary() else ink.faint,
                )
            }
            codeMsg?.let {
                Spacer(Modifier.height(Gap.md))
                Text(
                    it,
                    fontSize = Type.meta,
                    lineHeight = Type.metaLine,
                    color = if (codeOk) (if (ink.dark) Palette.NightTeal else Palette.TealInk)
                    else appearanceError(),
                )
            }
        }
        Spacer(Modifier.height(Gap.md))
        val unreadText = when {
            unreadBusy || !unreadChecked -> "正在检查未读消息…"
            unread > 0 -> "有 $unread 条未读消息"
            else -> "暂无未读消息"
        }
        Sheet(
            modifier = Modifier.fillMaxWidth().pressClick {
                if (!unreadBusy) {
                    unreadBusy = true
                    scope.launch {
                        unread = graph.fifApi.unread()
                        unreadChecked = true
                        unreadBusy = false
                    }
                }
            },
            contentPadding = Gap.lg,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Gap.md)) {
                Box(
                    Modifier.size(40.dp).clip(Radius.field).background(accent.copy(alpha = 0.10f)),
                    contentAlignment = Alignment.Center,
                ) {
                    GlasmioIcon("bell", contentDescription = null, tint = accent, size = 22.dp)
                }
                Column(Modifier.weight(1f)) {
                    Text("课堂通知", fontSize = Type.title, fontWeight = FontWeight.SemiBold, color = ink.strong)
                    Text(unreadText, fontSize = Type.meta, lineHeight = Type.metaLine, color = ink.muted)
                }
                Text("刷新", fontSize = Type.meta, color = accent)
            }
        }
        Spacer(Modifier.height(Gap.md))
        val fontScale = LocalDensity.current.fontScale
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            if (maxWidth < 320.dp || fontScale > 1.3f) {
                Column(verticalArrangement = Arrangement.spacedBy(Gap.sm)) {
                    AiClassShortcut("扫码签到", "扫描课堂二维码", "qrcode.viewfinder", { open("aiclass/scan") })
                    AiClassShortcut("公开课", "浏览开放课程", "book.closed", { open("opencourse") })
                }
            } else {
                Row(horizontalArrangement = Arrangement.spacedBy(Gap.md)) {
                    AiClassShortcut("扫码签到", "扫描课堂二维码", "qrcode.viewfinder", { open("aiclass/scan") }, Modifier.weight(1f))
                    AiClassShortcut("公开课", "浏览开放课程", "book.closed", { open("opencourse") }, Modifier.weight(1f))
                }
            }
        }
        Spacer(Modifier.height(Gap.xl))
        Text("我的课程", fontSize = Type.title, fontWeight = FontWeight.SemiBold, color = ink.strong)
        Spacer(Modifier.height(Gap.md))
        when {
            loading -> Sheet {
                Text("正在加载课程…", fontSize = Type.body, lineHeight = Type.bodyLine, color = ink.muted)
            }
            why != null -> Sheet {
                Text("课程暂不可用", fontSize = Type.body, fontWeight = FontWeight.Medium, color = ink.strong)
                Spacer(Modifier.height(Gap.xs))
                LoadWhy(why, wide = false)
                Spacer(Modifier.height(Gap.sm))
                SecondaryActionButton(
                    onClick = {
                        loading = true
                        why = null
                        retry++
                    },
                    sampleBackdrop = false,
                    modifier = Modifier.heightIn(min = controlHeight),
                ) { Text("重新加载", fontSize = Type.body, color = ink.strong) }
            }
            courses.isEmpty() -> Sheet {
                Text("暂无课程", fontSize = Type.body, fontWeight = FontWeight.Medium, color = ink.strong)
                Spacer(Modifier.height(Gap.xs))
                Text("当前学期没有 AI 课堂课程。", fontSize = Type.meta, lineHeight = Type.metaLine, color = ink.muted)
            }
        }
        courses.forEach { c ->
            Sheet(
                modifier = Modifier
                    .padding(bottom = Gap.sm)
                    .pressClick { open("aiclass/detail/${c.id}") },
            ) {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    if (c.cover.isNotBlank()) {
                        RemoteImage(
                            url = c.cover,
                            contentDescription = c.name,
                            cacheDir = graph.context.cacheDir,
                            modifier = Modifier.size(width = 56.dp, height = 56.dp).clip(Radius.field),
                            targetSize = DpSize(56.dp, 56.dp),
                        )
                        Spacer(Modifier.width(Gap.md))
                    }
                    Column(Modifier.weight(1f)) {
                        Text(c.name, fontSize = Type.title, lineHeight = Type.bodyLine, fontWeight = FontWeight.Medium, color = ink.strong)
                        if (c.teacher.isNotBlank()) {
                            Spacer(Modifier.height(Gap.xs))
                            Text(c.teacher, fontSize = Type.meta, lineHeight = Type.metaLine, color = ink.muted)
                        }
                    }
                    Spacer(Modifier.width(Gap.sm))
                    Text("›", fontSize = Type.title, color = ink.faint)
                }
            }
        }
        Spacer(Modifier.height(Gap.md))
    }
}

@Composable
private fun AiClassShortcut(
    title: String,
    subtitle: String,
    symbol: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val ink = LocalInk.current
    val accent = appearancePrimary()
    Sheet(modifier = modifier.pressClick(onClick = onClick), contentPadding = Gap.lg) {
        GlasmioIcon(
            if (symbol == "qrcode.viewfinder") "camera.viewfinder" else symbol,
            contentDescription = null,
            tint = accent,
            size = 24.dp,
        )
        Spacer(Modifier.height(Gap.md))
        Text(title, fontSize = Type.title, fontWeight = FontWeight.Medium, color = ink.strong)
        Spacer(Modifier.height(Gap.xs))
        Text(subtitle, fontSize = Type.meta, lineHeight = Type.metaLine, color = ink.muted)
    }
}
