import id.jernih.Perencana
import id.jernih.Perencana.Masukan

private fun cek(nama: String, m: Masukan): Perencana.Rencana {
    val r = Perencana.rencanakan(m)
    check(r.lebar > 0 && r.tinggi > 0)
    check(r.fps > 0f && r.bitrate > 0)
    check(r.bpp > 0f && r.skor in 0..100)
    println("$nama -> ${r.lebar}x${r.tinggi} @ ${r.fps}fps, ${r.bitrate}bps, bpp=${"%.4f".format(r.bpp)}")
    return r
}

fun main() {
    // Auto tidak boleh melakukan upscale.
    val low = cek("576p auto", Masukan(576, 1024, 30f, 30.0, 16, 0, 0, true))
    check(low.lebar == 576 || low.tinggi == 576) { "Auto must not upscale 576p" }

    // Prioritaskan cadence 60 fps dengan menurunkan resolusi terlebih dahulu.
    val sixty = cek("1080p60 16MB 60s", Masukan(1080, 1920, 60f, 60.0, 16, 0, 0, true))
    check(sixty.fps >= 59f) { "Automatic plan should preserve 60fps when a lower resolution can support it" }
    check(sixty.resolusi < 1080) { "Resolution should drop before frame rate" }

    // Saat anggaran cukup, sumber 60 fps dan resolusi 1080 tetap dipertahankan.
    val roomy = cek("1080p60 32MB 15s", Masukan(1080, 1920, 60f, 15.0, 32, 0, 0, true))
    check(roomy.fps >= 59f)
    check(roomy.resolusi == 1080)

    // Bila anggaran tak cukup bahkan pada resolusi rendah, FPS baru turun.
    val long = cek("1080p60 long 300s 16MB", Masukan(1080, 1920, 60f, 300.0, 16, 0, 0, true))
    check(long.fps <= 30.5f) { "FPS should be reduced only as a last resort" }

    // Mode manual tetap bekerja dan upscale maksimal 2x.
    val manual576 = cek("manual 576p ->1080p", Masukan(576, 1024, 30f, 60.0, 32, 2, 0, true))
    check(!manual576.turunDariPilihan)
    val manual360 = cek("manual 360p ->1080p", Masukan(360, 640, 30f, 30.0, 32, 2, 0, true))
    check(manual360.turunDariPilihan)

    val original30 = Perencana.Sumber("video/mp4", "video/avc", "audio/mp4a-latm", 1080, 1920, 30f, 20.0, 12_000_000L)
    check(Perencana.bolehPertahankanAsli(original30, 16, 0, 0, true, true, true))
    val original60 = Perencana.Sumber("video/mp4", "video/avc", "audio/mp4a-latm", 1080, 1920, 60f, 10.0, 16_000_000L)
    check(Perencana.bolehPertahankanAsli(original60, 16, 0, 0, true, true, true))
    val silent = Perencana.Sumber("video/mp4", "video/avc", "", 720, 1280, 30f, 15.0, 7_000_000L)
    check(Perencana.bolehPertahankanAsli(silent, 16, 0, 0, true, true, true))
    check(!Perencana.bolehPertahankanAsli(original30, 16, 1, 0, true, true, true))
    check(!Perencana.bolehPertahankanAsli(original30, 16, 0, 0, false, true, true))
    check(!Perencana.bolehPertahankanAsli(original30, 16, 0, 0, true, true, false))
    val unsupported = Perencana.Sumber("video/mp4", "video/hevc", "audio/mp4a-latm", 1080, 1920, 30f, 20.0, 12_000_000L)
    check(!Perencana.bolehPertahankanAsli(unsupported, 16, 0, 0, true, true, true))
    val badAudio = Perencana.Sumber("video/mp4", "video/avc", "audio/opus", 1080, 1920, 30f, 20.0, 12_000_000L)
    check(!Perencana.bolehPertahankanAsli(badAudio, 16, 0, 0, true, true, true))
    val highFps = Perencana.Sumber("video/mp4", "video/avc", "audio/mp4a-latm", 720, 1280, 120f, 5.0, 12_000_000L)
    check(!Perencana.bolehPertahankanAsli(highFps, 16, 0, 0, true, true, true))
    val unknownContainer = Perencana.Sumber("video/quicktime", "video/avc", "audio/mp4a-latm", 1080, 1920, 30f, 20.0, 12_000_000L)
    check(!Perencana.bolehPertahankanAsli(unknownContainer, 16, 0, 0, true, true, true))
    val tooLarge = Perencana.Sumber("video/mp4", "video/avc", "audio/mp4a-latm", 1080, 1920, 30f, 20.0, 18_000_000L)
    check(!Perencana.bolehPertahankanAsli(tooLarge, 16, 0, 0, true, true, true))
    val tooLong = Perencana.Sumber("video/mp4", "video/avc", "audio/mp4a-latm", 1080, 1920, 30f, 75.0, 12_000_000L)
    check(!Perencana.bolehPertahankanAsli(tooLong, 32, 0, 0, true, true, true))
    val fourK = Perencana.Sumber("video/mp4", "video/avc", "audio/mp4a-latm", 2160, 3840, 30f, 20.0, 12_000_000L)
    check(!Perencana.bolehPertahankanAsli(fourK, 32, 0, 0, true, true, true))
    println("PASS: planner, original-preservation gates, FPS and no-auto-upscale scenarios")
    val lamaBps = 16*1048576.0*8*0.92/60 - 128000
    println("Rekonstruksi lama 1080p60: %.2f Mbps".format(lamaBps/1e6))
}
