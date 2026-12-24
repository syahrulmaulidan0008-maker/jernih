package id.jernih

import android.widget.FrameLayout
import android.view.TextureView
import android.view.Surface
import android.media.MediaPlayer
import android.graphics.SurfaceTexture
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.view.View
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

/** Perbandingan asli dan hasil; garis bisa digeser. */
class KBandingGambar(ctx: Context, private val asli: android.graphics.Bitmap, private val hasil: android.graphics.Bitmap) : View(ctx) {
    private var pos = 0.5f
    private val cat = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val jalur = android.graphics.Path()
    private val rect = android.graphics.RectF()
    private fun dp(v: Float) = v * resources.displayMetrics.density

    private fun penuh(c: Canvas, b: android.graphics.Bitmap) {
        val s = maxOf(width.toFloat() / b.width, height.toFloat() / b.height)
        rect.set((width - b.width * s) / 2f, (height - b.height * s) / 2f, (width + b.width * s) / 2f, (height + b.height * s) / 2f)
        c.drawBitmap(b, null, rect, cat)
    }

    private fun label(c: Canvas, s: String, kanan: Boolean, warna: Int) {
        cat.typeface = Rupa.tebal; cat.textSize = dp(12f)
        val w = cat.measureText(s) + dp(24f); val x = if (kanan) width - w - dp(12f) else dp(12f)
        cat.color = warna; c.drawRoundRect(x, dp(12f), x + w, dp(40f), dp(14f), dp(14f), cat)
        cat.color = android.graphics.Color.WHITE; c.drawText(s, x + dp(12f), dp(30f), cat)
    }

    override fun onDraw(c: Canvas) {
        val w = width.toFloat(); val h = height.toFloat(); val x = w * pos
        c.save()
        jalur.reset(); jalur.addRoundRect(0f, 0f, w, h, dp(20f), dp(20f), android.graphics.Path.Direction.CW); c.clipPath(jalur)
        cat.color = android.graphics.Color.WHITE
        penuh(c, asli)
        c.save(); c.clipRect(x, 0f, w, h); penuh(c, hasil); c.restore()
        c.restore()
        cat.color = android.graphics.Color.WHITE; c.drawRect(x - dp(1.5f), 0f, x + dp(1.5f), h, cat); c.drawCircle(x, h / 2f, dp(13f), cat)
        label(c, "Asli", false, Tema.teks); label(c, "Hasil", true, Tema.aksen)
    }

    override fun onTouchEvent(e: android.view.MotionEvent): Boolean {
        parent?.requestDisallowInterceptTouchEvent(true)
        pos = (e.x / width).coerceIn(0.05f, 0.95f); invalidate(); return true
    }
}

/** Tombol bulat kaca berisi ikon tempat sampah. */
class KSampah(ctx: Context) : View(ctx) {
    private val cat = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND }
    init { background = KacaDrawable(ctx, 22f, Tema.kacaKuat); isClickable = true; isFocusable = true; contentDescription = "Hapus status"; tekan() }
    override fun onDraw(c: Canvas) {
        val u = width / 44f; cat.strokeWidth = 2f * u; cat.color = Tema.rendah
        c.drawLine(14 * u, 16 * u, 30 * u, 16 * u, cat); c.drawLine(19 * u, 13 * u, 25 * u, 13 * u, cat)
        c.drawRect(16 * u, 16 * u, 28 * u, 31 * u, cat)
        c.drawLine(20 * u, 20 * u, 20 * u, 27 * u, cat); c.drawLine(24 * u, 20 * u, 24 * u, 27 * u, cat)
    }
}

/** Ilustrasi bergerak tanpa latar (animasi WebP transparan). Android 7-8 menampilkan gambar diamnya. */
class KGerak(ctx: Context, private val gerak: Int, diam: Int) : ImageView(ctx) {
    init {
        scaleType = ScaleType.FIT_CENTER
        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
        setImageResource(diam)
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        if (android.os.Build.VERSION.SDK_INT < 28) return
        try {
            val d = android.graphics.ImageDecoder.decodeDrawable(android.graphics.ImageDecoder.createSource(resources, gerak))
            setImageDrawable(d)
            (d as? android.graphics.drawable.AnimatedImageDrawable)?.start()
        } catch (e: Throwable) { /* tetap gambar diam */ }
    }
}

/**
 * Video ikon di beranda, diputar decoder perangkat keras. Latar videonya putih; dilebur dengan MULTIPLY
 * sehingga putihnya mengikuti warna latar aplikasi. Hanya diputar bila tidak ada ekspor atau unggah berjalan.
 */
