"""Memvalidasi semua shader GLSL ES 1.00 di JernihEffect.kt dan NaikFpsGl.kt dengan glslangValidator.

Shader yang gagal dikompilasi di HP membuat ekspor jatuh ke jalur cadangan, jadi kesalahan sintaks
harus tertangkap di build. Bila glslangValidator tidak terpasang, skrip melewati pengujian dan keluar 0.
"""
import re
import shutil
import subprocess
import sys
import tempfile
from pathlib import Path

root = Path(__file__).resolve().parents[2]
BERKAS = ("JernihEffect.kt", "NaikFpsGl.kt")
sumber = "\n".join((root / "app/src/main/java/id/jernih" / b).read_text(encoding="utf-8") for b in BERKAS)
validator = shutil.which("glslangValidator")
if validator is None:
    print("SKIP: glslangValidator tidak terpasang")
    sys.exit(0)

blok = re.findall(r'(?:private )?const val (\w+) = """(.*?)"""', sumber, re.S)
shader = [(n, t) for n, t in blok if t.lstrip().startswith("#version 100")]
assert shader, "tidak ada shader yang ditemukan"
gagal = 0
with tempfile.TemporaryDirectory() as tmp:
    for nama, teks in shader:
        tahap = "frag" if nama.startswith("FRAG") else "vert"
        f = Path(tmp) / f"{nama}.{tahap}"
        f.write_text(teks.lstrip(), encoding="utf-8")
        r = subprocess.run([validator, "-S", tahap, str(f)], capture_output=True, text=True)
        if r.returncode != 0:
            gagal += 1
            print(f"GAGAL {nama}:\n{r.stdout}{r.stderr}")
        else:
            print(f"ok   {nama}")
if gagal:
    sys.exit(1)
print(f"PASS: {len(shader)} shader valid (GLSL ES 1.00)")
