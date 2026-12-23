package id.jernih

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.RadialGradient
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.SweepGradient
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.text.TextUtils
import android.view.MotionEvent
import android.view.View
import android.view.animation.AccelerateDecelerateInterpolator
import android.view.animation.DecelerateInterpolator
import android.widget.FrameLayout
import android.widget.SeekBar
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/** Warna dan ukuran dasar desain Pixora ("Aurora Studio"). Semua komponen di file ini digambar dengan Canvas. */
object Tema {
    val ink0 = Color.parseColor("#EEF3FF")
    val ink1 = Color.parseColor("#E4ECFF")
    val aksen = Color.parseColor("#0758F8")
    val aksenTerang = Color.parseColor("#2F78FF")
    val sian = Color.parseColor("#16B9D5")
    val hangat = Color.parseColor("#F4B86A")
    val teks = Color.parseColor("#07124A")
    val teks2 = Color.parseColor("#3B4A7C")
    val teks3 = Color.parseColor("#6A78A3")
    val bagus = Color.parseColor("#159B75")
    val cukup = Color.parseColor("#C58A19")
    val rendah = Color.parseColor("#D94B58")
    val jalur = Color.parseColor("#D9E6FA")
    val kaca = Color.argb(178, 255, 255, 255)
    val kacaKuat = Color.argb(232, 255, 255, 255)
    val tepi = Color.argb(255, 255, 255, 255)
    val tepiRedup = Color.argb(70, 93, 137, 205)

    fun warnaSkor(skor: Int): Int = when {
        skor >= 85 -> sian
        skor >= 62 -> bagus
        skor >= 40 -> cukup
        else -> rendah
    }

    fun alpha(c: Int, a: Float) = Color.argb((255 * a).toInt().coerceIn(0, 255), Color.red(c), Color.green(c), Color.blue(c))
}

private fun Context.dp(v: Float) = v * resources.displayMetrics.density

// ---------------------------------------------------------------- latar

/** Latar bergerak: gradasi malam dengan tiga cahaya yang melayang pelan. Bisa dijeda agar GPU bebas untuk ekspor. */
class AuroraView(ctx: Context) : View(ctx) {
    // Paint terpisah untuk latar, cahaya, dan cincin: alpha satu paint tidak boleh bocor ke paint lain
    // (alpha paint dikalikan ke shader, jadi sisa alpha cincin dulu membuat cahaya nyaris tak terlihat).
    private val catLatar = Paint(Paint.ANTI_ALIAS_FLAG)
    private val catCahaya = Paint(Paint.ANTI_ALIAS_FLAG)
    private val catCincin = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = ctx.dp(1f) }
    private var bg: LinearGradient? = null
    private var shaders: Array<RadialGradient> = emptyArray()
    private var radius = floatArrayOf(0f, 0f, 0f)
    private var t = 0f
    private var dijeda = false
    private val anim = ValueAnimator.ofFloat(0f, (Math.PI * 2).toFloat()).apply {
        duration = 36_000; repeatCount = ValueAnimator.INFINITE; interpolator = android.view.animation.LinearInterpolator()
        addUpdateListener { t = it.animatedValue as Float; invalidate() }
    }

    fun jeda(ya: Boolean) {
        dijeda = ya
        if (ya) anim.pause() else if (isAttachedToWindow) { if (anim.isPaused) anim.resume() else if (!anim.isStarted) anim.start() }
    }

    override fun onAttachedToWindow() { super.onAttachedToWindow(); if (!dijeda) anim.start() }
    override fun onDetachedFromWindow() { anim.cancel(); super.onDetachedFromWindow() }

    private fun cahaya(warna: Int, a: Float, r: Float): RadialGradient =
        // Memudar ke warna yang SAMA dengan alpha 0 (bukan TRANSPARENT hitam) supaya tidak menjadi kelabu.
        RadialGradient(0f, 0f, r, Tema.alpha(warna, a), Tema.alpha(warna, 0f), Shader.TileMode.CLAMP)

    override fun onSizeChanged(w: Int, h: Int, ow: Int, oh: Int) {
        bg = LinearGradient(0f, 0f, 0f, h.toFloat(), intArrayOf(Tema.ink0, Tema.ink0, Tema.ink0), floatArrayOf(0f, 0.5f, 1f), Shader.TileMode.CLAMP)
        val r = max(w, h).toFloat()
        radius = floatArrayOf(r * 0.20f, r * 0.30f, r * 0.12f)
        shaders = arrayOf(
            cahaya(Tema.aksenTerang, 0.40f, radius[0]),
            cahaya(Color.parseColor("#9CCBFF"), 0.40f, radius[1]),
            cahaya(Tema.sian, 0.10f, radius[2])
        )
    }

    override fun onDraw(c: Canvas) {
        val w = width.toFloat(); val h = height.toFloat()
        catLatar.shader = bg; c.drawRect(0f, 0f, w, h, catLatar)
        if (shaders.isEmpty()) return
        val pos = arrayOf(
            floatArrayOf(w * (0.96f + 0.04f * sin(t)), h * (0.04f + 0.02f * cos(t))),
            floatArrayOf(w * (0.00f + 0.06f * cos(t + 1f)), h * (0.98f + 0.01f * sin(t + 2f))),
            floatArrayOf(w * (0.02f + 0.04f * sin(t + 4f)), h * (0.40f + 0.03f * cos(t)))
        )
        for (i in shaders.indices) {
            c.save(); c.translate(pos[i][0], pos[i][1])
            catCahaya.shader = shaders[i]; c.drawCircle(0f, 0f, radius[i], catCahaya); c.restore()
        }
        // Ornamen: cincin tipis konsentris di pojok kanan atas.
        val cx = w * 0.94f; val cy = h * 0.06f
        floatArrayOf(0.30f, 0.46f, 0.62f).forEachIndexed { i, f ->
            catCincin.color = Tema.alpha(Tema.aksen, 0.10f - 0.03f * i); c.drawCircle(cx, cy, w * f, catCincin)
        }
    }
}

// ---------------------------------------------------------------- permukaan

/** Panel kaca: isi tembus pandang, kilau halus di atas, dan garis tepi bergradasi. */
class KacaDrawable(private val ctx: Context, radiusDp: Float, private val isi: Int = Tema.kaca, private val aksen: Int = 0, private val bayangan: Boolean = false) : Drawable() {
    private val r = ctx.dp(radiusDp)
    private val p = Paint(Paint.ANTI_ALIAS_FLAG)
    private val rect = RectF()
    var fokus = 0f
        set(v) { field = v; invalidateSelf() }

    override fun draw(c: Canvas) {
        rect.set(bounds); val s = ctx.dp(0.5f); rect.inset(s, s)
        p.style = Paint.Style.FILL; p.shader = null
        if (bayangan) {
            // Bayangan lembut ke bawah, digambar di dalam batas supaya tidak terpotong induknya.
            rect.bottom -= ctx.dp(6f)
            for (i in 5 downTo 1) {
                p.color = Color.argb(9, 30, 80, 170)
                c.drawRoundRect(rect.left + ctx.dp(1.5f), rect.top + ctx.dp(1.1f * i), rect.right - ctx.dp(1.5f), rect.bottom + ctx.dp(1.1f * i), r, r, p)
            }
        }
        p.color = isi; c.drawRoundRect(rect, r, r, p)
        p.shader = LinearGradient(0f, rect.top, 0f, rect.bottom, Color.argb(30, 255, 255, 255), Color.argb(0, 255, 255, 255), Shader.TileMode.CLAMP)
        c.drawRoundRect(rect, r, r, p)
        p.shader = LinearGradient(rect.left, rect.top, rect.right, rect.bottom,
            if (fokus > 0f) Tema.alpha(Tema.aksenTerang, 0.35f + 0.65f * fokus) else Tema.tepi,
            if (fokus > 0f) Tema.alpha(Tema.sian, 0.2f + 0.6f * fokus) else Tema.tepiRedup, Shader.TileMode.CLAMP)
        p.style = Paint.Style.STROKE; p.strokeWidth = ctx.dp(if (fokus > 0f) 1.4f else 1f); c.drawRoundRect(rect, r, r, p)
        p.shader = null
        if (aksen != 0) { p.style = Paint.Style.FILL; p.color = Tema.alpha(aksen, 0.10f); c.drawRoundRect(rect, r, r, p) }
    }

    override fun setAlpha(a: Int) {}
    override fun setColorFilter(f: android.graphics.ColorFilter?) {}
    @Suppress("OVERRIDE_DEPRECATION")
    override fun getOpacity() = PixelFormat.TRANSLUCENT
}

// ---------------------------------------------------------------- ikon

enum class Ikon { BERANDA, GALERI, RIWAYAT, ATUR, INFO, KEMBALI, MAIN, CEK, KILAT, KIRIM, VIDEO, FOTO, MENU, PANAH, INSTAGRAM, TIKTOK, WHATSAPP, UNDUH }

