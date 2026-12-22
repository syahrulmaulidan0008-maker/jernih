package id.jernih

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.SweepGradient
import android.graphics.Matrix
import android.graphics.Typeface
import android.text.TextUtils
import android.view.View
import android.view.animation.DecelerateInterpolator
import android.view.animation.LinearInterpolator
import kotlin.math.max
import kotlin.math.min

/** Kartu loading: video yang sedang diolah dengan cincin kemajuan, kilau bergerak, dan keterangan. */
class KProsesFps(ctx: Context) : View(ctx) {
    private val kepadatan = resources.displayMetrics.density
    private val cat = Paint(Paint.ANTI_ALIAS_FLAG)
    private val teksCat = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE; typeface = Typeface.DEFAULT_BOLD; textAlign = Paint.Align.CENTER }
    private val rect = RectF()
    private val klip = Path()
    private val matriks = Matrix()
    private var gambar: Bitmap? = null
    private var persen = 0f
    private var persenTampil = 0f
    private var teks = ""
    private var label = ""
    private var fase = 0f

    /** Tampilan ringkas (untuk daftar galeri): cincin lebih kecil. */
    var ringkas = false

    private val anim = ValueAnimator.ofFloat(0f, 1f).apply {
        duration = 1700
        repeatCount = ValueAnimator.INFINITE
        interpolator = LinearInterpolator()
        addUpdateListener {
            fase = it.animatedValue as Float
            persenTampil += (persen - persenTampil) * 0.2f
            invalidate()
        }
    }

    private fun dp(v: Float) = v * kepadatan

    fun set(thumb: Bitmap?, p: Float, keterangan: String, judul: String) {
        gambar = thumb
        persen = p.coerceIn(0f, 1f)
        teks = keterangan
        label = judul
        invalidate()
    }

    override fun onAttachedToWindow() { super.onAttachedToWindow(); anim.start() }
    override fun onDetachedFromWindow() { anim.cancel(); super.onDetachedFromWindow() }

    override fun onDraw(c: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return
        val r = dp(24f)
        rect.set(0f, 0f, w, h)
        klip.reset()
        klip.addRoundRect(rect, r, r, Path.Direction.CW)
        c.save()
        c.clipPath(klip)

        // Latar: bingkai video (dipotong memenuhi kartu) atau gradien bila belum ada.
        val b = gambar
        if (b != null) {
            val skala = max(w / b.width, h / b.height)
            matriks.reset()
            matriks.postScale(skala, skala)
            matriks.postTranslate((w - b.width * skala) / 2f, (h - b.height * skala) / 2f)
            cat.reset(); cat.isAntiAlias = true; cat.isFilterBitmap = true
            c.drawBitmap(b, matriks, cat)
        } else {
            cat.reset(); cat.isAntiAlias = true
            cat.shader = LinearGradient(0f, 0f, w, h, Tema.aksen, Tema.sian, Shader.TileMode.CLAMP)
            c.drawRect(rect, cat)
            cat.shader = null
        }
        // Gelapkan supaya cincin dan teks terbaca.
        cat.reset(); cat.isAntiAlias = true
        cat.shader = LinearGradient(0f, 0f, 0f, h, Color.argb(110, 6, 16, 40), Color.argb(190, 6, 16, 40), Shader.TileMode.CLAMP)
        c.drawRect(rect, cat)
        cat.shader = null

        // Kilau diagonal yang bergerak.
        val lebarKilau = w * 0.38f
        val x = -lebarKilau + (w + lebarKilau * 2f) * fase
        c.save()
        c.rotate(-16f, w / 2f, h / 2f)
        cat.shader = LinearGradient(x, 0f, x + lebarKilau, 0f, intArrayOf(0x00FFFFFF, 0x30FFFFFF, 0x00FFFFFF), null, Shader.TileMode.CLAMP)
        c.drawRect(x, -h, x + lebarKilau, h * 2f, cat)
        cat.shader = null
        c.restore()

        // Cincin kemajuan.
        val cx = w / 2f
        val rad = if (ringkas) min(w, h) * 0.2f else min(w, h) * 0.17f
        val cy = if (ringkas) h * 0.44f else h * 0.42f
        val tebal = rad * 0.24f
        cat.reset(); cat.isAntiAlias = true
        cat.style = Paint.Style.STROKE; cat.strokeWidth = tebal; cat.strokeCap = Paint.Cap.ROUND
        cat.color = Color.argb(70, 255, 255, 255)
        c.drawCircle(cx, cy, rad, cat)
        rect.set(cx - rad, cy - rad, cx + rad, cy + rad)
        val tanpaKemajuan = persenTampil < 0.005f
        cat.shader = SweepGradient(cx, cy, intArrayOf(Tema.aksenTerang, Tema.sian, Tema.aksenTerang), null).also {
            matriks.reset(); matriks.postRotate(if (tanpaKemajuan) fase * 360f - 90f else -90f, cx, cy); it.setLocalMatrix(matriks)
        }
        if (tanpaKemajuan) c.drawArc(rect, fase * 360f - 90f, 100f, false, cat)
        else c.drawArc(rect, -90f, 360f * persenTampil, false, cat)
        cat.shader = null

        // Persen di tengah cincin.
        teksCat.textSize = rad * 0.62f
        c.drawText("${(persenTampil * 100f).toInt()}%", cx, cy + teksCat.textSize * 0.35f, teksCat)

        // Label atas (titik berdenyut) dan keterangan bawah.
        val pad = dp(14f)
        val denyut = 0.55f + 0.45f * Math.sin(fase * 2.0 * Math.PI).toFloat()
        cat.reset(); cat.isAntiAlias = true
        cat.style = Paint.Style.FILL
        cat.color = Color.argb((255 * denyut).toInt(), 255, 255, 255)
        c.drawCircle(pad + dp(4f), pad + dp(9f), dp(4f), cat)
        teksCat.textAlign = Paint.Align.LEFT
        teksCat.textSize = dp(12.5f)
        val judul = TextUtils.ellipsize(label, android.text.TextPaint(teksCat), w - pad * 2 - dp(16f), TextUtils.TruncateAt.END).toString()
        c.drawText(judul, pad + dp(14f), pad + dp(13.5f), teksCat)

        teksCat.textAlign = Paint.Align.CENTER
        teksCat.typeface = Typeface.DEFAULT
        teksCat.textSize = dp(12.5f)
        val ket = TextUtils.ellipsize(teks, android.text.TextPaint(teksCat), w - pad * 2, TextUtils.TruncateAt.END).toString()
        c.drawText(ket, cx, h - pad - dp(2f), teksCat)
        teksCat.typeface = Typeface.DEFAULT_BOLD
        c.restore()
    }
}

