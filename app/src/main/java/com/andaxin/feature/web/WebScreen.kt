package com.andaxin.feature.web

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.media.MediaRecorder
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.webkit.JavascriptInterface
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.core.content.ContextCompat
import com.andaxin.app.LocalAppGraph
import com.andaxin.core.design.Gap
import com.andaxin.core.design.GlassBackButton
import com.andaxin.core.design.GlassBackInset
import com.andaxin.core.design.LocalInk
import com.andaxin.core.design.Radius
import com.andaxin.core.design.Type
import com.andaxin.core.design.appearancePageColor
import com.andaxin.core.map.LatLng
import com.andaxin.feature.aiclass.CameraPreview
import com.andaxin.shell.Sheet
import io.github.neoruaa.glasmio.glass.GlasmioBackdropHost
import io.github.neoruaa.glasmio.scaffold.GlasmioScaffold
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.io.File
import java.util.Locale

/*
 * 应用内的一个网页容器。
 *
 * 为什么要它：首页服务清单上那七格（`getNewAppServiceHome.do` 给的）每一条都是一条
 * `https://xxx.aiit.edu.cn/…` 的 H5 直链，官方 App 自己就是开 WebView 装的。
 * 我们不做"跳到系统浏览器/跳到安小信"那一套 —— 那等于把这条功能又送回厂商 App 手里。
 *
 * 这一族链接的会话怎么带，我们没有证据。10-20 把现存抓包里所有 GET 扫了一遍
 * （`lxtmp/_shape5.md` §②），URL 上带 token 形态的只有校园卡那三跳（17wanxiao）、
 * `zhxy-information/mobile/valid.do`、FIF 的单点登录、sports 的 getServerTime ——
 * **服务清单里任何一条 H5 的 GET 都没在 URL 上拼过 access_token**。
 * 所以官方是靠什么让这个页面认人的（Cookie？页面自己再走一次 SSO？），磁盘上没有答案。
 * 这一屏因此把"可能要你再登一次"写在页面上，而不是等用户自己去猜为什么是登录页。
 *
 * 11-26 补：官方 WebActivity 里的 `webViewJavaScriptFunction` 桥（addJavascriptInterface
 * 注册名 "android" 与 "IFLYAPP"）原先只在磁盘上躺着，页面调用的 scanCode / callAppRecord /
 * serviceUrlJump 全部打空。这次把整张桥接回容器，原生侧能做的都落到本机能力上。
 */

/**
 * 路由里带 URL 不能用原串：`?`、`&`、`#` 都会把导航的路径匹配切坏
 * （校方那条就有 `#/portal/index` 这种井号路由）。
 * 所以进出各转一次 URL-safe Base64（无填充），字符集只剩 A-Za-z0-9-_，一定安全。
 */
fun encodeUrl(url: String): String =
    java.util.Base64.getUrlEncoder().withoutPadding()
        .encodeToString(url.toByteArray(Charsets.UTF_8))

fun decodeUrl(s: String): String =
    runCatching { String(java.util.Base64.getUrlDecoder().decode(s), Charsets.UTF_8) }.getOrDefault("")

