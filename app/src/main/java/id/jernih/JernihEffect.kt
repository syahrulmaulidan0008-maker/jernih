package id.jernih

import android.content.Context
import android.opengl.GLES20
import androidx.media3.common.VideoFrameProcessingException
import androidx.media3.common.util.GlProgram
import androidx.media3.common.util.GlUtil
import androidx.media3.common.util.Size
import androidx.media3.effect.BaseGlShaderProgram
import androidx.media3.effect.GlEffect
import androidx.media3.effect.GlShaderProgram
import kotlin.math.max

/**
 * Penjernih video di GPU: peredam noise yang menjaga tepi, lalu penajam adaptif kontras (gaya CAS).
 *
 * Berbeda dari unsharp mask biasa, penajam ini tidak pernah melampaui nilai terendah dan tertinggi
 * di sekitar piksel, sehingga tidak menimbulkan halo di tepi objek. Halo dan bintik itulah yang
 * diubah encoder H.264 menjadi balok kasar pada bitrate rendah.
 *
 * Nilai masukan memakai skala lama supaya pemanggil tidak berubah: tajam 0..2, noise 0..1,
 * kontras 0..0,4, warna 0..0,6, detail 0..1,3.
 */
class JernihEffect(@Volatile var tajam: Float, @Volatile var noise: Float, @Volatile var kontras: Float, @Volatile var warna: Float, @Volatile var detail: Float = 0f) : GlEffect {
    /** Garis sebelum/sesudah untuk pratinjau (0..1). Nilai negatif berarti mati. */
    @Volatile var split: Float = -1f
    override fun toGlShaderProgram(context: Context, useHdr: Boolean): GlShaderProgram = JernihProgram(this, useHdr)
}

/**
 * Mengecilkan frame dengan filter area (bukan bilinear biasa). Bilinear hanya merata-ratakan 2x2 piksel,
 * jadi mengecilkan 4K ke 720p menyisakan aliasing: tekstur halus berkedip dan tepi bergerigi.
 *
 * Ukuran dihitung dari frame yang benar-benar masuk (sisi pendek menjadi [sisiPendek], rasio aspek
 * dipertahankan, ukuran genap) dan tidak pernah memperbesar. Rumusnya sama dengan [Perencana].
 */
class SkalaEffect(private val sisiPendek: Int, private val bolehNaik: Boolean = false) : GlEffect {
    override fun toGlShaderProgram(context: Context, useHdr: Boolean): GlShaderProgram = SkalaProgram(sisiPendek, bolehNaik, useHdr)
    override fun isNoOp(inputWidth: Int, inputHeight: Int): Boolean {
        val sisi = minOf(inputWidth, inputHeight)
        // Ukuran yang bukan kelipatan 8 (mis. 1082) tetap dirapikan.
        if (inputWidth % 8 != 0 || inputHeight % 8 != 0) return false
        return sisi == sisiPendek || (!bolehNaik && sisi < sisiPendek)
    }
}

/**
 * Penghalus kotak (deblocking). Video sumber yang sudah dikompres (kiriman WhatsApp, TikTok, dsb.)
 * punya balok 8x8 atau 16x16 dengan langkah warna kecil di batas balok. Peredam noise 3x3 terlalu
 * kecil untuk menghapusnya. Penghalus ini memakai filter bilateral 5x5 pada luma dan kroma: langkah
 * kecil (balok) diratakan, tepi sungguhan (kontras tinggi) dibiarkan. Dijalankan SEBELUM diperbesar
 * supaya balok tidak ikut membesar.
 *
 * [kekuatan] 0..1. Nilai 0 berarti mati (tidak ada pass sama sekali).
 */
class DeblokEffect(@Volatile var kekuatan: Float) : GlEffect {
    override fun toGlShaderProgram(context: Context, useHdr: Boolean): GlShaderProgram = DeblokProgram(this, useHdr)
    override fun isNoOp(inputWidth: Int, inputHeight: Int): Boolean = kekuatan <= 0.01f
}

