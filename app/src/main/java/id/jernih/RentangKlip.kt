package id.jernih

/** Menghitung rentang klip yang valid dalam milidetik tanpa melewati durasi sumber. */
internal object RentangKlip {
    data class Rentang(val mulaiMs: Long, val akhirMs: Long)

    fun hitung(mulaiUs: Long, panjangMs: Long, durasiUs: Long): Rentang? {
        if (panjangMs <= 0L) return null
        val durasiMs = if (durasiUs > 0L) (durasiUs / 1_000L).coerceAtLeast(1L) else null
        val panjangAktual = durasiMs?.let { minOf(panjangMs, it) } ?: panjangMs
        if (panjangAktual <= 0L) return null

        val mulaiDiminta = (mulaiUs / 1_000L).coerceAtLeast(0L)
        val mulaiMaks = durasiMs?.let { (it - panjangAktual).coerceAtLeast(0L) }
            ?: (Long.MAX_VALUE - panjangAktual)
        val mulai = minOf(mulaiDiminta, mulaiMaks)
        val akhir = if (panjangAktual > Long.MAX_VALUE - mulai) Long.MAX_VALUE else mulai + panjangAktual
        return if (akhir > mulai) Rentang(mulai, akhir) else null
    }
}
