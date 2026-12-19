package id.jernih

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class StrategiEncoderTest {
    @Test
    fun urutanFallbackMemisahkanSoftwareDariHardware() {
        assertEquals(StrategiEncoder.Jalur.SOFTWARE_SAJA, StrategiEncoder.untukTahap(1)!!.jalur)
        assertEquals(StrategiEncoder.Jalur.SOFTWARE_SAJA, StrategiEncoder.untukTahap(2)!!.jalur)
        assertEquals(StrategiEncoder.Jalur.DEFAULT, StrategiEncoder.untukTahap(3)!!.jalur)
        assertEquals(StrategiEncoder.Jalur.DEFAULT, StrategiEncoder.untukTahap(4)!!.jalur)
    }

    @Test
    fun fallbackMencobaVbrDanCbr() {
        assertEquals(StrategiEncoder.ModeBitrate.VBR, StrategiEncoder.untukTahap(1)!!.modeBitrate)
        assertEquals(StrategiEncoder.ModeBitrate.CBR, StrategiEncoder.untukTahap(2)!!.modeBitrate)
        assertEquals(StrategiEncoder.ModeBitrate.CBR, StrategiEncoder.untukTahap(3)!!.modeBitrate)
        assertEquals(StrategiEncoder.ModeBitrate.VBR, StrategiEncoder.untukTahap(4)!!.modeBitrate)
    }

    @Test
    fun fallbackTidakMengubahPilihanResolusiDanFpsPengguna() {
        val fallback = StrategiEncoder.untukTahap(1)!!
        assertEquals(Perencana.RES_480, StrategiEncoder.modeResolusiEfektif(fallback, 720))
        assertEquals(Perencana.RES_OTOMATIS, StrategiEncoder.modeResolusiEfektif(fallback, 360))
        assertEquals(Perencana.FPS_30, StrategiEncoder.modeFpsEfektif(fallback, Perencana.FPS_ASLI))
        assertEquals(Perencana.FPS_ASLI, StrategiEncoder.modeFpsEfektif(StrategiEncoder.untukTahap(0)!!, Perencana.FPS_ASLI))
    }

    @Test
    fun bitrateKustomHanyaDipakaiPadaProfilUtama() {
        assertTrue(StrategiEncoder.untukTahap(0)!!.gunakanBitrateRencana)
        assertEquals(false, StrategiEncoder.untukTahap(1)!!.gunakanBitrateRencana)
        assertEquals(false, StrategiEncoder.untukTahap(2)!!.gunakanBitrateRencana)
        assertEquals(false, StrategiEncoder.untukTahap(3)!!.gunakanBitrateRencana)
        assertEquals(false, StrategiEncoder.untukTahap(4)!!.gunakanBitrateRencana)
    }

    @Test
    fun tahapDiLuarRentangTidakMengembalikanStrategi() {
        assertNull(StrategiEncoder.untukTahap(-1))
        assertNull(StrategiEncoder.untukTahap(5))
    }
}
