package id.jernih

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.Uri
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.os.VibrationEffect
import android.os.Vibrator
import androidx.core.content.ContextCompat
import java.io.File
import kotlin.concurrent.thread

/** Menaikkan FPS di latar belakang supaya pengguna boleh pindah tab atau keluar dari aplikasi. */
class FpsService : Service() {
    companion object {
        const val AKSI_MULAI = "id.jernih.fps.MULAI"
        const val AKSI_BATAL = "id.jernih.fps.BATAL"
        private const val ID_PROGRES = 11
        private const val ID_HASIL = 12

        fun mulai(ctx: Context, uri: Uri, opsi: PenaikFps.Opsi) {
            val i = Intent(ctx, FpsService::class.java).setAction(AKSI_MULAI)
                .putExtra("uri", uri.toString())
                .putExtra("fps", opsi.fps).putExtra("sisi", opsi.sisiPendek)
                .putExtra("rw", opsi.rasioW).putExtra("rh", opsi.rasioH).putExtra("isi", opsi.isi)
            ContextCompat.startForegroundService(ctx, i)
        }
    }

    private lateinit var nm: NotificationManager
    private var notifTerakhir = 0L
    private var jalan = false

    override fun onBind(i: Intent?): IBinder? = null

    @Suppress("DEPRECATION")
    private fun builder(saluran: String): Notification.Builder =
        if (Build.VERSION.SDK_INT >= 26) Notification.Builder(this, saluran) else Notification.Builder(this)

