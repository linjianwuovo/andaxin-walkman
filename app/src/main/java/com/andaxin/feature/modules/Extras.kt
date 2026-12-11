package com.andaxin.feature.modules

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.res.painterResource
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.andaxin.core.design.AppIconTile
import com.andaxin.core.launcher.LauncherIcons
import com.andaxin.shell.Chip
import com.andaxin.shell.LoadWhy
import com.andaxin.shell.pressClick
import com.andaxin.app.LocalAppGraph
import com.andaxin.core.chat.OfficialApiWorkbenchFactory
import com.andaxin.core.chat.BetaRealtimeChatFactory
import com.andaxin.core.design.Gap
import com.andaxin.core.design.appearanceError
import com.andaxin.core.design.appearanceOnPrimary
import com.andaxin.core.design.appearancePrimary
import com.andaxin.core.design.AppearanceButton
import com.andaxin.core.design.SecondaryActionButton
import com.andaxin.core.design.SecondarySwitch
import com.andaxin.core.design.SecondaryTextField
import com.andaxin.core.design.LocalInk
import com.andaxin.core.design.Palette
import com.andaxin.core.design.Radius
import com.andaxin.core.design.Type
import com.andaxin.feature.brief.ScaffoldPage
import com.andaxin.shell.Hairline
import com.andaxin.shell.Labeled
import com.andaxin.shell.RowLine
import com.andaxin.shell.Sheet
import com.andaxin.shell.SectionTitle
import com.andaxin.shell.ServiceGrid
import com.andaxin.shell.ServiceTile
import com.andaxin.R

/**
 * 更多功能那一格：只是入口，不取任何数据。
 * 顺序按"哪块证据厚"排，接报文时从上往下推。
 */
private data class MoreEntry(val title: String, val route: String, val icon: Int, val accentIcon: Int)

private val MORE_GROUPS = listOf(
    "学习" to listOf(
        MoreEntry("AI 课堂", "aiclass", R.drawable.ic_entry_aiclass, R.drawable.ic_entry_aiclass_accent),
        MoreEntry("公开课", "opencourse", R.drawable.ic_entry_opencourse, R.drawable.ic_entry_opencourse_accent),
        MoreEntry("考试成绩", "exam", R.drawable.ic_entry_exam, R.drawable.ic_entry_exam_accent),
        MoreEntry("素质学分", "credit", R.drawable.ic_entry_credit, R.drawable.ic_entry_credit_accent),
        MoreEntry("劳动教育", "labor", R.drawable.ic_entry_labor, R.drawable.ic_entry_labor_accent),
        MoreEntry("班级群", "group", R.drawable.ic_entry_group, R.drawable.ic_entry_group_accent),
        MoreEntry("官方旧课表", "official/timetable", R.drawable.ic_entry_exam, R.drawable.ic_entry_exam_accent),
        MoreEntry("实践签到", "practice", R.drawable.ic_entry_dorm, R.drawable.ic_entry_dorm_accent),
        MoreEntry("课堂考勤", "classroom", R.drawable.ic_entry_exam, R.drawable.ic_entry_exam_accent),
        MoreEntry("AI 助手", "ai/assistant", R.drawable.ic_entry_more, R.drawable.ic_entry_more_accent),
    ),
    "校园生活" to listOf(
        MoreEntry("校园卡", "card", R.drawable.ic_entry_card, R.drawable.ic_entry_card_accent),
        MoreEntry("校园服务", "services", R.drawable.ic_entry_more, R.drawable.ic_entry_more_accent),
        MoreEntry("首页设置", "home/settings", R.drawable.ic_entry_more, R.drawable.ic_entry_more_accent),
        MoreEntry("校园资讯", "campus/feed", R.drawable.ic_entry_theme, R.drawable.ic_entry_theme_accent),
        MoreEntry("全局搜索", "campus/search", R.drawable.ic_entry_more, R.drawable.ic_entry_more_accent),
        MoreEntry("好友与分组", "friends", R.drawable.ic_entry_group, R.drawable.ic_entry_group_accent),
        MoreEntry("查寝签到", "dorm", R.drawable.ic_entry_dorm, R.drawable.ic_entry_dorm_accent),
        MoreEntry("体育扫码", "sport/scan", R.drawable.ic_entry_dorm, R.drawable.ic_entry_dorm_accent),
        MoreEntry("离返校", "holiday", R.drawable.ic_entry_holiday, R.drawable.ic_entry_holiday_accent),
        MoreEntry("趣智校园", "qzxy", R.drawable.ic_entry_group, R.drawable.ic_entry_group_accent),
    ),
    "办事" to listOf(
        MoreEntry("待办事务", "affair", R.drawable.ic_entry_todo, R.drawable.ic_entry_todo_accent),
        MoreEntry("报修", "repair", R.drawable.ic_entry_repair, R.drawable.ic_entry_repair_accent),
        MoreEntry("站内消息", "site-message", R.drawable.ic_entry_more, R.drawable.ic_entry_more_accent),
        MoreEntry("原版 H5", "legacy/web", R.drawable.ic_entry_more, R.drawable.ic_entry_more_accent),
        MoreEntry("通知设置", "notify", R.drawable.ic_entry_theme, R.drawable.ic_entry_theme_accent),
    ),
)

