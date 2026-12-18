package id.jernih

import kotlin.math.max
import kotlin.math.min

/**
 * Perencana kualitas video untuk Status WhatsApp.
 *
 * Penyebab utama video "burik" bukan kurang piksel, melainkan kurang bit per piksel. Video 1080p/60 fps
 * yang dipaksa muat di 16 MB selama 60 detik hanya mendapat sekitar 0,016 bit per piksel, jauh di bawah
 * batas wajar H.264 (sekitar 0,07). Encoder lalu menghaluskan semuanya menjadi balok. Perencana ini memilih
 * resolusi dan frame rate yang masih bisa dibiayai anggaran bit, bukan sebaliknya.
 */
object Perencana {
    /** Bit per piksel per frame minimal agar H.264 tampak bersih. */
    const val BPP_TARGET = 0.07f
    /** Encoder HP tanpa B-frame butuh lebih banyak bit, jadi 60 fps hanya dipilih bila bit benar-benar lapang. */
    private const val BPP_60FPS = 0.09f
    /** Di atas ini mata nyaris tidak melihat selisih, tetapi file dan waktu unggah terus membengkak. */
    private const val BPP_MAKS = 0.20f
    private const val BPS_SUARA = 128_000
    private const val BPS_MIN = 500_000
    private const val BPS_MAKS = 20_000_000

    enum class Tingkat(val label: String) {
        RENDAH("Rendah"), CUKUP("Cukup"), BAGUS("Bagus"), SANGAT_BAGUS("Sangat bagus")
    }

    const val RES_OTOMATIS = 0
    const val RES_720 = 1
    const val RES_1080 = 2
    const val FPS_OTOMATIS = 0
    const val FPS_ASLI = 1
    const val FPS_30 = 2

    class Masukan(
        val lebar: Int,
        val tinggi: Int,
        val fpsAsli: Float,
        /** Durasi klip yang akan dikirim (bukan durasi pratinjau). */
        val durasiS: Double,
        val batasMb: Int,
        val modeRes: Int,
        val modeFps: Int,
        val adaSuara: Boolean,
        /** Koreksi yang dipelajari bila hasil ekspor sebelumnya melebihi batas ukuran. */
        val koreksi: Double = 1.0
    )

    class Rencana(
        val lebar: Int,
        val tinggi: Int,
        val fps: Float,
        val bitrate: Int,
        val bpp: Float,
        val skor: Int,
        val tingkat: Tingkat,
        val perkiraanMb: Double,
        /** Pengali kekuatan penajam dan detail: dikurangi saat bit menipis supaya tidak menjadi bintik. */
        val kekuatan: Float,
        val turunDariPilihan: Boolean
    ) {
        val resolusi get() = min(lebar, tinggi)
        val ringkas get() = "${resolusi}p  ${"%.0f".format(fps)} fps  ${"%.1f".format(bitrate / 1_000_000.0)} Mbps"
    }

    private fun genap(v: Float) = max(2, v.toInt() / 2 * 2)

    private fun ukuran(m: Masukan, sisiTarget: Int): Pair<Int, Int> {
        val pendek = max(2, min(m.lebar, m.tinggi))
        // Memperbesar paling banyak 2x (dengan filter bikubik tajam di SkalaEffect). Piksel tambahan tidak
        // menambah detail asli, tetapi tepi jadi lebih tajam daripada diperbesar bilinear oleh pemutar, dan
        // video sumber rendah tampil HD. Perencana hanya memilihnya bila anggaran bit masih cukup.
        val skala = min(2f, sisiTarget.toFloat() / pendek)
        return Pair(genap(m.lebar * skala), genap(m.tinggi * skala))
    }

    /** Anggaran bit video per detik. */
    private fun anggaranBps(m: Masukan, sisiTarget: Int, fps: Float): Double {
        val suara = if (m.adaSuara) BPS_SUARA else 0
        if (m.batasMb > 0) {
            val total = m.batasMb * 1024.0 * 1024.0 * 8 * 0.90
            val video = total / max(m.durasiS, 1.0) - suara
            return (video * m.koreksi).coerceIn(BPS_MIN.toDouble(), BPS_MAKS.toDouble())
        }
        val dasar = when {
            sisiTarget >= 1000 -> 8_000_000.0
            sisiTarget >= 700 -> 4_500_000.0
            else -> 2_500_000.0
        }
        val faktorFps = if (fps <= 31f) 1.0 else 1.0 + 0.5 * (Math.log(fps / 30.0) / Math.log(2.0))
        return (dasar * faktorFps * m.koreksi).coerceIn(BPS_MIN.toDouble(), BPS_MAKS.toDouble())
    }

    private fun fpsPilihan(m: Masukan, bps: (Float) -> Double, w: Int, h: Int): Float {
        val a = if (m.fpsAsli > 0f) m.fpsAsli else 30f
        return when (m.modeFps) {
            FPS_ASLI -> a
            FPS_30 -> min(a, 30f)
            else -> {
                if (a <= 30.5f) a
                else {
                    val tinggi = min(a, 60f)
                    val bpp = bps(tinggi) / (w.toDouble() * h * tinggi)
                    if (bpp >= BPP_60FPS) tinggi else 30f
                }
            }
        }
    }

