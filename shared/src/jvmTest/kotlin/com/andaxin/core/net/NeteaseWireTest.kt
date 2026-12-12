package com.andaxin.core.net

import java.math.BigInteger
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import korlibs.crypto.AES
import korlibs.crypto.md5
import korlibs.crypto.Padding

class NeteaseWireTest {
    @Test fun md5Vector() {
        val digest = "abc".encodeToByteArray().md5().hex
        assertEquals("900150983cd24fb0d6963f7d28e17f72", digest)
    }

    @Test fun weapiRoundTripsThroughKnownKeys() {
        val payload = "{\"username\":\"u\",\"password\":\"p\"}"
        val encoded = NeteaseWire.weapi(payload, randomKey = "0123456789abcdef")
        assertTrue(encoded.params.isNotEmpty())
        assertEquals(256, encoded.encSecKey.length)
        val second = AES.decryptAesCbc(
            kotlin.io.encoding.Base64.Default.decode(encoded.params),
            "0123456789abcdef".toByteArray(),
            "0102030405060708".toByteArray(),
            Padding.PKCS7Padding,
        )
        val first = AES.decryptAesCbc(
            kotlin.io.encoding.Base64.Default.decode(second.decodeToString()),
            "0CoJUm6Qyw8W8jud".toByteArray(),
            "0102030405060708".toByteArray(),
            Padding.PKCS7Padding,
        )
        assertEquals(payload, first.decodeToString())
    }

    @Test fun encSecKeyMatchesBigIntegerReference() {
        for (key in listOf("0123456789abcdef", "abcdefghijklmnop", "zz99ZZaa00bb11cc")) {
            val reversed = key.reversed()
            val bi = BigInteger(reversed.toByteArray().joinToString("") { (it.toInt() and 0xff).toString(16).padStart(2, '0') }, 16)
            val expected = bi.modPow(BigInteger("10001", 16), BigInteger(NeteaseWireTestModulus, 16)).toString(16).padStart(256, '0')
            val actual = NeteaseWire.weapi("{}", randomKey = key).encSecKey
            assertEquals(expected, actual, "key=" + key)
        }
    }

    @Test fun eapiRoundTrips() {
        val encoded = NeteaseWire.eapi("/api/song/play/about/block/page", "{\"songId\":123}")
        val hex = encoded.params
        assertTrue(hex.length % 2 == 0)
        val cipher = ByteArray(hex.length / 2) { hex.substring(it * 2, it * 2 + 2).toInt(16).toByte() }
        val plain = NeteaseWire.decryptEapi(cipher).decodeToString()
        assertTrue(plain.startsWith("/api/song/play/about/block/page-36cd479b6b5-"))
        assertTrue(plain.contains("-36cd479b6b5-"))
    }
}

private const val NeteaseWireTestModulus =
    "00e0b509f6259df8642dbc35662901477df22677ec152b5ff68ace615bb7b725152b3ab17a876aea8a5aa76d2e417629ec4ee341f56135fccf695280104e0312ecbda92557c93870114af6c9d05c4f7f0c3685b7a46bee255932575cce10b424d813cfe4875d3e82047b97ddef52741d546b8e289dc6935b3ece0462db0a22b8e7"
