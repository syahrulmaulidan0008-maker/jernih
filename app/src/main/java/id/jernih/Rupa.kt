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

/** Tombol kirim yang sekaligus bilah progres: terisi dari kiri ke kanan, lalu hijau, merah, atau kuning. */
class KTombolKirim(ctx: Context) : View(ctx) {
    private enum class Keadaan { SIAP, JALAN, TERKIRIM, GAGAL, CEK }
    private var keadaan = Keadaan.SIAP
    private var sasaran = 0
    private var tampak = 0f
    private var gerak: android.animation.ValueAnimator? = null
    private val cat = Paint(Paint.ANTI_ALIAS_FLAG)
    private val jalur = android.graphics.Path()
    private val pesawat = android.graphics.Path()
    private val kapsul = android.graphics.RectF()
    private fun dp(v: Float) = v * resources.displayMetrics.density

    init { isClickable = true; isFocusable = true; contentDescription = "Kirim ke Status"; tekan() }

    /** Hanya boleh mengirim bila belum mengirim atau kiriman sebelumnya pasti gagal. */
    val bisaKirim get() = keadaan == Keadaan.SIAP || keadaan == Keadaan.GAGAL

    fun jalan(persen: Int) {
        if (keadaan != Keadaan.JALAN) { keadaan = Keadaan.JALAN; gerak?.cancel(); tampak = 0f; sasaran = -1 }
        val p = persen.coerceIn(0, 100)
        if (p != sasaran) {
            sasaran = p
            gerak?.cancel()
            gerak = android.animation.ValueAnimator.ofFloat(tampak, p.toFloat()).apply {
                duration = 450; interpolator = android.view.animation.LinearInterpolator()
                addUpdateListener { tampak = it.animatedValue as Float; invalidate() }
                start()
            }
        }
        invalidate()
    }

    fun akhir(status: StatusKirim) {
        gerak?.cancel()
        keadaan = when (status) { StatusKirim.TERKONFIRMASI -> Keadaan.TERKIRIM; StatusKirim.GAGAL -> Keadaan.GAGAL; StatusKirim.PERLU_DICEK -> Keadaan.CEK }
        contentDescription = tulisan()
        invalidate()
    }

    private fun tulisan(): String = when (keadaan) {
        Keadaan.SIAP -> "Kirim ke Status"
        Keadaan.JALAN -> (if (tampak < 75f) "Mengunggah " else "Memproses ") + tampak.toInt() + "%"
        Keadaan.TERKIRIM -> "\u2713  Terkirim"
        Keadaan.GAGAL -> "\u21BB  Gagal, ketuk untuk coba lagi"
        Keadaan.CEK -> "Cek dulu Status di WhatsApp"
    }

    private fun isiTeks(c: Canvas, s: String, warna: Int, kapsulAtas: Float, kapsulBawah: Float) {
        cat.shader = null; cat.style = Paint.Style.FILL; cat.color = warna
        cat.typeface = Rupa.tebal; cat.textSize = dp(15f)
        val ikon = if (keadaan == Keadaan.SIAP) dp(28f) else 0f
        val muat = width - dp(32f) - ikon
        if (cat.measureText(s) > muat) cat.textSize = cat.textSize * muat / cat.measureText(s)
        val lebar = cat.measureText(s) + ikon
        val x = (width - lebar) / 2f; val cy = (kapsulAtas + kapsulBawah) / 2f
        if (keadaan == Keadaan.SIAP) {
            val u = dp(18f); val y = cy - u / 2
            pesawat.reset()
            pesawat.moveTo(x + u, y); pesawat.lineTo(x, y + u * 0.42f); pesawat.lineTo(x + u * 0.42f, y + u * 0.58f)
            pesawat.lineTo(x + u * 0.58f, y + u); pesawat.close()
            cat.style = Paint.Style.STROKE; cat.strokeWidth = dp(2f); cat.strokeJoin = Paint.Join.ROUND
            c.drawPath(pesawat, cat); c.drawLine(x + u * 0.42f, y + u * 0.58f, x + u, y, cat)
            cat.style = Paint.Style.FILL
        }
        c.drawText(s, x + ikon, cy - (cat.descent() + cat.ascent()) / 2, cat)
    }

    override fun onDraw(c: Canvas) {
        val tepi = dp(5f)
        kapsul.set(tepi, tepi, width - tepi, height - tepi)
        val r = kapsul.height() / 2
        cat.shader = null; cat.style = Paint.Style.FILL; cat.color = android.graphics.Color.argb(76, 120, 165, 255)
        c.drawRoundRect(0f, 0f, width.toFloat(), height.toFloat(), height / 2f, height / 2f, cat)
        cat.color = android.graphics.Color.parseColor("#D5E2FF"); c.drawRoundRect(kapsul, r, r, cat)
        val s = tulisan()
        if (keadaan == Keadaan.JALAN) isiTeks(c, s, android.graphics.Color.parseColor("#0A2F8F"), kapsul.top, kapsul.bottom)

        val (atas, bawah) = when (keadaan) {
            Keadaan.TERKIRIM -> "#1AA878" to "#0F7D59"
            Keadaan.GAGAL -> "#E0526A" to "#BD2F49"
            Keadaan.CEK -> "#B9810F" to "#8F6200"
            else -> "#1F6BFF" to "#0046E0"
        }
        val batas = if (keadaan == Keadaan.JALAN) kapsul.left + kapsul.width() * tampak / 100f else kapsul.right
        c.save()
        jalur.reset(); jalur.addRoundRect(kapsul, r, r, android.graphics.Path.Direction.CW); c.clipPath(jalur)
        c.clipRect(kapsul.left, kapsul.top, batas, kapsul.bottom)
        cat.shader = android.graphics.LinearGradient(0f, kapsul.top, 0f, kapsul.bottom, android.graphics.Color.parseColor(atas), android.graphics.Color.parseColor(bawah), android.graphics.Shader.TileMode.CLAMP)
        c.drawRect(kapsul, cat)
        isiTeks(c, s, android.graphics.Color.WHITE, kapsul.top, kapsul.bottom)
        if (keadaan == Keadaan.JALAN) {
            // kilau yang terus bergerak ke kanan selama mengirim
            val lebar = dp(70f)
            val x = kapsul.left - lebar + (kapsul.width() + lebar) * (android.os.SystemClock.uptimeMillis() % 1300L) / 1300f
            cat.shader = android.graphics.LinearGradient(x, 0f, x + lebar, 0f, intArrayOf(0x00FFFFFF, 0x80FFFFFF.toInt(), 0x00FFFFFF), null, android.graphics.Shader.TileMode.CLAMP)
            c.drawRect(x, kapsul.top, x + lebar, kapsul.bottom, cat)
            postInvalidateOnAnimation()
        }
        c.restore()
        cat.shader = null
    }

    override fun onDetachedFromWindow() { gerak?.cancel(); super.onDetachedFromWindow() }
}
