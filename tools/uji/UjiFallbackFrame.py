#!/usr/bin/env python3
"""Regresi statis untuk jalur encoder dan fallback Pixora 3.10.0."""
from pathlib import Path

root = Path(__file__).resolve().parents[2]
main_path = root / "app/src/main/java/id/jernih/MainActivity.kt"
main = main_path.read_text(encoding="utf-8")
strategy = (root / "app/src/main/java/id/jernih/StrategiEncoder.kt").read_text(encoding="utf-8")
clip = (root / "app/src/main/java/id/jernih/RentangKlip.kt").read_text(encoding="utf-8")

# Diagnostik encoder dan penyebab bertingkat harus tersedia dan bisa disalin pengguna.
assert "private fun diagnostikEncoderH264()" in main
assert "EncoderUtil.getSupportedEncoders(mime)" in main
assert "EncoderUtil.getSupportedColorFormats(codec, mime)" in main
assert "MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface" in main
assert "private fun rincianGalatEkspor(e: Throwable)" in main
assert "Daftar encoder H.264 perangkat" in main
assert "Salin detail" in main
assert "detailEksporTerakhir" in main
assert "Ketuk pesan ini untuk detail teknis." in main
assert "info.ellipsize = TextUtils.TruncateAt.END" in main

# Fallback software wajib terpisah dari hardware serta punya VBR/CBR dan tahap hardware.
assert "private fun selectorKompatibel(" in main
assert "bitrateDiminta: Int? = null" in main
assert "EncoderUtil.isBitrateModeSupported(codec, mimeType, modeBitrate)" in main
assert "EncoderUtil.getSupportedBitrateRange(codec, mimeType).contains(bitrateDiminta)" in main
assert "MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface" in main
assert "val selector = selectorKompatibel(" in main
assert "hanyaSoftware = strategi.jalur == StrategiEncoder.Jalur.SOFTWARE_SAJA" in main
assert "setEncoderPerformanceParameters(VideoEncoderSettings.RATE_UNSET, VideoEncoderSettings.RATE_UNSET)" in main
assert "ModeBitrate.CBR" in strategy and "ModeBitrate.VBR" in strategy
assert "Profil(1, 720, null, Jalur.DEFAULT" in strategy
assert "Profil(2, 720, null, Jalur.SOFTWARE_SAJA" in strategy
assert "Profil(3, 720, null, Jalur.SOFTWARE_SAJA" in strategy
assert "Profil(4, 480, null, Jalur.DEFAULT" in strategy
assert "StrategiEncoder.untukTahap(tahapBerikut, maksimal)" in main
assert "tahapCadangan < 4" in main

# Fallback tidak mengulang shader GPU kustom dan tidak mengubah pilihan global pengguna.
assert "if (!tanpaShader)" in main
assert "val tanpaShader = if (maksimal) strategi.tanpaShader else cadangan" in main
assert "fx.add(DeblokEffect(kuatDeblok(atur)))" in main
assert "fx.add(SkalaEffect(rc.resolusi, true))" in main
assert "fx.add(efek(atur, rc.kekuatan))" in main
assert "Presentation.createForWidthAndHeight(" in main
assert "val modeResEfektif = if (maksimal) resAktif() else if (cadangan) {" in main
assert "resIdx = Perencana.RES_480" not in main
assert "resIdx = Perencana.RES_360" not in main
assert "fpsIdx = Perencana.FPS_30" not in main
fallback = main.split("} else {\n            // Jalur kompatibilitas hanya menggunakan efek bawaan Media3", 1)[1].split("\n        }\n        val main =", 1)[0]
for forbidden in ("DeblokEffect(", "SkalaEffect(", "efek(atur"):
    assert forbidden not in fallback, f"fallback masih memuat efek kustom: {forbidden}"

