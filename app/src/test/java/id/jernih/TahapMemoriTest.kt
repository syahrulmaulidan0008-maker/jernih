package id.jernih

import org.junit.Assert.assertEquals
import org.junit.Test

class TahapMemoriTest {
    @Test fun memoriHabisLangsungSoftware() = assertEquals(2, StrategiEncoder.tahapBerikut(0, false, "error 0xfffffff4 (NO_MEMORY)"))
    @Test fun galatLainBerurutan() = assertEquals(1, StrategiEncoder.tahapBerikut(0, false, "galat lain"))
    @Test fun modeMaksimalBerurutan() = assertEquals(1, StrategiEncoder.tahapBerikut(0, true, "NO_MEMORY"))
}
