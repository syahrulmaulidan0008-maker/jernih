package id.jernih

import ai.onnxruntime.OnnxTensor
import ai.onnxruntime.OrtEnvironment
import ai.onnxruntime.OrtSession
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import java.io.File
import java.nio.FloatBuffer
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Penjernih AI untuk foto: model Real-ESRGAN general x4v3 (SRVGGNetCompact, 4,8 MB)
 * yang dijalankan di HP lewat ONNX Runtime. Foto diproses per kotak dengan tepi
 * tumpang tindih supaya tidak ada garis sambungan dan memori tetap kecil.
 */
object PenjernihAi {
    /** Batas piksel masukan per lintasan AI agar waktu proses dan RAM tetap aman. */
    const val MAKS_PIKSEL = 1_200_000L
    /** Batas piksel foto untuk mode Otomatis memakai AI secara langsung. */
    const val MAKS_OTOMATIS = 4_000_000L
    private const val TILE = 160
    private const val TEPI = 24
    private const val SKALA = 4
    private var sesi: OrtSession? = null

    fun cukupKecil(b: Bitmap) = b.width.toLong() * b.height <= MAKS_PIKSEL
    fun cocokOtomatis(b: Bitmap) = b.width.toLong() * b.height <= MAKS_OTOMATIS

    @Synchronized
    private fun siapkan(ctx: Context): OrtSession {
        sesi?.let { return it }
        val f = File(ctx.filesDir, "esrgan_x4_v1.onnx")
        if (!f.exists() || f.length() < 1_000_000L) {
            val tmp = File(ctx.filesDir, "esrgan_x4_v1.tmp")
            ctx.assets.open("esrgan_x4.onnx").use { i -> tmp.outputStream().use { o -> i.copyTo(o) } }
            tmp.renameTo(f)
        }
        val env = OrtEnvironment.getEnvironment()
        val opsi = OrtSession.SessionOptions()
        opsi.setIntraOpNumThreads(max(1, min(4, Runtime.getRuntime().availableProcessors())))
        val s = env.createSession(f.absolutePath, opsi)
        sesi = s
        return s
    }

    @Synchronized
    fun lepas() { try { sesi?.close() } catch (e: Throwable) {}; sesi = null }

    private fun pantul(i: Int, n: Int): Int {
        var k = i
        if (k < 0) k = -k
        if (k >= n) k = 2 * (n - 1) - k
        return k.coerceIn(0, n - 1)
    }

    /** Memperbesar [src] dengan AI (4x) lalu menyesuaikannya ke [outW] x [outH]. */
    fun jernihkan(ctx: Context, src: Bitmap, outW: Int, outH: Int, kemajuan: (Int) -> Unit): Bitmap {
        // Jika sumber lebih besar dari batas masukan AI, kecilkan dulu secara proporsional
        // lalu AI melakukan rekonstruksi 4x sebelum disesuaikan ke ukuran target.
        val totalPx = src.width.toLong() * src.height
        val masukanSementara: Bitmap? = if (totalPx > MAKS_PIKSEL) {
            val k = kotlin.math.sqrt(MAKS_PIKSEL.toDouble() / totalPx.toDouble())
            val nw = max(16, (src.width * k).roundToInt())
            val nh = max(16, (src.height * k).roundToInt())
            Enhancer.skala(src, nw, nh)
        } else if (src.config != Bitmap.Config.ARGB_8888) {
            src.copy(Bitmap.Config.ARGB_8888, false)
        } else null
        val kerja = masukanSementara ?: src
        try {
            val w = kerja.width
            val h = kerja.height
            val s = siapkan(ctx)
            val env = OrtEnvironment.getEnvironment()
            val pix = IntArray(w * h)
            kerja.getPixels(pix, 0, w, 0, 0, w, h)
        val pw = w + 2 * TEPI
        val ph = h + 2 * TEPI
        val bid = pw * ph
        val plane = FloatArray(3 * bid)
        for (y in 0 until ph) {
            val sy = pantul(y - TEPI, h)
            for (x in 0 until pw) {
                val c = pix[sy * w + pantul(x - TEPI, w)]
                val i = y * pw + x
                plane[i] = ((c shr 16) and 255) / 255f
                plane[bid + i] = ((c shr 8) and 255) / 255f
                plane[2 * bid + i] = (c and 255) / 255f
            }
        }
        val hasil = Bitmap.createBitmap(outW, outH, Bitmap.Config.ARGB_8888)
        val kanvas = Canvas(hasil)
        val sx = outW.toDouble() / w
        val sy2 = outH.toDouble() / h
        val kolom = (w + TILE - 1) / TILE
        val baris = (h + TILE - 1) / TILE
        var selesai = 0
        for (ty in 0 until baris) for (tx in 0 until kolom) {
            val x0 = tx * TILE
            val y0 = ty * TILE
            val tw = min(TILE, w - x0)
            val th = min(TILE, h - y0)
            val rw = tw + 2 * TEPI
            val rh = th + 2 * TEPI
            val reg = FloatArray(3 * rw * rh)
            for (c in 0 until 3) for (yy in 0 until rh) {
                System.arraycopy(plane, c * bid + (y0 + yy) * pw + x0, reg, c * rw * rh + yy * rw, rw)
            }
            val tensor = OnnxTensor.createTensor(env, FloatBuffer.wrap(reg), longArrayOf(1, 3, rh.toLong(), rw.toLong()))
            val keluar: FloatArray = try {
                val res = s.run(mapOf("input" to tensor))
                try {
                    val fb = (res.get(0) as OnnxTensor).floatBuffer
                    val arr = FloatArray(fb.remaining())
                    fb.get(arr)
                    arr
                } finally { res.close() }
            } finally { tensor.close() }
            val ow = rw * SKALA
            val oh = rh * SKALA
            val o2 = ow * oh
            val cw = tw * SKALA
            val ch = th * SKALA
            val px = IntArray(cw * ch)
            for (yy in 0 until ch) {
                val ro = (TEPI * SKALA + yy) * ow + TEPI * SKALA
                for (xx in 0 until cw) {
                    val i = ro + xx
                    val r = (keluar[i] * 255f + 0.5f).toInt().coerceIn(0, 255)
                    val g = (keluar[o2 + i] * 255f + 0.5f).toInt().coerceIn(0, 255)
                    val b = (keluar[2 * o2 + i] * 255f + 0.5f).toInt().coerceIn(0, 255)
                    px[yy * cw + xx] = (255 shl 24) or (r shl 16) or (g shl 8) or b
                }
            }
            val tile = Bitmap.createBitmap(cw, ch, Bitmap.Config.ARGB_8888)
            tile.setPixels(px, 0, cw, 0, 0, cw, ch)
            val dx0 = (x0 * sx).roundToInt()
            val dx1 = if (tx == kolom - 1) outW else ((x0 + tw) * sx).roundToInt()
            val dy0 = (y0 * sy2).roundToInt()
            val dy1 = if (ty == baris - 1) outH else ((y0 + th) * sy2).roundToInt()
            val kecil = Enhancer.skala(tile, max(1, dx1 - dx0), max(1, dy1 - dy0))
            kanvas.drawBitmap(kecil, dx0.toFloat(), dy0.toFloat(), null)
            if (kecil !== tile) kecil.recycle()
            tile.recycle()
            selesai++
            kemajuan(selesai * 100 / (kolom * baris))
        }
        return hasil
        } finally {
            if (masukanSementara != null && masukanSementara !== src && !masukanSementara.isRecycled) {
                masukanSementara.recycle()
            }
        }
    }
}
