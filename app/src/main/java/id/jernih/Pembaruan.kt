package id.jernih

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.core.content.FileProvider
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/**
 * Pembaruan di dalam aplikasi: cek rilis terbaru di GitHub, unduh APK sesuai arsitektur HP,
 * cocokkan tanda tangan dengan aplikasi terpasang, lalu buka pemasang Android.
 * Memasang di atas versi lama (tanpa hapus aplikasi) hanya bisa bila tanda tangan APK sama.
 */
object Pembaruan {
    /** Repositori sumber rilis. Harus publik agar aplikasi bisa membaca rilisnya tanpa token. */
    const val REPO = "syahrulmaulidan0008-maker/jernih"

    sealed class Hasil {
        object Terbaru : Hasil()
        class Ada(val versi: String, val catatan: String, val url: String, val ukuran: Long) : Hasil()
        class Gagal(val pesan: String) : Hasil()
    }

    fun versiTerpasang(ctx: Context): String = try {
        ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName ?: "0"
    } catch (e: Throwable) { "0" }

    /** Membandingkan nomor versi per angka. Negatif bila a lebih lama dari b. */
    fun bandingkan(a: String, b: String): Int {
        val x = a.split(".").map { it.toIntOrNull() ?: 0 }
        val y = b.split(".").map { it.toIntOrNull() ?: 0 }
        for (i in 0 until maxOf(x.size, y.size)) {
            val c = x.getOrElse(i) { 0 }.compareTo(y.getOrElse(i) { 0 })
            if (c != 0) return c
        }
        return 0
    }

    /** Nama berkas APK di rilis yang cocok dengan arsitektur HP. */
    fun namaApk(abi: String = Build.SUPPORTED_ABIS.firstOrNull().orEmpty()): String = when (abi) {
        "arm64-v8a" -> "Pixora-arm64.apk"
        "armeabi-v7a" -> "Pixora-arm32.apk"
        else -> "Pixora-universal.apk"
    }

    fun cek(ctx: Context): Hasil {
        val k = URL("https://api.github.com/repos/$REPO/releases/latest").openConnection() as HttpURLConnection
        k.connectTimeout = 12_000
        k.readTimeout = 12_000
        k.setRequestProperty("Accept", "application/vnd.github+json")
        k.setRequestProperty("User-Agent", "Pixora-Updater")
        return try {
            val kode = k.responseCode
            if (kode == 404) return Hasil.Gagal("Info pembaruan belum bisa dibuka. Hubungi admin.")
            if (kode != 200) return Hasil.Gagal("Server pembaruan membalas kode $kode. Coba lagi nanti.")
            val json = JSONObject(k.inputStream.bufferedReader().use { it.readText() })
            val teks = json.optString("name") + " " + json.optString("tag_name")
            val versi = Regex("""\d+\.\d+\.\d+""").find(teks)?.value
                ?: return Hasil.Gagal("Nomor versi rilis tidak terbaca.")
            if (bandingkan(versi, versiTerpasang(ctx)) <= 0) return Hasil.Terbaru
            val aset = json.getJSONArray("assets")
            val nama = namaApk()
            var url = ""
            var ukuran = 0L
            for (i in 0 until aset.length()) {
                val a = aset.getJSONObject(i)
                if (a.optString("name") == nama) { url = a.optString("browser_download_url"); ukuran = a.optLong("size") }
            }
            if (url.isEmpty()) return Hasil.Gagal("File $nama tidak ada di rilis $versi.")
            Hasil.Ada(versi, json.optString("body").trim().take(600), url, ukuran)
        } catch (e: Throwable) {
            Hasil.Gagal("Tidak bisa terhubung: ${e.message ?: e.javaClass.simpleName}")
        } finally {
            k.disconnect()
        }
    }

    /** Mengunduh APK ke cache aplikasi dan memeriksa ukurannya. Dipanggil dari thread latar. */
    fun unduh(ctx: Context, h: Hasil.Ada, kemajuan: (Int) -> Unit): File {
        val dir = File(ctx.cacheDir, "pembaruan")
        dir.mkdirs()
        dir.listFiles()?.forEach { it.delete() }
        val tujuan = File(dir, "Pixora-${h.versi}.apk")
        val tmp = File(dir, "unduhan.tmp")
        val k = URL(h.url).openConnection() as HttpURLConnection
        k.connectTimeout = 15_000
        k.readTimeout = 30_000
        k.instanceFollowRedirects = true
        k.setRequestProperty("User-Agent", "Pixora-Updater")
        try {
            if (k.responseCode != 200) throw IOException("Server mengirim kode ${k.responseCode}")
            val total = if (k.contentLengthLong > 0) k.contentLengthLong else h.ukuran
            k.inputStream.use { masuk ->
                tmp.outputStream().use { keluar ->
                    val buf = ByteArray(64 * 1024)
                    var baca = 0L
                    var terakhir = -1
                    while (true) {
                        val n = masuk.read(buf)
                        if (n < 0) break
                        keluar.write(buf, 0, n)
                        baca += n
                        if (total > 0) {
                            val p = (baca * 100 / total).toInt()
                            if (p != terakhir) { terakhir = p; kemajuan(p) }
                        }
                    }
                }
            }
            if (h.ukuran > 0 && tmp.length() != h.ukuran) {
                throw IOException("Ukuran unduhan tidak cocok (${tmp.length()} dari ${h.ukuran} byte)")
            }
            if (!tmp.renameTo(tujuan)) throw IOException("Gagal menyimpan file unduhan")
            return tujuan
        } finally {
            k.disconnect()
            if (tmp.exists()) tmp.delete()
        }
    }

    /** True bila tanda tangan APK baru sama dengan aplikasi terpasang (syarat memasang tanpa hapus). */
    fun cocokTandatangan(ctx: Context, apk: File): Boolean {
        if (Build.VERSION.SDK_INT < 28) return true
        return try {
            val pm = ctx.packageManager
            val baru = pm.getPackageArchiveInfo(apk.absolutePath, PackageManager.GET_SIGNING_CERTIFICATES)?.signingInfo
                ?: return false
            val lama = pm.getPackageInfo(ctx.packageName, PackageManager.GET_SIGNING_CERTIFICATES).signingInfo
                ?: return false
            val a = baru.apkContentsSigners.map { it.toCharsString() }.toSet()
            val b = lama.apkContentsSigners.map { it.toCharsString() }.toSet()
            a.isNotEmpty() && a == b
        } catch (e: Throwable) {
            true // tidak bisa memastikan: biarkan pemasang Android yang memutuskan
        }
    }

    fun izinPasang(ctx: Context): Boolean =
        Build.VERSION.SDK_INT < 26 || ctx.packageManager.canRequestPackageInstalls()

    fun bukaPengaturanIzin(ctx: Context) {
        val i = Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${ctx.packageName}"))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        ctx.startActivity(i)
    }

    fun pasang(ctx: Context, apk: File) {
        val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.fileprovider", apk)
        val i = Intent(Intent.ACTION_VIEW)
            .setDataAndType(uri, "application/vnd.android.package-archive")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        ctx.startActivity(i)
    }
}
