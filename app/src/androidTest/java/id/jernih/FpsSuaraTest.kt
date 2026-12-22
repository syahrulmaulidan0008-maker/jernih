package id.jernih

import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.net.Uri
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.nio.ByteOrder
import kotlin.math.sqrt

/** Menjalankan Naikkan FPS sungguhan lalu memeriksa suara hasilnya per seperempat detik. */
@RunWith(AndroidJUnit4::class)
class FpsSuaraTest {
    @Test fun suaraAac() = uji("aac")
    @org.junit.Ignore("Decoder MP3 emulator mati; belum terbukti di HP") @Test fun suaraMp3() = uji("mp3")
    @Test fun suaraOpus() = uji("opus")
    @Test fun suaraStempelNegatif() = uji("geser")

    private fun uji(nama: String) {
        val alat = InstrumentationRegistry.getInstrumentation()
        val ctx = alat.targetContext
        // Ditaruh di folder yang sama dengan salinan sumber, menguji bug sumber ikut terhapus.
        val sumber = File(ctx.cacheDir, "naikfps/sumber_$nama.mp4").apply { parentFile!!.mkdirs() }
        alat.context.assets.open("$nama.mp4").use { i -> sumber.outputStream().use { i.copyTo(it) } }
        val hasil = PenaikFps(ctx).jalankan(Uri.fromFile(sumber), PenaikFps.Opsi(60, 0, 0, 0, true), { _, _ -> }, { false })
        if (hasil is PenaikFps.Hasil.Gagal) throw AssertionError("$nama: ${hasil.pesan} ${hasil.detail.take(600)}")
        hasil as PenaikFps.Hasil.Sukses
        val x = MediaExtractor().apply { setDataSource(sumber.absolutePath) }
        val jalur = (0 until x.trackCount).joinToString { x.getTrackFormat(it).getString(MediaFormat.KEY_MIME)!! }
        x.release()
        val keras = try { bacaKeras(hasil.file) } catch (e: AssertionError) {
            throw AssertionError("$nama: ${e.message}. Sumber: $jalur. Peringatan: ${hasil.peringatan}")
        }
        val rincian = keras.joinToString { "%.0f".format(it) }
        assertTrue("$nama: suara terlalu pendek, ${keras.size} jendela: $rincian", keras.size >= 23)
        for (i in 1 until 22) assertTrue("$nama: hening di detik ${i / 4.0}: $rincian", keras[i] > 500.0)
    }

    /** Kekerasan (RMS) audio hasil untuk tiap jendela 250 ms. */
    private fun bacaKeras(f: File): List<Double> {
        val ext = MediaExtractor()
        ext.setDataSource(f.absolutePath)
        val jalur = (0 until ext.trackCount).firstOrNull {
            ext.getTrackFormat(it).getString(MediaFormat.KEY_MIME)!!.startsWith("audio/")
        } ?: throw AssertionError("Hasil tidak punya jalur suara")
        val fm = ext.getTrackFormat(jalur)
        assertEquals("audio/mp4a-latm", fm.getString(MediaFormat.KEY_MIME))
        ext.selectTrack(jalur)
        val d = MediaCodec.createDecoderByType("audio/mp4a-latm")
        d.configure(fm, null, null, 0); d.start()
        val info = MediaCodec.BufferInfo()
        val jumlah = DoubleArray(64); val n = IntArray(64)
        var masuk = false; var selesai = false; var putaran = 0
        while (!selesai && putaran++ < 20_000) {
            if (!masuk) {
                val i = d.dequeueInputBuffer(1000)
                if (i >= 0) {
                    val s = ext.readSampleData(d.getInputBuffer(i)!!, 0)
                    if (s < 0) { d.queueInputBuffer(i, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM); masuk = true }
                    else { d.queueInputBuffer(i, 0, s, ext.sampleTime, 0); ext.advance() }
                }
            }
            val o = d.dequeueOutputBuffer(info, 1000)
            if (o >= 0) {
                val w = (info.presentationTimeUs / 250_000L).toInt()
                if (info.size > 0 && w in 0..63) {
                    val b = d.getOutputBuffer(o)!!
                    b.position(info.offset); b.limit(info.offset + info.size)
                    val p = b.order(ByteOrder.nativeOrder()).asShortBuffer()
                    while (p.hasRemaining()) { val v = p.get().toDouble(); jumlah[w] += v * v; n[w]++ }
                }
                d.releaseOutputBuffer(o, false)
                if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) selesai = true
            }
        }
        d.release(); ext.release()
        val akhir = n.indexOfLast { it > 0 }
        return (0..akhir).map { if (n[it] == 0) 0.0 else sqrt(jumlah[it] / n[it]) }
    }
}