# Mode Maksimal: tidak pernah menurunkan resolusi/fps, berakhir dengan salinan video asli.
assert "private fun resAktif() = Perencana.resolusiAktif(maksimal, resIdx)" in main
assert "private fun fpsAktif() = Perencana.fpsAktif(maksimal, fpsIdx)" in main
assert "salinDarurat = true" in main and "profil == null && !pratinjau" in main
assert "private val profilMaksimal = listOf(" in strategy
for t in range(4):
    assert f"Profil({t}, null, null, Jalur." in strategy.split("profilMaksimal")[1], t

# Rentang preview harus dipotong ke durasi dan tidak membuat segmen 1ms di akhir video.
assert "RentangKlip.hitung(startUs, lenMs, durUs)" in main
assert "fun hitung(mulaiUs: Long, panjangMs: Long, durasiUs: Long)" in clip

# Perubahan bitrate setelah hasil terlalu besar harus memaksa encode, bukan pass-through lagi.
assert "exportVideo(startUs, lenMs, false, ulang + 1, tahapCadangan, paksaEncode = true)" in main

ui = (root / "app/src/main/java/id/jernih/Kanvas.kt").read_text(encoding="utf-8")
assert "#EEF3FF" in ui and "#07124A" in ui and "#0758F8" in ui
assert "Color.argb(178, 255, 255, 255)" in ui

# Alur kirim: editor wajib punya tombol Kirim ke Status dan hasil wajib bisa disimpan ke galeri.
assert 'button("Kirim ke Status"' in main, "editor harus punya tombol Kirim ke Status"
assert "private fun simpanKeGaleri" in main, "hasil harus bisa disimpan ke galeri"
assert "else terapkanFoto()" in main and "if (lanjutKirim) kirimDialog()" in main, "kirim harus otomatis memproses dulu"

# Hapus status: jembatan Go dan UI wajib ada, dan penarikan memakai daftar penerima yang sama dengan pengiriman.
wa = (root / "go/wa.go").read_text(encoding="utf-8")
assert "func Hapus(id string)" in wa and "func Riwayat()" in wa, "Go harus punya Hapus dan Riwayat"
assert "BuildRevoke(types.StatusBroadcastJID" in wa and "StatusJidList: penerima" in wa, "revoke harus ke status@broadcast dengan penerima yang sama"
assert "catatKirim(id, video, penerima)" in wa, "status terkirim harus dicatat agar bisa dihapus"
assert "private fun statusScreen" in main and "Wa.hapus(" in main, "UI harus bisa menghapus status"
assert "terapkanKualitasAsli" in main, "harus ada tombol Pertahankan kualitas asli"
# Desain: alpha Paint tidak boleh bocor antar gambar (bug yang membuat tombol utama pucat dan logo berkedip).
kanvas = (root / "app/src/main/java/id/jernih/Kanvas.kt").read_text(encoding="utf-8")
assert "catIkon" in kanvas and "catCincin" in kanvas, "logo harus memakai paint terpisah dari cincin"
assert "cat.alpha = if (isEnabled) 255 else 110" in kanvas, "alpha tombol utama harus dikembalikan sebelum menggambar gradien"
assert "private fun buramHalus" in kanvas, "sisi sebelum hero harus blur halus, bukan mosaik"
assert "class KNavBar" in kanvas and "fun pilih(i: Int, animasi: Boolean" in kanvas, "bilah navigasi harus bisa meluncur"
assert "private fun pudarkanLayarLama" in main and "private fun tampilNav" in main, "navigasi harus persisten dengan transisi halus"
assert "AlertDialog.Builder" not in main, "dialog harus memakai PixDialog"
# Editor video: pratinjau penuh dan pembanding yang tersinkron saat diputar.
jernih = (root / "app/src/main/java/id/jernih/JernihEffect.kt").read_text(encoding="utf-8")
assert "class KBandingVideo" in kanvas and "class KKlipKanan" in kanvas and "class KProses" in kanvas and "class KRingkasan" in kanvas, "komponen editor video harus ada"
assert "private fun buatPembandingHasil" in main and "private fun pratinjauPenuh" in main, "hasil harus bisa diputar berdampingan dari awal sampai akhir"
assert "exportVideo(0, 3000, true)" not in main, "pratinjau tidak boleh dibatasi 3 detik"
assert "KGauge" not in kanvas and "KGauge" not in main and "KLencana" not in main, "cincin skor sudah dihapus"
assert "abs(p.x - uSplit)" not in jernih, "garis pembanding digambar lapisan kontrol, bukan shader (agar garis dan gagang tidak selisih)"
assert "private fun tampilkanProses" in main and "FormatProses.sisa" in main, "kartu proses harus ada"
assert "setSeekParameters(SeekParameters.EXACT)" in main, "pratinjau jeda harus dirender ulang tepat di posisi"
assert "bungkus: Boolean" in kanvas, "chip harus bisa membungkus baris supaya tidak terpotong"
# Logika editor yang teruji unit harus dipakai oleh View dan pemutar (bukan disalin inline yang bisa melenceng).
logika = (root / "app/src/main/java/id/jernih/LogikaEditor.kt").read_text(encoding="utf-8")
assert "fun sinkronkan" in logika and "fun zona" in logika and "fun kotakVideo" in logika and "fun susunChip" in logika, "logika editor harus lengkap"
assert "LogikaEditor.sinkronkan(" in main and "LogikaEditor.kotakVideo(" in main, "pemutar harus memakai logika sinkron dan kotak video yang teruji"
assert "LogikaEditor.zona(" in kanvas and "LogikaEditor.susunChip(" in kanvas and "LogikaEditor.posisiGaris(" in kanvas, "View harus memakai logika sentuh dan tata chip yang teruji"
print("PASS: encoder strategy, codec diagnostics, clip bounds, UI palette, and fallback shader regression")

