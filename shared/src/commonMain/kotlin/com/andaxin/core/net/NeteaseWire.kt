package com.andaxin.core.net

import korlibs.crypto.AES
import korlibs.crypto.Padding
import korlibs.crypto.md5
import korlibs.encoding.hex
import korlibs.encoding.toBase64

/**
 * weapi / eapi 报文编码。口径与安卓音乐模块一致：
 * music/src/main/java/com/ljyh/mei/utils/encrypt/Encryptor.kt、RSA.kt
 * 与 NeteaseWireCodec.kt 的表单形态（params=…[&encSecKey=…]）。
 */
object NeteaseWire {
    private const val PRESET_KEY = "0CoJUm6Qyw8W8jud"
    private const val IV = "0102030405060708"
    private const val EAPI_KEY = "e82ckenh8dichen8"
    private const val RSA_MOD =
        "00e0b509f6259df8642dbc35662901477df22677ec152b5ff68ace615bb7b725152b3ab17a876aea8a5aa76d2e417629ec4ee341f56135fccf695280104e0312ecbda92557c93870114af6c9d05c4f7f0c3685b7a46bee255932575cce10b424d813cfe4875d3e82047b97ddef52741d546b8e289dc6935b3ece0462db0a22b8e7"

    data class WeApi(val params: String, val encSecKey: String)
    data class EApi(val params: String)

    /** weapi：双层 AES-CBC + 网页 RSA 公钥。randomKey 可注入以便测试固定向量。 */
    fun weapi(data: String, randomKey: String = createRandomKey()): WeApi {
        val first = AES.encryptAesCbc(
            data = data.encodeToByteArray(),
            key = PRESET_KEY.encodeToByteArray(),
            iv = IV.encodeToByteArray(),
            padding = Padding.PKCS7Padding,
        ).toBase64().encodeToByteArray()
        val second = AES.encryptAesCbc(
            data = first,
            key = randomKey.encodeToByteArray(),
            iv = IV.encodeToByteArray(),
            padding = Padding.PKCS7Padding,
        ).toBase64()
        return WeApi(params = second, encSecKey = rsaEncrypt(randomKey))
    }

    /** eapi：拼 digest 后 AES-ECB，params 是密文的 hex。 */
    fun eapi(url: String, data: String): EApi {
        val digest = ("nobody" + url + "use" + data + "md5forencrypt").encodeToByteArray().md5().hex
        val payload = "$url-36cd479b6b5-$data-36cd479b6b5-$digest"
        return EApi(params = AES.encryptAesEcb(payload.encodeToByteArray(), EAPI_KEY.encodeToByteArray(), Padding.PKCS7Padding).hex)
    }

    /** eapi 响应解密（可能还是 gzip，gzip 层由调用方处理）。 */
    fun decryptEapi(data: ByteArray): ByteArray =
        AES.decryptAesEcb(data, EAPI_KEY.encodeToByteArray(), Padding.PKCS7Padding)

    fun createRandomKey(length: Int = 16): String = buildString {
        val pool = ('a'..'z') + ('A'..'Z') + ('0'..'9')
        repeat(length) { append(pool[kotlin.random.Random.nextInt(pool.size)]) }
    }

    /** 安卓 RSA.kt 同款：反转 → UTF-8 hex 当大整数 → modPow(0x10001, n) → hex 补 256 位。纯 Kotlin，无平台依赖。 */
    private fun rsaEncrypt(text: String): String {
        val base = text.reversed().encodeToByteArray()
        val mod = hexToBytes(RSA_MOD)
        var result = modOf(base, mod)
        repeat(16) { result = modOf(mul(result, result), mod) }
        result = modOf(mul(result, modOf(base, mod)), mod)
        return trimHex(result).padStart(256, '0')
    }

    private fun mul(a: ByteArray, b: ByteArray): ByteArray {
        // 大端：index 0 是最高位，乘积落在 out[i+j+1]，进位向 index 0 传播。
        val out = IntArray(a.size + b.size)
        for (ai in a.indices) {
            val i = a.size - 1 - ai
            var carry = 0
            for (bj in b.indices) {
                val j = b.size - 1 - bj
                val t = out[i + j + 1] + (a[i].toInt() and 0xff) * (b[j].toInt() and 0xff) + carry
                out[i + j + 1] = t and 0xff
                carry = t shr 8
            }
            var k = i
            while (carry != 0 && k >= 0) {
                val t = out[k] + carry
                out[k] = t and 0xff
                carry = t shr 8
                k--
            }
        }
        return ByteArray(out.size) { out[it].toByte() }
    }

    /** value mod m：逐位移入余数，余数恒 < m，每次最多减一次模。 */
    private fun modOf(value: ByteArray, m: ByteArray): ByteArray {
        val rem = ByteArray(m.size)
        for (byte in value) {
            for (bit in 7 downTo 0) {
                shl1(rem)
                rem[m.size - 1] = (rem[m.size - 1].toInt() or ((byte.toInt() shr bit) and 1)).toByte()
                if (compare(rem, m) >= 0) subtract(rem, m)
            }
        }
        return rem
    }

    private fun shl1(v: ByteArray) {
        var carry = 0
        for (i in v.indices.reversed()) {
            val t = (v[i].toInt() and 0xff) shl 1 or carry
            v[i] = (t and 0xff).toByte()
            carry = t shr 8
        }
    }

    private fun compare(a: ByteArray, b: ByteArray): Int {
        for (i in a.indices) {
            val x = a[i].toInt() and 0xff
            val y = b[i].toInt() and 0xff
            if (x != y) return x - y
        }
        return 0
    }

    private fun subtract(a: ByteArray, b: ByteArray) {
        var borrow = 0
        for (i in a.indices.reversed()) {
            val t = (a[i].toInt() and 0xff) - (b[i].toInt() and 0xff) - borrow
            a[i] = (t and 0xff).toByte()
            borrow = if (t < 0) 1 else 0
        }
    }

    private fun hexToBytes(hex: String): ByteArray {
        val clean = hex.trim()
        val out = ByteArray(clean.length / 2)
        for (i in out.indices) out[i] = clean.substring(i * 2, i * 2 + 2).toInt(16).toByte()
        return out
    }

    private fun trimHex(v: ByteArray): String {
        var i = 0
        while (i < v.size - 1 && v[i].toInt() == 0) i++
        return v.copyOfRange(i, v.size).hex
    }
}