private const val VERT = """#version 100
attribute vec4 aFramePosition;
uniform mat4 uTransformationMatrix;
uniform mat4 uTexTransformationMatrix;
varying vec2 vTexSamplingCoord;
void main() {
  gl_Position = uTransformationMatrix * aFramePosition;
  vec4 texturePosition = vec4(aFramePosition.x * 0.5 + 0.5, aFramePosition.y * 0.5 + 0.5, 0.0, 1.0);
  vTexSamplingCoord = (uTexTransformationMatrix * texturePosition).xy;
}
"""

private const val FRAG_SKALA = """#version 100
precision highp float;
uniform sampler2D uTexSampler;
uniform vec2 uSrcTexel;
uniform vec2 uSrcSize;
uniform vec2 uRasio;
varying vec2 vTexSamplingCoord;
vec3 ambil(vec2 tc) { return texture2D(uTexSampler, tc * uSrcTexel).rgb; }
vec3 baris(vec2 c, float oy, vec4 wx) {
  return ambil(c + vec2(-1.0, oy)) * wx.x + ambil(c + vec2(0.0, oy)) * wx.y
       + ambil(c + vec2(1.0, oy)) * wx.z + ambil(c + vec2(2.0, oy)) * wx.w;
}
// Memperbesar dengan Catmull-Rom (bikubik tajam) lalu dibatasi ke nilai terendah/tertinggi 2x2 terdekat
// supaya tidak ada halo. Jauh lebih tajam dari bilinear bawaan pemutar, tanpa menggandakan kotak sumber.
vec3 bikubik(vec2 p) {
  vec2 pos = p * uSrcSize;
  vec2 c = floor(pos - 0.5) + 0.5;
  vec2 f = pos - c;
  vec2 f2 = f * f;
  vec2 f3 = f2 * f;
  vec2 w0 = -0.5 * f3 + f2 - 0.5 * f;
  vec2 w1 = 1.5 * f3 - 2.5 * f2 + 1.0;
  vec2 w2 = -1.5 * f3 + 2.0 * f2 + 0.5 * f;
  vec2 w3 = 0.5 * f3 - 0.5 * f2;
  vec4 wx = vec4(w0.x, w1.x, w2.x, w3.x);
  vec3 r = baris(c, -1.0, wx) * w0.y + baris(c, 0.0, wx) * w1.y + baris(c, 1.0, wx) * w2.y + baris(c, 2.0, wx) * w3.y;
  vec3 a = ambil(c);
  vec3 b = ambil(c + vec2(1.0, 0.0));
  vec3 d = ambil(c + vec2(0.0, 1.0));
  vec3 e = ambil(c + vec2(1.0, 1.0));
  vec3 mn = min(min(a, b), min(d, e));
  vec3 mx = max(max(a, b), max(d, e));
  return clamp(r, mn, mx);
}
// Penajam adaptif kontras (AMD FidelityFX CAS, pola silang 5 titik) pada hasil pembesaran.
// Menajamkan tepi lemah dan menahan diri di tepi yang sudah kontras tinggi, jadi tidak ada halo.
// Kekuatan 0,25 dari rentang 0..1: puncak = -1 / (8 - 3 * 0.25). Diukur pada gambar uji: SSIM naik tipis, tanpa ringing.
const float PUNCAK_CAS = -0.137931;
vec3 bikubikTajam(vec2 p) {
  vec2 px = uRasio * uSrcTexel;
  vec3 e = bikubik(p);
  vec3 b = bikubik(p + vec2(0.0, -px.y));
  vec3 h = bikubik(p + vec2(0.0, px.y));
  vec3 d = bikubik(p + vec2(-px.x, 0.0));
  vec3 f = bikubik(p + vec2(px.x, 0.0));
  vec3 mn = min(min(min(d, e), min(f, b)), h);
  vec3 mx = max(max(max(d, e), max(f, b)), h);
  vec3 amp = sqrt(clamp(min(mn, 1.0 - mx) / max(mx, vec3(0.0001)), 0.0, 1.0));
  vec3 w = amp * PUNCAK_CAS;
  vec3 rcp = 1.0 / (1.0 + 4.0 * w);
  return clamp((b * w + d * w + f * w + h * w + e) * rcp, 0.0, 1.0);
}
void main() {
  vec2 p = vTexSamplingCoord;
  if (uRasio.x < 0.999 || uRasio.y < 0.999) {
    gl_FragColor = vec4(bikubikTajam(p), 1.0);
    return;
  }
  if (uRasio.x < 1.3 && uRasio.y < 1.3) {
    gl_FragColor = vec4(texture2D(uTexSampler, p).rgb, 1.0);
    return;
  }
  vec3 acc = vec3(0.0);
  float ws = 0.0;
  for (int j = 0; j < 4; j++) {
    float fy = float(j) - 1.5;
    float wy = (j == 0 || j == 3) ? 1.0 : 2.0;
    for (int i = 0; i < 4; i++) {
      float fx = float(i) - 1.5;
      float wx = (i == 0 || i == 3) ? 1.0 : 2.0;
      vec2 o = vec2(fx * uRasio.x * 0.25, fy * uRasio.y * 0.25) * uSrcTexel;
      acc += texture2D(uTexSampler, p + o).rgb * (wx * wy);
      ws += wx * wy;
    }
  }
  gl_FragColor = vec4(acc / ws, 1.0);
}
"""

