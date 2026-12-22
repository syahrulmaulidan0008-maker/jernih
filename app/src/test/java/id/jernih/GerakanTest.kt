package id.jernih

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Random

class GerakanTest {
    private fun tekstur(w: Int, h: Int, seed: Long): ByteArray {
        val r = Random(seed)
        var a = FloatArray(w * h) { r.nextFloat() }
        repeat(2) {
            val b = FloatArray(w * h)
            for (y in 0 until h) for (x in 0 until w) {
                var s = 0f
                for (dy in -1..1) for (dx in -1..1) {
                    s += a[(y + dy).coerceIn(0, h - 1) * w + (x + dx).coerceIn(0, w - 1)]
                }
                b[y * w + x] = s / 9f
            }
            a = b
        }
        val mn = a.min()
        val mx = a.max()
        return ByteArray(w * h) { (((a[it] - mn) / (mx - mn)) * 255f).toInt().toByte() }
    }

    /** B(x, y) = A(x - sx, y - sy): isi bergerak sejauh (+sx, +sy). */
    private fun geser(a: ByteArray, w: Int, h: Int, sx: Int, sy: Int): ByteArray =
        ByteArray(w * h) { a[(it / w - sy).coerceIn(0, h - 1) * w + (it % w - sx).coerceIn(0, w - 1)] }

    private fun median(v: List<Float>): Float = v.sorted()[v.size / 2]

    private fun dalam(m: Gerakan.Medan, f: (Int) -> Float): List<Float> {
        val out = ArrayList<Float>()
        for (by in 2 until m.baris - 2) for (bx in 2 until m.kolom - 2) out.add(f(by * m.kolom + bx))
        return out
    }

    @Test
    fun menemukanGeseranKecil() {
        val w = 96
        val h = 72
        val a = tekstur(w, h, 7)
        val m = Gerakan.perkirakan(a, geser(a, w, h, 3, -2), w, h)
        assertEquals(3f, median(dalam(m) { m.vx[it] }), 0.6f)
        assertEquals(-2f, median(dalam(m) { m.vy[it] }), 0.6f)
        assertTrue(median(dalam(m) { m.bobot[it] }) > 0.8f)
    }

    @Test
    fun menemukanGeseranSedang() {
        val w = 128
        val h = 96
        val a = tekstur(w, h, 11)
        val m = Gerakan.perkirakan(a, geser(a, w, h, 8, 5), w, h)
        assertEquals(8f, median(dalam(m) { m.vx[it] }), 0.6f)
        assertEquals(5f, median(dalam(m) { m.vy[it] }), 0.6f)
    }

    @Test
    fun tanpaGerakVektorNolDanBobotPenuh() {
        val w = 64
        val h = 48
        val a = tekstur(w, h, 3)
        val m = Gerakan.perkirakan(a, a.copyOf(), w, h)
        for (i in m.vx.indices) {
            assertEquals(0f, m.vx[i], 0.15f)
            assertEquals(0f, m.vy[i], 0.15f)
            assertEquals(1f, m.bobot[i], 0.01f)
        }
    }

    @Test
    fun geseranMelebihiJangkauanTidakMelampauiBatas() {
        val w = 128
        val h = 64
        val a = tekstur(w, h, 5)
        val m = Gerakan.perkirakan(a, geser(a, w, h, 25, 0), w, h)
        for (v in m.vx) assertTrue("vx=$v", v <= Gerakan.JANGKAU + 0.5f + 1e-3f)
        for (v in m.vy) assertTrue("vy=$v", Math.abs(v) <= Gerakan.JANGKAU + 0.5f + 1e-3f)
    }

    @Test
    fun kemasanMemakaiDelapanBitDenganNolDi128() {
        val m = Gerakan.Medan(2, 1, floatArrayOf(0f, Gerakan.RENTANG), floatArrayOf(0f, -Gerakan.RENTANG), floatArrayOf(0f, 1f))
        val k = Gerakan.kemas(m)
        assertEquals(8, k.size)
        assertEquals(128, k[0].toInt() and 0xFF)
        assertEquals(128, k[1].toInt() and 0xFF)
        assertEquals(0, k[2].toInt() and 0xFF)
        assertEquals(255, k[3].toInt() and 0xFF)
        assertEquals(255, k[4].toInt() and 0xFF)
        assertEquals(0, k[5].toInt() and 0xFF)
        assertEquals(255, k[6].toInt() and 0xFF)
    }

    @Test
    fun ukuranMedanMengikutiBlok() {
        val w = 70
        val h = 33
        val a = tekstur(w, h, 1)
        val m = Gerakan.perkirakan(a, a, w, h)
        assertEquals((w + 7) / 8, m.kolom)
        assertEquals((h + 7) / 8, m.baris)
        assertEquals(m.kolom * m.baris, m.vx.size)
    }

    @Test
    fun menemukanGeseranCepatDalamJangkauan() {
        val w = 160
        val h = 96
        val a = tekstur(w, h, 21)
        val m = Gerakan.perkirakan(a, geser(a, w, h, 14, -9), w, h)
        assertEquals(14f, median(dalam(m) { m.vx[it] }), 0.6f)
        assertEquals(-9f, median(dalam(m) { m.vy[it] }), 0.6f)
    }

    @Test
    fun bobotPenuhSelamaGerakTerkompensasiTidakLebihBuruk() {
        val w = 96
        val h = 72
        val a = tekstur(w, h, 9)
        val m = Gerakan.perkirakan(a, geser(a, w, h, 5, 3), w, h)
        assertTrue(median(dalam(m) { m.bobot[it] }) >= 0.99f)
    }

    @Test
    fun statistikMelaporkanGerakDanKompensasi() {
        val w = 96
        val h = 72
        val a = tekstur(w, h, 13)
        val m = Gerakan.perkirakan(a, geser(a, w, h, 6, 0), w, h)
        val s = Gerakan.statistik(m, 4)
        assertTrue("rata=${s.rataPikselPenuh}", s.rataPikselPenuh in 16f..32f)
        assertTrue(s.blokBergerak > 0.6f)
        assertTrue(s.terkompensasi > 0.8f)
        val diam = Gerakan.statistik(Gerakan.perkirakan(a, a.copyOf(), w, h), 4)
        assertTrue(diam.rataPikselPenuh < 0.5f)
        assertEquals(1f, diam.terkompensasi, 1e-4f)
    }
}
