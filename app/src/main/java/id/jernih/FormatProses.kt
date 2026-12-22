package id.jernih

/** Pemformatan teks proses dan pemutar yang murni (tanpa Android) supaya bisa diuji unit. */
object FormatProses {
    /** Waktu putar "m:dd" dari milidetik. Nilai negatif dianggap 0. */
    fun waktu(ms: Long): String {
        val d = (ms.coerceAtLeast(0L) / 1000).toInt()
        return "%d:%02d".format(d / 60, d % 60)
    }

    /**
     * Perkiraan sisa waktu dari lama proses dan persen selesai. Kosong bila persen belum cukup untuk
     * memperkirakan (di bawah 3%) atau sudah hampir selesai (di atas 98%).
     */
    fun sisa(lamaMs: Long, persen: Int): String {
        if (persen !in 3..98 || lamaMs <= 0L) return ""
        val detik = (lamaMs * (100 - persen) / persen / 1000).toInt()
        return if (detik < 60) "Sisa sekitar $detik detik" else "Sisa sekitar ${detik / 60} menit ${detik % 60} detik"
    }

    /** Keterangan tahap yang jujur: tidak menyebut penjernih bila tidak ada efek yang aktif. */
    fun tahap(persen: Int, adaEfek: Boolean): String = when {
        persen <= 0 -> "Menyiapkan encoder..."
        persen >= 97 -> "Menyelesaikan dan memeriksa file..."
        adaEfek -> "Menerapkan penjernih pada setiap frame video."
        else -> "Mengompres ulang video."
    }
}