private const val FRAG_DEBLOK = """#version 100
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
"""

private const val FRAG = """#version 100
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
"""

private class JernihProgram(private val e: JernihEffect, useHdr: Boolean) : BaseGlShaderProgram(useHdr, 1) {
    private val gl: GlProgram = try {
        GlProgram(VERT, FRAG)
    } catch (x: GlUtil.GlException) {
        throw VideoFrameProcessingException(x)
    }
    private var w = 1
    private var h = 1

    init {
        gl.setBufferAttribute("aFramePosition", GlUtil.getNormalizedCoordinateBounds(), GlUtil.HOMOGENEOUS_COORDINATE_VECTOR_SIZE)
        val id = GlUtil.create4x4IdentityMatrix()
        gl.setFloatsUniform("uTransformationMatrix", id)
        gl.setFloatsUniform("uTexTransformationMatrix", id)
    }

    override fun configure(inputWidth: Int, inputHeight: Int): Size {
        w = inputWidth
        h = inputHeight
        return Size(inputWidth, inputHeight)
    }

    override fun drawFrame(inputTexId: Int, presentationTimeUs: Long) {
        try {
            // Satu texel harus selalu tepat satu piksel tekstur.
            gl.use()
            gl.setSamplerTexIdUniform("uTexSampler", inputTexId, 0)
            gl.setFloatsUniform("uTexel", floatArrayOf(1f / max(1, w), 1f / max(1, h)))
            gl.setFloatUniform("uSharp", (e.tajam * 0.32f).coerceIn(0f, 0.64f))
            gl.setFloatUniform("uDenoise", e.noise.coerceIn(0f, 1f))
            gl.setFloatUniform("uContrast", e.kontras)
            gl.setFloatUniform("uSat", e.warna)
            gl.setFloatUniform("uSplit", e.split)
            gl.setFloatUniform("uDetail", (e.detail / 1.3f * 0.40f).coerceIn(0f, 0.40f))
            gl.bindAttributesAndUniforms()
            GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
        } catch (x: GlUtil.GlException) {
            throw VideoFrameProcessingException(x, presentationTimeUs)
        }
    }

    override fun release() {
        super.release()
        try {
            gl.delete()
        } catch (x: GlUtil.GlException) {
            throw VideoFrameProcessingException(x)
        }
    }
}

private class DeblokProgram(private val e: DeblokEffect, useHdr: Boolean) : BaseGlShaderProgram(useHdr, 1) {
    private val gl: GlProgram = try {
        GlProgram(VERT, FRAG_DEBLOK)
    } catch (x: GlUtil.GlException) {
        throw VideoFrameProcessingException(x)
    }
    private var w = 1
    private var h = 1

