"""NumPy reference approximation for Pixora's spatial video effects.

The functions intentionally mirror the GLSL constants/ordering. GPU texture sampling,
color conversion, driver precision and hardware encoder behavior can still differ.
"""
import numpy as np


def lum(c):
    return c[..., 0] * 0.299 + c[..., 1] * 0.587 + c[..., 2] * 0.114


def sh(a, dx, dy):  # sample with clamp, offset in pixels (dx right, dy down)
    h, w = a.shape[:2]
    ys = np.clip(np.arange(h) + dy, 0, h - 1)
    xs = np.clip(np.arange(w) + dx, 0, w - 1)
    return a[ys][:, xs]


def smooth(e0, e1, x):
    t = np.clip((x - e0) / (e1 - e0), 0, 1)
    return t * t * (3 - 2 * t)


def coring(d, t):
    return np.where(d > t, d - t, np.where(d < -t, d + t, 0.0))


def deblok(c, strength):
    """Approximate FRAG_DEBLOK: selective 8x8 edge smoothing + weak bilateral 3x3."""
    strength = float(np.clip(strength, 0.0, 1.0))
    if strength <= 0.001:
        return c.copy()
    h, w = c.shape[:2]
    yy, xx = np.mgrid[0:h, 0:w]
    px = xx % 8
    py = yy % 8
    near_x = np.minimum(px, 7 - px)
    near_y = np.minimum(py, 7 - py)
    grid_x = 1.0 - smooth(0.0, 1.35, near_x)
    grid_y = 1.0 - smooth(0.0, 1.35, near_y)
    left_side = px < 4
    top_side = py < 4
    cross_x = np.where(left_side[..., None], sh(c, -1, 0), sh(c, 1, 0))
    inside_x = np.where(left_side[..., None], sh(c, 1, 0), sh(c, -1, 0))
    cross_y = np.where(top_side[..., None], sh(c, 0, -1), sh(c, 0, 1))
    inside_y = np.where(top_side[..., None], sh(c, 0, 1), sh(c, 0, -1))
    diff = lambda a, b: np.max(np.abs(a - b), axis=2)
    jump_x, jump_y = diff(c, cross_x), diff(c, cross_y)
    same_x, same_y = diff(c, inside_x), diff(c, inside_y)
    gate_x = smooth(same_x + 0.004, same_x + 0.032, jump_x) * (1.0 - smooth(0.085, 0.16, jump_x))
    gate_y = smooth(same_y + 0.004, same_y + 0.032, jump_y) * (1.0 - smooth(0.085, 0.16, jump_y))
    blend_x = grid_x * gate_x * (0.12 + 0.25 * strength)
    blend_y = grid_y * gate_y * (0.12 + 0.25 * strength)
    out = c + (cross_x - c) * (0.5 * blend_x[..., None])
    out = out + (cross_y - out) * (0.5 * blend_y[..., None])

    y0 = lum(out)
    sigma = 0.012 + 0.028 * strength
    total = out * 4.0
    weight_sum = np.full((h, w), 4.0, dtype=np.float32)
    for dy in (-1, 0, 1):
        for dx in (-1, 0, 1):
            if dx == 0 and dy == 0:
                continue
            q = sh(c, dx, dy)
            d = lum(q) - y0
            weight = np.exp(-(dx * dx + dy * dy) * 0.55) * np.exp(-(d * d) / (2.0 * sigma * sigma))
            total += q * weight[..., None]
            weight_sum += weight
    smooth_rgb = total / np.maximum(weight_sum[..., None], 1e-4)
    return np.clip(out + (smooth_rgb - out) * (0.10 * strength), 0.0, 1.0)


