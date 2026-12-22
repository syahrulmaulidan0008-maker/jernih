package id.jernih

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FrameKembarTest {
    private val dasar = ByteArray(10_000) { 100 }
    @Test fun deraKecilDianggapSama() = assertTrue(FrameKembar.sama(dasar, ByteArray(10_000) { 106 }))
    @Test fun gerakDianggapBeda() = assertFalse(FrameKembar.sama(dasar, ByteArray(10_000) { if (it < 100) 200.toByte() else 100 }))
}