object GambarIkon {
    /** Menggambar ikon garis di tengah (cx, cy) dengan sisi [u]. */
    fun gambar(c: Canvas, i: Ikon, cx: Float, cy: Float, u: Float, p: Paint) {
        val a = u / 2f
        val path = Path()
        fun m(x: Float, y: Float) = path.moveTo(cx + x * a, cy + y * a)
        fun l(x: Float, y: Float) = path.lineTo(cx + x * a, cy + y * a)
        when (i) {
            Ikon.BERANDA -> { m(-0.8f, 0f); l(0f, -0.8f); l(0.8f, 0f); m(-0.58f, -0.2f); l(-0.58f, 0.78f); l(0.58f, 0.78f); l(0.58f, -0.2f) }
            Ikon.GALERI -> { c.drawRoundRect(cx - 0.8f * a, cy - 0.7f * a, cx + 0.8f * a, cy + 0.7f * a, a * 0.25f, a * 0.25f, p); m(-0.8f, 0.45f); l(-0.3f, 0f); l(0.1f, 0.35f); l(0.4f, 0.1f); l(0.8f, 0.5f) }
            Ikon.RIWAYAT -> { c.drawCircle(cx, cy, a * 0.8f, p); m(0f, -0.4f); l(0f, 0f); l(0.35f, 0.25f) }
            Ikon.ATUR -> { m(-0.8f, -0.4f); l(0.8f, -0.4f); m(-0.8f, 0.4f); l(0.8f, 0.4f); c.drawCircle(cx - 0.25f * a, cy - 0.4f * a, a * 0.2f, p); c.drawCircle(cx + 0.3f * a, cy + 0.4f * a, a * 0.2f, p) }
            Ikon.INFO -> { c.drawCircle(cx, cy, a * 0.8f, p); m(0f, 0.05f); l(0f, 0.4f); m(0f, -0.38f); l(0f, -0.36f) }
            Ikon.KEMBALI -> { m(0.3f, -0.6f); l(-0.3f, 0f); l(0.3f, 0.6f) }
            Ikon.MAIN -> { m(-0.3f, -0.55f); l(0.55f, 0f); l(-0.3f, 0.55f); path.close() }
            Ikon.CEK -> { m(-0.6f, 0.05f); l(-0.15f, 0.5f); l(0.65f, -0.5f) }
            Ikon.KILAT -> { m(0.15f, -0.85f); l(-0.5f, 0.1f); l(0f, 0.1f); l(-0.15f, 0.85f); l(0.5f, -0.1f); l(0f, -0.1f); path.close() }
            Ikon.KIRIM -> { m(-0.8f, -0.1f); l(0.8f, -0.7f); l(0.2f, 0.8f); l(-0.1f, 0.15f); path.close(); m(-0.1f, 0.15f); l(0.8f, -0.7f) }
            Ikon.VIDEO -> { c.drawRoundRect(cx - 0.8f * a, cy - 0.5f * a, cx + 0.3f * a, cy + 0.5f * a, a * 0.2f, a * 0.2f, p); m(0.3f, -0.1f); l(0.8f, -0.4f); l(0.8f, 0.4f); l(0.3f, 0.1f) }
            Ikon.FOTO -> { c.drawRoundRect(cx - 0.8f * a, cy - 0.6f * a, cx + 0.8f * a, cy + 0.6f * a, a * 0.2f, a * 0.2f, p); c.drawCircle(cx, cy, a * 0.28f, p) }
            Ikon.MENU -> { m(-0.7f, -0.45f); l(0.7f, -0.45f); m(-0.7f, 0f); l(0.7f, 0f); m(-0.7f, 0.45f); l(0.4f, 0.45f) }
            Ikon.PANAH -> { m(-0.25f, -0.55f); l(0.3f, 0f); l(-0.25f, 0.55f) }
            Ikon.INSTAGRAM -> {
                c.drawRoundRect(cx - 0.8f * a, cy - 0.8f * a, cx + 0.8f * a, cy + 0.8f * a, 0.42f * a, 0.42f * a, p)
                c.drawCircle(cx, cy, 0.38f * a, p)
                m(0.5f, -0.5f); l(0.5f, -0.49f)
            }
            Ikon.TIKTOK -> {
                c.drawCircle(cx - 0.30f * a, cy + 0.46f * a, 0.34f * a, p)
                m(0.04f, 0.46f); l(0.04f, -0.82f)
                path.cubicTo(cx + 0.08f * a, cy - 0.44f * a, cx + 0.34f * a, cy - 0.30f * a, cx + 0.66f * a, cy - 0.30f * a)
            }
            Ikon.WHATSAPP -> {
                val oval = RectF(cx - 0.78f * a, cy + (-0.04f - 0.78f) * a, cx + 0.78f * a, cy + (-0.04f + 0.78f) * a)
                path.arcTo(oval, 158f, 330f, true)
                l(-0.76f, 0.80f)
                path.close()
                m(-0.30f, -0.30f)
                path.cubicTo(cx - 0.36f * a, cy + 0.10f * a, cx + 0.06f * a, cy + 0.36f * a, cx + 0.34f * a, cy + 0.30f * a)
            }
            Ikon.UNDUH -> { m(0f, -0.8f); l(0f, 0.3f); m(-0.45f, -0.1f); l(0f, 0.4f); l(0.45f, -0.1f); m(-0.75f, 0.82f); l(0.75f, 0.82f) }
        }
        c.drawPath(path, p)
    }

    fun cat(ctx: Context, warna: Int, tebal: Float = 1.8f) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = warna; style = Paint.Style.STROKE; strokeWidth = ctx.dp(tebal); strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND
    }
}

/** Tombol bundar kaca dengan satu ikon (kembali, menu). */
class KTombolIkon(ctx: Context, private val ikon: Ikon, private val warna: Int = Tema.teks) : View(ctx) {
    private val latar = KacaDrawable(ctx, 22f, Tema.kacaKuat)
    private val garis = GambarIkon.cat(ctx, warna, 2f)
    init { isClickable = true; isFocusable = true; background = latar }
    override fun onDraw(c: Canvas) {
        val s = if (isPressed) 0.9f else 1f
        c.save(); c.scale(s, s, width / 2f, height / 2f)
        GambarIkon.gambar(c, ikon, width / 2f, height / 2f, min(width, height) * 0.42f, garis)
        c.restore()
    }
    override fun drawableStateChanged() { super.drawableStateChanged(); invalidate() }
}

// ---------------------------------------------------------------- tombol

enum class Gaya { UTAMA, KACA, BAHAYA, HANTU }

class KButton(ctx: Context, var gaya: Gaya = Gaya.UTAMA, var ikon: Ikon? = null) : View(ctx) {
    var text: CharSequence = ""
        set(v) { field = v; invalidate() }
    private val cat = Paint(Paint.ANTI_ALIAS_FLAG)
    private val huruf = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { typeface = Rupa.tebal; textSize = ctx.dp(16f) }
    private val garisIkon = GambarIkon.cat(ctx, Color.WHITE, 2f)
    private val rect = RectF()
    private var tekan = 0f
    private val anim = ValueAnimator()

    init { isClickable = true; isFocusable = true }

    private fun gerak(ke: Float) {
        anim.cancel(); anim.setFloatValues(tekan, ke); anim.duration = if (ke > tekan) 80 else 220
        anim.interpolator = DecelerateInterpolator()
        anim.removeAllUpdateListeners(); anim.addUpdateListener { tekan = it.animatedValue as Float; invalidate() }; anim.start()
    }

    override fun dispatchTouchEvent(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> gerak(1f)
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> gerak(0f)
        }
        return super.dispatchTouchEvent(e)
    }

    override fun onDraw(c: Canvas) {
        val w = width.toFloat(); val h = height.toFloat()
        val sk = 1f - 0.03f * tekan
        c.save(); c.scale(sk, sk, w / 2f, h / 2f)
        if (!isEnabled) cat.alpha = 110 else cat.alpha = 255
        val pad = ctx().dp(7f)
        // Pil selebar view (sejajar dengan kartu dan hero); ruang pad hanya di atas-bawah untuk cahaya.
        rect.set(0f, pad, w, h - pad)
        val rr = rect.height() / 2f
        when (gaya) {
            Gaya.UTAMA -> {
                // Cahaya biru lembut di bawah tombol, seluruhnya di dalam batas view (tiga lapis tembus pandang).
                if (isEnabled) for (i in 3 downTo 1) {
                    cat.shader = null; cat.style = Paint.Style.FILL; cat.color = Tema.alpha(Tema.aksen, 0.07f * (4 - i))
                    val g = ctx().dp(1.4f * i); c.drawRoundRect(rect.left + g * 0.6f, rect.top + ctx().dp(2.5f), rect.right - g * 0.6f, rect.bottom + g + ctx().dp(2f), rr, rr, cat)
                }
                cat.style = Paint.Style.FILL
                // Setelah cat.color di atas, alpha paint tinggal ~20%: wajib dikembalikan sebelum menggambar shader,
                // kalau tidak tombol utama tampak pucat seperti nonaktif.
                cat.alpha = if (isEnabled) 255 else 110
                cat.shader = LinearGradient(0f, rect.top, 0f, rect.bottom, Color.parseColor("#1F6BFF"), Color.parseColor("#0046E0"), Shader.TileMode.CLAMP)
                c.drawRoundRect(rect, rr, rr, cat)
                cat.alpha = 255
                cat.shader = LinearGradient(0f, rect.top, 0f, rect.centerY(), Color.argb(80, 255, 255, 255), Color.argb(0, 255, 255, 255), Shader.TileMode.CLAMP)
                c.drawRoundRect(rect, rr, rr, cat)
                cat.shader = null
                if (w > ctx().dp(260f)) {
                    val r = rect.height() / 2f - ctx().dp(6f); val px = rect.right - ctx().dp(6f) - r; val py = rect.centerY()
                    cat.color = Color.WHITE; if (!isEnabled) cat.alpha = 120
                    c.drawCircle(px, py, r, cat)
                    cat.style = Paint.Style.STROKE; cat.strokeWidth = ctx().dp(2.4f); cat.strokeCap = Paint.Cap.ROUND; cat.color = Tema.aksen
                    val u = ctx().dp(5f)
                    c.drawLine(px - u * 0.45f, py - u, px + u * 0.55f, py, cat); c.drawLine(px + u * 0.55f, py, px - u * 0.45f, py + u, cat)
                    cat.style = Paint.Style.FILL; cat.strokeCap = Paint.Cap.BUTT
                }
            }
            Gaya.KACA, Gaya.BAHAYA -> {
                cat.style = Paint.Style.FILL; cat.color = Color.WHITE; if (!isEnabled) cat.alpha = 120
                c.drawRoundRect(rect, rr, rr, cat)
                cat.style = Paint.Style.STROKE; cat.strokeWidth = ctx().dp(1.2f); cat.color = Tema.alpha(if (gaya == Gaya.BAHAYA) Tema.rendah else Tema.aksen, if (isEnabled) 0.40f else 0.15f); c.drawRoundRect(rect, rr, rr, cat)
            }
            Gaya.HANTU -> {}
        }
        if (tekan > 0f) {
            cat.style = Paint.Style.FILL; cat.shader = null
            cat.color = if (gaya == Gaya.UTAMA) Color.argb((46 * tekan).toInt(), 6, 30, 90) else Tema.alpha(if (gaya == Gaya.BAHAYA) Tema.rendah else Tema.aksen, 0.10f * tekan)
            c.drawRoundRect(rect, rr, rr, cat)
        }
        huruf.color = if (gaya == Gaya.UTAMA) Color.WHITE else if (gaya == Gaya.BAHAYA) Tema.rendah else Tema.aksen
        if (!isEnabled) huruf.alpha = 130 else huruf.alpha = 255
        // Teks tidak boleh terpotong: kecilkan huruf sampai 12dp, tanggalkan ikon bila masih sempit, baru potong.
        var ik = ikon
        val lebarIkon = ctx().dp(32f)
        val sisa = w - ctx().dp(28f)
        val minUkuran = ctx().dp(12f)
        val awalUkuran = ctx().dp(16f)
        fun muat(adaIkon: Boolean): Boolean {
            val batas = sisa - if (adaIkon) lebarIkon else 0f
            var u = awalUkuran
            while (u >= minUkuran) { huruf.textSize = u; if (huruf.measureText(text.toString()) <= batas) return true; u -= ctx().dp(0.5f) }
            return false
        }
        if (!muat(ik != null)) { if (ik != null && muat(false)) ik = null else { ik = null; huruf.textSize = minUkuran } }
        val maks = sisa - if (ik != null) lebarIkon else 0f
        val t = TextUtils.ellipsize(text, huruf, max(10f, maks), TextUtils.TruncateAt.END).toString()
        val tw = huruf.measureText(t)
        val lebarIsi = tw + if (ik != null) lebarIkon else 0f
        var x = (w - lebarIsi) / 2f
        val fm = huruf.fontMetrics
        if (ik != null) {
            garisIkon.color = huruf.color
            GambarIkon.gambar(c, ik, x + ctx().dp(10f), h / 2f, ctx().dp(19f), garisIkon)
            x += lebarIkon
        }
        c.drawText(t, x, h / 2f - (fm.ascent + fm.descent) / 2f, huruf)
        c.restore()
    }

    private fun ctx() = context
    override fun drawableStateChanged() { super.drawableStateChanged(); invalidate() }
    override fun setEnabled(enabled: Boolean) { super.setEnabled(enabled); invalidate() }
}