@Composable
@SuppressLint("SetJavaScriptEnabled")
fun WebScreen(
    encoded: String,
    title: String,
    onBack: () -> Unit,
    onSportPayload: (String) -> Unit = {},
    onRoute: (String) -> Unit = {},
) {
    val graph = LocalAppGraph.current
    val context = androidx.compose.ui.platform.LocalContext.current
    val ink = LocalInk.current
    val url = remember(encoded) { decodeUrl(encoded) }
    var pageTitle by remember { mutableStateOf("") }
    // WebViewClient 只在"开始/结束"两个点回调，没有逐帧进度，所以这里就一个布尔 ——
    // 装个假的百分比条反而看着像在动。
    var loading by remember { mutableStateOf(true) }
    var canGoBack by remember { mutableStateOf(false) }
    var webView by remember { mutableStateOf<WebView?>(null) }
    var scanVisible by remember { mutableStateOf(false) }
    var recordVisible by remember { mutableStateOf(false) }
    var notice by remember { mutableStateOf<String?>(null) }
    var identity by remember { mutableStateOf<com.andaxin.core.store.SchoolIdentity?>(null) }
    LaunchedEffect(Unit) { identity = graph.session.identity() }
    val sportNow by rememberUpdatedState(onSportPayload)
    val routeNow by rememberUpdatedState(onRoute)
    val scope = androidx.compose.runtime.rememberCoroutineScope()

    BackHandler(enabled = canGoBack) { webView?.goBack() }

    LaunchedEffect(notice) {
        if (notice != null) {
            delay(2600)
            notice = null
        }
    }

    fun loadInWeb(target: String) {
        if (target.isBlank()) {
            notice = "这条跳转没有地址"
            return
        }
        webView?.loadUrl(target)
    }

    fun serviceJump(type: Int, target: String) {
        when (type) {
            0 -> scope.launch {
                val identity = graph.session.identity()
                loadInWeb(target + (identity?.userCode ?: "") + "/1")
            }
            5 -> scope.launch {
                val identity = graph.session.identity()
                val userCode = identity?.userCode ?: ""
                val userType = identity?.userType ?: "1"
                loadInWeb(
                    "http://sports.aiit.edu.cn:8082/dist/#/home?studentCode=" +
                        java.net.URLEncoder.encode(userCode, "UTF-8") + "&_userType=" +
                        java.net.URLEncoder.encode(userType, "UTF-8"),
                )
            }
            6 -> scope.launch {
                val identity = graph.session.identity()
                loadInWeb(
                    appendQuery(
                        appendQuery(target, "studentCode", identity?.userCode ?: ""),
                        "_userType",
                        identity?.userType ?: "1",
                    ),
                )
            }
            7 -> scope.launch {
                val identity = graph.session.identity()
                if (identity == null) {
                    notice = "请先登录再打开这项服务"
                    return@launch
                }
                graph.auth.getLoginStatus(identity)
                    .onSuccess { status ->
                        if (status.active) loadInWeb(target) else notice = status.message.ifBlank { "实践平台返回未登录，请先登录一次" }
                    }
                    .onFailure { notice = it.message ?: "查询实践平台登录状态失败" }
            }
            8 -> scope.launch {
                val identity = graph.session.identity()
                val password = graph.session.passwordBlob()?.let { graph.vault.open(it) }
                if (identity == null) {
                    notice = "请先登录再打开这项服务"
                } else if (password.isNullOrBlank()) {
                    notice = "这项服务要用本机记住的密码换票，请先在登录页勾选「记住密码」再登录"
                } else {
                    graph.auth.getWelcomeUaacTicket(identity, password)
                        .onSuccess { ticket -> loadInWeb(appendQuery(target, "ticket", ticket)) }
                        .onFailure { notice = it.message ?: "换取服务票据失败" }
                }
            }
            else -> loadInWeb(target)
        }
    }

    fun serviceJumpNew(payload: String) {
        val obj = runCatching { JSONObject(payload) }.getOrNull()
        if (obj == null) {
            notice = "服务参数解不开"
            return
        }
        val id = obj.optString("id")
        val name = obj.optString("mc")
        val parentFlag = obj.optString("parentFlag")
        val onlineFlag = obj.optString("onlineFlag")
        val jumpType = obj.optString("sfysfw").toIntOrNull() ?: 0
        val jumpUrl = obj.optString("sjdfwdz")
        when {
            parentFlag == "1" -> loadInWeb("https://in.aiit.edu.cn/app-portal/#/moreService?id=" + id + "&title=" + name)
            onlineFlag == "1" -> scope.launch {
                val version = graph.official.checkServiceVersion(id).getOrNull()
                if (version == "0") loadInWeb("https://in.aiit.edu.cn/app-portal/#/serviceGuide?id=" + id)
                else serviceJump(jumpType, jumpUrl)
            }
            else -> serviceJump(jumpType, jumpUrl)
        }
    }

    val hooks = remember { WebBridgeHooks() }
    hooks.sport = { payload -> sportNow(payload) }
    hooks.serviceJump = { type, target -> serviceJump(type, target) }
    hooks.serviceJumpNew = { payload -> serviceJumpNew(payload) }
    hooks.h5Params = { "studentCode=" + (identity?.userCode ?: "") + "&_userType=" + (identity?.userType ?: "1") }
    hooks.scan = { scanVisible = true }
    hooks.record = { recordVisible = true }
    hooks.route = { routeNow(it) }
    hooks.load = { loadInWeb(it) }
    hooks.logout = {
        scope.launch {
            graph.session.signOut()
            onBack()
        }
    }
    hooks.cacheSize = { cacheSizeText(context) }
    hooks.clearCache = {
        webView?.clearCache(true)
        webView?.clearFormData()
        webView?.clearHistory()
        notice = "网页缓存已清理"
    }
    hooks.location = { locationJson(graph.gps.lastKnown()) }
    hooks.share = { payload -> shareText(context, payload) }
    hooks.finish = { action ->
        when (action) {
            "ReturnHome" -> routeNow("home")
            "ReturnLogin" -> {
                scope.launch { graph.session.signOut() }
                onBack()
            }
            "ReturnCircle" -> Unit
            else -> if (webView?.canGoBack() == true) webView?.goBack() else onBack()
        }
    }
    hooks.reload = { webView?.reload() }
    hooks.js = { expression -> webView?.evaluateJavascript(expression, null) }
    hooks.notice = { message -> notice = message }
    val bridge = remember { SchoolJsBridge(context, hooks) }

    GlasmioBackdropHost(
        modifier = Modifier.fillMaxSize(),
        sampledContent = {
            Box(Modifier.fillMaxSize().background(appearancePageColor()))
        },
        overlayContent = {
            Box(Modifier.fillMaxSize()) {
                GlasmioScaffold(
                    containerColor = appearancePageColor(),
                ) { bars ->
                    Column(
                        Modifier
                            .fillMaxSize()
                            .padding(bars)
                            .background(appearancePageColor()),
                    ) {
                        // 标题原来在那条 52dp 的假顶栏里；11-02 起跟内容一起放，返回钮浮在它左上方。
                        Text(
                            pageTitle.ifBlank { title.ifBlank { url.take(28) } },
                            fontSize = Type.display,
                            fontWeight = FontWeight.SemiBold,
                            color = ink.strong,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.fillMaxWidth().padding(top = GlassBackInset, start = Gap.screen, end = Gap.screen),
                        )
                        if (url.isBlank()) {
                            Text("地址是空的，进不来。", fontSize = Type.body, color = ink.faint, modifier = Modifier.padding(Gap.lg))
                            return@Column
                        }
                        // 这一句只对**校内页面**说：它解释的是"为什么点进来是个登录页"。
                        // 关于页那颗「release 页」开的是我们自己的 GitHub 仓，挂这句就成了胡说（10-25 凌晨那张截图）。
                        if (Uri.parse(url).host.orEmpty().let { isSchoolHost(it) }) {
                            Sheet(modifier = Modifier.padding(horizontal = Gap.screen, vertical = Gap.sm)) {
                                Text(
                                    "这是学校自己的页面，可能要你再登录一次。",
                                    fontSize = Type.micro,
                                    color = ink.faint,
                                    lineHeight = Type.metaLine,
                                )
                            }
                        }
                        Box(Modifier.fillMaxSize()) {
                            AndroidView(
                                modifier = Modifier.fillMaxSize(),
                                factory = { ctx ->
                                    WebView(ctx).apply {
                                        settings.javaScriptEnabled = true
                                        settings.domStorageEnabled = true
                                        settings.loadsImagesAutomatically = true
                                        // 默认的 desktop UA 会被不少学校 H5 当成电脑端，路由直接走错分支
                                        settings.useWideViewPort = true
                                        settings.loadWithOverviewMode = true
                                        addJavascriptInterface(bridge, "android")
                                        addJavascriptInterface(bridge, "IFLYAPP")
                                        webViewClient = object : WebViewClient() {
                                            override fun shouldOverrideUrlLoading(
                                                view: WebView?,
                                                request: WebResourceRequest?,
                                            ): Boolean {
                                                // 跳出容器的两条规矩：校内那几域放行（H5 里跳来跳去是正常路径），
                                                // 我们自己那个 GitHub 仓也放行 —— 关于页那颗「release 页」开的就是它，
                                                // 页面上"浏览全部 release / 看附件"那些链接再点下去不许变死路。
                                                // 其余域名不放行：那条路尽头多半是"去装官方 App"。
                                                val host = request?.url?.host.orEmpty()
                                                return host.isNotEmpty() && !(isSchoolHost(host) || isOurReleaseHost(host))
                                            }

                                            override fun onPageStarted(view: WebView?, url: String?, picture: Bitmap?) {
                                                loading = true
                                            }

                                            override fun onPageFinished(view: WebView?, url: String?) {
                                                loading = false
                                                pageTitle = view?.title.orEmpty()
                                                canGoBack = view?.canGoBack() == true
                                            }
                                        }
                                        // 多窗口默认就是关的：页面里 target=_blank 那种链接会被丢在当前页里跳，
                                        // 不开新窗（开新窗没接 WebChromeClient 就是"点了没反应"）
                                        webView = this
                                        loadUrl(url)
                                    }
                                },
                                update = { },
                            )
                            if (loading) {
                                Text(
                                    "打开中…",
                                    fontSize = Type.micro,
                                    color = ink.muted,
                                    modifier = Modifier
                                        .align(Alignment.TopStart)
                                        .padding(Gap.md)
                                        .background(ink.hairline, Radius.tag)
                                        .padding(horizontal = Gap.md, vertical = Gap.xs),
                                )
                            }
                        }
                    }
                }
                Box(Modifier.align(Alignment.TopStart).statusBarsPadding().padding(start = Gap.screen, top = Gap.sm)) {
                    GlassBackButton(onBack = { if (canGoBack) webView?.goBack() else onBack() })
                }
                notice?.let { message ->
                    Text(
                        message,
                        fontSize = Type.micro,
                        color = ink.body,
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .padding(bottom = 96.dp, start = Gap.lg, end = Gap.lg)
                            .background(ink.hairline, Radius.tag)
                            .padding(horizontal = Gap.md, vertical = Gap.sm),
                    )
                }
            }
        },
    )

    if (scanVisible) {
        ScanDialog(
            onDismiss = { scanVisible = false },
            onCode = { raw ->
                scanVisible = false
                val args = JSONObject().put("result", raw).toString()
                webView?.evaluateJavascript("scanCodeReturn(" + args + ")", null)
            },
        )
    }
    if (recordVisible) {
        AudioRecordDialog(
            upload = { file -> graph.extra.uploadScpsFileResult(file) },
            onDismiss = { recordVisible = false },
            onDone = { upload, seconds ->
                recordVisible = false
                val args = listOf(upload.id, upload.imgUrl, upload.fileUrl, seconds.toString())
                    .joinToString(",") { JSONObject.quote(it) }
                webView?.evaluateJavascript("toAndroidH5RecordFile(" + args + ")", null)
                notice = "语音已上传"
            },
        )
    }
}

