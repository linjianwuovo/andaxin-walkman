package com.andaxin.core.net

import com.andaxin.core.concurrency.nowMillis
import io.ktor.client.HttpClient
import io.ktor.client.engine.darwin.Darwin
import io.ktor.client.plugins.HttpTimeout
import io.ktor.client.plugins.timeout
import io.ktor.client.request.headers
import io.ktor.client.request.request
import io.ktor.client.request.setBody
import io.ktor.client.statement.HttpResponse
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.contentType
import io.ktor.http.HttpMethod
import io.ktor.http.Parameters
import io.ktor.http.content.OutgoingContent
import io.ktor.http.content.TextContent
import io.ktor.client.request.forms.FormDataContent
import io.ktor.client.call.body
import io.ktor.utils.io.ByteWriteChannel
import io.ktor.utils.io.writeFully
import io.ktor.utils.io.charsets.Charset
import io.ktor.utils.io.charsets.Charsets
import io.ktor.utils.io.charsets.decode
import kotlinx.io.Buffer
import kotlinx.io.write
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/*
 * iOS 的引擎：Ktor + Darwin（NSURLSession）。语义对齐 Android 那台 OkHttp：
 * 超时（连 15s / 读 20s、单发限时覆写）、是否跟重定向（FifSession 那台关）、
 * cookie 罐由调用方拿 CookieStore 自己管 —— 请求前问 load，响应后喂 save。
 * multipart 没用 Ktor 的表单构造器，按 RFC 手拼字节：一个字段一个文件就是全部需求，
 * 手拼的报文和 OkHttp 那侧逐字节同构，抓包对得上。
 */

actual fun createHttpEngine(config: HttpEngineConfig): HttpEngine = KtorEngine(config)

/** 裸字节体。multipart 那族手拼好后从这里走。 */
private class RawContent(
    private val bytes: ByteArray,
    override val contentType: ContentType?,
) : OutgoingContent.WriteChannelContent() {
    override suspend fun writeTo(channel: ByteWriteChannel) {
        channel.writeFully(bytes)
    }
}

private class KtorEngine(private val config: HttpEngineConfig) : HttpEngine {

    private val client = HttpClient(Darwin) {
        followRedirects = config.followRedirects
        install(HttpTimeout) {
            connectTimeoutMillis = config.connectTimeoutMs
            requestTimeoutMillis = config.readTimeoutMs
        }
    }

