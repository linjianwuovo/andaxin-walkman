package com.andaxin.feature.web

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.uikit.LocalUIViewController
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.UIKitView
import com.andaxin.core.design.Gap
import com.andaxin.core.design.Type
import com.andaxin.feature.aiclass.ScanScreen
import com.andaxin.feature.brief.BriefEnv
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.cValue
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import platform.CoreGraphics.CGRect
import platform.Foundation.NSDate
import platform.Foundation.NSError
import platform.Foundation.NSURL
import platform.Foundation.NSURLRequest
import platform.Foundation.dateWithTimeIntervalSince1970
import platform.UIKit.UIActivityViewController
import platform.UIKit.UIApplication
import platform.UIKit.navigationItem
import platform.WebKit.WKNavigation
import platform.WebKit.WKNavigationAction
import platform.WebKit.WKNavigationActionPolicy
import platform.WebKit.WKNavigationDelegateProtocol
import platform.WebKit.WKScriptMessage
import platform.WebKit.WKScriptMessageHandlerProtocol
import platform.WebKit.WKUserContentController
import platform.WebKit.WKUserScript
import platform.WebKit.WKUserScriptInjectionTime
import platform.WebKit.WKWebView
import platform.WebKit.WKWebViewConfiguration
import platform.WebKit.WKWebsiteDataStore
import platform.darwin.NSObject

/*
 * iOS 这一端的应用内网页，跟 app 那份 WebScreen.kt（android.webkit.WebView）同名同签名。
 * WKWebView 没有 addJavascriptInterface，等价物是 WKUserScript 注入 window.android +
 * webkit.messageHandlers.<name> 回传。原版 WebActivity 的整张 JS 接口面都挂在
 * WebBridgeSupport.ios.kt 的 WEB_BRIDGE_JS 里，这里只负责按名字派发。
 */

@OptIn(ExperimentalForeignApi::class)
private class SchoolJsBridge(
    private val onCommand: (name: String, payload: String) -> Unit,
) : NSObject(), WKScriptMessageHandlerProtocol {
    override fun userContentController(
        userContentController: WKUserContentController,
        didReceiveScriptMessage: WKScriptMessage,
    ) {
        val body = didReceiveScriptMessage.body as? String ?: didReceiveScriptMessage.body.toString()
        onCommand(didReceiveScriptMessage.name, body)
    }
}

