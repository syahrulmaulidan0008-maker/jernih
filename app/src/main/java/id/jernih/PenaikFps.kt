package id.jernih

import android.content.Context
import android.graphics.SurfaceTexture
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaCodecList
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import android.net.Uri
import android.opengl.EGL14
import android.opengl.EGLConfig
import android.opengl.EGLContext
import android.opengl.EGLDisplay
import android.opengl.EGLExt
import android.opengl.EGLSurface
import android.opengl.GLES11Ext
import android.opengl.GLES20
import android.os.Build
import android.view.Surface
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** Hitungan murni untuk Naikkan FPS; semuanya diuji di PenaikFpsTest. */
object NaikFpsRumus {
    private const val SISI_MAKS = 4096

    /** Ukuran keluaran (lebar, tinggi) dari ukuran tegak sumber, rasio (0 = asli), dan sisi pendek (0 = asli). */
    fun ukuranKeluaran(ws: Int, hs: Int, rasioW: Int, rasioH: Int, sisiPendek: Int, sejajarW: Int = 2, sejajarH: Int = 2): Pair<Int, Int> {
        require(ws > 0 && hs > 0) { "ukuran sumber tidak valid" }
        var w: Double
        var h: Double
        if (rasioW <= 0 || rasioH <= 0) {
            if (sisiPendek <= 0) {
                w = ws.toDouble(); h = hs.toDouble()
            } else {
                val s = sisiPendek.toDouble()
                if (ws >= hs) { h = s; w = s * ws / hs } else { w = s; h = s * hs / ws }
            }
        } else {
            val rasio = rasioW.toDouble() / rasioH
            val s = (if (sisiPendek > 0) sisiPendek else min(ws, hs)).toDouble()
            if (rasio >= 1.0) { h = s; w = s * rasio } else { w = s; h = s / rasio }
        }
        val besar = max(w, h)
        if (besar > SISI_MAKS) { val f = SISI_MAKS / besar; w *= f; h *= f }
        val wa = max(sejajarW, w.roundToInt() / sejajarW * sejajarW)
        val ha = max(sejajarH, h.roundToInt() / sejajarH * sejajarH)
        return wa to ha
    }

    /** [offX, offY, zx, zy] sehingga uvSumber = off + uvKeluaran * z. isi = potong penuh; bukan isi = muat dengan bar hitam. */
    fun peta(isi: Boolean, ws: Int, hs: Int, wo: Int, ho: Int): FloatArray {
        val rs = ws.toFloat() / hs
        val ro = wo.toFloat() / ho
        val zx: Float
        val zy: Float
        if (isi) { zx = min(1f, ro / rs); zy = min(1f, rs / ro) } else { zx = max(1f, ro / rs); zy = max(1f, rs / ro) }
        return floatArrayOf(0.5f - 0.5f * zx, 0.5f - 0.5f * zy, zx, zy)
    }

    /**
     * Jendela simulasi di sisi keluaran dan sumber, semuanya 0..1 dari atas ke bawah:
     * [u0, u1, v0, v1, sx0, sx1, sy0, sy1]. Bagian keluaran [u0,u1]x[v0,v1] diisi bagian sumber
     * [sx0,sx1]x[sy0,sy1]; sisanya hitam (mode Pas).
     */
    fun jendela(isi: Boolean, ws: Int, hs: Int, wo: Int, ho: Int): FloatArray {
        val p = peta(isi, ws, hs, wo, ho)
        val u0 = max(0f, -p[0] / p[2])
        val u1 = min(1f, (1f - p[0]) / p[2])
        val v0 = max(0f, -p[1] / p[3])
        val v1 = min(1f, (1f - p[1]) / p[3])
        return floatArrayOf(u0, u1, v0, v1, p[0] + u0 * p[2], p[0] + u1 * p[2], p[1] + v0 * p[3], p[1] + v1 * p[3])
    }

    /**
     * Urutan sisi pendek yang dicoba bila HP tidak sanggup ukuran yang diminta: pertama yang diminta
     * (0 = ukuran asli), lalu turun bertahap. Fps tidak diturunkan karena itulah tujuan fitur ini.
     */
    fun tanggaSisi(sisiMinta: Int, sisiSumberPendek: Int): List<Int> {
        val awal = if (sisiMinta > 0) sisiMinta else sisiSumberPendek
        val out = ArrayList<Int>()
        out.add(sisiMinta)
        for (s in intArrayOf(2160, 1440, 1080, 900, 720, 540, 480, 360)) {
            if (s < awal && out.size < 5) out.add(s)
        }
        return out
    }

    /** Waktu keluaran ke-k (mikrodetik, relatif) untuk fps tujuan. */
    fun periodeUs(k: Long, fps: Int): Long = (k * 1_000_000L + fps / 2) / fps

    class Jadwal(val waktuUs: LongArray, val frac: FloatArray, val kBaru: Long)

    /** Semua waktu keluaran yang jatuh pada [rPrev, rCur), dengan posisi pecahannya di antara dua frame sumber. */
    fun antara(rPrev: Long, rCur: Long, k0: Long, fps: Int): Jadwal {
        require(fps > 0) { "fps harus positif" }
        val w = ArrayList<Long>()
        val f = ArrayList<Float>()
        var k = k0
        val selisih = (rCur - rPrev).toDouble()
        while (true) {
            val u = periodeUs(k, fps)
            if (u >= rCur) break
            if (u >= rPrev) {
                w.add(u)
                f.add(if (selisih > 0) ((u - rPrev) / selisih).toFloat() else 0f)
            }
            k++
        }
        return Jadwal(w.toLongArray(), f.toFloatArray(), k)
    }

    /** Bitrate tujuan: setidaknya 0,07 bit per piksel per frame, dan 1,25x bitrate sumber. */
    fun bitrate(w: Int, h: Int, fps: Int, bpsSumber: Long): Int {
        val a = w.toDouble() * h * fps * 0.07
        val b = bpsSumber * 1.25
        return max(a, b).coerceIn(1_000_000.0, 100_000_000.0).toInt()
    }
}

