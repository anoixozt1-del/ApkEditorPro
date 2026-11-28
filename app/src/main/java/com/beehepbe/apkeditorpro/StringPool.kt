package com.beehepbe.apkeditorpro

import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

data class ManifestInfo(val packageIdx: Int, val labelIdx: Int, val labelResId: Int)

/** Reads and rewrites the string pool of a binary XML (AXML) file or resources.arsc. */
class StringPool private constructor(
    private val start: Int,
    private val oldSize: Int,
    private val header: ByteArray,
    private val utf8: Boolean,
    private val raw: MutableList<ByteArray>,
    private val styleOffsets: IntArray,
    private val styles: ByteArray
) {
    val strings: List<String> by lazy { raw.map { decode(it, utf8) } }

    fun set(index: Int, value: String) {
        raw[index] = encode(value, utf8)
    }

    private fun build(): ByteArray {
        val count = raw.size
        val sc = styleOffsets.size
        val headerSize = header.size
        val stringsStart = headerSize + 4 * (count + sc)
        val sd = ByteArrayOutputStream()
        val offs = IntArray(count)
        for (i in 0 until count) { offs[i] = sd.size(); sd.write(raw[i]) }
        while (sd.size() % 4 != 0) sd.write(0)
        val stylesStart = if (sc > 0) stringsStart + sd.size() else 0
        val total = stringsStart + sd.size() + styles.size

        val out = ByteBuffer.allocate(total).order(ByteOrder.LITTLE_ENDIAN)
        out.put(header)
        out.putInt(4, total)
        out.putInt(16, out.getInt(16) and 1.inv()) // clear SORTED flag
        out.putInt(20, stringsStart)
        out.putInt(24, stylesStart)
        out.position(headerSize)
        for (o in offs) out.putInt(o)
        for (o in styleOffsets) out.putInt(o)
        out.put(sd.toByteArray())
        out.put(styles)
        return out.array()
    }

    /** Returns [data] with this pool swapped in, and the file size field updated. */
    fun patch(data: ByteArray): ByteArray {
        val np = build()
        val tail = data.size - start - oldSize
        val out = ByteArray(start + np.size + tail)
        System.arraycopy(data, 0, out, 0, start)
        System.arraycopy(np, 0, out, start, np.size)
        System.arraycopy(data, start + oldSize, out, start + np.size, tail)
        val bb = ByteBuffer.wrap(out).order(ByteOrder.LITTLE_ENDIAN)
        bb.putInt(4, bb.getInt(4) + (np.size - oldSize))
        return out
    }

    companion object {
        private fun u16(d: ByteArray, o: Int) = (d[o].toInt() and 0xff) or ((d[o + 1].toInt() and 0xff) shl 8)

        fun parse(data: ByteArray): StringPool {
            require(data.size > 16) { "Faýl gaty kiçi" }
            val bb = ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN)
            val fileType = u16(data, 0)
            require(fileType == 0x0003 || fileType == 0x0002) { "Bu ikilik XML ýa-da resources.arsc däl" }
            val start = u16(data, 2)
            require(u16(data, start) == 0x0001) { "String pool tapylmady" }
            val headerSize = u16(data, start + 2)
            val poolSize = bb.getInt(start + 4)
            val count = bb.getInt(start + 8)
            val styleCount = bb.getInt(start + 12)
            val flags = bb.getInt(start + 16)
            val stringsStart = bb.getInt(start + 20)
            val stylesStart = bb.getInt(start + 24)
            val utf8 = (flags and 0x100) != 0
            val offsBase = start + headerSize

            val raws = ArrayList<ByteArray>(count)
            for (i in 0 until count) {
                val off = start + stringsStart + bb.getInt(offsBase + 4 * i)
                raws.add(data.copyOfRange(off, off + rawLength(data, off, utf8)))
            }
            val styleOffs = IntArray(styleCount) { bb.getInt(offsBase + 4 * count + 4 * it) }
            val styles = if (styleCount > 0 && stylesStart > 0)
                data.copyOfRange(start + stylesStart, start + poolSize) else ByteArray(0)
            return StringPool(
                start, poolSize, data.copyOfRange(start, start + headerSize),
                utf8, raws, styleOffs, styles
            )
        }

        private fun rawLength(d: ByteArray, off: Int, utf8: Boolean): Int {
            if (utf8) {
                var p = off
                p += if ((d[p].toInt() and 0x80) != 0) 2 else 1
                val b0 = d[p].toInt() and 0xff
                val byteLen: Int
                if ((b0 and 0x80) != 0) { byteLen = ((b0 and 0x7f) shl 8) or (d[p + 1].toInt() and 0xff); p += 2 }
                else { byteLen = b0; p += 1 }
                return (p - off) + byteLen + 1
            }
            val w0 = u16(d, off)
            return if ((w0 and 0x8000) != 0) {
                val chars = ((w0 and 0x7fff) shl 16) or u16(d, off + 2)
                4 + chars * 2 + 2
            } else 2 + w0 * 2 + 2
        }

        private fun decode(r: ByteArray, utf8: Boolean): String {
            if (utf8) {
                var p = 0
                p += if ((r[p].toInt() and 0x80) != 0) 2 else 1
                val b0 = r[p].toInt() and 0xff
                val byteLen: Int
                if ((b0 and 0x80) != 0) { byteLen = ((b0 and 0x7f) shl 8) or (r[p + 1].toInt() and 0xff); p += 2 }
                else { byteLen = b0; p += 1 }
                return String(r, p, byteLen, Charsets.UTF_8)
            }
            val w0 = u16(r, 0)
            return if ((w0 and 0x8000) != 0) {
                val chars = ((w0 and 0x7fff) shl 16) or u16(r, 2)
                String(r, 4, chars * 2, Charsets.UTF_16LE)
            } else String(r, 2, w0 * 2, Charsets.UTF_16LE)
        }

        private fun writeLen8(o: ByteArrayOutputStream, n: Int) {
            if (n > 0x7f) { o.write((n shr 8) or 0x80); o.write(n and 0xff) } else o.write(n)
        }

        private fun encode(s: String, utf8: Boolean): ByteArray {
            val o = ByteArrayOutputStream()
            if (utf8) {
                val b = s.toByteArray(Charsets.UTF_8)
                require(s.length <= 0x7fff && b.size <= 0x7fff) { "Setir gaty uzyn" }
                writeLen8(o, s.length); writeLen8(o, b.size); o.write(b); o.write(0)
            } else {
                val n = s.length
                if (n > 0x7fff) {
                    val hi = (n ushr 16) or 0x8000
                    o.write(hi and 0xff); o.write(hi shr 8)
                    o.write(n and 0xff); o.write((n shr 8) and 0xff)
                } else { o.write(n and 0xff); o.write(n shr 8) }
                o.write(s.toByteArray(Charsets.UTF_16LE))
                o.write(0); o.write(0)
            }
            return o.toByteArray()
        }

        /** Finds string indices of the manifest's package and application label attributes. */
        fun manifestInfo(data: ByteArray, strings: List<String>): ManifestInfo {
            val bb = ByteBuffer.wrap(data).order(ByteOrder.LITTLE_ENDIAN)
            var p = u16(data, 2)
            p += bb.getInt(p + 4) // skip string pool
            var pkg = -1; var label = -1; var labelRes = 0
            while (p + 8 <= data.size) {
                val type = u16(data, p)
                val size = bb.getInt(p + 4)
                if (size <= 0) break
                if (type == 0x0102) { // start element
                    val name = strings.getOrNull(bb.getInt(p + 20))
                    if (name == "manifest" || name == "application") {
                        val attrStart = p + 16 + u16(data, p + 24)
                        val attrSize = u16(data, p + 26)
                        val attrCount = u16(data, p + 28)
                        for (i in 0 until attrCount) {
                            val a = attrStart + i * attrSize
                            val an = strings.getOrNull(bb.getInt(a + 4))
                            val dtype = data[a + 15].toInt() and 0xff
                            val dval = bb.getInt(a + 16)
                            if (name == "manifest" && an == "package" && dtype == 0x03) pkg = dval
                            if (name == "application" && an == "label") {
                                if (dtype == 0x03) label = dval else if (dtype == 0x01) labelRes = dval
                            }
                        }
                    }
                }
                p += size
            }
            return ManifestInfo(pkg, label, labelRes)
        }
    }
}
