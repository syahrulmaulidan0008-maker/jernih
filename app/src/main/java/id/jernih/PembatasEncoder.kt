package id.jernih

import android.media.MediaCodecInfo.VideoCapabilities.PerformancePoint
import android.media.MediaCodecList
import android.media.MediaFormat
import android.os.Build
import androidx.media3.common.Format
import androidx.media3.transformer.Codec

/**
 * Media3 selalu meminta encoder memakai fps video SUMBER, walau frame sudah dikurangi.
 * Di chip yang hanya sanggup 1080p30 (mis. Snapdragon 680) itu berakhir NO_MEMORY,
 * jadi fps encoder dipaksa mengikuti fps keluaran yang sebenarnya.
 */
class PembatasEncoder(private val asli: Codec.EncoderFactory, private val fps: Float) : Codec.EncoderFactory {
    override fun createForAudioEncoding(format: Format): Codec = asli.createForAudioEncoding(format)

    override fun createForVideoEncoding(format: Format): Codec = asli.createForVideoEncoding(
        if (fps > 0f && format.frameRate > fps) format.buildUpon().setFrameRate(fps).build() else format
    )

    override fun audioNeedsEncoding() = asli.audioNeedsEncoding()
    override fun videoNeedsEncoding() = asli.videoNeedsEncoding()

    companion object {
        /** false hanya bila HP menyatakan tegas encoder hardware-nya tidak sanggup. */
        fun hardwareSanggup(lebar: Int, tinggi: Int, fps: Float): Boolean {
            if (Build.VERSION.SDK_INT < 29 || fps <= 31f) return true
            return try {
                val titik = MediaCodecList(MediaCodecList.REGULAR_CODECS).codecInfos
                    .filter { it.isEncoder && it.isHardwareAccelerated && MediaFormat.MIMETYPE_VIDEO_AVC in it.supportedTypes }
                    .flatMap { it.getCapabilitiesForType(MediaFormat.MIMETYPE_VIDEO_AVC).videoCapabilities.supportedPerformancePoints.orEmpty() }
                val minta = PerformancePoint(lebar, tinggi, kotlin.math.round(fps).toInt())
                titik.isEmpty() || titik.any { it.covers(minta) }
            } catch (t: Throwable) { true }
        }
    }
}
