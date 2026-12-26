package id.jernih

import kotlin.math.max
import kotlin.math.min

/**
 * Perencana kualitas video untuk Status WhatsApp.
 *
 * Prioritas mode Otomatis:
 * 1) Jangan memperbesar sumber.
 * 2) Pertahankan cadence/FPS sumber (maksimum 60 fps pada mode otomatis).
 * 3) Turunkan resolusi lebih dahulu agar anggaran bitrate cukup.
 * 4) Turunkan ke 30 fps hanya jika resolusi minimum pun tidak cukup bersih.
 *
 * Angka BPP adalah heuristik untuk membantu memilih kompromi, bukan jaminan kualitas
 * setelah WhatsApp melakukan pemrosesan ulang di server.
 */
object Perencana {
    /** Ambang minimum praktis untuk video yang di-encode ulang. */
    const val BPP_TARGET = 0.06f
    /** Cadence tinggi tetap dipertahankan selama anggaran bit per piksel masih layak. */
    private const val BPP_PERTAHANKAN_FPS = 0.055f
    /** Batas atas supaya tidak memakai bitrate tanpa manfaat visual yang sepadan. */
    private const val BPP_MAKS = 0.20f
    private const val BPS_SUARA = 128_000
    private const val BPS_MIN = 64_000
    private const val BPS_MAKS = 30_000_000
    /** Lantai kualitas: bitrate hasil tidak boleh di bawah bitrate video sumber. Dengan penajam aktif dinaikkan 1,3x. */
    const val FAKTOR_EFEK = 1.3

    enum class Tingkat(val label: String) {
        RENDAH("Rendah"), CUKUP("Cukup"), BAGUS("Bagus"), SANGAT_BAGUS("Sangat bagus")
    }

    const val RES_OTOMATIS = 0
    const val RES_720 = 1
    const val RES_1080 = 2
    const val RES_480 = 3
    const val RES_360 = 4
    /** Pertahankan resolusi sumber sampai 4K (sisi pendek 2160). */
    const val RES_ASLI = 5
    const val RES_1440 = 6
    const val RES_2160 = 7
    /** Batas frame rate mode Otomatis (90 dan 120 fps sumber dipertahankan bila bitrate cukup). */
    const val FPS_MAKS_OTOMATIS = 120f

    /** Mode Maksimal hanya mengganti pilihan Otomatis menjadi Asli; pilihan manual pengguna tetap dihormati. */
    fun resolusiAktif(maksimal: Boolean, pilihan: Int): Int = if (maksimal && pilihan == RES_OTOMATIS) RES_ASLI else pilihan
    fun fpsAktif(maksimal: Boolean, pilihan: Int): Int = if (maksimal && pilihan == FPS_OTOMATIS) FPS_ASLI else pilihan
    const val FPS_OTOMATIS = 0
    const val FPS_ASLI = 1
    const val FPS_30 = 2

    /** Metadata sumber untuk memutuskan apakah file aman dipertahankan tanpa encode ulang. */
    class Sumber(
        val mimeKontainer: String,
        val mimeVideo: String,
        val mimeAudio: String,
        val lebar: Int,
        val tinggi: Int,
        val fps: Float,
        val durasiS: Double,
        val ukuranByte: Long,
        val trekAudio: Int = 1
    )

    /** Perkiraan bitrate video sumber (bit per detik) dari ukuran file; 0 bila metadata tidak lengkap. */
    fun bpsSumber(s: Sumber): Double {
        if (s.ukuranByte <= 0L || s.durasiS <= 0.0) return 0.0
        val totalBps = s.ukuranByte.toDouble() * 8.0 / s.durasiS
        val audioBps = if (s.mimeAudio == "audio/mp4a-latm") 128_000.0 else 0.0
        return (totalBps - audioBps).coerceAtLeast(0.0)
    }