    /** Skor kebersihan dari bit per piksel saja (0..100). */
    private fun skorBpp(bpp: Float): Float {
        // Titik (bpp, skor) mengikuti pengalaman visual H.264 pada encoder HP.
        val t = arrayOf(0.0f to 0f, 0.02f to 12f, 0.045f to 40f, 0.07f to 65f, 0.11f to 86f, 0.16f to 100f)
        if (bpp <= t.first().first) return t.first().second
        for (i in 1 until t.size) {
            if (bpp <= t[i].first) {
                val (x0, y0) = t[i - 1]; val (x1, y1) = t[i]
                return y0 + (y1 - y0) * (bpp - x0) / (x1 - x0)
            }
        }
        return 100f
    }

    /** Bersih saja tidak cukup: 540p yang bersih tetap lebih lembut daripada 1080p yang bersih. */
    private fun faktorResolusi(sisi: Int) = when {
        sisi >= 1000 -> 1.0f
        sisi >= 700 -> 0.95f
        sisi >= 530 -> 0.82f
        sisi >= 470 -> 0.72f
        else -> 0.6f
    }

    fun skor(bpp: Float, sisi: Int): Int = (skorBpp(bpp) * faktorResolusi(sisi)).toInt().coerceIn(0, 100)

    fun tingkat(skor: Int) = when {
        skor >= 85 -> Tingkat.SANGAT_BAGUS
        skor >= 62 -> Tingkat.BAGUS
        skor >= 40 -> Tingkat.CUKUP
        else -> Tingkat.RENDAH
    }

    /** Kekuatan efek: 1,0 bila bit lapang, turun sampai 0,4 bila bit sempit. */
    fun kekuatan(bpp: Float): Float = ((bpp - 0.03f) / (0.085f - 0.03f)).coerceIn(0.4f, 1f)

    fun rencanakan(m: Masukan): Rencana {
        val pendek = max(2, min(m.lebar, m.tinggi))
        val a = if (m.fpsAsli > 0f) m.fpsAsli else 30f
        var sisi: Int
        var turun = false
        when (m.modeRes) {
            RES_720 -> sisi = 720
            RES_1080 -> sisi = 1080
            else -> {
                // Otomatis: resolusi tertinggi yang masih memberi bit per piksel cukup pada 30 fps.
                // Sumber di bawah 720p: coba 720p dulu (diperbesar), turun ke ukuran asli bila bit tidak cukup.
                val kandidat = ArrayList<Int>()
                if (pendek < 720) kandidat.add(min(720, pendek * 2))
                for (t in listOf(1080, 720, 540, 480)) kandidat.add(min(t, pendek))
                kandidat.distinct().let { kandidat.clear(); kandidat.addAll(it) }
                sisi = kandidat.last()
                for (k in kandidat) {
                    val (w, h) = ukuran(m, k)
                    val f = if (m.modeFps == FPS_ASLI) a else min(a, 30f)
                    val bpp = anggaranBps(m, k, f) / (w.toDouble() * h * f)
                    if (bpp >= BPP_TARGET) { sisi = k; break }
                }
            }
        }
        val (w, h) = ukuran(m, sisi)
        val fps = fpsPilihan(m, { f -> anggaranBps(m, sisi, f) }, w, h)
        val bps = min(anggaranBps(m, sisi, fps), w.toDouble() * h * fps * BPP_MAKS).coerceAtLeast(BPS_MIN.toDouble())
        val bpp = (bps / (w.toDouble() * h * fps)).toFloat()
        // Resolusi dipilih pengguna terlalu mahal untuk anggaran: tetap dihormati, tetapi kualitasnya dilaporkan jujur.
        if (m.modeRes != RES_OTOMATIS && sisi > pendek) turun = true
        val mb = (bps + if (m.adaSuara) BPS_SUARA else 0) * m.durasiS / 8 / 1048576
        // Skor jujur: piksel hasil pembesaran tidak dihitung sebagai resolusi asli.
        val sk = skor(bpp, min(min(w, h), pendek))
        return Rencana(w, h, fps, bps.toInt(), bpp, sk, tingkat(sk), mb, kekuatan(bpp), turun)
    }

    /** Menjelaskan kepada pengguna mengapa kualitasnya begini dan apa yang bisa dilakukan. */
    fun saran(r: Rencana, m: Masukan): String {
        val dur = "%.0f".format(m.durasiS)
        return when (r.tingkat) {
            Tingkat.SANGAT_BAGUS, Tingkat.BAGUS ->
                "Bit cukup untuk ${r.resolusi}p pada ${r.fps.toInt()} fps. Aman dikirim ke Status."
            Tingkat.CUKUP ->
                "Bit agak sempit untuk $dur detik. Potong durasi atau pilih batas 32 MB agar lebih bersih."
            Tingkat.RENDAH ->
                "Bit terlalu sempit untuk ${r.resolusi}p pada ${r.fps.toInt()} fps, hasilnya akan berbintik. " +
                    "Pilih 30 fps, batas 32 MB, atau kirim klip lebih pendek."
        }
    }
}
