#!/usr/bin/env python3
"""Regresi statis: fallback ekspor tidak boleh mengulang shader GPU kustom."""
from pathlib import Path

root = Path(__file__).resolve().parents[2]
main = (root / "app/src/main/java/id/jernih/MainActivity.kt").read_text(encoding="utf-8")

assert "private fun rincianGalatEkspor(e: Throwable)" in main
assert "android.util.Log.e(\"PixoraExport\", \"Ekspor video gagal\", e)" in main
assert "if (!cadangan)" in main
assert "fx.add(DeblokEffect(kuatDeblok(atur)))" in main
assert "fx.add(SkalaEffect(rc.resolusi, true))" in main
assert "fx.add(efek(atur, rc.kekuatan))" in main
assert "Presentation.createForWidthAndHeight(" in main
assert "Presentation.LAYOUT_STRETCH_TO_FIT" in main
assert "exportVideo(startUs, lenMs, pratinjau, ulang, true, paksaEncode = true)" in main
assert "Perencana.RES_360" in main
assert "val t = try {" in main
assert "Gagal menyiapkan komposisi video" in main
assert "Ekspor gagal pada profil kompatibilitas 360p" in main

# Pastikan fallback tidak pernah menambahkan shader kustom dalam blok cadangan.
block = main.split("} else {\n            // Jalur kompatibilitas hanya menggunakan efek bawaan Media3", 1)
assert len(block) == 2, "blok fallback tidak ditemukan"
fallback = block[1].split("\n        }\n        val main =", 1)[0]
for forbidden in ("DeblokEffect(", "SkalaEffect(", "efek(atur"):
    assert forbidden not in fallback, f"fallback masih memuat efek kustom: {forbidden}"

print("PASS: fallback tidak mengulang shader kustom; diagnosis penyebab ekspor diaktifkan")

ui = (root / "app/src/main/java/id/jernih/Kanvas.kt").read_text(encoding="utf-8")
assert "#F4F8FF" in ui and "#14264F" in ui and "#246BFD" in ui
assert "Color.argb(238, 255, 255, 255)" in ui
print("PASS: palet UI putih-biru dan kartu terang diterapkan di Canvas")
