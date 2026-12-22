package id.jernih

import org.junit.Assert.assertEquals
import org.junit.Test

class FormatProsesTest {
    @Test
    fun waktuMemformatMenitDanDetik() {
        assertEquals("0:00", FormatProses.waktu(0))
        assertEquals("0:09", FormatProses.waktu(9_999))
        assertEquals("1:15", FormatProses.waktu(75_000))
        assertEquals("10:00", FormatProses.waktu(600_000))
    }

    @Test
    fun waktuNegatifDianggapNol() {
        assertEquals("0:00", FormatProses.waktu(-5_000))
    }

    @Test
    fun sisaWaktuDiperkirakanDariKemajuan() {
        // 30 dtk untuk 50% berarti sisa 30 dtk.
        assertEquals("Sisa sekitar 30 detik", FormatProses.sisa(30_000, 50))
        // 60 dtk untuk 25% berarti total 240 dtk, sisa 180 dtk = 3 menit.
        assertEquals("Sisa sekitar 3 menit 0 detik", FormatProses.sisa(60_000, 25))
        assertEquals("Sisa sekitar 1 menit 20 detik", FormatProses.sisa(20_000, 20))
    }

    @Test
    fun sisaWaktuKosongBilaTerlaluAwalAtauHampirSelesai() {
        assertEquals("", FormatProses.sisa(5_000, 2))
        assertEquals("", FormatProses.sisa(5_000, 0))
        assertEquals("", FormatProses.sisa(50_000, 99))
        assertEquals("", FormatProses.sisa(0, 50))
    }

    @Test
    fun tahapTidakMengklaimPenjernihBilaEfekMati() {
        assertEquals("Menyiapkan encoder...", FormatProses.tahap(0, true))
        assertEquals("Menerapkan penjernih pada setiap frame video.", FormatProses.tahap(40, true))
        assertEquals("Mengompres ulang video.", FormatProses.tahap(40, false))
        assertEquals("Menyelesaikan dan memeriksa file...", FormatProses.tahap(98, true))
    }
}
