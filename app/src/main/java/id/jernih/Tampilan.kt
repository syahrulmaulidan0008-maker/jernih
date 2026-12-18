package id.jernih

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.view.MotionEvent
import android.view.View
import android.view.animation.OvershootInterpolator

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

/** Lencana centang bundar yang muncul saat sebuah foto atau video dipilih di galeri. */
class Centang(ctx: Context) : View(ctx) {
    private val bulat = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Tema.aksen }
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
