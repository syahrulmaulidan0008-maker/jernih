package id.jernih

import android.graphics.Bitmap
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

data class Atur(val tajam: Int, val detail: Int, val noise: Int, val kontras: Int, val warna: Int)

object Enhancer {
    fun skala(src: Bitmap, w: Int, h: Int): Bitmap {
        var cur = src
        while (cur.width >= w * 2 && cur.height >= h * 2) cur = ganti(cur, src, cur.width / 2, cur.height / 2)
        while (cur.width * 2 <= w && cur.height * 2 <= h) cur = ganti(cur, src, cur.width * 2, cur.height * 2)
        if (cur.width != w || cur.height != h) cur = ganti(cur, src, w, h)
        return cur
    }

    private fun ganti(cur: Bitmap, asal: Bitmap, w: Int, h: Int): Bitmap {
        val n = Bitmap.createScaledBitmap(cur, max(1, w), max(1, h), true)
        if (cur !== asal && cur !== n) cur.recycle()
        return n
    }

    fun jernihkan(src: Bitmap, p: Atur, w: Int, h: Int): Bitmap {
        val base = skala(src, w, h)
        val bw = base.width
        val bh = base.height
        val a = IntArray(bw * bh)
        base.getPixels(a, 0, bw, 0, 0, bw, bh)
        if (base !== src) base.recycle()
        val rad = max(1, max(bw, bh) / 1400)
        saring(a, bw, bh, p.noise, rad)
        val y = ByteArray(bw * bh)
        for (i in a.indices) {
            val c = a[i]
            y[i] = ((((c shr 16) and 255) * 77 + ((c shr 8) and 255) * 150 + (c and 255) * 29) shr 8).toByte()
        }
        val b1 = kabur(y, bw, bh, rad)
        val b2 = if (p.detail > 0) kabur(y, bw, bh, rad * 6) else b1
        val sh = p.tajam / 100f * 2.0f
        val dt = p.detail / 100f * 1.3f
        val ct = 1f + p.kontras / 100f * 0.4f
        val sa = 1f + p.warna / 100f * 0.6f
        val core = 1.5f + 2f * p.noise / 100f
        for (i in a.indices) {
            val c = a[i]
            val yy = (y[i].toInt() and 255).toFloat()
            var d1 = yy - (b1[i].toInt() and 255)
            d1 = if (d1 > core) d1 - core else if (d1 < -core) d1 + core else 0f
            d1 = d1.coerceIn(-48f, 48f)
            val d2 = (yy - (b2[i].toInt() and 255)).coerceIn(-60f, 60f)
            val dl = sh * d1 + dt * d2
            var r = ((c shr 16) and 255) + dl
            var g = ((c shr 8) and 255) + dl
            var b = (c and 255) + dl
            r = (r - 128f) * ct + 128f
            g = (g - 128f) * ct + 128f
            b = (b - 128f) * ct + 128f
            val l = 0.299f * r + 0.587f * g + 0.114f * b
            r = l + (r - l) * sa
            g = l + (g - l) * sa
            b = l + (b - l) * sa
            a[i] = -0x1000000 or
                (r.roundToInt().coerceIn(0, 255) shl 16) or
                (g.roundToInt().coerceIn(0, 255) shl 8) or
                b.roundToInt().coerceIn(0, 255)
        }
        return Bitmap.createBitmap(a, bw, bh, Bitmap.Config.ARGB_8888)
    }

    // Peredam noise yang menjaga tepi: tetangga yang warnanya jauh diberi bobot kecil.
    private fun saring(a: IntArray, w: Int, h: Int, amount: Int, r: Int) {
        if (amount <= 0 || w < 2 * r + 2 || h < 2 * r + 2) return
        val k = amount / 100f
        val tau = 6f + 26f * k
        val inv = 1f / (tau * tau)
        val campur = 0.4f + 0.6f * k
        val s = a.copyOf()
        val ox = intArrayOf(-r, 0, r, -r, r, -r, 0, r)
        val oy = intArrayOf(-r, -r, -r, 0, 0, r, r, r)
        for (y in r until h - r) {
            for (x in r until w - r) {
                val i = y * w + x
                val c = s[i]
                val cr = (c shr 16) and 255
                val cg = (c shr 8) and 255
                val cb = c and 255
                var sr = cr.toFloat()
                var sg = cg.toFloat()
                var sb = cb.toFloat()
                var sw = 1f
                for (n in 0 until 8) {
                    val q = s[i + oy[n] * w + ox[n]]
                    val qr = (q shr 16) and 255
                    val qg = (q shr 8) and 255
                    val qb = q and 255
                    val d = (abs(qr - cr) + abs(qg - cg) + abs(qb - cb)) / 3f
                    val wt = 1f / (1f + d * d * inv)
                    sr += qr * wt
                    sg += qg * wt
                    sb += qb * wt
                    sw += wt
                }
                val nr = cr + (sr / sw - cr) * campur
                val ng = cg + (sg / sw - cg) * campur
                val nb = cb + (sb / sw - cb) * campur
                a[i] = -0x1000000 or
                    (nr.roundToInt().coerceIn(0, 255) shl 16) or
                    (ng.roundToInt().coerceIn(0, 255) shl 8) or
                    nb.roundToInt().coerceIn(0, 255)
            }
        }
    }

