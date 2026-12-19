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
import android.widget.SeekBar
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/** Warna dan ukuran dasar desain Pixora ("Aurora Studio"). Semua komponen di file ini digambar dengan Canvas. */
object Tema {
    val ink0 = Color.parseColor("#F4F8FF")
    val ink1 = Color.parseColor("#EAF2FF")
    val aksen = Color.parseColor("#246BFD")
    val aksenTerang = Color.parseColor("#4B8DFF")
    val sian = Color.parseColor("#16B9D5")
    val hangat = Color.parseColor("#F4B86A")
    val teks = Color.parseColor("#14264F")
    val teks2 = Color.parseColor("#52678F")
    val teks3 = Color.parseColor("#7486A7")
    val bagus = Color.parseColor("#159B75")
    val cukup = Color.parseColor("#C58A19")
    val rendah = Color.parseColor("#D94B58")
    val jalur = Color.parseColor("#D9E6FA")
    val kaca = Color.argb(238, 255, 255, 255)
    val kacaKuat = Color.argb(248, 255, 255, 255)
    val tepi = Color.argb(100, 93, 137, 205)
    val tepiRedup = Color.argb(55, 93, 137, 205)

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
    private val cat = Paint(Paint.ANTI_ALIAS_FLAG)
    private val orb = Paint(Paint.ANTI_ALIAS_FLAG)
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

    override fun onSizeChanged(w: Int, h: Int, ow: Int, oh: Int) {
        bg = LinearGradient(0f, 0f, 0f, h.toFloat(), intArrayOf(Color.parseColor("#FFFFFF"), Color.parseColor("#F3F8FF"), Color.parseColor("#E3EEFF")), floatArrayOf(0f, 0.5f, 1f), Shader.TileMode.CLAMP)
        val r = max(w, h).toFloat()
        radius = floatArrayOf(r * 0.56f, r * 0.52f, r * 0.40f)
        shaders = arrayOf(
            RadialGradient(0f, 0f, radius[0], Tema.alpha(Tema.aksenTerang, 0.40f), Color.TRANSPARENT, Shader.TileMode.CLAMP),
            RadialGradient(0f, 0f, radius[1], Tema.alpha(Color.parseColor("#9CCBFF"), 0.55f), Color.TRANSPARENT, Shader.TileMode.CLAMP),
            RadialGradient(0f, 0f, radius[2], Tema.alpha(Tema.sian, 0.20f), Color.TRANSPARENT, Shader.TileMode.CLAMP)
        )
    }

