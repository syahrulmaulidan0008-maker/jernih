package id.jernih

import android.net.Uri

/**
 * Tautan kontak admin. Isi tiga konstanta di bawah; kosong berarti tombolnya menampilkan pesan "belum diatur".
 * - INSTAGRAM dan TIKTOK: nama akun saja, tanpa @ dan tanpa tautan.
 * - WHATSAPP: nomor internasional tanpa tanda plus, misalnya 6281234567890.
 */
object Kontak {
    const val INSTAGRAM = ""
    const val TIKTOK = ""
    const val WHATSAPP = ""
    const val PESAN_WA = "Halo admin Pixora, saya ada kendala: "

    fun tautanInstagram(): String? = bersih(INSTAGRAM)?.let { "https://www.instagram.com/$it" }
    fun tautanTiktok(): String? = bersih(TIKTOK)?.let { "https://www.tiktok.com/@$it" }
    fun tautanWhatsapp(): String? = WHATSAPP.filter { it.isDigit() }.takeIf { it.length >= 8 }
        ?.let { "https://wa.me/$it?text=" + Uri.encode(PESAN_WA) }

    /** Membuang spasi dan awalan @ dari nama akun; null bila kosong. */
    internal fun bersihNama(s: String): String? = s.trim().removePrefix("@").trim().takeIf { it.isNotEmpty() }
    private fun bersih(s: String) = bersihNama(s)
}