@Composable
fun MoreScreen(open: (String) -> Unit, onBack: () -> Unit) {
    val scale = LocalDensity.current.fontScale.coerceAtLeast(1f)
    ScaffoldPage(title = "更多功能", onBack = onBack) {
        MORE_GROUPS.forEach { (group, entries) ->
            SectionTitle(group)
            if (scale <= 1.3f) {
                MoreCompactGrid(entries, open)
            } else {
                ServiceGrid(entries) { entry, tileModifier, horizontal ->
                    ServiceTile(
                        title = entry.title,
                        icon = entry.icon,
                        accentIcon = entry.accentIcon,
                        horizontal = horizontal,
                        modifier = tileModifier,
                        onClick = { open(entry.route) },
                    )
                }
            }
        }
        val betaEntries = buildList {
            if (OfficialApiWorkbenchFactory.available) add(MoreEntry("官方接口工作台（Beta）", "beta-api-workbench", R.drawable.ic_entry_theme, R.drawable.ic_entry_theme_accent))
            if (BetaRealtimeChatFactory.available) add(MoreEntry("实时聊天（Beta）", "beta-chat", R.drawable.ic_entry_group, R.drawable.ic_entry_group_accent))
        }
        if (betaEntries.isNotEmpty()) {
            SectionTitle("Beta 工具")
            if (scale <= 1.3f) MoreCompactGrid(betaEntries, open)
            else ServiceGrid(betaEntries) { item, tileModifier, horizontal ->
                ServiceTile(title = item.title, icon = item.icon, accentIcon = item.accentIcon, horizontal = horizontal, modifier = tileModifier, onClick = { open(item.route) })
            }
        }
    }
}