/** Membaca fps yang benar-benar terbaca dari berkas video (stempel waktu setiap frame, bukan hanya header). */
object FpsBaca {
    class Ukur(
        val fpsRata: Double, val fpsMedian: Double, val frame: Int, val durasiDetik: Double,
        val deltaMin: Long, val deltaMaks: Long,
        /** Persentase selang antar frame yang berada dalam 20% dari selang median (kelancaran pemutaran). */
        val stabilPersen: Double = 100.0
    )

    class Info(val ukur: Ukur, val fpsHeader: Double, val lebar: Int, val tinggi: Int, val mime: String, val ukuranByte: Long) {
        fun ringkas(): String {
            val f = "%.2f".format(ukur.fpsRata)
            return "$lebar x $tinggi, terbaca $f fps (header ${"%.0f".format(fpsHeader)}), ${ukur.frame} frame, ${"%.1f".format(ukur.durasiDetik)} dtk"
        }
    }

    fun ukur(waktuUs: LongArray): Ukur {
        val t = waktuUs.sortedArray()
        val n = t.size
        if (n < 2) return Ukur(0.0, 0.0, n, 0.0, 0L, 0L, 0.0)
        val delta = LongArray(n - 1) { t[it + 1] - t[it] }
        val urut = delta.sortedArray()
        val median = urut[urut.size / 2].coerceAtLeast(1L)
        val span = (t[n - 1] - t[0]).coerceAtLeast(1L) / 1e6
        val tepat = delta.count { Math.abs(it - median) <= median * 0.2 }
        return Ukur((n - 1) / span, 1e6 / median, n, span, urut.first(), urut.last(), tepat * 100.0 / delta.size)
    }

    fun baca(ctx: Context, uri: Uri): Info? {
        val ext = MediaExtractor()
        return try {
            ext.setDataSource(ctx, uri, null)
            var vi = -1
            for (i in 0 until ext.trackCount) {
                if ((ext.getTrackFormat(i).getString(MediaFormat.KEY_MIME) ?: "").startsWith("video/")) { vi = i; break }
            }
            if (vi < 0) return null
            val f = ext.getTrackFormat(vi)
            ext.selectTrack(vi)
            val waktu = ArrayList<Long>()
            while (true) {
                val t = ext.sampleTime
                if (t < 0) break
                waktu.add(t)
                if (!ext.advance()) break
            }
            val rot = if (f.containsKey(MediaFormat.KEY_ROTATION)) f.getInteger(MediaFormat.KEY_ROTATION) else 0
            val w = f.getInteger(MediaFormat.KEY_WIDTH)
            val h = f.getInteger(MediaFormat.KEY_HEIGHT)
            val tegak = rot == 90 || rot == 270
            Info(ukur(waktu.toLongArray()), bacaFpsHeader(f), if (tegak) h else w, if (tegak) w else h,
                f.getString(MediaFormat.KEY_MIME) ?: "", 0L)
        } catch (e: Throwable) {
            null
        } finally {
            try { ext.release() } catch (e: Throwable) { }
        }
    }

    internal fun bacaFpsHeader(f: MediaFormat): Double {
        if (!f.containsKey(MediaFormat.KEY_FRAME_RATE)) return 0.0
        return try { f.getInteger(MediaFormat.KEY_FRAME_RATE).toDouble() } catch (e: Throwable) {
            try { f.getFloat(MediaFormat.KEY_FRAME_RATE).toDouble() } catch (e2: Throwable) { 0.0 }
        }
    }
}

private class Dibatalkan : RuntimeException("Dibatalkan")

class PenaikFps(private val ctx: Context) {
    class Opsi(val fps: Int, val sisiPendek: Int, val rasioW: Int, val rasioH: Int, val isi: Boolean)

    sealed class Hasil {
        class Sukses(val file: File, val ringkas: String, val peringatan: List<String>) : Hasil()
        class Gagal(val pesan: String, val detail: String) : Hasil()
    }

    private class Kandidat(val info: MediaCodecInfo, val perangkatKeras: Boolean)

    companion object {
        private const val MIME_VIDEO = "video/avc"
        private const val BATAS_US = 60_000_000L
        private val kunciEncoder = Any()

        private fun keras(i: MediaCodecInfo): Boolean =
            if (Build.VERSION.SDK_INT >= 29) i.isHardwareAccelerated
            else !(i.name.startsWith("OMX.google.") || i.name.startsWith("c2.android."))

        private fun daftarEncoder(): List<Kandidat> =
            MediaCodecList(MediaCodecList.REGULAR_CODECS).codecInfos
                .filter { it.isEncoder && it.supportedTypes.any { t -> t.equals(MIME_VIDEO, true) } }
                .map { Kandidat(it, keras(it)) }
                .sortedBy { if (it.perangkatKeras) 0 else 1 }

        private fun sejajar(w: Int, h: Int, wa: Int, ha: Int) = max(wa, w / wa * wa) to max(ha, h / ha * ha)

        /** Ringkasan dukungan encoder untuk ukuran dan fps tertentu (untuk label di layar). */
        fun dukungan(w: Int, h: Int, fps: Int): String {
            var hw = false
            var sw = false
            for (k in daftarEncoder()) {
                try {
                    val vc = k.info.getCapabilitiesForType(MIME_VIDEO).videoCapabilities
                    val (ww, hh) = sejajar(w, h, vc.widthAlignment, vc.heightAlignment)
                    if (vc.isSizeSupported(ww, hh) && vc.areSizeAndRateSupported(ww, hh, fps.toDouble())) {
                        if (k.perangkatKeras) hw = true else sw = true
                    }
                } catch (e: Throwable) { }
            }
            return when {
                hw && sw -> "Didukung: encoder hardware, dengan cadangan software."
                hw -> "Didukung: encoder hardware."
                sw -> "Hanya encoder software yang mendukung ini: lebih lambat dan bitrate terbatas."
                else -> "HP ini tidak mendukung ${w}x$h pada $fps fps. Turunkan resolusi atau fps."
            }
        }
    }

