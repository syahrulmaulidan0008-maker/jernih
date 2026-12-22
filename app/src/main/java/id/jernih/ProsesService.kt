package id.jernih

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.os.PowerManager

/** Menjaga proses menjernihkan video tetap berjalan saat pengguna keluar aplikasi atau layar mati. */
class ProsesService : Service() {
    companion object {
        const val SELESAI = "selesai"

        @Suppress("DEPRECATION")
        fun notif(c: Context, judul: String, persen: Int, jalan: Boolean): Notification {
            val nm = c.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            val b = if (Build.VERSION.SDK_INT >= 26) {
                nm.createNotificationChannel(NotificationChannel("proses", "Proses video", NotificationManager.IMPORTANCE_LOW))
                Notification.Builder(c, "proses")
            } else Notification.Builder(c)
            val buka = Intent(c, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP)
            b.setContentTitle(judul).setSmallIcon(android.R.drawable.stat_notify_sync).setOnlyAlertOnce(true)
                .setContentIntent(PendingIntent.getActivity(c, 1, buka, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
            if (jalan) b.setOngoing(true).setProgress(100, persen, persen <= 0) else b.setAutoCancel(true)
            return b.build()
        }
    }

    private var cpu: PowerManager.WakeLock? = null

    override fun onBind(i: Intent?): IBinder? = null

    @Suppress("DEPRECATION")
    override fun onStartCommand(i: Intent?, flags: Int, startId: Int): Int {
        val n = notif(this, "Menjernihkan video", 0, true)
        if (Build.VERSION.SDK_INT >= 29) startForeground(6, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC) else startForeground(6, n)
        if (i == null || i.action == SELESAI) {
            stopForeground(true)
            stopSelf()
        } else if (cpu == null) {
            cpu = (getSystemService(Context.POWER_SERVICE) as PowerManager).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "pixora:proses")
                .apply { setReferenceCounted(false); acquire(2 * 60 * 60_000L) }
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        cpu?.let { if (it.isHeld) it.release() }
        cpu = null
        super.onDestroy()
    }
}
