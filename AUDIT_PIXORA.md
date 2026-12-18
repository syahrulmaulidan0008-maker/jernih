# Pixora 3.6 - Penghalus kotak dan pembesaran tajam untuk sumber beresolusi rendah

Keluhan: video sumber 576p tampak berkotak-kotak dan terasa patah-patah setelah dijernihkan.

## Dugaan penyebab (belum terbukti di perangkat)

1. Kotak berasal dari kompresi video SUMBER (balok 8x8/16x16). Peredam noise 3x3 lama terlalu kecil untuk
   menghapus langkah warna di batas balok, dan "Detail halus" 100 justru ikut menegaskannya.
2. Sumber 576p tidak pernah diperbesar (aturan 3.4), jadi pemutar yang memperbesar secara bilinear membuat
   kotaknya makin terlihat saat layar penuh.

## Perubahan

- `JernihEffect.kt`: `DeblokEffect` baru, filter bilateral 5x5 pada luma dan kroma. Langkah kecil (balok) diratakan,
  tepi sungguhan dipertahankan. Dijalankan sebelum pembesaran. `SkalaEffect` kini bisa memperbesar (paling banyak 2x)
  dengan Catmull-Rom bikubik yang dibatasi ke min/max 2x2 terdekat (tanpa halo).
- `Perencana.kt`: pada mode Otomatis, sumber di bawah 720p mencoba 720p dulu dan turun ke ukuran asli bila bit tidak
  cukup (ambang tetap 0,07 bit per piksel). Skor kualitas memakai resolusi asli, bukan hasil pembesaran.
- `MainActivity.kt`: rantai efek pratinjau dan ekspor menjadi Deblok -> Skala -> Jernih. Kekuatan deblok mengikuti slider
  "Kurangi noise" dan naik sendiri untuk sumber <= 720p. Sumber > 1080p dilewati (biaya GPU).
- Versi 3.6 / versionCode 15.

## Bukti

| Pemeriksaan | Hasil |
|---|---|
| Validasi 4 shader (VERT, FRAG_SKALA, FRAG_DEBLOK, FRAG) dengan glslang ES 1.00 | Lolos, kontrol negatif terdeteksi |
| Kompilasi `Perencana.kt` dengan kotlinc 2.0.21 dan uji JVM | Lolos |
| Build APK penuh | Lewat GitHub Actions (lihat run untuk commit ini) |

## Belum terverifikasi

- Tampilan hasil di HP nyata. Efek deblok dan pembesaran hanya divalidasi sintaksnya, belum dilihat hasil visualnya.
- Pembesaran memakai lebih banyak piksel, jadi pada klip panjang dengan batas 16 MB perencana tetap di ukuran asli.
- "Patah-patah" sebagai gerak (bukan kotak) tidak ditangani: menambah frame (30 ke 60 fps) butuh estimasi gerak.

---

# Pixora 3.5 - Perbaikan kualitas video dan desain ulang UI Canvas

## Akar masalah "video burik di Status WhatsApp"

Pixora mengirim berkas lewat protokol WhatsApp apa adanya, jadi yang dilihat penerima adalah persis hasil encode Pixora.
Penyebab burik yang ditemukan di kode 3.4:

1. **Bit per piksel terlalu rendah.** Anggaran bit dihitung dari batas 16 MB dibagi durasi, tetapi resolusi dan fps dipilih
   tanpa melihat anggaran itu. Rekonstruksi: 1080p/60 fps, 16 MB, 60 detik = 0,0155 bit/piksel; 720p/60 fps = 0,035.
   Batas wajar H.264 di encoder HP sekitar 0,07. Di bawah itu encoder menghasilkan balok.
2. **Pratinjau 3 detik menyesatkan.** Bitrate pratinjau dihitung dari durasi 3 detik (anggaran jauh lebih longgar),
   sehingga pratinjau tampak bagus sementara hasil 60 detik tidak.
3. **Penajam lama terlalu agresif untuk bitrate rendah.** Unsharp mask dengan batas overshoot hingga 16% menimbulkan
   halo dan memperkuat butiran noise. Encoder lalu mengubahnya menjadi bintik.
4. **Downscale bilinear.** 4K ke 720p hanya merata-ratakan 2x2 piksel sehingga menyisakan aliasing.
5. **Keyframe tiap 1 detik** (bawaan Media3) memakan bit yang seharusnya untuk detail.

(Diverifikasi dari source Media3 1.5.1: profil H.264 High sudah otomatis dipakai di API 26+, jadi itu bukan penyebabnya.)

## Perubahan

- `Perencana.kt` (baru): memilih resolusi (1080/720/540/480, tidak pernah memperbesar sumber) dan fps (30 atau 60) dari
  anggaran bit, menghitung bitrate, skor kualitas, dan saran. Satu sumber kebenaran untuk pratinjau, ekspor, dan UI.
  Pratinjau kini memakai rencana video penuh.
- `JernihEffect.kt`: shader ditulis ulang. Peredam noise menjaga tepi, lalu penajam adaptif kontras (gaya CAS) yang tidak
  melewati batas lokal sehingga tanpa halo, tidak menajamkan area rata, dengan ambang naik mengikuti peredam noise.
  Kekuatan penajam dikurangi otomatis saat bit sempit. `SkalaEffect` (baru): downscale filter area 4x4 menggantikan `Presentation`.
