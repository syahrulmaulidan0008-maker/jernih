package id.jernih

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.os.StatFs
import android.provider.Settings
import androidx.core.content.FileProvider
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.util.zip.ZipFile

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
    /** Membaca "build 55" dari judul rilis. Rilis lama tanpa nomor build dianggap lebih lama. */
    fun nomorBuild(judul: String): Long? = Regex("""build (\d+)""").find(judul)?.groupValues?.get(1)?.toLongOrNull()

    fun adaYangBaru(buildRilis: Long?, buildTerpasang: Long): Boolean = buildRilis != null && buildRilis > buildTerpasang

    @Suppress("DEPRECATION")
    private fun buildTerpasang(ctx: Context): Long = try {
        val i = ctx.packageManager.getPackageInfo(ctx.packageName, 0)
        if (Build.VERSION.SDK_INT >= 28) i.longVersionCode else i.versionCode.toLong()
    } catch (e: Throwable) { 0L }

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
            // Urutan rilis ditentukan nomor build, bukan angka versi (angka versi pernah diturunkan).
            if (!adaYangBaru(nomorBuild(teks), buildTerpasang(ctx))) return Hasil.Terbaru
            val aset = json.getJSONArray("assets")
            val nama = namaApk()
            var url = ""
            var ukuran = 0L
            for (i in 0 until aset.length()) {
                val a = aset.getJSONObject(i)
                if (a.optString("name") == nama) { url = a.optString("browser_download_url"); ukuran = a.optLong("size") }
            }
            if (url.isEmpty()) return Hasil.Gagal("File $nama tidak ada di rilis $versi.")
            Hasil.Ada(versi, json.optString("body").substringBefore("SHA-256").trim().take(600), url, ukuran)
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

    /** Hasil pemeriksaan sebuah berkas APK terhadap aplikasi yang terpasang dan HP ini. */
    class InfoApk(
        val dapatDibaca: Boolean,
        val namaPaket: String,
        val versi: String,
        val kode: Long,
        val ukuran: Long,
        val sha256: String,
        /** null bila tanda tangan salah satu pihak tidak bisa dibaca atau aplikasi belum terpasang. */
        val tandaTanganSama: Boolean?,
        val paketTerpasang: Boolean,
        val versiTerpasang: String,
        val kodeTerpasang: Long,
        val abiApk: List<String>,
        val abiHp: List<String>,
        val ruangKosong: Long
    )

    /** Kesimpulan berbahasa Indonesia dari pemeriksaan: apa yang salah dan apa yang sebaiknya dilakukan. */
    fun kesimpulan(i: InfoApk, namaPaketSendiri: String): List<String> {
        val out = ArrayList<String>()
        if (!i.dapatDibaca) {
            out.add("Berkas ini tidak bisa dibaca sebagai APK: kemungkinan rusak atau terpotong saat dikirim. Unduh atau kirim ulang berkasnya.")
            return out
        }
        if (i.namaPaket != namaPaketSendiri) out.add("Ini bukan APK Pixora (paket ${i.namaPaket}).")
        if (i.paketTerpasang && i.tandaTanganSama == false) {
            out.add("Tanda tangan BERBEDA dengan Pixora yang terpasang, jadi tidak bisa menimpanya. Hapus Pixora terlebih dahulu lalu pasang ulang (data aplikasi ikut hilang).")
        }
        if (i.paketTerpasang && i.kode < i.kodeTerpasang) {
            out.add("Versi APK (${i.versi}) lebih lama dari yang terpasang (${i.versiTerpasang}); Android menolak penurunan versi.")
        }
        if (i.abiApk.isNotEmpty() && i.abiApk.none { it in i.abiHp }) {
            out.add("APK ini berisi arsitektur ${i.abiApk.joinToString()}, sedangkan HP mendukung ${i.abiHp.joinToString()}. Pakai APK universal.")
        }
        val butuh = i.ukuran * 5
        if (i.ruangKosong in 1 until butuh) {
            out.add("Ruang penyimpanan kosong tinggal ${i.ruangKosong / 1048576} MB; pemasangan butuh sekitar ${butuh / 1048576} MB. Kosongkan penyimpanan.")
        }
        if (out.isEmpty()) out.add("Berkas tampak sehat dan cocok untuk HP ini. Ketuk Pasang untuk memasang dan melihat kode galat asli bila gagal.")
        return out
    }

    private fun hex(b: ByteArray) = MessageDigest.getInstance("SHA-256").digest(b).joinToString("") { "%02x".format(it) }

    @Suppress("DEPRECATION")
    private fun sertifikat(p: android.content.pm.PackageInfo): Set<String>? = try {
        val daftar = if (Build.VERSION.SDK_INT >= 28) p.signingInfo?.apkContentsSigners else p.signatures
        daftar?.map { hex(it.toByteArray()) }?.toSet()?.takeIf { it.isNotEmpty() }
    } catch (e: Throwable) { null }

    @Suppress("DEPRECATION")
    fun periksaApk(ctx: Context, apk: File): InfoApk {
        val pm = ctx.packageManager
        val bendera = if (Build.VERSION.SDK_INT >= 28) PackageManager.GET_SIGNING_CERTIFICATES else PackageManager.GET_SIGNATURES
        val sha = try { PemasangApk.sha256(apk) } catch (e: Throwable) { "" }
        val abiHp = Build.SUPPORTED_ABIS.toList()
        val ruang = try { StatFs(Environment.getDataDirectory().path).availableBytes } catch (e: Throwable) { 0L }
        val baru = try { pm.getPackageArchiveInfo(apk.absolutePath, bendera) } catch (e: Throwable) { null }
        val abiApk = try {
            ZipFile(apk).use { z -> z.entries().asSequence().map { it.name }.filter { it.startsWith("lib/") && it.count { c -> c == '/' } >= 2 }.map { it.split("/")[1] }.toSortedSet().toList() }
        } catch (e: Throwable) { emptyList() }
        if (baru == null) return InfoApk(false, "", "", 0L, apk.length(), sha, null, false, "", 0L, abiApk, abiHp, ruang)
        val lama = try { pm.getPackageInfo(baru.packageName, bendera) } catch (e: Throwable) { null }
        val kodeBaru = if (Build.VERSION.SDK_INT >= 28) baru.longVersionCode else baru.versionCode.toLong()
        val kodeLama = if (lama == null) 0L else if (Build.VERSION.SDK_INT >= 28) lama.longVersionCode else lama.versionCode.toLong()
        val a = sertifikat(baru)
        val b = lama?.let { sertifikat(it) }
        return InfoApk(true, baru.packageName, baru.versionName ?: "?", kodeBaru, apk.length(), sha,
            if (a != null && b != null) a == b else null, lama != null, lama?.versionName ?: "", kodeLama, abiApk, abiHp, ruang)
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
