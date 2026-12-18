# Pixora 3.8.2 — UI native code specification

Desain ini diterapkan langsung pada Android Views/Canvas (Kotlin), bukan gambar statis.

## Prinsip visual
- Kanvas putih kebiruan: `#F4F8FF` dan `#EAF2FF`.
- Teks utama navy `#14264F`, teks sekunder `#52678F`.
- Aksen biru `#246BFD` ke cyan `#16B9D5`.
- Kartu putih solid dengan border `#DCE8FA`, radius 22–26 dp, elevasi lembut.
- Ornamen radial biru/cyan dengan alpha rendah; tidak mengganggu keterbacaan.
- Status bar dan navigation bar memakai ikon gelap.

## Hirarki layar editor
1. Header: tombol kembali 44 dp + judul satu baris, ellipsis bila layar sempit.
2. Subjudul: penjelasan singkat, maksimal dua baris.
3. Area pratinjau: fleksibel mengikuti tinggi layar, sudut 26 dp, clip ke outline; pembanding sebelum/sesudah tetap interaktif.
4. Pesan status: latar biru pucat, teks multi-baris tanpa ellipsis (maksimal 5 baris).
5. Progress ekspor: tinggi 6 dp.
6. Tab Alat/Video: tinggi 50 dp.
7. Panel pengaturan: kartu putih, scroll internal, minimum 190 dp.
8. Aksi bawah: tombol Pratinjau dan Simpan video, tinggi 60 dp.

## Aturan keterbacaan
- Label dan tombol memakai warna teks navy/putih sesuai latar.
- Pesan error tidak dipotong di tengah konfigurasi encoder; Logcat tetap menyimpan rantai penyebab.
- Judul panjang dibatasi satu baris dengan ellipsis; teks penjelasan menggunakan wrapping.
- Tombol utama dan sekunder memiliki ikon vektor Canvas, bukan emoji.

## Perubahan implementasi
- `Kanvas.kt`: palet terang, ornamen latar lembut, kartu solid, badge terang.
- `MainActivity.kt`: editor diberi subjudul, pratinjau berbingkai, status multi-baris, panel dan tombol dengan jarak konsisten; aksi utama diberi label Pratinjau/Simpan video.
- `Perencana.kt`: tambah profil fallback 360p setelah 480p/30fps gagal.
- `MainActivity.kt`: tangkap error sinkron saat membangun Transformer/Composition; fallback bertingkat 480p lalu 360p; jangan biarkan kegagalan setup keluar tanpa pesan.
- `.github/workflows/apk.yml`: dapat dijalankan manual (`workflow_dispatch`) dan label rilis diselaraskan ke 3.8.2.

## Batas validasi
Build APK penuh tetap harus dijalankan oleh GitHub Actions karena lingkungan kerja ini tidak menyediakan Android SDK dan artefak `wa.aar` yang dihasilkan gomobile. Tes lokal bukan pengganti pengujian encoder pada perangkat fisik.