/**
 * Simulasi rasio: menggambar hasil akhir (isi atau pas) di dalam bingkai berukuran sesuai rasio pilihan,
 * dengan transisi halus saat rasio diganti. Geometri sama persis dengan yang dipakai shader.
 */
class KRasioSim(ctx: Context) : View(ctx) {
    private val kepadatan = resources.displayMetrics.density
    private val cat = Paint(Paint.ANTI_ALIAS_FLAG)
    private val rect = RectF()
    private val tujuanRect = RectF()
    private val sumberRect = Rect()
    private val klip = Path()
    private var gambar: Bitmap? = null
    private var ws = 9
    private var hs = 16
    private var isi = true
    private var label = ""
    private var aspek = 9f / 16f
    private var aspekAwal = aspek
    private var aspekAkhir = aspek
    private var sudahAda = false

    private val anim = ValueAnimator.ofFloat(0f, 1f).apply {
        duration = 240
        interpolator = DecelerateInterpolator()
        addUpdateListener { aspek = aspekAwal + (aspekAkhir - aspekAwal) * (it.animatedValue as Float); invalidate() }
    }

    private fun dp(v: Float) = v * kepadatan

    /** [wo] dan [ho] adalah ukuran keluaran; [ws] dan [hs] ukuran tegak sumber. */
    fun set(thumb: Bitmap?, sumberW: Int, sumberH: Int, wo: Int, ho: Int, isiMode: Boolean, keterangan: String) {
        gambar = thumb
        if (sumberW > 0 && sumberH > 0) { ws = sumberW; hs = sumberH }
        isi = isiMode
        label = keterangan
        val baru = wo.toFloat() / max(1, ho)
        if (!sudahAda) {
            aspek = baru; aspekAwal = baru; aspekAkhir = baru; sudahAda = true
        } else if (kotlin.math.abs(baru - aspekAkhir) > 1e-4f) {
            anim.cancel()
            aspekAwal = aspek; aspekAkhir = baru
            anim.start()
        }
        invalidate()
    }

