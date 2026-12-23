package id.jernih

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PenaikFpsTest {
    @Test
    fun ukuranAsliDipertahankan() {
        assertEquals(1080 to 1920, NaikFpsRumus.ukuranKeluaran(1080, 1920, 0, 0, 0))
        assertEquals(1920 to 1080, NaikFpsRumus.ukuranKeluaran(1920, 1080, 0, 0, 0))
    }

    @Test
    fun sisiPendekMengubahResolusiTanpaMengubahRasio() {
        assertEquals(720 to 1280, NaikFpsRumus.ukuranKeluaran(1080, 1920, 0, 0, 720))
        assertEquals(1280 to 720, NaikFpsRumus.ukuranKeluaran(1920, 1080, 0, 0, 720))
    }

    @Test
    fun rasioDipilihBebas() {
        assertEquals(1080 to 1080, NaikFpsRumus.ukuranKeluaran(1080, 1920, 1, 1, 0))
        assertEquals(1280 to 720, NaikFpsRumus.ukuranKeluaran(1080, 1920, 16, 9, 720))
        assertEquals(1080 to 1920, NaikFpsRumus.ukuranKeluaran(1920, 1080, 9, 16, 1080))
        assertEquals(1080 to 1350, NaikFpsRumus.ukuranKeluaran(1080, 1920, 4, 5, 0))
    }

    @Test
    fun ukuranSelaluGenapDanSejajar() {
        val (w, h) = NaikFpsRumus.ukuranKeluaran(1080, 1920, 0, 0, 0, 16, 16)
        assertEquals(1072, w)
        assertEquals(1920, h)
        val (a, b) = NaikFpsRumus.ukuranKeluaran(1001, 777, 0, 0, 0)
        assertTrue(a % 2 == 0 && b % 2 == 0)
    }

    @Test
    fun sisiTerpanjangDibatasi4096() {
        assertEquals(4096 to 2048, NaikFpsRumus.ukuranKeluaran(8000, 4000, 0, 0, 0))
    }

    @Test
    fun petaIsiMemotongSisiYangBerlebih() {
        val p = NaikFpsRumus.peta(true, 1080, 1920, 1080, 1080)
        assertEquals(1f, p[2], 1e-4f)
        assertEquals(0.5625f, p[3], 1e-4f)
        assertEquals(0f, p[0], 1e-4f)
        assertEquals(0.21875f, p[1], 1e-4f)
    }

    @Test
    fun petaPasMemberiBarHitam() {
        val p = NaikFpsRumus.peta(false, 1080, 1920, 1080, 1080)
        assertEquals(1.7778f, p[2], 1e-3f)
        assertEquals(1f, p[3], 1e-4f)
        assertEquals(-0.3889f, p[0], 1e-3f)
        assertEquals(0f, p[1], 1e-4f)
    }

    @Test
    fun petaSamaRasioTidakBerubah() {
        for (isi in listOf(true, false)) {
            val p = NaikFpsRumus.peta(isi, 1080, 1920, 720, 1280)
            assertArrayEquals(floatArrayOf(0f, 0f, 1f, 1f), p, 1e-4f)
        }
    }

    @Test
    fun jadwalTigaPuluhKeEnamPuluh() {
        val j = NaikFpsRumus.antara(0L, 33_333L, 0L, 60)
        assertArrayEquals(longArrayOf(0L, 16_667L), j.waktuUs)
        assertEquals(0f, j.frac[0], 1e-4f)
        assertEquals(0.5f, j.frac[1], 0.001f)
        assertEquals(2L, j.kBaru)
    }

    @Test
    fun jadwalTigaPuluhKeSembilanPuluh() {
        val j = NaikFpsRumus.antara(0L, 33_333L, 0L, 90)
        assertEquals(3, j.waktuUs.size)
        assertEquals(1f / 3f, j.frac[1], 0.001f)
        assertEquals(2f / 3f, j.frac[2], 0.001f)
        assertEquals(3L, j.kBaru)
    }

    @Test
    fun jumlahFrameKeluaranSesuaiRasioFps() {
        var k = 0L
        var total = 0
        for (i in 0 until 10) {
            val j = NaikFpsRumus.antara(i * 33_333L, (i + 1) * 33_333L, k, 60)
            total += j.waktuUs.size
            k = j.kBaru
        }
        assertEquals(20, total)
    }

    @Test
    fun jadwalBerkesinambunganAntarPasangan() {
        val a = NaikFpsRumus.antara(0L, 33_333L, 0L, 60)
        val b = NaikFpsRumus.antara(33_333L, 66_666L, a.kBaru, 60)
        assertEquals(33_333L, b.waktuUs[0])
        assertEquals(0f, b.frac[0], 1e-4f)
    }

    @Test
    fun bitrateMengikutiSumberDanPiksel() {
        assertTrue(NaikFpsRumus.bitrate(1920, 1080, 60, 17_000_000L) >= 21_000_000)
        assertEquals(1_000_000, NaikFpsRumus.bitrate(320, 240, 24, 0L))
        assertTrue(NaikFpsRumus.bitrate(1920, 1080, 60, 0L) in 8_000_000..9_500_000)
    }

    @Test
    fun pembacaFpsMenghitungEnamPuluh() {
        val t = LongArray(421) { it * 16_667L }
        val u = FpsBaca.ukur(t)
        assertEquals(60.0, u.fpsRata, 0.05)
        assertEquals(60.0, u.fpsMedian, 0.05)
        assertEquals(421, u.frame)
    }

    @Test
    fun pembacaFpsTidakPeduliUrutan() {
        val t = LongArray(61) { it * 33_333L }.toList().shuffled(java.util.Random(4)).toLongArray()
        val u = FpsBaca.ukur(t)
        assertEquals(30.0, u.fpsRata, 0.05)
    }

    @Test
    fun pembacaFpsMenolakDataTerlaluSedikit() {
        val u = FpsBaca.ukur(longArrayOf(0L))
        assertEquals(0.0, u.fpsRata, 0.0)
        assertEquals(1, u.frame)
    }

    @Test
    fun kelancaranSeratusPersenBilaSelangRata() {
        val t = LongArray(121) { it * 16_667L }
        assertEquals(100.0, FpsBaca.ukur(t).stabilPersen, 1e-9)
    }

    @Test
    fun kelancaranTurunBilaAdaFrameJatuh() {
        // Setiap frame kesepuluh jatuh: selang di tempat itu dua kali lipat.
        val daftar = ArrayList<Long>()
        var waktu = 0L
        for (i in 0 until 100) {
            daftar.add(waktu)
            waktu += if (i % 10 == 9) 33_334L else 16_667L
        }
        val u = FpsBaca.ukur(daftar.toLongArray())
        assertTrue("stabil=${u.stabilPersen}", u.stabilPersen in 85.0..95.0)
        assertTrue(u.deltaMaks > 2 * u.deltaMin - 10)
    }

    @Test
    fun jendelaPasMenyisakanBarHitamDiKiriKanan() {
        val j = NaikFpsRumus.jendela(false, 1080, 1920, 1080, 1080)
        assertEquals(0.21875f, j[0], 1e-3f)
        assertEquals(0.78125f, j[1], 1e-3f)
        assertEquals(0f, j[2], 1e-4f)
        assertEquals(1f, j[3], 1e-4f)
        assertEquals(0f, j[4], 1e-4f)
        assertEquals(1f, j[5], 1e-4f)
    }

    @Test
    fun jendelaIsiMemotongSumberDiAtasDanBawah() {
        val j = NaikFpsRumus.jendela(true, 1080, 1920, 1080, 1080)
        assertEquals(0f, j[0], 1e-4f)
        assertEquals(1f, j[1], 1e-4f)
        assertEquals(0.21875f, j[6], 1e-3f)
        assertEquals(0.78125f, j[7], 1e-3f)
    }

    @Test
    fun jendelaRasioSamaMemenuhiSemuanya() {
        for (isi in listOf(true, false)) {
            val j = NaikFpsRumus.jendela(isi, 1080, 1920, 720, 1280)
            assertArrayEquals(floatArrayOf(0f, 1f, 0f, 1f, 0f, 1f, 0f, 1f), j, 1e-4f)
        }
    }

    @Test
    fun tanggaResolusiTurunBertahapTanpaMenyentuhFps() {
        assertEquals(listOf(1080, 900, 720, 540, 480), NaikFpsRumus.tanggaSisi(1080, 1080))
        assertEquals(listOf(0, 900, 720, 540, 480), NaikFpsRumus.tanggaSisi(0, 1080))
        assertEquals(listOf(2160, 1440, 1080, 900, 720), NaikFpsRumus.tanggaSisi(2160, 2160))
        assertEquals(listOf(480, 360), NaikFpsRumus.tanggaSisi(480, 480))
        assertEquals(listOf(360), NaikFpsRumus.tanggaSisi(360, 360))
    }

    @Test
    fun tanggaResolusiMulaiDariUkuranSumberBilaAsli() {
        assertEquals(listOf(0, 540, 480, 360), NaikFpsRumus.tanggaSisi(0, 720))
    }

    @Test
    fun laporanDipotongDariDepanBukanBelakang() {
        val panjang = "a".repeat(100) + "GALAT-TERBARU"
        val hasil = Diagnostik.potongAkhir(panjang, 20)
        assertTrue(hasil.endsWith("GALAT-TERBARU"))
        assertTrue(hasil.length < panjang.length + 20)
        assertEquals("pendek", Diagnostik.potongAkhir("pendek", 20))
    }
}
