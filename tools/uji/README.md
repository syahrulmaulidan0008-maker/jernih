# Alat uji Pixora (tidak ikut build Gradle)

- Uji logika rencana video, no-upscale otomatis, prioritas FPS, batas upscale manual, dan gerbang original-preservation:
  `kotlinc app/src/main/java/id/jernih/Perencana.kt tools/uji/UjiPerencana.kt -include-runtime -d uji.jar && java -jar uji.jar`
- `FRAG.glsl` dan `FRAG_DEBLOK.glsl` adalah salinan fragment shader aktif dari `JernihEffect.kt`. Validasi sintaks keduanya dengan:
  `glslangValidator -S frag tools/uji/FRAG.glsl && glslangValidator -S frag tools/uji/FRAG_DEBLOK.glsl`
  (memerlukan paket `glslang-tools`). Shader deblocking berada pada konstanta `FRAG_DEBLOK` di `JernihEffect.kt`.
- `shader_sim.py` berisi pendekatan NumPy untuk deblocking, penjernih, dan baseline. Simulasi bukan pengganti uji pada kamera/perangkat nyata.
- `exp.py` menghasilkan frame sintetis dari gambar hero lokal untuk eksperimen shader/resize. Memerlukan `numpy`, `opencv-python`, dan Pillow. Jalankan dari root proyek: `python3 tools/uji/exp.py`. Untuk smoke test singkat: `PIXORA_TEST_FRAMES=1 python3 tools/uji/exp.py`.

Semua simulasi desktop adalah proksi. Sampling GPU, decoder, encoder hardware Android, warna/HDR, provider file, dan performa perangkat nyata dapat berbeda. APK baru dinyatakan lulus setelah GitHub Actions build sukses dan uji lapangan pada beberapa HP Android.