    private class Pengenkode(val codec: MediaCodec, val surface: Surface, val w: Int, val h: Int, val nama: String, val keras: Boolean)

    /** Ukuran tegak (lebar, tinggi) video tanpa memindai seluruh berkas. */
    private fun ukuranTegak(uri: Uri): Pair<Int, Int>? {
        val ext = MediaExtractor()
        return try {
            ext.setDataSource(ctx, uri, null)
            for (i in 0 until ext.trackCount) {
                val f = ext.getTrackFormat(i)
                if ((f.getString(MediaFormat.KEY_MIME) ?: "").startsWith("video/")) {
                    val rot = if (f.containsKey(MediaFormat.KEY_ROTATION)) f.getInteger(MediaFormat.KEY_ROTATION) else 0
                    val w = f.getInteger(MediaFormat.KEY_WIDTH)
                    val h = f.getInteger(MediaFormat.KEY_HEIGHT)
                    return if (rot == 90 || rot == 270) h to w else w to h
                }
            }
            null
        } catch (e: Throwable) { null } finally { try { ext.release() } catch (e: Throwable) { } }
    }

    /**
     * Benar-benar membuka encoder untuk ukuran dan fps ini lalu menutupnya lagi. Klaim di atas kertas
     * (areSizeAndRateSupported) tidak cukup: ada HP yang mengaku sanggup tetapi gagal membuka (NO_MEMORY).
     * Mengembalikan null bila sanggup, atau alasan gagalnya.
     */
    private fun uji(k: Kandidat, w: Int, h: Int, fps: Int): String? = synchronized(kunciEncoder) {
        try {
            val e = bukaPengenkode(k, w, h, fps, NaikFpsRumus.bitrate(w, h, fps, 0L), ArrayList())
            try { e.codec.stop() } catch (t: Throwable) { }
            try { e.codec.release() } catch (t: Throwable) { }
            try { e.surface.release() } catch (t: Throwable) { }
            null
        } catch (t: Throwable) {
            t.message ?: t.javaClass.simpleName
        }
    }

    /** Ringkasan kemampuan HP yang sudah dibuktikan dengan membuka encoder (bukan klaim di atas kertas). */
    fun ringkasKemampuan(ws: Int, hs: Int, opsi: Opsi): String {
        val kandidat = daftarEncoder()
        if (kandidat.isEmpty()) return "HP ini tidak punya encoder H.264."
        val tangga = NaikFpsRumus.tanggaSisi(opsi.sisiPendek, min(ws, hs))
        for ((urut, sisi) in tangga.withIndex()) {
            val (w, h) = NaikFpsRumus.ukuranKeluaran(ws, hs, opsi.rasioW, opsi.rasioH, sisi)
            var keras = false
            var lunak = false
            for (k in kandidat) {
                if (uji(k, w, h, opsi.fps) == null) { if (k.perangkatKeras) keras = true else lunak = true }
            }
            if (keras || lunak) {
                val cara = if (keras) "encoder hardware" else "hanya encoder software (lebih lambat, bitrate terbatas)"
                return if (urut == 0) "Terbukti sanggup: $cara."
                else "HP tidak sanggup ${NaikFpsRumus.ukuranKeluaran(ws, hs, opsi.rasioW, opsi.rasioH, tangga[0]).let { "${it.first}x${it.second}" }} pada ${opsi.fps} fps. " +
                    "Pixora otomatis memakai ${w}x$h (fps tetap ${opsi.fps}) lewat $cara."
            }
        }
        return "HP ini tidak sanggup membuat video ${opsi.fps} fps pada ukuran apa pun yang dicoba. Coba fps lebih rendah."
    }

    fun jalankan(uri: Uri, opsi: Opsi, kemajuan: (Float, String) -> Unit, batal: () -> Boolean): Hasil {
        val log = ArrayList<String>()
        val kandidat = daftarEncoder()
        if (kandidat.isEmpty()) return Hasil.Gagal("HP ini tidak punya encoder H.264.", "Tidak ada encoder video/avc.")
        val (ws, hs) = ukuranTegak(uri) ?: return Hasil.Gagal("Video ini tidak bisa dibaca.", "Ukuran video tidak terbaca.")
        val diminta = NaikFpsRumus.ukuranKeluaran(ws, hs, opsi.rasioW, opsi.rasioH, opsi.sisiPendek)
        for (sisi in NaikFpsRumus.tanggaSisi(opsi.sisiPendek, min(ws, hs))) {
            val rung = if (sisi == opsi.sisiPendek) opsi else Opsi(opsi.fps, sisi, opsi.rasioW, opsi.rasioH, opsi.isi)
            val (w, h) = NaikFpsRumus.ukuranKeluaran(ws, hs, opsi.rasioW, opsi.rasioH, sisi)
            for (k in kandidat) {
                if (batal()) return Hasil.Gagal("Dibatalkan.", log.joinToString("\n"))
                val alasan = uji(k, w, h, opsi.fps)
                if (alasan != null) {
                    log.add("${k.info.name} ${w}x$h pada ${opsi.fps} fps tidak bisa dibuka: $alasan")
                    continue
                }
                try {
                    val r = synchronized(kunciEncoder) { percobaan(uri, rung, k, log, kemajuan, batal) }
                    if (r is Hasil.Sukses && (w != diminta.first || h != diminta.second)) {
                        return Hasil.Sukses(r.file, r.ringkas,
                            r.peringatan + "HP ini tidak sanggup ${diminta.first}x${diminta.second} pada ${opsi.fps} fps, jadi hasil memakai ${w}x$h dengan fps tetap ${opsi.fps}.")
                    }
                    return r
                } catch (e: Dibatalkan) {
                    return Hasil.Gagal("Dibatalkan.", log.joinToString("\n"))
                } catch (e: Throwable) {
                    log.add("${k.info.name} ${w}x$h gagal saat memproses: ${e.message ?: e.javaClass.simpleName}")
                }
            }
        }
        return Hasil.Gagal(
            "Semua encoder HP gagal membuat video ${opsi.fps} fps, termasuk setelah resolusi diturunkan otomatis. Coba fps yang lebih rendah.",
            log.joinToString("\n\n")
        )
    }