- `MainActivity.kt`: ekspor memakai `Perencana`; keyframe 2 detik; pilihan resolusi Otomatis/720p/1080p, fps Otomatis/Asli/30.
  Perbaikan bug: `segarkanKualitas` tidak boleh memanggil `usang()` (akan menghapus hasil ekspor).
- `Periksa.kt`: peringatan bila bit per piksel hasil rendah.
- UI didesain ulang dengan Canvas (`Kanvas.kt`): latar aurora animasi (dijeda saat ekspor supaya GPU bebas), tombol, chip,
  slider, tab, progress, gauge kualitas, lencana, ikon, logo, dan hero sebelum/sesudah, semuanya digambar dengan Canvas.

## Bukti yang ada

| Pemeriksaan | Hasil |
|---|---|
| Kompilasi Kotlin seluruh sumber (kecuali PenjernihAi/ONNX) terhadap android.jar API 34 asli | Lolos. Library Media3, `wa.aar` memakai stub tipis |
| Validasi 3 shader dengan glslang (GLSL ES 1.00) | Lolos, kontrol negatif terdeteksi |
| Uji JVM Perencana pada 40+ skenario | Perilaku sesuai rancangan |
| Simulasi: kerusakan kompresi pada 1,9 Mbps, x264 tanpa B-frame, 20 frame sintetis | PSNR terhadap frame pra-encode: lama 27,3 dB, baru 30,9 dB (720p) dan 30,7 dB (540p) |
| Perubahan luminans maksimum (p99) oleh penajam | Lama 17,5%, baru 5,7% |

## Yang BELUM terverifikasi (jangan dianggap selesai)

- Build APK dan jalannya di perangkat. Jalankan workflow GitHub Actions dan uji pada HP nyata.
- Simulasi memakai x264 dan klip sintetis, bukan encoder hardware HP dan bukan video kamera asli. Arah hasilnya meyakinkan,
  angka persisnya di HP bisa berbeda.
- Tata letak UI belum pernah dilihat ter-render. Kemungkinan perlu penyesuaian jarak dan ukuran setelah dicoba di layar nyata.
- Pengiriman nyata ke Status WhatsApp dan tampilan di HP penerima.
- Model `esrgan_x4.onnx` tetap hanya untuk foto. Video belum memakai AI temporal.


---

# Catatan 3.4 (sebelumnya)


## Perubahan pada source

1. Beranda menggunakan foto nature lokal `app/src/main/res/drawable-nodpi/pixora_hero.webp` dan mempertahankan logo yang sudah ada di `drawable-nodpi/logo.png`.
2. Beranda diperbarui dengan hero image, judul baru, kartu fitur, animasi zoom lambat, dan tombol MENU.
3. Drawer ditambahkan dengan navigasi Beranda, Galeri, Riwayat, Pengaturan, dan Tentang Pixora. Galeri/Riwayat saat ini membuka galeri perangkat; belum ada penyimpanan riwayat proses terpisah.
4. Tombol Back menutup drawer sebelum memproses navigasi layar.
5. `ukuranVideo()` tidak lagi memperbesar sumber beresolusi rendah secara otomatis. Resolusi target menjadi batas atas.
6. Bitrate ekspor video dihitung memakai durasi klip yang benar-benar diekspor, termasuk posisi awal klip.
7. Shader GPU memakai ukuran texel tepat `1 / lebar` dan `1 / tinggi`, tidak menggeser sampling berdasarkan ukuran di atas 1920 piksel.
8. `Periksa.video()` selalu melepas `MediaExtractor` dan `MediaMetadataRetriever`, serta mendaur ulang bitmap frame uji.
9. Versi aplikasi dinaikkan menjadi 3.4 / versionCode 13. Nama root project diubah menjadi Pixora.

## Pemeriksaan yang dilakukan

- Arsip sumber ZIP diuji integritasnya.
- XML Android Manifest dan resource values berhasil diparse.
- Pemeriksaan referensi resource dilakukan. Referensi `stat_*` yang tidak ditemukan merupakan resource sistem Android yang dipakai oleh notifikasi.
- Pemeriksaan parser Kotlin dilakukan dengan `kotlinc`; tidak ditemukan pesan kesalahan sintaks. Kompilasi penuh tidak dapat dilakukan di lingkungan ini karena Android SDK, Gradle, dan artefak `app/libs/wa.aar` tidak tersedia.

## Batasan penting yang belum boleh dianggap selesai

- Model `esrgan_x4.onnx` yang ada adalah jalur AI foto. Model itu belum menjadi pipeline AI video temporal. Video masih menggunakan shader GPU `JernihEffect` dan Media3 Transformer.
- Implementasi AI video yang layak memerlukan model yang kompatibel untuk frame video, strategi pemrosesan tile, sinkronisasi temporal, pengelolaan memori, dan integrasi encoder. Memanggil model foto secara naif untuk setiap frame berisiko membuat video berkedip, lambat, atau kehabisan memori.
- Drawer Pengaturan saat ini menampilkan informasi, belum menjadi halaman preferensi persisten. Riwayat juga belum mencatat riwayat ekspor tersendiri.
- Build APK, pengujian runtime pada perangkat Android, pengujian video nyata dari kamera/media sosial, dan verifikasi upload WhatsApp belum dapat dilakukan di lingkungan ini.

## Build

Workflow GitHub Actions proyek dapat membangun `wa.aar` dari folder `go/` dan menginstal Gradle 8.11.1. Jalankan workflow tersebut untuk memperoleh verifikasi kompilasi Android yang sebenarnya. Jangan menganggap source ini sudah lulus build sampai workflow selesai sukses.