@Composable
private fun MoreCompactGrid(entries: List<MoreEntry>, open: (String) -> Unit) {
    val ink = LocalInk.current
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val scale = LocalDensity.current.fontScale.coerceAtLeast(1f)
        val gap = 8.dp
        val minimumCellWidth = 92.dp * scale
        val columns = ((maxWidth + gap) / (minimumCellWidth + gap)).toInt().coerceIn(1, 3)
        Column(verticalArrangement = Arrangement.spacedBy(gap)) {
            entries.chunked(columns).forEach { row ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(gap)) {
                    row.forEach { entry ->
                        Sheet(
                            modifier = Modifier.weight(1f)
                                .pressClick(shrink = false) { open(entry.route) },
                            contentPadding = 8.dp,
                        ) {
                            Column(
                                Modifier.fillMaxWidth().heightIn(min = 50.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically),
                            ) {
                                Box(Modifier.size(24.dp)) {
                                    Image(
                                        painter = painterResource(entry.icon),
                                        contentDescription = null,
                                        colorFilter = ColorFilter.tint(ink.strong),
                                        modifier = Modifier.fillMaxSize(),
                                    )
                                    Image(
                                        painter = painterResource(entry.accentIcon),
                                        contentDescription = null,
                                        colorFilter = ColorFilter.tint(appearancePrimary()),
                                        modifier = Modifier.fillMaxSize(),
                                    )
                                }
                                Text(
                                    entry.title,
                                    fontSize = 14.sp,
                                    lineHeight = 18.sp,
                                    fontWeight = FontWeight.Medium,
                                    color = ink.strong,
                                    textAlign = TextAlign.Center,
                                )
                            }
                        }
                    }
                    repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}

/**
 * 校园卡。17wanxiao 是第三方，要先用校方会话换它的会话，所以这一块接起来是三跳
 * （取证与坑见 `data/capture/CaptureCampusCard.kt` 顶上那段）。
 */
@Composable
fun CampusCardScreen(open: (String) -> Unit, onBack: () -> Unit) {
    val ink = LocalInk.current
    val (card, why, page, reload) = rememberCard()
    ScaffoldPage(title = "校园卡", onBack = onBack, onRefresh = { reload() }) {
        Box(
            Modifier
                .fillMaxWidth()
                .heightIn(min = 150.dp)
                .background(if (ink.dark) Palette.NightCardBlue else Palette.Blue, Radius.card)
                .padding(Gap.lg),
        ) {
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Gap.lg)) {
                Text("安徽信息工程学院 · 校园卡", fontSize = Type.body, color = Palette.Cream)
                Column {
                    Text(
                        card?.let { "¥ %.2f".format(it.balance) } ?: "¥ —",
                        style = Type.tabular,
                        fontSize = Type.hero, fontWeight = FontWeight.SemiBold, color = Palette.Cream,
                    )
                    Text(
                        text = when {
                            card != null -> "补助钱包 ¥ %.2f · ${card.statusText}".format(card.subsidy)
                            why != null -> "余额暂时没取到"
                            else -> "正在取余额…"
                        },
                        fontSize = Type.micro, color = Palette.Cream.copy(alpha = 0.78f),
                    )
                }
            }
        }
        // 为什么没取到要写在卡面下面：卡面上只有一句"没取到"，人没法判断是会话、网络还是第三方。
        // 这一层走 LoadWhy：没登录是灰字 + 去登录，真失败才是红色那句。
        if (why != null) {
            Spacer(Modifier.height(Gap.sm))
            LoadWhy(why, wide = false)
            // 校方 10-21 把「完美校园」换成了自己的 H5，原生这条换不出会话时，
            // 至少给一条官方页面能点（页面地址和应用里其它服务同源，身份走 query）。
            if (!page.isNullOrBlank()) {
                Spacer(Modifier.height(Gap.sm))
                Chip("打开校园卡交易页", picked = false) {
                    open("web/" + com.andaxin.feature.web.encodeUrl(page))
                }
            }
        }
        Spacer(Modifier.height(Gap.lg))
        Sheet {
            Labeled(
                label = "最近一笔",
                value = when {
                    card == null -> "—"
                    card.flowsPending -> "流水还在拉…"
                    else -> card.flows.firstOrNull()?.let {
                        "%s · %s".format(it.at.take(16), money(it))
                    } ?: "这 30 天没有消费"
                },
            )
            Spacer(Modifier.height(Gap.sm)); Hairline(); Spacer(Modifier.height(Gap.sm))
            Labeled(
                label = "今天支出",
                // 各看各的那一发：今天那一发回来就能填这格，不用等 200 条那发
                value = card?.let { if (!it.todayKnown) "…" else "¥ %.2f".format(it.todayOut) } ?: "—",
            )
            Spacer(Modifier.height(Gap.sm)); Hairline(); Spacer(Modifier.height(Gap.sm))
            Labeled(
                label = "近 30 天支出",
                value = card?.let { if (it.windowPending) "…" else "¥ %.2f".format(it.windowOut) } ?: "—",
            )
            if (card != null && card.validUntil.isNotBlank()) {
                Spacer(Modifier.height(Gap.sm)); Hairline(); Spacer(Modifier.height(Gap.sm))
                Labeled(label = "卡有效期", value = card.validUntil)
            }
        }
        Spacer(Modifier.height(Gap.lg))
        /*
         * 原来这一行是「流水 | 挂失」两颗并排，右边那颗画成按不动的样子（灰底、ghost 字色、没有回调）。
         * 10-21 凌晨深色扫屏时把它摘了：**一颗永远按不动的按钮仍然是一颗按钮** ——
         * 它有按钮的形状、占按钮的位置，人会去按它，按完发现没反应。
         * 而它想说的全部信息，下面那行小字已经说得更清楚了。
         * 「点了没用的主按钮比少一颗按钮坏得多」这条规矩，对哑按钮同样成立。
         */
        AppearanceButton(
            onClick = { open("card/flows") },
            modifier = Modifier.fillMaxWidth(),
        ) { Text("流水", fontSize = Type.body, color = ink.body) }
        Spacer(Modifier.height(Gap.sm))
        Text(
            text = "挂失要去学生活动中心，App 里办不了。",
            fontSize = Type.micro,
            color = ink.faint,
        )
        Spacer(Modifier.height(Gap.md))
    }
}

