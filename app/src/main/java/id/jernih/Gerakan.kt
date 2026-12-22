package id.jernih

import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Perkiraan gerak per blok pada citra luma kecil, dipakai untuk menaikkan FPS.
 * Algoritma dan parameternya sama dengan prototipe Python yang sudah diukur (PSNR naik sekitar 15 dB
 * dibanding duplikat atau campur pada gerakan latar, dan tidak pernah lebih buruk dari campuran).
 *
 * Arah vektor: blok di frame A cocok dengan blok di frame B pada posisi (x + vx, y + vy).
 */
object Gerakan {
    const val BLOK = 8
    const val MARGIN = 2
    const val JANGKAU = 16

    /** Vektor dikemas ke 8-bit pada rentang -RENTANG..+RENTANG piksel citra kecil. */
    const val RENTANG = 17f

    private const val MARJ = 0.015f
    private const val LAMBDA = 6f
    private const val JUMLAH_SAMPEL = (BLOK + 2 * MARGIN) * (BLOK + 2 * MARGIN)

    class Medan(
        val kolom: Int,
        val baris: Int,
        val vx: FloatArray,
        val vy: FloatArray,
        /** 0..1: seberapa layak gerak terkompensasi dipakai dibanding campuran statis. */
        val bobot: FloatArray
    )

    private fun sad(a: ByteArray, b: ByteArray, w: Int, h: Int, x0: Int, y0: Int, dx: Int, dy: Int): Int {
        var jumlah = 0
        for (y in y0 - MARGIN until y0 + BLOK + MARGIN) {
            val ya = min(max(y, 0), h - 1)
            val yb = min(max(y + dy, 0), h - 1)
            val barisA = ya * w
            val barisB = yb * w
            for (x in x0 - MARGIN until x0 + BLOK + MARGIN) {
                val xa = min(max(x, 0), w - 1)
                val xb = min(max(x + dx, 0), w - 1)
                jumlah += abs((a[barisA + xa].toInt() and 0xFF) - (b[barisB + xb].toInt() and 0xFF))
            }
        }
        return jumlah
    }

    private fun mediana(v: IntArray, n: Int): Int {
        if (n == 0) return 0
        val t = v.copyOf(n)
        t.sort()
        return if (n % 2 == 1) t[n / 2] else ((t[n / 2 - 1] + t[n / 2]) / 2.0).toInt()
    }

    private fun parabola(cm: Int, c0: Int, cp: Int): Float {
        val d = cm + cp - 2 * c0
        if (d <= 0) return 0f
        return ((cm - cp).toFloat() / (2f * d)).coerceIn(-0.5f, 0.5f)
    }

    private fun median3(src: FloatArray, kol: Int, bar: Int): FloatArray {
        val out = FloatArray(src.size)
        val t = FloatArray(9)
        for (y in 0 until bar) for (x in 0 until kol) {
            var k = 0
            for (dy in -1..1) for (dx in -1..1) {
                val yy = min(max(y + dy, 0), bar - 1)
                val xx = min(max(x + dx, 0), kol - 1)
                t[k++] = src[yy * kol + xx]
            }
            t.sort()
            out[y * kol + x] = t[4]
        }
        return out
    }

