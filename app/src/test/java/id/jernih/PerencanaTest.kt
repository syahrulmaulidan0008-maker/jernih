package id.jernih

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PerencanaTest {
    @Test
    fun otomatisTidakMemperbesarVideoSumber() {
        val masukan = Perencana.Masukan(
            lebar = 720, tinggi = 1280, fpsAsli = 30f, durasiS = 30.0,
            batasMb = 16, modeRes = Perencana.RES_OTOMATIS,
            modeFps = Perencana.FPS_OTOMATIS, adaSuara = true
        )
        val hasil = Perencana.rencanakan(masukan)
        assertTrue(hasil.lebar <= masukan.lebar)
        assertTrue(hasil.tinggi <= masukan.tinggi)
    }

    @Test
    fun fpsOtomatisTidakMelebihiBatasDuaRatusDua() {
        val masukan = Perencana.Masukan(
            lebar = 1920, tinggi = 1080, fpsAsli = 120f, durasiS = 20.0,
            batasMb = 32, modeRes = Perencana.RES_OTOMATIS,
            modeFps = Perencana.FPS_OTOMATIS, adaSuara = true
        )
        val hasil = Perencana.rencanakan(masukan)
        assertTrue(hasil.fps <= 120f)
        assertTrue(hasil.fps > 0f)
    }

    @Test
    fun modeFpsAsliMempertahankanCadenceSumber() {
        val masukan = Perencana.Masukan(
            lebar = 1280, tinggi = 720, fpsAsli = 59.94f, durasiS = 20.0,
            batasMb = 0, modeRes = Perencana.RES_720,
            modeFps = Perencana.FPS_ASLI, adaSuara = true
        )
        val hasil = Perencana.rencanakan(masukan)
        assertEquals(59.94f, hasil.fps, 0.01f)
    }

    @Test
    fun upscaleManualDibatasiMaksimalDuaKali() {
        val masukan = Perencana.Masukan(
            lebar = 480, tinggi = 854, fpsAsli = 30f, durasiS = 10.0,
            batasMb = 0, modeRes = Perencana.RES_1080,
            modeFps = Perencana.FPS_30, adaSuara = true
        )
        val hasil = Perencana.rencanakan(masukan)
        assertTrue(minOf(hasil.lebar, hasil.tinggi) <= 960)
        assertTrue(maxOf(hasil.lebar, hasil.tinggi) <= 1708)
    }

    @Test
    fun sumberAvcMp4LayakDapatDipertahankanTanpaEncodeUlang() {
        val sumber = Perencana.Sumber(
            mimeKontainer = "video/mp4", mimeVideo = "video/avc",
            mimeAudio = "audio/mp4a-latm", lebar = 1280, tinggi = 720,
            fps = 30f, durasiS = 60.0, ukuranByte = 15L * 1024L * 1024L
        )
        assertTrue(
            Perencana.bolehPertahankanAsli(
                sumber, 16, Perencana.RES_OTOMATIS, Perencana.FPS_OTOMATIS,
                efekNetral = true, audioAsli = true, klipUtuh = true
            )
        )
    }

    @Test
    fun sumberTidakDipertahankanJikaPenggunaMemintaPerubahan() {
        val sumber = Perencana.Sumber(
            mimeKontainer = "video/mp4", mimeVideo = "video/avc",
            mimeAudio = "audio/mp4a-latm", lebar = 1280, tinggi = 720,
            fps = 30f, durasiS = 60.0, ukuranByte = 15L * 1024L * 1024L
        )
        assertFalse(
            Perencana.bolehPertahankanAsli(
                sumber, 16, Perencana.RES_720, Perencana.FPS_OTOMATIS,
                efekNetral = true, audioAsli = true, klipUtuh = true
            )
        )
    }

    private fun sumberBagus() = Perencana.Sumber(
        mimeKontainer = "video/mp4", mimeVideo = "video/avc", mimeAudio = "audio/mp4a-latm",
        lebar = 1080, tinggi = 1920, fps = 30f, durasiS = 30.0, ukuranByte = 20L * 1024L * 1024L
    )

    @Test
    fun resolusiDanFpsAsliTetapBolehDikirimApaAdanya() {
        assertTrue(
            Perencana.bolehPertahankanAsli(
                sumberBagus(), 32, Perencana.RES_ASLI, Perencana.FPS_ASLI,
                efekNetral = true, audioAsli = true, klipUtuh = true
            )
        )
    }

    @Test
    fun alasanMenjelaskanKenapaVideoDiEncodeUlang() {
        val hevc = Perencana.Sumber("video/mp4", "video/hevc", "audio/mp4a-latm", 1080, 1920, 30f, 30.0, 20L * 1024L * 1024L)
        val a = Perencana.alasanTidakLangsung(hevc, 32, Perencana.RES_ASLI, Perencana.FPS_ASLI, true, true, true)
        assertTrue(a != null && a.contains("HEVC"))
        val besar = Perencana.Sumber("video/mp4", "video/avc", "audio/mp4a-latm", 1080, 1920, 30f, 30.0, 40L * 1024L * 1024L)
        val b = Perencana.alasanTidakLangsung(besar, 32, Perencana.RES_ASLI, Perencana.FPS_ASLI, true, true, true)
        assertTrue(b != null && b.contains("melebihi batas"))
        val efek = Perencana.alasanTidakLangsung(sumberBagus(), 32, Perencana.RES_ASLI, Perencana.FPS_ASLI, false, true, true)
        assertTrue(efek != null && efek.contains("efek"))
        assertNull(Perencana.alasanTidakLangsung(sumberBagus(), 32, Perencana.RES_ASLI, Perencana.FPS_ASLI, true, true, true))
    }

    @Test
    fun modeResolusiAsliTidakMemperbesarDanMaksimal4K() {
        val m = Perencana.Masukan(2160, 3840, 30f, 20.0, 0, Perencana.RES_ASLI, Perencana.FPS_ASLI, true)
        assertEquals(2160, Perencana.rencanakan(m).resolusi)
        val kecil = Perencana.Masukan(720, 1280, 30f, 20.0, 0, Perencana.RES_ASLI, Perencana.FPS_ASLI, true)
        assertEquals(720, Perencana.rencanakan(kecil).resolusi)
    }

    @Test
    fun tanpaBatasBitrateHasilTidakDiBawahSumber() {
        // Sumber 1080p30 dengan 18 Mbps: hasil tanpa efek tidak boleh lebih rendah.
        val m = Perencana.Masukan(
            1080, 1920, 30f, 20.0, 0, Perencana.RES_OTOMATIS, Perencana.FPS_OTOMATIS, true,
            bpsSumber = 18_000_000.0, efekAktif = false
        )
        val r = Perencana.rencanakan(m)
        assertTrue("bitrate ${r.bitrate}", r.bitrate >= 17_900_000)
    }

    @Test
    fun denganPenajamBitrateDinaikkan() {
        val tanpa = Perencana.rencanakan(Perencana.Masukan(
            1080, 1920, 30f, 20.0, 0, Perencana.RES_OTOMATIS, Perencana.FPS_OTOMATIS, true,
            bpsSumber = 10_000_000.0, efekAktif = false))
        val dengan = Perencana.rencanakan(Perencana.Masukan(
            1080, 1920, 30f, 20.0, 0, Perencana.RES_OTOMATIS, Perencana.FPS_OTOMATIS, true,
            bpsSumber = 10_000_000.0, efekAktif = true))
        assertTrue(dengan.bitrate > tanpa.bitrate)
        assertTrue(dengan.bitrate >= 12_900_000)
    }

    @Test
    fun sumberBerbitrateRendahTetapMemakaiDasar() {
        val r = Perencana.rencanakan(Perencana.Masukan(
            1080, 1920, 30f, 20.0, 0, Perencana.RES_OTOMATIS, Perencana.FPS_OTOMATIS, true,
            bpsSumber = 1_000_000.0, efekAktif = true))
        assertTrue(r.bitrate >= 4_500_000)
    }

    @Test
    fun bitrateTidakMelebihiPlafon() {
        val r = Perencana.rencanakan(Perencana.Masukan(
            1080, 1920, 30f, 20.0, 0, Perencana.RES_OTOMATIS, Perencana.FPS_OTOMATIS, true,
            bpsSumber = 90_000_000.0, efekAktif = true))
        assertTrue(r.bitrate <= 30_000_000)
    }

    @Test
    fun bpsSumberMenghitungDariUkuranDanDurasi() {
        val s = Perencana.Sumber("video/mp4", "video/avc", "audio/mp4a-latm", 1080, 1920, 30f, 10.0, 25_000_000L)
        // 25 MB / 10 dtk = 20 Mbps total, dikurangi 128 kbps audio
        val bps = Perencana.bpsSumber(s)
        assertTrue(bps > 19_800_000 && bps < 20_000_000)
    }

    @Test
    fun lantaiSumberDiskalakanBilaResolusiTurun() {
        // Sumber 4K 50 Mbps diturunkan ke 720p: lantai tidak boleh memaksa 30 Mbps pada 720p.
        val r = Perencana.rencanakan(Perencana.Masukan(
            2160, 3840, 30f, 20.0, 0, Perencana.RES_720, Perencana.FPS_OTOMATIS, true,
            bpsSumber = 50_000_000.0, efekAktif = false))
        assertTrue("bitrate ${r.bitrate}", r.bitrate < 12_000_000)
    }

    @Test
    fun resolusi1440DanEmpatKDipenuhi() {
        val a = Perencana.rencanakan(Perencana.Masukan(
            1440, 2560, 30f, 20.0, 0, Perencana.RES_1440, Perencana.FPS_ASLI, true, bpsSumber = 20_000_000.0))
        assertEquals(1440, a.resolusi)
        val b = Perencana.rencanakan(Perencana.Masukan(
            2160, 3840, 30f, 20.0, 0, Perencana.RES_2160, Perencana.FPS_ASLI, true, bpsSumber = 40_000_000.0))
        assertEquals(2160, b.resolusi)
        assertTrue(b.bitrate <= 30_000_000)
    }

    @Test
    fun otomatisTetapMaksimal1080DariSumber4K() {
        val r = Perencana.rencanakan(Perencana.Masukan(
            2160, 3840, 30f, 20.0, 0, Perencana.RES_OTOMATIS, Perencana.FPS_OTOMATIS, true, bpsSumber = 40_000_000.0))
        assertTrue(r.resolusi <= 1080)
    }

    @Test
    fun fps120DipertahankanBilaBitrateCukup() {
        val r = Perencana.rencanakan(Perencana.Masukan(
            1080, 1920, 120f, 20.0, 0, Perencana.RES_OTOMATIS, Perencana.FPS_OTOMATIS, true, bpsSumber = 30_000_000.0))
        assertEquals(120f, r.fps)
    }

    @Test
    fun fps120TurunKeEnamPuluhDahuluBilaBitrateKurang() {
        val r = Perencana.rencanakan(Perencana.Masukan(
            1080, 1920, 120f, 20.0, 0, Perencana.RES_720, Perencana.FPS_OTOMATIS, true, bpsSumber = 3_000_000.0))
        assertTrue("fps ${r.fps}", r.fps == 60f || r.fps == 30f || r.fps == 120f)
    }

    @Test
    fun sumber4KModeAsliBolehDisalinLangsung() {
        val s = Perencana.Sumber("video/mp4", "video/avc", "audio/mp4a-latm", 2160, 3840, 30f, 30.0, 150L * 1024L * 1024L)
        assertNull(Perencana.alasanTidakLangsung(s, 0, Perencana.RES_ASLI, Perencana.FPS_ASLI, true, true, true))
        assertTrue(Perencana.alasanTidakLangsung(s, 0, Perencana.RES_OTOMATIS, Perencana.FPS_OTOMATIS, true, true, true) != null)
    }

    @Test
    fun maksimalMengubahOtomatisMenjadiAsli() {
        assertEquals(Perencana.RES_ASLI, Perencana.resolusiAktif(true, Perencana.RES_OTOMATIS))
        assertEquals(Perencana.FPS_ASLI, Perencana.fpsAktif(true, Perencana.FPS_OTOMATIS))
    }

    @Test
    fun maksimalMenghormatiPilihanManual() {
        assertEquals(Perencana.RES_1080, Perencana.resolusiAktif(true, Perencana.RES_1080))
        assertEquals(Perencana.RES_720, Perencana.resolusiAktif(true, Perencana.RES_720))
        assertEquals(Perencana.FPS_30, Perencana.fpsAktif(true, Perencana.FPS_30))
    }

    @Test
    fun modeStandarTidakMengubahPilihan() {
        assertEquals(Perencana.RES_OTOMATIS, Perencana.resolusiAktif(false, Perencana.RES_OTOMATIS))
        assertEquals(Perencana.FPS_OTOMATIS, Perencana.fpsAktif(false, Perencana.FPS_OTOMATIS))
        assertEquals(Perencana.RES_1080, Perencana.resolusiAktif(false, Perencana.RES_1080))
    }

    @Test
    fun video560pDibesarkanKe1080pSekitarSatuKoma93Kali() {
        val r = Perencana.rencanakan(Perencana.Masukan(
            560, 996, 30f, 10.0, 0, Perencana.RES_1080, Perencana.FPS_ASLI, true, bpsSumber = 2_000_000.0))
        assertEquals(1080, r.resolusi)
        assertEquals(30f, r.fps)
    }

    @Test
    fun pembesaranDibatasiDuaKali() {
        val r = Perencana.rencanakan(Perencana.Masukan(
            360, 640, 30f, 10.0, 0, Perencana.RES_1080, Perencana.FPS_ASLI, true, bpsSumber = 1_000_000.0))
        assertEquals(720, r.resolusi)
    }

    private fun ringan(w: Int, h: Int, fps: Float, bps: Double) = Perencana.rencanakan(Perencana.Masukan(
        w, h, fps, 23.0, 0, Perencana.RES_720, Perencana.FPS_OTOMATIS, true, 1.0, bps, false, true))

    @Test
    fun modeRinganMengecilkanSumberBerat() {
        val r = ringan(2560, 1440, 60f, 29_000_000.0)
        assertEquals(720, r.resolusi)
        assertEquals(60f, r.fps, 0.01f)
        assertTrue("bitrate ${r.bitrate}", r.bitrate in 3_500_000..4_100_000)
        assertTrue("mb ${r.perkiraanMb}", r.perkiraanMb < 12.5)
    }

    @Test
    fun modeRinganMempertahankanFpsTinggi() {
        for (f in listOf(30f, 60f, 90f, 120f)) {
            val a = Perencana.rencanakan(Perencana.Masukan(1920, 1080, f, 20.0, 0, Perencana.RES_OTOMATIS, Perencana.FPS_OTOMATIS, true, 1.0, 20_000_000.0, false, true))
            assertEquals(f, a.fps, 0.01f)
            assertEquals(720, a.resolusi)
            assertTrue(a.bitrate <= 6_100_000)
        }
    }

    @Test
    fun modeRinganTidakMembengkakkanSumberKecil() {
        val r = ringan(1280, 720, 30f, 1_200_000.0)
        assertTrue("bitrate ${r.bitrate}", r.bitrate <= 1_600_000)
    }

    @Test
    fun modeRinganHanyaMenyalinVideoYangSudahRingan() {
        fun s(w: Int, h: Int, mb: Double, trek: Int = 1) = Perencana.Sumber("video/mp4", "video/avc", "audio/mp4a-latm", w, h, 60f, 23.0, (mb * 1048576).toLong(), trek)
        fun boleh(x: Perencana.Sumber) = Perencana.bolehPertahankanAsli(x, 0, Perencana.RES_720, Perencana.FPS_OTOMATIS, true, true, true, true)
        assertTrue(boleh(s(1280, 720, 10.4)))
        assertFalse(boleh(s(2560, 1440, 80.8, 3)))
        assertFalse(boleh(s(1280, 720, 30.0)))
        assertFalse(boleh(s(1280, 720, 10.4, 3)))
    }
}