/** 卡片数据只给校园卡两屏用，就地取，不再多开一个 Model。 */
@Composable
private fun rememberCard(): CardHolder {
    val graph = LocalAppGraph.current
    var card by remember { mutableStateOf<com.andaxin.data.capture.CampusCardClient.Card?>(null) }
    var why by remember { mutableStateOf<String?>(null) }
    var page by remember { mutableStateOf<String?>(null) }

    suspend fun reload() {
        // 三刀分三次上屏：余额 → 今天支出（顺带今天的最近一笔）→ 近 30 天那 200 条。
        // 以前是余额和流水一起等最慢那一发（他 10-23 那句「校园卡数据加载慢」）。
        val r = graph.card.card(onStage = { card = it })
        card = r.getOrNull() ?: card
        why = r.exceptionOrNull()?.message
        // 没拿到才去问"官方页面在哪"：拿到了原生数据就不必多这一条
        page = if (r.isSuccess) null else graph.card.pageUrl()
    }
    LaunchedEffect(Unit) { reload() }
    return CardHolder(card, why, page) { reload() }
}

/** [rememberCard] 的四样东西。Triple 装不下了，单独起一个名字，读的地方也清楚。 */
private data class CardHolder(
    val card: com.andaxin.data.capture.CampusCardClient.Card?,
    val why: String?,
    val page: String?,
    val reload: suspend () -> Unit,
)

private fun money(f: com.andaxin.data.capture.CampusCardClient.Flow): String =
    (if (f.income) "+" else "-") + "%.2f".format(f.yuan) + (if (f.what.isBlank()) "" else " ${f.what}")

