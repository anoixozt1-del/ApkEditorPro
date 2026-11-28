package com.beehepbe.apkeditorpro

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import com.android.apksig.ApkSigner
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.FilterOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.security.KeyPairGenerator
import java.security.KeyStore
import java.security.PrivateKey
import java.security.cert.X509Certificate
import java.util.Date
import java.util.zip.CRC32
import java.util.zip.ZipEntry
import java.util.zip.ZipFile
import java.util.zip.ZipOutputStream
import javax.security.auth.x500.X500Principal

data class ApkEntry(val name: String, val size: Long, val stored: Boolean)

private class CountingOut(out: OutputStream) : FilterOutputStream(out) {
    var count = 0L
    override fun write(b: Int) { out.write(b); count++ }
    override fun write(b: ByteArray, off: Int, len: Int) { out.write(b, off, len); count += len }
}

object ApkTools {

    fun list(apk: File): List<ApkEntry> = ZipFile(apk).use { z ->
        z.entries().asSequence().map { ApkEntry(it.name, it.size, it.method == ZipEntry.STORED) }.toList()
    }

    fun read(apk: File, name: String): ByteArray? = ZipFile(apk).use { z ->
        z.getEntry(name)?.let { e -> z.getInputStream(e).use { it.readBytes() } }
    }

    fun isText(b: ByteArray): Boolean {
        if (b.size >= 4 && b[0] == 0x03.toByte() && b[1] == 0x00.toByte() && b[2] == 0x08.toByte()) return false
        return b.take(1024).none { it == 0.toByte() }
    }

    /** Replace and/or delete entries, writing the result back into [work]. */
    fun edit(work: File, replace: Map<String, ByteArray>, delete: Set<String>) {
        val tmp = File(work.parentFile, "tmp.apk")
        rewrite(work, tmp, replace, delete)
        pushUndo(work) // keep the previous state only after the new one was built successfully
        tmp.copyTo(work, overwrite = true)
        tmp.delete()
    }

    private fun undoDir(work: File) = File(work.parentFile, "undo").apply { mkdirs() }
    private fun undoFiles(work: File): List<File> =
        undoDir(work).listFiles()?.sortedBy { it.name } ?: emptyList()

    fun undoCount(work: File): Int = undoFiles(work).size

    private fun pushUndo(work: File) {
        if (!work.exists()) return
        work.copyTo(File(undoDir(work), "%020d.apk".format(System.currentTimeMillis())), overwrite = true)
        undoFiles(work).dropLast(5).forEach { it.delete() } // keep the last 5 states
    }

    /** Restores the previous state. Returns false when there is nothing to undo. */
    fun undo(work: File): Boolean {
        val last = undoFiles(work).lastOrNull() ?: return false
        last.copyTo(work, overwrite = true)
        last.delete()
        return true
    }

    fun clearUndo(work: File) = undoFiles(work).forEach { it.delete() }

    private fun isSignatureFile(n: String) =
        n == "META-INF/MANIFEST.MF" ||
            (n.startsWith("META-INF/") && n.count { it == '/' } == 1 &&
                (n.endsWith(".SF") || n.endsWith(".RSA") || n.endsWith(".DSA") || n.endsWith(".EC")))

    private fun crcOf(b: ByteArray) = CRC32().also { it.update(b) }.value

    private fun rewrite(src: File, dst: File, replace: Map<String, ByteArray>, delete: Set<String>) {
        ZipFile(src).use { zin ->
            val cout = CountingOut(FileOutputStream(dst))
            ZipOutputStream(cout).use { zout ->
                val seen = HashSet<String>()
                for (e in zin.entries()) {
                    val n = e.name
                    seen.add(n)
                    if (n in delete || isSignatureFile(n)) continue
                    val stored = e.method == ZipEntry.STORED
                    val data = replace[n]
                    if (data != null) {
                        put(zout, cout, n, stored, data.size.toLong(), crcOf(data), ByteArrayInputStream(data))
                    } else {
                        put(zout, cout, n, stored, e.size, e.crc, zin.getInputStream(e))
                    }
                }
                for ((n, d) in replace) {
                    if (n !in seen) {
                        put(zout, cout, n, n == "resources.arsc", d.size.toLong(), crcOf(d), ByteArrayInputStream(d))
                    }
                }
            }
        }
    }

