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

    fun pabrik(ctx: Context, pendengar: DefaultDecoderFactory.Listener? = null): DefaultAssetLoaderFactory {
        val b = DefaultDecoderFactory.Builder(ctx).setMediaCodecSelector(pemilih).setEnableDecoderFallback(true)
        if (pendengar != null) b.setListener(pendengar)
        val dekoder: Codec.DecoderFactory = b.build()
        return DefaultAssetLoaderFactory(ctx, dekoder, Clock.DEFAULT)
    }
}
