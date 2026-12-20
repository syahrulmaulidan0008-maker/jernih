package id.jernih

import android.net.Uri

/**
 * Tautan kontak admin. Isi tiga konstanta di bawah; kosong berarti tombolnya menampilkan pesan "belum diatur".
 * - INSTAGRAM dan TIKTOK: nama akun saja, tanpa @ dan tanpa tautan.
 * - WHATSAPP: nomor dengan kode negara (6281234567890). Awalan 0 otomatis diganti 62.
 */
object Kontak {
    const val INSTAGRAM = "itsallul"
    const val TIKTOK = "vionsoftware_engineer"
    const val WHATSAPP = "6285182135965"
    const val PESAN_WA = "Halo admin Pixora, saya ada kendala: "

    fun tautanInstagram(): String? = bersih(INSTAGRAM)?.let { "https://www.instagram.com/$it" }
    fun tautanTiktok(): String? = bersih(TIKTOK)?.let { "https://www.tiktok.com/@$it" }
    fun tautanWhatsapp(): String? = nomorInternasional(WHATSAPP)
        ?.let { "https://wa.me/$it?text=" + Uri.encode(PESAN_WA) }

    /** Menyisakan angka, mengganti awalan 0 dengan 62; null bila terlalu pendek. */
    internal fun nomorInternasional(s: String): String? {
        val angka = s.filter { it.isDigit() }
        val intl = if (angka.startsWith("0")) "62" + angka.substring(1) else angka
        return intl.takeIf { it.length >= 9 }
    }

    /** Membuang spasi dan awalan @ dari nama akun; null bila kosong. */
    internal fun bersihNama(s: String): String? = s.trim().removePrefix("@").trim().takeIf { it.isNotEmpty() }
    private fun bersih(s: String) = bersihNama(s)
}
