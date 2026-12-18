# Alat uji (tidak ikut build Gradle)

- `UjiPerencana.kt`: uji JVM murni untuk `Perencana.kt`. `kotlinc app/src/main/java/id/jernih/Perencana.kt tools/uji/UjiPerencana.kt -include-runtime -d uji.jar && java -jar uji.jar`
- `FRAG.glsl`: salinan fragment shader `JernihEffect` untuk validasi: `glslangValidator -S frag FRAG.glsl` (paket apt `glslang-tools`).
- `shader_sim.py`, `exp.py`: port numpy shader lama dan baru, dan eksperimen encode x264 pada bit yang sama.
  Ini proksi, bukan encoder HP. Gunakan sebagai indikasi arah, bukan jaminan angka di perangkat.
