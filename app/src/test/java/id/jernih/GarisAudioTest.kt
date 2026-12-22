package id.jernih

import org.junit.Assert.assertEquals
import org.junit.Test

class GarisAudioTest {
    @Test fun sambunganNormalTidakDiubah() = assertEquals(0L, GarisAudio.selisih(1_000_000L, 48_000, 48_000L))
    @Test fun geseranKecilDiabaikan() = assertEquals(0L, GarisAudio.selisih(1_010_000L, 48_000, 48_000L))
    @Test fun celahDiisiHening() = assertEquals(24_000L, GarisAudio.selisih(1_500_000L, 48_000, 48_000L))
    @Test fun tumpangTindihDibuang() = assertEquals(-24_000L, GarisAudio.selisih(500_000L, 48_000, 48_000L))
}
