package id.jernih

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class StrategiEncoderTest {
    @Test
    fun urutanFallbackMemisahkanSoftwareDariHardware() {
        assertEquals(StrategiEncoder.Jalur.DEFAULT, StrategiEncoder.untukTahap(1)!!.jalur)
        assertEquals(StrategiEncoder.Jalur.SOFTWARE_SAJA, StrategiEncoder.untukTahap(2)!!.jalur)
        assertEquals(StrategiEncoder.Jalur.SOFTWARE_SAJA, StrategiEncoder.untukTahap(3)!!.jalur)
        assertEquals(StrategiEncoder.Jalur.DEFAULT, StrategiEncoder.untukTahap(4)!!.jalur)
    }

    @Test
    fun fallbackMencobaVbrDanCbr() {
        assertEquals(StrategiEncoder.ModeBitrate.VBR, StrategiEncoder.untukTahap(1)!!.modeBitrate)
        assertEquals(StrategiEncoder.ModeBitrate.VBR, StrategiEncoder.untukTahap(2)!!.modeBitrate)
        assertEquals(StrategiEncoder.ModeBitrate.CBR, StrategiEncoder.untukTahap(3)!!.modeBitrate)
        assertEquals(StrategiEncoder.ModeBitrate.VBR, StrategiEncoder.untukTahap(4)!!.modeBitrate)
    }

    @Test
    fun fallbackTidakMengubahPilihanResolusiDanFpsPengguna() {
        val fallback = StrategiEncoder.untukTahap(2)!!
        assertEquals(Perencana.RES_720, StrategiEncoder.modeResolusiEfektif(fallback, 1080))
        assertEquals(Perencana.RES_OTOMATIS, StrategiEncoder.modeResolusiEfektif(fallback, 720))
        assertEquals(Perencana.RES_OTOMATIS, StrategiEncoder.modeResolusiEfektif(fallback, 480))
        assertEquals(Perencana.FPS_30, StrategiEncoder.modeFpsEfektif(fallback, Perencana.FPS_ASLI))
        assertEquals(Perencana.FPS_ASLI, StrategiEncoder.modeFpsEfektif(StrategiEncoder.untukTahap(0)!!, Perencana.FPS_ASLI))
    }

    @Test
    fun bitrateRencanaDipakaiSampaiTahapTiga() {
        assertTrue(StrategiEncoder.untukTahap(0)!!.gunakanBitrateRencana)
        assertEquals(true, StrategiEncoder.untukTahap(1)!!.gunakanBitrateRencana)
        assertEquals(true, StrategiEncoder.untukTahap(2)!!.gunakanBitrateRencana)
        assertEquals(true, StrategiEncoder.untukTahap(3)!!.gunakanBitrateRencana)
        assertEquals(false, StrategiEncoder.untukTahap(4)!!.gunakanBitrateRencana)
    }

    @Test
    fun fallbackTidakJatuhKeResolusiRendahSebelumTahapTerakhir() {
        assertEquals(1080, StrategiEncoder.untukTahap(1)!!.batasSisiPendek)
        for (t in 2..3) assertEquals(720, StrategiEncoder.untukTahap(t)!!.batasSisiPendek)
        assertEquals(480, StrategiEncoder.untukTahap(4)!!.batasSisiPendek)
    }

    @Test
    fun tahapDiLuarRentangTidakMengembalikanStrategi() {
        assertNull(StrategiEncoder.untukTahap(-1))
        assertNull(StrategiEncoder.untukTahap(5))
    }
}
