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
        val gunakanBitrateRencana: Boolean,
        /** True bila tahap ini memakai efek bawaan Media3 saja, tanpa shader kustom Pixora (hanya dipakai mode Maksimal). */
        val tanpaShader: Boolean = false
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

    /**
     * Mode Maksimal: fps dan resolusi sumber TIDAK pernah diturunkan. Hanya jalur encoder yang berganti:
     * hardware VBR, software VBR, software CBR, lalu hardware VBR tanpa shader Pixora.
     * Setelah tahap 3 gagal, pemanggil menyalin video asli apa adanya (tahap 4, bukan profil encoder).
     */
    private val profilMaksimal = listOf(
        Profil(0, null, null, Jalur.DEFAULT, ModeBitrate.VBR, true),
        Profil(1, null, null, Jalur.SOFTWARE_SAJA, ModeBitrate.VBR, true),
        Profil(2, null, null, Jalur.SOFTWARE_SAJA, ModeBitrate.CBR, true),
        Profil(3, null, null, Jalur.DEFAULT, ModeBitrate.VBR, true, tanpaShader = true)
    )

    /** Memori encoder hardware habis: tahap 1 (mode Standar) masih hardware, jadi langsung ke software. */
    fun tahapBerikut(tahap: Int, maksimal: Boolean, galat: String): Int =
        if (!maksimal && tahap == 0 && ("NO_MEMORY" in galat || "0xfffffff4" in galat)) 2 else tahap + 1

    fun untukTahap(tahap: Int, maksimal: Boolean = false): Profil? =
        (if (maksimal) profilMaksimal else profil).getOrNull(tahap)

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
