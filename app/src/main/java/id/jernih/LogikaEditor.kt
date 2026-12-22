package id.jernih

import kotlin.math.abs
import kotlin.math.max

/**
 * Logika murni editor video (tanpa Android) yang dipisahkan dari View dan pemutar supaya bisa diuji unit.
 * View dan MainActivity hanya menerapkan keputusan yang dihitung di sini.
 */
object LogikaEditor {
    /** Selisih posisi (ms) yang ditoleransi saat kedua pemutar berjalan. */
    const val BATAS_MAIN_MS = 160L
    /** Selisih posisi (ms) yang ditoleransi saat dijeda: lebih ketat supaya frame yang tampak sama. */
    const val BATAS_JEDA_MS = 80L

    /** Tindakan untuk pemutar asli: [mainkan], [jeda], dan [seekKe] (-1 bila tidak perlu seek). */
    class Keputusan(val mainkan: Boolean, val jeda: Boolean, val seekKe: Long)

    /**
     * Menyelaraskan pemutar asli terhadap pemutar hasil yang menjadi pemandu.
     * Bila hasil sedang berjalan dan siap: asli ikut berjalan dan di-seek bila selisih lebih dari [BATAS_MAIN_MS].
     * Selain itu (jeda, menyangga, atau selesai): asli dijeda, dan di-seek bila selisih lebih dari [BATAS_JEDA_MS]
     * kecuali hasil sudah selesai (supaya frame terakhir tidak ditarik mundur).
     */
    fun sinkronkan(posAsli: Long, posHasil: Long, hasilMain: Boolean, hasilSiap: Boolean, hasilUsai: Boolean, asliMain: Boolean): Keputusan {
        val selisih = abs(posAsli - posHasil)
        val berjalan = hasilMain && !hasilUsai
        return if (berjalan && hasilSiap) {
            Keputusan(mainkan = !asliMain, jeda = false, seekKe = if (selisih > BATAS_MAIN_MS) posHasil else -1L)
        } else {
            Keputusan(mainkan = false, jeda = asliMain, seekKe = if (!hasilUsai && selisih > BATAS_JEDA_MS) posHasil else -1L)
        }
    }

    enum class Zona { SEEK, GARIS, PUTAR }

    /**
     * Menentukan arti sentuhan: strip bawah mencari posisi (bila durasi diketahui), dekat garis menggeser garis
     * (hanya di atas strip), selain itu memutar atau menjeda.
     */
    fun zona(x: Float, y: Float, xGaris: Float, atasVideo: Float, awalSeek: Float, adaVideo: Boolean, adaDurasi: Boolean, jarakGaris: Float): Zona = when {
        adaDurasi && y >= awalSeek -> Zona.SEEK
        adaVideo && abs(x - xGaris) < jarakGaris && y >= atasVideo && y < awalSeek -> Zona.GARIS
        else -> Zona.PUTAR
    }

    /** Ukuran video di dalam kartu (rasio sebenarnya, ditengahkan). Pasangan (0, 0) bila ada ukuran yang tidak valid. */
    fun kotakVideo(lebarKartu: Int, tinggiKartu: Int, vW: Int, vH: Int): Pair<Int, Int> {
        if (lebarKartu <= 0 || tinggiKartu <= 0 || vW <= 0 || vH <= 0) return Pair(0, 0)
        // Aritmetika bilangan bulat: tidak terkena pembulatan float (mis. 368,99997 menjadi 368).
        var tw = lebarKartu
        var th = (lebarKartu.toLong() * vH / vW).toInt()
        if (th > tinggiKartu) { th = tinggiKartu; tw = (tinggiKartu.toLong() * vW / vH).toInt() }
        return Pair(tw, th)
    }

    /** Hasil tata chip: posisi kiri dan baris tiap chip (px) dan tinggi total. */
    class TataChip(val kiri: FloatArray, val baris: FloatArray, val tinggiTotal: Float)

    /**
     * Menata chip dari kiri ke kanan. Dengan [bungkus], chip yang tidak muat turun ke baris berikutnya
     * (chip pertama di sebuah baris selalu ditaruh walau lebih lebar dari ruang yang ada).
     */
    fun susunChip(lebar: FloatArray, lebarMaks: Float, celah: Float, tinggiChip: Float, bungkus: Boolean, tepi: Float): TataChip {
        val kiri = FloatArray(lebar.size); val baris = FloatArray(lebar.size)
        var x = tepi; var y = 0f
        for (i in lebar.indices) {
            if (bungkus && x > tepi && x + lebar[i] > lebarMaks - tepi) { x = tepi; y += tinggiChip }
            kiri[i] = x; baris[i] = y; x += lebar[i] + celah
        }
        return TataChip(kiri, baris, if (lebar.isEmpty()) 0f else y + tinggiChip)
    }

    /** Pecahan 0..1 dari sentuhan horizontal pada seekbar yang dibatasi margin [tepi] di kedua sisi. */
    fun pecahanSeek(x: Float, lebarView: Float, tepi: Float): Float = ((x - tepi) / max(1f, lebarView - 2 * tepi)).coerceIn(0f, 1f)

    /** Menggeser garis: posisi sentuhan menjadi pecahan 0..1 dari lebar video, dijepit supaya gagang tidak keluar kotak. */
    fun posisiGaris(x: Float, kiriVideo: Float, lebarVideo: Float): Float =
        if (lebarVideo <= 0f) 0.5f else ((x - kiriVideo) / lebarVideo).coerceIn(0.03f, 0.97f)
}