/** 桥接回调：Composable 每次重组把新的 lambda 写进来，bridge 对象本身保持稳定。 */
private class WebBridgeHooks {
    var sport: (String) -> Unit = {}
    var serviceJump: (Int, String) -> Unit = { _, _ -> }
    var serviceJumpNew: (String) -> Unit = {}
    var h5Params: () -> String = { "" }
    var scan: () -> Unit = {}
    var record: () -> Unit = {}
    var route: (String) -> Unit = {}
    var load: (String) -> Unit = {}
    var logout: () -> Unit = {}
    var cacheSize: () -> String = { "0.0MB" }
    var clearCache: () -> Unit = {}
    var location: () -> String = { "" }
    var share: (String) -> Unit = {}
    var finish: (String) -> Unit = {}
    var reload: () -> Unit = {}
    var js: (String) -> Unit = {}
    var notice: (String) -> Unit = {}
}

/**
 * 官方 `WebActivity.webViewJavaScriptFunction` 的对位实现。
 *
 * 注意两件事：
 * 1. 桥方法在 WebView 的 JS 线程上被调用，凡是碰 Compose 状态的都用 Handler 回主线程；
 * 2. `getBaiduMapLocation` 的回调字段原版就拼错成 `"ture"`，页面按那个字段判断，不能改成 true。
 */