    /** Perkiraan bit video per piksel per frame dari ukuran file sumber. */
    fun bppSumber(s: Sumber): Float {
        if (s.lebar <= 0 || s.tinggi <= 0 || s.fps <= 0f) return 0f
        return (bpsSumber(s) / (s.lebar.toDouble() * s.tinggi * s.fps)).toFloat()
    }

    /**
     * True hanya bila sumber sudah berupa MP4/AVC yang cocok, cukup bersih, berada dalam batas file,
     * dan tidak ada permintaan edit. Pemeriksaan ini sengaja konservatif: bila ragu, encode ulang.
     */
    fun bolehPertahankanAsli(
        s: Sumber, batasMb: Int, modeRes: Int, modeFps: Int, efekNetral: Boolean, audioAsli: Boolean, klipUtuh: Boolean, hemat: Boolean = false
    ): Boolean = alasanTidakLangsung(s, batasMb, modeRes, modeFps, efekNetral, audioAsli, klipUtuh, hemat) == null

    /**
     * Alasan satu kalimat mengapa video tidak bisa dikirim apa adanya, atau null bila bisa.
     * Dipakai UI supaya pemakai tahu apakah videonya akan di-encode ulang dan kenapa.
     */
    fun alasanTidakLangsung(
        s: Sumber, batasMb: Int, modeRes: Int, modeFps: Int, efekNetral: Boolean, audioAsli: Boolean, klipUtuh: Boolean, hemat: Boolean = false
    ): String? {
        // Pilihan 720p bawaan tidak perlu encode ulang bila sumbernya memang sudah 720p ke bawah.
        val resCocok = hemat && modeRes == RES_720 && min(s.lebar, s.tinggi) <= SISI_RINGAN
        if (hemat) {
            if (min(s.lebar, s.tinggi) > SISI_RINGAN) return "resolusi diturunkan ke 720p agar ringan"
            if (bpsSumber(s) > bitrateRingan(min(s.lebar, s.tinggi), s.fps) * 1.25) return "bitrate video asli terlalu besar untuk Status"
            if (s.trekAudio > 1) return "video punya lebih dari satu trek suara"
        }
        if ((modeRes != RES_OTOMATIS && modeRes != RES_ASLI && !resCocok) || (modeFps != FPS_OTOMATIS && modeFps != FPS_ASLI))
            return "resolusi atau frame rate diubah manual"
        if (!efekNetral) return "ada penajam atau efek yang aktif"
        if (!audioAsli) return "suara diubah (volume atau dimatikan)"
        if (!klipUtuh) return "klip lebih dari 60 detik atau dipotong"
        if (s.mimeVideo != "video/avc") return when (s.mimeVideo) {
            "video/hevc" -> "video memakai HEVC (H.265); WhatsApp lebih aman dengan H.264"
            "" -> "format video sumber tidak terbaca"
            else -> "format video sumber bukan H.264"
        }
        if (s.mimeKontainer != "video/mp4") return "wadah file bukan MP4"
        if (s.mimeAudio.isNotEmpty() && s.mimeAudio != "audio/mp4a-latm") return "suara bukan AAC"
        if (s.ukuranByte < 2048L || s.durasiS <= 0.0) return "metadata sumber tidak lengkap"
        if (s.durasiS > 60.5) return "durasi lebih dari 60 detik"
        if (s.fps < 20f || s.fps > 60.5f) return "frame rate di luar 20 sampai 60 fps"
        if (modeRes != RES_ASLI && (min(s.lebar, s.tinggi) > 1080 || max(s.lebar, s.tinggi) > 1920)) return "resolusi di atas 1080p"
        if (batasMb > 0 && s.ukuranByte > batasMb.toLong() * 1024L * 1024L)
            return "ukuran asli ${"%.0f".format(s.ukuranByte / 1048576.0)} MB melebihi batas $batasMb MB"
        val ambang = if (s.fps > 30.5f) BPP_PERTAHANKAN_FPS else BPP_TARGET
        if (bppSumber(s) < ambang) return "video asli sudah terkompresi berat, jadi diperbaiki"
        return null
    }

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
        val koreksi: Double = 1.0,
        /** Bitrate video sumber (bps), 0 bila tidak diketahui. Dipakai sebagai lantai kualitas tanpa batas ukuran. */
        val bpsSumber: Double = 0.0,
        /** True bila penajam, detail, atau preset aktif: butuh bit lebih banyak agar detail tidak hancur. */
        val efekAktif: Boolean = false,
        /** Mode ringan (bawaan): bitrate dibatasi supaya Status cepat diunduh dan tidak patah-patah. */
        val hemat: Boolean = false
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

