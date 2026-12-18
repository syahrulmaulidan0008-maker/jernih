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

/** Penajam dan peredam noise video di GPU, dijalankan pada setiap frame setelah diubah ukurannya. */
class JernihEffect(@Volatile var tajam: Float, @Volatile var noise: Float, @Volatile var kontras: Float, @Volatile var warna: Float, @Volatile var detail: Float = 0f) : GlEffect {
    /** Garis sebelum/sesudah untuk pratinjau (0..1). Nilai negatif berarti mati. */
    @Volatile var split: Float = -1f
    override fun toGlShaderProgram(context: Context, useHdr: Boolean): GlShaderProgram = JernihProgram(this, useHdr)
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
void main() {
  vec2 p = vTexSamplingCoord;
  float dx = uTexel.x;
  float dy = uTexel.y;
  vec3 c  = texture2D(uTexSampler, p).rgb;
  if (uSplit >= 0.0) {
    if (abs(p.x - uSplit) < dx * 1.5) { gl_FragColor = vec4(1.0, 1.0, 1.0, 1.0); return; }
    if (p.x < uSplit) { gl_FragColor = vec4(c, 1.0); return; }
  }
  vec3 n  = texture2D(uTexSampler, p + vec2(0.0, -dy)).rgb;
  vec3 s  = texture2D(uTexSampler, p + vec2(0.0, dy)).rgb;
  vec3 e  = texture2D(uTexSampler, p + vec2(dx, 0.0)).rgb;
  vec3 w  = texture2D(uTexSampler, p + vec2(-dx, 0.0)).rgb;
  vec3 nw = texture2D(uTexSampler, p + vec2(-dx, -dy)).rgb;
  vec3 ne = texture2D(uTexSampler, p + vec2(dx, -dy)).rgb;
  vec3 sw = texture2D(uTexSampler, p + vec2(-dx, dy)).rgb;
  vec3 se = texture2D(uTexSampler, p + vec2(dx, dy)).rgb;
  vec3 blur = (c * 4.0 + (n + s + e + w) * 2.0 + (nw + ne + sw + se)) / 16.0;
  float yBlur = lum(blur);
  float edge = abs(lum(c) - yBlur);
  float k = uDenoise * (1.0 - smoothstep(0.015, 0.09, edge));
  vec3 base = mix(c, blur, k);
  float yBase = lum(base);
  vec3 kroma = mix(base - vec3(yBase), blur - vec3(yBlur), uDenoise * 0.7);
  base = clamp(vec3(yBase) + kroma, 0.0, 1.0);
  vec3 mn = min(min(n, s), min(min(e, w), c));
  vec3 mx = max(max(n, s), max(max(e, w), c));
  vec3 big = (c + texture2D(uTexSampler, p + vec2(4.0 * dx, 0.0)).rgb + texture2D(uTexSampler, p + vec2(-4.0 * dx, 0.0)).rgb + texture2D(uTexSampler, p + vec2(0.0, 4.0 * dy)).rgb + texture2D(uTexSampler, p + vec2(0.0, -4.0 * dy)).rgb + texture2D(uTexSampler, p + vec2(3.0 * dx, 3.0 * dy)).rgb + texture2D(uTexSampler, p + vec2(-3.0 * dx, 3.0 * dy)).rgb + texture2D(uTexSampler, p + vec2(3.0 * dx, -3.0 * dy)).rgb + texture2D(uTexSampler, p + vec2(-3.0 * dx, -3.0 * dy)).rgb) / 9.0;
  float core = 0.012 + 0.03 * uDenoise;
  float d1 = yBase - yBlur;
  d1 = d1 > core ? d1 - core : (d1 < -core ? d1 + core : 0.0);
  d1 = clamp(d1, -0.19, 0.19);
  float gain = 1.0 - 0.5 * smoothstep(0.08, 0.19, abs(d1));
  float d2 = yBase - lum(big);
  d2 = d2 > 0.012 ? d2 - 0.012 : (d2 < -0.012 ? d2 + 0.012 : 0.0);
  d2 = clamp(d2, -0.23, 0.23);
  float dl = uSharp * gain * d1 + uDetail * d2;
  vec3 outc = base + vec3(dl);
  float lebar = 0.04 + 0.12 * uDetail;
  outc = clamp(outc, mn - lebar, mx + lebar);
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
            // Satu texel harus selalu tepat satu piksel tekstur, termasuk sumber 4K.
            gl.use()
            gl.setSamplerTexIdUniform("uTexSampler", inputTexId, 0)
            gl.setFloatsUniform("uTexel", floatArrayOf(1f / max(1, w), 1f / max(1, h)))
            gl.setFloatUniform("uSharp", e.tajam)
            gl.setFloatUniform("uDenoise", e.noise)
            gl.setFloatUniform("uContrast", e.kontras)
            gl.setFloatUniform("uSat", e.warna)
            gl.setFloatUniform("uSplit", e.split)
            gl.setFloatUniform("uDetail", e.detail)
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
