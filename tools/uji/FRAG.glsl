#version 100
precision highp float;
uniform sampler2D uTexSampler;
uniform vec2 uTexel;
uniform float uSharp;
uniform float uDenoise;
uniform float uContrast;
uniform float uSat;
uniform float uSplit;
uniform float uDetail;
varying vec2 vTexSamplingCoord;
float lum(vec3 c) { return dot(c, vec3(0.299, 0.587, 0.114)); }
vec3 tex(vec2 q) { return texture2D(uTexSampler, q).rgb; }
float coring(float d, float t) { return d > t ? d - t : (d < -t ? d + t : 0.0); }
void main() {
  vec2 p = vTexSamplingCoord;
  float dx = uTexel.x;
  float dy = uTexel.y;
  vec3 c = tex(p);
  if (uSplit >= 0.0) {
    if (abs(p.x - uSplit) < dx * 1.5) { gl_FragColor = vec4(1.0, 1.0, 1.0, 1.0); return; }
    if (p.x < uSplit) { gl_FragColor = vec4(c, 1.0); return; }
  }
  vec3 n  = tex(p + vec2(0.0, -dy));
  vec3 s  = tex(p + vec2(0.0, dy));
  vec3 e  = tex(p + vec2(dx, 0.0));
  vec3 w  = tex(p + vec2(-dx, 0.0));
  vec3 nw = tex(p + vec2(-dx, -dy));
  vec3 ne = tex(p + vec2(dx, -dy));
  vec3 sw = tex(p + vec2(-dx, dy));
  vec3 se = tex(p + vec2(dx, dy));

  // 1. Peredam noise yang menjaga tepi. Warna (kroma) dihaluskan lebih kuat karena mata kurang peka
  //    padanya, dan encoder jadi menghemat bit untuk gambar yang penting.
  vec3 blur = (c * 4.0 + (n + s + e + w) * 2.0 + (nw + ne + sw + se)) / 16.0;
  float yc = lum(c);
  float yBlur = lum(blur);
  float edge = abs(yc - yBlur);
  float k = uDenoise * (1.0 - smoothstep(0.015, 0.09, edge));
  vec3 base = mix(c, blur, k);
  float yBase = lum(base);
  vec3 kroma = mix(base - vec3(yBase), blur - vec3(yBlur), uDenoise * 0.7);
  base = clamp(vec3(yBase) + kroma, 0.0, 1.0);

  // 2. Penajam adaptif kontras. Tidak menajamkan area rata (noise dan gradasi langit), dan batas
  //    ambang naik mengikuti kekuatan peredam noise supaya noise tidak ikut diperkuat.
  vec3 mn = min(min(n, s), min(min(e, w), c));
  vec3 mx = max(max(n, s), max(max(e, w), c));
  vec3 amp = sqrt(clamp(min(mn, 1.0 - mx) / max(mx, vec3(0.0001)), 0.0, 1.0));
  float rng = lum(mx) - lum(mn);
  float gate = smoothstep(0.012 + 0.05 * uDenoise, 0.07 + 0.10 * uDenoise, rng);
  vec3 wgt = amp * (-0.17 * uSharp * gate);
  vec3 outc = (base + (n + s + e + w) * wgt) / (1.0 + 4.0 * wgt);

  // 3. Detail halus: kontras lokal pada skala lebih besar, lembut dan dibatasi.
  vec3 ring = (tex(p + vec2(2.5 * dx, 0.0)) + tex(p + vec2(-2.5 * dx, 0.0)) + tex(p + vec2(0.0, 2.5 * dy)) + tex(p + vec2(0.0, -2.5 * dy))) * 0.25;
  float d2 = coring(yBase - lum(ring), 0.014 + 0.025 * uDenoise);
  d2 = clamp(d2, -0.055, 0.055);
  d2 *= 1.0 - 0.65 * smoothstep(0.035, 0.075, abs(d2));
  outc += vec3(0.30 * uDetail * d2);

  // Penjaga halo lebih ketat: detail tambahan tidak boleh membuat kontur seperti garis putih/hitam.
  outc = clamp(outc, mn - 0.015, mx + 0.015);
  outc = clamp(outc, 0.0, 1.0);
  outc = (outc - 0.5) * (1.0 + uContrast) + 0.5;
  float l = lum(outc);
  outc = mix(vec3(l), outc, 1.0 + uSat);
  gl_FragColor = vec4(clamp(outc, 0.0, 1.0), 1.0);
}