# Pembaruan di dalam aplikasi, ikon kontak, dan layar Tentang.
upd = (root / "app/src/main/java/id/jernih/Pembaruan.kt").read_text(encoding="utf-8")
assert "fun cocokTandatangan" in upd and "FileProvider.getUriForFile" in upd and "fun namaApk" in upd
manifest = (root / "app/src/main/AndroidManifest.xml").read_text(encoding="utf-8")
assert "REQUEST_INSTALL_PACKAGES" in manifest and "${applicationId}.fileprovider" in manifest
assert (root / "app/src/main/res/xml/file_paths.xml").exists()
for nama in ("INSTAGRAM", "TIKTOK", "WHATSAPP", "UNDUH"):
    assert f"Ikon.{nama} ->" in kanvas, nama
assert "private fun tentang()" in main and "private fun cekPembaruan" in main and "private fun bukaKontak" in main
assert "else -> if (layar != 7) tentang() else return false" in main
print("PASS: pembaruan dalam aplikasi, ikon kontak, dan layar Tentang")

# Pembesar: bikubik + CAS, dan label arah resolusi.
efek = (root / "app/src/main/java/id/jernih/JernihEffect.kt").read_text(encoding="utf-8")
assert "vec3 bikubikTajam(vec2 p)" in efek and "gl_FragColor = vec4(bikubikTajam(p), 1.0);" in efek
assert "const float PUNCAK_CAS = -0.137931;" in efek
assert "val arahRes = if (r.resolusi != awalP)" in main
print("PASS: pembesar CAS dan label arah resolusi")

