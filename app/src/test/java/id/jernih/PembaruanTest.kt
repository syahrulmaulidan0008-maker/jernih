package id.jernih

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PembaruanTest {
    @Test
    fun versiBaruLebihBesar() {
        assertTrue(Pembaruan.bandingkan("3.16.1", "3.16.0") > 0)
        assertTrue(Pembaruan.bandingkan("3.17.0", "3.16.9") > 0)
        assertTrue(Pembaruan.bandingkan("4.0.0", "3.99.99") > 0)
    }

    @Test
    fun versiSamaDanLebihLama() {
        assertEquals(0, Pembaruan.bandingkan("3.16.0", "3.16.0"))
        assertEquals(0, Pembaruan.bandingkan("3.16", "3.16.0"))
        assertTrue(Pembaruan.bandingkan("3.9.0", "3.10.0") < 0)
    }

    @Test
    fun perbandinganBersifatAngkaBukanTeks() {
        assertTrue(Pembaruan.bandingkan("3.10.0", "3.9.0") > 0)
    }

    @Test
    fun namaApkMengikutiArsitektur() {
        assertEquals("Pixora-arm64.apk", Pembaruan.namaApk("arm64-v8a"))
        assertEquals("Pixora-arm32.apk", Pembaruan.namaApk("armeabi-v7a"))
        assertEquals("Pixora-universal.apk", Pembaruan.namaApk("x86_64"))
        assertEquals("Pixora-universal.apk", Pembaruan.namaApk(""))
    }

    @Test
    fun namaAkunDibersihkan() {
        assertEquals("pixora", Kontak.bersihNama("  @pixora "))
        assertEquals("pixora", Kontak.bersihNama("pixora"))
        assertNull(Kontak.bersihNama("   "))
        assertNull(Kontak.bersihNama("@"))
    }

    @Test
    fun nomorWhatsappDiubahKeFormatInternasional() {
        assertEquals("6285182135965", Kontak.nomorInternasional("085182135965"))
        assertEquals("6285182135965", Kontak.nomorInternasional("+62 851-8213-5965"))
        assertEquals("6285182135965", Kontak.nomorInternasional("6285182135965"))
        assertNull(Kontak.nomorInternasional(""))
        assertNull(Kontak.nomorInternasional("0812"))
    }
}
