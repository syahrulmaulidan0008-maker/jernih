"""Buat frame-frame contoh untuk eksperimen shader/encode lokal.

Membutuhkan numpy, opencv-python, Pillow. Ini simulasi desktop, bukan encoder HP.
"""
import os
import shutil
import sys
from pathlib import Path

import cv2
import numpy as np

ROOT = Path(__file__).resolve().parents[2]
sys.path.insert(0, str(Path(__file__).resolve().parent))
from shader_sim import baru, deblok, lama

N = int(os.environ.get("PIXORA_TEST_FRAMES", "60"))
hero_path = ROOT / 'app/src/main/res/drawable-nodpi/pixora_hero.webp'
hero = cv2.cvtColor(cv2.imread(str(hero_path)), cv2.COLOR_BGR2RGB)
big = cv2.resize(hero, (2000, 1125), interpolation=cv2.INTER_LANCZOS4).astype(np.float32) / 255
rng = np.random.default_rng(7)


def frame(i):
    x = int(i * 60 / N)
    y = int(20 + 6 * np.sin(i / 5.0))
    return big[y:y + 1080, x:x + 1920].copy()


def noisy(c):
    n = rng.normal(0, 0.012, c.shape[:2])[..., None] + rng.normal(0, 0.006, c.shape)
    return np.clip(c + n, 0, 1).astype(np.float32)


def bil(a, w, h):
    return cv2.resize(a, (w, h), interpolation=cv2.INTER_LINEAR)


def area(a, w, h):
    ih, iw = a.shape[:2]
    rx, ry = iw / w, ih / h
    if rx < 1.3 and ry < 1.3:
        return bil(a, w, h)
    acc = np.zeros((h, w, 3), np.float32)
    ws = 0
    gx, gy = np.meshgrid((np.arange(w) + 0.5) * rx - 0.5, (np.arange(h) + 0.5) * ry - 0.5)
    for j in range(4):
        fy = j - 1.5
        wy = 1 if j in (0, 3) else 2
        for i in range(4):
            fx = i - 1.5
            wx = 1 if i in (0, 3) else 2
            m = cv2.remap(a, (gx + fx * rx * 0.25).astype(np.float32),
                          (gy + fy * ry * 0.25).astype(np.float32), cv2.INTER_LINEAR,
                          borderMode=cv2.BORDER_REPLICATE)
            acc += m * (wx * wy)
            ws += wx * wy
    return acc / ws


def save(a, directory, i):
    image = (np.clip(a, 0, 1) * 255 + 0.5).astype(np.uint8)
    cv2.imwrite(str(Path(directory) / f'{i:04d}.png'), cv2.cvtColor(image, cv2.COLOR_RGB2BGR))


# Parameter baru merepresentasikan Auto video Pixora (sekitar Atur(44,14,18,7,8),
# dengan kekuatan Perencana mendekati 1 pada anggaran yang cukup).
P = {
    'OLD720': dict(w=1280, h=720, scale=bil, deblock=0.0,
                   enh=lambda c: lama(c, 1.4, 0.25, 0.06, 0.09, 0.65), keyint=30),
    'NEW720': dict(w=1280, h=720, scale=area, deblock=0.144,
                   enh=lambda c: baru(c, 0.282, 0.18, 0.032, 0.048, 0.056), keyint=60),
    'NEW540': dict(w=960, h=540, scale=area, deblock=0.144,
                   enh=lambda c: baru(c, 0.282, 0.18, 0.032, 0.048, 0.056), keyint=60),
    'PLAIN720': dict(w=1280, h=720, scale=area, deblock=0.0,
                     enh=lambda c: c, keyint=60),
}

for k in list(P) + ['CLEAN1080']:
    shutil.rmtree(k, ignore_errors=True)
    os.makedirs(k)

for i in range(N):
    clean = frame(i)
    nz = noisy(clean)
    save(clean, 'CLEAN1080', i)
    for k, p in P.items():
        before_scale = deblok(nz, p['deblock']) if p['deblock'] > 0 else nz
        small = p['scale'](before_scale, p['w'], p['h'])
        save(p['enh'](small), k, i)
    if i % 10 == 0:
        print('frame', i, flush=True)
print('done', flush=True)
