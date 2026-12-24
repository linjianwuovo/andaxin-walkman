package com.andaxin.data.capture

import com.andaxin.core.net.Http
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject

/*
 * 安大信自己的检测更新。
 *
 * 【为什么换掉原来那一格】关于页以前那颗是 `appInfo/checkVersion.do` —— 校方给**安小信**用的通道，
 * 回的是它的 apk，对我们只剩"官方升到哪儿了、协议可能变了"那一点用处，不是给我们自己检查更新。
 *
 * 【渠道 · 10-23 深夜现打定死】读的是 GitHub 的 release 订阅 `releases.atom`，不是 API：
 * `GET https://github.com/linjianwuovo/andaxin-walkman/releases.atom` 回 10 条 `<entry>`，
 * `title` **是 release 的名字、不是 tag** —— tag 只能从 `<link rel="alternate">` 那条页面
 * 地址末尾取（10-25 凌晨踩过这个雷：拿 title 当 tag 拼出来的下载链和页面链都指向不存在的
 * 路径，一个下不动、一个 GitHub 回 404）。`updated` 是发布时间。
 * 为什么不用 `api.github.com`：**未认证限流一小时 60 次、按出口 IP 算** ——
 * 我拿代理那条线（公共出口 203.10.99.51）试，直接回 `API rate limit exceeded`；
 * 手机走共享出口或 VPN 节点时会经常撞这个 403。atom 那条没这个限，所以只用它。
 *
 * 代价说清楚：atom 里没有附件大小、没有 md5、没有正文 —— 这三样界面上就不显示，
 * 不拿"估计 24 MB"这种话糊人。附件直链按我们自己的命名规则拼
 * （`app-stable-release.apk` / `app-beta-release.apk`，AGP 按 flavor 与 buildType 拼出来的默认名），
 * 同时把 release 页那条链接也给出去，不赌一条。
 */

/** 一条 release 里 atom 能给我们的那几样。 */
data class Release(
    val version: String,
    val tag: String,
    val date: String,
    /** 按命名规则拼出来的 apk 直链（这台机到得了 github.com 时才下得动）。 */
    val apkUrl: String,
    /** release 页，页里有真附件列表。 */
    val pageUrl: String,
)

/** 查的结果：这条线最新那版 + 它比手上这版新不新 + 什么时候查的。 */
data class UpdateCheck(
    val latest: Release,
    val newer: Boolean,
    val checkedAt: String,
)

class UpdateFeed {

