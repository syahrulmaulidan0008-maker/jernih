# Pixora 3.8.2 — kompatibilitas encoder & UI concept

## Perubahan teknis
- Jalur ekspor normal tetap memakai bitrate terencana dan VBR.
- Jalur kompatibilitas tidak lagi memaksa bitrate/VBR custom; memakai konfigurasi encoder default Media3 agar encoder vendor memilih format yang didukung.
- Fallback diturunkan secara konservatif ke 480p dan 30 fps, bukan mengulang 720p/60 fps yang berpotensi ditolak codec perangkat.
- Perencana mendapat target internal 480p untuk fallback.
- Pesan error editor diperluas menjadi maksimum 5 baris agar penyebab tidak langsung terpotong.
- Versi aplikasi dinaikkan ke 3.8.2 (versionCode 19).

## Mengapa perubahan ini dibuat
Screenshot pengguna memperlihatkan `ExportException` dengan penyebab `CodecInfo(type=VideoEncoder, configurationFormat...)`. Itu mengarah ke kegagalan konfigurasi encoder perangkat. Teks pada screenshot terpotong sehingga MIME/width/height/frame-rate dan pesan terdalam belum dapat dipastikan. Karena itu fallback mengurangi beban konfigurasi codec: tidak meminta bitrate custom, 480p, 30 fps, dan menggunakan encoder default Media3.

## Desain UI
Mockup visual putih-biru dibuat sebagai konsep tampilan editor video: ornamen lembut, hierarki teks lebih jelas, kartu kualitas, indikator sumber dipertahankan, pengaturan ringkas, dan tombol aksi besar. Mockup belum otomatis diterapkan ke layout native Android; perlu tahap implementasi UI setelah arah desain disetujui.

## Validasi yang dilakukan
- Pemeriksaan sintaks perubahan dengan pencarian sumber dan diff.
- Pemeriksaan ZIP dengan `unzip -t`.
- Pemeriksaan konsistensi versi Gradle.

## Belum dapat diklaim lulus
- Build APK penuh dan pengujian pada perangkat fisik belum dilakukan di lingkungan ini.
- Error belum dapat dinyatakan tuntas 100% tanpa mencoba file video yang sama pada HP pengguna dan membaca pesan error lengkap/Logcat. Jika fallback 480p/30fps masih gagal, kirimkan seluruh teks error yang sekarang tampil (hingga 5 baris) atau Logcat tag `PixoraExport`.
