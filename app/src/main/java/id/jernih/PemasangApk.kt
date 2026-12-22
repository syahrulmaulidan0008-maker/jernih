package id.jernih

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageInstaller
import android.os.Build
import androidx.core.content.ContextCompat
import java.io.File
import java.security.MessageDigest

/**
 * Memasang APK lewat PackageInstaller. Berbeda dengan membuka berkas lewat pemasang bawaan HP, cara ini
 * mengembalikan kode galat asli (misalnya INSTALL_FAILED_UPDATE_INCOMPATIBLE), bukan sekadar "paket tidak valid".
 */
object PemasangApk {
    private const val AKSI = "id.jernih.PASANG_HASIL"

    class Hasil(val berhasil: Boolean, val status: Int, val pesan: String)

    fun sha256(f: File): String {
        val md = MessageDigest.getInstance("SHA-256")
        f.inputStream().use { masuk ->
            val buf = ByteArray(64 * 1024)
            while (true) {
                val n = masuk.read(buf)
                if (n < 0) break
                md.update(buf, 0, n)
            }
        }
        return md.digest().joinToString("") { "%02x".format(it) }
    }

    /** Penjelasan berbahasa Indonesia untuk kode status, ditambah pesan asli dari sistem. */
    fun artikan(status: Int, pesanSistem: String?): String {
        val arti = when (status) {
            PackageInstaller.STATUS_SUCCESS -> "Berhasil dipasang."
            PackageInstaller.STATUS_FAILURE_ABORTED -> "Pemasangan dibatalkan."
            PackageInstaller.STATUS_FAILURE_BLOCKED -> "Pemasangan diblokir oleh sistem atau aplikasi keamanan HP."
            PackageInstaller.STATUS_FAILURE_CONFLICT -> "Bertentangan dengan aplikasi yang sudah terpasang (biasanya tanda tangan berbeda)."
            PackageInstaller.STATUS_FAILURE_INCOMPATIBLE -> "Tidak cocok dengan HP ini (arsitektur CPU atau versi Android)."
            PackageInstaller.STATUS_FAILURE_INVALID -> "Berkas APK tidak valid (rusak, terpotong, atau tanda tangannya tidak sah)."
            PackageInstaller.STATUS_FAILURE_STORAGE -> "Ruang penyimpanan tidak cukup."
            else -> "Pemasangan gagal."
        }
        return if (pesanSistem.isNullOrBlank()) "$arti (kode $status)" else "$arti (kode $status)\nPesan sistem: $pesanSistem"
    }

    @Suppress("DEPRECATION")
    private fun intentKonfirmasi(i: Intent): Intent? =
        if (Build.VERSION.SDK_INT >= 33) i.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)
        else i.getParcelableExtra(Intent.EXTRA_INTENT)

    /** [hasil] dipanggil dari thread utama bila pemasangan selesai atau gagal. */
    fun pasang(ctx: Context, apk: File, hasil: (Hasil) -> Unit) {
        val pi = ctx.packageManager.packageInstaller
        val sesiId = pi.createSession(PackageInstaller.SessionParams(PackageInstaller.SessionParams.MODE_FULL_INSTALL))
        val sesi = pi.openSession(sesiId)
        try {
            apk.inputStream().use { masuk ->
                sesi.openWrite("pixora.apk", 0, apk.length()).use { keluar ->
                    masuk.copyTo(keluar)
                    sesi.fsync(keluar)
                }
            }
            val penerima = object : BroadcastReceiver() {
                override fun onReceive(c: Context, i: Intent) {
                    val status = i.getIntExtra(PackageInstaller.EXTRA_STATUS, PackageInstaller.STATUS_FAILURE)
                    val pesan = i.getStringExtra(PackageInstaller.EXTRA_STATUS_MESSAGE)
                    if (status == PackageInstaller.STATUS_PENDING_USER_ACTION) {
                        val konfirmasi = intentKonfirmasi(i)
                        if (konfirmasi != null) {
                            konfirmasi.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                            try { c.startActivity(konfirmasi) } catch (e: Throwable) {
                                try { ctx.unregisterReceiver(this) } catch (e2: Throwable) { }
                                hasil(Hasil(false, status, "Layar konfirmasi pemasangan tidak bisa dibuka: ${e.message}"))
                            }
                        }
                        return
                    }
                    try { ctx.unregisterReceiver(this) } catch (e: Throwable) { }
                    hasil(Hasil(status == PackageInstaller.STATUS_SUCCESS, status, artikan(status, pesan)))
                }
            }
            ContextCompat.registerReceiver(ctx, penerima, IntentFilter(AKSI), ContextCompat.RECEIVER_NOT_EXPORTED)
            val bendera = PendingIntent.FLAG_UPDATE_CURRENT or (if (Build.VERSION.SDK_INT >= 31) PendingIntent.FLAG_MUTABLE else 0)
            val pending = PendingIntent.getBroadcast(ctx, sesiId, Intent(AKSI).setPackage(ctx.packageName), bendera)
            sesi.commit(pending.intentSender)
        } catch (e: Throwable) {
            try { sesi.abandon() } catch (e2: Throwable) { }
            throw e
        } finally {
            sesi.close()
        }
    }
}
