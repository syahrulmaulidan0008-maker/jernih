package id.jernih

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RentangKlipTest {
    @Test
    fun previewDiUjungVideoMengambilSegmenTerakhir() {
        val hasil = RentangKlip.hitung(mulaiUs = 10_000_000L, panjangMs = 3_000L, durasiUs = 10_000_000L)!!
        assertEquals(7_000L, hasil.mulaiMs)
        assertEquals(10_000L, hasil.akhirMs)
    }

    @Test
    fun klipLebihPanjangDariSumberDibatasiDurasiSumber() {
        val hasil = RentangKlip.hitung(mulaiUs = 0L, panjangMs = 60_000L, durasiUs = 1_500_000L)!!
        assertEquals(0L, hasil.mulaiMs)
        assertEquals(1_500L, hasil.akhirMs)
    }

    @Test
    fun durasiTidakDiketahuiTetapMenggunakanRentangDiminta() {
        val hasil = RentangKlip.hitung(mulaiUs = 4_000_000L, panjangMs = 3_000L, durasiUs = 0L)!!
        assertEquals(4_000L, hasil.mulaiMs)
        assertEquals(7_000L, hasil.akhirMs)
    }

    @Test
    fun panjangKlipTidakValidDitolak() {
        assertNull(RentangKlip.hitung(0L, 0L, 10_000_000L))
        assertNull(RentangKlip.hitung(0L, -1L, 10_000_000L))
    }
}
