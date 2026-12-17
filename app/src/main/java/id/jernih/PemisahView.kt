package id.jernih

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Typeface
import android.view.MotionEvent
import android.view.View
import kotlin.math.abs

/** Lapisan di atas video: pegangan garis sebelum/sesudah, label, dan tanda putar saat berhenti. */
class PemisahView(ctx: Context, private val efek: JernihEffect) : View(ctx) {
    var memutar = false
    var onTap: (() -> Unit)? = null
    var onGeser: (() -> Unit)? = null
    private val dens = ctx.resources.displayMetrics.density
    private fun dp(v: Float) = v * dens
    private val putih = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
    private val bayang = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(70, 0, 0, 0) }
    private val panah = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.parseColor("#0A47D6"); style = Paint.Style.STROKE; strokeWidth = dp(2.4f)
        strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND
    }
    private val kapsul = Paint(Paint.ANTI_ALIAS_FLAG)
    private val huruf = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = dp(12f); typeface = Typeface.DEFAULT_BOLD }
    private var geser = false
    private var bergerak = false
    private var awalX = 0f

    override fun onDraw(c: Canvas) {
        val w = width.toFloat(); val h = height.toFloat()
        val sp = efek.split
        if (sp >= 0f) {
            val x = sp * w
            c.drawCircle(x, h / 2f + dp(1f), dp(19f), bayang)
            c.drawCircle(x, h / 2f, dp(18f), putih)
            val a = Path(); a.moveTo(x - dp(3f), h / 2f - dp(6f)); a.lineTo(x - dp(9f), h / 2f); a.lineTo(x - dp(3f), h / 2f + dp(6f))
            val b = Path(); b.moveTo(x + dp(3f), h / 2f - dp(6f)); b.lineTo(x + dp(9f), h / 2f); b.lineTo(x + dp(3f), h / 2f + dp(6f))
            c.drawPath(a, panah); c.drawPath(b, panah)
            kapsul.color = Color.parseColor("#E6FFFFFF")
            tulis(c, "Sebelum", dp(10f), dp(10f), Color.parseColor("#0A2A5E"))
            kapsul.color = Color.parseColor("#0A47D6")
            tulis(c, "Sesudah", w - dp(10f) - huruf.measureText("Sesudah") - dp(24f), dp(10f), Color.WHITE)
        }
        if (!memutar) {
            kapsul.color = Color.argb(120, 10, 30, 70)
            c.drawCircle(w / 2f, h / 2f - dp(40f), dp(30f), kapsul)
            val t = Path(); t.moveTo(w / 2f - dp(8f), h / 2f - dp(40f) - dp(12f)); t.lineTo(w / 2f + dp(13f), h / 2f - dp(40f)); t.lineTo(w / 2f - dp(8f), h / 2f - dp(40f) + dp(12f)); t.close()
            c.drawPath(t, putih)
        }
    }

    private fun tulis(c: Canvas, s: String, x: Float, y: Float, warna: Int) {
        val w = huruf.measureText(s)
        c.drawRoundRect(x, y, x + w + dp(24f), y + dp(28f), dp(14f), dp(14f), kapsul)
        huruf.color = warna
        c.drawText(s, x + dp(12f), y + dp(19f), huruf)
    }

    override fun onTouchEvent(e: MotionEvent): Boolean {
        when (e.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                parent?.requestDisallowInterceptTouchEvent(true)
                geser = efek.split >= 0f && abs(e.x - efek.split * width) < dp(40f)
                bergerak = false; awalX = e.x
            }
            MotionEvent.ACTION_MOVE -> if (geser) {
                efek.split = (e.x / width).coerceIn(0.02f, 0.98f)
                if (abs(e.x - awalX) > dp(4f)) bergerak = true
                invalidate(); onGeser?.invoke()
            }
            MotionEvent.ACTION_UP -> { if (!geser && !bergerak) onTap?.invoke(); geser = false }
            MotionEvent.ACTION_CANCEL -> geser = false
        }
        return true
    }
}
