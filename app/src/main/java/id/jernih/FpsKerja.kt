package id.jernih

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadataRetriever
import android.net.Uri
import kotlin.math.max

/**
 * Keadaan pekerjaan Naikkan FPS yang hidup di luar layar. Pekerjaannya dijalankan [FpsService],
 * sehingga tetap berjalan saat pengguna pindah tab atau keluar dari aplikasi. Layar hanya membaca
 * keadaan ini dan menggambar ulang lewat [pendengar].
 */
object FpsKerja {
    enum class Tahap { KOSONG, JALAN, SELESAI, GAGAL }

    class Hasil(
        val nama: String,
        val uriGaleri: Uri,
        val sasaranFps: Int,
        val ringkas: String,
        val peringatan: List<String>,
        val cek: FpsBaca.Info?
    )

    @Volatile var tahap = Tahap.KOSONG
    @Volatile var persen = 0f
    @Volatile var teks = ""
    @Volatile var namaSumber = ""
    @Volatile var thumb: Bitmap? = null
    @Volatile var hasil: Hasil? = null
    @Volatile var pesanGagal = ""
    @Volatile var detailGagal = ""
    @Volatile var batal = false
    @Volatile var pendengar: (() -> Unit)? = null

    val aktif: Boolean get() = tahap == Tahap.JALAN

    private fun beri() { pendengar?.invoke() }

    fun mulai(nama: String, gambar: Bitmap?) {
        tahap = Tahap.JALAN; persen = 0f; teks = "Menyiapkan video..."; namaSumber = nama; thumb = gambar
        hasil = null; pesanGagal = ""; detailGagal = ""; batal = false
        beri()
    }

    fun perbarui(p: Float, t: String) { persen = max(persen, p.coerceIn(0f, 1f)); teks = t; beri() }

    fun selesai(h: Hasil) { tahap = Tahap.SELESAI; persen = 1f; hasil = h; teks = "Selesai"; beri() }

    fun gagal(pesan: String, detail: String) { tahap = Tahap.GAGAL; pesanGagal = pesan; detailGagal = detail; beri() }

    fun bersihkan() {
        tahap = Tahap.KOSONG; persen = 0f; teks = ""; hasil = null; pesanGagal = ""; detailGagal = ""; thumb = null; batal = false
        beri()
    }

    /** Satu bingkai dari video sebagai gambar kecil (sisi terpanjang maksimal [maks]); null bila gagal. */
    fun ambilThumb(ctx: Context, uri: Uri, maks: Int = 480): Bitmap? {
        val m = MediaMetadataRetriever()
        return try {
            m.setDataSource(ctx, uri)
            val b = m.getFrameAtTime(0, MediaMetadataRetriever.OPTION_CLOSEST_SYNC) ?: return null
            val besar = max(b.width, b.height)
            if (besar <= maks) b else {
                val f = maks.toFloat() / besar
                Bitmap.createScaledBitmap(b, max(1, (b.width * f).toInt()), max(1, (b.height * f).toInt()), true)
            }
        } catch (e: Throwable) {
            null
        } finally {
            try { m.release() } catch (e: Throwable) { }
        }
    }
}