    override suspend fun execute(call: HttpCall, timeoutMs: Long?): HttpReply {
        val host = hostOf(call.url)
        val cookieLine = config.cookieStore
            ?.takeIf { host != null }
            ?.let { store -> store.load(host!!, pathOf(call.url)).takeIf { it.isNotEmpty() } }
            ?.joinToString("; ") { "${it.name}=${it.value}" }

        val startedAt = nowMillis()
        val response: HttpResponse = try {
            withContext(Dispatchers.Default) {
                client.request(call.url) {
                    method = HttpMethod(call.method)
                    headers {
                        call.headers.forEach { (k, v) -> append(k, v) }
                        cookieLine?.let { append(HttpHeaders.Cookie, it) }
                    }
                    when (val b = call.body) {
                        null -> {}
                        is HttpBody.Form -> setBody(
                            FormDataContent(
                                Parameters.build {
                                    b.fields.forEach { (k, v) -> append(k, v) }
                                },
                            ),
                        )
                        is HttpBody.Text -> setBody(TextContent(b.content, ContentType.parse(b.contentType)))
                        is HttpBody.Upload -> {
                            val boundary = "andaxin-${nowMillis()}"
                            val fieldsPart = buildString {
                                for ((k, v) in b.fields) {
                                    append("--").append(boundary).append("\r\n")
                                    append("Content-Disposition: form-data; name=\"").append(k).append("\"\r\n\r\n")
                                    append(v).append("\r\n")
                                }
                            }.encodeToByteArray()
                            val head = buildString {
                                append("--").append(boundary).append("\r\n")
                                append("Content-Disposition: form-data; name=\"").append(b.field)
                                append("\"; filename=\"").append(b.fileName).append("\"\r\n")
                                append("Content-Type: ").append(b.mime).append("\r\n\r\n")
                            }.encodeToByteArray()
                            val tail = "\r\n--$boundary--\r\n".encodeToByteArray()
                            setBody(
                                RawContent(
                                    fieldsPart + head + b.bytes + tail,
                                    ContentType.parse("multipart/form-data; boundary=$boundary"),
                                ),
                            )
                        }
                    }
                    if (timeoutMs != null) timeout { requestTimeoutMillis = timeoutMs }
                }
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (t: Throwable) {
            throw compactNetError(t, "request", nowMillis() - startedAt)
        }

        if (host != null) {
            config.cookieStore?.let { store ->
                val setCookies = response.headers.getAll(HttpHeaders.SetCookie).orEmpty()
                val parsed = setCookies.mapNotNull(::parseSetCookie)
                if (parsed.isNotEmpty()) store.save(host, parsed)
            }
        }

        // body 只能消费一次，所以先收字节，文本由字节派生
        val bytes = runCatching { response.body<ByteArray>() }.getOrDefault(ByteArray(0))
        return HttpReply(
            status = response.status.value,
            headers = buildList {
                for (name in response.headers.names()) {
                    response.headers.getAll(name)?.forEach { value -> add(name to value) }
                }
            },
            bodyText = decodeText(bytes, response.contentType()?.parameter("charset")),
            bodyBytes = bytes,
        )
    }


    /** 字节派生文本：按 Content-Type 的 charset 解，缺省/失败都落 UTF-8。 */
    private fun decodeText(bytes: ByteArray, charsetName: String?): String = runCatching {
        val cs = if (charsetName.isNullOrBlank()) Charsets.UTF_8 else Charset.forName(charsetName)
        val buffer = Buffer()
        buffer.write(bytes)
        cs.newDecoder().decode(buffer, Int.MAX_VALUE)
    }.getOrElse { bytes.decodeToString() }

    private fun hostOf(url: String): String? =
        url.substringAfter("//", "").substringBefore('/').takeIf { it.isNotEmpty() }

    private fun pathOf(url: String): String {
        val noQuery = url.substringBefore('?')
        val path = noQuery.substringAfter("//", "").substringAfter('/', "")
        return "/$path"
    }

    /** 手解 Set-Cookie：name=value; Domain=..; Path=..; Expires=<HTTP 日期>; Max-Age=秒。解析不动就当会话 cookie。 */
    private fun parseSetCookie(line: String): RawCookie? {
        val parts = line.split(';')
        val first = parts.firstOrNull()?.split('=', limit = 2) ?: return null
        if (first.size != 2 || first[0].isBlank()) return null
        var domain = ""
        var path = "/"
        var expiresAt = Long.MAX_VALUE
        for (i in 1 until parts.size) {
            val kv = parts[i].trim().split('=', limit = 2)
            when (kv[0].lowercase()) {
                "domain" -> if (kv.size == 2) domain = kv[1].trim()
                "path" -> if (kv.size == 2) path = kv[1].trim().ifEmpty { "/" }
                "max-age" -> kv.getOrNull(1)?.trim()?.toLongOrNull()?.let { expiresAt = nowMillis() + it * 1000 }
                "expires" -> kv.getOrNull(1)?.trim()?.let { text -> parseHttpDate(text)?.let { expiresAt = it } }
            }
        }
        return RawCookie(first[0].trim(), first[1].trim(), domain, path, expiresAt)
    }

    private val months = listOf(
        "jan", "feb", "mar", "apr", "may", "jun", "jul", "aug", "sep", "oct", "nov", "dec",
    )

    /** "Wed, 21 Oct 2026 07:28:00 GMT" → epoch 毫秒。只认这一种格式（RFC 1123），别的回 null。 */
    private fun parseHttpDate(s: String): Long? {
        val m = Regex("""(\d{1,2})\s+([A-Za-z]{3})\s+(\d{4})\s+(\d{2}):(\d{2}):(\d{2})""").find(s) ?: return null
        val (day, mon, year, hh, mm, ss) = m.destructured
        val month = months.indexOf(mon.lowercase().take(3))
        if (month < 0) return null
        val a = (14 - (month + 1)) / 12
        val y = year.toInt() + 4800 - a
        val mo = month + 1 + 12 * a - 3
        val jdn = day.toInt() + (153 * mo + 2) / 5 + 365L * y + y / 4 - y / 100 + y / 400 - 32045
        val epochSec = (jdn - 2440588) * 86400L + hh.toInt() * 3600 + mm.toInt() * 60 + ss.toInt()
        return epochSec * 1000
    }

    /** Public diagnostics contain only bounded metadata; the original failure stays in the cause. */
    private fun compactNetError(t: Throwable, phase: String, elapsedMs: Long): Exception {
        val seen = mutableListOf<Throwable>()
        val types = mutableListOf<String>()
        var current: Throwable? = t
        var outer: String? = null
        var inner: String? = null
        var streamDomain: String? = null
        var traversal = "end"
        // No typed NSError accessor is verified here; these numeric hints are message-derived only.
        fun code(text: String, key: String): String? =
            Regex("""(?:^|[\s,{;])_?$key=(-?[0-9]{1,10})(?=$|[^0-9A-Za-z_])""")
                .find(text)?.groupValues?.get(1)?.toIntOrNull()?.toString()

        while (current != null) {
            val node = current
            if (seen.any { it === node }) { traversal = "cycle"; break }
            if (seen.size == 8) { traversal = "limit"; break }
            seen.add(node)
            val type = runCatching { node::class.simpleName }.getOrNull()
                ?.takeIf { it.matches(Regex("[A-Za-z_][A-Za-z0-9_]{0,63}")) } ?: "Throwable"
            types.add(type)
            val text = runCatching { node.message }.getOrNull().orEmpty().take(2048)
            if (outer == null) outer = code(text, "Code")
            if (inner == null) inner = code(text, "kCFStreamErrorCodeKey")
            if (streamDomain == null) streamDomain = code(text, "kCFStreamErrorDomainKey")
            val cause = runCatching { node.cause }
            if (cause.isFailure) { traversal = "unavailable"; break }
            current = cause.getOrNull()
        }
        val why = when (inner ?: outer) {
            "-9816" -> "TLS 连接提前结束"
            "-9813", "-9814", "-9815" -> "TLS 证书校验失败"
            "-9824", "-9836" -> "TLS 协商失败"
            "-1009", "-1003" -> "设备或服务器暂不可达"
            "-1001" -> "请求超时"
            "-1200" -> "TLS 连接失败"
            else -> "网络请求失败"
        }
        val safePhase = if (phase == "request") "request" else "unknown"
        val parts = listOf(
            why,
            "phase=$safePhase",
            "elapsedMs=${elapsedMs.coerceIn(0L, 86_400_000L)}",
            "type=${types.first()}",
            "cause=${types.drop(1).joinToString(">").ifEmpty { "none" }}",
            "chain=$traversal",
            "native=message-regex",
            "code=${outer ?: "?"}/${inner ?: "-"}",
            "streamDomain=${streamDomain ?: "?"}",
        )
        return Exception(("这一发请求没成：" + parts.joinToString(" · ")).take(768), t)
    }
}