def baru(c, sharp, denoise, contrast, sat, detail):
    """Reference for the current FRAG shader; arguments are shader uniform values."""
    n = sh(c, 0, -1)
    s = sh(c, 0, 1)
    e = sh(c, 1, 0)
    w = sh(c, -1, 0)
    nw = sh(c, -1, -1)
    ne = sh(c, 1, -1)
    sw = sh(c, -1, 1)
    se = sh(c, 1, 1)
    blur = (c * 4 + (n + s + e + w) * 2 + (nw + ne + sw + se)) / 16
    yc = lum(c)
    yb = lum(blur)
    edge = np.abs(yc - yb)
    k = denoise * (1 - smooth(0.015, 0.09, edge))
    base = c + (blur - c) * k[..., None]
    ybase = lum(base)
    kroma = (base - ybase[..., None]) + ((blur - yb[..., None]) - (base - ybase[..., None])) * (denoise * 0.7)
    base = np.clip(ybase[..., None] + kroma, 0, 1)
    mn = np.minimum(np.minimum(n, s), np.minimum(np.minimum(e, w), c))
    mx = np.maximum(np.maximum(n, s), np.maximum(np.maximum(e, w), c))
    amp = np.sqrt(np.clip(np.minimum(mn, 1 - mx) / np.maximum(mx, 1e-4), 0, 1))
    rng = lum(mx) - lum(mn)
    gate = smooth(0.012 + 0.05 * denoise, 0.07 + 0.10 * denoise, rng)
    wgt = amp * (-0.17 * sharp * gate)[..., None]
    out = (base + (n + s + e + w) * wgt) / (1 + 4 * wgt)
    ring = (sh(c, 3, 0) + sh(c, -3, 0) + sh(c, 0, 3) + sh(c, 0, -3)) * 0.25
    d2 = coring(ybase - lum(ring), 0.014 + 0.025 * denoise)
    d2 = np.clip(d2, -0.055, 0.055)
    d2 = d2 * (1 - 0.65 * smooth(0.035, 0.075, np.abs(d2)))
    out = out + (0.30 * detail * d2)[..., None]
    out = np.clip(out, mn - 0.015, mx + 0.015)
    out = np.clip(out, 0, 1)
    out = (out - 0.5) * (1 + contrast) + 0.5
    l = lum(out)[..., None]
    out = l + (out - l) * (1 + sat)
    return np.clip(out, 0, 1)


def lama(c, sharp, denoise, contrast, sat, detail):
    """Previous shader approximation retained as a comparison baseline."""
    n = sh(c, 0, -1); s = sh(c, 0, 1); e = sh(c, 1, 0); w = sh(c, -1, 0)
    nw = sh(c, -1, -1); ne = sh(c, 1, -1); sw = sh(c, -1, 1); se = sh(c, 1, 1)
    blur = (c * 4 + (n + s + e + w) * 2 + (nw + ne + sw + se)) / 16
    y_blur = lum(blur); edge = np.abs(lum(c) - y_blur)
    k = denoise * (1 - smooth(0.015, 0.09, edge))
    base = c + (blur - c) * k[..., None]
    y_base = lum(base)
    kroma = (base - y_base[..., None]) + ((blur - y_blur[..., None]) - (base - y_base[..., None])) * (denoise * 0.7)
    base = np.clip(y_base[..., None] + kroma, 0, 1)
    mn = np.minimum(np.minimum(n, s), np.minimum(np.minimum(e, w), c)); mx = np.maximum(np.maximum(n, s), np.maximum(np.maximum(e, w), c))
    big = (c + sh(c, 4, 0) + sh(c, -4, 0) + sh(c, 0, 4) + sh(c, 0, -4) + sh(c, 3, 3) + sh(c, -3, 3) + sh(c, 3, -3) + sh(c, -3, -3)) / 9
    core = 0.012 + 0.03 * denoise
    d1 = coring(y_base - y_blur, core); d1 = np.clip(d1, -0.19, 0.19)
    gain = 1 - 0.5 * smooth(0.08, 0.19, np.abs(d1))
    d2 = coring(y_base - lum(big), 0.012); d2 = np.clip(d2, -0.23, 0.23)
    dl = sharp * gain * d1 + detail * d2
    out = base + dl[..., None]
    wide = 0.04 + 0.12 * detail
    out = np.clip(out, mn - wide, mx + wide); out = np.clip(out, 0, 1)
    out = (out - 0.5) * (1 + contrast) + 0.5
    l = lum(out)[..., None]; out = l + (out - l) * (1 + sat)
    return np.clip(out, 0, 1)