    override fun onDraw(c: Canvas) {
        val w = width.toFloat(); val h = height.toFloat()
        cat.shader = bg; c.drawRect(0f, 0f, w, h, cat); cat.shader = null
        if (shaders.isEmpty()) return
        val pos = arrayOf(
            floatArrayOf(w * (0.92f + 0.06f * sin(t)), h * (0.05f + 0.03f * cos(t))),
            floatArrayOf(w * (0.02f + 0.08f * cos(t + 1f)), h * (0.97f + 0.02f * sin(t + 2f))),
            floatArrayOf(w * (0.04f + 0.06f * sin(t + 4f)), h * (0.36f + 0.04f * cos(t)))
        )
        for (i in shaders.indices) {
            c.save(); c.translate(pos[i][0], pos[i][1])
            orb.shader = shaders[i]; c.drawCircle(0f, 0f, radius[i], orb); c.restore()
        }
        orb.shader = null
        // Ornamen: cincin tipis konsentris di pojok kanan atas, nyaris tak terlihat tetapi memberi kedalaman.
        orb.style = Paint.Style.STROKE; orb.strokeWidth = context.dp(1f)
        val cx = w * 0.94f; val cy = h * 0.06f
        floatArrayOf(0.30f, 0.46f, 0.62f).forEachIndexed { i, f ->
            orb.color = Tema.alpha(Tema.aksen, 0.11f - 0.03f * i); c.drawCircle(cx, cy, w * f, orb)
        }
        orb.style = Paint.Style.FILL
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

enum class Ikon { BERANDA, GALERI, RIWAYAT, ATUR, INFO, KEMBALI, MAIN, CEK, KILAT, KIRIM, VIDEO, FOTO, MENU, PANAH }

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
    private val huruf = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { typeface = Typeface.DEFAULT_BOLD; textSize = ctx.dp(16f) }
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
        val r = h / 2f
        val sk = 1f - 0.03f * tekan
        c.save(); c.scale(sk, sk, w / 2f, h / 2f)
        if (!isEnabled) cat.alpha = 110 else cat.alpha = 255
        val pad = ctx().dp(7f)
        rect.set(pad, pad, w - pad, h - pad)
        val rr = rect.height() / 2f
        when (gaya) {
            Gaya.UTAMA -> {
                // Cahaya biru lembut di bawah tombol, seluruhnya di dalam batas view (tiga lapis tembus pandang).
                if (isEnabled) for (i in 3 downTo 1) {
                    cat.shader = null; cat.style = Paint.Style.FILL; cat.color = Tema.alpha(Tema.aksen, 0.06f * (4 - i))
                    val g = ctx().dp(1.3f * i); c.drawRoundRect(rect.left - g, rect.top - g + ctx().dp(2f), rect.right + g, rect.bottom + g + ctx().dp(2f), rr + g, rr + g, cat)
                }
                cat.style = Paint.Style.FILL
                cat.shader = LinearGradient(0f, rect.top, 0f, rect.bottom, Tema.aksenTerang, Tema.aksen, Shader.TileMode.CLAMP)
                if (!isEnabled) cat.alpha = 110
                c.drawRoundRect(rect, rr, rr, cat)
                cat.shader = LinearGradient(0f, rect.top, 0f, rect.centerY(), Color.argb(80, 255, 255, 255), Color.argb(0, 255, 255, 255), Shader.TileMode.CLAMP)
                c.drawRoundRect(rect, rr, rr, cat)
                cat.shader = null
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
        val sisa = w - 2 * pad - ctx().dp(20f)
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

/** Deretan pilihan berbentuk pil. Penanda pilihan meluncur ke pilihan baru. */
class KChips(ctx: Context, private val label: List<String>, pilih: Int, private val onPick: (Int) -> Unit) : View(ctx) {
    var terpilih = pilih
        private set
    private val huruf = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { typeface = Typeface.DEFAULT_BOLD; textSize = ctx.dp(13.5f) }
    private val cat = Paint(Paint.ANTI_ALIAS_FLAG)
    private val kiri = FloatArray(label.size)
    private val lebar = FloatArray(label.size)
    private val rect = RectF()
    private var px = 0f
    private var pw = 0f
    private var sudahAda = false
    private var tekanIdx = -1
    private val anim = ValueAnimator.ofFloat(0f, 1f).apply { duration = 260; interpolator = DecelerateInterpolator() }
    private val celah = ctx.dp(8f)
    private val padX = ctx.dp(18f)

    init {
        var x = ctx.dp(2f)
        for (i in label.indices) { lebar[i] = huruf.measureText(label[i]) + 2 * padX; kiri[i] = x; x += lebar[i] + celah }
    }

    override fun onMeasure(wm: Int, hm: Int) {
        val total = (kiri.last() + lebar.last() + context.dp(2f)).toInt()
        setMeasuredDimension(total, context.dp(42f).toInt())
    }

    fun pilih(i: Int, animasi: Boolean = true) {
        terpilih = i
        if (i < 0) { invalidate(); return }
        val x0 = px; val w0 = pw
        if (!animasi || !sudahAda) { px = kiri[i]; pw = lebar[i]; sudahAda = true; invalidate(); return }
        anim.cancel(); anim.removeAllUpdateListeners()
        anim.addUpdateListener { val f = it.animatedValue as Float; px = x0 + (kiri[i] - x0) * f; pw = w0 + (lebar[i] - w0) * f; invalidate() }
        anim.start()
    }

    override fun onAttachedToWindow() { super.onAttachedToWindow(); if (!sudahAda && terpilih >= 0) pilih(terpilih, false) }

    override fun onDraw(c: Canvas) {
        val h = height.toFloat(); val r = h / 2f
        val atas = context.dp(3f)
        for (i in label.indices) {
            rect.set(kiri[i], atas, kiri[i] + lebar[i], h - atas)
            cat.shader = null; cat.style = Paint.Style.FILL; cat.color = if (i == tekanIdx) Tema.kacaKuat else Tema.kaca
            c.drawRoundRect(rect, r, r, cat)
            cat.style = Paint.Style.STROKE; cat.strokeWidth = context.dp(1f); cat.color = Tema.tepiRedup; c.drawRoundRect(rect, r, r, cat)
        }
        if (terpilih >= 0) {
            rect.set(px, atas, px + pw, h - atas)
            cat.style = Paint.Style.FILL
            cat.shader = LinearGradient(rect.left, 0f, rect.right, 0f, Tema.aksen, Tema.sian, Shader.TileMode.CLAMP)
            c.drawRoundRect(rect, r, r, cat); cat.shader = null
        }
        val fm = huruf.fontMetrics
        for (i in label.indices) {
            // Teks putih hanya saat penanda sudah menutupi chip, supaya terlihat menyatu saat meluncur.
            val tutup = terpilih >= 0 && (kiri[i] + lebar[i] / 2f) in px..(px + pw)
            huruf.color = if (tutup) Color.WHITE else Tema.teks2
            c.drawText(label[i], kiri[i] + padX, h / 2f - (fm.ascent + fm.descent) / 2f, huruf)
        }
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        fun cari(x: Float): Int { for (i in label.indices) if (x >= kiri[i] - celah / 2 && x <= kiri[i] + lebar[i] + celah / 2) return i; return -1 }
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> { tekanIdx = cari(e.x); invalidate(); return true }
            MotionEvent.ACTION_UP -> {
                val i = cari(e.x)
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
    private val huruf = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { typeface = Typeface.DEFAULT_BOLD; textSize = ctx.dp(14f) }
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

/** Alat ukur kualitas: busur bergradasi, angka skor, dan penjelasan singkat mengapa hasilnya begitu. */
class KGauge(ctx: Context) : View(ctx) {
    private var skor = 0
    private var tampil = 0f
    private var label = ""
    private var ringkas = ""
    private var detail = ""
    private var saran = ""
    private var warna = Tema.sian
    private val cat = Paint(Paint.ANTI_ALIAS_FLAG)
    private val tp = TextPaint(Paint.ANTI_ALIAS_FLAG)
    private val oval = RectF()
    private val anim = ValueAnimator()
    private var tata: StaticLayout? = null
    private var lebarTata = 0

    init { background = KacaDrawable(ctx, 26f, Color.WHITE, 0, true); minimumHeight = ctx.dp(150f).toInt() }

    fun set(r: Perencana.Rencana, penjelasan: String) {
        skor = r.skor; label = r.tingkat.label; ringkas = r.ringkas
        detail = "%.3f bit per piksel  ·  perkiraan %.0f MB".format(r.bpp, r.perkiraanMb)
        saran = penjelasan; warna = Tema.warnaSkor(r.skor); tata = null
        anim.cancel(); anim.setFloatValues(tampil, r.skor.toFloat()); anim.duration = 600; anim.interpolator = DecelerateInterpolator()
        anim.removeAllUpdateListeners(); anim.addUpdateListener { tampil = it.animatedValue as Float; invalidate() }; anim.start()
        requestLayout()
    }

    private fun buatTata(w: Int): StaticLayout {
        tp.textSize = context.dp(12f); tp.color = Tema.teks2
        return StaticLayout.Builder.obtain(saran, 0, saran.length, tp, w).setAlignment(Layout.Alignment.ALIGN_NORMAL).setLineSpacing(0f, 1.1f).build()
    }

    override fun onMeasure(wm: Int, hm: Int) {
        val w = MeasureSpec.getSize(wm)
        val dalam = (w - context.dp(32f)).toInt()
        val t = buatTata(max(10, dalam)); tata = t; lebarTata = dalam
        setMeasuredDimension(w, (context.dp(132f) + t.height + context.dp(14f)).toInt())
    }

    override fun onDraw(c: Canvas) {
        val w = width.toFloat()
        val d = context.dp(104f)
        val cx = w / 2f; val top = context.dp(16f)
        oval.set(cx - d / 2, top, cx + d / 2, top + d)
        val tebal = context.dp(9f)
        cat.style = Paint.Style.STROKE; cat.strokeWidth = tebal; cat.strokeCap = Paint.Cap.ROUND; cat.shader = null
        cat.color = Color.argb(70, 40, 92, 170)
        c.drawArc(oval, 135f, 270f, false, cat)
        val sapu = 270f * (tampil / 100f)
        if (sapu > 0.5f) {
            c.save()
            cat.shader = SweepGradient(cx, top + d / 2, intArrayOf(Tema.rendah, Tema.cukup, Tema.bagus, Tema.sian, Tema.rendah), floatArrayOf(0f, 0.25f, 0.5f, 0.75f, 1f))
            c.rotate(135f, cx, top + d / 2)
            val o2 = RectF(oval)
            c.drawArc(o2, 0f, sapu, false, cat); c.restore(); cat.shader = null
        }
        tp.textAlign = Paint.Align.CENTER; tp.typeface = Typeface.DEFAULT_BOLD; tp.color = Tema.teks; tp.textSize = context.dp(30f)
        c.drawText(tampil.toInt().toString(), cx, top + d / 2 + context.dp(8f), tp)
        tp.textSize = context.dp(11f); tp.color = warna
        c.drawText(label.uppercase(), cx, top + d / 2 + context.dp(26f), tp)
        tp.textAlign = Paint.Align.CENTER; tp.typeface = Typeface.DEFAULT_BOLD; tp.textSize = context.dp(13.5f); tp.color = Tema.teks
        c.drawText(ringkas, cx, top + d + context.dp(18f), tp)
        tp.typeface = Typeface.DEFAULT; tp.textSize = context.dp(11f); tp.color = Tema.teks3
        c.drawText(detail, cx, top + d + context.dp(34f), tp)
        tp.textAlign = Paint.Align.LEFT
        tata?.let { c.save(); c.translate(context.dp(16f), top + d + context.dp(46f)); it.draw(c); c.restore() }
    }
}

/** Lencana kecil di atas pratinjau: titik berwarna dan ringkasan hasil. */
class KLencana(ctx: Context) : View(ctx) {
    private var teks = ""
    private var warna = Tema.sian
    private val tp = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { typeface = Typeface.DEFAULT_BOLD; textSize = ctx.dp(11.5f); color = Tema.teks }
    private val cat = Paint(Paint.ANTI_ALIAS_FLAG)
    private val rect = RectF()
    fun set(t: String, w: Int) { teks = t; warna = w; requestLayout(); invalidate() }
    override fun onMeasure(wm: Int, hm: Int) = setMeasuredDimension((tp.measureText(teks) + context.dp(34f)).toInt(), context.dp(26f).toInt())
    override fun onDraw(c: Canvas) {
        val h = height.toFloat()
        rect.set(0f, 0f, width.toFloat(), h)
        cat.style = Paint.Style.FILL; cat.color = Color.argb(238, 255, 255, 255); c.drawRoundRect(rect, h / 2, h / 2, cat)
        cat.color = warna; c.drawCircle(context.dp(12f), h / 2, context.dp(4f), cat)
        val fm = tp.fontMetrics
        c.drawText(teks, context.dp(22f), h / 2 - (fm.ascent + fm.descent) / 2, tp)
    }
}

/** Status kecil dengan titik berdenyut (misalnya WhatsApp terhubung). */
class KPill(ctx: Context) : View(ctx) {
    var teks = ""
        set(v) { field = v; requestLayout(); invalidate() }
    var hidup = false
        set(v) { field = v; invalidate() }
    private var denyut = 0f
    private val tp = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { typeface = Typeface.DEFAULT_BOLD; textSize = ctx.dp(12f); color = Tema.teks }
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
    private val cat = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
    private val rect = RectF()
    private var fase = 0f
    private val anim = ValueAnimator.ofFloat(0f, 1f).apply {
        duration = 2600; repeatCount = ValueAnimator.INFINITE; interpolator = DecelerateInterpolator()
        addUpdateListener { fase = it.animatedValue as Float; invalidate() }
    }
    override fun onAttachedToWindow() { super.onAttachedToWindow(); anim.start() }
    override fun onDetachedFromWindow() { anim.cancel(); super.onDetachedFromWindow() }
    override fun onSizeChanged(w: Int, h: Int, ow: Int, oh: Int) {
        if (w > 0 && gambar == null) gambar = BitmapFactory.decodeResource(resources, resId)
    }
    override fun onDraw(c: Canvas) {
        val w = width.toFloat(); val h = height.toFloat()
        cat.style = Paint.Style.STROKE; cat.strokeWidth = context.dp(1.6f)
        for (k in 0..1) {
            val f = (fase + k * 0.5f) % 1f
            val g = f * w * 0.35f
            cat.color = Tema.alpha(Tema.aksenTerang, 0.55f * (1f - f))
            rect.set(-g + w * 0.08f, -g + h * 0.08f, w - w * 0.08f + g, h - h * 0.08f + g)
            c.drawRoundRect(rect, w * 0.3f + g, w * 0.3f + g, cat)
        }
        gambar?.let { rect.set(w * 0.08f, h * 0.08f, w * 0.92f, h * 0.92f); c.drawBitmap(it, null, rect, cat.apply { style = Paint.Style.FILL }) }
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
    private val filterBuram = ColorMatrixColorFilter(ColorMatrix().apply { setSaturation(0.55f) })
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
        val kecil = Bitmap.createScaledBitmap(b, max(8, b.width / 16), max(8, b.height / 16), true)
        sebelum = Bitmap.createScaledBitmap(kecil, b.width, b.height, true)
    }

    private fun isiRect() { rect.set(0f, 0f, width.toFloat(), height.toFloat()) }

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
        kapsul(c, "SEBELUM", context.dp(12f), context.dp(12f), Color.argb(200, 255, 255, 255), Tema.ink0)
        val tw = tp.apply { typeface = Typeface.DEFAULT_BOLD; textSize = context.dp(10.5f); letterSpacing = 0.08f }.measureText("SESUDAH")
        kapsul(c, "SESUDAH", w - context.dp(12f) - tw - context.dp(24f), context.dp(12f), Tema.aksen, Color.WHITE)
        tp.letterSpacing = 0f
        c.restore()
    }

    private fun kapsul(c: Canvas, s: String, x: Float, y: Float, bg: Int, fg: Int) {
        tp.typeface = Typeface.DEFAULT_BOLD; tp.textSize = context.dp(10.5f); tp.letterSpacing = 0.08f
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
 * Bilah navigasi bawah gaya iOS: pil putih mengambang, penanda biru meluncur ke tab terpilih.
 * Ikon dan label digambar di dalam batas tiap item, jadi tidak ada yang terpotong atau tertutup.
 * [onPick] mengembalikan true bila pilihan boleh berpindah (false untuk item yang hanya membuka dialog).
 */
class KNavBar(ctx: Context, private val item: List<Pair<Ikon, String>>, aktif: Int, private val onPick: (Int) -> Boolean) : View(ctx) {
    private var aktif = aktif
    private var pos = aktif.toFloat()
    private val cat = Paint(Paint.ANTI_ALIAS_FLAG)
    private val huruf = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { typeface = Typeface.DEFAULT_BOLD; textSize = ctx.dp(11f); textAlign = Paint.Align.CENTER }
    private val gOn = GambarIkon.cat(ctx, Tema.aksen, 2f)
    private val gOff = GambarIkon.cat(ctx, Tema.teks2, 1.9f)
    private val rect = RectF()
    private val anim = ValueAnimator()
    private val tinggiBar = ctx.dp(68f)
    private val sisi = ctx.dp(3f)

    override fun onMeasure(wm: Int, hm: Int) = setMeasuredDimension(MeasureSpec.getSize(wm), (tinggiBar + ctx().dp(18f)).toInt())
    private fun ctx() = context

    fun pilih(i: Int) {
        if (i == aktif) return
        val dari = pos; aktif = i
        anim.cancel(); anim.setFloatValues(dari, i.toFloat()); anim.duration = 260; anim.interpolator = DecelerateInterpolator()
        anim.removeAllUpdateListeners(); anim.addUpdateListener { pos = it.animatedValue as Float; invalidate() }; anim.start()
    }

    override fun onDraw(c: Canvas) {
        val w = width.toFloat()
        val kiri = sisi; val kanan = w - sisi; val atas = ctx().dp(2f); val bawah = atas + tinggiBar
        val rr = tinggiBar / 2f
        cat.style = Paint.Style.FILL; cat.shader = null
        for (i in 6 downTo 1) {
            cat.color = Color.argb(10, 30, 80, 170)
            c.drawRoundRect(kiri + ctx().dp(2f), atas + ctx().dp(1.6f * i), kanan - ctx().dp(2f), bawah + ctx().dp(1.6f * i), rr, rr, cat)
        }
        rect.set(kiri, atas, kanan, bawah)
        cat.color = Color.argb(247, 255, 255, 255); c.drawRoundRect(rect, rr, rr, cat)
        cat.style = Paint.Style.STROKE; cat.strokeWidth = ctx().dp(1f); cat.color = Tema.tepiRedup; c.drawRoundRect(rect, rr, rr, cat)
        val iw = (kanan - kiri) / item.size
        // Penanda terpilih.
        cat.style = Paint.Style.FILL
        rect.set(kiri + pos * iw + ctx().dp(6f), atas + ctx().dp(7f), kiri + (pos + 1) * iw - ctx().dp(6f), bawah - ctx().dp(7f))
        cat.color = Tema.alpha(Tema.aksen, 0.12f); c.drawRoundRect(rect, rect.height() / 2f, rect.height() / 2f, cat)
        for (i in item.indices) {
            val on = abs(pos - i) < 0.5f
            val cx = kiri + iw * i + iw / 2f
            GambarIkon.gambar(c, item[i].first, cx, atas + ctx().dp(26f), ctx().dp(22f), if (on) gOn else gOff)
            huruf.color = if (on) Tema.aksen else Tema.teks2
            val t = TextUtils.ellipsize(item[i].second, huruf, iw - ctx().dp(12f), TextUtils.TruncateAt.END).toString()
            c.drawText(t, cx, atas + ctx().dp(55f), huruf)
        }
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> return true
            MotionEvent.ACTION_UP -> {
                val iw = (width - 2 * sisi) / item.size
                val i = ((e.x - sisi) / iw).toInt().coerceIn(0, item.size - 1)
                performHapticFeedback(android.view.HapticFeedbackConstants.CLOCK_TICK)
                if (onPick(i)) pilih(i)
                return true
            }
        }
        return true
    }
}

/** Penunjuk langkah (Nomor, Kode, Selesai). */
class KLangkah(ctx: Context, private val aktif: Int) : View(ctx) {
    private val nama = listOf("Nomor", "Kode", "Selesai")
    private val tp = TextPaint(Paint.ANTI_ALIAS_FLAG).apply { typeface = Typeface.DEFAULT_BOLD; textSize = ctx.dp(12f) }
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
