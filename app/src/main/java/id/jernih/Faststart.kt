package id.jernih

import android.media.MediaMetadataRetriever
import java.io.File
import java.io.OutputStream
import java.io.RandomAccessFile
import kotlin.math.abs

/** Memindahkan blok moov MP4 ke depan agar video bisa diputar langsung tanpa menunggu seluruh file. */
object Faststart {
    private class Kotak(val tipe: String, val mulai: Long, val ukuran: Long)

    private fun int4(b: ByteArray, o: Int) = ((b[o].toInt() and 255) shl 24) or ((b[o + 1].toInt() and 255) shl 16) or
        ((b[o + 2].toInt() and 255) shl 8) or (b[o + 3].toInt() and 255)
    private fun long8(b: ByteArray, o: Int) = (int4(b, o).toLong() shl 32) or (int4(b, o + 4).toLong() and 0xFFFFFFFFL)
    private fun tulis4(b: ByteArray, o: Int, v: Int) { b[o] = (v ushr 24).toByte(); b[o + 1] = (v ushr 16).toByte(); b[o + 2] = (v ushr 8).toByte(); b[o + 3] = v.toByte() }
    private fun tulis8(b: ByteArray, o: Int, v: Long) { tulis4(b, o, (v ushr 32).toInt()); tulis4(b, o + 4, v.toInt()) }

    private fun daftar(r: RandomAccessFile): List<Kotak> {
        val out = ArrayList<Kotak>()
        val len = r.length()
        val h = ByteArray(16)
        var pos = 0L
        while (pos + 8 <= len) {
            r.seek(pos); r.readFully(h, 0, 8)
            var size = int4(h, 0).toLong() and 0xFFFFFFFFL
            val tipe = String(h, 4, 4, Charsets.ISO_8859_1)
            if (size == 1L) { r.readFully(h, 8, 8); size = long8(h, 8) } else if (size == 0L) size = len - pos
            if (size < 8 || pos + size > len) break
            out.add(Kotak(tipe, pos, size))
            pos += size
        }
        return out
    }

    private fun geser(b: ByteArray, mulai: Int, akhir: Int, delta: Int) {
        var p = mulai
        while (p + 8 <= akhir) {
            var size = int4(b, p)
            val tipe = String(b, p + 4, 4, Charsets.ISO_8859_1)
            val isi = p + 8
            if (size == 1) return
            if (size == 0) size = akhir - p
            if (size < 8 || p + size > akhir) return
            when (tipe) {
                "trak", "mdia", "minf", "stbl" -> geser(b, isi, p + size, delta)
                "stco" -> { val n = int4(b, isi + 4); var q = isi + 8; repeat(n) { tulis4(b, q, int4(b, q) + delta); q += 4 } }
                "co64" -> { val n = int4(b, isi + 4); var q = isi + 8; repeat(n) { tulis8(b, q, long8(b, q) + delta); q += 8 } }
            }
            p += size
        }
    }

    private fun salin(r: RandomAccessFile, mulai: Long, ukuran: Long, o: OutputStream) {
        val buf = ByteArray(1 shl 16)
        r.seek(mulai)
        var sisa = ukuran
        while (sisa > 0) {
            val n = r.read(buf, 0, minOf(buf.size.toLong(), sisa).toInt())
            if (n < 0) break
            o.write(buf, 0, n); sisa -= n
        }
    }

    private fun durasi(f: File): Long? {
        val m = MediaMetadataRetriever()
        try {
            m.setDataSource(f.absolutePath)
            val d = m.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLong()
            val fr = m.getFrameAtTime(0)
            if (fr != null && !fr.isRecycled) fr.recycle()
            return if (fr == null) null else d
        } catch (e: Exception) {
            return null
        } finally {
            try { m.release() } catch (_: Exception) {}
        }
    }

    fun moovDiDepan(f: File): Boolean = try {
        RandomAccessFile(f, "r").use { r ->
            val k = daftar(r)
            val moov = k.firstOrNull { it.tipe == "moov" }
            val mdat = k.firstOrNull { it.tipe == "mdat" }
            moov != null && mdat != null && moov.mulai < mdat.mulai
        }
    } catch (e: Exception) { false }

    /** True bila file diubah. File asli tetap utuh bila hasil tidak lolos pemeriksaan. */
    fun perbaiki(f: File): Boolean {
        try {
            val tmp = File(f.parentFile, f.name + ".fs")
            var siap = false
            RandomAccessFile(f, "r").use { r ->
                val k = daftar(r)
                val moov = k.firstOrNull { it.tipe == "moov" } ?: return false
                val mdat = k.firstOrNull { it.tipe == "mdat" } ?: return false
                val ftyp = k.firstOrNull { it.tipe == "ftyp" } ?: return false
                if (k.any { it.tipe == "moof" } || moov.mulai < mdat.mulai || moov.ukuran > 200_000_000L) return false
                val mb = ByteArray(moov.ukuran.toInt())
                r.seek(moov.mulai); r.readFully(mb)
                geser(mb, 8, mb.size, moov.ukuran.toInt())
                tmp.outputStream().buffered(1 shl 16).use { o ->
                    salin(r, ftyp.mulai, ftyp.ukuran, o)
                    o.write(mb)
                    for (b in k) { if (b.tipe == "ftyp" || b.tipe == "moov") continue; salin(r, b.mulai, b.ukuran, o) }
                }
                siap = true
            }
            if (!siap) return false
            val asli = durasi(f)
            val baru = durasi(tmp)
            if (asli == null || baru == null || abs(asli - baru) > 100) { tmp.delete(); return false }
            tmp.copyTo(f, overwrite = true)
            tmp.delete()
            return true
        } catch (e: Throwable) {
            return false
        }
    }
}