private class SchoolJsBridge(
    private val context: Context,
    private val hooks: WebBridgeHooks,
) {
    private val main = Handler(Looper.getMainLooper())

    private fun run(block: () -> Unit) {
        main.post(block)
    }

    @JavascriptInterface
    fun goAttendance(payload: String) = run { hooks.sport(payload) }

    @JavascriptInterface
    fun goRunning(payload: String) = run { hooks.sport(payload) }

    @JavascriptInterface
    fun goSupplementRunning(payload: String) = run { hooks.sport(payload) }

    @JavascriptInterface
    fun getHistoryRecord(payload: String) = run { hooks.sport(payload) }

    @JavascriptInterface
    fun scanCode() = run { hooks.scan() }

    @JavascriptInterface
    fun scanCode(payload: String) = run { hooks.scan() }

    @JavascriptInterface
    fun serviceUrlJump(type: Int, url: String) = run { hooks.serviceJump(type, url) }

    @JavascriptInterface
    fun serviceUrlJump(type: String, url: String) = run { hooks.serviceJump(type.toIntOrNull() ?: 0, url) }

    @JavascriptInterface
    fun serviceUrlJumpNew(payload: String) = run { hooks.serviceJumpNew(payload) }

    @JavascriptInterface
    fun pushView(payload: String) = run { hooks.load("https://in.aiit.edu.cn/zhxy-new-scps/index.do#" + payload) }

    @JavascriptInterface
    fun refreshService() = run { hooks.reload() }

    @JavascriptInterface
    fun uploadFile() = run { hooks.notice("网页要选文件，这一版还没接系统文件选择器") }

    @JavascriptInterface
    fun reEnter() = run { hooks.logout() }

    @JavascriptInterface
    fun reEnter(payload: String) = run { hooks.logout() }

    @JavascriptInterface
    fun toSearch() = run { hooks.route("campus/search") }

    @JavascriptInterface
    fun jumpBiologicalApp() = run { hooks.notice("这一版没有生物信息采集页") }

    @JavascriptInterface
    fun callPhone(phone: String) {
        try {
            val intent = Intent(Intent.ACTION_DIAL)
            intent.data = Uri.parse("tel:" + phone)
            intent.flags = Intent.FLAG_ACTIVITY_NEW_TASK
            context.startActivity(intent)
        } catch (_: Throwable) {
        }
    }

    @JavascriptInterface
    fun photoModify(url: String) = run { hooks.notice("原版头像页还没移植到本机") }

    @JavascriptInterface
    fun callAppRecord() = run { hooks.record() }

    @JavascriptInterface
    fun docPreView(url: String, unused: String?, name: String?, extension: String?) {
        if (url.isBlank()) return
        try {
            val intent = Intent(Intent.ACTION_VIEW)
            intent.data = Uri.parse(url)
            intent.flags = Intent.FLAG_ACTIVITY_NEW_TASK
            context.startActivity(intent)
        } catch (_: Throwable) {
            run { hooks.notice("没有能打开这个文件的程序") }
        }
    }

    @JavascriptInterface
    fun getBaiduMapLocation() {
        main.post {
            hooks.js("getBaiduMapLocationBack(" + hooks.location() + ")")
        }
    }

    @JavascriptInterface
    fun getBaiduMapLocation(type: String) = getBaiduMapLocation()

    @JavascriptInterface
    fun getCacheSize(): String = runCatching { hooks.cacheSize() }.getOrDefault("0.0MB")

    @JavascriptInterface
    fun clearCache() = run { hooks.clearCache() }

    @JavascriptInterface
    fun logout() = run { hooks.logout() }

    @JavascriptInterface
    fun jumpAboutApp() = run { hooks.route("about") }

    @JavascriptInterface
    fun jumpRefaceAudio() = run { hooks.clearCache() }

    @JavascriptInterface
    fun pushServiceView(payload: String) {
        run {
            val obj = runCatching { JSONObject(payload) }.getOrNull()
            val target = obj?.optString("url").orEmpty()
            if (target.isBlank()) {
                hooks.notice("这条服务没有跳转地址")
            } else {
                val name = obj?.optString("name").orEmpty()
                if (name.isNotBlank()) hooks.notice("正在打开 " + name)
                hooks.load(target)
            }
        }
    }

    @JavascriptInterface
    fun share2IMFriend(payload: String) = run { hooks.share(payload) }

    @JavascriptInterface
    fun returnFromIscToAppFunc(action: String) = run { hooks.finish(action) }

    @JavascriptInterface
    fun onPulldownLoading() = run { hooks.reload() }

    @JavascriptInterface
    fun resume(payload: String) = run { hooks.load("http://ims.aiit.edu.cn/dist/index.html#" + payload + "?" + hooks.h5Params()) }

    @JavascriptInterface
    fun postList(payload: String) = run { hooks.load("http://ims.aiit.edu.cn/dist/index.html#" + payload + "?" + hooks.h5Params()) }

    @JavascriptInterface
    fun checkUpdate() = run { hooks.route("about") }

    @JavascriptInterface
    fun onReceivedEvent(first: String?, second: String?, third: String?) = Unit
}