// ---------------------------------------------------------------- chip dan tab

/**
 * Deretan pilihan berbentuk pil. Penanda pilihan meluncur ke pilihan baru.
 * Dengan [bungkus] = true, pilihan turun ke baris berikutnya bila tidak muat (tidak ada chip yang terpotong di tepi layar).
 */
class KChips(ctx: Context, private val label: List<String>, pilih: Int, private val onPick: (Int) -> Unit, private val bungkus: Boolean = false) : View(ctx) {
    var terpilih = pilih
        private set
    private val huruf = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { typeface = Rupa.tebal; textSize = ctx.dp(13.5f) }
    private val cat = Paint(Paint.ANTI_ALIAS_FLAG)
    private val kiri = FloatArray(label.size)
    private val baris = FloatArray(label.size)
    private val lebar = FloatArray(label.size)
    private val rect = RectF()
    private var px = 0f
    private var py = 0f
    private var pw = 0f
    private var sudahAda = false
    private var tekanIdx = -1
    private val anim = ValueAnimator.ofFloat(0f, 1f).apply { duration = 260; interpolator = DecelerateInterpolator() }
    private val celah = ctx.dp(8f)
    private val padX = ctx.dp(18f)
    private val tinggiChip = ctx.dp(42f)
    private var tinggiTotal = tinggiChip

    private fun susun(lebarMaks: Float) {
        for (i in label.indices) lebar[i] = huruf.measureText(label[i]) + 2 * padX
        val tata = LogikaEditor.susunChip(lebar, lebarMaks, celah, tinggiChip, bungkus, context.dp(2f))
        for (i in label.indices) { kiri[i] = tata.kiri[i]; baris[i] = tata.baris[i] }
        tinggiTotal = tata.tinggiTotal
        if (terpilih >= 0 && !anim.isRunning) { px = kiri[terpilih]; py = baris[terpilih]; pw = lebar[terpilih] }
    }

    init { susun(Float.MAX_VALUE) }

    override fun onMeasure(wm: Int, hm: Int) {
        if (bungkus) {
            val w = MeasureSpec.getSize(wm).toFloat()
            susun(w)
            setMeasuredDimension(w.toInt(), tinggiTotal.toInt())
        } else {
            val total = (kiri.last() + lebar.last() + context.dp(2f)).toInt()
            setMeasuredDimension(total, tinggiChip.toInt())
        }
    }

    fun pilih(i: Int, animasi: Boolean = true) {
        terpilih = i
        if (i < 0) { invalidate(); return }
        val x0 = px; val y0 = py; val w0 = pw
        if (!animasi || !sudahAda) { px = kiri[i]; py = baris[i]; pw = lebar[i]; sudahAda = true; invalidate(); return }
        anim.cancel(); anim.removeAllUpdateListeners()
        anim.addUpdateListener {
            val f = it.animatedValue as Float
            px = x0 + (kiri[i] - x0) * f; py = y0 + (baris[i] - y0) * f; pw = w0 + (lebar[i] - w0) * f; invalidate()
        }
        anim.start()
    }

    override fun onAttachedToWindow() { super.onAttachedToWindow(); if (!sudahAda && terpilih >= 0) pilih(terpilih, false) }

    override fun onDraw(c: Canvas) {
        val pad = context.dp(3f); val h = tinggiChip - 2 * pad; val r = h / 2f
        for (i in label.indices) {
            rect.set(kiri[i], baris[i] + pad, kiri[i] + lebar[i], baris[i] + pad + h)
            cat.shader = null; cat.style = Paint.Style.FILL; cat.color = if (i == tekanIdx) Tema.kacaKuat else Tema.kaca
            c.drawRoundRect(rect, r, r, cat)
            cat.style = Paint.Style.STROKE; cat.strokeWidth = context.dp(1f); cat.color = Tema.tepiRedup; c.drawRoundRect(rect, r, r, cat)
        }
        if (terpilih >= 0) {
            rect.set(px, py + pad, px + pw, py + pad + h)
            cat.style = Paint.Style.FILL; cat.color = Color.WHITE
            cat.shader = LinearGradient(rect.left, 0f, rect.right, 0f, Tema.aksen, Tema.sian, Shader.TileMode.CLAMP)
            c.drawRoundRect(rect, r, r, cat); cat.shader = null
        }
        val fm = huruf.fontMetrics
        for (i in label.indices) {
            // Teks putih hanya saat penanda sudah menutupi chip, supaya terlihat menyatu saat meluncur.
            val tutup = terpilih >= 0 && (kiri[i] + lebar[i] / 2f) in px..(px + pw) && abs(baris[i] - py) < tinggiChip / 2f
            huruf.color = if (tutup) Color.WHITE else Tema.teks2
            c.drawText(label[i], kiri[i] + padX, baris[i] + tinggiChip / 2f - (fm.ascent + fm.descent) / 2f, huruf)
        }
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        fun cari(x: Float, y: Float): Int {
            for (i in label.indices) if (x >= kiri[i] - celah / 2 && x <= kiri[i] + lebar[i] + celah / 2 && y >= baris[i] && y <= baris[i] + tinggiChip) return i
            return -1
        }
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> { tekanIdx = cari(e.x, e.y); invalidate(); return true }
            MotionEvent.ACTION_UP -> {
                val i = cari(e.x, e.y)
                if (i >= 0 && i == tekanIdx) { tekanIdx = -1; pilih(i); performHapticFeedback(android.view.HapticFeedbackConstants.CLOCK_TICK); onPick(i) }
                tekanIdx = -1; invalidate(); return true
            }
            MotionEvent.ACTION_CANCEL -> { tekanIdx = -1; invalidate(); return true }
        }
        return true
    }
}

/** Tab lebar penuh dengan penanda yang meluncur. */
class KTab(ctx: Context, private val label: List<String>, pilih: Int, private val onPick: (Int) -> Unit) : View(ctx) {
    private var aktif = pilih
    private var pos = pilih.toFloat()
    private val huruf = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { typeface = Rupa.tebal; textSize = ctx.dp(14f) }
    private val cat = Paint(Paint.ANTI_ALIAS_FLAG)
    private val rect = RectF()
    private val anim = ValueAnimator()
    init { background = KacaDrawable(ctx, 26f, Tema.kaca) }

    override fun onDraw(c: Canvas) {
        val pad = context.dp(4f); val w = (width - 2 * pad) / label.size; val h = height.toFloat()
        rect.set(pad + pos * w, pad, pad + (pos + 1) * w, h - pad)
        cat.style = Paint.Style.FILL
        cat.shader = LinearGradient(rect.left, 0f, rect.right, 0f, Tema.aksen, Tema.sian, Shader.TileMode.CLAMP)
        c.drawRoundRect(rect, (h - 2 * pad) / 2, (h - 2 * pad) / 2, cat); cat.shader = null
        val fm = huruf.fontMetrics
        for (i in label.indices) {
            huruf.color = if (abs(pos - i) < 0.5f) Color.WHITE else Tema.teks2
            val tw = huruf.measureText(label[i])
            c.drawText(label[i], pad + i * w + (w - tw) / 2, h / 2f - (fm.ascent + fm.descent) / 2f, huruf)
        }
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        if (e.actionMasked == MotionEvent.ACTION_DOWN) return true
        if (e.actionMasked == MotionEvent.ACTION_UP) {
            val i = ((e.x - context.dp(4f)) / ((width - context.dp(8f)) / label.size)).toInt().coerceIn(0, label.size - 1)
            if (i != aktif) {
                val dari = pos; aktif = i
                anim.cancel(); anim.setFloatValues(dari, i.toFloat()); anim.duration = 240; anim.interpolator = DecelerateInterpolator()
                anim.removeAllUpdateListeners(); anim.addUpdateListener { pos = it.animatedValue as Float; invalidate() }; anim.start()
                onPick(i)
            }
            return true
        }
        return true
    }
}

