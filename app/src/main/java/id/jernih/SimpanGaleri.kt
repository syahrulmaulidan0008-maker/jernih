package id.jernih

import android.content.ContentValues
import android.content.Context
import android.media.MediaScannerConnection
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import java.io.File
import java.io.IOException

/** Menyimpan video hasil ke galeri (Movies/Pixora). Dipakai Activity maupun layanan latar. */
object SimpanGaleri {
    fun video(ctx: Context, f: File, nama: String): Uri {
        val folder = Environment.DIRECTORY_MOVIES
        if (Build.VERSION.SDK_INT >= 29) {
            val v = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, nama)
                put(MediaStore.MediaColumns.MIME_TYPE, "video/mp4")
                put(MediaStore.MediaColumns.RELATIVE_PATH, "$folder/Pixora")
                put(MediaStore.MediaColumns.IS_PENDING, 1)
            }
            val cr = ctx.contentResolver
            val uri = cr.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, v) ?: throw IOException("Galeri menolak membuat berkas")
            try {
                (cr.openOutputStream(uri) ?: throw IOException("Tidak bisa menulis ke galeri")).use { o -> f.inputStream().use { it.copyTo(o) } }
                val selesai = ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }
                cr.update(uri, selesai, null, null)
            } catch (e: Throwable) {
                cr.delete(uri, null, null)
                throw e
            }
            return uri
        }
        @Suppress("DEPRECATION")
        val dir = File(Environment.getExternalStoragePublicDirectory(folder), "Pixora")
        dir.mkdirs()
        val tujuan = File(dir, nama)
        f.copyTo(tujuan, overwrite = true)
        MediaScannerConnection.scanFile(ctx, arrayOf(tujuan.absolutePath), arrayOf("video/mp4"), null)
        return Uri.fromFile(tujuan)
    }
}