@Composable
private fun ScanDialog(onDismiss: () -> Unit, onCode: (String) -> Unit) {
    val context = androidx.compose.ui.platform.LocalContext.current
    var granted by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED)
    }
    val request = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted = it }
    LaunchedEffect(Unit) { if (!granted) request.launch(Manifest.permission.CAMERA) }
    Dialog(onDismissRequest = onDismiss) {
        Surface(shape = Radius.field, color = MaterialTheme.colorScheme.surface) {
            Column(Modifier.fillMaxWidth().height(560.dp)) {
                Text(
                    "扫一扫",
                    fontSize = Type.title,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.padding(horizontal = Gap.lg, vertical = Gap.md),
                )
                Box(Modifier.fillMaxWidth().weight(1f).background(Color.Black)) {
                    if (granted) {
                        CameraPreview { raw -> if (raw.isNotBlank()) onCode(raw) }
                    } else {
                        Text(
                            "需要相机权限才能扫码",
                            color = Color.White,
                            modifier = Modifier.align(Alignment.Center),
                        )
                    }
                }
                Row(Modifier.fillMaxWidth().padding(horizontal = Gap.md, vertical = Gap.sm)) {
                    Spacer(Modifier.weight(1f))
                    TextButton(onClick = onDismiss) { Text("取消") }
                }
            }
        }
    }
}

