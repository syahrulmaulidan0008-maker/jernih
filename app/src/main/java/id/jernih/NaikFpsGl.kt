package id.jernih

import android.opengl.GLES20
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer

// Shader untuk fitur Naikkan FPS (GLSL ES 1.00). Divalidasi oleh tools/uji/UjiShader.py di CI.

private const val VERT_NAIK = """#version 100
attribute vec2 aPos;
varying vec2 vUv;
void main() {
  vUv = aPos * 0.5 + 0.5;
  gl_Position = vec4(aPos, 0.0, 1.0);
}
"""

/** Menyalin bingkai decoder (tekstur eksternal) ke tekstur biasa dalam posisi tegak. */
private const val FRAG_OES_TEGAK = """#version 100
#extension GL_OES_EGL_image_external : require
precision highp float;
varying vec2 vUv;
uniform samplerExternalOES uTex;
uniform mat4 uMat;
uniform int uRot;
void main() {
  vec2 u = vUv;
  vec2 st = u;
  if (uRot == 90) {
    st = vec2(1.0 - u.y, u.x);
  } else if (uRot == 180) {
    st = vec2(1.0 - u.x, 1.0 - u.y);
  } else if (uRot == 270) {
    st = vec2(u.y, 1.0 - u.x);
  }
  vec2 tc = (uMat * vec4(st, 0.0, 1.0)).xy;
  gl_FragColor = vec4(texture2D(uTex, tc).rgb, 1.0);
}
"""

/** Memperkecil bingkai menjadi citra luma kecil untuk perkiraan gerak. */
private const val FRAG_KECIL = """#version 100
precision highp float;
varying vec2 vUv;
uniform sampler2D uTex;
uniform vec2 uOfs;
void main() {
  vec3 c = texture2D(uTex, vUv + vec2(-uOfs.x, -uOfs.y)).rgb
         + texture2D(uTex, vUv + vec2(uOfs.x, -uOfs.y)).rgb
         + texture2D(uTex, vUv + vec2(-uOfs.x, uOfs.y)).rgb
         + texture2D(uTex, vUv + vec2(uOfs.x, uOfs.y)).rgb;
  float y = dot(c * 0.25, vec3(0.299, 0.587, 0.114));
  gl_FragColor = vec4(y, y, y, 1.0);
}
"""

/**
 * Interpolasi bingkai: piksel diambil dari A dan B sepanjang vektor gerak blok, lalu dicampur
 * dengan campuran statis menurut bobot blok. uPeta memetakan koordinat keluaran ke koordinat sumber
 * (untuk rasio dan mode isi atau pas); di luar sumber hasilnya hitam.
 */
private const val FRAG_INTERP = """#version 100
precision highp float;
varying vec2 vUv;
uniform sampler2D uA;
uniform sampler2D uB;
uniform sampler2D uMedan;
uniform vec4 uPeta;
uniform vec2 uLow;
uniform vec2 uSkalaVek;
uniform float uFrac;
uniform float uKode;
void main() {
  vec2 s = uPeta.xy + vUv * uPeta.zw;
  if (s.x < 0.0 || s.y < 0.0 || s.x > 1.0 || s.y > 1.0) {
    gl_FragColor = vec4(0.0, 0.0, 0.0, 1.0);
    return;
  }
  vec4 m = texture2D(uMedan, s * uSkalaVek);
  vec2 v = (m.xy * 2.0 - 1.0) * uKode / uLow;
  vec3 cA = texture2D(uA, s - uFrac * v).rgb;
  vec3 cB = texture2D(uB, s + (1.0 - uFrac) * v).rgb;
  vec3 sA = texture2D(uA, s).rgb;
  vec3 sB = texture2D(uB, s).rgb;
  // Jangan mencampur dua gambar yang berbeda (muncul bayangan ganda). Bila gerak tidak bisa
  // diperkirakan, atau kedua hasil geser tidak cocok, pakai frame asli yang terdekat.
  float dekat = step(0.5, uFrac);
  vec3 asli = mix(sA, sB, dekat);
  float beda = dot(abs(cA - cB), vec3(0.3333));
  vec3 mc = mix(mix(cA, cB, uFrac), mix(cA, cB, dekat), smoothstep(0.06, 0.18, beda));
  gl_FragColor = vec4(mix(asli, mc, smoothstep(0.35, 0.65, m.z)), 1.0);
}
"""