// ---------------------------------------------------------------- slider

/** SeekBar yang digambar sendiri. Semua perilaku sentuh dan API SeekBar tetap dipakai. */
class KSlider(ctx: Context) : SeekBar(ctx) {
    private val cat = Paint(Paint.ANTI_ALIAS_FLAG)
    private val rect = RectF()
    private val tebal = ctx.dp(5f)
    var warnaAkhir = Tema.sian

    init {
        thumb = null
        setPadding(ctx.dp(14f).toInt(), 0, ctx.dp(14f).toInt(), 0)
        splitTrack = false
    }

    override fun onMeasure(wm: Int, hm: Int) {
        setMeasuredDimension(resolveSize(suggestedMinimumWidth, wm), context.dp(38f).toInt())
    }

    @Synchronized
    override fun onDraw(c: Canvas) {
        val kiri = paddingLeft.toFloat(); val kanan = (width - paddingRight).toFloat(); val cy = height / 2f
        val f = if (max > 0) progress.toFloat() / max else 0f
        val x = kiri + (kanan - kiri) * f
        cat.shader = null; cat.style = Paint.Style.FILL; cat.color = Tema.jalur
        rect.set(kiri, cy - tebal / 2, kanan, cy + tebal / 2); c.drawRoundRect(rect, tebal, tebal, cat)
        if (x > kiri) {
            cat.shader = LinearGradient(kiri, 0f, max(kiri + 1f, kanan), 0f, Tema.aksen, warnaAkhir, Shader.TileMode.CLAMP)
            rect.set(kiri, cy - tebal / 2, x, cy + tebal / 2); c.drawRoundRect(rect, tebal, tebal, cat); cat.shader = null
        }
        val aktif = isPressed
        val r = context.dp(if (aktif) 11f else 9f)
        cat.color = Tema.alpha(Tema.aksen, if (aktif) 0.35f else 0.18f); c.drawCircle(x, cy, r + context.dp(5f), cat)
        cat.color = Color.argb(46, 20, 50, 120); c.drawCircle(x, cy + context.dp(1.5f), r + context.dp(0.5f), cat)
        cat.color = Color.WHITE; c.drawCircle(x, cy, r, cat)
        cat.color = Tema.aksen; c.drawCircle(x, cy, r * 0.42f, cat)
    }

    override fun drawableStateChanged() { super.drawableStateChanged(); invalidate() }
}

// ---------------------------------------------------------------- progres

class KProgress(ctx: Context) : View(ctx) {
    private val cat = Paint(Paint.ANTI_ALIAS_FLAG)
    private val rect = RectF()
    private var nilai = 0f
    private var tampil = 0f
    private var geser = 0f
    var tak = false
    private val kilau = ValueAnimator.ofFloat(0f, 1f).apply {
        duration = 1400; repeatCount = ValueAnimator.INFINITE; interpolator = AccelerateDecelerateInterpolator()
        addUpdateListener { geser = it.animatedValue as Float; tampil += (nilai - tampil) * 0.25f; invalidate() }
    }
    fun set(persen: Int) { nilai = persen.coerceIn(0, 100) / 100f }
    override fun onAttachedToWindow() { super.onAttachedToWindow(); kilau.start() }
    override fun onDetachedFromWindow() { kilau.cancel(); super.onDetachedFromWindow() }

    override fun onDraw(c: Canvas) {
        val w = width.toFloat(); val h = height.toFloat(); val r = h / 2
        cat.style = Paint.Style.FILL; cat.shader = null; cat.color = Tema.jalur
        rect.set(0f, 0f, w, h); c.drawRoundRect(rect, r, r, cat)
        val isi = if (tak) w * 0.35f else max(h, w * tampil)
        val mulai = if (tak) (w + isi) * geser - isi else 0f
        rect.set(max(0f, mulai), 0f, min(w, mulai + isi), h)
        cat.shader = LinearGradient(rect.left, 0f, max(rect.right, rect.left + 1f), 0f, Tema.aksen, Tema.sian, Shader.TileMode.CLAMP)
        c.drawRoundRect(rect, r, r, cat); cat.shader = null
        if (!tak) {
            val sx = (w + 80f) * geser - 40f
            cat.shader = LinearGradient(sx - 40f, 0f, sx + 40f, 0f, Color.TRANSPARENT, Color.argb(90, 255, 255, 255), Shader.TileMode.CLAMP)
            c.save(); c.clipRect(rect); cat.shader = LinearGradient(sx - 40f, 0f, sx + 40f, 0f, intArrayOf(Color.TRANSPARENT, Color.argb(90, 255, 255, 255), Color.TRANSPARENT), null, Shader.TileMode.CLAMP)
            c.drawRect(rect, cat); c.restore(); cat.shader = null
        }
    }
}

// ---------------------------------------------------------------- gauge kualitas

/**
 * Lapisan kontrol pratinjau video. Satu-satunya pemilik koordinat garis pembanding: garis, gagang, dan batas
 * "sebelum/sesudah" dihitung dari [p] dan [rectVideo] yang sama, jadi tidak mungkin lagi bergeser satu sama lain.
 * Menampilkan label di sudut kartu, lencana di tengah, waktu, dan seekbar penuh dari detik 0 sampai akhir.
 *
 * Sentuhan: dekat garis = menggeser garis (bisa saat video diputar), strip bawah = mencari posisi, lainnya = putar/jeda.
 */
class KBandingVideo(ctx: Context) : View(ctx) {
    val rectVideo = RectF()
    var p = 0.5f
        set(v) { field = v.coerceIn(0.03f, 0.97f); invalidate() }
    var memutar = false
        set(v) { if (field != v) { field = v; invalidate() } }
    var posMs = 0L
        private set
    var durMs = 0L
        private set
    var lencanaTeks = ""
    var lencanaWarna = Tema.sian
    var labelKiri = "SEBELUM"
    var labelKanan = "SESUDAH"
    var onGeser: (Float) -> Unit = {}
    var onTap: () -> Unit = {}
    /** Mencari posisi: pecahan 0..1 dan apakah jari sudah dilepas. */
    var onCari: (Float, Boolean) -> Unit = { _, _ -> }

    private val cat = Paint(Paint.ANTI_ALIAS_FLAG)
    private val tp = TextPaint(Paint.ANTI_ALIAS_FLAG)
    private val rect = RectF()
    private val ikonGaris = GambarIkon.cat(ctx, Tema.aksen, 2.2f)
    private val segitiga = Path()
    private var mode = 0
    private var awalX = 0f
    private var awalY = 0f
    private val slop = android.view.ViewConfiguration.get(ctx).scaledTouchSlop

    fun setWaktu(pos: Long, dur: Long) { if (pos != posMs || dur != durMs) { posMs = pos; durMs = dur; invalidate() } }

    private fun xGaris() = rectVideo.left + p * rectVideo.width()
    private fun stripSeek() = height - context.dp(54f)
    private fun fmt(ms: Long): String = FormatProses.waktu(ms)
    private fun adaVideo() = rectVideo.width() > 1f && rectVideo.height() > 1f

    private fun kapsul(c: Canvas, teks: String, kiri: Float, kanan: Boolean, bg: Int, fg: Int): Float {
        tp.typeface = Rupa.tebal; tp.textSize = context.dp(10.5f); tp.letterSpacing = 0.06f; tp.color = fg
        val w = tp.measureText(teks) + context.dp(26f)
        val x = if (kanan) kiri - w else kiri
        rect.set(x, context.dp(12f), x + w, context.dp(36f))
        cat.style = Paint.Style.FILL; cat.shader = null; cat.color = bg
        c.drawRoundRect(rect, context.dp(12f), context.dp(12f), cat)
        val fm = tp.fontMetrics
        tp.textAlign = Paint.Align.CENTER
        c.drawText(teks, rect.centerX(), rect.centerY() - (fm.ascent + fm.descent) / 2f, tp)
        tp.textAlign = Paint.Align.LEFT; tp.letterSpacing = 0f
        return w
    }