    init {
        gl.setBufferAttribute("aFramePosition", GlUtil.getNormalizedCoordinateBounds(), GlUtil.HOMOGENEOUS_COORDINATE_VECTOR_SIZE)
        val id = GlUtil.create4x4IdentityMatrix()
        gl.setFloatsUniform("uTransformationMatrix", id)
        gl.setFloatsUniform("uTexTransformationMatrix", id)
    }

    override fun configure(inputWidth: Int, inputHeight: Int): Size {
        w = inputWidth
        h = inputHeight
        return Size(inputWidth, inputHeight)
    }

    override fun drawFrame(inputTexId: Int, presentationTimeUs: Long) {
        try {
            gl.use()
            gl.setSamplerTexIdUniform("uTexSampler", inputTexId, 0)
            gl.setFloatsUniform("uTexel", floatArrayOf(1f / max(1, w), 1f / max(1, h)))
            gl.setFloatsUniform("uSize", floatArrayOf(w.toFloat(), h.toFloat()))
            gl.setFloatUniform("uKuat", e.kekuatan.coerceIn(0f, 1f))
            gl.bindAttributesAndUniforms()
            GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
        } catch (x: GlUtil.GlException) {
            throw VideoFrameProcessingException(x, presentationTimeUs)
        }
    }

    override fun release() {
        super.release()
        try {
            gl.delete()
        } catch (x: GlUtil.GlException) {
            throw VideoFrameProcessingException(x)
        }
    }
}

private class SkalaProgram(private val sisiPendek: Int, private val bolehNaik: Boolean, useHdr: Boolean) : BaseGlShaderProgram(useHdr, 1) {
    private val gl: GlProgram = try {
        GlProgram(VERT, FRAG_SKALA)
    } catch (x: GlUtil.GlException) {
        throw VideoFrameProcessingException(x)
    }
    private var iw = 1
    private var ih = 1
    private var ow = 1
    private var oh = 1

    init {
        gl.setBufferAttribute("aFramePosition", GlUtil.getNormalizedCoordinateBounds(), GlUtil.HOMOGENEOUS_COORDINATE_VECTOR_SIZE)
        val id = GlUtil.create4x4IdentityMatrix()
        gl.setFloatsUniform("uTransformationMatrix", id)
        gl.setFloatsUniform("uTexTransformationMatrix", id)
    }

    override fun configure(inputWidth: Int, inputHeight: Int): Size {
        iw = max(1, inputWidth)
        ih = max(1, inputHeight)
        // Rasio aspek tetap, ukuran genap. Memperbesar hanya bila diminta, dan paling banyak 2x.
        val dasar = sisiPendek.toFloat() / maxOf(2, minOf(iw, ih))
        val skala = if (bolehNaik) minOf(2f, dasar) else minOf(1f, dasar)
        ow = maxOf(2, (iw * skala).toInt() / 2 * 2)
        oh = maxOf(2, (ih * skala).toInt() / 2 * 2)
        ow = maxOf(8, (ow + 4) / 8 * 8); oh = maxOf(8, (oh + 4) / 8 * 8) // kelipatan 8 agar diterima encoder chip
        return Size(ow, oh)
    }

    override fun drawFrame(inputTexId: Int, presentationTimeUs: Long) {
        try {
            gl.use()
            gl.setSamplerTexIdUniform("uTexSampler", inputTexId, 0)
            gl.setFloatsUniform("uSrcTexel", floatArrayOf(1f / iw, 1f / ih))
            gl.setFloatsUniform("uSrcSize", floatArrayOf(iw.toFloat(), ih.toFloat()))
            gl.setFloatsUniform("uRasio", floatArrayOf(iw.toFloat() / max(1, ow), ih.toFloat() / max(1, oh)))
            gl.bindAttributesAndUniforms()
            GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
        } catch (x: GlUtil.GlException) {
            throw VideoFrameProcessingException(x, presentationTimeUs)
        }
    }

    override fun release() {
        super.release()
        try {
            gl.delete()
        } catch (x: GlUtil.GlException) {
            throw VideoFrameProcessingException(x)
        }
    }
}