@Composable
private fun AudioRecordDialog(
    upload: suspend (File) -> Result<com.andaxin.data.capture.ExtraServices.ScpsUpload>,
    onDismiss: () -> Unit,
    onDone: (com.andaxin.data.capture.ExtraServices.ScpsUpload, Int) -> Unit,
) {
    val context = androidx.compose.ui.platform.LocalContext.current
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    var granted by remember {
        mutableStateOf(ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED)
    }
    val request = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted = it }
    LaunchedEffect(Unit) { if (!granted) request.launch(Manifest.permission.RECORD_AUDIO) }
    var recorder by remember { mutableStateOf<MediaRecorder?>(null) }
    var file by remember { mutableStateOf<File?>(null) }
    var recording by remember { mutableStateOf(false) }
    var seconds by remember { mutableIntStateOf(0) }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }

    fun releaseRecorder() {
        recording = false
        recorder?.let { runCatching { it.stop() }; runCatching { it.release() } }
        recorder = null
    }

    fun stopRecording() {
        val current = recorder ?: return
        recording = false
        recorder = null
        runCatching { current.stop() }
        runCatching { current.release() }
        val target = file ?: return
        if (!target.exists() || target.length() < 1024L) {
            error = "没录到声音，再试一次"
            return
        }
        busy = true
        scope.launch {
            upload(target)
                .onSuccess { onDone(it, seconds.coerceAtLeast(1)) }
                .onFailure { error = it.message ?: "上传失败" }
            busy = false
        }
    }

    fun startRecording() {
        if (!granted) {
            error = "需要麦克风权限才能录音"
            return
        }
        val target = File(context.cacheDir, "h5-record-" + System.currentTimeMillis() + ".m4a")
        val current = MediaRecorder(context)
        try {
            current.setAudioSource(MediaRecorder.AudioSource.MIC)
            current.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            current.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            current.setAudioSamplingRate(16000)
            current.setAudioEncodingBitRate(32000)
            current.setOutputFile(target.absolutePath)
            current.prepare()
            current.start()
            recorder = current
            file = target
            seconds = 0
            error = null
            recording = true
        } catch (t: Throwable) {
            runCatching { current.release() }
            error = "录音没起来：" + (t.message ?: t.javaClass.simpleName)
        }
    }

    LaunchedEffect(recording) {
        if (recording) {
            while (recording && seconds < 120) {
                delay(1000)
                seconds += 1
            }
            if (recording) stopRecording()
        }
    }
    DisposableEffect(Unit) { onDispose { runCatching { recorder?.release() } } }

    Dialog(onDismissRequest = { if (!busy) { releaseRecorder(); onDismiss() } }) {
        Surface(shape = Radius.field, color = MaterialTheme.colorScheme.surface) {
            Column(Modifier.fillMaxWidth().padding(Gap.lg)) {
                Text("录语音", fontSize = Type.title, fontWeight = FontWeight.SemiBold)
                Spacer(Modifier.height(Gap.sm))
                Text(
                    if (recording) "录音中 " + seconds + " 秒" else "最长 120 秒，录完自动上传",
                    fontSize = Type.body,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (busy) {
                    Spacer(Modifier.height(Gap.md))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(Modifier.width(20.dp).height(20.dp))
                        Spacer(Modifier.width(Gap.sm))
                        Text("正在上传…", fontSize = Type.body)
                    }
                }
                error?.let {
                    Spacer(Modifier.height(Gap.sm))
                    Text(it, fontSize = Type.micro, color = MaterialTheme.colorScheme.error)
                }
                Spacer(Modifier.height(Gap.lg))
                Row(Modifier.fillMaxWidth()) {
                    TextButton(
                        onClick = { if (recording) stopRecording() else startRecording() },
                        enabled = !busy,
                    ) { Text(if (recording) "停止并上传" else "开始录音") }
                    Spacer(Modifier.weight(1f))
                    TextButton(
                        onClick = { releaseRecorder(); onDismiss() },
                        enabled = !busy,
                    ) { Text("取消") }
                }
            }
        }
    }
}

