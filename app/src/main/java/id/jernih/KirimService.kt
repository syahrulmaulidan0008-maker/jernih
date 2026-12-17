package id.jernih

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import android.net.TrafficStats
import android.os.Build
import android.os.IBinder
import android.net.wifi.WifiManager
import android.os.PowerManager
import android.os.Process
import android.os.VibrationEffect
import android.os.Vibrator
import java.io.ByteArrayOutputStream
import java.io.File
import kotlin.concurrent.thread
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import wa.Wa

/** Keadaan pengiriman yang bisa dilihat aplikasi saat dibuka kembali. */
object Kirim {
    @Volatile var aktif = false
    @Volatile var persen = 0
    @Volatile var teks = ""
    @Volatile var selesai: Boolean? = null
    @Volatile var pesanAkhir = ""
    @Volatile var pendengar: (() -> Unit)? = null
    fun mulai() { aktif = true; persen = 0; teks = "Menyiapkan file..."; selesai = null; pesanAkhir = ""; pendengar?.invoke() }
    fun perbarui(p: Int, t: String) { if (p >= persen) persen = p; teks = t; pendengar?.invoke() }
    fun akhir(ok: Boolean, pesan: String) { aktif = false; selesai = ok; pesanAkhir = pesan; pendengar?.invoke() }
}

fun pesanGalat(e: Throwable): String {
    val m = e.message ?: e.toString()
    val l = m.lowercase()
    val isi = when {
        e is OutOfMemoryError || "outofmemory" in l -> "Memori HP tidak cukup untuk file sebesar ini. Pilih batas ukuran lebih kecil lalu jernihkan lagi."
        "tidak ada penerima" in l -> "Tidak ada kontak penerima. Buka WhatsApp di HP, periksa izin kontak dan privasi status, lalu tautkan ulang."
        "tidak bisa diverifikasi" in l || "unduhan" in l -> "Unggahan ke WhatsApp tidak bisa diverifikasi, jadi status tidak dikirim supaya tidak muncul merah. Coba lagi."
        "413" in l || "too large" in l || "entity" in l -> "File terlalu besar untuk Status. Pilih batas ukuran yang lebih kecil."
        "timeout" in l || "deadline" in l || "timed out" in l -> "Koneksi lambat atau terputus saat mengunggah. Coba lagi dengan koneksi yang lebih baik."
        "resolve" in l || "no such host" in l || "network" in l || "connection" in l -> "Tidak ada koneksi internet yang stabil."
        "belum tersambung" in l || "not logged" in l -> "WhatsApp belum tersambung. Tunggu sebentar lalu coba lagi, atau tautkan ulang."
        else -> "Gagal mengirim ke Status."
    }
    return "$isi\nKode: ${m.take(120)}"
}

/** Mengirim status di latar belakang supaya pengguna boleh keluar dari aplikasi. */
class KirimService : Service() {
    private lateinit var nm: NotificationManager

    override fun onBind(i: Intent?): IBinder? = null

    @Suppress("DEPRECATION")
    private fun builder(saluran: String): Notification.Builder =
        if (Build.VERSION.SDK_INT >= 26) Notification.Builder(this, saluran) else Notification.Builder(this)