    /**
     * @param current 本机版本名，形如 `0.8.27` 或 `0.8.27-beta`
     * @param beta 这台机器装的是不是 beta 那条线 —— 是就只看带 `-beta` 的 tag，
     *             不然正式版会一直提示"有新版"，而那个新版其实是调试线。
     */
    suspend fun check(current: String, beta: Boolean): Result<UpdateCheck> = withContext(Dispatchers.IO) {
        val client = updateClient()
        // 国内网络直连 GitHub 可能超时：先走直连，失败再依次尝试公共镜像（只代理公开 release）。
        var text: String? = null
        var why: String? = null
        for (url in updateAtomUrls()) {
            try {
                val req = Request.Builder().url(url).header("User-Agent", UA).get().build()
                client.newCall(req).execute().use { resp ->
                    if (resp.isSuccessful) {
                        val body = resp.body?.string().orEmpty()
                        if (body.isNotBlank()) text = body else why = "更新源回了空内容"
                    } else {
                        why = if (resp.code == 404) "GitHub 上读不到这个仓的 release（仓刚转公开？）"
                            else "更新源回了 ${resp.code}"
                    }
                }
            } catch (e: Exception) {
                why = "连不上更新源：${e.message ?: e.javaClass.simpleName}（请检查网络后重试）"
            }
            if (text != null) break
        }
        val atom = text ?: return@withContext Result.failure(Exception(why ?: "未能连接更新源"))
        var best: Release? = null
        for (entry in ENTRIES.findAll(atom)) {
            /*
             * atom 里 `<title>` 是 **release 的名字**（我发版时填的是 `0.8.30`），不是 tag。
             * tag 得从那条 `<link rel="alternate">` 的页面地址末尾取。
             * 以前这里拿 title 当 tag，于是两条链接都拼成 `/releases/tag/0.8.30-beta` ——
             * 真 tag 是 `v0.8.30-beta`，那一页根本不存在：所以「下载」每次都失败、
             * 「release 页」点进去是 GitHub 的 404（他 10-25 凌晨那两张截图）。
             */
            val page = ENTRY_LINK.find(entry.value)?.groupValues?.get(1)?.unescape().orEmpty()
            val tag = page.substringAfterLast('/').trim()
            if (tag.isBlank()) continue
            val isBeta = isBetaTag(tag)
            if (isBeta != beta) continue
            // tag 可能带发布日期/渠道后缀（v0.9.79-20261224-stable），版本号只取最前面的数字段。
            val version = versionFromTag(tag)
            if (version.isBlank()) continue
            val r = Release(
                version = version,
                tag = tag,
                date = ENTRY_DATE.find(entry.value)?.groupValues?.get(1)?.substringBefore('T').orEmpty(),
                apkUrl = "$BASE/releases/download/$tag/" + apkName(isBeta),
                pageUrl = page,
            )
            if (best == null || compareVersion(r.version, best!!.version) > 0) best = r
        }
        val found = best
            ?: return@withContext Result.failure(Exception("订阅里没找到这条线的 release（beta 线还没发过版？）"))
        // atom 不提供附件名；读 release 的附件列表，拿到真正的 APK 直链（老版本命名规则会变）。
        val release = resolveApk(found)
        Result.success(UpdateCheck(release, versionNewer(release.version, current), now()))
    }

    private fun resolveApk(release: Release): Release {
        val client = updateClient()
        for (assetUrl in releaseAssetUrls(release.tag)) {
            val html = try {
                val req = Request.Builder().url(assetUrl).header("User-Agent", UA).get().build()
                client.newCall(req).execute().use { resp ->
                    if (resp.isSuccessful) resp.body?.string().orEmpty() else ""
                }
            } catch (_: Exception) {
                ""
            }
            val url = apkUrlFromExpandedAssets(html) ?: continue
            return release.copy(apkUrl = url)
        }
        return release
    }

    private fun updateClient(): OkHttpClient = Http.client.newBuilder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .callTimeout(12, TimeUnit.SECONDS)
        .build()

    /** `0.8.9` 要比 `0.8.27` 小 —— 按段比数字，不是比字符串。 */
    private fun compareVersion(a: String, b: String): Int {
        val x = a.split('.').map { it.toIntOrNull() ?: 0 }
        val y = b.split('.').map { it.toIntOrNull() ?: 0 }
        for (i in 0 until maxOf(x.size, y.size)) {
            val d = (x.getOrElse(i) { 0 }) - (y.getOrElse(i) { 0 })
            if (d != 0) return d
        }
        return 0
    }

    private fun now(): String = SimpleDateFormat("MM-dd HH:mm", Locale.US).format(Date())

