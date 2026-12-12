package com.andaxin.core.net

/**
 * weapi / eapi 的请求表单编码 + eapi 响应解码。
 * 口径对齐安卓 music/src/main/java/com/ljyh/mei/data/network/NeteaseWireCodec.kt：
 * weapi → form(params, encSecKey)；eapi → form(params)；api → 字段平铺（调用方自拼）。
 */
object NeteaseWireCodec {
    const val MODE_API = "api"
    const val MODE_WEAPI = "weapi"
    const val MODE_EAPI = "eapi"

    /** 表单字段。signingPath 是去 query 的 /api/... 形态（eapi digest 用它）。 */
    fun encodeForm(mode: String, signingPath: String, data: String): List<Pair<String, String>> = when (mode) {
        MODE_EAPI -> listOf("params" to NeteaseWire.eapi(signingPath, data).params)
        MODE_WEAPI -> {
            val w = NeteaseWire.weapi(data)
            listOf("params" to w.params, "encSecKey" to w.encSecKey)
        }
        else -> emptyList()
    }

    /**
     * 响应解码：非 eapi 原文返回；eapi 先看是不是明文 JSON（首个非空白字节是 { 或 [），
     * 否则 AES-ECB 解密，解密结果再看是不是 gzip（1f 8b），是就解压。
     * gzip 解压失败或超限回原始密文——与安卓 decodeResponseBytes 的 catch 分支一致。
     */
    fun decodeResponse(bytes: ByteArray, mode: String, limit: Int = 4 * 1024 * 1024): ByteArray {
        if (mode != MODE_EAPI || bytes.isEmpty()) return bytes
        val first = bytes.firstOrNull { (it.toInt() and 0xff) > 32 } ?: return bytes
        val ch = first.toInt().toChar()
        if (ch == '{' || ch == '[') return bytes
        val plain = runCatching { NeteaseWire.decryptEapi(bytes) }.getOrNull() ?: return bytes
        if (plain.size >= 2 && plain[0] == 0x1f.toByte() && plain[1] == 0x8b.toByte()) {
            val out = runCatching { Gzip.decompress(plain) }.getOrNull() ?: return bytes
            return if (out.size <= limit) out else bytes
        }
        return plain
    }

    fun decodeText(bytes: ByteArray, mode: String): String =
        decodeResponse(bytes, mode).decodeToString()
}