    private fun percobaan(
        uri: Uri, opsi: Opsi, kand: Kandidat, log: MutableList<String>,
        kemajuan: (Float, String) -> Unit, batal: () -> Boolean
    ): Hasil {
        val ext = MediaExtractor()
        var extAudio: MediaExtractor? = null
        var decoder: MediaCodec? = null
        var enc: Pengenkode? = null
        var muxer: MediaMuxer? = null
        var st: SurfaceTexture? = null
        var surfDec: Surface? = null
        var egl: Egl? = null
        val peringatan = ArrayList<String>()
        val tekstur = ArrayList<Int>()
        val fbos = ArrayList<Int>()
        val programs = ArrayList<Int>()
        var oesTex = 0
        var berkasKeluar: File? = null
        var berkasAudio: File? = null
        var selesai = false
        try {
            ext.setDataSource(ctx, uri, null)
            var vi = -1
            var ai = -1
            for (i in 0 until ext.trackCount) {
                val m = ext.getTrackFormat(i).getString(MediaFormat.KEY_MIME) ?: continue
                if (m.startsWith("video/") && vi < 0) vi = i
                if (m.startsWith("audio/") && ai < 0) ai = i
            }
            if (vi < 0) return Hasil.Gagal("Berkas ini tidak berisi video.", "")
            val fv = ext.getTrackFormat(vi)
            val mimeV = fv.getString(MediaFormat.KEY_MIME)!!
            val wS = fv.getInteger(MediaFormat.KEY_WIDTH)
            val hS = fv.getInteger(MediaFormat.KEY_HEIGHT)
            val rot = (((if (fv.containsKey(MediaFormat.KEY_ROTATION)) fv.getInteger(MediaFormat.KEY_ROTATION) else 0) % 360) + 360) % 360
            val ws = if (rot == 90 || rot == 270) hS else wS
            val hs = if (rot == 90 || rot == 270) wS else hS
            val durUs = if (fv.containsKey(MediaFormat.KEY_DURATION)) fv.getLong(MediaFormat.KEY_DURATION) else 0L
            val fpsSumber = FpsBaca.bacaFpsHeader(fv).let { if (it > 1.0) it else 30.0 }
            if (Build.VERSION.SDK_INT >= 24 && fv.containsKey(MediaFormat.KEY_COLOR_TRANSFER)) {
                val ct = fv.getInteger(MediaFormat.KEY_COLOR_TRANSFER)
                if (ct == MediaFormat.COLOR_TRANSFER_ST2084 || ct == MediaFormat.COLOR_TRANSFER_HLG) {
                    peringatan.add("Video HDR: warna hasil bisa terlihat pucat di Beta ini.")
                }
            }
            if (durUs > BATAS_US) peringatan.add("Beta: hanya 60 detik pertama yang diproses.")

            // ---- Encoder ----
            val (w0, h0) = NaikFpsRumus.ukuranKeluaran(ws, hs, opsi.rasioW, opsi.rasioH, opsi.sisiPendek)
            val ukuranBerkas = try {
                ctx.contentResolver.openAssetFileDescriptor(uri, "r")?.use { it.length } ?: 0L
            } catch (e: Throwable) { 0L }
            val bpsSumber = if (durUs > 0 && ukuranBerkas > 0) ukuranBerkas * 8_000_000L / durUs else 0L
            val encoder = bukaPengenkode(kand, w0, h0, opsi.fps, NaikFpsRumus.bitrate(w0, h0, opsi.fps, bpsSumber), log)
            enc = encoder
            val wo = encoder.w
            val ho = encoder.h

            val kunci = Object()
            var frameTersedia = false
            val dir = File(ctx.cacheDir, "naikfps").apply { mkdirs() }
            dir.listFiles()?.forEach { if (it.name.startsWith("naikfps_")) it.delete() }
            val keluar = File(dir, "naikfps_${System.currentTimeMillis()}.mp4")
            berkasKeluar = keluar
            val mux = MediaMuxer(keluar.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            muxer = mux
            mux.setOrientationHint(0)

            var trackA = -1
            var formatAudio: MediaFormat? = null
            if (ai < 0) peringatan.add("Video sumber tidak punya jalur suara yang bisa dibaca HP ini.")
            if (ai >= 0) {
                // Audio selalu dirapikan ke AAC dulu; bila gagal dan sumbernya sudah AAC, salin apa adanya.
                val aac = File(dir, "audio_${System.currentTimeMillis()}.m4a")
                berkasAudio = aac
                var siap = false
                var sebab = ""
                try {
                    AudioAac.buat(ctx, uri, aac, BATAS_US, batal)
                    siap = aac.length() > 0
                } catch (t: Throwable) {
                    sebab = "${t.javaClass.simpleName}: ${t.message} @ " + t.stackTrace.take(4).joinToString { "${it.methodName}:${it.lineNumber}" }
                    log.add("Konversi audio gagal: $sebab")
                }
                if (batal()) return Hasil.Gagal("Dibatalkan.", "")
                val ea = MediaExtractor()
                extAudio = ea
                if (siap) ea.setDataSource(aac.absolutePath) else ea.setDataSource(ctx, uri, null)
                val jalur = if (siap) 0 else ai
                val fa = ea.getTrackFormat(jalur)
                if (fa.getString(MediaFormat.KEY_MIME) == "audio/mp4a-latm") {
                    ea.selectTrack(jalur)
                    formatAudio = fa
                    trackA = mux.addTrack(fa)
                } else {
                    peringatan.add("Suara tidak bisa diproses di HP ini (format ${fa.getString(MediaFormat.KEY_MIME)}). $sebab")
                }
            }

            // ---- GL ----
            val eglK = Egl(encoder.surface)
            egl = eglK
            eglK.aktifkan()
            val pOes = GlNaik.program(GlNaik.VERT, GlNaik.OES_TEGAK).also { programs.add(it) }
            val pKecil = GlNaik.program(GlNaik.VERT, GlNaik.KECIL).also { programs.add(it) }
            val pInterp = GlNaik.program(GlNaik.VERT, GlNaik.INTERP).also { programs.add(it) }

            val idOes = IntArray(1)
            GLES20.glGenTextures(1, idOes, 0)
            oesTex = idOes[0]
            GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, oesTex)
            GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
            GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
            GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE)
            GLES20.glTexParameteri(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)
            GlNaik.periksa("tekstur decoder")

            val f = max(2, ceil(max(ws, hs) / 480.0).toInt())
            val lw = max(16, ws / f)
            val lh = max(16, hs / f)
            val kol = (lw + Gerakan.BLOK - 1) / Gerakan.BLOK
            val bar = (lh + Gerakan.BLOK - 1) / Gerakan.BLOK

            val texFrame = IntArray(2) { GlNaik.teksturRgba(ws, hs).also { t -> tekstur.add(t) } }
            val fboFrame = IntArray(2) { GlNaik.fbo(texFrame[it]).also { b -> fbos.add(b) } }
            val texKecil = GlNaik.teksturRgba(lw, lh).also { tekstur.add(it) }
            val fboKecil = GlNaik.fbo(texKecil).also { fbos.add(it) }
            val awalMedan = ByteBuffer.allocateDirect(kol * bar * 4).order(ByteOrder.nativeOrder())
            for (i in 0 until kol * bar) { awalMedan.put(128.toByte()); awalMedan.put(128.toByte()); awalMedan.put(0.toByte()); awalMedan.put(255.toByte()) }
            awalMedan.position(0)
            val texMedan = GlNaik.teksturRgba(kol, bar, awalMedan).also { tekstur.add(it) }
            val bufMedan = ByteBuffer.allocateDirect(kol * bar * 4).order(ByteOrder.nativeOrder())
            val bufKecil = ByteBuffer.allocateDirect(lw * lh * 4).order(ByteOrder.nativeOrder())
            val mentah = ByteArray(lw * lh * 4)
            var lumaPrev = ByteArray(lw * lh)
            var lumaCur = ByteArray(lw * lh)
            val peta = NaikFpsRumus.peta(opsi.isi, ws, hs, wo, ho)
            val matriks = FloatArray(16)

            st = SurfaceTexture(oesTex)
            st.setOnFrameAvailableListener { synchronized(kunci) { frameTersedia = true; kunci.notifyAll() } }
            surfDec = Surface(st)
            decoder = MediaCodec.createDecoderByType(mimeV)
            decoder.configure(fv, surfDec, null, 0)
            decoder.start()
            ext.selectTrack(vi)
            ext.seekTo(0, MediaExtractor.SEEK_TO_CLOSEST_SYNC)

            val infoDec = MediaCodec.BufferInfo()
            val infoEnc = MediaCodec.BufferInfo()
            var muxMulai = false
            var trackV = -1

            var pts0 = -1L
            var sampelVideo = 0
            var audioSelesai = extAudio == null || trackA < 0
            val bufA = ByteBuffer.allocateDirect(
                if (formatAudio != null && formatAudio.containsKey(MediaFormat.KEY_MAX_INPUT_SIZE))
                    max(64 * 1024, formatAudio.getInteger(MediaFormat.KEY_MAX_INPUT_SIZE)) else 256 * 1024
            )
            val infoA = MediaCodec.BufferInfo()

            // Audio ditulis selang-seling dengan video (bukan semuanya di akhir), supaya pemutar tidak
            // tersendat atau membisu sesaat ketika harus melompat jauh di dalam berkas.
            fun tulisAudioHingga(batasUs: Long) {
                val ea = extAudio ?: return
                if (audioSelesai || !muxMulai || trackA < 0) return
                while (true) {
                    val t = ea.sampleTime
                    // Stempel waktu awal audio boleh negatif; habis ditandai oleh indeks jalur.
                    if (ea.sampleTrackIndex < 0 || t > BATAS_US) { audioSelesai = true; return }
                    val ta = t - max(0L, pts0)
                    if (ta < 0) { ea.advance(); continue }
                    if (ta > batasUs) return
                    val n = ea.readSampleData(bufA, 0)
                    if (n < 0) { audioSelesai = true; return }
                    // bendera extractor dipetakan ke bendera buffer yang sesuai
                    infoA.set(0, n, ta, if (ea.sampleFlags and MediaExtractor.SAMPLE_FLAG_SYNC != 0) MediaCodec.BUFFER_FLAG_KEY_FRAME else 0)
                    mux.writeSampleData(trackA, bufA, infoA)
                    ea.advance()
                }
            }

            fun kuras(akhir: Boolean) {
                val codec = encoder.codec
                if (akhir) codec.signalEndOfInputStream()
                var menunggu = 0
                while (true) {
                    val idx = codec.dequeueOutputBuffer(infoEnc, if (akhir) 10_000L else 0L)
                    if (idx == MediaCodec.INFO_TRY_AGAIN_LATER) {
                        if (!akhir) return
                        if (++menunggu > 600) throw IllegalStateException("Encoder tidak menyelesaikan video (timeout).")
                    } else if (idx == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                        trackV = mux.addTrack(codec.outputFormat)
                        mux.start()
                        muxMulai = true
                    } else if (idx >= 0) {
                        val buf = codec.getOutputBuffer(idx) ?: throw IllegalStateException("Buffer encoder kosong")
                        if (infoEnc.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG != 0) infoEnc.size = 0
                        if (infoEnc.size > 0 && muxMulai) {
                            buf.position(infoEnc.offset)
                            buf.limit(infoEnc.offset + infoEnc.size)
                            mux.writeSampleData(trackV, buf, infoEnc)
                            sampelVideo++
                            tulisAudioHingga(infoEnc.presentationTimeUs)
                        }
                        codec.releaseOutputBuffer(idx, false)
                        if (infoEnc.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) return
                    }
                }
            }

            var jumlahKeluar = 0
            val mulai = System.currentTimeMillis()
            var terakhirLapor = 0L

            fun gambarKeluaran(texA: Int, texB: Int, frac: Float, waktuUs: Long) {
                GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, 0)
                GLES20.glViewport(0, 0, wo, ho)
                GLES20.glUseProgram(pInterp)
                GLES20.glActiveTexture(GLES20.GL_TEXTURE0); GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, texA)
                GLES20.glActiveTexture(GLES20.GL_TEXTURE1); GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, texB)
                GLES20.glActiveTexture(GLES20.GL_TEXTURE2); GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, texMedan)
                GLES20.glUniform1i(GLES20.glGetUniformLocation(pInterp, "uA"), 0)
                GLES20.glUniform1i(GLES20.glGetUniformLocation(pInterp, "uB"), 1)
                GLES20.glUniform1i(GLES20.glGetUniformLocation(pInterp, "uMedan"), 2)
                GLES20.glUniform4f(GLES20.glGetUniformLocation(pInterp, "uPeta"), peta[0], peta[1], peta[2], peta[3])
                GLES20.glUniform2f(GLES20.glGetUniformLocation(pInterp, "uLow"), lw.toFloat(), lh.toFloat())
                GLES20.glUniform2f(GLES20.glGetUniformLocation(pInterp, "uSkalaVek"), lw / (kol * Gerakan.BLOK).toFloat(), lh / (bar * Gerakan.BLOK).toFloat())
                GLES20.glUniform1f(GLES20.glGetUniformLocation(pInterp, "uFrac"), frac)
                GLES20.glUniform1f(GLES20.glGetUniformLocation(pInterp, "uKode"), Gerakan.RENTANG)
                GlNaik.gambarQuad(pInterp)
                GlNaik.periksa("menggambar keluaran")
                eglK.waktu(waktuUs * 1000L)
                eglK.tukar()
                kuras(false)
                jumlahKeluar++
            }

            var idx = 0                 // indeks tekstur frame saat ini
            var adaPrev = false
            var rPrev = 0L
            var dtTerakhir = (1_000_000.0 / fpsSumber).toLong()
            var k = 0L
            var frameDecode = 0
            var pasangan = 0
            var sumGerak = 0f
            var sumBergerak = 0f
            var sumKompensasi = 0f
            var inputEos = false
            var outputEos = false
            val batasMasukUs = BATAS_US

            fun olahFrame(pts: Long) {
                if (pts0 < 0) pts0 = pts
                val r = pts - pts0
                if (adaPrev && r <= rPrev) return          // stempel waktu tidak naik: lewati
                // 1. bingkai decoder -> tekstur tegak
                GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, fboFrame[idx])
                GLES20.glViewport(0, 0, ws, hs)
                GLES20.glUseProgram(pOes)
                GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
                GLES20.glBindTexture(GLES11Ext.GL_TEXTURE_EXTERNAL_OES, oesTex)
                GLES20.glUniform1i(GLES20.glGetUniformLocation(pOes, "uTex"), 0)
                GLES20.glUniformMatrix4fv(GLES20.glGetUniformLocation(pOes, "uMat"), 1, false, matriks, 0)
                GLES20.glUniform1i(GLES20.glGetUniformLocation(pOes, "uRot"), rot)
                GlNaik.gambarQuad(pOes)
                GlNaik.periksa("bingkai tegak")
                // 2. citra luma kecil
                GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, fboKecil)
                GLES20.glViewport(0, 0, lw, lh)
                GLES20.glUseProgram(pKecil)
                GLES20.glActiveTexture(GLES20.GL_TEXTURE0)
                GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, texFrame[idx])
                GLES20.glUniform1i(GLES20.glGetUniformLocation(pKecil, "uTex"), 0)
                GLES20.glUniform2f(GLES20.glGetUniformLocation(pKecil, "uOfs"), f * 0.25f / ws, f * 0.25f / hs)
                GlNaik.gambarQuad(pKecil)
                bufKecil.position(0)
                GLES20.glReadPixels(0, 0, lw, lh, GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, bufKecil)
                GlNaik.periksa("membaca citra kecil")
                bufKecil.position(0)
                bufKecil.get(mentah)
                for (i in 0 until lw * lh) lumaCur[i] = mentah[i * 4]
                // Frame kembar (umum di anime) dilewati, supaya gerak disisipkan di antara dua gambar yang berbeda.
                if (adaPrev && r - rPrev < FrameKembar.BATAS_TAHAN_US && FrameKembar.sama(lumaPrev, lumaCur)) {
                    frameDecode++
                    return
                }
                // 3. pasangan (sebelumnya, sekarang)
                if (adaPrev) {
                    val medan = Gerakan.perkirakan(lumaPrev, lumaCur, lw, lh)
                    val stat = Gerakan.statistik(medan, f)
                    pasangan++
                    sumGerak += stat.rataPikselPenuh
                    sumBergerak += stat.blokBergerak
                    sumKompensasi += stat.terkompensasi
                    bufMedan.position(0)
                    bufMedan.put(Gerakan.kemas(medan))
                    bufMedan.position(0)
                    GLES20.glActiveTexture(GLES20.GL_TEXTURE2)
                    GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, texMedan)
                    GLES20.glTexSubImage2D(GLES20.GL_TEXTURE_2D, 0, 0, 0, kol, bar, GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, bufMedan)
                    GlNaik.periksa("mengunggah medan gerak")
                    val jadwal = NaikFpsRumus.antara(rPrev, r, k, opsi.fps)
                    for (n in jadwal.waktuUs.indices) {
                        gambarKeluaran(texFrame[1 - idx], texFrame[idx], jadwal.frac[n], jadwal.waktuUs[n])
                    }
                    k = jadwal.kBaru
                    dtTerakhir = r - rPrev
                }
                // 4. geser
                val tmp = lumaPrev; lumaPrev = lumaCur; lumaCur = tmp
                rPrev = r
                adaPrev = true
                idx = 1 - idx
                frameDecode++
                val sekarang = System.currentTimeMillis()
                if (sekarang - terakhirLapor > 250) {
                    terakhirLapor = sekarang
                    val p = if (durUs > 0) min(1f, r.toFloat() / min(durUs, BATAS_US)) else 0f
                    val lama = (sekarang - mulai) / 1000.0
                    kemajuan(p, "Memproses ${(p * 100).toInt()}%: $frameDecode frame dibaca, $jumlahKeluar frame dibuat, ${"%.0f".format(lama)} dtk")
                }
            }

            while (!outputEos) {
                if (batal()) throw Dibatalkan()
                if (!inputEos) {
                    val ii = decoder.dequeueInputBuffer(5_000L)
                    if (ii >= 0) {
                        val buf = decoder.getInputBuffer(ii) ?: throw IllegalStateException("Buffer decoder kosong")
                        val n = ext.readSampleData(buf, 0)
                        val t = ext.sampleTime
                        if (n < 0 || t > batasMasukUs) {
                            decoder.queueInputBuffer(ii, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            inputEos = true
                        } else {
                            decoder.queueInputBuffer(ii, 0, n, t, 0)
                            ext.advance()
                        }
                    }
                }
                val oi = decoder.dequeueOutputBuffer(infoDec, 5_000L)
                if (oi >= 0) {
                    val eos = infoDec.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0
                    val render = infoDec.size != 0
                    val pts = infoDec.presentationTimeUs
                    decoder.releaseOutputBuffer(oi, render)
                    if (render) {
                        synchronized(kunci) {
                            val batas = System.currentTimeMillis() + 4_000L
                            while (!frameTersedia) {
                                val sisa = batas - System.currentTimeMillis()
                                if (sisa <= 0) throw IllegalStateException("Frame dari decoder tidak datang (timeout).")
                                kunci.wait(sisa)
                            }
                            frameTersedia = false
                        }
                        st.updateTexImage()
                        st.getTransformMatrix(matriks)
                        olahFrame(pts)
                    }
                    if (eos) outputEos = true
                }
            }

            // Frame terakhir ditahan selama satu periode frame sumber.
            if (adaPrev) {
                val akhirUs = rPrev + max(dtTerakhir, 1L)
                while (true) {
                    val u = NaikFpsRumus.periodeUs(k, opsi.fps)
                    if (u >= akhirUs) break
                    gambarKeluaran(texFrame[1 - idx], texFrame[1 - idx], 0f, u)
                    k++
                }
            }
            if (jumlahKeluar == 0) throw IllegalStateException("Tidak ada frame yang berhasil dibuat dari video ini.")
            kuras(true)

            tulisAudioHingga(Long.MAX_VALUE)
            if (!muxMulai) throw IllegalStateException("Muxer tidak pernah dimulai (encoder tidak mengeluarkan data).")
            mux.stop()
            mux.release()
            muxer = null
            selesai = true
            val lama = (System.currentTimeMillis() - mulai) / 1000.0
            var ringkas = "${wo}x$ho, ${opsi.fps} fps, ${encoder.nama} (${if (encoder.keras) "hardware" else "software"}), " +
                "$jumlahKeluar frame dari $frameDecode, proses ${"%.0f".format(lama)} dtk"
            if (pasangan > 0) {
                ringkas += ". Gerak rata-rata ${"%.1f".format(sumGerak / pasangan)} px per frame, " +
                    "${(sumBergerak / pasangan * 100).toInt()}% area bergerak, " +
                    "${(sumKompensasi / pasangan * 100).toInt()}% di antaranya terkompensasi"
                if (sumGerak / pasangan > 0.5f && sumKompensasi / pasangan < 0.5f) {
                    peringatan.add("Sebagian gerakan terlalu cepat atau rumit untuk diperkirakan; di bagian itu dipakai frame asli terdekat, jadi tidak sehalus bagian lain (tanpa bayangan ganda).")
                }
            }
            if (sampelVideo < jumlahKeluar * 0.98) {
                peringatan.add("Encoder hanya menulis $sampelVideo dari $jumlahKeluar frame (menjatuhkan ${jumlahKeluar - sampelVideo}); gerakan bisa terasa tersendat.")
            }
            return Hasil.Sukses(keluar, ringkas, peringatan)
        } finally {
            try { decoder?.stop() } catch (e: Throwable) { }
            try { decoder?.release() } catch (e: Throwable) { }
            try { enc?.codec?.stop() } catch (e: Throwable) { }
            try { enc?.codec?.release() } catch (e: Throwable) { }
            try { if (!selesai) muxer?.release() } catch (e: Throwable) { }
            try { surfDec?.release() } catch (e: Throwable) { }
            try { st?.release() } catch (e: Throwable) { }
            try {
                if (egl != null) {
                    for (b in fbos) GLES20.glDeleteFramebuffers(1, intArrayOf(b), 0)
                    for (t in tekstur) GLES20.glDeleteTextures(1, intArrayOf(t), 0)
                    if (oesTex != 0) GLES20.glDeleteTextures(1, intArrayOf(oesTex), 0)
                    for (p in programs) GLES20.glDeleteProgram(p)
                }
            } catch (e: Throwable) { }
            try { egl?.tutup() } catch (e: Throwable) { }
            try { enc?.surface?.release() } catch (e: Throwable) { }
            try { extAudio?.release() } catch (e: Throwable) { }
            try { berkasAudio?.delete() } catch (e: Throwable) { }
            try { ext.release() } catch (e: Throwable) { }
            if (!selesai) try { berkasKeluar?.delete() } catch (e: Throwable) { }
        }
    }

    private fun bukaPengenkode(kand: Kandidat, w0: Int, h0: Int, fps: Int, bps: Int, log: MutableList<String>): Pengenkode {
        val caps = kand.info.getCapabilitiesForType(MIME_VIDEO)
        val vc = caps.videoCapabilities
        val (w, h) = sejajar(w0, h0, vc.widthAlignment, vc.heightAlignment)
        if (!vc.isSizeSupported(w, h)) throw IllegalStateException("tidak mendukung ukuran ${w}x$h")
        if (!vc.areSizeAndRateSupported(w, h, fps.toDouble())) throw IllegalStateException("tidak mendukung ${w}x$h pada $fps fps")
        val bpsOk = bps.coerceIn(vc.bitrateRange.lower, vc.bitrateRange.upper)
        var levelHigh = 0
        for (pl in caps.profileLevels) {
            if (pl.profile == MediaCodecInfo.CodecProfileLevel.AVCProfileHigh) levelHigh = max(levelHigh, pl.level)
        }
        val percobaanProfil = if (levelHigh > 0) listOf(true, false) else listOf(false)
        var galatTerakhir: Throwable? = null
        for (pakaiProfil in percobaanProfil) {
            var codec: MediaCodec? = null
            try {
                val format = MediaFormat.createVideoFormat(MIME_VIDEO, w, h).apply {
                    setInteger(MediaFormat.KEY_COLOR_FORMAT, MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)
                    setInteger(MediaFormat.KEY_BIT_RATE, bpsOk)
                    setInteger(MediaFormat.KEY_FRAME_RATE, fps)
                    setInteger(MediaFormat.KEY_I_FRAME_INTERVAL, 1)
                    val ec = caps.encoderCapabilities
                    if (ec.isBitrateModeSupported(MediaCodecInfo.EncoderCapabilities.BITRATE_MODE_VBR)) {
                        setInteger(MediaFormat.KEY_BITRATE_MODE, MediaCodecInfo.EncoderCapabilities.BITRATE_MODE_VBR)
                    } else if (ec.isBitrateModeSupported(MediaCodecInfo.EncoderCapabilities.BITRATE_MODE_CBR)) {
                        setInteger(MediaFormat.KEY_BITRATE_MODE, MediaCodecInfo.EncoderCapabilities.BITRATE_MODE_CBR)
                    }
                    if (pakaiProfil) {
                        setInteger(MediaFormat.KEY_PROFILE, MediaCodecInfo.CodecProfileLevel.AVCProfileHigh)
                        setInteger(MediaFormat.KEY_LEVEL, levelHigh)
                    }
                }
                codec = MediaCodec.createByCodecName(kand.info.name)
                codec.configure(format, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
                val surface = codec.createInputSurface()
                codec.start()
                log.add("Encoder ${kand.info.name} (${if (kand.perangkatKeras) "hardware" else "software"}) ${w}x$h $fps fps ${bpsOk / 1000} kbps" +
                    if (pakaiProfil) " profil High" else "")
                return Pengenkode(codec, surface, w, h, kand.info.name, kand.perangkatKeras)
            } catch (e: Throwable) {
                galatTerakhir = e
                try { codec?.release() } catch (e2: Throwable) { }
            }
        }
        throw IllegalStateException(galatTerakhir?.message ?: "encoder tidak bisa dibuka")
    }

    private class Egl(surface: Surface) {
        private val display: EGLDisplay = EGL14.eglGetDisplay(EGL14.EGL_DEFAULT_DISPLAY)
        private var context: EGLContext = EGL14.EGL_NO_CONTEXT
        private var permukaan: EGLSurface = EGL14.EGL_NO_SURFACE

        init {
            if (display === EGL14.EGL_NO_DISPLAY) throw IllegalStateException("EGL tidak tersedia")
            val ver = IntArray(2)
            if (!EGL14.eglInitialize(display, ver, 0, ver, 1)) throw IllegalStateException("EGL gagal diinisialisasi")
            val atribut = intArrayOf(
                EGL14.EGL_RED_SIZE, 8, EGL14.EGL_GREEN_SIZE, 8, EGL14.EGL_BLUE_SIZE, 8, EGL14.EGL_ALPHA_SIZE, 8,
                EGL14.EGL_RENDERABLE_TYPE, EGL14.EGL_OPENGL_ES2_BIT,
                EGLExt.EGL_RECORDABLE_ANDROID, 1,
                EGL14.EGL_NONE
            )
            val cfg = arrayOfNulls<EGLConfig>(1)
            val n = IntArray(1)
            if (!EGL14.eglChooseConfig(display, atribut, 0, cfg, 0, 1, n, 0) || n[0] < 1 || cfg[0] == null) {
                throw IllegalStateException("Konfigurasi EGL untuk perekaman tidak tersedia")
            }
            context = EGL14.eglCreateContext(display, cfg[0], EGL14.EGL_NO_CONTEXT, intArrayOf(EGL14.EGL_CONTEXT_CLIENT_VERSION, 2, EGL14.EGL_NONE), 0)
            if (context === EGL14.EGL_NO_CONTEXT) throw IllegalStateException("Konteks EGL gagal dibuat")
            permukaan = EGL14.eglCreateWindowSurface(display, cfg[0], surface, intArrayOf(EGL14.EGL_NONE), 0)
            if (permukaan === EGL14.EGL_NO_SURFACE) throw IllegalStateException("Permukaan EGL gagal dibuat")
        }

        fun aktifkan() {
            if (!EGL14.eglMakeCurrent(display, permukaan, permukaan, context)) throw IllegalStateException("eglMakeCurrent gagal")
        }

        fun waktu(ns: Long) { EGLExt.eglPresentationTimeANDROID(display, permukaan, ns) }

        fun tukar() {
            if (!EGL14.eglSwapBuffers(display, permukaan)) throw IllegalStateException("eglSwapBuffers gagal (0x${Integer.toHexString(EGL14.eglGetError())})")
        }

        fun tutup() {
            if (display !== EGL14.EGL_NO_DISPLAY) {
                EGL14.eglMakeCurrent(display, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_SURFACE, EGL14.EGL_NO_CONTEXT)
                if (permukaan !== EGL14.EGL_NO_SURFACE) EGL14.eglDestroySurface(display, permukaan)
                if (context !== EGL14.EGL_NO_CONTEXT) EGL14.eglDestroyContext(display, context)
                EGL14.eglReleaseThread()
                EGL14.eglTerminate(display)
            }
        }
    }
}