    override fun onDraw(c: Canvas) {
        val w = width.toFloat(); val h = height.toFloat()
        if (adaVideo()) {
            val x = xGaris(); val t = rectVideo.top; val b = rectVideo.bottom
            cat.style = Paint.Style.FILL; cat.shader = null
            for (i in 3 downTo 1) { cat.color = Color.argb(14, 0, 0, 0); c.drawRect(x - context.dp(1f) - i, t, x + context.dp(1f) + i, b, cat) }
            cat.color = Color.WHITE; c.drawRect(x - context.dp(1f), t, x + context.dp(1f), b, cat)
            val cy = t + (b - t) * 0.46f
            cat.color = Color.argb(70, 0, 0, 0); c.drawCircle(x, cy + context.dp(1.5f), context.dp(19f), cat)
            cat.color = Color.WHITE; c.drawCircle(x, cy, context.dp(18f), cat)
            GambarIkon.gambar(c, Ikon.PANAH, x + context.dp(5f), cy, context.dp(12f), ikonGaris)
            c.save(); c.scale(-1f, 1f, x, cy); GambarIkon.gambar(c, Ikon.PANAH, x + context.dp(5f), cy, context.dp(12f), ikonGaris); c.restore()
        }
        if (!memutar) {
            val cx = w / 2f; val cy = if (adaVideo()) rectVideo.top + rectVideo.height() * 0.30f else h * 0.3f
            cat.color = Color.argb(150, 8, 18, 40); c.drawCircle(cx, cy, context.dp(30f), cat)
            segitiga.reset()
            segitiga.moveTo(cx - context.dp(8f), cy - context.dp(12f)); segitiga.lineTo(cx + context.dp(13f), cy); segitiga.lineTo(cx - context.dp(8f), cy + context.dp(12f)); segitiga.close()
            cat.color = Color.WHITE; c.drawPath(segitiga, cat)
        }
        // Label di sudut kartu, lencana di tengah (disembunyikan bila tidak muat).
        val wKiri = kapsul(c, labelKiri, context.dp(12f), false, Color.argb(235, 255, 255, 255), Tema.teks)
        val wKanan = kapsul(c, labelKanan, w - context.dp(12f), true, Tema.aksen, Color.WHITE)
        if (lencanaTeks.isNotEmpty()) {
            tp.typeface = Rupa.tebal; tp.textSize = context.dp(11.5f); tp.color = Tema.teks
            val maksLebar = w - context.dp(24f)
            val teks = TextUtils.ellipsize(lencanaTeks, tp, maksLebar - context.dp(36f), TextUtils.TruncateAt.END).toString()
            val lw = tp.measureText(teks) + context.dp(36f)
            val kiri = (w - lw) / 2f
            // Baris pertama (sejajar label sudut) bila muat; bila tidak, turun ke baris kedua supaya tidak hilang.
            val muatSebaris = kiri > context.dp(12f) + wKiri + context.dp(8f) && kiri + lw < w - context.dp(12f) - wKanan - context.dp(8f)
            val atas = if (muatSebaris) context.dp(12f) else context.dp(42f)
            rect.set(kiri, atas, kiri + lw, atas + context.dp(24f))
            cat.color = Color.argb(235, 255, 255, 255); c.drawRoundRect(rect, context.dp(12f), context.dp(12f), cat)
            cat.color = lencanaWarna; c.drawCircle(rect.left + context.dp(13f), rect.centerY(), context.dp(4f), cat)
            val fm = tp.fontMetrics
            c.drawText(teks, rect.left + context.dp(24f), rect.centerY() - (fm.ascent + fm.descent) / 2f, tp)
        }
        // Waktu dan seekbar.
        if (durMs > 0) {
            val xl = context.dp(16f); val xr = w - context.dp(16f); val ty = h - context.dp(22f)
            val f = (posMs.toFloat() / durMs).coerceIn(0f, 1f)
            cat.color = Color.argb(70, 255, 255, 255)
            c.drawRoundRect(xl, ty - context.dp(2.5f), xr, ty + context.dp(2.5f), context.dp(3f), context.dp(3f), cat)
            val xp = xl + (xr - xl) * f
            if (xp > xl) {
                cat.shader = LinearGradient(xl, 0f, max(xr, xl + 1f), 0f, Tema.aksenTerang, Tema.sian, Shader.TileMode.CLAMP)
                c.drawRoundRect(xl, ty - context.dp(2.5f), xp, ty + context.dp(2.5f), context.dp(3f), context.dp(3f), cat); cat.shader = null
            }
            cat.color = Color.WHITE; c.drawCircle(xp, ty, context.dp(8f), cat)
            cat.color = Tema.aksen; c.drawCircle(xp, ty, context.dp(3.4f), cat)
            tp.typeface = Rupa.tebal; tp.textSize = context.dp(11f); tp.color = Color.WHITE
            c.drawText(fmt(posMs), xl, ty - context.dp(14f), tp)
            tp.textAlign = Paint.Align.RIGHT; tp.color = Color.argb(200, 255, 255, 255)
            c.drawText(fmt(durMs), xr, ty - context.dp(14f), tp); tp.textAlign = Paint.Align.LEFT
        }
    }

    private fun frac(x: Float): Float = LogikaEditor.pecahanSeek(x, width.toFloat(), context.dp(16f))

    override fun onTouchEvent(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                awalX = e.x; awalY = e.y
                mode = when (LogikaEditor.zona(e.x, e.y, xGaris(), rectVideo.top, stripSeek(), adaVideo(), durMs > 0, context.dp(34f))) {
                    LogikaEditor.Zona.SEEK -> 2
                    LogikaEditor.Zona.GARIS -> 1
                    LogikaEditor.Zona.PUTAR -> 0
                }
                if (mode != 0) parent?.requestDisallowInterceptTouchEvent(true)
                if (mode == 2) onCari(frac(e.x), false)
                return true
            }
            MotionEvent.ACTION_MOVE -> {
                when (mode) {
                    1 -> if (adaVideo()) { p = LogikaEditor.posisiGaris(e.x, rectVideo.left, rectVideo.width()); onGeser(p) }
                    2 -> onCari(frac(e.x), false)
                }
                return true
            }
            MotionEvent.ACTION_UP -> {
                when (mode) {
                    2 -> onCari(frac(e.x), true)
                    0 -> if (abs(e.x - awalX) < slop && abs(e.y - awalY) < slop) onTap()
                }
                mode = 0; return true
            }
            MotionEvent.ACTION_CANCEL -> { mode = 0; return true }
        }
        return true
    }
}

/** Menyembunyikan bagian kiri anaknya: dipakai untuk menampilkan video "sesudah" hanya di kanan garis pembanding. */
class KKlipKanan(ctx: Context) : FrameLayout(ctx) {
    var bagianKiri = 0f
        set(v) { field = v; invalidate() }
    override fun dispatchDraw(c: Canvas) {
        c.save(); c.clipRect(bagianKiri, 0f, width.toFloat(), height.toFloat())
        super.dispatchDraw(c)
        c.restore()
    }
}

/** Ringkasan hasil di tab Video: satu pil kualitas dan kisi statistik. Pengganti alat ukur bercincin. */
class KRingkasan(ctx: Context) : View(ctx) {
    class Stat(val label: String, val nilai: String, val sub: String)
    private var kualitas = ""
    private var warna = Tema.sian
    private var stat: List<Stat> = emptyList()
    private var ket = ""
    private val cat = Paint(Paint.ANTI_ALIAS_FLAG)
    private val tp = TextPaint(Paint.ANTI_ALIAS_FLAG)
    private val rect = RectF()
    private var tata: StaticLayout? = null

    fun set(kualitas: String, warna: Int, stat: List<Stat>, ket: String) {
        this.kualitas = kualitas; this.warna = warna; this.stat = stat; this.ket = ket; tata = null
        requestLayout(); invalidate()
    }

    private fun buatTata(w: Int): StaticLayout {
        tp.textSize = context.dp(12f); tp.typeface = Typeface.DEFAULT; tp.color = Tema.teks2
        return StaticLayout.Builder.obtain(ket, 0, ket.length, tp, max(10, w)).setLineSpacing(0f, 1.12f).build()
    }

    private fun barisStat() = (stat.size + 1) / 2

    override fun onMeasure(wm: Int, hm: Int) {
        val w = MeasureSpec.getSize(wm)
        val t = buatTata(w); tata = t
        val h = context.dp(26f) + context.dp(12f) + barisStat() * context.dp(58f) + max(0, barisStat() - 1) * context.dp(8f) + (if (ket.isEmpty()) 0f else context.dp(10f) + t.height)
        setMeasuredDimension(w, h.toInt())
    }

    override fun onDraw(c: Canvas) {
        val w = width.toFloat()
        tp.typeface = Rupa.tebal; tp.textSize = context.dp(12f)
        val lebarPil = tp.measureText(kualitas) + context.dp(40f)
        rect.set(0f, 0f, lebarPil, context.dp(26f))
        cat.style = Paint.Style.FILL; cat.shader = null; cat.color = Tema.alpha(warna, 0.16f)
        c.drawRoundRect(rect, context.dp(13f), context.dp(13f), cat)
        cat.color = warna; c.drawCircle(context.dp(14f), context.dp(13f), context.dp(4.5f), cat)
        tp.color = Color.argb(255, (Color.red(warna) * 0.62f).toInt(), (Color.green(warna) * 0.62f).toInt(), (Color.blue(warna) * 0.62f).toInt())
        val fm = tp.fontMetrics
        c.drawText(kualitas, context.dp(26f), context.dp(13f) - (fm.ascent + fm.descent) / 2f, tp)
        val gap = context.dp(10f); val kw = (w - gap) / 2f; val kh = context.dp(58f)
        for ((i, s) in stat.withIndex()) {
            val x = (i % 2) * (kw + gap); val y = context.dp(38f) + (i / 2) * (kh + context.dp(8f))
            rect.set(x, y, x + kw, y + kh)
            cat.color = Tema.alpha(Tema.aksen, 0.06f); c.drawRoundRect(rect, context.dp(14f), context.dp(14f), cat)
            tp.typeface = Rupa.tebal; tp.textSize = context.dp(9.5f); tp.letterSpacing = 0.08f; tp.color = Tema.teks3
            c.drawText(TextUtils.ellipsize(s.label.uppercase(), tp, kw - context.dp(24f), TextUtils.TruncateAt.END).toString(), x + context.dp(12f), y + context.dp(17f), tp)
            tp.letterSpacing = 0f; tp.textSize = context.dp(16f); tp.color = Tema.teks
            c.drawText(TextUtils.ellipsize(s.nilai, tp, kw - context.dp(24f), TextUtils.TruncateAt.END).toString(), x + context.dp(12f), y + context.dp(37f), tp)
            tp.typeface = Typeface.DEFAULT; tp.textSize = context.dp(10.5f); tp.color = Tema.teks2
            c.drawText(TextUtils.ellipsize(s.sub, tp, kw - context.dp(24f), TextUtils.TruncateAt.END).toString(), x + context.dp(12f), y + context.dp(52f), tp)
        }
        tata?.let { c.save(); c.translate(0f, context.dp(38f) + barisStat() * kh + max(0, barisStat() - 1) * context.dp(8f) + context.dp(10f)); it.draw(c); c.restore() }
    }
}

