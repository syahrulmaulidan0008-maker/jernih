package id.jernih

import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import java.io.File
import kotlin.math.max

/** Pemeriksaan ketat hasil video sebelum dikirim. */
object Periksa {
    class Hasil(val kritis: List<String>, val peringatan: List<String>, val ringkas: String, val durasiMs: Long = 0L) {
        val ok get() = kritis.isEmpty()
    }

    private fun angka(fm: MediaFormat, k: String): Float = try { fm.getInteger(k).toFloat() } catch (e: Exception) { try { fm.getFloat(k) } catch (e2: Exception) { 0f } }

    /** salinan = true untuk file sumber yang disalin apa adanya: gagal membaca frame hanya jadi peringatan. */
    fun video(f: File, batasMb: Int, salinan: Boolean = false): Hasil {
        val kritis = ArrayList<String>()
        val warn = ArrayList<String>()
        if (!f.exists() || f.length() < 2048) return Hasil(listOf("File hasil tidak ada atau kosong"), emptyList(), "")
        var mimeV = ""; var mimeA = ""; var fps = 0f; var w = 0; var h = 0
        val ex = MediaExtractor()
        try {
            ex.setDataSource(f.absolutePath)
            for (i in 0 until ex.trackCount) {
                val fm = ex.getTrackFormat(i)
                val m = fm.getString(MediaFormat.KEY_MIME) ?: ""
                if (m.startsWith("video/") && mimeV.isEmpty()) {
                    mimeV = m
                    w = angka(fm, MediaFormat.KEY_WIDTH).toInt()
                    h = angka(fm, MediaFormat.KEY_HEIGHT).toInt()
                    fps = angka(fm, MediaFormat.KEY_FRAME_RATE)
                } else if (m.startsWith("audio/") && mimeA.isEmpty()) mimeA = m
            }
        } catch (e: Exception) {
            kritis.add("Struktur file MP4 tidak terbaca")
        } finally {
            try { ex.release() } catch (_: Exception) {}
        }
        if (mimeV.isEmpty()) kritis.add("Tidak ada jalur video di hasil")
        else if (mimeV != "video/avc") kritis.add("Codec video bukan H.264 ($mimeV)")
        if (mimeA.isNotEmpty() && mimeA != "audio/mp4a-latm") warn.add("Codec suara bukan AAC ($mimeA)")
        if (w < 2 || h < 2) kritis.add("Ukuran gambar video tidak valid")
        var durMs = 0L
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(f.absolutePath)
            durMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
            if (durMs <= 0) kritis.add("Durasi video tidak terbaca")
            else {
                val titik = longArrayOf(0L, durMs / 2, max(0L, durMs - 200))
                val nama = arrayOf("awal", "tengah", "akhir")
                for (i in titik.indices) {
                    val frame = try { retriever.getFrameAtTime(titik[i] * 1000, MediaMetadataRetriever.OPTION_CLOSEST) } catch (_: Exception) { null }
                    if (frame == null) {
                        val pesan = "Gambar di bagian ${nama[i]} video tidak bisa dibaca"
                        if (salinan) warn.add(pesan) else kritis.add(pesan)
                    }
                    else if (!frame.isRecycled) frame.recycle()
                }
            }
            if (fps <= 0f && android.os.Build.VERSION.SDK_INT >= 28 && durMs > 0) {
                val fc = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_FRAME_COUNT)?.toFloatOrNull() ?: 0f
                if (fc > 1f) fps = fc * 1000f / durMs
            }
        } catch (e: Exception) {
            kritis.add("Video tidak bisa dibuka untuk diperiksa")
        } finally {
            try { retriever.release() } catch (_: Exception) {}
        }
        if (fps > 60.5f) warn.add("Frame rate ${"%.0f".format(fps)} fps tinggi; pilih Otomatis atau 30 fps bila pemutaran di HP penerima tersendat")
        if (!Faststart.moovDiDepan(f)) warn.add("Data pemutaran belum di depan file")
        if (durMs > 0 && w > 0 && h > 0 && fps > 0f) {
            val bps = f.length() * 8.0 / (durMs / 1000.0)
            val bpp = bps / (w.toDouble() * h * fps)
            if (bpp < 0.045) warn.add("Bit per piksel rendah (${"%.3f".format(bpp)}); hasil bisa berbintik. Pilih 30 fps atau klip lebih pendek")
        }
        val mb = f.length() / 1048576.0
        if (batasMb > 0 && f.length() > batasMb * 1048576L) kritis.add("Ukuran ${"%.1f".format(mb)} MB melebihi batas $batasMb MB")
        val ringkas = "H.264 ${w}x$h, ${"%.0f".format(fps)} fps, ${"%.1f".format(mb)} MB, ${durMs / 1000} dtk"
        return Hasil(kritis, warn, ringkas, durMs)
    }
}