/**
 * 流水。服务端**不给合计、不给余额快照**，所以这里只列它给的行。
 * 分页键是 `count`（不是 pageSize）—— 少这一个键它只回总数不回行，见契约文件那条坑。
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CardFlowsScreen(onBack: () -> Unit) {
    val ink = LocalInk.current
    val holder = rememberCard()
    val card = holder.card
    val why = holder.why
    ScaffoldPage(title = "校园卡流水", onBack = onBack, onRefresh = { holder.reload() }) {
        if (card == null) {
            Text(
                text = why ?: "正在取…",
                fontSize = Type.body,
                color = if (why == null) ink.faint else appearanceError(),
            )
        }
        card?.flows?.forEach { f ->
            Sheet {
                Column(Modifier.fillMaxWidth()) {
                    FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Gap.md), verticalArrangement = Arrangement.spacedBy(Gap.xs)) {
                        Text(f.at.take(16), fontSize = Type.body, color = ink.muted)
                        Text(
                            money(f), fontSize = Type.body,
                            color = if (f.income) (if (ink.dark) Palette.NightTeal else Palette.TealInk) else ink.body,
                            fontWeight = FontWeight.Medium,
                        )
                    }
                    Spacer(Modifier.height(Gap.xs))
                    Text(
                        text = listOf(f.what, f.term).filter { it.isNotBlank() }.joinToString(" · ")
                            .ifBlank { "（无说明）" },
                        fontSize = Type.micro, color = ink.faint,
                    )
                }
            }
            Spacer(Modifier.height(Gap.sm))
        }
    }
}

/** 密码和短信验证码共用现有校园会话；短信入口只在 Beta 显示。 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun LoginScreen(onDone: () -> Unit, onBack: () -> Unit) {
    val graph = LocalAppGraph.current
    val scope = rememberCoroutineScope()
    val ink = LocalInk.current
    val smsAvailable = com.andaxin.BuildConfig.FLAVOR == "beta"
    var smsMode by rememberSaveable { mutableStateOf(false) }
    var account by remember { mutableStateOf("") }
    var secret by remember { mutableStateOf("") }
    var phone by remember { mutableStateOf("") }
    var code by remember { mutableStateOf("") }
    var rememberPw by remember { mutableStateOf(true) }
    var busy by remember { mutableStateOf(false) }
    var sendingCode by remember { mutableStateOf(false) }
    var resendAt by rememberSaveable { mutableLongStateOf(0L) }
    var secondsRemaining by remember { mutableIntStateOf(0) }
    var note by remember { mutableStateOf(graph.keepAlive.kicked.value) }
    var info by remember { mutableStateOf<String?>(null) }
    val locked = busy || sendingCode
    DisposableEffect(Unit) {
        onDispose { graph.keepAlive.consumeKicked() }
    }
    LaunchedEffect(resendAt) {
        do {
            val remaining = (resendAt - System.currentTimeMillis()).coerceAtLeast(0L)
            secondsRemaining = ((remaining + 999L) / 1000L).toInt()
            if (remaining == 0L) break
            delay(1_000L)
        } while (true)
    }
    LaunchedEffect(Unit) {
        if (account.isBlank()) account = graph.session.accountNow().orEmpty()
        if (secret.isNotBlank() || account.isBlank()) return@LaunchedEffect
        val blob = graph.session.passwordBlob()
        if (blob.isNullOrBlank()) return@LaunchedEffect
        val pw = withContext(Dispatchers.IO) { graph.vault.open(blob) }
        if (pw.isNullOrBlank()) {
            graph.session.forgetPassword()
            rememberPw = false
            note = "机器上那份密码解不开了（系统那把密钥不在了），重输一次就好。"
        } else {
            secret = pw
        }
    }

    val controlHeight = maxOf(52.dp, 24.dp * LocalDensity.current.fontScale + 24.dp)
    ScaffoldPage(title = "", onBack = onBack) {
        Column(Modifier.fillMaxWidth().imePadding()) {
        Spacer(Modifier.height(Gap.lg))
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            AppIconTile(LauncherIcons.current(LocalContext.current), size = 84.dp)
        }
        Spacer(Modifier.height(Gap.lg))
        Text(
            "安大信",
            fontSize = Type.display,
            fontWeight = FontWeight.SemiBold,
            color = ink.strong,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(Gap.lg))
        if (smsAvailable) {
            FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(Gap.sm)) {
                AppearanceButton(
                    onClick = { smsMode = false; code = ""; note = null; info = null },
                    selected = !smsMode,
                    enabled = !locked,
                ) { Text("密码登录", fontSize = Type.body, color = ink.strong) }
                AppearanceButton(
                    onClick = { smsMode = true; note = null; info = null },
                    selected = smsMode,
                    enabled = !locked,
                ) { Text("验证码登录", fontSize = Type.body, color = ink.strong) }
            }
            Spacer(Modifier.height(Gap.md))
        }
        Sheet(contentPadding = 0.dp) {
            Column(Modifier.fillMaxWidth()) {
                if (smsMode) {
                    SecondaryTextField(
                        value = phone,
                        onValueChange = { value -> phone = value.filter { it in '0'..'9' }.take(11); note = null; info = null },
                        placeholder = "官方版绑定的手机号",
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone, imeAction = ImeAction.Next),
                        enabled = !locked,
                        modifier = Modifier.fillMaxWidth().heightIn(min = controlHeight),
                    )
                    SecondaryTextField(
                        value = code,
                        onValueChange = { value -> code = value.filter { it in '0'..'9' }.take(6); note = null },
                        placeholder = "6 位短信验证码",
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
                        enabled = !locked,
                        modifier = Modifier.fillMaxWidth().heightIn(min = controlHeight),
                    )
                    AppearanceButton(
                        onClick = {
                            if (locked || resendAt > System.currentTimeMillis()) return@AppearanceButton
                            val submittedPhone = phone.trim()
                            if (!com.andaxin.data.capture.AuthFeed.isValidPhoneNumber(submittedPhone)) {
                                note = "请输入 11 位有效手机号"
                                return@AppearanceButton
                            }
                            sendingCode = true
                            // 即使响应超时，服务端也可能已发出短信；此时同样冷却，防止重复触发。
                            resendAt = System.currentTimeMillis() + 120_000L
                            note = null
                            info = null
                            scope.launch {
                                try {
                                    graph.auth.requestVerificationCode(submittedPhone).fold(
                                        onSuccess = {
                                            code = ""
                                            info = "验证码已发送，请查看短信。"
                                        },
                                        onFailure = { note = it.message ?: "验证码发送失败，请稍后重试" },
                                    )
                                } finally {
                                    sendingCode = false
                                }
                            }
                        },
                        enabled = !locked && resendAt <= System.currentTimeMillis() &&
                            com.andaxin.data.capture.AuthFeed.isValidPhoneNumber(phone.trim()),
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 4.dp),
                    ) {
                        Text(
                            when {
                                sendingCode -> "正在发送…"
                                secondsRemaining > 0 -> "重新发送（" + secondsRemaining + " 秒）"
                                else -> "获取验证码"
                            },
                            fontSize = Type.body, color = ink.strong,
                        )
                    }
                } else {
                    SecondaryTextField(
                        value = account,
                        onValueChange = { account = it },
                        placeholder = "校园账号",
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Next),
                        enabled = !locked,
                        modifier = Modifier.fillMaxWidth().heightIn(min = controlHeight),
                    )
                    SecondaryTextField(
                        value = secret,
                        onValueChange = { secret = it },
                        placeholder = "密码",
                        visualTransformation = PasswordVisualTransformation(),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = ImeAction.Done),
                        enabled = !locked,
                        modifier = Modifier.fillMaxWidth().heightIn(min = controlHeight),
                    )
                    Row(
                        Modifier.fillMaxWidth().heightIn(min = 52.dp).padding(horizontal = 16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("记住密码", fontSize = Type.body, color = ink.strong, modifier = Modifier.weight(1f))
                        Box(Modifier.sizeIn(minWidth = 48.dp, minHeight = 48.dp), contentAlignment = Alignment.Center) {
                            SecondarySwitch(checked = rememberPw, onCheckedChange = {}, modifier = Modifier.clearAndSetSemantics {})
                            Box(
                                Modifier.matchParentSize().toggleable(
                                    value = rememberPw, enabled = !locked, role = Role.Switch,
                                    onValueChange = { rememberPw = it },
                                ).semantics { contentDescription = "记住密码" },
                            )
                        }
                    }
                }
            }
        }
        if (smsMode) {
            Spacer(Modifier.height(Gap.sm))
            Text("使用官方版绑定的手机号。验证码仅用于本次登录，到期后可重新获取。", fontSize = Type.micro, color = ink.muted)
        }
        Spacer(Modifier.height(Gap.lg))
        val canLogin = !locked && if (smsMode) {
            com.andaxin.data.capture.AuthFeed.isValidPhoneNumber(phone.trim()) &&
                com.andaxin.data.capture.AuthFeed.isValidVerificationCode(code.trim())
        } else account.isNotBlank() && secret.isNotBlank()
        SecondaryActionButton(
            onClick = {
                if (!canLogin || busy || sendingCode) return@SecondaryActionButton
                val useSms = smsMode
                val submittedAccount = if (useSms) phone.trim() else account.trim()
                val submittedSecret = if (useSms) code.trim() else secret
                busy = true
                note = null
                info = null
                scope.launch {
                    try {
                        val result = if (useSms) graph.auth.loginWithVerificationCode(submittedAccount, submittedSecret)
                            else graph.auth.login(submittedAccount, submittedSecret)
                        result.fold(
                            onSuccess = { token ->
                                // 会话落地会拆掉本页，凭据处理必须在 save 前完成。
                                if (useSms) {
                                    graph.session.forgetPassword()
                                    code = ""
                                    secret = ""
                                } else if (rememberPw) {
                                    val sealed = graph.vault.seal(submittedSecret)
                                    graph.session.rememberPassword(sealed.getOrNull())
                                    graph.session.rememberPasswordWhy(sealed.exceptionOrNull()?.let {
                                        it.javaClass.simpleName + ": " + it.message?.take(90)
                                    })
                                } else {
                                    graph.session.rememberPassword(null)
                                    graph.session.rememberPasswordWhy(null)
                                }
                                graph.session.save(token)
                                onDone()
                            },
                            onFailure = { note = it.message ?: "登录失败，请检查后重试" },
                        )
                    } finally {
                        busy = false
                    }
                }
            },
            enabled = canLogin,
            navigationSurfaceColor = appearancePrimary(),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(
                text = if (busy) "正在登录…" else "登录",
                color = if (canLogin) appearanceOnPrimary() else ink.muted,
                fontSize = Type.title, fontWeight = FontWeight.Medium,
            )
        }
        info?.let {
            Spacer(Modifier.height(Gap.md))
            Text(it, fontSize = Type.body, color = ink.strong, lineHeight = Type.bodyLine)
        }
        note?.let {
            Spacer(Modifier.height(Gap.md))
            Text(it, fontSize = Type.body, color = appearanceError(), lineHeight = Type.bodyLine)
        }
        Spacer(Modifier.height(Gap.xl))
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
            AppearanceButton(onClick = {
                scope.launch { graph.session.browseWithoutLogin() }
                onBack()
            }, enabled = !locked) {
                Text("先不登录，随便看看", fontSize = Type.body, color = ink.muted)
            }
        }
        }
    }
}

/** 第一次打开的免责声明。文案是占位，真要对外得他自己写。 */
@Composable
fun OnboardingScreen(onAgree: () -> Unit) {
    val ink = LocalInk.current
    Column(
        Modifier.fillMaxSize().navigationBarsPadding().verticalScroll(rememberScrollState()).padding(Gap.xl),
        verticalArrangement = Arrangement.spacedBy(Gap.xl),
    ) {
        Column {
            Spacer(Modifier.height(Gap.xxl))
            Text("用之前说一句", fontSize = Type.display, fontWeight = FontWeight.SemiBold, color = ink.strong)
            Spacer(Modifier.height(Gap.lg))
            Text(
                text = "这个应用是给本校学生自己用的，数据直连学校接口，不经过任何第三方服务器；" +
                    "口令只存在你自己手机上。学校改了流程或者关掉某个入口，对应那一屏就会取不到数，" +
                    "这不是坏了，是学校那边变了。",
                fontSize = Type.body,
                color = ink.body,
                lineHeight = Type.bodyLine,
            )
            Spacer(Modifier.height(Gap.md))
            Text(
                text = "还有：它不替你答题、不替你签到、不在后台刷任何进度。该你按的那一下，永远留给你按。",
                fontSize = Type.body,
                color = ink.muted,
                lineHeight = Type.bodyLine,
            )
        }
        SecondaryActionButton(
            onClick = onAgree,
            modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp),
            navigationSurfaceColor = appearancePrimary(),
        ) {
            Text("知道了", fontSize = Type.title, fontWeight = FontWeight.Medium, color = appearanceOnPrimary())
        }
    }
}


