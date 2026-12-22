package id.jernih

/** Mengenali dua frame yang gambarnya praktis sama (tanpa Android, supaya bisa diuji unit). */
object FrameKembar {
    /** Gambar diam lebih lama dari ini dianggap memang diam. */
    const val BATAS_TAHAN_US = 140_000L

    /** Sama bila kurang dari 0,2% piksel berubah nyata; derau kompresi kecil diabaikan. */
    fun sama(a: ByteArray, b: ByteArray): Boolean {
        val batas = a.size / 500
        var beda = 0
        for (i in a.indices) {
            if (kotlin.math.abs((a[i].toInt() and 255) - (b[i].toInt() and 255)) > 12 && ++beda > batas) return false
        }
        return true
    }
}
