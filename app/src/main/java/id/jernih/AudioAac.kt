package id.jernih

import android.content.Context
import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaCodecInfo
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import android.net.Uri
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** Hitungan garis waktu audio (tanpa Android) supaya bisa diuji unit. */
object GarisAudio {
    /**
     * Selisih antara posisi seharusnya (dari stempel waktu sumber) dan jumlah sampel yang sudah ditulis.
     * Positif: ada celah, isi dengan hening sebanyak itu. Negatif: tumpang tindih, buang sebanyak itu.
     * Geseran kecil (di bawah 20 ms) diabaikan supaya suara tetap tersambung tanpa bunyi klik.
     */
    fun selisih(ptsUs: Long, rate: Int, ditulis: Long): Long {
        val beda = ptsUs * rate / 1_000_000L - ditulis
        return if (kotlin.math.abs(beda) <= rate / 50) 0L else beda
    }
}

/**
 * Mengubah audio sumber apa pun yang bisa dibaca HP (AAC, MP3, Opus, dan lain-lain) menjadi AAC
 * dengan garis waktu yang utuh, supaya suara tidak hilang atau terputus setelah FPS dinaikkan.
 */
object AudioAac {
    fun buat(ctx: Context, uri: Uri, keluar: File, batasUs: Long, batal: () -> Boolean) {
        val ext = MediaExtractor()
        var dek: MediaCodec? = null
        var enk: MediaCodec? = null
        var mux: MediaMuxer? = null
        try {
            ext.setDataSource(ctx, uri, null)
            val jalur = (0 until ext.trackCount).firstOrNull {
                ext.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true
            } ?: throw IllegalStateException("Tidak ada audio")
            val fm = ext.getTrackFormat(jalur)
            ext.selectTrack(jalur)
            val mime = fm.getString(MediaFormat.KEY_MIME)!!
            // MP3 tidak memakai data awal (csd). Sebagian HP membawa csd kosong dari wadah MP4
            // yang membuat decoder MP3 gagal, jadi formatnya disusun ulang dari nol.
            val formatDekoder = if (mime != MediaFormat.MIMETYPE_AUDIO_MPEG) fm else MediaFormat.createAudioFormat(
                mime, fm.getInteger(MediaFormat.KEY_SAMPLE_RATE), fm.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
            )
            val d = MediaCodec.createDecoderByType(mime)
            dek = d
            d.configure(formatDekoder, null, null, 0)
            d.start()
            val m = MediaMuxer(keluar.absolutePath, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4)
            mux = m

            var rateAsal = 0
            var kanalAsal = 0
            var float = false
            var lompat = 1          // 2 atau 4 bila sumber di atas 48 kHz
            var rate = 0
            var kanal = 0
            var ditulis = 0L        // jumlah sampel per kanal yang sudah masuk antrean
            val antre = ArrayDeque<ByteArray>()
            var posisi = 0          // posisi baca pada potongan terdepan
            var diberi = 0L         // jumlah sampel per kanal yang sudah masuk encoder
            var masukSelesai = false
            var dekSelesai = false
            var enkSelesai = false
            var enkMasukSelesai = false
            var trek = -1
            val info = MediaCodec.BufferInfo()
            var terakhirMaju = System.currentTimeMillis()

            fun siapkanEncoder(f: MediaFormat) {
                if (enk != null) return
                rateAsal = f.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                kanalAsal = f.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                float = f.containsKey(MediaFormat.KEY_PCM_ENCODING) &&
                    f.getInteger(MediaFormat.KEY_PCM_ENCODING) == AudioFormat.ENCODING_PCM_FLOAT
                while (rateAsal / lompat > 48_000) lompat *= 2
                rate = rateAsal / lompat
                kanal = kanalAsal.coerceIn(1, 2)
                val o = MediaFormat.createAudioFormat(MediaFormat.MIMETYPE_AUDIO_AAC, rate, kanal)
                o.setInteger(MediaFormat.KEY_AAC_PROFILE, MediaCodecInfo.CodecProfileLevel.AACObjectLC)
                o.setInteger(MediaFormat.KEY_BIT_RATE, 96_000 * kanal)
                o.setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 16 * 1024)
                val e = MediaCodec.createEncoderByType(MediaFormat.MIMETYPE_AUDIO_AAC)
                enk = e
                e.configure(o, null, null, MediaCodec.CONFIGURE_FLAG_ENCODE)
                e.start()
            }

            /** PCM decoder -> 16 bit, maksimal stereo, laju sudah diturunkan bila perlu. */
            fun keStereo16(buf: ByteBuffer): ByteArray {
                val b = buf.order(ByteOrder.nativeOrder())
                val lebar = if (float) 4 else 2
                val n = b.remaining() / (lebar * kanalAsal) / lompat
                val o = ByteBuffer.allocate(n * kanal * 2).order(ByteOrder.nativeOrder())
                val awal = b.position()
                for (i in 0 until n) for (k in 0 until kanal) {
                    val p = awal + (i * lompat * kanalAsal + k) * lebar
                    o.putShort(if (float) (b.getFloat(p).coerceIn(-1f, 1f) * 32767f).toInt().toShort() else b.getShort(p))
                }
                return o.array()
            }

            while (!enkSelesai) {
                if (batal()) return
                var maju = false
                if (!masukSelesai) {
                    val i = d.dequeueInputBuffer(0)
                    if (i >= 0) {
                        val n = ext.readSampleData(d.getInputBuffer(i)!!, 0)
                        val t = ext.sampleTime
                        if (n < 0 || t > batasUs) {
                            d.queueInputBuffer(i, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                            masukSelesai = true
                        } else {
                            d.queueInputBuffer(i, 0, n, t, 0)
                            ext.advance()
                        }
                        maju = true
                    }
                }
                // Antrean dibatasi supaya memori tidak menumpuk bila encoder lebih lambat.
                if (!dekSelesai && antre.size < 32) {
                    val i = d.dequeueOutputBuffer(info, 2_000)
                    if (i == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                        siapkanEncoder(d.outputFormat); maju = true
                    } else if (i >= 0) {
                        if (info.size > 0) {
                            siapkanEncoder(d.outputFormat)
                            val buf = d.getOutputBuffer(i)!!
                            buf.position(info.offset); buf.limit(info.offset + info.size)
                            var pcm = keStereo16(buf)
                            val beda = GarisAudio.selisih(info.presentationTimeUs, rate, ditulis)
                            if (beda > 0) {
                                var sisa = minOf(beda, rate * 60L)
                                while (sisa > 0) {
                                    val s = minOf(sisa, 4096L).toInt()
                                    antre.addLast(ByteArray(s * kanal * 2)); ditulis += s; sisa -= s
                                }
                            } else if (beda < 0) {
                                val buang = minOf(-beda * kanal * 2, pcm.size.toLong()).toInt()
                                pcm = pcm.copyOfRange(buang, pcm.size)
                            }
                            if (pcm.isNotEmpty()) { antre.addLast(pcm); ditulis += pcm.size / (kanal * 2) }
                        }
                        d.releaseOutputBuffer(i, false)
                        if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) dekSelesai = true
                        maju = true
                    }
                }
                val e = enk
                if (e == null) {
                    if (dekSelesai) throw IllegalStateException("Audio tidak berisi suara yang bisa dibaca")
                } else {
                    if (!enkMasukSelesai && (antre.isNotEmpty() || dekSelesai)) {
                        val i = e.dequeueInputBuffer(0)
                        if (i >= 0) {
                            val buf = e.getInputBuffer(i)!!
                            buf.clear()
                            val pts = diberi * 1_000_000L / rate
                            var isi = 0
                            while (antre.isNotEmpty() && buf.remaining() >= kanal * 2) {
                                val depan = antre.first()
                                val n = minOf(depan.size - posisi, buf.remaining() / (kanal * 2) * (kanal * 2))
                                buf.put(depan, posisi, n)
                                posisi += n; isi += n
                                if (posisi >= depan.size) { antre.removeFirst(); posisi = 0 }
                            }
                            diberi += isi / (kanal * 2)
                            val akhir = dekSelesai && antre.isEmpty() && isi == 0
                            e.queueInputBuffer(i, 0, isi, pts, if (akhir) MediaCodec.BUFFER_FLAG_END_OF_STREAM else 0)
                            if (akhir) enkMasukSelesai = true
                            maju = true
                        }
                    }
                    val o = e.dequeueOutputBuffer(info, 2_000)
                    if (o == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                        trek = m.addTrack(e.outputFormat); m.start(); maju = true
                    } else if (o >= 0) {
                        if (info.flags and MediaCodec.BUFFER_FLAG_CODEC_CONFIG == 0 && info.size > 0 && trek >= 0) {
                            val buf = e.getOutputBuffer(o)!!
                            buf.position(info.offset); buf.limit(info.offset + info.size)
                            m.writeSampleData(trek, buf, info)
                        }
                        e.releaseOutputBuffer(o, false)
                        if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) enkSelesai = true
                        maju = true
                    }
                }
                if (maju) terakhirMaju = System.currentTimeMillis()
                else if (System.currentTimeMillis() - terakhirMaju > 10_000) throw IllegalStateException("Konversi audio macet")
            }
            m.stop()
        } finally {
            try { dek?.release() } catch (t: Throwable) { }
            try { enk?.release() } catch (t: Throwable) { }
            try { mux?.release() } catch (t: Throwable) { }
            ext.release()
        }
    }
}