class KVideoIkon(ctx: Context, private val video: Int, poster: Int) : FrameLayout(ctx), TextureView.SurfaceTextureListener {
    private var pemutar: androidx.media3.exoplayer.ExoPlayer? = null
        private val diam = Rupa.seni(ctx, poster)
    private val tekstur = TextureView(ctx)

    init {
        tekstur.surfaceTextureListener = this
        addView(tekstur, LayoutParams(-1, -1))
        addView(diam, LayoutParams(-1, -1))
        // MULTIPLY didukung lapisan perangkat keras di semua versi Android.
        setLayerType(View.LAYER_TYPE_HARDWARE, Paint().apply { xfermode = android.graphics.PorterDuffXfermode(android.graphics.PorterDuff.Mode.MULTIPLY) })
        importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS
    }

    override fun onSurfaceTextureAvailable(s: SurfaceTexture, w: Int, h: Int) {
        if (Kirim.aktif || FpsKerja.aktif) return
        try {
            val p = androidx.media3.exoplayer.ExoPlayer.Builder(context).build(); pemutar = p
            p.setVideoTextureView(tekstur)
            p.setMediaItem(androidx.media3.common.MediaItem.fromUri(android.net.Uri.parse("android.resource://${context.packageName}/$video")))
            p.repeatMode = androidx.media3.common.Player.REPEAT_MODE_ONE
            p.volume = 0f
            p.addListener(object : androidx.media3.common.Player.Listener {
                override fun onRenderedFirstFrame() { diam.visibility = View.INVISIBLE }
                override fun onPlayerError(error: androidx.media3.common.PlaybackException) { post { lepas() } }
            })
            p.prepare(); p.play()
        } catch (e: Throwable) { lepas() }
    }

    private fun lepas() {
        try { pemutar?.release() } catch (e: Throwable) {}
        pemutar = null
        diam.visibility = View.VISIBLE
    }

    override fun onWindowVisibilityChanged(visibility: Int) {
        super.onWindowVisibilityChanged(visibility)
        try { if (visibility == View.VISIBLE) pemutar?.play() else pemutar?.pause() } catch (e: Throwable) {}
    }

    override fun onSurfaceTextureSizeChanged(s: SurfaceTexture, w: Int, h: Int) {}
    override fun onSurfaceTextureDestroyed(s: SurfaceTexture): Boolean { lepas(); return true }
    override fun onSurfaceTextureUpdated(s: SurfaceTexture) {}
}

/** Memutar berkas hasil (dengan suara) di dalam kotak perbandingan. Ketuk untuk jeda atau lanjut. */
class KPutarHasil(ctx: Context, private val berkas: java.io.File) : FrameLayout(ctx), TextureView.SurfaceTextureListener {
    private var pemutar: MediaPlayer? = null
    private var permukaan: Surface? = null
    private var siap = false
    private val tekstur = TextureView(ctx)
    private val pesan = TextView(ctx).apply {
        setTextColor(android.graphics.Color.WHITE); textSize = 14f; typeface = Rupa.tebal; gravity = android.view.Gravity.CENTER; text = "Memuat hasil..."
    }

    init {
        background = android.graphics.drawable.GradientDrawable().apply { setColor(android.graphics.Color.BLACK); cornerRadius = 20f * resources.displayMetrics.density }
        clipToOutline = true
        tekstur.surfaceTextureListener = this
        addView(tekstur, LayoutParams(-1, -1, android.view.Gravity.CENTER))
        addView(pesan, LayoutParams(-1, -1))
        contentDescription = "Video hasil. Ketuk untuk jeda atau lanjut."
        setOnClickListener {
            val p = pemutar ?: return@setOnClickListener
            if (!siap) return@setOnClickListener
            if (p.isPlaying) { p.pause(); pesan.text = "\u25B6  Ketuk untuk lanjut"; pesan.visibility = View.VISIBLE }
            else { p.start(); pesan.visibility = View.GONE }
        }
    }

    private fun gagal() {
        lepas(); pesan.text = "Hasil tidak bisa diputar di sini.\nSimpan lalu buka dari galeri."; pesan.visibility = View.VISIBLE
    }