@OptIn(ExperimentalForeignApi::class, ExperimentalMaterial3Api::class)
@Composable
fun WebScreen(
    encoded: String,
    title: String,
    onBack: () -> Unit,
    onSportPayload: (String) -> Unit = {},
    onRoute: (String) -> Unit = {},
) {
    val url = decodeUrl(encoded)
    val host = LocalUIViewController.current
    val scope = rememberCoroutineScope()
    var failed by remember { mutableStateOf<String?>(null) }
    var notice by remember { mutableStateOf<String?>(null) }
    var scanOpen by remember { mutableStateOf(false) }
    var recordOpen by remember { mutableStateOf(false) }
    var webViewRef by remember { mutableStateOf<WKWebView?>(null) }

    val latestSport by rememberUpdatedState(onSportPayload)
    val latestRoute by rememberUpdatedState(onRoute)
    val latestBack by rememberUpdatedState(onBack)

    fun evalJs(script: String) {
        webViewRef?.evaluateJavaScript(script, null)
    }

    fun openExternal(raw: String) {
        val target = NSURL.URLWithString(raw)
        if (target == null) {
            notice = "这条链接打不开：" + raw
            return
        }
        UIApplication.sharedApplication.openURL(target, options = emptyMap<Any?, Any>(), completionHandler = null)
    }

    fun loadInWeb(raw: String) {
        val target = NSURL.URLWithString(raw)
        if (target == null) {
            notice = "这条链接打不开：" + raw
            return
        }
        webViewRef?.loadRequest(NSURLRequest(uRL = target))
    }

    suspend fun jumpService(type: Int, target: String) {
        val identity = BriefEnv.session.identity()
        if (identity == null) {
            notice = "先登录再打开这项服务"
            return
        }
        when (type) {
            0 -> loadInWeb(target + identity.userCode + "/1")
            5 -> loadInWeb(
                "http://sports.aiit.edu.cn:8082/dist/#/home?studentCode=" +
                    identity.userCode + "&_userType=" + identity.userType,
            )
            6 -> loadInWeb(
                appendBridgeQuery(
                    appendBridgeQuery(target, "studentCode", identity.userCode),
                    "_userType",
                    identity.userType,
                ),
            )
            7 -> {
                val status = BriefEnv.graph.auth.getLoginStatus(identity).getOrNull()
                if (status?.active == true) loadInWeb(target) else notice = status?.message?.ifBlank { null } ?: "校方登录已失效，请重新登录"
            }
            8 -> {
                val blob = BriefEnv.session.passwordBlob()
                val password = blob?.let { BriefEnv.graph.vault.open(it) }
                if (password.isNullOrBlank()) {
                    notice = "没记住密码，换票前请重新登录一次"
                } else {
                    val ticket = BriefEnv.graph.auth.getWelcomeUaacTicket(identity, password).getOrNull()
                    if (ticket.isNullOrBlank()) notice = "换票失败，请稍后再试"
                    else loadInWeb(appendBridgeQuery(target, "ticket", ticket))
                }
            }
            else -> loadInWeb(target)
        }
    }

    fun serviceUrlJumpNew(payload: String) {
        val obj = runCatching { Json.parseToJsonElement(payload).jsonObject }.getOrNull()
        if (obj == null) {
            notice = "服务参数解不开"
            return
        }
        val id = obj["id"]?.jsonPrimitive?.content.orEmpty()
        val name = obj["mc"]?.jsonPrimitive?.content.orEmpty()
        val parentFlag = obj["parentFlag"]?.jsonPrimitive?.content.orEmpty()
        val onlineFlag = obj["onlineFlag"]?.jsonPrimitive?.content.orEmpty()
        val jumpType = obj["sfysfw"]?.jsonPrimitive?.content?.toIntOrNull() ?: 0
        val jumpUrl = obj["sjdfwdz"]?.jsonPrimitive?.content.orEmpty()
        when {
            parentFlag == "1" -> loadInWeb("https://in.aiit.edu.cn/app-portal/#/moreService?id=" + id + "&title=" + name)
            onlineFlag == "1" -> scope.launch {
                val version = BriefEnv.graph.official.checkServiceVersion(id).getOrNull()
                if (version == "0") loadInWeb("https://in.aiit.edu.cn/app-portal/#/serviceGuide?id=" + id)
                else jumpService(jumpType, jumpUrl)
            }
            else -> scope.launch { jumpService(jumpType, jumpUrl) }
        }
    }

    suspend fun h5Params(): String {
        val identity = BriefEnv.session.identity()
        return "studentCode=" + (identity?.userCode ?: "") + "&_userType=" + (identity?.userType ?: "1")
    }

    fun clearWebCache() {
        val store = WKWebsiteDataStore.defaultDataStore()
        store.removeDataOfTypes(
            WKWebsiteDataStore.allWebsiteDataTypes(),
            NSDate.dateWithTimeIntervalSince1970(0.0),
            completionHandler = {},
        )
    }

    fun handleCommand(name: String, payload: String) {
        val args = bridgeArguments(payload)
        val arg = args.getOrNull(0).orEmpty()
        when (name) {
            "goAttendance", "goRunning", "goSupplementRunning", "getHistoryRecord" -> latestSport(arg)
            "scanCode" -> scanOpen = true
            "callAppRecord" -> recordOpen = true
            "serviceUrlJump" -> {
                val type = args.getOrNull(0)?.toIntOrNull() ?: 0
                scope.launch { jumpService(type, args.getOrNull(1).orEmpty()) }
            }
            "serviceUrlJumpNew" -> serviceUrlJumpNew(arg)
            "pushView" -> loadInWeb("https://in.aiit.edu.cn/zhxy-new-scps/index.do#" + arg)
            "refreshService" -> webViewRef?.reload()
            "reEnter", "logout" -> scope.launch {
                BriefEnv.session.signOut()
                latestBack()
            }
            "toSearch" -> latestRoute("campus/search")
            "jumpAboutApp", "checkUpdate" -> latestRoute("about")
            "jumpBiologicalApp" -> notice = "这一版的 iOS 没有生物识别设置"
            "jumpRefaceAudio" -> {
                clearWebCache()
                notice = "网页缓存已清理"
            }
            "clearCache" -> {
                clearWebCache()
                notice = "网页缓存已清理"
            }
            "getCacheSize" -> evalJs("cacheSizeBack('')")
            "pushServiceView" -> {
                val obj = runCatching { Json.parseToJsonElement(arg).jsonObject }.getOrNull()
                val target = obj?.get("url")?.jsonPrimitive?.content.orEmpty()
                if (target.isNotBlank()) loadInWeb(target) else notice = "服务地址是空的"
            }
            "share2IMFriend" -> {
                val activity = UIActivityViewController(activityItems = listOf(arg), applicationActivities = null)
                host.presentViewController(activity, animated = true, completion = null)
            }
            "getBaiduMapLocation" -> {
                val point = BriefEnv.graph.gps.lastKnown()
                val json = if (point == null) {
                    buildJsonObject {
                        put("flag", "false")
                        put("msg", "定位失败")
                    }.toString()
                } else {
                    buildJsonObject {
                        put("flag", "ture")
                        put("msg", "成功")
                        put("point", buildJsonObject {
                            put("lng", point.longitude)
                            put("lat", point.latitude)
                        })
                    }.toString()
                }
                evalJs("getBaiduMapLocationBack(" + json + ")")
            }
            "callPhone" -> openExternal("tel:" + arg)
            "photoModify" -> notice = "这一版的 iOS 还没接拍照换头像"
            "uploadFile" -> notice = "文件上传交给系统文件选择器，当前页面没桥接"
            "docPreView" -> openExternal(arg)
            "resume", "postList" -> scope.launch { loadInWeb("http://ims.aiit.edu.cn/dist/index.html#" + arg + "?" + h5Params()) }
            "onPulldownLoading" -> webViewRef?.reload()
            "returnFromIscToAppFunc" -> when (arg) {
                "ReturnHome" -> latestBack()
                "ReturnLogin" -> scope.launch {
                    BriefEnv.session.signOut()
                    latestBack()
                }
                else -> if (webViewRef?.canGoBack == true) webViewRef?.goBack() else latestBack()
            }
            "onReceivedEvent" -> Unit
        }
    }

    val bridge = remember { SchoolJsBridge { name, payload -> handleCommand(name, payload) } }

    if (url.isBlank()) {
        Text("这条链接没解出来（传进来的参数不是合法的地址）", fontSize = Type.body, modifier = Modifier.fillMaxSize())
        return
    }

    val delegate = remember {
        object : NSObject(), WKNavigationDelegateProtocol {
            override fun webView(webView: WKWebView, didFinishNavigation: WKNavigation?) {
                failed = null
                val t = webView.title
                if (!t.isNullOrBlank()) host.navigationItem.title = t
            }

            override fun webView(
                webView: WKWebView,
                didFailProvisionalNavigation: WKNavigation?,
                withError: NSError,
            ) {
                failed = "这页没打开：" + (withError.localizedDescription ?: "地址连不上")
            }

            override fun webView(
                webView: WKWebView,
                decidePolicyForNavigationAction: WKNavigationAction,
                decisionHandler: (WKNavigationActionPolicy) -> Unit,
            ) {
                decisionHandler(WKNavigationActionPolicy.WKNavigationActionPolicyAllow)
            }
        }
    }

    fun makeWebView(): WKWebView {
        val config = WKWebViewConfiguration()
        config.userContentController.addUserScript(
            WKUserScript(
                WEB_BRIDGE_JS,
                WKUserScriptInjectionTime.WKUserScriptInjectionTimeAtDocumentStart,
                false,
            ),
        )
        config.userContentController.addScriptMessageHandler(bridge, WEB_BRIDGE_SLOT)
        val view = WKWebView(frame = cValue<CGRect>(), configuration = config)
        view.navigationDelegate = delegate
        view.allowsBackForwardNavigationGestures = true
        webViewRef = view
        NSURL.URLWithString(url)?.let { view.loadRequest(NSURLRequest(uRL = it)) }
        return view
    }

    Box(Modifier.fillMaxSize()) {
        UIKitView(
            factory = { makeWebView() },
            modifier = Modifier.fillMaxSize(),
        )
        failed?.let {
            Text(it, fontSize = Type.meta, modifier = Modifier.align(Alignment.TopCenter).padding(Gap.md))
        }
        notice?.let {
            Text(it, fontSize = Type.meta, modifier = Modifier.align(Alignment.BottomCenter).padding(Gap.lg))
        }
    }

    LaunchedEffect(notice) {
        if (notice != null) {
            delay(3000)
            notice = null
        }
    }

    if (scanOpen) {
        ModalBottomSheet(
            onDismissRequest = { scanOpen = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        ) {
            ScanScreen(
                onBack = { scanOpen = false },
                onSignUrl = { value ->
                    scanOpen = false
                    evalJs("scanCodeReturn(" + JsonPrimitive(value) + ")")
                },
            )
        }
    }

    if (recordOpen) {
        AudioRecordSheet(
            onClose = { recordOpen = false },
            onUploaded = { upload ->
                recordOpen = false
                evalJs(
                    "toAndroidH5RecordFile(" + JsonPrimitive(upload.id) + "," + JsonPrimitive(upload.imgUrl) + "," +
                        JsonPrimitive(upload.fileUrl) + ",0)",
                )
            },
        )
    }
}
