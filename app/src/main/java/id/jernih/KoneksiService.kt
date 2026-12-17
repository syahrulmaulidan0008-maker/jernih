package id.jernih

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder

/** Menjaga Pixora tetap hidup saat menunggu kode tautan dimasukkan di WhatsApp. */
class KoneksiService : Service() {
    override fun onBind(i: Intent?): IBinder? = null

    @Suppress("DEPRECATION")
    override fun onStartCommand(i: Intent?, flags: Int, startId: Int): Int {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val b: Notification.Builder
        if (Build.VERSION.SDK_INT >= 26) {
            nm.createNotificationChannel(NotificationChannel("koneksi", "Sambungan WhatsApp", NotificationManager.IMPORTANCE_LOW))
            b = Notification.Builder(this, "koneksi")
        } else b = Notification.Builder(this)
        val n = b.setContentTitle("Pixora menunggu kode tautan")
            .setContentText("Masukkan kode di WhatsApp, lalu kembali ke Pixora.")
            .setSmallIcon(android.R.drawable.stat_notify_sync).setOngoing(true).build()
        if (Build.VERSION.SDK_INT >= 29) startForeground(7, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC) else startForeground(7, n)
        return START_NOT_STICKY
    }
}