private fun appendQuery(url: String, key: String, value: String): String {
    if (url.isBlank()) return url
    val separator = if (url.contains('?')) "&" else "?"
    return url + separator + key + "=" + java.net.URLEncoder.encode(value, "UTF-8")
}

private fun locationJson(point: LatLng?): String {
    if (point == null) {
        return JSONObject().put("flag", "false").put("msg", "定位失败").toString()
    }
    return JSONObject()
        .put("flag", "ture")
        .put("msg", "成功")
        .put("point", JSONObject().put("lng", point.longitude).put("lat", point.latitude))
        .toString()
}

private fun directorySize(file: File): Long =
    if (file.isDirectory) file.listFiles()?.sumOf { directorySize(it) } ?: 0L else file.length()

private fun cacheSizeText(context: Context): String {
    val bytes = runCatching { directorySize(context.cacheDir) }.getOrDefault(0L)
    return when {
        bytes >= 1073741824L -> String.format(Locale.US, "%.1fGB", bytes / 1073741824.0)
        bytes >= 1048576L -> String.format(Locale.US, "%.1fMB", bytes / 1048576.0)
        bytes >= 1024L -> String.format(Locale.US, "%.1fKB", bytes / 1024.0)
        else -> bytes.toString() + "B"
    }
}

private fun shareText(context: Context, payload: String) {
    try {
        val send = Intent(Intent.ACTION_SEND)
        send.type = "text/plain"
        send.putExtra(Intent.EXTRA_TEXT, payload)
        val chooser = Intent.createChooser(send, "分享")
        chooser.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(chooser)
    } catch (_: Throwable) {
    }
}

/** 只放行校内与校方那几个域；其余一律不给离开这个容器。 */
private fun isSchoolHost(host: String): Boolean =
    host.endsWith("aiit.edu.cn") || host.endsWith("fifedu.com") ||
        host.endsWith("17wanxiao.com") || host.endsWith("weixin.qq.com")

/** 我们自己发版那两处：release 页在 github.com，附件真身重定向到 githubusercontent.com。 */
private fun isOurReleaseHost(host: String): Boolean =
    host.endsWith("github.com") || host.endsWith("githubusercontent.com")