    companion object {
        /**
         * 仓的首页。检测更新拼直链用它，关于页那一行「GitHub 仓库」点的也是它。
         * 是随身听这个仓（andaxin-walkman），不是早先那个校方壳 `andaxin` ——
         * 那个仓 0.9.1-0.9.20 的 release 已经删了，但 releases.atom 头条还挂着 v0.9.20，
         * 指过去只会让「检测更新」报一个下不动的版本。
         */
        const val BASE = "https://github.com/linjianwuovo/andaxin-walkman"
        const val ATOM = "$BASE/releases.atom"

        /** GitHub 不看 UA，但我们也不冒充学校的壳（那条 `okhttp/4.9.3` 是给校方那几发用的）。 */
        const val UA = "andaxin-update-check"
        val ENTRIES = Regex("<entry>(.*?)</entry>", RegexOption.DOT_MATCHES_ALL)
        val ENTRY_LINK = Regex("<link[^>]*rel=\"alternate\"[^>]*href=\"([^\"]+)\"")
        val ENTRY_DATE = Regex("<updated>(.*?)</updated>")

        /**
         * 附件名就是 AGP 给 flavor 打出来的默认名：`app-<flavor>-<buildType>.apk`。
         * 本仓只有 stable 这一条包（app/src/beta 不存在时 beta flavor 根本不建），
         * 所以正式版固定 `app-stable-release.apk`。别再照老仓那套
         * `andaxin-<版本>-release.apk` 拼，那个路径在随身听仓里是 404。
         */
        fun apkName(beta: Boolean): String = if (beta) "app-beta-release.apk" else "app-stable-release.apk"

        /** tag 是不是 beta 线：`-beta` 可能带后缀（`v0.9.73-beta-chat`），不能只认结尾。 */
        fun isBetaTag(tag: String): Boolean = tag.contains("-beta")
    }
}

/**
 * 订阅里那版比本机这版新吗。两边的 `-beta` 尾巴先抹掉 ——
 * 手上是 `0.8.29-beta` 而 beta 线最新也是 `0.8.29-beta` 时，那是"已是最新"，不是有新版。
 */
fun versionNewer(latest: String, current: String): Boolean {
    fun parts(v: String) = plainOf(v).split('.').map { it.toIntOrNull() ?: 0 }
    val x = parts(latest)
    val y = parts(current)
    for (i in 0 until maxOf(x.size, y.size)) {
        val d = (x.getOrElse(i) { 0 }) - (y.getOrElse(i) { 0 })
        if (d != 0) return d > 0
    }
    return false
}

private val LEADING_VERSION = Regex("""^\d+(?:\.\d+)*""")
private val TAG_VERSION = Regex("""\d+(?:\.\d+)+""")
private val APK_HREF = Regex("""href="([^"]+\.apk)""", RegexOption.IGNORE_CASE)

/** 版本名去掉渠道/构建尾巴（`0.9.73-beta-chat`、`0.9.79-t1-ui-probe` → `0.9.73` / `0.9.79`）。 */
fun plainOf(v: String): String =
    LEADING_VERSION.find(v.trim().removePrefix("v"))?.value ?: v.substringBefore("-beta").trim()

/** 从 release tag 取版本：`v0.9.79-20261224-stable` → `0.9.79`，`v0.9.78-beta-chat-20261224-r1` → `0.9.78`。 */
fun versionFromTag(tag: String): String = TAG_VERSION.find(tag)?.value.orEmpty()

/** 从 release 附件列表 HTML 里取第一个 APK 链接，并补成绝对地址。 */
fun apkUrlFromExpandedAssets(html: String): String? {
    val href = APK_HREF.find(html)?.groupValues?.get(1)?.replace("&amp;", "&")?.trim().orEmpty()
    if (href.isBlank()) return null
    return when {
        href.startsWith("https://") || href.startsWith("http://") -> href
        href.startsWith("/") -> "https://github.com$href"
        else -> "https://github.com/$href"
    }
}

/** 公共 GitHub 加速镜像：只用于公开 Release 的元数据和安装包，不携带任何凭据。 */
const val MIRROR_GH_PROXY = "https://gh-proxy.com/"
const val MIRROR_GHPROXY_NET = "https://ghproxy.net/"

/** 更新检测的 atom 地址：GitHub 直连优先，失败后走能代理 atom 的 gh-proxy.com。 */
fun updateAtomUrls(): List<String> = listOf(UpdateFeed.ATOM, MIRROR_GH_PROXY + UpdateFeed.ATOM)

/** Release 附件列表地址：直连失败后走 ghproxy.net。 */
fun releaseAssetUrls(tag: String): List<String> =
    listOf("${UpdateFeed.BASE}/releases/expanded_assets/$tag", MIRROR_GHPROXY_NET + "${UpdateFeed.BASE}/releases/expanded_assets/$tag")

