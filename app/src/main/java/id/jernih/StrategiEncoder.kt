package id.jernih

/**
 * Strategi ekspor berurutan. Aturan murni Kotlin supaya urutan fallback dapat diuji tanpa
 * Android/MediaCodec. Fallback tidak pernah mengubah pilihan yang sedang ditampilkan di UI.
 */
internal object StrategiEncoder {
    enum class Jalur { DEFAULT, SOFTWARE_SAJA }
    enum class ModeBitrate { VBR, CBR }

    data class Profil(
        val tahap: Int,
        val batasSisiPendek: Int?,
        val batasFps: Int?,
        val jalur: Jalur,
        val modeBitrate: ModeBitrate,
        val gunakanBitrateRencana: Boolean
    )

    private val profil = listOf(
        Profil(0, null, null, Jalur.DEFAULT, ModeBitrate.VBR, true),
        // Tahap 1: encoder hardware yang sama tetapi 30 fps, supaya resolusi 1080p tetap terjaga bila 60 fps gagal.
        // Tahap 2-3: encoder software 720p/30 dengan bitrate rencana (dibatasi 12 Mbps di tahap software).
        Profil(1, 1080, 30, Jalur.DEFAULT, ModeBitrate.VBR, true),
        Profil(2, 720, 30, Jalur.SOFTWARE_SAJA, ModeBitrate.VBR, true),
        Profil(3, 720, 30, Jalur.SOFTWARE_SAJA, ModeBitrate.CBR, true),
        // Upaya terakhir: bitrate bawaan codec (beberapa encoder vendor menolak bitrate kustom).
        Profil(4, 480, 30, Jalur.DEFAULT, ModeBitrate.VBR, false)
    )

    fun untukTahap(tahap: Int): Profil? = profil.getOrNull(tahap)

    /** Fallback hanya menurunkan sisi pendek; sumber yang lebih kecil tidak pernah di-upscale. */
    fun modeResolusiEfektif(profil: Profil, sisiSumber: Int): Int =
        profil.batasSisiPendek?.let { batas ->
            if (sisiSumber > batas) {
                when {
                    batas >= 1080 -> Perencana.RES_1080
                    batas >= 720 -> Perencana.RES_720
                    batas >= 480 -> Perencana.RES_480
                    else -> Perencana.RES_360
                }
            } else Perencana.RES_OTOMATIS
        } ?: Perencana.RES_OTOMATIS

    fun modeFpsEfektif(profil: Profil, pilihanPengguna: Int): Int =
        if (profil.batasFps != null) Perencana.FPS_30 else pilihanPengguna
}