    private fun buka(): PendingIntent =
        PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)

    private fun intentBatal(): PendingIntent =
        PendingIntent.getService(this, 1, Intent(this, FpsService::class.java).setAction(AKSI_BATAL), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)

    @Suppress("DEPRECATION")
    private fun notifProgres(p: Int, t: String): Notification =
        builder("fps").setContentTitle("Menaikkan FPS $p%").setContentText(t)
            .setSmallIcon(android.R.drawable.stat_sys_upload).setOngoing(true).setOnlyAlertOnce(true)
            .setProgress(100, p, false).setContentIntent(buka())
            .addAction(android.R.drawable.ic_menu_close_clear_cancel, "Batalkan", intentBatal()).build()

    private fun notifHasil(judul: String, teks: String, ikon: Int): Notification =
        builder("fpshasil").setContentTitle(judul).setContentText(teks.lines().first())
            .setStyle(Notification.BigTextStyle().bigText(teks)).setSmallIcon(ikon)
            .setAutoCancel(true).setContentIntent(buka()).build()

    @Suppress("DEPRECATION")
    private fun getar(berhasil: Boolean) {
        try {
            val v = getSystemService(VIBRATOR_SERVICE) as Vibrator
            val pola = if (berhasil) longArrayOf(0, 70, 90, 70) else longArrayOf(0, 350)
            if (Build.VERSION.SDK_INT >= 26) v.vibrate(VibrationEffect.createWaveform(pola, -1)) else v.vibrate(pola, -1)
        } catch (e: Exception) { }
    }

    override fun onStartCommand(i: Intent?, flags: Int, startId: Int): Int {
        if (i == null) { stopSelf(); return START_NOT_STICKY }
        if (i.action == AKSI_BATAL) { FpsKerja.batal = true; return START_NOT_STICKY }
        if (i.action != AKSI_MULAI) { stopSelf(); return START_NOT_STICKY }
        nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (Build.VERSION.SDK_INT >= 26) {
            nm.createNotificationChannel(NotificationChannel("fps", "Menaikkan FPS", NotificationManager.IMPORTANCE_LOW))
            nm.createNotificationChannel(NotificationChannel("fpshasil", "Hasil naikkan FPS", NotificationManager.IMPORTANCE_DEFAULT))
        }
        val n0 = notifProgres(0, "Menyiapkan video...")
        if (Build.VERSION.SDK_INT >= 29) startForeground(ID_PROGRES, n0, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC) else startForeground(ID_PROGRES, n0)

        if (jalan) return START_NOT_STICKY   // sudah berjalan; startForeground di atas sudah memenuhi kewajiban sistem
        val uriTeks = i.getStringExtra("uri")
        if (uriTeks == null) {
            FpsKerja.gagal("Video tidak ditemukan.", "")
            selesaiLayanan()
            return START_NOT_STICKY
        }
        jalan = true
        if (!FpsKerja.aktif) FpsKerja.mulai(Uri.parse(uriTeks).lastPathSegment ?: "video", null)
        val opsi = PenaikFps.Opsi(i.getIntExtra("fps", 60), i.getIntExtra("sisi", 0), i.getIntExtra("rw", 0), i.getIntExtra("rh", 0), i.getBooleanExtra("isi", true))
        thread {
            val cpu = (getSystemService(Context.POWER_SERVICE) as PowerManager).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "pixora:fps")
            try {
                cpu.acquire(2 * 60 * 60_000L)
                kerjakan(Uri.parse(uriTeks), opsi)
            } catch (e: Throwable) {
                FpsKerja.gagal("Galat tak terduga: ${e.message ?: e.javaClass.simpleName}", e.stackTraceToString().take(3000))
                try { nm.notify(ID_HASIL, notifHasil("Naikkan FPS gagal", "Galat tak terduga.", android.R.drawable.stat_notify_error)) } catch (e2: Exception) { }
            } finally {
                if (cpu.isHeld) cpu.release()
                selesaiLayanan()
            }
        }
        return START_NOT_STICKY
    }

    @Suppress("DEPRECATION")
    private fun selesaiLayanan() {
        jalan = false
        if (Build.VERSION.SDK_INT >= 24) stopForeground(Service.STOP_FOREGROUND_REMOVE) else stopForeground(true)
        stopSelf()
    }

    private fun lapor(p: Float, t: String) {
        FpsKerja.perbarui(p, t)
        val sekarang = System.currentTimeMillis()
        if (sekarang - notifTerakhir > 700) {
            notifTerakhir = sekarang
            try { nm.notify(ID_PROGRES, notifProgres((FpsKerja.persen * 100).toInt(), t)) } catch (e: Exception) { }
        }
    }

    /** Video dari penyedia berkas lain disalin dulu ke cache: izin baca sementara bisa hilang saat aplikasi di latar. */
    private fun siapkanSumber(uri: Uri): Pair<Uri, File?> {
        if (uri.scheme != "content" || uri.authority == "media") return uri to null
        val dir = File(cacheDir, "naikfps").apply { mkdirs() }
        val salinan = File(dir, "sumber_${System.currentTimeMillis()}.mp4")
        FpsKerja.perbarui(0f, "Menyalin video sumber...")
        (contentResolver.openInputStream(uri) ?: return uri to null).use { masuk -> salinan.outputStream().use { masuk.copyTo(it) } }
        return Uri.fromFile(salinan) to salinan
    }

    private fun kerjakan(uri: Uri, opsi: PenaikFps.Opsi) {
        if (FpsKerja.thumb == null) FpsKerja.thumb = FpsKerja.ambilThumb(this, uri)
        lapor(0f, "Menyiapkan video...")
        val (sumber, salinan) = siapkanSumber(uri)
        try {
            val hasil = PenaikFps(this).jalankan(sumber, opsi, { p, t -> lapor(p, t) }, { FpsKerja.batal })
            if (FpsKerja.batal) { FpsKerja.bersihkan(); return }
            when (hasil) {
                is PenaikFps.Hasil.Gagal -> {
                    FpsKerja.gagal(hasil.pesan, hasil.detail)
                    nm.notify(ID_HASIL, notifHasil("Naikkan FPS gagal", hasil.pesan, android.R.drawable.stat_notify_error))
                    getar(false)
                }
                is PenaikFps.Hasil.Sukses -> {
                    val nama = "Pixora_${opsi.fps}fps_" + java.text.SimpleDateFormat("yyyyMMdd_HHmmss", java.util.Locale.US).format(java.util.Date()) + ".mp4"
                    try {
                        val uriGaleri = SimpanGaleri.video(this, hasil.file, nama)
                        val cek = FpsBaca.baca(this, uriGaleri)
                        FpsKerja.selesai(FpsKerja.Hasil(nama, uriGaleri, opsi.fps, hasil.ringkas, hasil.peringatan, cek))
                        val terbaca = cek?.ukur?.fpsRata ?: 0.0
                        nm.notify(ID_HASIL, notifHasil("Naikkan FPS selesai",
                            "Tersimpan di galeri. Fps terbaca ${"%.1f".format(terbaca)}.", android.R.drawable.stat_sys_upload_done))
                        getar(true)
                    } catch (e: Throwable) {
                        FpsKerja.gagal("Video jadi, tetapi gagal disimpan ke galeri: ${e.message ?: e.javaClass.simpleName}", e.stackTraceToString().take(3000))
                        nm.notify(ID_HASIL, notifHasil("Gagal menyimpan", "Video jadi, tetapi tidak bisa disimpan ke galeri.", android.R.drawable.stat_notify_error))
                    } finally {
                        hasil.file.delete()
                    }
                }
            }
        } finally {
            try { salinan?.delete() } catch (e: Throwable) { }
        }
    }
}
