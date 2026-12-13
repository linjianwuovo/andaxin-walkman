package com.andaxin.feature.web

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/** WKWebView 只有 message handler 这一条回传通道：所有 android.* 调用都从这一个槽进来。 */
internal const val WEB_BRIDGE_SLOT = "bridge"

/**
 * 原版 WebActivity 的 JS 接口面（android / IFLYAPP 两个名字都挂）。
 * 参数统一打成 {name, args:[...]} 的 JSON，Kotlin 侧按 name 派发；
 * 这样新增一个方法只改这张表，不用再加 message handler 槽位。
 */
internal val WEB_BRIDGE_JS = """
(function() {
  if (window.android) return;
  function send(name, args) {
    try { webkit.messageHandlers.$WEB_BRIDGE_SLOT.postMessage(JSON.stringify({name: name, args: args || []})); } catch (e) {}
  }
  function s(v) { return v == null ? "" : String(v); }
  var api = {
    goAttendance: function(p) { send('goAttendance', [s(p)]); },
    goRunning: function(p) { send('goRunning', [s(p)]); },
    goSupplementRunning: function(p) { send('goSupplementRunning', [s(p)]); },
    getHistoryRecord: function(p) { send('getHistoryRecord', [s(p)]); },
    scanCode: function(p) { send('scanCode', [s(p)]); },
    serviceUrlJump: function(t, u) { send('serviceUrlJump', [s(t), s(u)]); },
    serviceUrlJumpNew: function(p) { send('serviceUrlJumpNew', [s(p)]); },
    pushView: function(p) { send('pushView', [s(p)]); },
    refreshService: function() { send('refreshService', []); },
    uploadFile: function(p) { send('uploadFile', [s(p)]); },
    reEnter: function(p) { send('reEnter', [s(p)]); },
    toSearch: function(p) { send('toSearch', [s(p)]); },
    jumpBiologicalApp: function() { send('jumpBiologicalApp', []); },
    returnFromIscToAppFunc: function(p) { send('returnFromIscToAppFunc', [s(p)]); },
    resume: function(p) { send('resume', [s(p)]); },
    postList: function(p) { send('postList', [s(p)]); },
    onPulldownLoading: function() { send('onPulldownLoading', []); },
    logout: function() { send('logout', []); },
    getCacheSize: function() { send('getCacheSize', []); return ""; },
    clearCache: function() { send('clearCache', []); },
    jumpAboutApp: function() { send('jumpAboutApp', []); },
    jumpRefaceAudio: function() { send('jumpRefaceAudio', []); },
    pushServiceView: function(p) { send('pushServiceView', [s(p)]); },
    share2IMFriend: function(p) { send('share2IMFriend', [s(p)]); },
    getBaiduMapLocation: function(p) { send('getBaiduMapLocation', [s(p)]); },
    callPhone: function(p) { send('callPhone', [s(p)]); },
    photoModify: function(p) { send('photoModify', [s(p)]); },
    callAppRecord: function() { send('callAppRecord', []); },
    onReceivedEvent: function(a, b, c) { send('onReceivedEvent', [s(a), s(b), s(c)]); },
    checkUpdate: function() { send('checkUpdate', []); },
    docPreView: function(a, b, c, d) { send('docPreView', [s(a), s(b), s(c), s(d)]); }
  };
  window.android = api;
  window.IFLYAPP = api;
})();
"""

internal fun bridgeArguments(payload: String): List<String> = runCatching {
    val args = Json.parseToJsonElement(payload).jsonObject["args"] as? JsonArray ?: return@runCatching emptyList()
    args.map { it.jsonPrimitive.content }
}.getOrElse { listOf(payload) }

internal fun appendBridgeQuery(url: String, key: String, value: String): String {
    if (value.isBlank()) return url
    val hash = url.indexOf('#').let { if (it < 0) url.length else it }
    val base = url.substring(0, hash)
    val tail = url.substring(hash)
    val sep = if (base.contains('?')) "&" else "?"
    return base + sep + key + "=" + value + tail
}
