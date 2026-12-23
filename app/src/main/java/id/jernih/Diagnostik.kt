package id.jernih

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.media.MediaCodecInfo
import android.media.MediaCodecList
import android.os.Build
import android.os.Environment
import android.os.StatFs
import androidx.core.content.FileProvider
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Laporan diagnostik satu ketukan: perangkat, kemampuan dan batas codec, galat ekspor terakhir, dan log proses Pixora.
 * Dibuat supaya penyebab kegagalan encoder terbaca dari fakta HP, bukan ditebak.
 */
object Diagnostik {
    private val MIME = arrayOf("video/avc", "video/hevc")

    /** Memotong teks panjang tetapi menyisakan bagian akhirnya, karena galat terbaru ada di ujung. */
    fun potongAkhir(teks: String, maks: Int): String =
        if (teks.length <= maks) teks else "...(dipotong)...\n" + teks.takeLast(maks)

    private fun mb(b: Long) = b / 1048576

    fun perangkat(ctx: Context): String {
        val am = ctx.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val mi = ActivityManager.MemoryInfo().also { am.getMemoryInfo(it) }
        val soc = if (Build.VERSION.SDK_INT >= 31) "${Build.SOC_MANUFACTURER} ${Build.SOC_MODEL}" else Build.HARDWARE
        val versi = try { ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName } catch (e: Throwable) { "?" }
        val ruang = try { StatFs(Environment.getDataDirectory().path).availableBytes } catch (e: Throwable) { 0L }
        return "Pixora $versi\n" +
            "Perangkat: ${Build.MANUFACTURER} ${Build.MODEL} (${Build.DEVICE}), SoC: $soc, board ${Build.BOARD}\n" +
            "Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT}), ABI ${Build.SUPPORTED_ABIS.joinToString()}\n" +
            "RAM total ${mb(mi.totalMem)} MB, kosong ${mb(mi.availMem)} MB, memori rendah: ${mi.lowMemory}\n" +
            "Ruang data kosong ${mb(ruang)} MB"
    }

    fun codec(): String {
        val daftar = try { MediaCodecList(MediaCodecList.REGULAR_CODECS).codecInfos } catch (e: Throwable) {
            return "Daftar codec tidak terbaca: ${e.message}"
        }
        val sb = StringBuilder()
        for (info in daftar.sortedWith(compareBy<MediaCodecInfo>({ !it.isEncoder }, { it.name }))) {
            for (mime in info.supportedTypes) {
                if (MIME.none { it.equals(mime, true) }) continue
                val keras = if (Build.VERSION.SDK_INT >= 29) info.isHardwareAccelerated
                else !(info.name.startsWith("OMX.google.") || info.name.startsWith("c2.android."))
                sb.append(if (info.isEncoder) "ENC " else "DEC ").append(info.name).append(' ').append(mime)
                    .append(if (keras) " HW" else " SW")
                try {
                    val caps = info.getCapabilitiesForType(mime)
                    if (Build.VERSION.SDK_INT >= 23) sb.append(" maks-instans=").append(caps.maxSupportedInstances)
                    val vc = caps.videoCapabilities
                    if (vc != null) {
                        sb.append(" bitrate=").append(vc.bitrateRange)
                        for ((w, h) in listOf(1920 to 1080, 1280 to 720, 3840 to 2160)) {
                            val teks = try {
                                if (vc.isSizeSupported(w, h)) "${w}x$h:${vc.getSupportedFrameRatesFor(w, h).upper.toInt()}fps" else "${w}x$h:tidak"
                            } catch (e: Throwable) { "${w}x$h:?" }
                            sb.append(' ').append(teks)
                        }
                        if (Build.VERSION.SDK_INT >= 29) {
                            val titik = vc.supportedPerformancePoints
                            if (!titik.isNullOrEmpty()) sb.append(" titik-kinerja=").append(titik.joinToString(";") { it.toString() })
                        }
                    }
                } catch (e: Throwable) {
                    sb.append(" (kemampuan tidak terbaca: ${e.message})")
                }
                sb.append('\n')
            }
        }
        return sb.toString().ifBlank { "Tidak ada codec H.264 atau H.265." }
    }

    /** Log milik proses Pixora sendiri (tanpa izin khusus), disaring ke baris yang relevan dengan codec. */
    fun logcat(maks: Int = 250): String = try {
        val p = Runtime.getRuntime().exec(arrayOf("logcat", "-d", "-t", "3000", "--pid=${android.os.Process.myPid()}"))
        val baris = p.inputStream.bufferedReader().readLines()
        try { p.destroy() } catch (e: Throwable) { }
        val cocok = Regex("PixoraExport|MediaCodec|Transformer|ExoPlayer|Codec2|CCodec|OMX|ACodec|Exception|FATAL|AndroidRuntime|NO_MEMORY")
        baris.filter { cocok.containsMatchIn(it) }.takeLast(maks).joinToString("\n").ifBlank { "(tidak ada baris log yang relevan)" }
    } catch (e: Throwable) {
        "logcat tidak tersedia: ${e.message}"
    }

    fun laporan(ctx: Context, detailGalat: String?): String {
        val waktu = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date())
        return "=== LAPORAN DIAGNOSTIK PIXORA ===\nWaktu: $waktu\n\n[PERANGKAT]\n${perangkat(ctx)}\n\n[CODEC]\n${codec()}\n" +
            "[GALAT EKSPOR TERAKHIR]\n${potongAkhir(detailGalat ?: "(belum ada galat tercatat)", 12000)}\n\n" +
            "[LOG PROSES PIXORA]\n${logcat()}\n"
    }

    /** Menyimpan laporan sebagai berkas teks lalu membuka menu bagikan (mis. ke WhatsApp atau obrolan ini). */
    fun bagikan(ctx: Context, teks: String) {
        val dir = File(ctx.cacheDir, "laporan").apply { mkdirs(); listFiles()?.forEach { it.delete() } }
        val f = File(dir, "pixora_laporan_${SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())}.txt")
        f.writeText(teks)
        val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.fileprovider", f)
        val i = Intent(Intent.ACTION_SEND).setType("text/plain")
            .putExtra(Intent.EXTRA_STREAM, uri)
            .putExtra(Intent.EXTRA_SUBJECT, "Laporan diagnostik Pixora")
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        ctx.startActivity(Intent.createChooser(i, "Bagikan laporan").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}
