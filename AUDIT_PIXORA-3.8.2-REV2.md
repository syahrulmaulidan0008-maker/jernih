# Pixora 3.8.2 — UI native + encoder fallback revision

## UI yang diterapkan dengan Kotlin/Canvas (bukan mockup)
- Tema aplikasi diganti menjadi putih/biru: latar `#F4F8FF`, teks navy `#14264F`, aksen `#246BFD` dan cyan `#16B9D5`.
- Aurora latar menjadi ornamen radial sangat lembut dengan alpha rendah.
- Kartu dan panel menjadi putih solid dengan garis tepi biru pucat.
- Editor memiliki subjudul, pratinjau berbingkai, pesan status multi-baris tanpa ellipsis, panel pengaturan, serta tombol Pratinjau/Simpan video.
- Badge pratinjau memakai permukaan putih dan teks navy.
- Label judul dibatasi satu baris dengan ellipsis; pesan status memakai wrapping dan maksimal lima baris.
- Spesifikasi jarak, warna, radius, dan hirarki ada di `DESIGN_PIXORA_3.8.2.md`.

## Penanganan error ekspor
- Error sinkron saat membangun `Transformer` sekarang ditangkap; tidak dibiarkan keluar dari event UI.
- Error saat membangun `Composition` juga ditangkap dan dilaporkan.
- Fallback pertama: 480p/30fps, tanpa shader Pixora, encoder default Media3.
- Jika konfigurasi encoder 480p tetap gagal, fallback kedua: 360p/30fps dengan jalur efek bawaan Media3.
- Indeks resolusi internal fallback 360p tidak dipakai langsung sebagai indeks chip UI; indeks visual dibatasi agar tidak terjadi akses array di luar batas.
- Detail penyebab tetap dicatat melalui Logcat tag `PixoraExport`.

## Tes lokal yang berhasil
- `tools/uji/UjiFallbackFrame.py` — lulus.
- `kotlinc Perencana.kt UjiPerencana.kt ...` — lulus; seluruh skenario perencana lulus.
- `PIXORA_TEST_FRAMES=1 python3 tools/uji/exp.py` — lulus.
- ZIP integrity check — dilakukan setelah pengemasan.

## Belum terverifikasi
- Build APK Android penuh tidak dapat dilakukan di lingkungan ini: Android SDK tidak tersedia dan `app/libs/wa.aar` dibuat oleh langkah gomobile di GitHub Actions.
- `glslangValidator` tidak tersedia, jadi shader tidak dikompilasi ulang pada putaran ini.
- Error codec tidak dapat dinyatakan tuntas di semua perangkat tanpa APK hasil build dan file video yang sama pada HP pengguna. Fallback 360p adalah lapisan kompatibilitas tambahan, bukan jaminan bahwa setiap encoder vendor mendukungnya.