    /** Bitrate video mode ringan menurut sisi pendek dan frame rate. 720p60 = 4 Mbps. */
    fun bitrateRingan(sisi: Int, fps: Float): Double {
        val dasar = when {
            sisi >= 2000 -> 20_000_000.0
            sisi >= 1300 -> 12_000_000.0
            sisi >= 1000 -> 8_000_000.0
            sisi >= 700 -> 4_000_000.0
            sisi >= 530 -> 2_600_000.0
            sisi >= 470 -> 2_000_000.0
            else -> 1_300_000.0
        }
        val faktor = when { fps <= 31f -> 0.75; fps <= 61f -> 1.0; fps <= 91f -> 1.25; else -> 1.5 }
        return dasar * faktor
    }

    /** Sisi pendek tujuan mode ringan bila pengguna tidak memilih resolusi. */
    const val SISI_RINGAN = 720

    private fun genap(v: Float) = max(2, v.toInt() / 2 * 2)

    /**
     * Mode Otomatis tidak pernah melakukan upscale. Upscale hanya dilakukan jika pengguna
     * secara eksplisit memilih target 720p/1080p.
     */
    private fun ukuran(m: Masukan, sisiTarget: Int, bolehNaik: Boolean): Pair<Int, Int> {
        val pendek = max(2, min(m.lebar, m.tinggi))
        val batasSkala = if (bolehNaik) 2f else 1f
        val skala = min(batasSkala, sisiTarget.toFloat() / pendek)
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
        if (m.hemat) {
            val batas = bitrateRingan(min(sisiTarget, max(2, min(m.lebar, m.tinggi)).let { if (m.modeRes == RES_OTOMATIS) it else sisiTarget }), fps) *
                (if (m.efekAktif) 1.15 else 1.0) * m.koreksi
            if (m.bpsSumber <= 0.0) return batas
            val (rw, rh) = ukuran(m, sisiTarget, false)
            val rasio = min(1.0, rw.toDouble() * rh / max(1.0, m.lebar.toDouble() * m.tinggi))
            // Tidak membengkakkan sumber yang sudah kecil, tetapi juga tidak di bawah separuh batas.
            return min(batas, max(m.bpsSumber * rasio * 1.3, batas * 0.5))
        }
        val dasar = when {
            sisiTarget >= 2000 -> 20_000_000.0
            sisiTarget >= 1300 -> 12_000_000.0
            sisiTarget >= 1000 -> 8_000_000.0
            sisiTarget >= 700 -> 4_500_000.0
            else -> 2_500_000.0
        }
        val faktorFps = if (fps <= 31f) 1.0 else 1.0 + 0.5 * (Math.log(fps / 30.0) / Math.log(2.0))
        val dasarFps = dasar * faktorFps * m.koreksi
        // Tanpa batas ukuran: hasil tidak boleh lebih rendah dari video sumber (dikali 1,3 bila ada penajam).
        // Batas atasnya BPP_MAKS dan BPS_MAKS di rencanakan(), jadi file tidak menggembung tanpa manfaat.
        val (cw, ch) = ukuran(m, sisiTarget, false)
        val rasioPiksel = min(1.0, cw.toDouble() * ch / max(1.0, m.lebar.toDouble() * m.tinggi))
        val lantaiSumber = if (m.bpsSumber > 0.0) m.bpsSumber * (if (m.efekAktif) FAKTOR_EFEK else 1.0) * rasioPiksel else 0.0
        return max(dasarFps, lantaiSumber).coerceIn(BPS_MIN.toDouble(), BPS_MAKS.toDouble())
    }

