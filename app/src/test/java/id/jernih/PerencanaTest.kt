package id.jernih

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
    fun fpsOtomatisTidakMelebihiEnamPuluh() {
        val masukan = Perencana.Masukan(
            lebar = 1920, tinggi = 1080, fpsAsli = 120f, durasiS = 20.0,
            batasMb = 32, modeRes = Perencana.RES_OTOMATIS,
            modeFps = Perencana.FPS_OTOMATIS, adaSuara = true
        )
        val hasil = Perencana.rencanakan(masukan)
        assertTrue(hasil.fps <= 60f)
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
}
