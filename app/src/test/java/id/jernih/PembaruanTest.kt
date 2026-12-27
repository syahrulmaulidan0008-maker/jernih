package id.jernih

import android.content.pm.PackageInstaller
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.assertFalse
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
    fun urutanRilisMemakaiNomorBuild() {
        assertEquals(55L, Pembaruan.nomorBuild("Pixora 1.00.1 (build 55) - APK rilis v91"))
        assertNull(Pembaruan.nomorBuild("Pixora 3.23.0 - APK rilis v80"))
        assertTrue(Pembaruan.adaYangBaru(56L, 55L))
        assertFalse(Pembaruan.adaYangBaru(55L, 55L))
        assertFalse(Pembaruan.adaYangBaru(null, 55L))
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

    private fun info(
        baca: Boolean = true, paket: String = "id.jernih", kode: Long = 33, kodeLama: Long = 29, tt: Boolean? = true,
        terpasang: Boolean = true, abiApk: List<String> = listOf("arm64-v8a"),
        abiHp: List<String> = listOf("arm64-v8a", "armeabi-v7a"), ruang: Long = 5_000_000_000L
    ) = Pembaruan.InfoApk(baca, paket, "3.17.0", kode, 29_000_000L, "ab", tt, terpasang, "3.15.0", kodeLama, abiApk, abiHp, ruang)

    @Test
    fun kesimpulanBerkasSehat() {
        val k = Pembaruan.kesimpulan(info(), "id.jernih")
        assertEquals(1, k.size)
        assertTrue(k[0].contains("sehat"))
    }

    @Test
    fun kesimpulanTandaTanganBerbeda() {
        val k = Pembaruan.kesimpulan(info(tt = false), "id.jernih")
        assertTrue(k.any { it.contains("BERBEDA") && it.contains("Hapus Pixora") })
    }

    @Test
    fun kesimpulanTandaTanganTidakDiketahuiBukanKesalahan() {
        val k = Pembaruan.kesimpulan(info(tt = null), "id.jernih")
        assertTrue(k.none { it.contains("BERBEDA") })
    }

    @Test
    fun kesimpulanPenurunanVersi() {
        val k = Pembaruan.kesimpulan(info(kode = 20, kodeLama = 33), "id.jernih")
        assertTrue(k.any { it.contains("penurunan versi") })
    }

    @Test
    fun kesimpulanArsitekturTidakCocok() {
        val k = Pembaruan.kesimpulan(info(abiApk = listOf("arm64-v8a"), abiHp = listOf("armeabi-v7a")), "id.jernih")
        assertTrue(k.any { it.contains("universal") })
    }

    @Test
    fun kesimpulanRuangKurang() {
        val k = Pembaruan.kesimpulan(info(ruang = 50_000_000L), "id.jernih")
        assertTrue(k.any { it.contains("Ruang penyimpanan") })
    }

    @Test
    fun kesimpulanBerkasRusak() {
        val k = Pembaruan.kesimpulan(info(baca = false), "id.jernih")
        assertEquals(1, k.size)
        assertTrue(k[0].contains("rusak"))
    }

    @Test
    fun kesimpulanBukanApkPixora() {
        val k = Pembaruan.kesimpulan(info(paket = "com.lain"), "id.jernih")
        assertTrue(k.any { it.contains("bukan APK Pixora") })
    }

    @Test
    fun pesanSistemDisertakanApaAdanya() {
        val teks = PemasangApk.artikan(PackageInstaller.STATUS_FAILURE_INVALID, "INSTALL_FAILED_INVALID_APK: Failed to extract native libraries")
        assertTrue(teks.contains("INSTALL_FAILED_INVALID_APK: Failed to extract native libraries"))
        assertTrue(teks.contains("tidak valid"))
        assertTrue(PemasangApk.artikan(PackageInstaller.STATUS_FAILURE_CONFLICT, null).contains("tanda tangan"))
        assertTrue(PemasangApk.artikan(PackageInstaller.STATUS_FAILURE_STORAGE, "").contains("penyimpanan"))
    }
}
