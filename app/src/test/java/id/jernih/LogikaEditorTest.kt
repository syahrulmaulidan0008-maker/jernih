package id.jernih

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LogikaEditorTest {
    private fun s(posA: Long, posB: Long, bMain: Boolean = true, siap: Boolean = true, usai: Boolean = false, aMain: Boolean = true) =
        LogikaEditor.sinkronkan(posA, posB, bMain, siap, usai, aMain)

    @Test
    fun sinkronBerjalanSelarasTidakSeek() {
        val k = s(10_000, 10_050)
        assertEquals(-1L, k.seekKe); assertFalse(k.mainkan); assertFalse(k.jeda)
    }

    @Test
    fun sinkronMenyalakanPemutarAsliBilaBelumBerjalan() {
        val k = s(10_000, 10_000, aMain = false)
        assertTrue(k.mainkan); assertEquals(-1L, k.seekKe)
    }

    @Test
    fun sinkronMenarikPemutarAsliBilaMelenceng() {
        assertEquals(12_000L, s(11_800, 12_000).seekKe)
        assertEquals(-1L, s(11_840, 12_000).seekKe)   // tepat 160 ms masih ditoleransi
        assertEquals(12_000L, s(11_839, 12_000).seekKe)
    }

    @Test
    fun sinkronSaatJedaLebihKetat() {
        val k = s(5_000, 5_100, bMain = false, aMain = true)
        assertTrue(k.jeda); assertEquals(5_100L, k.seekKe)
        assertEquals(-1L, s(5_000, 5_050, bMain = false, aMain = false).seekKe)
        assertFalse(s(5_000, 5_050, bMain = false, aMain = false).jeda)
    }

    @Test
    fun sinkronSaatMenyanggaMenjedaPemutarAsli() {
        val k = s(5_000, 5_000, bMain = true, siap = false, aMain = true)
        assertTrue(k.jeda); assertFalse(k.mainkan)
    }

    @Test
    fun sinkronSaatSelesaiTidakMenarikMundur() {
        val k = s(30_000, 45_000, bMain = true, usai = true, aMain = true)
        assertTrue(k.jeda); assertEquals(-1L, k.seekKe)
    }

    @Test
    fun zonaSentuh() {
        val z = { x: Float, y: Float, durasi: Boolean ->
            LogikaEditor.zona(x, y, xGaris = 300f, atasVideo = 50f, awalSeek = 500f, adaVideo = true, adaDurasi = durasi, jarakGaris = 60f)
        }
        assertEquals(LogikaEditor.Zona.SEEK, z(100f, 520f, true))
        assertEquals(LogikaEditor.Zona.GARIS, z(330f, 200f, true))
        assertEquals(LogikaEditor.Zona.PUTAR, z(100f, 200f, true))
        // Garis tidak bisa diraih dari strip bawah, dan di atas video bukan zona garis.
        assertEquals(LogikaEditor.Zona.SEEK, z(300f, 500f, true))
        assertEquals(LogikaEditor.Zona.PUTAR, z(300f, 20f, true))
        // Tanpa durasi (belum siap) strip bawah bukan zona seek.
        assertEquals(LogikaEditor.Zona.PUTAR, z(100f, 520f, false))
        assertEquals(LogikaEditor.Zona.PUTAR, LogikaEditor.zona(300f, 200f, 300f, 50f, 500f, adaVideo = false, adaDurasi = true, jarakGaris = 60f))
    }

    @Test
    fun kotakVideoPotretMengikutiTinggi() {
        val (w, h) = LogikaEditor.kotakVideo(656, 588, 1080, 1920)
        assertEquals(588, h); assertEquals(330, w)
    }

    @Test
    fun kotakVideoLanskapMengikutiLebar() {
        val (w, h) = LogikaEditor.kotakVideo(656, 588, 1920, 1080)
        assertEquals(656, w); assertEquals(369, h)
    }

    @Test
    fun kotakVideoTidakPernahMelebihiKartu() {
        for ((vw, vh) in listOf(1080 to 1920, 1920 to 1080, 1000 to 1000, 720 to 1280, 2160 to 3840, 3840 to 2160)) {
            val (w, h) = LogikaEditor.kotakVideo(500, 400, vw, vh)
            assertTrue("$vw x $vh -> $w x $h", w <= 500 && h <= 400 && w > 0 && h > 0)
        }
        assertEquals(0 to 0, LogikaEditor.kotakVideo(0, 400, 1080, 1920))
        assertEquals(0 to 0, LogikaEditor.kotakVideo(500, 400, 0, 0))
    }

    @Test
    fun susunChipMembungkusBaris() {
        val t = LogikaEditor.susunChip(floatArrayOf(100f, 80f, 120f, 90f), 300f, 8f, 40f, bungkus = true, tepi = 2f)
        // 2..102, 110..190 ; chip ke-3 (120) tidak muat di sisa -> baris 2 ; chip ke-4 menyusul.
        assertEquals(0f, t.baris[0]); assertEquals(0f, t.baris[1]); assertEquals(40f, t.baris[2]); assertEquals(40f, t.baris[3])
        assertEquals(2f, t.kiri[0]); assertEquals(110f, t.kiri[1]); assertEquals(2f, t.kiri[2]); assertEquals(130f, t.kiri[3])
        assertEquals(80f, t.tinggiTotal)
    }

    @Test
    fun susunChipTanpaBungkusSatuBaris() {
        val t = LogikaEditor.susunChip(floatArrayOf(100f, 80f, 120f, 90f), 300f, 8f, 40f, bungkus = false, tepi = 2f)
        assertTrue(t.baris.all { it == 0f })
        assertEquals(40f, t.tinggiTotal)
    }

    @Test
    fun susunChipSelaluMenaruhChipPertamaWalauTerlaluLebar() {
        val t = LogikaEditor.susunChip(floatArrayOf(500f, 60f), 300f, 8f, 40f, bungkus = true, tepi = 2f)
        assertEquals(0f, t.baris[0]); assertEquals(2f, t.kiri[0]); assertEquals(40f, t.baris[1])
    }

    @Test
    fun susunChipTidakAdaChipMelewatiLebarBilaMuat() {
        val lebar = floatArrayOf(110f, 70f, 90f, 100f, 80f, 130f)
        val t = LogikaEditor.susunChip(lebar, 320f, 8f, 42f, bungkus = true, tepi = 2f)
        for (i in lebar.indices) assertTrue("chip $i kanan=${t.kiri[i] + lebar[i]}", t.kiri[i] + lebar[i] <= 320f - 2f)
    }

    @Test
    fun susunChipKosong() {
        assertEquals(0f, LogikaEditor.susunChip(floatArrayOf(), 300f, 8f, 40f, true, 2f).tinggiTotal)
    }

    @Test
    fun pecahanSeekDanPosisiGaris() {
        assertEquals(0f, LogikaEditor.pecahanSeek(0f, 400f, 16f))
        assertEquals(1f, LogikaEditor.pecahanSeek(500f, 400f, 16f))
        assertEquals(0.5f, LogikaEditor.pecahanSeek(200f, 400f, 16f), 1e-4f)
        assertEquals(0.03f, LogikaEditor.posisiGaris(-50f, 100f, 300f), 1e-4f)
        assertEquals(0.97f, LogikaEditor.posisiGaris(900f, 100f, 300f), 1e-4f)
        assertEquals(0.5f, LogikaEditor.posisiGaris(250f, 100f, 300f), 1e-4f)
        assertEquals(0.5f, LogikaEditor.posisiGaris(250f, 100f, 0f), 1e-4f)
    }
}