    /** Writes one entry. STORED entries are aligned (4 bytes; 16 KB for .so) as Android requires. */
    private fun put(
        zout: ZipOutputStream, cout: CountingOut, name: String,
        stored: Boolean, size: Long, crc: Long, input: InputStream
    ) {
        val entry = ZipEntry(name)
        if (stored) {
            entry.method = ZipEntry.STORED
            entry.size = size
            entry.compressedSize = size
            entry.crc = crc
            val align = if (name.endsWith(".so")) 16384L else 4L
            val dataStart = cout.count + 30 + name.toByteArray(Charsets.UTF_8).size
            val pad = ((align - dataStart % align) % align).toInt()
            if (pad > 0) entry.extra = ByteArray(pad)
        } else {
            entry.method = ZipEntry.DEFLATED
        }
        zout.putNextEntry(entry)
        input.use { it.copyTo(zout) }
        zout.closeEntry()
    }

    fun isImage(name: String): Boolean {
        val n = name.lowercase()
        return (n.endsWith(".png") && !n.endsWith(".9.png")) || n.endsWith(".webp")
    }

    /** Scales [picked] to the pixel size of [original] and encodes it in the format of [name]. */
    fun resizeLike(original: ByteArray, picked: ByteArray, name: String): ByteArray {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(original, 0, original.size, bounds)
        val src = BitmapFactory.decodeByteArray(picked, 0, picked.size) ?: error("Surat okalmady")
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return picked
        val scaled = Bitmap.createScaledBitmap(src, bounds.outWidth, bounds.outHeight, true)
        val fmt = if (name.lowercase().endsWith(".webp")) Bitmap.CompressFormat.WEBP_LOSSLESS
        else Bitmap.CompressFormat.PNG
        val out = ByteArrayOutputStream()
        scaled.compress(fmt, 100, out)
        return out.toByteArray()
    }

    /** Changes one string in the string pool of a binary XML file or resources.arsc. */
    fun replaceString(work: File, entry: String, index: Int, value: String) {
        val data = read(work, entry) ?: error("Faýl tapylmady: $entry")
        val updated = if (entry.endsWith(".dex")) {
            DexTools.replaceString(data, index, value)
        } else {
            val pool = StringPool.parse(data)
            pool.set(index, value)
            pool.patch(data)
        }
        edit(work, mapOf(entry to updated), emptySet())
    }

    /** Signs with APK Signature Scheme v2/v3 using a key kept in the Android Keystore. */
    fun sign(input: File, output: File) {
        val alias = "apk_editor_pro_key"
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        if (!ks.containsAlias(alias)) {
            val now = System.currentTimeMillis()
            val spec = KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_SIGN)
                .setDigests(KeyProperties.DIGEST_SHA256)
                .setSignaturePaddings(KeyProperties.SIGNATURE_PADDING_RSA_PKCS1)
                .setKeySize(2048)
                .setCertificateSubject(X500Principal("CN=APK Editor Pro"))
                .setCertificateNotBefore(Date(now - 86_400_000L))
                .setCertificateNotAfter(Date(now + 30L * 365 * 86_400_000L))
                .build()
            KeyPairGenerator.getInstance(KeyProperties.KEY_ALGORITHM_RSA, "AndroidKeyStore")
                .apply { initialize(spec) }
                .generateKeyPair()
        }
        val key = ks.getKey(alias, null) as PrivateKey
        val cert = ks.getCertificate(alias) as X509Certificate
        val cfg = ApkSigner.SignerConfig.Builder("apkeditorpro", key, listOf(cert)).build()
        ApkSigner.Builder(listOf(cfg))
            .setInputApk(input)
            .setOutputApk(output)
            .setMinSdkVersion(30)
            .setV1SigningEnabled(false)
            .setV2SigningEnabled(true)
            .setV3SigningEnabled(true)
            .build()
            .sign()
    }
}
