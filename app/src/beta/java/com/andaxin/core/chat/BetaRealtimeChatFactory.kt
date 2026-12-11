package com.andaxin.core.chat

import android.content.Context
import android.os.Handler
import android.os.Looper
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.andaxin.BuildConfig
import com.andaxin.core.store.SessionStore
import com.netease.nimlib.sdk.NIMClient
import com.netease.nimlib.sdk.Observer
import com.netease.nimlib.sdk.RequestCallback
import com.netease.nimlib.sdk.SDKOptions
import com.netease.nimlib.sdk.auth.AuthService
import com.netease.nimlib.sdk.auth.LoginInfo
import com.netease.nimlib.sdk.friend.FriendService
import com.netease.nimlib.sdk.friend.constant.VerifyType
import com.netease.nimlib.sdk.friend.model.AddFriendData
import com.netease.nimlib.sdk.msg.MsgService
import com.netease.nimlib.sdk.msg.MsgServiceObserve
import com.netease.nimlib.sdk.msg.SystemMessageService
import com.netease.nimlib.sdk.msg.constant.SessionTypeEnum
import com.netease.nimlib.sdk.msg.constant.SystemMessageType
import com.netease.nimlib.sdk.msg.model.IMMessage
import com.netease.nimlib.sdk.msg.model.RecentContact
import com.netease.nimlib.sdk.msg.model.SystemMessage
import com.netease.nimlib.sdk.team.TeamService
import com.netease.nimlib.sdk.team.constant.TeamFieldEnum
import com.netease.nimlib.sdk.team.constant.TeamTypeEnum
import com.netease.nimlib.sdk.team.constant.VerifyTypeEnum
import com.netease.nimlib.sdk.team.model.CreateTeamResult
import com.netease.nimlib.sdk.team.model.Team
import com.netease.nimlib.sdk.msg.MessageBuilder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/** Beta-only NIM client; credentials are held only in the screen state and SDK memory. */
internal object BetaRealtimeChatFactory {
    const val available: Boolean = true
    private val main = Handler(Looper.getMainLooper())
    @Volatile private var initialized = false
    @Volatile private var activeAppKey = ""

    fun initialize(context: Context) {
        val key = BuildConfig.YUNXIN_APP_KEY.trim()
        if (key.isEmpty() || initialized) return
        synchronized(this) {
            if (!initialized) {
                val options = SDKOptions().apply { appKey = key }
                NIMClient.init(context.applicationContext, null, options)
                activeAppKey = key
                initialized = true
            }
        }
    }

    private fun ensureInitialized(context: Context, appKey: String, result: (String?) -> Unit) {
        val key = appKey.trim()
        if (key.isEmpty()) { result("先在 local.properties 配置 yunxin.appKey，再重新构建 Beta。"); return }
        if (initialized) {
            if (activeAppKey != key) result("当前进程已用另一 AppKey 初始化，请重启应用后再登录。") else result(null)
            return
        }
        synchronized(this) {
            if (!initialized) {
                val options = SDKOptions().apply { this.appKey = key }
                NIMClient.init(context.applicationContext, null, options)
                activeAppKey = key
                initialized = true
            }
        }
        result(null)
    }

    private fun onMain(action: () -> Unit) { main.post(action) }

    private fun recent(done: (List<RecentContact>?, String?) -> Unit) {
        NIMClient.getService(MsgService::class.java).queryRecentContacts()
            .setCallback(callback(done))
    }

    private fun <T> callback(done: (T?, String?) -> Unit): RequestCallback<T> = object : RequestCallback<T> {
        override fun onSuccess(result: T) = onMain { done(result, null) }
        override fun onFailed(code: Int) = onMain { done(null, "云信返回错误码 " + code) }
        override fun onException(exception: Throwable) = onMain { done(null, exception.message ?: exception.javaClass.simpleName) }
    }

