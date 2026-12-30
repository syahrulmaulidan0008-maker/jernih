package id.jernih

import android.graphics.Bitmap
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

data class Atur(val tajam: Int, val detail: Int, val noise: Int, val kontras: Int, val warna: Int)

object Enhancer {
    fun skala(src: Bitmap, w: Int, h: Int): Bitmap {
        val tw = max(1, w)
        val th = max(1, h)
        if (src.width == tw && src.height == th) {
            return if (src.config == Bitmap.Config.ARGB_8888) src else src.copy(Bitmap.Config.ARGB_8888, false)
        }
        // Saat memperbesar (2x/4x), gunakan bikubik Catmull-Rom agar halus dan bebas kotak piksel.
        if (tw > src.width || th > src.height) {
            return skalaBikubik(src, tw, th)
        }
        var cur = src
        while (cur.width >= tw * 2 && cur.height >= th * 2) cur = ganti(cur, src, cur.width / 2, cur.height / 2)
        if (cur.width != tw || cur.height != th) cur = ganti(cur, src, tw, th)
        return if (cur.config == Bitmap.Config.ARGB_8888) cur else {
            val c = cur.copy(Bitmap.Config.ARGB_8888, false)
            if (cur !== src) cur.recycle()
            c
        }
    }

    private fun ganti(cur: Bitmap, asal: Bitmap, w: Int, h: Int): Bitmap {
        val n = Bitmap.createScaledBitmap(cur, max(1, w), max(1, h), true)
        if (cur !== asal && cur !== n) cur.recycle()
        return n
    }

    /**
     * Pembesaran Catmull-Rom (bikubik tajam) dengan pembatasan min/maks 2x2 tetangga terdekat
     * supaya tepi tetap tegas, gradasi halus, dan tidak muncul halo/piksel kotak.
     */
    private fun skalaBikubik(src: Bitmap, tw: Int, th: Int): Bitmap {
        val sw = src.width
        val sh = src.height
        val s8 = if (src.config == Bitmap.Config.ARGB_8888) src else src.copy(Bitmap.Config.ARGB_8888, false)
        val sp = IntArray(sw * sh)
        s8.getPixels(sp, 0, sw, 0, 0, sw, sh)
        if (s8 !== src) s8.recycle()
        val dst = IntArray(tw * th)
        val sx = sw.toFloat() / tw
        val sy = sh.toFloat() / th

        fun catmull(f: Float, wOut: FloatArray) {
            val f2 = f * f
            val f3 = f2 * f
            wOut[0] = -0.5f * f3 + f2 - 0.5f * f
            wOut[1] = 1.5f * f3 - 2.5f * f2 + 1.0f
            wOut[2] = -1.5f * f3 + 2.0f * f2 + 0.5f * f
            wOut[3] = 0.5f * f3 - 0.5f * f2
        }

        val wxTable = Array(tw) { FloatArray(4) }
        val ixTable = IntArray(tw)
        for (x in 0 until tw) {
            val fx = (x + 0.5f) * sx - 0.5f
            val ix = kotlin.math.floor(fx.toDouble()).toInt()
            ixTable[x] = ix
            catmull(fx - ix, wxTable[x])
        }
        val wy = FloatArray(4)
        for (y in 0 until th) {
            val fy = (y + 0.5f) * sy - 0.5f
            val iy = kotlin.math.floor(fy.toDouble()).toInt()
            catmull(fy - iy, wy)
            val y0 = (iy - 1).coerceIn(0, sh - 1)
            val y1 = iy.coerceIn(0, sh - 1)
            val y2 = (iy + 1).coerceIn(0, sh - 1)
            val y3 = (iy + 2).coerceIn(0, sh - 1)
            val rowOff = y * tw
            for (x in 0 until tw) {
                val ix = ixTable[x]
                val wx = wxTable[x]
                val x0 = (ix - 1).coerceIn(0, sw - 1)
                val x1 = ix.coerceIn(0, sw - 1)
                val x2 = (ix + 1).coerceIn(0, sw - 1)
                val x3 = (ix + 2).coerceIn(0, sw - 1)

                var r = 0f; var g = 0f; var b = 0f
                val ys = intArrayOf(y0, y1, y2, y3)
                for (j in 0..3) {
                    val ro = ys[j] * sw
                    val p0 = sp[ro + x0]; val p1 = sp[ro + x1]; val p2 = sp[ro + x2]; val p3 = sp[ro + x3]
                    val wj = wy[j]
                    val rr = ((p0 shr 16) and 255) * wx[0] + ((p1 shr 16) and 255) * wx[1] + ((p2 shr 16) and 255) * wx[2] + ((p3 shr 16) and 255) * wx[3]
                    val gg = ((p0 shr 8) and 255) * wx[0] + ((p1 shr 8) and 255) * wx[1] + ((p2 shr 8) and 255) * wx[2] + ((p3 shr 8) and 255) * wx[3]
                    val bb = (p0 and 255) * wx[0] + (p1 and 255) * wx[1] + (p2 and 255) * wx[2] + (p3 and 255) * wx[3]
                    r += rr * wj; g += gg * wj; b += bb * wj
                }
                // Batasi ke min/maks 2x2 tetangga terdekat agar tidak ada ringing/halo.
                val c00 = sp[y1 * sw + x1]; val c10 = sp[y1 * sw + x2]
                val c01 = sp[y2 * sw + x1]; val c11 = sp[y2 * sw + x2]
                val rMin = min(min((c00 shr 16) and 255, (c10 shr 16) and 255), min((c01 shr 16) and 255, (c11 shr 16) and 255)).toFloat()
                val rMax = max(max((c00 shr 16) and 255, (c10 shr 16) and 255), max((c01 shr 16) and 255, (c11 shr 16) and 255)).toFloat()
                val gMin = min(min((c00 shr 8) and 255, (c10 shr 8) and 255), min((c01 shr 8) and 255, (c11 shr 8) and 255)).toFloat()
                val gMax = max(max((c00 shr 8) and 255, (c10 shr 8) and 255), max((c01 shr 8) and 255, (c11 shr 8) and 255)).toFloat()
                val bMin = min(min(c00 and 255, c10 and 255), min(c01 and 255, c11 and 255)).toFloat()
                val bMax = max(max(c00 and 255, c10 and 255), max(c01 and 255, c11 and 255)).toFloat()
                dst[rowOff + x] = -0x1000000 or
                    (r.coerceIn(rMin, rMax).roundToInt() shl 16) or
                    (g.coerceIn(gMin, gMax).roundToInt() shl 8) or
                    b.coerceIn(bMin, bMax).roundToInt()
            }
        }
        return Bitmap.createBitmap(dst, tw, th, Bitmap.Config.ARGB_8888)
    }