    private fun buka(): PendingIntent = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)

    private fun notifProgres(p: Int, t: String): Notification =
        builder("kirim").setContentTitle("Mengirim status $p%").setContentText(t)
            .setSmallIcon(android.R.drawable.stat_sys_upload).setOngoing(true).setOnlyAlertOnce(true)
            .setProgress(100, p, false).setContentIntent(buka()).build()

    private fun notifHasil(ok: Boolean, t: String): Notification =
        builder("hasil").setContentTitle(if (ok) "Status terkirim" else "Status gagal dikirim").setContentText(t.lines().first())
            .setStyle(Notification.BigTextStyle().bigText(t))
            .setSmallIcon(if (ok) android.R.drawable.stat_sys_upload_done else android.R.drawable.stat_notify_error)
            .setAutoCancel(true).setContentIntent(buka()).build()

    @Suppress("DEPRECATION")
    private fun getar(ok: Boolean) {
        try {
            val v = getSystemService(VIBRATOR_SERVICE) as Vibrator
            val pola = if (ok) longArrayOf(0, 70, 90, 70) else longArrayOf(0, 350)
            if (Build.VERSION.SDK_INT >= 26) v.vibrate(VibrationEffect.createWaveform(pola, -1)) else v.vibrate(pola, -1)
        } catch (e: Exception) {}
    }

    override fun onStartCommand(i: Intent?, flags: Int, startId: Int): Int {
        val path = i?.getStringExtra("path")
        if (i == null || path == null) { stopSelf(); return START_NOT_STICKY }
        nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= 26) {
            nm.createNotificationChannel(NotificationChannel("kirim", "Pengiriman status", NotificationManager.IMPORTANCE_LOW))
            nm.createNotificationChannel(NotificationChannel("hasil", "Hasil pengiriman", NotificationManager.IMPORTANCE_DEFAULT))
        }
        val n0 = notifProgres(0, "Menyiapkan file...")
        if (Build.VERSION.SDK_INT >= 29) startForeground(8, n0, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC) else startForeground(8, n0)
        Kirim.mulai()
        val cap = i.getStringExtra("cap") ?: ""
        val video = i.getBooleanExtra("video", false)
        val batas = i.getIntExtra("batas", 0)
        thread {
            // CPU dan Wi-Fi dijaga tetap aktif supaya unggahan tidak berhenti saat layar mati.
            val cpu = (getSystemService(Context.POWER_SERVICE) as PowerManager).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "pixora:kirim")
            @Suppress("DEPRECATION")
            val wifi = (applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager).createWifiLock(WifiManager.WIFI_MODE_FULL_HIGH_PERF, "pixora:kirim")
            try {
                cpu.acquire(20 * 60_000L); wifi.acquire()
                jalankan(File(path), cap, video, batas)
                if (!Kirim.aktif) {
                    @Suppress("DEPRECATION")
                    stopForeground(true)
                }
            } finally {
                if (cpu.isHeld) cpu.release()
                if (wifi.isHeld) wifi.release()
                stopSelf(startId)
            }
        }
        return START_NOT_STICKY
    }

    private fun lapor(p: Int, t: String) {
        Kirim.perbarui(p, t)
        try { nm.notify(8, notifProgres(Kirim.persen, t)) } catch (e: Exception) {}
    }

    @Suppress("DEPRECATION")
    private fun selesai(ok: Boolean, pesan: String) {
        try { nm.notify(9, notifHasil(ok, pesan)) } catch (e: Exception) {}
        getar(ok)
        Kirim.akhir(ok, pesan)
    }

    private fun jalankan(f: File, cap: String, video: Boolean, batasMb: Int) {
        try {
            try { Wa.pastikan() } catch (e: Throwable) {}
            var w = 0; var h = 0; var secs = 0
            val pic: Bitmap
            if (video) {
                // Susunan dan isi video sudah diperiksa setelah dijernihkan, tidak perlu diulang.
                lapor(2, "Menyiapkan video...")
                if (batasMb > 0 && f.length() > batasMb * 1048576L) throw IllegalStateException("File too large")
                val m = MediaMetadataRetriever()
                m.setDataSource(f.absolutePath)
                val vw = m.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toInt() ?: 0
                val vh = m.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toInt() ?: 0
                val rot = m.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toInt() ?: 0
                if (rot == 90 || rot == 270) { w = vh; h = vw } else { w = vw; h = vh }
                secs = ((m.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLong() ?: 0L) / 1000.0 + 0.5).toInt()
                pic = m.getFrameAtTime(0) ?: throw IllegalStateException("Gagal membaca hasil video")
                m.release()
            } else {
                pic = BitmapFactory.decodeFile(f.path) ?: throw IllegalStateException("Gagal membaca hasil foto")
                w = pic.width; h = pic.height
            }
            val t = ByteArrayOutputStream()
            Bitmap.createScaledBitmap(pic, 128, max(1, 128 * pic.height / pic.width), true).compress(Bitmap.CompressFormat.JPEG, 70, t)
            val ukuran = max(1.0, f.length().toDouble())
            val uid = Process.myUid()
            val awal = TrafficStats.getUidTxBytes(uid)
            val mulaiMs = System.currentTimeMillis()
            val fase = intArrayOf(0)
            val berjalan = booleanArrayOf(true)
            val poller = thread {
                while (berjalan[0]) {
                    try { Thread.sleep(400) } catch (e: Exception) { break }
                    if (fase[0] != 1 || !berjalan[0]) {
                        if (fase[0] == 0 && Kirim.persen >= 5) {
                            val tx = TrafficStats.getUidTxBytes(uid)
                            val frac = if (awal != TrafficStats.UNSUPPORTED.toLong() && tx != TrafficStats.UNSUPPORTED.toLong() && tx >= awal) min(1.0, (tx - awal) / ukuran)
                            else 1.0 - exp(-(System.currentTimeMillis() - mulaiMs) / (ukuran / 800_000.0 * 1000.0 + 1000.0))
                            lapor(5 + (68 * frac).toInt(), "Mengunggah ke WhatsApp... ${(ukuran * frac / 1048576.0).let { "%.1f".format(it) }} dari ${"%.1f".format(ukuran / 1048576.0)} MB")
                        }
                    }
                }
            }
            val prog = object : wa.Progres {
                override fun tahap(persen: Int, teks: String) {
                    if (persen >= 75) fase[0] = 1
                    lapor(persen, teks)
                }
            }
            val jumlah: Int
            try {
                jumlah = Wa.send(f.absolutePath, t.toByteArray(), cap, video, w, h, secs, prog)
            } finally { berjalan[0] = false; poller.interrupt() }
            // Jawaban server belum berarti status sampai: tunggu tanda terima dari HP.
            var sisa = 60
            while (sisa-- > 0 && Wa.penerima() == 0 && !Wa.diHPSendiri()) {
                lapor(96, "Menunggu konfirmasi dari HP, biarkan internet aktif...")
                Wa.pastikan(); Thread.sleep(1000)
            }
            var tahan = 20
            while (tahan-- > 0) { lapor(98, "Menuntaskan pengiriman..."); Wa.pastikan(); Thread.sleep(1000) }
            val n = Wa.penerima()
            if (n > 0 || Wa.diHPSendiri())
                selesai(true, "Status sampai. Dikirim ke $jumlah kontak, $n sudah mengonfirmasi" + if (Wa.diHPSendiri()) ", termasuk HP Anda." else ".")
            else
                selesai(false, "Server WhatsApp menerima kiriman, tetapi belum ada HP yang mengonfirmasi.\nCek Status saya di WhatsApp dengan internet aktif sebelum mengirim ulang.\nKode: tanpa tanda terima, $jumlah kontak dituju")
        } catch (e: Throwable) {
            selesai(false, pesanGalat(e))
        }
    }
}