# Naikkan FPS (Beta): tab, layar, mesin, dan pemeriksaan hasil.
naik = (root / "app/src/main/java/id/jernih/PenaikFps.kt").read_text(encoding="utf-8")
gerak = (root / "app/src/main/java/id/jernih/Gerakan.kt").read_text(encoding="utf-8")
assert "Ikon.VIDEO to \"FPS\"" in main and "3 -> if (layar != 8) naikFps() else return false" in main
assert "private fun naikFps()" in main and "private fun mulaiNaikFps" in main and "private fun tampilHasilNaikFps" in main
assert "q == 7" in main and "q == 8" in main and "6, 7, 8 -> mundur()" in main and "if (galeriKode != 0) naikFps() else mundur()" in main
servis = (root / "app/src/main/java/id/jernih/FpsService.kt").read_text(encoding="utf-8")
assert "FpsBaca.baca(this, uriGaleri)" in servis, "hasil harus diperiksa ulang dari berkas di galeri"
assert "NaikFpsRumus.antara(rPrev, r, k, opsi.fps)" in naik and "Gerakan.perkirakan(lumaPrev, lumaCur, lw, lh)" in naik
assert "EGLExt.eglPresentationTimeANDROID" in naik and "signalEndOfInputStream" in naik
assert "const val JANGKAU = 16" in gerak and "fun kemas(m: Medan)" in gerak
print("PASS: Naikkan FPS (Beta)")

# Proses latar, loading, simulasi rasio, galeri Pixora, dan pemasang APK diagnostik.
manifest = (root / "app/src/main/AndroidManifest.xml").read_text(encoding="utf-8")
assert 'android:name=".FpsService"' in manifest and 'foregroundServiceType="dataSync"' in manifest
assert "startForeground(ID_PROGRES" in servis and "PARTIAL_WAKE_LOCK" in servis and "STOP_FOREGROUND_REMOVE" in servis
assert "FpsKerja.pendengar = fpsPendengar" in main and "FpsService.mulai(this, u, opsi)" in main
assert "class KProsesFps" in (root / "app/src/main/java/id/jernih/TampilanFps.kt").read_text(encoding="utf-8")
assert "class KRasioSim" in (root / "app/src/main/java/id/jernih/TampilanFps.kt").read_text(encoding="utf-8")
assert "private fun galeriPixoraFps()" in main and "GaleriData.muatPixora(this)" in main
assert "fun muatPixora" in (root / "app/src/main/java/id/jernih/Galeri.kt").read_text(encoding="utf-8")
assert "tulisAudioHingga(infoEnc.presentationTimeUs)" in naik, "audio harus selang-seling dengan video"
assert "const val JANGKAU = 16" in gerak and "(eMc - eSt) / MARJ" in gerak
pasang = (root / "app/src/main/java/id/jernih/PemasangApk.kt").read_text(encoding="utf-8")
assert "createSession" in pasang and "EXTRA_STATUS_MESSAGE" in pasang
assert "private fun periksaApkDipilih" in main and "private fun pasangApkDiagnostik" in main and "q == 9" in main
print("PASS: proses latar, loading, simulasi rasio, galeri Pixora, pemasang APK")

# Tangga resolusi otomatis dan pengujian encoder sungguhan.
assert "NaikFpsRumus.tanggaSisi(opsi.sisiPendek, min(ws, hs))" in naik and "private fun uji(k: Kandidat" in naik
assert "fun ringkasKemampuan(ws: Int, hs: Int, opsi: Opsi)" in naik and "synchronized(kunciEncoder)" in naik
assert "ringkasKemampuan(info.lebar, info.tinggi, opsiUji)" in main
print("PASS: tangga resolusi otomatis dan uji encoder")

# Laporan diagnostik dan jaring pengaman kirim video asli.
diag = (root / "app/src/main/java/id/jernih/Diagnostik.kt").read_text(encoding="utf-8")
assert "fun laporan(ctx: Context" in diag and "maxSupportedInstances" in diag and "--pid=" in diag
assert "Diagnostik.bagikan(this, teks)" in main and "setNegativeButton(\"Bagikan laporan\")" in main
assert "if (profil == null && !pratinjau && klipUtuhSumber(startUs, lenMs) &&" in main and "ukuranSumberByte in 1L..BATAS_KIRIM_ASLI" in main, "video asli hanya dikirim bila tidak berat"
assert 'name="laporan"' in (root / "app/src/main/res/xml/file_paths.xml").read_text(encoding="utf-8")
print("PASS: laporan diagnostik dan jaring pengaman video asli")
