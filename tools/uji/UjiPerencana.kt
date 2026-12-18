import id.jernih.Perencana
import id.jernih.Perencana.Masukan

fun cetak(judul: String, m: Masukan) {
    val r = Perencana.rencanakan(m)
    println("%-46s -> %4dx%-4d %5.1ffps %5.2fMbps bpp=%.3f skor=%3d %-12s ~%.1fMB kuat=%.2f".format(
        judul, r.lebar, r.tinggi, r.fps, r.bitrate / 1e6, r.bpp, r.skor, r.tingkat.label, r.perkiraanMb, r.kekuatan))
}
fun main() {
    println("=== BEHAVIOR LAMA (rekonstruksi): 1080p, 60fps, 16MB, 60 dtk -> 8Mbps*1.5 dibatasi anggaran ===")
    val lamaBps = 16*1048576.0*8*0.92/60 - 128000
    println("lama 1080p60/16MB/60s: bitrate=%.2f Mbps  bpp=%.4f".format(lamaBps/1e6, lamaBps/(1920.0*1080*60)))
    println("lama 720p60/16MB/60s : bitrate=%.2f Mbps  bpp=%.4f".format(lamaBps/1e6, lamaBps/(1280.0*720*60)))
    println("lama 720p30/16MB/60s : bitrate=%.2f Mbps  bpp=%.4f".format(lamaBps/1e6, lamaBps/(1280.0*720*30)))
    println()
    println("=== BARU ===")
    for ((nm, w, h, f) in listOf(
        Quad("HP 1080p30 portrait", 1080, 1920, 30f), Quad("HP 4K60 portrait", 2160, 3840, 60f),
        Quad("HP 1080p60 portrait", 1080, 1920, 60f), Quad("video 720p30", 720, 1280, 30f),
        Quad("video 480p 25fps", 480, 854, 25f))) {
        for ((d, mb) in listOf(15.0 to 16, 30.0 to 16, 60.0 to 16, 60.0 to 32, 30.0 to 0)) {
            cetak("$nm ${d.toInt()}s ${if (mb==0) "bebas" else "${mb}MB"}", Masukan(w, h, f, d, mb, 0, 0, true))
        }
        println()
    }
    println("=== Pilihan manual: 1080p dipaksa, 60 dtk, 16MB ===")
    cetak("1080p manual 1080x1920 30fps", Masukan(1080,1920,30f,60.0,16,2,0,true))
    cetak("1080p manual + Asli 60fps", Masukan(1080,1920,60f,60.0,16,2,1,true))
    println()
    println("=== Sumber 720p, user minta 1080p manual (boleh diperbesar, skor jujur) ===")
    cetak("src 720x1280 minta 1080", Masukan(720,1280,30f,20.0,16,2,0,true))
    println()
    println("=== Sumber rendah, otomatis (576p dari screenshot, 360p, 480p) ===")
    for ((d, mb) in listOf(15.0 to 16, 30.0 to 16, 60.0 to 16, 60.0 to 32)) {
        cetak("src 576x1024 ${d.toInt()}s ${mb}MB 30fps", Masukan(576,1024,30f,d,mb,0,0,true))
        cetak("src 360x640  ${d.toInt()}s ${mb}MB 30fps", Masukan(360,640,30f,d,mb,0,0,true))
        cetak("src 480x854  ${d.toInt()}s ${mb}MB 30fps", Masukan(480,854,30f,d,mb,0,0,true))
    }
    println()
    println("=== Koreksi setelah ekspor melebihi batas (faktor 0.85) ===")
    cetak("1080p30 60s 16MB koreksi .85", Masukan(1080,1920,30f,60.0,16,0,0,true,0.85))
    println()
    println("=== skor(bpp) ===")
    for (b in listOf(0.01f,0.03f,0.05f,0.07f,0.09f,0.12f,0.2f)) println("bpp=%.2f skor=%d %s".format(b, Perencana.skor(b,720), Perencana.tingkat(Perencana.skor(b,720)).label))
}
data class Quad(val a: String, val b: Int, val c: Int, val d: Float)