internal object GlNaik {
    val VERT = VERT_NAIK
    val OES_TEGAK = FRAG_OES_TEGAK
    val KECIL = FRAG_KECIL
    val INTERP = FRAG_INTERP

    private val quad: FloatBuffer = ByteBuffer.allocateDirect(8 * 4).order(ByteOrder.nativeOrder()).asFloatBuffer().apply {
        put(floatArrayOf(-1f, -1f, 1f, -1f, -1f, 1f, 1f, 1f)); position(0)
    }

    fun periksa(tahap: String) {
        val e = GLES20.glGetError()
        if (e != GLES20.GL_NO_ERROR) throw IllegalStateException("Galat OpenGL pada $tahap (0x${Integer.toHexString(e)})")
    }

    private fun kompilasi(tipe: Int, sumber: String): Int {
        val id = GLES20.glCreateShader(tipe)
        GLES20.glShaderSource(id, sumber)
        GLES20.glCompileShader(id)
        val ok = IntArray(1)
        GLES20.glGetShaderiv(id, GLES20.GL_COMPILE_STATUS, ok, 0)
        if (ok[0] == 0) {
            val log = GLES20.glGetShaderInfoLog(id)
            GLES20.glDeleteShader(id)
            throw IllegalStateException("Shader gagal dikompilasi: $log")
        }
        return id
    }

    fun program(vert: String, frag: String): Int {
        val v = kompilasi(GLES20.GL_VERTEX_SHADER, vert)
        val f = kompilasi(GLES20.GL_FRAGMENT_SHADER, frag)
        val p = GLES20.glCreateProgram()
        GLES20.glAttachShader(p, v)
        GLES20.glAttachShader(p, f)
        GLES20.glLinkProgram(p)
        val ok = IntArray(1)
        GLES20.glGetProgramiv(p, GLES20.GL_LINK_STATUS, ok, 0)
        GLES20.glDeleteShader(v)
        GLES20.glDeleteShader(f)
        if (ok[0] == 0) {
            val log = GLES20.glGetProgramInfoLog(p)
            GLES20.glDeleteProgram(p)
            throw IllegalStateException("Program shader gagal ditautkan: $log")
        }
        return p
    }

    fun teksturRgba(w: Int, h: Int, data: ByteBuffer? = null): Int {
        val id = IntArray(1)
        GLES20.glGenTextures(1, id, 0)
        GLES20.glBindTexture(GLES20.GL_TEXTURE_2D, id[0])
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MIN_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_MAG_FILTER, GLES20.GL_LINEAR)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_S, GLES20.GL_CLAMP_TO_EDGE)
        GLES20.glTexParameteri(GLES20.GL_TEXTURE_2D, GLES20.GL_TEXTURE_WRAP_T, GLES20.GL_CLAMP_TO_EDGE)
        GLES20.glTexImage2D(GLES20.GL_TEXTURE_2D, 0, GLES20.GL_RGBA, w, h, 0, GLES20.GL_RGBA, GLES20.GL_UNSIGNED_BYTE, data)
        periksa("membuat tekstur ${w}x$h")
        return id[0]
    }

    fun fbo(tekstur: Int): Int {
        val id = IntArray(1)
        GLES20.glGenFramebuffers(1, id, 0)
        GLES20.glBindFramebuffer(GLES20.GL_FRAMEBUFFER, id[0])
        GLES20.glFramebufferTexture2D(GLES20.GL_FRAMEBUFFER, GLES20.GL_COLOR_ATTACHMENT0, GLES20.GL_TEXTURE_2D, tekstur, 0)
        val st = GLES20.glCheckFramebufferStatus(GLES20.GL_FRAMEBUFFER)
        if (st != GLES20.GL_FRAMEBUFFER_COMPLETE) throw IllegalStateException("Framebuffer tidak lengkap (0x${Integer.toHexString(st)})")
        return id[0]
    }

    fun gambarQuad(program: Int) {
        val loc = GLES20.glGetAttribLocation(program, "aPos")
        GLES20.glEnableVertexAttribArray(loc)
        GLES20.glVertexAttribPointer(loc, 2, GLES20.GL_FLOAT, false, 0, quad)
        GLES20.glDrawArrays(GLES20.GL_TRIANGLE_STRIP, 0, 4)
        GLES20.glDisableVertexAttribArray(loc)
    }
}