    fun jernihkan(src: Bitmap, p: Atur, w: Int, h: Int): Bitmap {
        // 1. Bersihkan noise/blok JPEG pada resolusi SUMBER sebelum diperbesar agar blok tidak ikut membesar.
        val bersih: Bitmap
        if (p.noise > 0 && src.width >= 6 && src.height >= 6) {
            val s8 = if (src.config == Bitmap.Config.ARGB_8888) src else src.copy(Bitmap.Config.ARGB_8888, false)
            val sa = IntArray(s8.width * s8.height)
            s8.getPixels(sa, 0, s8.width, 0, 0, s8.width, s8.height)
            val sw = s8.width
            val sh = s8.height
            if (s8 !== src) s8.recycle()
            saring(sa, sw, sh, p.noise)
            bersih = Bitmap.createBitmap(sa, sw, sh, Bitmap.Config.ARGB_8888)
        } else {
            bersih = src
        }

        val base = skala(bersih, w, h)
        if (bersih !== src && bersih !== base) bersih.recycle()
        val bw = base.width
        val bh = base.height
        val a = IntArray(bw * bh)
        base.getPixels(a, 0, bw, 0, 0, bw, bh)
        if (base !== src) base.recycle()

        // Jika diperbesar dan peredam noise aktif, lakukan penghalusan ringan tambahan di resolusi target
        // agar gradasi benar-benar mulus tanpa sisa kotak piksel.
        if ((bw > src.width || bh > src.height) && p.noise > 15) {
            saring(a, bw, bh, (p.noise * 0.4f).roundToInt())
        }

        val rad = max(1, max(bw, bh) / 1400)
        val y = ByteArray(bw * bh)
        for (i in a.indices) {
            val c = a[i]
            y[i] = ((((c shr 16) and 255) * 77 + ((c shr 8) and 255) * 150 + (c and 255) * 29) shr 8).toByte()
        }
        val b2 = if (p.detail > 0) kabur(y, bw, bh, rad * 5) else y
        // Penajam adaptif kontras (gaya CAS 5 titik) + detail halus + kontras + saturasi.
        val shCas = (p.tajam / 100f * 1.25f).coerceIn(0f, 1.35f)
        val puncakCas = -1f / (8f - 3f * min(1f, shCas * 0.85f))
        val dt = p.detail / 100f * 1.05f
        val ct = 1f + p.kontras / 100f * 0.38f
        val sa = 1f + p.warna / 100f * 0.55f
        for (py in 0 until bh) {
            val ym = max(0, py - 1) * bw
            val y0 = py * bw
            val yp = min(bh - 1, py + 1) * bw
            for (px in 0 until bw) {
                val i = y0 + px
                val xm = max(0, px - 1)
                val xp = min(bw - 1, px + 1)
                val ye = (y[i].toInt() and 255) / 255f
                val yb = (y[ym + px].toInt() and 255) / 255f
                val yh = (y[y0 + xp].toInt() and 255) / 255f
                val yd = (y[y0 + xm].toInt() and 255) / 255f
                val yf = (y[yp + px].toInt() and 255) / 255f
                val mn = min(min(min(yd, ye), min(yf, yb)), yh)
                val mx = max(max(max(yd, ye), max(yf, yb)), yh)
                val amp = kotlin.math.sqrt((min(mn, 1f - mx) / max(mx, 0.0001f)).coerceIn(0f, 1f))
                val wt = amp * puncakCas * shCas
                val casY = ((yb + yh + yd + yf) * wt + ye) / (1f + 4f * wt)
                val dCas = (casY - ye) * 255f
                val d2 = if (p.detail > 0) ((y[i].toInt() and 255) - (b2[i].toInt() and 255)).toFloat().coerceIn(-48f, 48f) else 0f
                val dl = dCas + dt * d2
                val c = a[i]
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
        }
        return Bitmap.createBitmap(a, bw, bh, Bitmap.Config.ARGB_8888)
    }

    // Filter bilateral penuh 5x5 yang menjaga tepi: menghaluskan noise, bintik, dan blok JPEG
    // pada kulit/langit/latar tanpa mengaburkan batas objek.
    private fun saring(a: IntArray, w: Int, h: Int, amount: Int) {
        if (amount <= 0 || w < 6 || h < 6) return
        val k = (amount / 100f).coerceIn(0f, 1f)
        val tau = 10f + 36f * k
        val inv = 1f / (tau * tau)
        val campur = 0.55f + 0.45f * k
        val s = a.copyOf()
        // Bobot spasial Gaussian 5x5 (sigma ~ 1.4)
        val sw5 = floatArrayOf(
            0.37f, 0.61f, 0.72f, 0.61f, 0.37f,
            0.61f, 0.88f, 1.00f, 0.88f, 0.61f,
            0.72f, 1.00f, 1.00f, 1.00f, 0.72f,
            0.61f, 0.88f, 1.00f, 0.88f, 0.61f,
            0.37f, 0.61f, 0.72f, 0.61f, 0.37f
        )
        for (y in 2 until h - 2) {
            for (x in 2 until w - 2) {
                val i = y * w + x
                val c = s[i]
                val cr = (c shr 16) and 255
                val cg = (c shr 8) and 255
                val cb = c and 255
                var sr = cr.toFloat()
                var sg = cg.toFloat()
                var sb = cb.toFloat()
                var sw = 1f
                var idx = 0
                for (dy in -2..2) {
                    val row = (y + dy) * w + x
                    for (dx in -2..2) {
                        val spW = sw5[idx++]
                        if (dx == 0 && dy == 0) continue
                        val q = s[row + dx]
                        val qr = (q shr 16) and 255
                        val qg = (q shr 8) and 255
                        val qb = q and 255
                        val d = (abs(qr - cr) + abs(qg - cg) + abs(qb - cb)) / 3f
                        val wt = spW / (1f + d * d * inv)
                        sr += qr * wt
                        sg += qg * wt
                        sb += qb * wt
                        sw += wt
                    }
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
