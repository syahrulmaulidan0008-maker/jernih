package id.jernih

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Shader
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.MotionEvent
import android.view.View
import android.view.ViewOutlineProvider
import android.view.animation.AccelerateDecelerateInterpolator
import android.view.animation.OvershootInterpolator
import kotlin.math.max

class Panah(c: Context, warna: Int) : View(c) {
    private val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = warna; style = Paint.Style.STROKE; strokeWidth = 3f * c.resources.displayMetrics.density
        strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND
    }
    override fun onDraw(cv: Canvas) {
        val w = width.toFloat(); val h = height.toFloat()
        val path = Path()
        path.moveTo(w * 0.58f, h * 0.28f); path.lineTo(w * 0.38f, h * 0.5f); path.lineTo(w * 0.58f, h * 0.72f)
        cv.drawPath(path, p)
    }
}

/** Efek tekan yang lembut: mengecil sedikit saat ditekan lalu memantul kembali. */
fun View.tekan() {
    setOnTouchListener { v, e ->
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> v.animate().scaleX(0.96f).scaleY(0.96f).setDuration(80).start()
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL ->
                v.animate().scaleX(1f).scaleY(1f).setDuration(240).setInterpolator(OvershootInterpolator(2.5f)).start()
        }
        false
    }
}

/** Pantulan kecil saat sebuah pilihan dipilih. */
fun View.pop() {
    animate().scaleX(1.1f).scaleY(1.1f).setDuration(110).withEndAction {
        animate().scaleX(1f).scaleY(1f).setDuration(180).setInterpolator(OvershootInterpolator(3f)).start()
    }.start()
}

