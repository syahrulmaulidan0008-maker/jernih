package id.jernih

import android.content.Context
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.SurfaceTexture
import android.graphics.Typeface
import android.media.MediaPlayer
import android.view.Surface
import android.view.TextureView
import android.view.View
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView

/** Huruf aplikasi dan bagian tampilan desain kaca. */
object Rupa {
    var biasa: Typeface = Typeface.DEFAULT
    var tebal: Typeface = Typeface.DEFAULT_BOLD
    fun muat(c: Context) {
        try {
            biasa = Typeface.createFromAsset(c.assets, "pjs_biasa.ttf")
            tebal = Typeface.createFromAsset(c.assets, "pjs_tebal.ttf")
        } catch (e: Throwable) { /* pakai huruf bawaan */ }
    }

    private fun dp(c: Context, v: Int) = (v * c.resources.displayMetrics.density).toInt()

    fun seni(c: Context, res: Int): ImageView = ImageView(c).apply {
        setImageResource(res); scaleType = ImageView.ScaleType.FIT_CENTER
        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
    }

    private fun tulisan(c: Context, s: String, ukuran: Float, warna: Int, huruf: Typeface) = TextView(c).apply {
        text = s; textSize = ukuran; setTextColor(warna); typeface = huruf
    }

    /** Kartu "Pilih foto" di beranda. */
    fun barisPilih(c: Context, ikon: Int, judul: String, ket: String, aksi: () -> Unit): View = LinearLayout(c).apply {
        gravity = android.view.Gravity.CENTER_VERTICAL
        background = KacaDrawable(c, 22f)
        setPadding(dp(c, 14), dp(c, 12), dp(c, 14), dp(c, 12))
        addView(seni(c, ikon), LinearLayout.LayoutParams(dp(c, 42), dp(c, 42)))
        val teks = LinearLayout(c).apply { orientation = LinearLayout.VERTICAL; setPadding(dp(c, 12), 0, dp(c, 8), 0) }
        teks.addView(tulisan(c, judul, 15f, Tema.teks, tebal))
        teks.addView(tulisan(c, ket, 12.5f, Tema.teks2, biasa))
        addView(teks, LinearLayout.LayoutParams(0, -2, 1f))
        addView(tulisan(c, "\u203A", 24f, Tema.aksen, tebal))
        isClickable = true; isFocusable = true
        contentDescription = "$judul. $ket"
        setOnClickListener { aksi() }
        tekan()
    }

    /** Kartu fitur kecil di beranda (penanda, bukan tombol). */
    fun fitur(c: Context, ikon: Int, judul: String, ket: String): View = LinearLayout(c).apply {
        orientation = LinearLayout.VERTICAL
        background = KacaDrawable(c, 18f)
        setPadding(dp(c, 10), dp(c, 12), dp(c, 8), dp(c, 12))
        addView(seni(c, ikon), LinearLayout.LayoutParams(dp(c, 32), dp(c, 32)))
        addView(tulisan(c, judul, 12f, Tema.teks, tebal).apply { setPadding(0, dp(c, 6), 0, 0) })
        addView(tulisan(c, ket, 11f, Tema.teks2, biasa))
    }
}

/**
 * Ilustrasi bergerak tanpa suara. Latar videonya sudah diwarnai sama dengan latar aplikasi dan tepinya dipudarkan.
 * Saat ekspor, unggah, atau naik FPS berjalan, hanya gambar diam yang tampil supaya decoder dan memori tidak berebut.
 */
class KVideo(ctx: Context, private val video: Int, poster: Int) : FrameLayout(ctx), TextureView.SurfaceTextureListener {
    private var pemutar: MediaPlayer? = null
    private var permukaan: Surface? = null
    private val diam = Rupa.seni(ctx, poster)
    private val tepi = Paint()

    init {
        val t = TextureView(ctx)
        t.surfaceTextureListener = this
        addView(t, LayoutParams(-1, -1))
        addView(diam, LayoutParams(-1, -1))
        setWillNotDraw(false)
    }

    private fun bolehPutar() = !Kirim.aktif && !FpsKerja.aktif

    override fun onSurfaceTextureAvailable(s: SurfaceTexture, w: Int, h: Int) {
        if (!bolehPutar()) return
        try {
            val sf = Surface(s); permukaan = sf
            val p = MediaPlayer(); pemutar = p
            resources.openRawResourceFd(video).use { p.setDataSource(it.fileDescriptor, it.startOffset, it.length) }
            p.setSurface(sf); p.isLooping = true; p.setVolume(0f, 0f)
            p.setOnInfoListener { _, apa, _ -> if (apa == MediaPlayer.MEDIA_INFO_VIDEO_RENDERING_START) diam.visibility = View.INVISIBLE; false }
            p.setOnPreparedListener { it.start() }
            p.prepareAsync()
        } catch (e: Throwable) { lepas() }
    }

    private fun lepas() {
        try { pemutar?.release() } catch (e: Throwable) {}
        pemutar = null; permukaan?.release(); permukaan = null
        diam.visibility = View.VISIBLE
    }

    override fun onSurfaceTextureSizeChanged(s: SurfaceTexture, w: Int, h: Int) {}
    override fun onSurfaceTextureDestroyed(s: SurfaceTexture): Boolean { lepas(); return true }
    override fun onSurfaceTextureUpdated(s: SurfaceTexture) {}

    override fun dispatchDraw(c: Canvas) {
        super.dispatchDraw(c)
        val w = width.toFloat(); val h = height.toFloat(); val p = w * 0.09f
        val a = Tema.ink0; val b = Tema.alpha(Tema.ink0, 0f)
        fun pudar(x0: Float, y0: Float, x1: Float, y1: Float, l: Float, t: Float, r: Float, bw: Float) {
            tepi.shader = LinearGradient(x0, y0, x1, y1, a, b, android.graphics.Shader.TileMode.CLAMP)
            c.drawRect(l, t, r, bw, tepi)
        }
        pudar(0f, 0f, p, 0f, 0f, 0f, p, h); pudar(w, 0f, w - p, 0f, w - p, 0f, w, h)
        pudar(0f, 0f, 0f, p, 0f, 0f, w, p); pudar(0f, h, 0f, h - p, 0f, h - p, w, h)
    }
}