/**
 * Kartu proses di atas pratinjau saat video dijernihkan: judul, persen besar, bar kemajuan, tahap, perkiraan sisa waktu,
 * dan tombol Batal. Menelan semua sentuhan supaya pratinjau di belakangnya tidak ikut bereaksi.
 */
class KProses(ctx: Context) : View(ctx) {
    private val seniProses = BitmapFactory.decodeResource(ctx.resources, R.drawable.art_proc)
    private val catSeni = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    var judul = "Menjernihkan video"
    private var persen = -1
    private var tahap = ""
    private var sisa = ""
    var onBatal: () -> Unit = {}
    private val cat = Paint(Paint.ANTI_ALIAS_FLAG)
    private val tp = TextPaint(Paint.ANTI_ALIAS_FLAG)
    private val tpTahap = TextPaint(Paint.ANTI_ALIAS_FLAG)
    private val rect = RectF()
    private val rectBatal = RectF()
    private val ikon = GambarIkon.cat(ctx, Tema.aksen, 2f)
    private var sudut = 0f
    private var tampil = 0f
    private var geser = 0f
    private val anim = ValueAnimator.ofFloat(0f, 1f).apply {
        duration = 1200; repeatCount = ValueAnimator.INFINITE; interpolator = android.view.animation.LinearInterpolator()
        addUpdateListener { geser = it.animatedValue as Float; sudut = geser * 360f; tampil += ((if (persen < 0) 0 else persen) - tampil) * 0.25f; invalidate() }
    }
    init { isClickable = true; isFocusable = false }

    fun perbarui(persen: Int, tahap: String, sisa: String) { this.persen = persen; this.tahap = tahap; this.sisa = sisa; invalidate() }
    override fun onAttachedToWindow() { super.onAttachedToWindow(); anim.start() }
    override fun onDetachedFromWindow() { anim.cancel(); super.onDetachedFromWindow() }

    override fun onDraw(c: Canvas) {
        val w = width.toFloat(); val h = height.toFloat()
        cat.style = Paint.Style.FILL; cat.shader = null; cat.color = Color.argb(214, 240, 246, 255); c.drawRect(0f, 0f, w, h, cat)
        val cw = min(context.dp(300f), w - context.dp(32f)); val dalam = cw - context.dp(44f)
        tpTahap.textSize = context.dp(12f); tpTahap.color = Tema.teks2
        val tTahap = StaticLayout.Builder.obtain(tahap, 0, tahap.length, tpTahap, max(10, dalam.toInt())).setMaxLines(3).setEllipsize(TextUtils.TruncateAt.END).setAlignment(Layout.Alignment.ALIGN_CENTER).build()
        val adaPersen = persen >= 0
        val cardH = context.dp(24f) + context.dp(44f) + context.dp(12f) + context.dp(24f) + (if (adaPersen) context.dp(46f) else context.dp(10f)) +
            context.dp(8f) + context.dp(12f) + tTahap.height + (if (sisa.isNotEmpty()) context.dp(22f) else 0f) + context.dp(10f) + context.dp(16f) + context.dp(20f)
        val total = cardH + context.dp(54f)
        val x0 = (w - cw) / 2f; val yKartu = max(context.dp(8f), (h - total) / 2f); var y = yKartu; val cx = w / 2f
        // Kartu putih bersudut 24dp dengan bayangan lembut.
        for (i in 5 downTo 1) { cat.color = Color.argb(9, 30, 80, 170); c.drawRoundRect(x0 + context.dp(1.5f), y + context.dp(1.1f * i), x0 + cw - context.dp(1.5f), y + cardH + context.dp(1.1f * i), context.dp(24f), context.dp(24f), cat) }
        cat.color = Color.WHITE; c.drawRoundRect(x0, y, x0 + cw, y + cardH, context.dp(24f), context.dp(24f), cat)
        cat.style = Paint.Style.STROKE; cat.strokeWidth = context.dp(1f); cat.color = Tema.tepiRedup; c.drawRoundRect(x0, y, x0 + cw, y + cardH, context.dp(24f), context.dp(24f), cat)
        cat.style = Paint.Style.FILL
        y += context.dp(24f)
        val icy = y + context.dp(22f)
        cat.style = Paint.Style.STROKE; cat.strokeWidth = context.dp(3f); cat.strokeCap = Paint.Cap.ROUND; cat.color = Tema.aksen
        rect.set(cx - context.dp(26f), icy - context.dp(26f), cx + context.dp(26f), icy + context.dp(26f))
        c.drawArc(rect, sudut, 90f, false, cat)
        cat.style = Paint.Style.FILL
        rect.set(cx - context.dp(23f), icy - context.dp(23f), cx + context.dp(23f), icy + context.dp(23f))
        c.drawBitmap(seniProses, null, rect, catSeni)
        y += context.dp(44f) + context.dp(12f)
        tp.typeface = Rupa.tebal; tp.textSize = context.dp(17f); tp.color = Tema.teks; tp.textAlign = Paint.Align.CENTER
        c.drawText(judul, cx, y + context.dp(17f), tp)
        y += context.dp(24f)
        if (adaPersen) {
            tp.textSize = context.dp(34f); tp.color = Tema.aksen
            c.drawText("${tampil.toInt()}%", cx, y + context.dp(34f), tp)
            y += context.dp(46f)
        } else y += context.dp(10f)
        y += context.dp(8f)
        val bx = x0 + context.dp(22f); val bw = cw - context.dp(44f)
        cat.color = Tema.jalur; c.drawRoundRect(bx, y, bx + bw, y + context.dp(8f), context.dp(4f), context.dp(4f), cat)
        val isi = if (adaPersen) max(context.dp(8f), bw * tampil / 100f) else bw * 0.3f
        val mulai = if (adaPersen) 0f else (bw + isi) * geser - isi
        rect.set(bx + max(0f, mulai), y, bx + min(bw, mulai + isi), y + context.dp(8f))
        cat.shader = LinearGradient(rect.left, 0f, max(rect.right, rect.left + 1f), 0f, Tema.aksenTerang, Tema.sian, Shader.TileMode.CLAMP)
        c.drawRoundRect(rect, context.dp(4f), context.dp(4f), cat); cat.shader = null
        y += context.dp(8f) + context.dp(12f)
        c.save(); c.translate(x0 + context.dp(22f), y); tTahap.draw(c); c.restore()
        y += tTahap.height
        if (sisa.isNotEmpty()) {
            tp.typeface = Rupa.tebal; tp.textSize = context.dp(12f); tp.color = Tema.teks
            c.drawText(sisa, cx, y + context.dp(16f), tp); y += context.dp(22f)
        }
        y += context.dp(10f)
        tp.typeface = Typeface.DEFAULT; tp.textSize = context.dp(11f); tp.color = Tema.teks3
        c.drawText(TextUtils.ellipsize("Layar tetap menyala. Jangan tutup Pixora.", tp, dalam, TextUtils.TruncateAt.END).toString(), cx, y + context.dp(12f), tp)
        tp.textAlign = Paint.Align.LEFT
        // Tombol Batal di bawah kartu.
        val bwBatal = context.dp(120f)
        rectBatal.set(cx - bwBatal / 2f, yKartu + cardH + context.dp(10f), cx + bwBatal / 2f, yKartu + cardH + context.dp(50f))
        cat.style = Paint.Style.FILL; cat.color = Color.WHITE; c.drawRoundRect(rectBatal, context.dp(20f), context.dp(20f), cat)
        cat.style = Paint.Style.STROKE; cat.strokeWidth = context.dp(1.2f); cat.color = Tema.alpha(Tema.rendah, 0.5f); c.drawRoundRect(rectBatal, context.dp(20f), context.dp(20f), cat)
        cat.style = Paint.Style.FILL
        tp.typeface = Rupa.tebal; tp.textSize = context.dp(14f); tp.color = Tema.rendah; tp.textAlign = Paint.Align.CENTER
        val fm = tp.fontMetrics
        c.drawText("Batal", rectBatal.centerX(), rectBatal.centerY() - (fm.ascent + fm.descent) / 2f, tp)
        tp.textAlign = Paint.Align.LEFT
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        if (e.actionMasked == MotionEvent.ACTION_UP && rectBatal.contains(e.x, e.y)) { performHapticFeedback(android.view.HapticFeedbackConstants.CLOCK_TICK); onBatal() }
        return true
    }
}

/** Status kecil dengan titik berdenyut (misalnya WhatsApp terhubung). */
class KPill(ctx: Context) : View(ctx) {
    var teks = ""
        set(v) { field = v; requestLayout(); invalidate() }
    var hidup = false
        set(v) { field = v; invalidate() }
    private var denyut = 0f
    private val tp = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { typeface = Rupa.tebal; textSize = ctx.dp(12f); color = Tema.teks }
    private val cat = Paint(Paint.ANTI_ALIAS_FLAG)
    private val anim = ValueAnimator.ofFloat(0f, 1f).apply {
        duration = 1500; repeatCount = ValueAnimator.INFINITE
        addUpdateListener { denyut = it.animatedValue as Float; invalidate() }
    }
    init { background = KacaDrawable(ctx, 20f) }
    override fun onAttachedToWindow() { super.onAttachedToWindow(); anim.start() }
    override fun onDetachedFromWindow() { anim.cancel(); super.onDetachedFromWindow() }
    override fun onMeasure(wm: Int, hm: Int) = setMeasuredDimension((tp.measureText(teks) + context.dp(42f)).toInt(), context.dp(34f).toInt())
    override fun onDraw(c: Canvas) {
        val h = height.toFloat(); val cx = context.dp(16f)
        val w = if (hidup) Tema.bagus else Tema.cukup
        cat.style = Paint.Style.FILL; cat.color = Tema.alpha(w, 0.35f * (1f - denyut)); c.drawCircle(cx, h / 2, context.dp(4f) + context.dp(6f) * denyut, cat)
        cat.color = w; c.drawCircle(cx, h / 2, context.dp(4f), cat)
        val fm = tp.fontMetrics
        c.drawText(teks, context.dp(28f), h / 2 - (fm.ascent + fm.descent) / 2, tp)
    }
}

