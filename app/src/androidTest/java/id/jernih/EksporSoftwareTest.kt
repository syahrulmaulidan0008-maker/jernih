package id.jernih

import android.net.Uri
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.transformer.Composition
import androidx.media3.transformer.DefaultDecoderFactory
import androidx.media3.transformer.DefaultEncoderFactory
import androidx.media3.transformer.EncoderSelector
import androidx.media3.transformer.EncoderUtil
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.Transformer
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.google.common.collect.ImmutableList
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/** Tahap cadangan: ekspor 1080p60 harus berhasil tanpa memakai codec video hardware. */
@RunWith(AndroidJUnit4::class)
class EksporSoftwareTest {
    @Test fun ekspor1080p60TanpaHardware() {
        val alat = InstrumentationRegistry.getInstrumentation()
        val ctx = alat.targetContext
        val sumber = File(ctx.cacheDir, "besar60.mp4")
        alat.context.assets.open("besar60.mp4").use { i -> sumber.outputStream().use { i.copyTo(it) } }
        val keluar = File(ctx.cacheDir, "hasil_sw.mp4").apply { delete() }
        val selesai = CountDownLatch(1)
        var galat: ExportException? = null
        val dipakai = mutableListOf<String>()
        val pendengar = object : DefaultDecoderFactory.Listener {
            override fun onCodecInitialized(codecName: String, codecInitializationExceptions: List<ExportException>) {
                dipakai.add(codecName)
            }
        }
        val encoderSoftware = EncoderSelector { mime ->
            ImmutableList.copyOf(EncoderUtil.getSupportedEncoders(mime).filter { !EncoderUtil.isHardwareAccelerated(it, mime) })
        }
        alat.runOnMainSync {
            Transformer.Builder(ctx)
                .setVideoMimeType(MimeTypes.VIDEO_H265.takeIf { false } ?: MimeTypes.VIDEO_H264)
                .setEncoderFactory(PembatasEncoder(DefaultEncoderFactory.Builder(ctx).setVideoEncoderSelector(encoderSoftware).setEnableFallback(true).build(), 30f))
                .setAssetLoaderFactory(DekoderSoftware.pabrik(ctx, pendengar))
                .addListener(object : Transformer.Listener {
                    override fun onCompleted(composition: Composition, exportResult: ExportResult) { selesai.countDown() }
                    override fun onError(composition: Composition, exportResult: ExportResult, exportException: ExportException) {
                        galat = exportException; selesai.countDown()
                    }
                })
                .build()
                // Audio dibuang supaya daftar codec hanya berisi decoder video.
                .start(androidx.media3.transformer.EditedMediaItem.Builder(MediaItem.fromUri(Uri.fromFile(sumber)))
                    .setRemoveAudio(true)
                    .setEffects(androidx.media3.transformer.Effects(listOf(), listOf(androidx.media3.effect.FrameDropEffect.createDefaultFrameDropEffect(30f), androidx.media3.effect.Presentation.createForHeight(720))))
                    .build(), keluar.absolutePath)
        }
        assertTrue("Ekspor tidak selesai", selesai.await(180, TimeUnit.SECONDS))
        assertTrue("Gagal: $galat ${galat?.cause}", galat == null && keluar.length() > 0)
        val x = android.media.MediaExtractor().apply { setDataSource(keluar.absolutePath); selectTrack(0) }
        var frame = 0
        while (x.sampleTrackIndex >= 0) { frame++; x.advance() }
        x.release()
        assertTrue("Sumber 2 detik 60 fps harus jadi sekitar 60 frame, ternyata $frame", frame in 55..65)
        assertTrue("Decoder dipakai: $dipakai", dipakai.isNotEmpty() && dipakai.all { it.startsWith("c2.android") || it.startsWith("OMX.google") })
    }
}