    fun perkirakan(a: ByteArray, b: ByteArray, w: Int, h: Int): Medan {
        require(w > 0 && h > 0) { "ukuran citra kecil tidak valid" }
        require(a.size >= w * h && b.size >= w * h) { "ukuran luma tidak cocok" }
        val kol = (w + BLOK - 1) / BLOK
        val bar = (h + BLOK - 1) / BLOK
        val n = kol * bar
        val ix = IntArray(n)
        val iy = IntArray(n)
        val vx = FloatArray(n)
        val vy = FloatArray(n)
        val kandX = IntArray(4)
        val kandY = IntArray(4)
        val langkah = intArrayOf(8, 4, 2, 1, 1)

        for (by in 0 until bar) for (bx in 0 until kol) {
            val i = by * kol + bx
            val x0 = bx * BLOK
            val y0 = by * BLOK

            // Kandidat awal: vektor nol dan tetangga yang sudah dihitung (kiri, atas, kanan-atas).
            var nk = 1
            kandX[0] = 0; kandY[0] = 0
            if (bx > 0) { kandX[nk] = ix[i - 1]; kandY[nk] = iy[i - 1]; nk++ }
            if (by > 0) { kandX[nk] = ix[i - kol]; kandY[nk] = iy[i - kol]; nk++ }
            if (by > 0 && bx < kol - 1) { kandX[nk] = ix[i - kol + 1]; kandY[nk] = iy[i - kol + 1]; nk++ }
            val px = mediana(kandX.copyOfRange(1, nk), nk - 1)
            val py = mediana(kandY.copyOfRange(1, nk), nk - 1)

            var bestX = 0
            var bestY = 0
            var bestC = Float.MAX_VALUE
            for (k in 0 until nk) {
                val c = sad(a, b, w, h, x0, y0, kandX[k], kandY[k]) + LAMBDA * (abs(kandX[k] - px) + abs(kandY[k] - py))
                if (c < bestC) { bestC = c; bestX = kandX[k]; bestY = kandY[k] }
            }
            var cx = bestX
            var cy = bestY
            for (st in langkah) {
                var pindah = false
                var tx = cx
                var ty = cy
                for (sy in -1..1) for (sx in -1..1) {
                    if (sx == 0 && sy == 0) continue
                    val nx = cx + sx * st
                    val ny = cy + sy * st
                    if (abs(nx) > JANGKAU || abs(ny) > JANGKAU) continue
                    val c = sad(a, b, w, h, x0, y0, nx, ny) + LAMBDA * (abs(nx - px) + abs(ny - py))
                    if (c < bestC - 1e-6f) { bestC = c; tx = nx; ty = ny; pindah = true }
                }
                if (pindah) { cx = tx; cy = ty }
            }
            ix[i] = cx
            iy[i] = cy

            // Subpiksel lewat parabola pada kurva SAD (tanpa penalti).
            val c0 = sad(a, b, w, h, x0, y0, cx, cy)
            vx[i] = cx + parabola(sad(a, b, w, h, x0, y0, cx - 1, cy), c0, sad(a, b, w, h, x0, y0, cx + 1, cy))
            vy[i] = cy + parabola(sad(a, b, w, h, x0, y0, cx, cy - 1), c0, sad(a, b, w, h, x0, y0, cx, cy + 1))
        }

        val mx = median3(vx, kol, bar)
        val my = median3(vy, kol, bar)

        // Bobot per blok untuk memadukan gerak terkompensasi dengan campuran statis.
        val bobot = FloatArray(n)
        val skala = JUMLAH_SAMPEL * 255f
        for (by in 0 until bar) for (bx in 0 until kol) {
            val i = by * kol + bx
            val x0 = bx * BLOK
            val y0 = by * BLOK
            val eMc = sad(a, b, w, h, x0, y0, mx[i].roundToInt(), my[i].roundToInt()) / skala
            val eSt = sad(a, b, w, h, x0, y0, 0, 0) / skala
            // Gerak terkompensasi dipakai penuh kecuali galatnya jelas lebih buruk dari campuran statis.
            bobot[i] = (1f - (eMc - eSt) / MARJ).coerceIn(0f, 1f)
        }
        return Medan(kol, bar, mx, my, median3(bobot, kol, bar))
    }

    class Statistik(
        /** Besar gerak rata-rata seluruh blok, dalam piksel citra penuh per frame sumber. */
        val rataPikselPenuh: Float,
        /** Bagian blok yang bergerak (lebih dari 1 piksel citra kecil), 0..1. */
        val blokBergerak: Float,
        /** Dari blok yang bergerak, bagian yang memakai gerak terkompensasi (bobot di atas 0,5), 0..1. */
        val terkompensasi: Float
    )

    fun statistik(m: Medan, skala: Int): Statistik {
        val n = m.vx.size
        if (n == 0) return Statistik(0f, 0f, 0f)
        var jumlah = 0f
        var bergerak = 0
        var baik = 0
        for (i in 0 until n) {
            val besar = kotlin.math.sqrt(m.vx[i] * m.vx[i] + m.vy[i] * m.vy[i])
            jumlah += besar
            if (besar > 1f) {
                bergerak++
                if (m.bobot[i] > 0.5f) baik++
            }
        }
        return Statistik(jumlah / n * skala, bergerak.toFloat() / n, if (bergerak == 0) 1f else baik.toFloat() / bergerak)
    }

    private fun kode(v: Float): Byte = (min(max(v, 0f), 1f) * 255f).roundToInt().toByte()

    /** RGBA per blok, baris 0 lebih dulu: R = vx, G = vy, B = bobot, A = 255. */
    fun kemas(m: Medan): ByteArray {
        val n = m.kolom * m.baris
        val out = ByteArray(n * 4)
        for (i in 0 until n) {
            out[i * 4] = kode(m.vx[i] / RENTANG * 0.5f + 0.5f)
            out[i * 4 + 1] = kode(m.vy[i] / RENTANG * 0.5f + 0.5f)
            out[i * 4 + 2] = kode(m.bobot[i])
            out[i * 4 + 3] = 255.toByte()
        }
        return out
    }
}
