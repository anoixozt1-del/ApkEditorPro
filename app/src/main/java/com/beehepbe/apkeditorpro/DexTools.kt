package com.beehepbe.apkeditorpro

import java.io.ByteArrayOutputStream
import java.security.MessageDigest
import java.util.zip.Adler32

/** Lists and edits strings of a classes.dex file in place (same byte size), then fixes checksum and SHA-1. */
object DexTools {

    private class Cur(var p: Int)

    private fun u32(d: ByteArray, o: Int) =
        (d[o].toInt() and 0xff) or ((d[o + 1].toInt() and 0xff) shl 8) or
            ((d[o + 2].toInt() and 0xff) shl 16) or ((d[o + 3].toInt() and 0xff) shl 24)

    private fun requireDex(d: ByteArray) {
        require(d.size > 112 && d[0] == 'd'.code.toByte() && d[1] == 'e'.code.toByte() &&
            d[2] == 'x'.code.toByte() && d[3] == '\n'.code.toByte()) { "Bu DEX faýly däl" }
    }

    private fun uleb(d: ByteArray, c: Cur): Int {
        var r = 0
        var shift = 0
        while (true) {
            val b = d[c.p++].toInt() and 0xff
            r = r or ((b and 0x7f) shl shift)
            if ((b and 0x80) == 0) break
            shift += 7
        }
        return r
    }

    private fun writeUleb(o: ByteArrayOutputStream, v: Int) {
        var x = v
        while (true) {
            val b = x and 0x7f
            x = x ushr 7
            if (x != 0) o.write(b or 0x80) else { o.write(b); break }
        }
    }

    private fun decodeMutf8(d: ByteArray, start: Int, end: Int): String {
        val sb = StringBuilder()
        var i = start
        while (i < end) {
            val b = d[i].toInt() and 0xff
            when {
                b < 0x80 -> { sb.append(b.toChar()); i++ }
                (b and 0xE0) == 0xC0 -> {
                    sb.append((((b and 0x1F) shl 6) or (d[i + 1].toInt() and 0x3F)).toChar()); i += 2
                }
                else -> {
                    sb.append(
                        (((b and 0x0F) shl 12) or ((d[i + 1].toInt() and 0x3F) shl 6) or
                            (d[i + 2].toInt() and 0x3F)).toChar()
                    )
                    i += 3
                }
            }
        }
        return sb.toString()
    }

    private fun mutf8(s: String): ByteArray {
        val o = ByteArrayOutputStream()
        for (ch in s) {
            val c = ch.code
            when {
                c == 0 -> { o.write(0xC0); o.write(0x80) }
                c < 0x80 -> o.write(c)
                c < 0x800 -> { o.write(0xC0 or (c shr 6)); o.write(0x80 or (c and 0x3F)) }
                else -> {
                    o.write(0xE0 or (c shr 12)); o.write(0x80 or ((c shr 6) and 0x3F)); o.write(0x80 or (c and 0x3F))
                }
            }
        }
        return o.toByteArray()
    }

    private fun item(s: String): ByteArray {
        val o = ByteArrayOutputStream()
        writeUleb(o, s.length)
        o.write(mutf8(s))
        o.write(0)
        return o.toByteArray()
    }

    fun strings(d: ByteArray): List<String> {
        requireDex(d)
        val n = u32(d, 56)
        val idsOff = u32(d, 60)
        return List(n) { i ->
            val c = Cur(u32(d, idsOff + 4 * i))
            uleb(d, c)
            var e = c.p
            while (d[e].toInt() != 0) e++
            decodeMutf8(d, c.p, e)
        }
    }

    fun replaceString(d: ByteArray, idx: Int, value: String): ByteArray {
        requireDex(d)
        val n = u32(d, 56)
        val idsOff = u32(d, 60)
        require(idx in 0 until n) { "Nädogry indeks" }

        val pos = u32(d, idsOff + 4 * idx)
        val c = Cur(pos)
        uleb(d, c)
        var e = c.p
        while (d[e].toInt() != 0) e++
        val oldTotal = e + 1 - pos

        var cand = value
        var enc = item(cand)
        if (enc.size > oldTotal) error("Täze setir gaty uzyn: ${enc.size - 1} baýt, iň köp ${oldTotal - 1} baýt (uleb bilen)")
        while (enc.size < oldTotal) {
            cand += " "
            enc = item(cand)
        }
        if (enc.size != oldTotal) error("Setiri şu uzynlyga getirip bolmady, bir simwol gysgaltmaga synanyş")

        val out = d.copyOf()
        System.arraycopy(enc, 0, out, pos, oldTotal)

        // SHA-1 signature over bytes [32..end), then Adler-32 checksum over bytes [12..end)
        val sha = MessageDigest.getInstance("SHA-1").digest(out.copyOfRange(32, out.size))
        System.arraycopy(sha, 0, out, 12, 20)
        val ad = Adler32()
        ad.update(out, 12, out.size - 12)
        val v = ad.value
        out[8] = v.toByte(); out[9] = (v shr 8).toByte(); out[10] = (v shr 16).toByte(); out[11] = (v shr 24).toByte()
        return out
    }
}
