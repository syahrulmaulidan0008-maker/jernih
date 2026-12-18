# Pixora 3.4 - Catatan perubahan dan audit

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