    @Composable
    fun Screen(session: SessionStore, onBack: () -> Unit) {
        val schoolSession by session.state.collectAsStateWithLifecycle(initialValue = com.andaxin.core.store.Session())
        val context = androidx.compose.ui.platform.LocalContext.current
        val scope = rememberCoroutineScope()
        var account by remember(schoolSession.account) { mutableStateOf(schoolSession.account) }
        var token by remember(schoolSession.account) { mutableStateOf(schoolSession.account) }
        var appKeyInput by remember { mutableStateOf(BuildConfig.YUNXIN_APP_KEY) }
        var status by remember { mutableStateOf("") }
        var loggedIn by remember { mutableStateOf(false) }
        var tab by remember { mutableStateOf("会话") }
        var target by remember { mutableStateOf("") }
        var draft by remember { mutableStateOf("") }
        var groupName by remember { mutableStateOf("") }
        var memberCodes by remember { mutableStateOf("") }
        var selectedId by remember { mutableStateOf("") }
        var selectedType by remember { mutableStateOf(SessionTypeEnum.P2P) }
        val recents = remember { mutableStateListOf<RecentContact>() }
        val messages = remember { mutableStateListOf<IMMessage>() }
        val friends = remember { mutableStateListOf<com.netease.nimlib.sdk.friend.model.Friend>() }
        val requests = remember { mutableStateListOf<SystemMessage>() }
        val teams = remember { mutableStateListOf<Team>() }
        val messageListState = rememberLazyListState()

        fun refreshRecents() {
            if (!loggedIn) return
            recent { rows, error ->
                if (error != null) status = error else { recents.clear(); recents.addAll(rows.orEmpty()) }
            }
        }
        fun refreshThread(id: String = selectedId, type: SessionTypeEnum = selectedType) {
            if (!loggedIn || id.isBlank()) { messages.clear(); return }
            NIMClient.getService(MsgService::class.java).queryMessageList(id, type, 0L, 60)
                .setCallback(callback { rows, error ->
                    if (error != null) status = error else { messages.clear(); messages.addAll(rows.orEmpty().sortedBy { it.time }) }
                })
        }
        fun refreshFriends() {
            if (!loggedIn) return
            NIMClient.getService(FriendService::class.java).getFriends()?.let { rows -> friends.clear(); friends.addAll(rows) }
            NIMClient.getService(SystemMessageService::class.java)
                .querySystemMessageByType(listOf(SystemMessageType.AddFriend), 0, 50)
                .setCallback(callback { rows, error ->
                    if (error != null) status = error else { requests.clear(); requests.addAll(rows.orEmpty()) }
                })
        }
        fun refreshTeams() {
            if (!loggedIn) return
            NIMClient.getService(TeamService::class.java).queryTeamList()
                .setCallback(callback { rows, error ->
                    if (error != null) status = error else { teams.clear(); teams.addAll(rows.orEmpty()) }
                })
        }

        DisposableEffect(loggedIn, selectedId, selectedType) {
            if (loggedIn) {
                val observer = Observer<List<IMMessage>> { incoming -> onMain {
                    refreshRecents()
                    if (incoming.any { it.sessionId == selectedId }) refreshThread()
                } }
                NIMClient.getService(MsgServiceObserve::class.java).observeReceiveMessage(observer, true)
                onDispose { NIMClient.getService(MsgServiceObserve::class.java).observeReceiveMessage(observer, false) }
            } else onDispose { }
        }
        LaunchedEffect(loggedIn, tab) {
            if (loggedIn) when (tab) { "会话" -> refreshRecents(); "好友" -> refreshFriends(); "群聊" -> refreshTeams() }
        }
        LaunchedEffect(messages.size, selectedId) {
            if (messages.isNotEmpty()) messageListState.scrollToItem(messages.lastIndex)
        }

        Scaffold { inner ->
            Column(Modifier.fillMaxSize().padding(inner).imePadding().padding(horizontal = 16.dp, vertical = 10.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    TextButton(onClick = onBack) { Text("返回") }
                    Text("实时聊天 · Beta", style = MaterialTheme.typography.titleLarge)
                    TextButton(onClick = { status = "" }) { Text("清除") }
                }
                if (!loggedIn) {
                    Column(Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("使用云信账号登录。官方版实习生路径采用学号作为账号和 Token；普通学生是否已开通由云信服务端决定。此处只提交到你配置的云信 AppKey，不使用校园 access_token 或校园密码。", style = MaterialTheme.typography.bodyMedium)
                        OutlinedTextField(value = appKeyInput, onValueChange = { appKeyInput = it }, label = { Text("云信 AppKey") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                        if (appKeyInput.isBlank()) Text("输入你自己的云信应用 AppKey 后登录。", color = MaterialTheme.colorScheme.error)
                        OutlinedTextField(value = account, onValueChange = { account = it }, label = { Text("云信账号（默认校园学号）") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
                        OutlinedTextField(value = token, onValueChange = { token = it }, label = { Text("云信 Token（官方路径默认同学号）") }, visualTransformation = PasswordVisualTransformation(), modifier = Modifier.fillMaxWidth(), singleLine = true)
                        Button(onClick = {
                            val appKey = appKeyInput.trim()
                            ensureInitialized(context, appKey) { problem ->
                                if (problem != null) { status = problem; return@ensureInitialized }
                                if (account.isBlank() || token.isBlank()) { status = "账号和云信 Token 都要填写。"; return@ensureInitialized }
                                status = "正在连接云信…"
                                val info = LoginInfo.LoginInfoBuilder.loginInfoDefault(account.trim(), token.trim()).withAppKey(appKey).build()
                                NIMClient.getService(AuthService::class.java).login(info).setCallback(callback { _, error ->
                                    if (error == null) { loggedIn = true; status = "云信登录成功（账号 " + account.trim() + "）"; refreshRecents(); refreshFriends(); refreshTeams() }
                                    else status = "云信登录失败：" + error
                                })
                            }
                        }, modifier = Modifier.fillMaxWidth()) { Text("登录云信") }
                        if (schoolSession.account.isBlank()) Text("当前未登录校园账号；可手动输入已开通的云信账号与 Token。", color = MaterialTheme.colorScheme.error)
                        status.takeIf { it.isNotBlank() }?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                    }
                } else {
                    Text("云信账号：" + NIMClient.getCurrentAccount(), style = MaterialTheme.typography.bodySmall)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("会话", "好友", "群聊").forEach { label ->
                            if (tab == label) Button(onClick = { tab = label }) { Text(label) }
                            else OutlinedButton(onClick = { tab = label }) { Text(label) }
                        }
                        Spacer(Modifier.weight(1f))
                        TextButton(onClick = {
                            NIMClient.getService(AuthService::class.java).logout()
                            loggedIn = false; selectedId = ""; messages.clear(); status = "已退出云信账号。"
                        }) { Text("退出") }
                    }
                    when (tab) {
                        "会话" -> {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedTextField(value = target, onValueChange = { target = it }, label = { Text("学号 / 群 ID") }, modifier = Modifier.weight(1f), singleLine = true)
                                OutlinedButton(onClick = {
                                    if (target.isBlank()) status = "填写好友学号或群 ID。"
                                    else { selectedId = target.trim(); selectedType = SessionTypeEnum.P2P; refreshThread(target.trim(), SessionTypeEnum.P2P) }
                                }) { Text("私聊") }
                            }
                            LazyColumn(Modifier.weight(1f).fillMaxWidth(), state = messageListState, verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                if (selectedId.isBlank()) items(recents, key = { it.contactId + it.sessionType.value }) { row ->
                                    Card(Modifier.fillMaxWidth().clickable {
                                        selectedId = row.contactId; selectedType = row.sessionType; refreshThread(row.contactId, row.sessionType)
                                    }) { Column(Modifier.padding(12.dp)) {
                                        Text(row.contactId, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
                                        Text(row.content.orEmpty(), maxLines = 2, style = MaterialTheme.typography.bodyMedium)
                                        if (row.unreadCount > 0) Text("未读 " + row.unreadCount)
                                    } }
                                }
                                else {
                                    item { TextButton(onClick = { selectedId = ""; messages.clear(); refreshRecents() }) { Text("‹ 会话列表 · " + selectedId) } }
                                    items(messages, key = { it.uuid ?: (it.time.toString() + it.fromAccount) }) { msg ->
                                        Card(Modifier.fillMaxWidth()) { Column(Modifier.padding(10.dp)) {
                                            Text(msg.fromAccount.orEmpty(), style = MaterialTheme.typography.labelSmall)
                                            Text(msg.content.orEmpty(), style = MaterialTheme.typography.bodyLarge)
                                        } }
                                    }
                                }
                            }
                            if (selectedId.isNotBlank()) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedTextField(value = draft, onValueChange = { draft = it }, label = { Text("消息") }, modifier = Modifier.weight(1f), maxLines = 4)
                                Button(onClick = {
                                    val body = draft.trim(); val id = selectedId; val kind = selectedType
                                    if (body.isEmpty()) status = "消息内容为空。" else {
                                        val message = MessageBuilder.createTextMessage(id, kind, body)
                                        NIMClient.getService(MsgService::class.java).sendMessage(message, false)
                                            .setCallback(callback { _, error ->
                                                if (error != null) status = "发送失败：" + error
                                                else { draft = ""; refreshThread(id, kind); refreshRecents(); status = "消息已发送。" }
                                            })
                                    }
                                }) { Text("发送") }
                            }
                        }
                        "好友" -> {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedTextField(value = target, onValueChange = { target = it }, label = { Text("对方云信账号") }, modifier = Modifier.weight(1f), singleLine = true)
                                Button(onClick = {
                                    val id = target.trim()
                                    if (id.isBlank()) status = "填写对方云信账号。" else NIMClient.getService(FriendService::class.java)
                                        .addFriend(AddFriendData(id, VerifyType.VERIFY_REQUEST, "来自 AndaXin Beta"))
                                        .setCallback(callback { _, error -> status = error?.let { "好友申请失败：" + it } ?: "好友申请已提交。" })
                                }) { Text("申请") }
                            }
                            LazyColumn(Modifier.weight(1f).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                item { Text("好友列表（SDK 本地好友缓存）", style = MaterialTheme.typography.titleMedium) }
                                items(friends, key = { it.account }) { friend -> Card(Modifier.fillMaxWidth().clickable {
                                    target = friend.account; selectedId = friend.account; selectedType = SessionTypeEnum.P2P; tab = "会话"; refreshThread(friend.account, SessionTypeEnum.P2P)
                                }) { Text(friend.account, Modifier.padding(12.dp)) } }
                                item { Text("好友申请", style = MaterialTheme.typography.titleMedium) }
                                items(requests, key = { it.messageId }) { request -> Card(Modifier.fillMaxWidth()) { Column(Modifier.padding(10.dp)) {
                                    Text(request.fromAccount.orEmpty() + "：" + request.content.orEmpty())
                                    Row {
                                        TextButton(onClick = { answerFriendRequest(request, true) { status = it }; refreshFriends() }) { Text("接受") }
                                        TextButton(onClick = { answerFriendRequest(request, false) { status = it }; refreshFriends() }) { Text("忽略") }
                                    }
                                } } }
                            }
                        }
                        else -> {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedTextField(value = groupName, onValueChange = { groupName = it }, label = { Text("新群名称") }, modifier = Modifier.weight(1f), singleLine = true)
                                Button(onClick = {
                                    val name = groupName.trim()
                                    if (name.isBlank()) status = "填写群名称。" else {
                                        val fields = mapOf<TeamFieldEnum, java.io.Serializable>(
                                            TeamFieldEnum.Name to name,
                                            TeamFieldEnum.Introduce to "AndaXin Beta 群聊",
                                            TeamFieldEnum.VerifyType to VerifyTypeEnum.Apply,
                                        )
                                        NIMClient.getService(TeamService::class.java).createTeam(fields, TeamTypeEnum.Normal, "", emptyList())
                                            .setCallback(callback<CreateTeamResult> { result, error ->
                                                if (error != null) status = "创建群失败：" + error else {
                                                    groupName = ""; status = "已创建群 " + (result?.team?.id ?: "")
                                                    refreshTeams()
                                                }
                                            })
                                    }
                                }) { Text("创建群") }
                            }
                            LazyColumn(Modifier.weight(1f).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                items(teams, key = { it.id }) { team -> Card(Modifier.fillMaxWidth()) { Column(Modifier.padding(10.dp)) {
                                    Text(team.name + " · " + team.memberCount + " 人", style = MaterialTheme.typography.titleMedium)
                                    Text(team.id, style = MaterialTheme.typography.bodySmall)
                                    Row {
                                        TextButton(onClick = { selectedId = team.id; selectedType = SessionTypeEnum.Team; tab = "会话"; refreshThread(team.id, SessionTypeEnum.Team) }) { Text("进入聊天") }
                                        TextButton(onClick = { selectedId = team.id; status = "群 ID 已填入；填写成员学号后邀请。" }) { Text("邀请成员") }
                                        TextButton(onClick = { NIMClient.getService(TeamService::class.java).quitTeam(team.id).setCallback(callback { _, error -> status = error?.let { "退出群失败：" + it } ?: "已退出群。"; refreshTeams() }) }) { Text("退出群") }
                                    }
                                } } }
                            }
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedTextField(value = selectedId.takeIf { it.isNotBlank() } ?: "", onValueChange = { selectedId = it }, label = { Text("群 ID") }, modifier = Modifier.weight(1f), singleLine = true)
                                OutlinedTextField(value = memberCodes, onValueChange = { memberCodes = it }, label = { Text("成员学号，逗号分隔") }, modifier = Modifier.weight(1f), singleLine = true)
                                Button(onClick = {
                                    val id = selectedId.trim(); val members = memberCodes.split(',', '，', '\n').map { it.trim() }.filter { it.isNotBlank() }.distinct()
                                    if (id.isBlank() || members.isEmpty()) status = "填写群 ID 和至少一个成员账号。" else NIMClient.getService(TeamService::class.java).addMembers(id, members)
                                        .setCallback(callback<List<String>> { rejected, error -> status = error?.let { "邀请失败：" + it } ?: "邀请请求完成；未加入账号：" + rejected.orEmpty().joinToString() ; refreshTeams() })
                                }) { Text("邀请") }
                            }
                        }
                    }
                    status.takeIf { it.isNotBlank() }?.let {
                        val failed = listOf("失败", "错误", "未登录", "配置").any(it::contains)
                        Text(it, modifier = Modifier.fillMaxWidth(), style = MaterialTheme.typography.bodySmall,
                            color = if (failed) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary)
                    }
                }
            }
        }
    }

    private fun answerFriendRequest(request: SystemMessage, agree: Boolean, done: (String) -> Unit) {
        NIMClient.getService(FriendService::class.java).ackAddFriendRequest(request.fromAccount, agree)
            .setCallback(callback { _, error -> done(error?.let { "处理申请失败：" + it } ?: if (agree) "已接受好友申请。" else "已忽略好友申请。") })
    }
}