// ---------------------------------------------------------------- logo dan hero

class KLogo(ctx: Context, private val resId: Int) : View(ctx) {
    private var gambar: Bitmap? = null
    // Paint ikon terpisah dari paint cincin: alpha cincin dulu bocor ke ikon sehingga logo berkedip.
    private val catIkon = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val catCincin = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeWidth = ctx.dp(1.4f) }
    private val rect = RectF()
    private var fase = 0f
    private val anim = ValueAnimator.ofFloat(0f, 1f).apply {
        duration = 2800; repeatCount = ValueAnimator.INFINITE; interpolator = android.view.animation.LinearInterpolator()
        addUpdateListener { fase = it.animatedValue as Float; invalidate() }
    }
    override fun onAttachedToWindow() { super.onAttachedToWindow(); anim.start() }
    override fun onDetachedFromWindow() { anim.cancel(); super.onDetachedFromWindow() }
    override fun onSizeChanged(w: Int, h: Int, ow: Int, oh: Int) {
        if (w > 0 && gambar == null) gambar = BitmapFactory.decodeResource(resources, resId)
    }
    override fun onDraw(c: Canvas) {
        val w = width.toFloat(); val h = height.toFloat()
        val ins = 0.16f   // ruang di sekeliling ikon untuk cincin, supaya cincin tidak terpotong batas view
        for (k in 0..1) {
            val f = (fase + k * 0.5f) % 1f
            val r = w * (0.5f - ins) + f * w * ins
            catCincin.color = Tema.alpha(Tema.aksenTerang, 0.45f * (1f - f))
            rect.set(w / 2f - r, h / 2f - r, w / 2f + r, h / 2f + r)
            c.drawRoundRect(rect, r * 0.42f, r * 0.42f, catCincin)
        }
        gambar?.let {
            rect.set(w * ins, h * ins, w * (1f - ins), h * (1f - ins))
            c.drawBitmap(it, null, rect, catIkon)
        }
    }
}

/** Kartu hero di beranda: foto dengan garis sebelum/sesudah yang bergeser sendiri dan bisa diseret. */
class KHero(ctx: Context, resId: Int) : View(ctx) {
    private var sesudah: Bitmap? = null
    private var sebelum: Bitmap? = null
    private val id = resId
    private val cat = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val rect = RectF()
    private val src = android.graphics.Rect()
    private val tp = TextPaint(Paint.ANTI_ALIAS_FLAG)
    private var p = 0.35f
    private var zoom = 1.03f
    private var seret = false
    private val tujuan = RectF()
    private val filterBuram = ColorMatrixColorFilter(ColorMatrix().apply { setSaturation(0.70f) })
    private val anim = ValueAnimator.ofFloat(0f, 1f).apply {
        duration = 7000; repeatCount = ValueAnimator.INFINITE; repeatMode = ValueAnimator.REVERSE; interpolator = AccelerateDecelerateInterpolator()
        addUpdateListener { f = it.animatedValue as Float; if (!seret) p = 0.28f + 0.44f * f; zoom = 1.03f + 0.05f * f; invalidate() }
    }
    private var f = 0f
    init {
        isClickable = true
        // Sudut membulat lewat outline (antialias di semua versi), bukan clipPath yang bergerigi di Android 7-8.
        outlineProvider = object : android.view.ViewOutlineProvider() {
            override fun getOutline(v: View, o: android.graphics.Outline) { o.setRoundRect(0, 0, v.width, v.height, v.context.dp(26f)) }
        }
        clipToOutline = true
    }

    override fun onAttachedToWindow() { super.onAttachedToWindow(); anim.start() }
    override fun onDetachedFromWindow() { anim.cancel(); super.onDetachedFromWindow() }

    override fun onSizeChanged(w: Int, h: Int, ow: Int, oh: Int) {
        if (w <= 0 || sesudah != null) return
        val b = BitmapFactory.decodeResource(resources, id) ?: return
        sesudah = b
        sebelum = buramHalus(b)
    }

    private fun isiRect() { rect.set(0f, 0f, width.toFloat(), height.toFloat()) }

    /**
     * Blur lembut: perkecil dengan rata-rata area, kaburkan kotak dua kali, lalu perbesar halus.
     * Cara lama (perkecil 16x lalu perbesar langsung) menghasilkan pola mosaik kasar, bukan blur.
     */
    private fun buramHalus(b: Bitmap): Bitmap {
        val w = max(8, b.width / 5); val h = max(8, b.height / 5)
        var kecil = Bitmap.createScaledBitmap(b, w * 2, h * 2, true)
        kecil = Bitmap.createScaledBitmap(kecil, w, h, true)
        val px = IntArray(w * h); kecil.getPixels(px, 0, w, 0, 0, w, h)
        repeat(2) { kotakBuram(px, w, h, 4, true); kotakBuram(px, w, h, 4, false) }
        kecil.setPixels(px, 0, w, 0, 0, w, h)
        return Bitmap.createScaledBitmap(kecil, b.width, b.height, true)
    }

    private fun kotakBuram(px: IntArray, w: Int, h: Int, r: Int, horizontal: Boolean) {
        val n = if (horizontal) w else h; val garis = if (horizontal) h else w
        val buf = IntArray(n)
        for (g in 0 until garis) {
            for (i in 0 until n) buf[i] = if (horizontal) px[g * w + i] else px[i * w + g]
            for (i in 0 until n) {
                var a = 0; var rr = 0; var gg = 0; var bb = 0; var k = 0
                for (j in max(0, i - r)..min(n - 1, i + r)) { val v = buf[j]; a += v ushr 24; rr += (v shr 16) and 255; gg += (v shr 8) and 255; bb += v and 255; k++ }
                val o = ((a / k) shl 24) or ((rr / k) shl 16) or ((gg / k) shl 8) or (bb / k)
                if (horizontal) px[g * w + i] = o else px[i * w + g] = o
            }
        }
    }

    private fun gambarFoto(c: Canvas, b: Bitmap, filter: ColorMatrixColorFilter?) {
        val vw = width.toFloat(); val vh = height.toFloat()
        val skala = max(vw / b.width, vh / b.height) * zoom
        val sw = vw / skala; val sh = vh / skala
        val l = ((b.width - sw) / 2f).toInt(); val t = ((b.height - sh) / 2f).toInt()
        src.set(l, t, (l + sw).toInt(), (t + sh).toInt())
        tujuan.set(0f, 0f, vw, vh)
        cat.colorFilter = filter; c.drawBitmap(b, src, tujuan, cat); cat.colorFilter = null
    }

    override fun onDraw(c: Canvas) {
        val a = sesudah ?: return; val b = sebelum ?: return
        val w = width.toFloat(); val h = height.toFloat()
        c.save()
        gambarFoto(c, a, null)
        val x = w * p
        c.save(); c.clipRect(0f, 0f, x, h)
        gambarFoto(c, b, filterBuram)
        cat.shader = null; cat.style = Paint.Style.FILL; cat.color = Color.argb(64, 235, 243, 255); c.drawRect(0f, 0f, x, h, cat)
        c.restore()
        cat.color = Color.WHITE; cat.style = Paint.Style.FILL; c.drawRect(x - context.dp(1f), 0f, x + context.dp(1f), h, cat)
        val cy = h * 0.38f
        cat.color = Color.argb(60, 20, 50, 120); c.drawCircle(x, cy + context.dp(1.5f), context.dp(19f), cat)
        cat.color = Color.WHITE; c.drawCircle(x, cy, context.dp(18f), cat)
        val g = GambarIkon.cat(context, Tema.aksen, 2.2f)
        GambarIkon.gambar(c, Ikon.PANAH, x + context.dp(5f), cy, context.dp(12f), g)
        c.save(); c.scale(-1f, 1f, x, cy); GambarIkon.gambar(c, Ikon.PANAH, x + context.dp(5f), cy, context.dp(12f), g); c.restore()
        kapsul(c, "SEBELUM", context.dp(12f), context.dp(12f), Color.argb(235, 255, 255, 255), Tema.teks)
        val tw = tp.apply { typeface = Rupa.tebal; textSize = context.dp(10.5f); letterSpacing = 0.08f }.measureText("SESUDAH")
        kapsul(c, "SESUDAH", w - context.dp(12f) - tw - context.dp(24f), context.dp(12f), Tema.aksen, Color.WHITE)
        tp.letterSpacing = 0f
        c.restore()
    }

    private fun kapsul(c: Canvas, s: String, x: Float, y: Float, bg: Int, fg: Int) {
        tp.typeface = Rupa.tebal; tp.textSize = context.dp(10.5f); tp.letterSpacing = 0.08f
        val w = tp.measureText(s)
        cat.style = Paint.Style.FILL; cat.shader = null; cat.color = bg
        c.drawRoundRect(x, y, x + w + context.dp(24f), y + context.dp(26f), context.dp(13f), context.dp(13f), cat)
        tp.color = fg; val fm = tp.fontMetrics
        c.drawText(s, x + context.dp(12f), y + context.dp(13f) - (fm.ascent + fm.descent) / 2, tp)
        tp.letterSpacing = 0f
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> { parent?.requestDisallowInterceptTouchEvent(true); seret = abs(e.x - p * width) < context.dp(50f) }
            MotionEvent.ACTION_MOVE -> if (seret) { p = (e.x / width).coerceIn(0.05f, 0.95f); invalidate() }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> seret = false
        }
        return true
    }
}