    private fun fpsPilihan(m: Masukan, bps: (Float) -> Double, w: Int, h: Int): Float {
        val asli = if (m.fpsAsli > 0f) m.fpsAsli else 30f
        return when (m.modeFps) {
            FPS_ASLI -> asli
            FPS_30 -> min(asli, 30f)
            else -> {
                // Mode otomatis menjaga fps sumber sampai FPS_MAKS_OTOMATIS (120). Bila bit tidak cukup,
                // turun bertahap: 120 ke 60, lalu 60 ke 30.
                val target = min(asli, FPS_MAKS_OTOMATIS)
                if (target <= 30.5f) target
                else {
                    val bpp = bps(target) / (w.toDouble() * h * target)
                    if (bpp >= BPP_PERTAHANKAN_FPS) target
                    else if (target > 60.5f && bps(60f) / (w.toDouble() * h * 60f) >= BPP_PERTAHANKAN_FPS) 60f
                    else 30f
                }
            }
        }
    }

    /** Skor kebersihan dari bit per piksel saja (0..100). */
    private fun skorBpp(bpp: Float): Float {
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

    /** Kekuatan efek turun saat bit menipis; sumber berkualitas tinggi dapat memakai nilai netral. */
    fun kekuatan(bpp: Float): Float = ((bpp - 0.025f) / (0.085f - 0.025f)).coerceIn(0.35f, 1f)

    private fun kandidatOtomatis(pendek: Int): List<Int> =
        listOf(1080, 720, 540, 480, 360).map { min(it, pendek) }.distinct()

    fun rencanakan(m: Masukan): Rencana {
        val pendek = max(2, min(m.lebar, m.tinggi))
        val fpsAsli = if (m.fpsAsli > 0f) m.fpsAsli else 30f
        var sisi: Int
        var fpsOtomatisTerpilih: Float? = null
        var turun = false

        when (m.modeRes) {
            RES_720 -> sisi = 720
            RES_1080 -> sisi = 1080
            RES_ASLI -> sisi = min(pendek, 2160)
            RES_1440 -> sisi = 1440
            RES_2160 -> sisi = 2160
            RES_480 -> sisi = 480
            RES_360 -> sisi = 360
            else -> {
                // Pertahankan FPS lebih dahulu; resolusi diturunkan sebelum gerakan dikurangi.
                // Untuk 60 fps, gunakan ambang sedikit lebih longgar daripada 30 fps.
                val kandidat = kandidatOtomatis(pendek)
                val targetFps = when (m.modeFps) {
                    FPS_ASLI -> fpsAsli
                    FPS_30 -> min(fpsAsli, 30f)
                    else -> min(fpsAsli, FPS_MAKS_OTOMATIS)
                }
                val ambang = if (targetFps > 30.5f) BPP_PERTAHANKAN_FPS else BPP_TARGET
                var terpilih: Int? = null
                for (k in kandidat) {
                    val (cw, ch) = ukuran(m, k, bolehNaik = false)
                    val bpp = anggaranBps(m, k, targetFps) / (cw.toDouble() * ch * targetFps)
                    if (bpp >= ambang) { terpilih = k; break }
                }
                if (terpilih == null && m.modeFps == FPS_OTOMATIS && targetFps > 30.5f) {
                    // Turunkan cadence bertahap: 60 fps dahulu (bila target di atas 60), lalu 30 fps.
                    val tangga = if (targetFps > 60.5f) listOf(60f, 30f) else listOf(30f)
                    for (f in tangga) {
                        val ambangF = if (f > 30.5f) BPP_PERTAHANKAN_FPS else BPP_TARGET
                        for (k in kandidat) {
                            val (cw, ch) = ukuran(m, k, bolehNaik = false)
                            val bpp = anggaranBps(m, k, f) / (cw.toDouble() * ch * f)
                            if (bpp >= ambangF) { terpilih = k; fpsOtomatisTerpilih = f; break }
                        }
                        if (terpilih != null) break
                    }
                    // Bahkan bila 30 fps pun belum mencapai ambang, pilih resolusi terendah
                    // dan beri tahu pengguna melalui saran kualitas. Jangan berpura-pura fps tinggi aman.
                    if (terpilih == null) fpsOtomatisTerpilih = 30f
                }
                sisi = terpilih ?: kandidat.last()
                if (fpsOtomatisTerpilih == null && m.modeFps == FPS_OTOMATIS) fpsOtomatisTerpilih = targetFps
            }
        }

        // Mode ringan: maksimal 720p bila tidak dipilih manual, frame rate sumber dipertahankan.
        if (m.hemat && m.modeRes == RES_OTOMATIS) {
            sisi = min(pendek, SISI_RINGAN); turun = false
            if (m.modeFps == FPS_OTOMATIS) fpsOtomatisTerpilih = min(fpsAsli, FPS_MAKS_OTOMATIS)
        }
        val bolehNaik = m.modeRes != RES_OTOMATIS
        val (w, h) = ukuran(m, sisi, bolehNaik)
        val fps = fpsOtomatisTerpilih ?: fpsPilihan(m, { f -> anggaranBps(m, sisi, f) }, w, h)
        // Plafon 0,20 bpp, kecuali tanpa batas ukuran dan sumber sendiri sudah lebih tinggi:
        // lantai sumber menang (tetap dibatasi BPS_MAKS) supaya hasil tidak lebih rendah dari asli.
        val lantaiSumber = if (!m.hemat && m.batasMb <= 0 && m.bpsSumber > 0.0)
            min(m.bpsSumber * (if (m.efekAktif) FAKTOR_EFEK else 1.0) * min(1.0, w.toDouble() * h / max(1.0, m.lebar.toDouble() * m.tinggi)), BPS_MAKS.toDouble()) else 0.0
        val plafon = max(w.toDouble() * h * fps * BPP_MAKS, lantaiSumber)
        val bps = min(anggaranBps(m, sisi, fps), plafon).coerceAtLeast(BPS_MIN.toDouble())
        val bpp = (bps / (w.toDouble() * h * fps)).toFloat()
        // Tandai hanya bila target manual tak tercapai karena pembesaran dibatasi maksimal 2x.
        if (m.modeRes != RES_OTOMATIS && min(w, h) < sisi) turun = true
        val mb = (bps + if (m.adaSuara) BPS_SUARA else 0) * m.durasiS / 8 / 1048576
        val sk = skor(bpp, min(min(w, h), pendek))
        return Rencana(w, h, fps, bps.toInt(), bpp, sk, tingkat(sk), mb, kekuatan(bpp), turun)
    }

    /** Menjelaskan pilihan kualitas dan menyebutkan jika FPS perlu dikurangi. */
    fun saran(r: Rencana, m: Masukan): String {
        val dur = "%.0f".format(m.durasiS)
        val fpsNote = if (m.modeFps == FPS_OTOMATIS && m.fpsAsli > r.fps + 1f)
            " Gerakan sumber ${m.fpsAsli.toInt()} fps diturunkan ke ${r.fps.toInt()} fps karena bitrate tidak cukup pada resolusi minimum." else ""
        val dasar = when (r.tingkat) {
            Tingkat.SANGAT_BAGUS, Tingkat.BAGUS ->
                "Anggaran bit mendukung ${r.resolusi}p pada ${r.fps.toInt()} fps. WhatsApp tetap dapat mengompres ulang Status."
            Tingkat.CUKUP ->
                "Bit agak sempit untuk $dur detik. Kirim klip lebih pendek agar gambar lebih bersih."
            Tingkat.RENDAH ->
                "Bit terlalu sempit untuk ${r.resolusi}p pada ${r.fps.toInt()} fps; hasil dapat berbintik. Pilih klip lebih pendek atau resolusi lebih rendah."
        }
        return dasar + fpsNote
    }
}