    override fun onSurfaceTextureAvailable(s: SurfaceTexture, w: Int, h: Int) {
        try {
            val sf = Surface(s); permukaan = sf
            val p = MediaPlayer(); pemutar = p
            p.setDataSource(berkas.absolutePath); p.setSurface(sf); p.isLooping = true
            p.setOnVideoSizeChangedListener { _, vw, vh -> pasUkuran(vw, vh) }
            p.setOnErrorListener { _, _, _ -> gagal(); true }
            p.setOnPreparedListener { if (pemutar === it) { siap = true; pesan.visibility = View.GONE; it.start() } }
            p.prepareAsync()
        } catch (e: Throwable) { gagal() }
    }

    private fun pasUkuran(vw: Int, vh: Int) {
        if (vw <= 0 || vh <= 0 || width <= 0 || height <= 0) return
        val s = minOf(width.toFloat() / vw, height.toFloat() / vh)
        tekstur.layoutParams = LayoutParams((vw * s).toInt(), (vh * s).toInt(), android.view.Gravity.CENTER)
    }

    private fun lepas() {
        siap = false
        try { pemutar?.release() } catch (e: Throwable) {}
        pemutar = null; permukaan?.release(); permukaan = null
    }

    override fun onWindowVisibilityChanged(visibility: Int) {
        super.onWindowVisibilityChanged(visibility)
        if (visibility != View.VISIBLE && siap) try { pemutar?.pause(); pesan.text = "\u25B6  Ketuk untuk lanjut"; pesan.visibility = View.VISIBLE } catch (e: Throwable) {}
    }

    override fun onSurfaceTextureSizeChanged(s: SurfaceTexture, w: Int, h: Int) {}
    override fun onSurfaceTextureDestroyed(s: SurfaceTexture): Boolean { lepas(); return true }
    override fun onSurfaceTextureUpdated(s: SurfaceTexture) {}
}

/** Video pembuka layar penuh. Selesai sendiri, bisa dilewati dengan sekali ketuk, dan tidak pernah menahan aplikasi. */
class KPembuka(ctx: Context, private val video: Int, private val selesai: () -> Unit) : FrameLayout(ctx), TextureView.SurfaceTextureListener {
    private var pemutar: MediaPlayer? = null
    private var permukaan: Surface? = null
    private var tuntas = false
    private val tekstur = TextureView(ctx)
    private val batas = Runnable { tutup() }

    init {
        setBackgroundColor(android.graphics.Color.parseColor("#0A4BDD"))
        isClickable = true
        contentDescription = "Pembuka Pixora. Ketuk untuk melewati."
        tekstur.surfaceTextureListener = this
        tekstur.alpha = 0f
        addView(tekstur, LayoutParams(-1, -1, android.view.Gravity.CENTER))
        setOnClickListener { tutup() }
        postDelayed(batas, 4000)
    }

    fun tutup() {
        if (tuntas) return
        tuntas = true
        removeCallbacks(batas)
        animate().alpha(0f).setDuration(260).withEndAction { lepas(); selesai() }.start()
    }

    override fun onSurfaceTextureAvailable(s: SurfaceTexture, w: Int, h: Int) {
        try {
            val sf = Surface(s); permukaan = sf
            val p = MediaPlayer(); pemutar = p
            resources.openRawResourceFd(video).use { p.setDataSource(it.fileDescriptor, it.startOffset, it.length) }
            p.setSurface(sf); p.setVolume(0f, 0f)
            p.setOnVideoSizeChangedListener { _, vw, vh ->
                if (vw > 0 && vh > 0 && width > 0 && height > 0) {
                    val k = maxOf(width.toFloat() / vw, height.toFloat() / vh)
                    tekstur.layoutParams = LayoutParams((vw * k).toInt(), (vh * k).toInt(), android.view.Gravity.CENTER)
                }
            }
            p.setOnInfoListener { _, apa, _ -> if (apa == MediaPlayer.MEDIA_INFO_VIDEO_RENDERING_START) tekstur.alpha = 1f; false }
            p.setOnCompletionListener { tutup() }
            p.setOnErrorListener { _, _, _ -> tutup(); true }
            p.setOnPreparedListener { if (pemutar === it) it.start() }
            p.prepareAsync()
        } catch (e: Throwable) { tutup() }
    }

    private fun lepas() {
        try { pemutar?.release() } catch (e: Throwable) {}
        pemutar = null; permukaan?.release(); permukaan = null
    }

    override fun onSurfaceTextureSizeChanged(s: SurfaceTexture, w: Int, h: Int) {}
    override fun onSurfaceTextureDestroyed(s: SurfaceTexture): Boolean { lepas(); return true }
    override fun onSurfaceTextureUpdated(s: SurfaceTexture) {}
    override fun onDetachedFromWindow() { removeCallbacks(batas); lepas(); super.onDetachedFromWindow() }
}