    private fun kabur(src: ByteArray, w: Int, h: Int, r: Int): ByteArray {
        val t = ByteArray(w * h)
        val o = ByteArray(w * h)
        boxH(src, t, w, h, r); boxV(t, o, w, h, r)
        boxH(o, t, w, h, r); boxV(t, o, w, h, r)
        return o
    }

    private fun boxH(src: ByteArray, dst: ByteArray, w: Int, h: Int, r: Int) {
        val d = 2 * r + 1
        for (y in 0 until h) {
            val o = y * w
            var sum = 0
            for (i in -r..r) sum += src[o + min(max(i, 0), w - 1)].toInt() and 255
            for (x in 0 until w) {
                dst[o + x] = (sum / d).toByte()
                val add = min(x + r + 1, w - 1)
                val sub = max(x - r, 0)
                sum += (src[o + add].toInt() and 255) - (src[o + sub].toInt() and 255)
            }
        }
    }

    private fun boxV(src: ByteArray, dst: ByteArray, w: Int, h: Int, r: Int) {
        val d = 2 * r + 1
        val col = IntArray(w)
        for (i in -r..r) {
            val o = min(max(i, 0), h - 1) * w
            for (x in 0 until w) col[x] += src[o + x].toInt() and 255
        }
        for (y in 0 until h) {
            val o = y * w
            for (x in 0 until w) dst[o + x] = (col[x] / d).toByte()
            val add = min(y + r + 1, h - 1) * w
            val sub = max(y - r, 0) * w
            for (x in 0 until w) col[x] += (src[add + x].toInt() and 255) - (src[sub + x].toInt() and 255)
        }
    }

    // Menaksir ketajaman dan noise foto, lalu memilih pengaturan yang cocok.
    fun otomatis(src: Bitmap): Atur {
        val k = min(1f, 720f / max(src.width, src.height))
        val b = if (k < 1f) Bitmap.createScaledBitmap(src, max(8, (src.width * k).toInt()), max(8, (src.height * k).toInt()), true) else src
        val w = b.width
        val h = b.height
        val px = IntArray(w * h)
        b.getPixels(px, 0, w, 0, 0, w, h)
        if (b !== src) b.recycle()
        val y = IntArray(w * h)
        for (i in y.indices) {
            val c = px[i]
            y[i] = ((((c shr 16) and 255) * 77 + ((c shr 8) and 255) * 150 + (c and 255) * 29) shr 8)
        }
        val hist = IntArray(1021)
        var sq = 0.0
        var n = 0
        var jum = 0L
        for (yy in 1 until h - 1) {
            for (x in 1 until w - 1) {
                val i = yy * w + x
                val l = 4 * y[i] - y[i - 1] - y[i + 1] - y[i - w] - y[i + w]
                hist[abs(l)]++
                sq += (l * l).toDouble()
                jum += y[i]
                n++
            }
        }
        if (n == 0) return Atur(70, 50, 25, 15, 15)
        var acc = 0
        var med = 0
        for (i in hist.indices) { acc += hist[i]; if (acc >= n / 2) { med = i; break } }
        val sigma = (med / 0.6745f) / 4.47f
        val lapVar = (sq / n).toFloat()
        val gelap = (jum / n) < 80
        val tajam = (92f - min(lapVar, 800f) / 800f * 37f).toInt()
        val noise = (sigma * 7f).coerceIn(10f, 70f).toInt() + if (gelap) 10 else 0
        return Atur(tajam, 55, min(noise, 80), if (gelap) 24 else 16, 16)
    }

    /**
     * Auto preset khusus video. Analisis foto lama sengaja menghasilkan detail dan ketajaman
     * lebih kuat; untuk video itu mudah mempertegas blocking dan membuat noise berkedip antarfame.
     * Pengaturan video dibuat konservatif karena proses encode berikutnya bisa menambah artefak.
     */
    fun otomatisVideo(src: Bitmap): Atur {
        val dasar = otomatis(src)
        return Atur(
            tajam = (dasar.tajam * 0.52f).roundToInt().coerceIn(28, 50),
            detail = (dasar.detail * 0.25f).roundToInt().coerceIn(8, 20),
            noise = (dasar.noise * 0.75f).roundToInt().coerceIn(18, 55),
            kontras = (dasar.kontras * 0.45f).roundToInt().coerceIn(4, 12),
            warna = (dasar.warna * 0.50f).roundToInt().coerceIn(4, 12)
        )
    }
}
