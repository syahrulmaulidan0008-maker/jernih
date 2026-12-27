package id.jernih

import android.content.Context
import androidx.media3.common.util.Clock
import androidx.media3.exoplayer.mediacodec.MediaCodecSelector
import androidx.media3.transformer.Codec
import androidx.media3.transformer.DefaultAssetLoaderFactory
import androidx.media3.transformer.DefaultDecoderFactory

/**
 * Decoder video tanpa chip hardware, untuk tahap cadangan saat memori codec hardware habis.
 * Mengganti encoder saja tidak cukup: decoder hardware tetap memakai memori yang sama.
 */
object DekoderSoftware {
    val pemilih = MediaCodecSelector { mime, aman, tunnel ->
        val semua = MediaCodecSelector.DEFAULT.getDecoderInfos(mime, aman, tunnel)
        // Bila HP tidak punya decoder software untuk format ini, pakai daftar biasa.
        semua.filter { !it.hardwareAccelerated }.ifEmpty { semua }
    }

    /**
     * true bila sumber di atas 1080p dan tidak ada decoder chip yang menyatakan sanggup pada frame rate itu.
     * Contoh: 2560x1440 60 fps di Snapdragon 680. Mencoba decoder chip hanya akan gagal.
     */
    fun melampauiChip(mime: String, lebar: Int, tinggi: Int, fps: Float): Boolean {
        val w = maxOf(lebar, tinggi); val h = minOf(lebar, tinggi)
        if (w.toLong() * h <= 1920L * 1088L || mime.isEmpty()) return false
        return try {
            val chip = MediaCodecSelector.DEFAULT.getDecoderInfos(mime, false, false).filter { it.hardwareAccelerated }
            chip.isNotEmpty() && chip.none { it.isVideoSizeAndRateSupportedV21(w, h, fps.toDouble()) }
        } catch (e: Throwable) { false }
    }

    fun pabrik(ctx: Context, pendengar: DefaultDecoderFactory.Listener? = null): DefaultAssetLoaderFactory {
        val b = DefaultDecoderFactory.Builder(ctx).setMediaCodecSelector(pemilih).setEnableDecoderFallback(true)
        if (pendengar != null) b.setListener(pendengar)
        val dekoder: Codec.DecoderFactory = b.build()
        return DefaultAssetLoaderFactory(ctx, dekoder, Clock.DEFAULT)
    }
}