/** APK 下载候选：先镜像后直连；非本项目 Release 的链接不做镜像改写。 */
fun downloadCandidates(apkUrl: String): List<String> {
    if (!apkUrl.startsWith("${UpdateFeed.BASE}/releases/download/")) return listOf(apkUrl)
    return listOf(MIRROR_GHPROXY_NET + apkUrl, MIRROR_GH_PROXY + apkUrl, apkUrl).distinct()
}

/** 探测下载线路时只看前 4 个字节是不是 ZIP 魔数 PK\x03\x04。 */
fun looksLikeApkHead(head: ByteArray): Boolean =
    head.size >= 4 && head[0] == 0x50.toByte() && head[1] == 0x4B.toByte() &&
        head[2] == 0x03.toByte() && head[3] == 0x04.toByte()

/** 并发探测各下载线路，取首个字节校验通过且响应最快的线路；都不可用回 null。 */
suspend fun pickDownloadUrl(apkUrl: String): String? = withContext(Dispatchers.IO) {
    val candidates = downloadCandidates(apkUrl)
    val client = Http.client.newBuilder()
        .connectTimeout(4, TimeUnit.SECONDS)
        .readTimeout(5, TimeUnit.SECONDS)
        .callTimeout(6, TimeUnit.SECONDS)
        .build()
    coroutineScope {
        candidates.map { url ->
            async {
                val started = System.nanoTime()
                val ok = withTimeoutOrNull(6500) {
                    runCatching {
                        val req = Request.Builder().url(url)
                            .header("User-Agent", UpdateFeed.UA)
                            .header("Range", "bytes=0-3")
                            .get().build()
                        client.newCall(req).execute().use { resp ->
                            if (resp.code != 206 && resp.code != 200) return@use false
                            val input = resp.body?.byteStream() ?: return@use false
                            val head = ByteArray(4)
                            var got = 0
                            while (got < 4) {
                                val n = input.read(head, got, 4 - got)
                                if (n <= 0) break
                                got += n
                            }
                            got == 4 && looksLikeApkHead(head)
                        }
                    }.getOrDefault(false)
                } == true
                url to if (ok) System.nanoTime() - started else Long.MAX_VALUE
            }
        }.awaitAll().filter { it.second != Long.MAX_VALUE }.minByOrNull { it.second }?.first
    }
}

/** 上次查到的那条存本机（只存版本、tag、时间、两条链接 —— 不存任何凭据）。 */
data class CachedCheck(val release: Release, val newer: Boolean, val at: String, val channel: String)

object LastUpdate {
    const val KEY = "app.lastUpdate"

    /** 用户选的检测渠道（"beta" / "stable"），跟检测结果分开存。 */
    const val KEY_CHANNEL = "app.updateChannel"

    fun toJson(r: Release, newer: Boolean, at: String, channel: String): String = JSONObject()
        .put("version", r.version).put("tag", r.tag).put("date", r.date)
        .put("apkUrl", r.apkUrl).put("pageUrl", r.pageUrl)
        .put("newer", newer).put("at", at).put("channel", channel).toString()

    /** 回上次检测的那条；旧缓存没有 channel 字段时 channel 为空串。 */
    fun fromJson(raw: String): CachedCheck? {
        if (raw.isBlank()) return null
        val o = runCatching { JSONObject(raw) }.getOrNull() ?: return null
        return CachedCheck(
            release = Release(
                version = o.optString("version"),
                tag = o.optString("tag"),
                date = o.optString("date"),
                apkUrl = o.optString("apkUrl"),
                pageUrl = o.optString("pageUrl"),
            ),
            newer = o.optBoolean("newer"),
            at = o.optString("at"),
            channel = o.optString("channel"),
        )
    }
}

private fun String.unescape(): String =
    replace("&amp;", "&").replace("&lt;", "<").replace("&gt;", ">").replace("&quot;", "\"")
