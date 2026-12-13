package com.andaxin.core.chat

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import java.net.URLEncoder
import com.andaxin.core.store.SchoolIdentity
import com.andaxin.core.store.SessionStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.FormBody
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

internal object OfficialApiWorkbench {
    private fun urlFormEncode(value: String): String = URLEncoder.encode(value, Charsets.UTF_8.name())
    private val http = OkHttpClient.Builder()
        .followRedirects(false)
        .followSslRedirects(false)
        .callTimeout(25, TimeUnit.SECONDS)
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .build()
    private val fixedUrls = officialApiCatalog.map { it.url }.toSet()
    private val safeHosts = setOf("in.aiit.edu.cn", "kq.aiit.edu.cn", "ywlz.aiit.edu.cn", "ims.aiit.edu.cn")
    private val secretKey = Regex("(?i)(access[_-]?token|refresh[_-]?token|token|ticket|password|authorization|secret|credential)")

    @Composable
    fun Screen(session: SessionStore, onBack: () -> Unit) {
        val scope = rememberCoroutineScope()
        var identity by remember { mutableStateOf<SchoolIdentity?>(null) }
        var refreshToken by remember { mutableStateOf<String?>(null) }
        var selectedName by remember { mutableStateOf(officialApiCatalog.first().name) }
        var query by remember { mutableStateOf("") }
        var category by remember { mutableStateOf("全部") }
        var response by remember { mutableStateOf("") }
        var loading by remember { mutableStateOf(false) }
        var confirm by remember { mutableStateOf(false) }
        val values = remember(selectedName) { mutableStateMapOf<String, String>() }
        val selected = officialApiCatalog.firstOrNull { it.name == selectedName } ?: officialApiCatalog.first()
        val categories = remember { listOf("全部") + officialApiCatalog.map { it.category }.distinct() }
        val visible = officialApiCatalog.filter {
            (category == "全部" || it.category == category) &&
                (query.isBlank() || (it.name + it.description + it.url + it.status).contains(query.trim(), ignoreCase = true))
        }

        LaunchedEffect(session) {
            identity = runCatching { session.identity() }.getOrNull()
            refreshToken = runCatching { session.refreshToken() }.getOrNull()
        }
        LaunchedEffect(selectedName) {
            values.clear()
            selected.fields.forEach { if (it.defaultValue.isNotEmpty()) values[it.key] = it.defaultValue }
            response = ""
        }

        fun runRequest() {
            if (!selected.callable || loading) return
            if (selected.auth != "none" && identity == null) {
                response = "需要先登录 AndaXin；工作台只读取现有登录态，不会发送登录请求。"
                return
            }
            val params = buildList {
                selected.fields.forEach { field ->
                    val value = when (field.source) {
                        "userCode" -> identity?.userCode.orEmpty()
                        "userName" -> identity?.userName.orEmpty()
                        "userType" -> identity?.userType.orEmpty().ifBlank { "1" }
                        "accessToken" -> identity?.accessToken.orEmpty()
                        "refreshToken" -> refreshToken.orEmpty()
                        "appId" -> "11111111111111111111111111111111"
                        "attendanceToken" -> identity?.let { it.userCode + "_" + it.accessToken }.orEmpty()
                        "constant" -> field.defaultValue
                        else -> values[field.key].orEmpty().ifBlank { field.defaultValue }
                    }
                    if (field.source != "input" || value.isNotBlank()) add(field.key to value)
                }
                addAll(authFields(selected.auth, identity, refreshToken, selected.method))
            }.distinctBy { it.first }
            val invalid = selected.fields.firstOrNull {
                it.source == "input" && values[it.key].orEmpty().ifBlank { it.defaultValue }.isBlank()
            }
            if (invalid != null) {
                response = "请填写：" + invalid.label
                return
            }
            loading = true
            response = "发送中（本次调用由你点击确认后触发）。"
            scope.launch {
                response = withContext(Dispatchers.IO) { execute(selected, params) }
                loading = false
            }
        }

        Scaffold { inset ->
            Column(Modifier.fillMaxSize().padding(inset).padding(horizontal = 16.dp, vertical = 10.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    TextButton(onClick = onBack) { Text("返回") }
                    Text("官方接口工作台 · Beta", style = MaterialTheme.typography.titleMedium)
                    TextButton(onClick = {
                        scope.launch {
                            identity = runCatching { session.identity() }.getOrNull()
                            refreshToken = runCatching { session.refreshToken() }.getOrNull()
                        }
                    }) { Text("刷新登录态") }
                }
                Text("固定官方路由 · ${officialApiCatalog.size} 项（59 条 Volley + ${officialApiCatalog.size - 59} 条独立 OkHttp）。请求只在点击发送后执行；身份凭据从本机登录态自动注入且不显示。", style = MaterialTheme.typography.bodySmall)
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(query, { query = it }, Modifier.fillMaxWidth(), label = { Text("搜索接口、功能、路径") }, singleLine = true)
                Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    categories.forEach { item ->
                        if (item == category) Button(onClick = { category = item }) { Text(item) }
                        else OutlinedButton(onClick = { category = item }) { Text(item) }
                    }
                }
                Text(visible.size.toString() + " 项 · 点击列表切换详情", style = MaterialTheme.typography.labelMedium, modifier = Modifier.padding(vertical = 4.dp))
                LazyColumn(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    items(visible, key = { it.name }) { item ->
                        Card(Modifier.fillMaxWidth().clickable { selectedName = item.name }) {
                            Column(Modifier.padding(10.dp)) {
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text(item.name, style = MaterialTheme.typography.titleSmall)
                                    Text(item.status, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                                }
                                Text(item.description, style = MaterialTheme.typography.bodySmall)
                                Text(item.method + "  " + item.url, style = MaterialTheme.typography.labelSmall)
                            }
                        }
                    }
                }
                Card(Modifier.fillMaxWidth()) {
                    Column(Modifier.fillMaxWidth().heightIn(max = 330.dp).verticalScroll(rememberScrollState()).padding(12.dp)) {
                        Text(selected.name + " · " + selected.status, style = MaterialTheme.typography.titleMedium)
                        Text(selected.statusNote, style = MaterialTheme.typography.bodySmall)
                        Text("来源：" + selected.source + "   ·   " + selected.method + " " + selected.url, style = MaterialTheme.typography.labelSmall)
                        if (selected.auth != "none") {
                            Text(if (identity == null) "登录态：未登录" else "登录态：" + identity?.userCode + "（令牌字段自动注入并隐藏）", style = MaterialTheme.typography.bodySmall)
                        }
                        selected.fields.forEach { field ->
                            if (field.source == "input") {
                                OutlinedTextField(
                                    value = values[field.key].orEmpty(), onValueChange = { values[field.key] = it },
                                    modifier = Modifier.fillMaxWidth().padding(top = 4.dp), label = { Text(field.label) },
                                    singleLine = field.key !in setOf("memberInfo", "content", "url"),
                                    visualTransformation = if (field.sensitive) PasswordVisualTransformation() else androidx.compose.ui.text.input.VisualTransformation.None,
                                )
                            } else {
                                val display = if (field.source == "accessToken" || field.source == "refreshToken" || field.source == "attendanceToken") "自动注入（隐藏）" else field.defaultValue.ifBlank { "自动注入" }
                                Text(field.label + "：" + display, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 5.dp))
                            }
                        }
                        if (selected.fields.isEmpty()) Text("本接口没有额外业务参数。", style = MaterialTheme.typography.bodySmall)
                        Button(onClick = { if (selected.mutating) confirm = true else runRequest() }, enabled = selected.callable && !loading, modifier = Modifier.padding(top = 8.dp)) {
                            Text(if (!selected.callable) "默认禁用" else if (loading) "请求中…" else if (selected.mutating) "确认后发送（会改变服务端状态）" else "发送请求")
                        }
                        if (selected.mutating) Text("此操作可能发短信、改变关系/群组/公告/点赞或上报设备信息；确认后才会发送。", style = MaterialTheme.typography.bodySmall)
                        if (response.isNotBlank()) Text("响应 / 状态\n" + response, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 8.dp))
                    }
                }
            }
        }
        if (confirm) AlertDialog(
            onDismissRequest = { confirm = false },
            title = { Text("确认调用会改变状态的接口？") },
            text = { Text(selected.name + "\n" + selected.method + " " + selected.url + "\n\n将以当前登录身份提交表单。对方服务端可能立即生效；继续后才会发送。") },
            confirmButton = { TextButton(onClick = { confirm = false; runRequest() }) { Text("确认发送") } },
            dismissButton = { TextButton(onClick = { confirm = false }) { Text("取消") } },
        )
    }

    private fun authFields(mode: String, id: SchoolIdentity?, refresh: String?, method: String): List<Pair<String, String>> {
        if (mode == "none") return emptyList()
        val who = id ?: return emptyList()
        // Official Volley POST first applies URLEncoder in addCommonParams, then FormBody encoding; GET appends the pre-encoded query raw.
        val encodedName = urlFormEncode(who.userName)
        val appId = "11111111111111111111111111111111"
        return when (mode) {
            "standard" -> listOf("access_token" to who.accessToken, "_userCode" to who.userCode, "userId" to who.userCode, "_userName" to encodedName, "_userType" to who.userType.ifBlank { "1" }, "appId" to appId)
            "legacy-new" -> listOf("access_token" to who.accessToken, "_userCode" to who.userCode, "userCode " to who.userCode, "_userName" to encodedName, "_userType" to who.userType.ifBlank { "1" })
            "authority" -> listOf("access_token" to who.accessToken, "_userCode" to who.userCode, "userId" to who.userCode, "_userName" to who.userName, "appId" to appId)
            "portal1", "portal2" -> listOf("access_token" to who.accessToken, "_userCode" to who.userCode, "userId" to who.userCode, "_userType" to if (mode == "portal2") "2" else "1", "_userName" to who.userName, "appId" to appId)
            "attendance" -> listOf("token" to (who.userCode + "_" + who.accessToken))
            "refresh" -> listOf("refresh_token" to refresh.orEmpty())
            else -> emptyList()
        }
    }

    private fun execute(entry: OfficialApiEntry, params: List<Pair<String, String>>): String = try {
        require(entry.url in fixedUrls) { "接口不在内置固定路由清单中" }
        val base = entry.url.toHttpUrl()
        require(base.isHttps || base.host == "ims.aiit.edu.cn") { "接口协议不在固定工作台清单中" }
        require(base.host in safeHosts) { "接口主机不在固定工作台清单中" }
        val request = if (entry.method == "GET") {
            val url = base.newBuilder().apply { params.forEach { (key, value) ->
                if ((entry.auth == "standard" || entry.auth == "legacy-new") && key == "_userName") addEncodedQueryParameter(key, value)
                else addQueryParameter(key, value)
            } }.build()
            Request.Builder().url(url).get().build()
        } else {
            val body = FormBody.Builder().apply { params.forEach { add(it.first, it.second) } }.build()
            Request.Builder().url(base).post(body).build()
        }
        http.newCall(request).execute().use { res ->
            val body = res.body
            val rendered = if (body == null) "" else {
                val source = body.source()
                val buffer = okio.Buffer()
                var total = 0L
                val maxBytes = 64 * 1024L
                while (total <= maxBytes) {
                    val read = source.read(buffer, minOf(8 * 1024L, maxBytes + 1 - total))
                    if (read == -1L) break
                    total += read
                }
                if (total > maxBytes) "[响应体超过 64 KiB，已隐藏]"
                else redact(buffer.readUtf8(), entry.name == "getWelcomeUaacTicket").take(12_000)
            }
            "HTTP " + res.code + " " + res.message + "\n" + rendered
        }
    } catch (e: Exception) {
        "请求失败：" + redact(e.message ?: e.javaClass.simpleName)
    }

    private fun redact(input: String, opaqueData: Boolean = false): String {
        val json = runCatching { JSONObject(input) }.getOrNull()
        if (json != null) return redactJson(json, opaqueData).toString(2)
        val array = runCatching { JSONArray(input) }.getOrNull()
        if (array != null) return redactJson(array, opaqueData).toString(2)
        if (opaqueData) return "[响应已隐藏：UAAC ticket 接口返回非 JSON 内容]"
        val pattern = Regex("""(?i)(access[_-]?token|refresh[_-]?token|token|ticket|password|authorization|secret|credential)(\s*[=:]\s*)("[^"]*"|[^,}\s]+)""")
        return pattern.replace(input) { m -> m.groupValues[1] + m.groupValues[2] + "\"***\"" }
    }

    private fun redactJson(value: JSONObject, opaqueData: Boolean = false): JSONObject {
        val out = JSONObject()
        val keys = value.keys()
        while (keys.hasNext()) {
            val key = keys.next()
            val item = value.opt(key)
            out.put(key, if (secretKey.containsMatchIn(key) || (opaqueData && key == "data")) "***" else when (item) {
                is JSONObject -> redactJson(item, opaqueData)
                is JSONArray -> redactJson(item, opaqueData)
                null -> JSONObject.NULL
                else -> item
            })
        }
        return out
    }

    private fun redactJson(value: JSONArray, opaqueData: Boolean = false): JSONArray {
        val out = JSONArray()
        for (i in 0 until value.length()) {
            val item = value.opt(i)
            out.put(when (item) { is JSONObject -> redactJson(item, opaqueData); is JSONArray -> redactJson(item, opaqueData); null -> JSONObject.NULL; else -> item })
        }
        return out
    }
}
