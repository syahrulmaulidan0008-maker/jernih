package id.jernih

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