/** Contoh sebelum dan sesudah di beranda: garis pembanding bergeser pelan, kiri buram dan kanan tajam. */
class DemoView(ctx: Context) : View(ctx) {
    private var scene: Bitmap? = null
    private var buram: Bitmap? = null
    private var sedang: Bitmap? = null
    private val efekOff = floatArrayOf(0f, 0f, 0f)
    private val efekAnim = arrayOfNulls<ValueAnimator>(3)
    private val ubah = ColorMatrix()
    private val catSesudah = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
    private val catSedang = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
    private var p = 0.3f
    private val dens = ctx.resources.displayMetrics.density
    private fun dp(v: Float) = v * dens
    private val cat = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
    private val garis = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; strokeWidth = dp(2f) }
    private val bayang = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(70, 0, 0, 0) }
    private val kapsul = Paint(Paint.ANTI_ALIAS_FLAG)
    private val huruf = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = dp(11f); typeface = Typeface.DEFAULT_BOLD }
    private val panah = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#0A47D6"); style = Paint.Style.STROKE; strokeWidth = dp(2.2f)
        strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND
    }
    private val anim = ValueAnimator.ofFloat(0.3f, 0.75f).apply {
        duration = 3200; repeatMode = ValueAnimator.REVERSE; repeatCount = ValueAnimator.INFINITE
        interpolator = AccelerateDecelerateInterpolator()
        addUpdateListener { p = it.animatedValue as Float; invalidate() }
    }

    init {
        background = GradientDrawable().apply { setColor(Color.parseColor("#0B1220")); cornerRadius = dp(20f) }
        outlineProvider = ViewOutlineProvider.BACKGROUND
        clipToOutline = true
    }

    override fun onAttachedToWindow() { super.onAttachedToWindow(); anim.start() }
    override fun onDetachedFromWindow() { anim.cancel(); efekAnim.forEach { it?.cancel() }; super.onDetachedFromWindow() }

    /** Menyalakan atau mematikan satu efek (0 penajam, 1 peredam noise, 2 detail halus) pada sisi "Sesudah". */
    fun setEfek(i: Int, on: Boolean) {
        if (i !in 0..2) return
        efekAnim[i]?.cancel()
        val a = ValueAnimator.ofFloat(efekOff[i], if (on) 0f else 1f)
        a.duration = 380; a.interpolator = AccelerateDecelerateInterpolator()
        a.addUpdateListener { efekOff[i] = it.animatedValue as Float; invalidate() }
        efekAnim[i] = a; a.start()
    }

    override fun onSizeChanged(w: Int, h: Int, ow: Int, oh: Int) {
        if (w <= 0 || h <= 0) return
        val b = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        gambar(Canvas(b), w.toFloat(), h.toFloat())
        scene = b
        val kecil = Bitmap.createScaledBitmap(b, max(2, w / 14), max(2, h / 14), true)
        buram = Bitmap.createScaledBitmap(kecil, w, h, true)
        val agak = Bitmap.createScaledBitmap(b, max(2, w / 5), max(2, h / 5), true)
        sedang = Bitmap.createScaledBitmap(agak, w, h, true)
    }

    private fun gambar(c: Canvas, w: Float, h: Float) {
        val sx = w / 330f; val sy = h / 230f
        val langit = Paint().apply {
            shader = LinearGradient(0f, 0f, 0f, h, intArrayOf(Color.parseColor("#F7B267"), Color.parseColor("#F4845F"), Color.parseColor("#6B5B95")), floatArrayOf(0f, 0.55f, 1f), Shader.TileMode.CLAMP)
        }
        c.drawRect(0f, 0f, w, h, langit)
        c.drawCircle(238f * sx, 78f * sy, 26f * sx, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#FFE8B0") })
        fun gunung(pts: FloatArray, warna: String) {
            val path = Path(); path.moveTo(pts[0] * sx, pts[1] * sy)
            var i = 2; while (i < pts.size) { path.lineTo(pts[i] * sx, pts[i + 1] * sy); i += 2 }
            path.close()
            c.drawPath(path, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor(warna) })
        }
        gunung(floatArrayOf(0f, 150f, 70f, 84f, 120f, 130f, 180f, 90f, 250f, 140f, 330f, 100f, 330f, 230f, 0f, 230f), "#22384F")
        gunung(floatArrayOf(0f, 190f, 90f, 150f, 170f, 185f, 250f, 150f, 330f, 178f, 330f, 230f, 0f, 230f), "#0F2233")
        val g = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(128, 255, 232, 176); strokeWidth = sx }
        for (y in floatArrayOf(200f, 208f, 216f)) c.drawLine(20f * sx, y * sy, 310f * sx, y * sy, g)
        gunung(floatArrayOf(40f, 176f, 45f, 152f, 50f, 176f), "#0B1B2A")
        gunung(floatArrayOf(58f, 180f, 64f, 150f, 70f, 180f), "#0B1B2A")
        gunung(floatArrayOf(270f, 172f, 275f, 150f, 280f, 172f), "#0B1B2A")
    }

    private fun label(c: Canvas, s: String, x: Float, y: Float, warna: Int) {
        val w = huruf.measureText(s)
        c.drawRoundRect(x, y, x + w + dp(20f), y + dp(24f), dp(12f), dp(12f), kapsul)
        huruf.color = warna
        c.drawText(s, x + dp(10f), y + dp(16f), huruf)
    }

    override fun onDraw(c: Canvas) {
        val s = scene ?: return
        val b = buram ?: return
        val w = width.toFloat(); val h = height.toFloat()
        val x = w * p
        ubah.setSaturation(1f - 0.2f * efekOff[1])
        val k = 1f - 0.12f * efekOff[2]; val t = (1f - k) * 128f
        ubah.postConcat(ColorMatrix(floatArrayOf(k, 0f, 0f, 0f, t, 0f, k, 0f, 0f, t, 0f, 0f, k, 0f, t, 0f, 0f, 0f, 1f, 0f)))
        catSesudah.colorFilter = ColorMatrixColorFilter(ubah)
        c.drawBitmap(s, 0f, 0f, catSesudah)
        val sd = sedang
        if (sd != null && efekOff[0] > 0.01f) { catSedang.alpha = (255 * efekOff[0]).toInt(); catSedang.colorFilter = catSesudah.colorFilter; c.drawBitmap(sd, 0f, 0f, catSedang) }
        c.save(); c.clipRect(0f, 0f, x, h); c.drawBitmap(b, 0f, 0f, cat); c.restore()
        c.drawLine(x, 0f, x, h, garis)
        c.drawCircle(x, h / 2f + dp(1f), dp(19f), bayang)
        c.drawCircle(x, h / 2f, dp(18f), garis)
        val a = Path(); a.moveTo(x - dp(3f), h / 2f - dp(6f)); a.lineTo(x - dp(9f), h / 2f); a.lineTo(x - dp(3f), h / 2f + dp(6f))
        val z = Path(); z.moveTo(x + dp(3f), h / 2f - dp(6f)); z.lineTo(x + dp(9f), h / 2f); z.lineTo(x + dp(3f), h / 2f + dp(6f))
        c.drawPath(a, panah); c.drawPath(z, panah)
        kapsul.color = Color.parseColor("#E6FFFFFF")
        label(c, "Sebelum", dp(10f), dp(10f), Color.parseColor("#0A2A5E"))
        kapsul.color = Color.parseColor("#0A47D6")
        label(c, "Sesudah", w - dp(10f) - huruf.measureText("Sesudah") - dp(20f), dp(10f), Color.WHITE)
    }
}


/** Lencana centang bundar yang muncul saat sebuah foto atau video dipilih di galeri. */
class Centang(ctx: Context) : View(ctx) {
    private val bulat = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.parseColor("#0A47D6") }
    private val garis = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.WHITE; style = Paint.Style.STROKE; strokeWidth = 2.2f * ctx.resources.displayMetrics.density
        strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND
    }
    override fun onDraw(c: Canvas) {
        val w = width.toFloat(); val h = height.toFloat()
        c.drawCircle(w / 2f, h / 2f, w / 2f, bulat)
        val p = Path()
        p.moveTo(w * 0.28f, h * 0.52f); p.lineTo(w * 0.44f, h * 0.68f); p.lineTo(w * 0.74f, h * 0.34f)
        c.drawPath(p, garis)
    }
}
