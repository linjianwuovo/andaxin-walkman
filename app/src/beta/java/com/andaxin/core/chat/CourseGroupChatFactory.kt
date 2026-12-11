package com.andaxin.core.chat

import android.content.Context
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.andaxin.BuildConfig
import com.hyphenate.EMCallBack
import com.hyphenate.chat.EMClient
import com.hyphenate.chat.EMConversation
import com.hyphenate.chat.EMMessage
import com.hyphenate.chat.EMOptions
import com.hyphenate.chat.EMTextMessageBody
import kotlinx.coroutines.delay

/**
 * Beta 专属的课程群聊页，走环信（Easemob）——和官方 AI 课堂的群聊传输一致。
 * 只认服务端给的 imGroupId；没登录上就如实停在登录页，不伪造消息。
 */
internal object CourseGroupChatFactory {
    const val available: Boolean = true

    @Volatile private var inited = false

    /** 用 BuildConfig 里的 AppKey 初始化一次；返回需要展示给用户的提示（成功为 null）。 */
    private fun ensure(context: Context): String? {
        val key = BuildConfig.EASEMOB_APP_KEY.trim()
        if (key.isEmpty()) return "先在 local.properties 配置 easemob.appKey，再重新构建 Beta。"
        synchronized(this) {
            if (!inited) {
                val options = EMOptions().apply { setAppKey(key) }
                EMClient.getInstance().init(context.applicationContext, options)
                inited = true
            }
        }
        return null
    }

    private fun currentUserSafe(): String? = try {
        EMClient.getInstance().currentUser
    } catch (e: Throwable) {
        null
    }

    @Composable
    fun Screen(imGroupId: String, title: String, onBack: () -> Unit) {
        val context = LocalContext.current
        val listState = rememberLazyListState()

        var status by remember { mutableStateOf("") }
        var loggedIn by remember { mutableStateOf(currentUserSafe() != null) }
        var account by remember { mutableStateOf(currentUserSafe().orEmpty()) }
        var token by remember { mutableStateOf("") }
        var draft by remember { mutableStateOf("") }
        val rows = remember { mutableStateListOf<Pair<String, String>>() }

        fun conversation(): EMConversation? = try {
            EMClient.getInstance().chatManager()
                .getConversation(imGroupId, EMConversation.EMConversationType.GroupChat, true)
        } catch (e: Throwable) {
            status = e.message ?: e.javaClass.simpleName
            null
        }

        fun refresh() {
            if (imGroupId.isBlank()) return
            val c = conversation() ?: return
            val list = c.allMessages.orEmpty()
            rows.clear()
            list.forEach { m ->
                val body = m.body
                val text = if (body is EMTextMessageBody) body.message else "[非文本消息]"
                rows.add(m.from.orEmpty() to text.orEmpty())
            }
        }

        LaunchedEffect(Unit) { ensure(context)?.let { status = it } }

        LaunchedEffect(loggedIn) {
            if (!loggedIn) return@LaunchedEffect
            refresh()
            while (true) {
                delay(2500)
                refresh()
            }
        }

        LaunchedEffect(rows.size) {
            if (rows.isNotEmpty()) listState.scrollToItem(rows.lastIndex)
        }

        Scaffold { inner ->
            Column(
                Modifier.fillMaxSize().padding(inner).imePadding().padding(horizontal = 16.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    TextButton(onClick = onBack) { Text("返回") }
                    Text(title.ifBlank { "课程群聊" }, style = MaterialTheme.typography.titleLarge)
                    TextButton(onClick = { if (loggedIn) refresh() }) { Text("刷新") }
                }

                if (imGroupId.isBlank()) {
                    Text("没有群会话 ID，先回课程页确认这个群的关联状态。")
                    return@Scaffold
                }

                if (!loggedIn) {
                    Text("这个群走环信。用环信账号登录后就能收发群消息。")
                    if (status.isNotBlank()) Text(status, color = MaterialTheme.colorScheme.error)
                    OutlinedTextField(
                        value = account,
                        onValueChange = { account = it },
                        label = { Text("环信账号") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = token,
                        onValueChange = { token = it },
                        label = { Text("环信 token") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Button(
                        onClick = {
                            val id = account.trim()
                            val tk = token.trim()
                            if (id.isEmpty() || tk.isEmpty()) {
                                status = "账号和 token 都要填。"
                                return@Button
                            }
                            status = "正在登录…"
                            EMClient.getInstance().loginWithToken(id, tk, object : EMCallBack {
                                override fun onSuccess() {
                                    loggedIn = true
                                    status = ""
                                    refresh()
                                }

                                override fun onError(code: Int, error: String?) {
                                    status = "登录失败 $code " + (error ?: "")
                                }
                            })
                        },
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text("登录环信") }
                } else {
                    if (status.isNotBlank()) Text(status, color = MaterialTheme.colorScheme.error)
                    LazyColumn(Modifier.weight(1f).fillMaxWidth(), state = listState) {
                        items(rows) { (from, text) ->
                            Column(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                                Text(from, style = MaterialTheme.typography.labelSmall)
                                Text(text, style = MaterialTheme.typography.bodyLarge)
                            }
                        }
                    }
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = draft,
                            onValueChange = { draft = it },
                            label = { Text("发消息") },
                            modifier = Modifier.weight(1f),
                        )
                        Button(
                            onClick = {
                                val t = draft.trim()
                                if (t.isEmpty()) return@Button
                                try {
                                    val msg = EMMessage.createTextSendMessage(t, imGroupId)
                                    msg.setChatType(EMMessage.ChatType.GroupChat)
                                    EMClient.getInstance().chatManager().sendMessage(msg)
                                    draft = ""
                                    refresh()
                                } catch (e: Throwable) {
                                    status = e.message ?: e.javaClass.simpleName
                                }
                            },
                        ) { Text("发送") }
                    }
                }
            }
        }
    }
}
