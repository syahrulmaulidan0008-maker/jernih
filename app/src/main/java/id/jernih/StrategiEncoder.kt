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
        // Fallback tetap memakai bitrate rencana dan resolusi 720p supaya video tidak jatuh ke 360p
        // yang membuat hasil pucat dan hanya sekitar 1 MB. Hanya jalur encoder dan mode bitrate yang berganti.
        Profil(1, 720, 30, Jalur.SOFTWARE_SAJA, ModeBitrate.VBR, true),
        Profil(2, 720, 30, Jalur.SOFTWARE_SAJA, ModeBitrate.CBR, true),
        Profil(3, 720, 30, Jalur.DEFAULT, ModeBitrate.CBR, true),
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
