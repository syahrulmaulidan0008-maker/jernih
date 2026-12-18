#version 100
precision highp float;
uniform sampler2D uTexSampler;
uniform vec2 uTexel;
uniform vec2 uSize;
uniform float uKuat;
varying vec2 vTexSamplingCoord;
float lum(vec3 c) { return dot(c, vec3(0.299, 0.587, 0.114)); }
float beda(vec3 a, vec3 b) {
  vec3 d = abs(a - b);
  return max(max(d.r, d.g), d.b);
}
vec3 tex(vec2 p) { return texture2D(uTexSampler, p).rgb; }
void main() {
  vec2 p = vTexSamplingCoord;
  vec3 c = tex(p);
  float kuat = clamp(uKuat, 0.0, 1.0);
  if (kuat <= 0.001) { gl_FragColor = vec4(c, 1.0); return; }

  // Peredaman batas blok 8x8 yang selektif. Hanya piksel dekat garis kisi yang disentuh,
  // dan hanya bila loncatan antarblok lebih besar daripada perubahan di sisi dalam blok.
  // Tepi nyata yang kuat dilewati agar kontur objek tidak ikut kabur.
  vec2 piksel = floor(p * uSize);
  vec2 fase = mod(piksel, 8.0);
  float dekatX = min(fase.x, 7.0 - fase.x);
  float dekatY = min(fase.y, 7.0 - fase.y);
  float kisiX = 1.0 - smoothstep(0.0, 1.35, dekatX);
  float kisiY = 1.0 - smoothstep(0.0, 1.35, dekatY);

  vec2 arahX = fase.x < 4.0 ? vec2(-uTexel.x, 0.0) : vec2(uTexel.x, 0.0);
  vec2 arahY = fase.y < 4.0 ? vec2(0.0, -uTexel.y) : vec2(0.0, uTexel.y);
  vec3 lintasX = tex(p + arahX);
  vec3 dalamX = tex(p - arahX);
  vec3 lintasY = tex(p + arahY);
  vec3 dalamY = tex(p - arahY);
  float loncatX = beda(c, lintasX);
  float loncatY = beda(c, lintasY);
  float dalamXDiff = beda(c, dalamX);
  float dalamYDiff = beda(c, dalamY);
  float gerbangX = smoothstep(dalamXDiff + 0.004, dalamXDiff + 0.032, loncatX)
                 * (1.0 - smoothstep(0.085, 0.16, loncatX));
  float gerbangY = smoothstep(dalamYDiff + 0.004, dalamYDiff + 0.032, loncatY)
                 * (1.0 - smoothstep(0.085, 0.16, loncatY));
  float blendX = kisiX * gerbangX * (0.12 + 0.25 * kuat);
  float blendY = kisiY * gerbangY * (0.12 + 0.25 * kuat);
  vec3 hasil = mix(c, (c + lintasX) * 0.5, blendX);
  hasil = mix(hasil, (hasil + lintasY) * 0.5, blendY);

  // Bilateral 3x3 ringan untuk mengurangi mosquito noise/kuantisasi di dalam blok.
  // Bobot luma menjaga detail kontras tinggi; pass ini sengaja lemah agar tekstur tidak lumer.
  float yc = lum(hasil);
  float sigma = 0.012 + 0.028 * kuat;
  vec3 jumlah = hasil * 4.0;
  float bobot = 4.0;
  for (int j = -1; j <= 1; j++) {
    for (int i = -1; i <= 1; i++) {
      if (i == 0 && j == 0) continue;
      vec3 q = tex(p + vec2(float(i), float(j)) * uTexel);
      float d = lum(q) - yc;
      float w = exp(-float(i * i + j * j) * 0.55) * exp(-(d * d) / (2.0 * sigma * sigma));
      jumlah += q * w;
      bobot += w;
    }
  }
  vec3 halus = jumlah / max(bobot, 0.0001);
  hasil = mix(hasil, halus, 0.10 * kuat);
  gl_FragColor = vec4(clamp(hasil, 0.0, 1.0), 1.0);
}