/**
 * Bilah navigasi bawah gaya iOS: pil putih mengambang. Penanda biru meluncur dengan sedikit membal ke tab
 * terpilih, ikon terpilih membesar dan melompat kecil, warna ikon dan label beralih mulus.
 * Ikon dan label digambar di dalam batas tiap item, jadi tidak ada yang terpotong atau tertutup.
 * [onPick] mengembalikan true bila pilihan boleh berpindah (false untuk item yang hanya membuka dialog).
 */
class KNavBar(ctx: Context, private val item: List<Pair<Ikon, String>>, aktif: Int, private val onPick: (Int) -> Boolean) : View(ctx) {
    private var aktif = aktif
    private var pos = aktif.toFloat()
    private var lompat = 0f
    private val cat = Paint(Paint.ANTI_ALIAS_FLAG)
    private val huruf = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { typeface = Rupa.tebal; textSize = ctx.dp(11f); textAlign = Paint.Align.CENTER }
    private val garis = GambarIkon.cat(ctx, Tema.teks2, 2f)
    private val rect = RectF()
    private val animPos = ValueAnimator()
    private val animLompat = ValueAnimator.ofFloat(0f, 1f).apply { duration = 380; addUpdateListener { lompat = it.animatedValue as Float; invalidate() } }
    private val warna = android.animation.ArgbEvaluator()
    private val tinggiBar = ctx.dp(68f)
    private val gbr = intArrayOf(R.drawable.nav_home, R.drawable.nav_galeri, R.drawable.nav_status, R.drawable.nav_fps, R.drawable.nav_tentang)
        .map { BitmapFactory.decodeResource(ctx.resources, it) }
    private val catGbr = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val kelabu = android.graphics.ColorMatrixColorFilter(android.graphics.ColorMatrix().apply { setSaturation(0f) })
    private val kotak = RectF()
    private val sisi = ctx.dp(3f)
    private var tekanIdx = -1

    private fun ctx() = context
    override fun onMeasure(wm: Int, hm: Int) = setMeasuredDimension(MeasureSpec.getSize(wm), (tinggiBar + ctx().dp(18f)).toInt())

    /** Memindahkan penanda ke tab [i]. Dipanggil dari dalam (ketukan) maupun dari luar saat layar berganti. */
    fun pilih(i: Int, animasi: Boolean = true) {
        if (i == aktif && abs(pos - i) < 0.001f) return
        val dari = pos; aktif = i
        animPos.cancel()
        if (!animasi) { pos = i.toFloat(); invalidate(); return }
        animPos.setFloatValues(dari, i.toFloat()); animPos.duration = 340
        animPos.interpolator = android.view.animation.OvershootInterpolator(1.1f)
        animPos.removeAllUpdateListeners(); animPos.addUpdateListener { pos = it.animatedValue as Float; invalidate() }
        animPos.start()
        animLompat.cancel(); animLompat.start()
    }

    override fun onDraw(c: Canvas) {
        val w = width.toFloat()
        val kiri = sisi; val kanan = w - sisi; val atas = ctx().dp(2f); val bawah = atas + tinggiBar
        val rr = tinggiBar / 2f
        cat.style = Paint.Style.FILL; cat.shader = null
        for (i in 6 downTo 1) {
            cat.color = Color.argb(5, 30, 80, 170)
            c.drawRoundRect(kiri + ctx().dp(3f), atas + ctx().dp(1.3f * i), kanan - ctx().dp(3f), bawah + ctx().dp(1.3f * i), rr, rr, cat)
        }
        rect.set(kiri, atas, kanan, bawah)
        cat.color = Color.argb(246, 255, 255, 255); c.drawRoundRect(rect, rr, rr, cat)
        cat.style = Paint.Style.STROKE; cat.strokeWidth = ctx().dp(1f); cat.color = Tema.tepiRedup; c.drawRoundRect(rect, rr, rr, cat)
        val iw = (kanan - kiri) / item.size
        cat.style = Paint.Style.FILL
        val lebarTekan = if (tekanIdx >= 0) ctx().dp(2f) else 0f
        rect.set(kiri + pos * iw + ctx().dp(6f) + lebarTekan, atas + ctx().dp(7f) + lebarTekan, kiri + (pos + 1) * iw - ctx().dp(6f) - lebarTekan, bawah - ctx().dp(7f) - lebarTekan)
        for (i in 4 downTo 1) {
            val g = ctx().dp(1.8f * i); cat.color = Tema.alpha(Tema.aksenTerang, 0.045f)
            c.drawRoundRect(rect.left - g, rect.top - g, rect.right + g, rect.bottom + g, rect.height() / 2f + g, rect.height() / 2f + g, cat)
        }
        cat.shader = LinearGradient(0f, rect.top, 0f, rect.bottom, Color.parseColor("#F4F8FF"), Color.parseColor("#C4D8FF"), Shader.TileMode.CLAMP)
        cat.color = Color.WHITE; c.drawRoundRect(rect, rect.height() / 2f, rect.height() / 2f, cat); cat.shader = null
        for (i in item.indices) {
            val t = 1f - min(1f, abs(pos - i))
            val col = warna.evaluate(t, Tema.teks2, Tema.aksen) as Int
            val cx = kiri + iw * i + iw / 2f
            val loncat = if (i == aktif) sin(Math.PI * lompat).toFloat() else 0f
            val cx0 = cx; val cy = atas + ctx().dp(26f) - ctx().dp(3f) * loncat
            val s = ctx().dp(13f) * (1f + 0.14f * t + 0.18f * loncat)
            if (t > 0f) {
                cat.color = Tema.alpha(Tema.aksenTerang, 0.14f * t); c.drawCircle(cx0, cy, s * 1.25f, cat)
                cat.color = Tema.alpha(Tema.aksenTerang, 0.14f * t); c.drawCircle(cx0, cy, s * 0.95f, cat)
            }
            kotak.set(cx0 - s, cy - s, cx0 + s, cy + s)
            catGbr.colorFilter = if (t < 0.5f) kelabu else null
            catGbr.alpha = (150 + 105 * t).toInt()
            c.drawBitmap(gbr[i], null, kotak, catGbr)
            huruf.color = col
            val naik = if (i == aktif && animLompat.isRunning) 1f - min(1f, lompat * 1.6f) else 0f
            huruf.alpha = (255 * (1f - naik)).toInt()
            val tx = TextUtils.ellipsize(item[i].second, huruf, iw - ctx().dp(12f), TextUtils.TruncateAt.END).toString()
            c.drawText(tx, cx, atas + ctx().dp(55f) + ctx().dp(6f) * naik, huruf)
            huruf.alpha = 255
        }
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        val iw = (width - 2 * sisi) / item.size
        val i = ((e.x - sisi) / iw).toInt().coerceIn(0, item.size - 1)
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> { tekanIdx = i; invalidate(); return true }
            MotionEvent.ACTION_UP -> {
                tekanIdx = -1; invalidate()
                performHapticFeedback(android.view.HapticFeedbackConstants.CLOCK_TICK)
                if (onPick(i)) pilih(i)
                return true
            }
            MotionEvent.ACTION_CANCEL -> { tekanIdx = -1; invalidate(); return true }
        }
        return true
    }
}

/** Penanda fitur kecil (bukan tombol): isian biru lembut, ikon centang, teks selalu muat. */
class KTag(ctx: Context, private val label: String) : View(ctx) {
    private val cat = Paint(Paint.ANTI_ALIAS_FLAG)
    private val huruf = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL); color = Tema.aksen }
    private val garis = GambarIkon.cat(ctx, Color.WHITE, 1.8f)
    private val rect = RectF()
    override fun onDraw(c: Canvas) {
        val w = width.toFloat(); val h = height.toFloat()
        cat.style = Paint.Style.FILL; cat.color = Tema.alpha(Tema.aksen, 0.09f)
        c.drawRoundRect(0f, 0f, w, h, h / 2f, h / 2f, cat)
        val ikon = context.dp(18f); val celah = context.dp(8f)
        var u = context.dp(13f)
        huruf.textSize = u
        val maks = w - context.dp(28f) - ikon - celah
        while (huruf.measureText(label) > maks && u > context.dp(10f)) { u -= context.dp(0.5f); huruf.textSize = u }
        val tw = huruf.measureText(label)
        val x0 = (w - (ikon + celah + tw)) / 2f
        cat.color = Tema.aksen; c.drawCircle(x0 + ikon / 2f, h / 2f, ikon / 2f, cat)
        GambarIkon.gambar(c, Ikon.CEK, x0 + ikon / 2f, h / 2f, ikon * 0.56f, garis)
        val fm = huruf.fontMetrics
        c.drawText(label, x0 + ikon + celah, h / 2f - (fm.ascent + fm.descent) / 2f, huruf)
    }
}

/** Penunjuk langkah (Nomor, Kode, Selesai). */
class KLangkah(ctx: Context, private val aktif: Int) : View(ctx) {
    private val nama = listOf("Nomor", "Kode", "Selesai")
    private val tp = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { typeface = Rupa.tebal; textSize = ctx.dp(12f) }
    private val cat = Paint(Paint.ANTI_ALIAS_FLAG)
    override fun onMeasure(wm: Int, hm: Int) = setMeasuredDimension(MeasureSpec.getSize(wm), context.dp(30f).toInt())
    override fun onDraw(c: Canvas) {
        val w = width.toFloat(); val h = height.toFloat()
        val seg = w / 3f
        for (i in 0..2) {
            val on = i + 1 <= aktif
            val x = i * seg + seg / 2
            cat.style = Paint.Style.FILL; cat.color = if (on) Tema.aksenTerang else Tema.jalur
            val lebarBar = if (i + 1 == aktif) context.dp(30f) else context.dp(12f)
            c.drawRoundRect(x - lebarBar / 2, 0f, x + lebarBar / 2, context.dp(5f), context.dp(3f), context.dp(3f), cat)
            tp.color = if (on) Tema.teks else Tema.teks3
            val tw = tp.measureText(nama[i]); c.drawText(nama[i], x - tw / 2, h - context.dp(4f), tp)
        }
    }
}
