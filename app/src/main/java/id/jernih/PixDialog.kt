package id.jernih

import android.app.Dialog
import android.content.Context
import android.content.DialogInterface
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.ColorDrawable
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.view.WindowManager
import android.view.animation.OvershootInterpolator
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView

/**
 * Dialog bergaya Pixora (kartu putih bersudut 28dp, tombol pil) sebagai pengganti AlertDialog bawaan Android
 * yang tampil kaku dengan tombol hijau. API-nya sengaja mirip AlertDialog.Builder.
 */
object PixDialog {
    class Builder(private val ctx: Context) {
        private var judul: CharSequence? = null
        private var pesan: CharSequence? = null
        private var isi: View? = null
        private var pos: Pair<String, ((DialogInterface, Int) -> Unit)?>? = null
        private var neg: Pair<String, ((DialogInterface, Int) -> Unit)?>? = null
        private var net: Pair<String, ((DialogInterface, Int) -> Unit)?>? = null
        private var bahaya = false

        fun setTitle(t: CharSequence) = apply { judul = t }
        fun setMessage(m: CharSequence) = apply { pesan = m }
        fun setView(v: View) = apply { isi = v }
        fun setPositiveButton(t: String, l: ((DialogInterface, Int) -> Unit)?) = apply { pos = t to l }
        fun setNegativeButton(t: String, l: ((DialogInterface, Int) -> Unit)?) = apply { neg = t to l }
        /** Tombol utama bergaya merah untuk aksi yang merusak (hapus). */
        fun setDanger(ya: Boolean = true) = apply { bahaya = ya }
        fun setNeutralButton(t: String, l: ((DialogInterface, Int) -> Unit)?) = apply { net = t to l }

        fun show(): Dialog {
            val dlg = Dialog(ctx)
            dlg.requestWindowFeature(Window.FEATURE_NO_TITLE)
            val d = ctx.resources.displayMetrics.density
            fun dp(v: Float) = (v * d).toInt()
            val kartu = LinearLayout(ctx).apply {
                orientation = LinearLayout.VERTICAL
                background = KacaDrawable(ctx, 28f, Color.WHITE, 0, true)
                setPadding(dp(24f), dp(24f), dp(24f), dp(22f))
            }
            judul?.let {
                kartu.addView(TextView(ctx).apply { text = it; textSize = 20f; typeface = Typeface.DEFAULT_BOLD; setTextColor(Tema.teks) }, lpm(-1, -2))
            }
            pesan?.let {
                kartu.addView(TextView(ctx).apply { text = it; textSize = 15f; setTextColor(Tema.teks2); setLineSpacing(0f, 1.15f); setPadding(0, dp(10f), 0, 0) }, lpm(-1, -2))
            }
            isi?.let { v ->
                (v.parent as? ViewGroup)?.removeView(v)
                kartu.addView(BatasTinggi(ctx, (ctx.resources.displayMetrics.heightPixels * 0.5f).toInt()).apply { addView(v) }, lpm(-1, -2).apply { topMargin = dp(14f) })
            }
            val baris = LinearLayout(ctx)
            fun tombol(par: Pair<String, ((DialogInterface, Int) -> Unit)?>, gaya: Gaya, which: Int): KButton =
                KButton(ctx, gaya).apply { text = par.first; setOnClickListener { dlg.dismiss(); par.second?.invoke(dlg, which) } }
            val kiri = neg; val kanan = pos
            if (kiri != null) baris.addView(tombol(kiri, Gaya.KACA, DialogInterface.BUTTON_NEGATIVE), lpm(0, dp(56f)).apply { weight = 1f; rightMargin = dp(8f) })
            if (kanan != null) baris.addView(tombol(kanan, if (bahaya) Gaya.BAHAYA else Gaya.UTAMA, DialogInterface.BUTTON_POSITIVE), lpm(0, dp(56f)).apply { weight = 1f })
            if (kiri != null || kanan != null) kartu.addView(baris, lpm(-1, dp(56f)).apply { topMargin = dp(18f) })
            net?.let { kartu.addView(tombol(it, Gaya.HANTU, DialogInterface.BUTTON_NEUTRAL), lpm(-1, dp(52f)).apply { topMargin = dp(4f) }) }
            dlg.setContentView(kartu)
            dlg.window?.apply {
                setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
                setDimAmount(0.38f)
                setLayout((ctx.resources.displayMetrics.widthPixels * 0.90f).toInt(), WindowManager.LayoutParams.WRAP_CONTENT)
                setGravity(Gravity.CENTER)
                setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE)
            }
            kartu.alpha = 0f; kartu.scaleX = 0.92f; kartu.scaleY = 0.92f
            dlg.show()
            kartu.animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(240).setInterpolator(OvershootInterpolator(1.1f)).start()
            return dlg
        }

        private fun lpm(w: Int, h: Int) = LinearLayout.LayoutParams(w, h)
    }

    /** Pembungkus yang membatasi tinggi isi (daftar galat panjang) agar dialog tidak melebihi layar. */
    private class BatasTinggi(ctx: Context, private val maks: Int) : FrameLayout(ctx) {
        override fun onMeasure(w: Int, h: Int) {
            super.onMeasure(w, View.MeasureSpec.makeMeasureSpec(maks, View.MeasureSpec.AT_MOST))
        }
    }
}
