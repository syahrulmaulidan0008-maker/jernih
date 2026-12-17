package id.jernih

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.view.GestureDetector
import android.view.MotionEvent
import android.view.View
import android.view.ViewOutlineProvider
import android.view.ScaleGestureDetector
import kotlin.math.abs
import kotlin.math.max

/** Membandingkan dua gambar dengan garis geser. Bisa di-zoom sampai 16x untuk memeriksa detail. */
class ZoomCompareView(ctx: Context) : View(ctx) {
    private var sebelum: Bitmap? = null
    private var sesudah: Bitmap? = null
    private var zoom = 1f
    private var tx = 0f
    private var ty = 0f
    private var bagi = 0.5f
    private var geserGaris = false
    var onZoom: ((Float) -> Unit)? = null

    private val dens = ctx.resources.displayMetrics.density
    private fun dp(v: Float) = v * dens
    private val cat = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
    private val garis = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; strokeWidth = dp(2f) }
    private val bayang = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(70, 0, 0, 0) }
    private val kapsul = Paint(Paint.ANTI_ALIAS_FLAG)
    private val huruf = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = dp(12f); typeface = Typeface.DEFAULT_BOLD }
    private val rect = RectF()

    init {
        background = GradientDrawable().apply { setColor(Color.parseColor("#0B1220")); cornerRadius = dp(28f) }
        outlineProvider = ViewOutlineProvider.BACKGROUND
        clipToOutline = true
    }

    private val skalaDet = ScaleGestureDetector(ctx, object : ScaleGestureDetector.SimpleOnScaleGestureListener() {
        override fun onScale(d: ScaleGestureDetector): Boolean { zoomDi(d.scaleFactor, d.focusX, d.focusY); return true }
    })
    private val gerakDet = GestureDetector(ctx, object : GestureDetector.SimpleOnGestureListener() {
        override fun onDoubleTap(e: MotionEvent): Boolean {
            if (zoom > 1.5f) reset() else zoomDi(4f / zoom, e.x, e.y)
            return true
        }
        override fun onScroll(a: MotionEvent?, b: MotionEvent, dx: Float, dy: Float): Boolean {
            if (geserGaris || b.pointerCount > 1 || zoom <= 1f) return false
            tx -= dx; ty -= dy; batasi(); invalidate()
            return true
        }
    })

    fun set(b: Bitmap, a: Bitmap?) {
        sebelum = b; sesudah = a
        batasi(); invalidate()
    }

    fun reset() { zoom = 1f; tx = 0f; ty = 0f; invalidate(); onZoom?.invoke(zoom) }

    private fun fit(b: Bitmap): FloatArray {
        val vw = width.toFloat(); val vh = height.toFloat()
        val ar = b.width.toFloat() / b.height
        var fw = vw; var fh = fw / ar
        if (fh > vh) { fh = vh; fw = fh * ar }
        return floatArrayOf(fw, fh)
    }

    private fun batasi() {
        val b = sebelum ?: return
        if (width == 0) return
        val f = fit(b)
        val mx = max(0f, (f[0] * zoom - width) / 2f)
        val my = max(0f, (f[1] * zoom - height) / 2f)
        tx = tx.coerceIn(-mx, mx); ty = ty.coerceIn(-my, my)
    }

    private fun zoomDi(faktor: Float, fx: Float, fy: Float) {
        val baru = (zoom * faktor).coerceIn(1f, 16f)
        val cx = width / 2f; val cy = height / 2f
        val r = baru / zoom
        tx = fx - cx - (fx - cx - tx) * r
        ty = fy - cy - (fy - cy - ty) * r
        zoom = baru
        batasi(); invalidate(); onZoom?.invoke(zoom)
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                geserGaris = sesudah != null && abs(e.x - bagi * width) < dp(40f)
                if (geserGaris || zoom > 1f) parent?.requestDisallowInterceptTouchEvent(true)
            }
            MotionEvent.ACTION_POINTER_DOWN -> parent?.requestDisallowInterceptTouchEvent(true)
            MotionEvent.ACTION_MOVE -> if (geserGaris && e.pointerCount == 1) {
                bagi = (e.x / width).coerceIn(0.02f, 0.98f); invalidate()
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> geserGaris = false
        }
        skalaDet.onTouchEvent(e)
        gerakDet.onTouchEvent(e)
        return true
    }

    override fun onSizeChanged(w: Int, h: Int, ow: Int, oh: Int) { batasi() }

    override fun onDraw(c: Canvas) {
        val b = sebelum ?: return
        val vw = width.toFloat(); val vh = height.toFloat()
        val f = fit(b)
        val dw = f[0] * zoom; val dh = f[1] * zoom
        val l = vw / 2f - dw / 2f + tx
        val t = vh / 2f - dh / 2f + ty
        rect.set(l, t, l + dw, t + dh)
        val a = sesudah
        if (a == null) {
            c.drawBitmap(b, null, rect, cat)
            return
        }
        val sx = vw * bagi
        c.save(); c.clipRect(0f, 0f, sx, vh); c.drawBitmap(b, null, rect, cat); c.restore()
        c.save(); c.clipRect(sx, 0f, vw, vh); c.drawBitmap(a, null, rect, cat); c.restore()
        c.drawLine(sx, 0f, sx, vh, garis)
        c.drawCircle(sx, vh / 2f + dp(1f), dp(19f), bayang)
        c.drawCircle(sx, vh / 2f, dp(18f), garis)
        kapsul.color = Color.parseColor("#E6FFFFFF")
        label(c, "Sebelum", dp(12f), dp(12f), Color.parseColor("#0A2A5E"))
        val w = huruf.measureText("Sesudah")
        kapsul.color = Color.parseColor("#0A47D6")
        label(c, "Sesudah", vw - dp(12f) - w - dp(24f), dp(12f), Color.WHITE)
    }

    private fun label(c: Canvas, s: String, x: Float, y: Float, warna: Int) {
        val w = huruf.measureText(s)
        c.drawRoundRect(x, y, x + w + dp(24f), y + dp(28f), dp(14f), dp(14f), kapsul)
        huruf.color = warna
        c.drawText(s, x + dp(12f), y + dp(19f), huruf)
    }
}