    override fun onDetachedFromWindow() { anim.cancel(); super.onDetachedFromWindow() }

    override fun onDraw(c: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return
        val pad = dp(12f)
        val tinggiLabel = dp(26f)
        val kotakW = w - pad * 2
        val kotakH = h - pad * 2 - tinggiLabel
        val rasioKotak = kotakW / kotakH
        val fw: Float
        val fh: Float
        if (aspek > rasioKotak) { fw = kotakW; fh = kotakW / aspek } else { fh = kotakH; fw = kotakH * aspek }
        val kiri = (w - fw) / 2f
        val atas = pad + (kotakH - fh) / 2f
        rect.set(kiri, atas, kiri + fw, atas + fh)
        val r = dp(14f)

        // Bayangan lembut.
        for (i in 3 downTo 1) {
            cat.reset(); cat.isAntiAlias = true
            cat.color = Color.argb(14, 20, 38, 79)
            val e = dp(3f) * i
            tujuanRect.set(rect.left - e, rect.top - e + dp(3f), rect.right + e, rect.bottom + e + dp(3f))
            c.drawRoundRect(tujuanRect, r + e, r + e, cat)
        }
        klip.reset(); klip.addRoundRect(rect, r, r, Path.Direction.CW)
        c.save()
        c.clipPath(klip)
        cat.reset(); cat.isAntiAlias = true
        cat.color = Color.BLACK
        c.drawRect(rect, cat)

        val b = gambar
        val j = NaikFpsRumus.jendela(isi, ws, hs, (aspek * 1000f).toInt().coerceAtLeast(1), 1000)
        tujuanRect.set(rect.left + j[0] * fw, rect.top + j[2] * fh, rect.left + j[1] * fw, rect.top + j[3] * fh)
        if (b != null) {
            sumberRect.set((j[4] * b.width).toInt(), (j[6] * b.height).toInt(), (j[5] * b.width).toInt().coerceAtLeast(1), (j[7] * b.height).toInt().coerceAtLeast(1))
            cat.reset(); cat.isAntiAlias = true; cat.isFilterBitmap = true
            c.drawBitmap(b, sumberRect, tujuanRect, cat)
        } else {
            cat.reset(); cat.isAntiAlias = true
            cat.shader = LinearGradient(tujuanRect.left, tujuanRect.top, tujuanRect.right, tujuanRect.bottom, Tema.aksenTerang, Tema.sian, Shader.TileMode.CLAMP)
            c.drawRect(tujuanRect, cat)
            cat.shader = null
            cat.color = Color.argb(60, 255, 255, 255)
            cat.style = Paint.Style.STROKE; cat.strokeWidth = dp(1f)
            for (k in 1..3) {
                c.drawLine(tujuanRect.left + tujuanRect.width() * k / 4f, tujuanRect.top, tujuanRect.left + tujuanRect.width() * k / 4f, tujuanRect.bottom, cat)
                c.drawLine(tujuanRect.left, tujuanRect.top + tujuanRect.height() * k / 4f, tujuanRect.right, tujuanRect.top + tujuanRect.height() * k / 4f, cat)
            }
        }
        c.restore()
        cat.reset(); cat.isAntiAlias = true
        cat.style = Paint.Style.STROKE; cat.strokeWidth = dp(1.5f); cat.color = Color.argb(70, 36, 107, 253)
        c.drawRoundRect(rect, r, r, cat)

        cat.reset(); cat.isAntiAlias = true
        cat.color = Tema.teks2; cat.textSize = dp(12.5f); cat.textAlign = Paint.Align.CENTER
        val ket = TextUtils.ellipsize(if (b == null) "Pilih video untuk melihat simulasinya. $label" else label,
            android.text.TextPaint(cat), w - pad * 2, TextUtils.TruncateAt.END).toString()
        c.drawText(ket, w / 2f, h - dp(9f), cat)
    }
}
