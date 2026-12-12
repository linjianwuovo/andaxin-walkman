package com.andaxin.core.net

/**
 * RFC 1951 inflate + RFC 1952 gzip 头，纯 Kotlin。
 * eapi 回包解密后可能是 gzip 流；commonMain 没有平台解压可用，就地实现。
 * 口径对齐安卓 NeteaseWireCodec.decodeResponseBytes 的 GZIPInputStream 分支。
 */
internal object Gzip {
    private val LENGTH_BASE = intArrayOf(3,4,5,6,7,8,9,10,11,13,15,17,19,23,27,31,35,43,51,59,67,83,99,115,131,163,195,227,258)
    private val LENGTH_EXTRA = intArrayOf(0,0,0,0,0,0,0,0,1,1,1,1,2,2,2,2,3,3,3,3,4,4,4,4,5,5,5,5,0)
    private val DIST_BASE = intArrayOf(1,2,3,4,5,7,9,13,17,25,33,49,65,97,129,193,257,385,513,769,1025,1537,2049,3073,4097,6145,8193,12289,16385,24577)
    private val DIST_EXTRA = intArrayOf(0,0,0,0,1,1,2,2,3,3,4,4,5,5,6,6,7,7,8,8,9,9,10,10,11,11,12,12,13,13)
    private val CLEN_ORDER = intArrayOf(16,17,18,0,8,7,9,6,10,5,11,4,12,3,13,2,14,1,15)

    class FormatException(message: String) : Exception(message)

    fun decompress(input: ByteArray): ByteArray {
        if (input.size < 18 || input[0] != 0x1f.toByte() || input[1] != 0x8b.toByte()) throw FormatException("not gzip")
        if (input[2] != 8.toByte()) throw FormatException("bad method")
        val flg = input[3].toInt() and 0xff
        var pos = 10
        if (flg and 4 != 0) {
            if (pos + 2 > input.size) throw FormatException("bad extra")
            pos += 2 + ((input[pos].toInt() and 0xff) or ((input[pos + 1].toInt() and 0xff) shl 8))
        }
        if (flg and 8 != 0) pos = skipZero(input, pos)
        if (flg and 16 != 0) pos = skipZero(input, pos)
        if (flg and 2 != 0) pos += 2
        if (pos >= input.size) throw FormatException("truncated")
        return inflate(input, pos)
    }

    private fun skipZero(input: ByteArray, from: Int): Int {
        var i = from
        while (i < input.size && input[i] != 0.toByte()) i++
        return i + 1
    }

    private class Bits(val data: ByteArray, var pos: Int) {
        var bitBuf = 0
        var bitCnt = 0
        fun bit(): Int {
            if (bitCnt == 0) {
                if (pos >= data.size) throw FormatException("eof")
                bitBuf = data[pos++].toInt() and 0xff
                bitCnt = 8
            }
            val v = bitBuf and 1
            bitBuf = bitBuf shr 1
            bitCnt--
            return v
        }
        fun bits(n: Int): Int {
            var v = 0
            for (i in 0 until n) v = v or (bit() shl i)
            return v
        }
    }

    private class Huff(val counts: IntArray, val symbols: IntArray) {
        fun decode(b: Bits): Int {
            var code = 0
            var first = 0
            var index = 0
            for (len in 1..15) {
                code = code or b.bit()
                val count = counts[len]
                if (code - first < count) return symbols[index + (code - first)]
                index += count
                first = (first + count) shl 1
                code = code shl 1
            }
            throw FormatException("bad code")
        }
        companion object {
            fun fromLengths(lengths: IntArray): Huff {
                val counts = IntArray(16)
                for (l in lengths) counts[l]++
                counts[0] = 0
                val offs = IntArray(16)
                var total = 0
                for (i in 1..15) {
                    offs[i] = total
                    total += counts[i]
                }
                val symbols = IntArray(total)
                for ((s, l) in lengths.withIndex()) if (l != 0) symbols[offs[l]++] = s
                return Huff(counts, symbols)
            }
        }
    }

    private fun inflate(data: ByteArray, from: Int): ByteArray {
        val b = Bits(data, from)
        val out = ArrayList<Byte>()
        while (true) {
            val final = b.bit()
            when (val type = b.bits(2)) {
                0 -> {
                    b.bitBuf = 0
                    b.bitCnt = 0
                    if (b.pos + 4 > data.size) throw FormatException("bad stored")
                    val len = (data[b.pos].toInt() and 0xff) or ((data[b.pos + 1].toInt() and 0xff) shl 8)
                    val nlen = (data[b.pos + 2].toInt() and 0xff) or ((data[b.pos + 3].toInt() and 0xff) shl 8)
                    if (len != (nlen xor 0xffff)) throw FormatException("bad stored len")
                    b.pos += 4
                    if (b.pos + len > data.size) throw FormatException("truncated stored")
                    repeat(len) { out.add(data[b.pos++]) }
                }
                1 -> inflateBlock(b, out, fixedLit(), fixedDist())
                2 -> {
                    val hlit = b.bits(5) + 257
                    val hdist = b.bits(5) + 1
                    val hclen = b.bits(4) + 4
                    val clen = IntArray(19)
                    for (i in 0 until hclen) clen[CLEN_ORDER[i]] = b.bits(3)
                    val ch = Huff.fromLengths(clen)
                    val lengths = IntArray(hlit + hdist)
                    var i = 0
                    while (i < lengths.size) {
                        val sym = ch.decode(b)
                        when {
                            sym < 16 -> lengths[i++] = sym
                            sym == 16 -> {
                                if (i == 0) throw FormatException("bad rep")
                                val prev = lengths[i - 1]
                                repeat(3 + b.bits(2)) { if (i < lengths.size) lengths[i++] = prev }
                            }
                            sym == 17 -> repeat(3 + b.bits(3)) { if (i < lengths.size) lengths[i++] = 0 }
                            else -> repeat(11 + b.bits(7)) { if (i < lengths.size) lengths[i++] = 0 }
                        }
                    }
                    val lit = Huff.fromLengths(lengths.copyOfRange(0, hlit))
                    val dist = Huff.fromLengths(lengths.copyOfRange(hlit, lengths.size))
                    inflateBlock(b, out, lit, dist)
                }
                else -> throw FormatException("bad type " + type)
            }
            if (final == 1) return out.toByteArray()
        }
    }

    private fun inflateBlock(b: Bits, out: ArrayList<Byte>, lit: Huff, dist: Huff) {
        while (true) {
            val sym = lit.decode(b)
            when {
                sym < 256 -> out.add(sym.toByte())
                sym == 256 -> return
                else -> {
                    val li = sym - 257
                    if (li >= LENGTH_BASE.size) throw FormatException("bad len sym")
                    val len = LENGTH_BASE[li] + b.bits(LENGTH_EXTRA[li])
                    val di = dist.decode(b)
                    if (di >= DIST_BASE.size) throw FormatException("bad dist sym")
                    val d = DIST_BASE[di] + b.bits(DIST_EXTRA[di])
                    if (d > out.size) throw FormatException("bad dist back")
                    val start = out.size - d
                    for (i in 0 until len) out.add(out[start + i])
                }
            }
        }
    }

    private fun fixedLit(): Huff {
        val lengths = IntArray(288)
        for (i in 0..143) lengths[i] = 8
        for (i in 144..255) lengths[i] = 9
        for (i in 256..279) lengths[i] = 7
        for (i in 280..287) lengths[i] = 8
        return Huff.fromLengths(lengths)
    }

    private fun fixedDist(): Huff = Huff.fromLengths(IntArray(32) { 5 })
}
