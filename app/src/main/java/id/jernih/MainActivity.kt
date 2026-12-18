package id.jernih

import android.Manifest
import android.animation.Animator
import android.animation.ObjectAnimator
import android.animation.ValueAnimator
import android.app.Activity
import android.app.AlertDialog
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.ColorStateList
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.media.MediaCodecInfo
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator
import android.provider.Settings
import android.text.InputType
import android.text.SpannableString
import android.text.Spanned
import android.text.TextUtils
import android.text.style.ForegroundColorSpan
import android.transition.Fade
import android.transition.TransitionManager
import android.transition.TransitionSet
import android.view.Gravity
import android.view.TextureView
import android.view.View
import android.view.ViewOutlineProvider
import android.view.animation.DecelerateInterpolator
import android.widget.Button
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.GridView
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import androidx.media3.common.Effect
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.Player
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.ChannelMixingAudioProcessor
import androidx.media3.common.audio.ChannelMixingMatrix
import androidx.media3.effect.FrameDropEffect
import androidx.media3.effect.Presentation
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.transformer.Composition
import androidx.media3.transformer.DefaultEncoderFactory
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.EditedMediaItemSequence
import androidx.media3.transformer.Effects
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.ProgressHolder
import androidx.media3.transformer.Transformer
import androidx.media3.transformer.VideoEncoderSettings
import java.io.ByteArrayOutputStream
import java.io.File
import kotlin.concurrent.thread
import kotlin.math.max
import kotlin.math.min
import wa.Wa

class MainActivity : Activity(), wa.Events {
    private lateinit var host: FrameLayout
    private lateinit var isi: FrameLayout
    private lateinit var root: LinearLayout
    private lateinit var info: TextView
    private lateinit var panelBox: FrameLayout
    private lateinit var previewBox: FrameLayout
    private val anims = ArrayList<Animator>()
    private val latar = ArrayList<Animator>()
    private val pewaktu = Handler(Looper.getMainLooper())
    private val prefs by lazy { getSharedPreferences("pixora", Context.MODE_PRIVATE) }

    // 0 awal, 1 nomor, 2 kode, 3 beranda, 4 editor, 5 galeri
    private var layar = 0
    private var linked = false
    private var terhubung = false
    private var pillTv: TextView? = null
    private var media: Uri? = null
    private var isVideo = false
    private var out: File? = null
    private var galeriFilter = 0
    private var galeriData: List<ItemGaleri> = emptyList()

    private var orig: Bitmap? = null
    private var prevSrc: Bitmap? = null
    private var prevAfter: Bitmap? = null
    private var videoFrame: Bitmap? = null
    private var atur = Atur(70, 50, 25, 15, 15)
    private var autoAtur = Atur(70, 50, 25, 15, 15)
    private var resIdx = 1
    private var fpsIdx = 0
    private var aiIdx = 0
    private var fpsAsli = 0f
    private var batasIdx = 0
    private var gen = 0
    private var tab = 0
    private var cmp: ZoomCompareView? = null
    private val sbs = arrayOfNulls<SeekBar>(5)

    private var durUs = 0L
    private var tPos = 0L
    private var vW = 0
    private var vH = 0
    private var cmpFile: File? = null
    private var cmpOffsetUs = 0L
    private var cmpDurUs = 0L
    private var cmpBar: SeekBar? = null
    private var sibuk = false
    private var trafo: Transformer? = null
    private var versi = 0
    private var presetIdx = 0
    private var barisPreset: LinearLayout? = null
    private var sbKej: SeekBar? = null
    private var kirimSetelah = false
    private var prosesAktif = false
    private var terlihat = true
    private var player: ExoPlayer? = null
    private var vEfek: JernihEffect? = null
    private var tickVideo: Runnable? = null
    private var volAsli = 100
    private var asliMute = false
    private var faktorBr = 1.0
    private var kirimBox: LinearLayout? = null
    private var pbKirim: android.widget.ProgressBar? = null
    private var pctTv: TextView? = null
    private var drawerOverlay: FrameLayout? = null
    private var ketKirim: TextView? = null

    private val hijau = Color.parseColor("#0A47D6")
    private val hijau2 = Color.parseColor("#1A6DF0")
    private val gelap = Color.parseColor("#0A2A5E")
    private val redup = Color.parseColor("#4A6490")
    private val kaca = Color.parseColor("#B8FFFFFF")
    private val merah = Color.parseColor("#B3261E")
    private val preset = listOf(Atur(70, 50, 25, 15, 15), Atur(45, 30, 45, 8, 10), Atur(95, 70, 15, 30, 0), Atur(55, 50, 65, 25, 18))

    private fun d(v: Int) = (v * resources.displayMetrics.density).toInt()
    private fun lp(w: Int, h: Int, wt: Float = 0f) = LinearLayout.LayoutParams(w, h, wt)
    private fun bg() = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(Color.parseColor("#D6E7FF"), Color.parseColor("#EEF5FF"), Color.parseColor("#F8FBFF"), Color.WHITE))
    private fun bulat(c: Int, r: Int, garis: Int = 0) = GradientDrawable().apply { setColor(c); cornerRadius = d(r).toFloat(); if (garis != 0) setStroke(d(1), garis) }
    private fun gradTombol(r: Int) = GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, intArrayOf(hijau2, hijau)).apply { cornerRadius = d(r).toFloat() }
    private fun efek(a: Atur) = JernihEffect(a.tajam / 100f * 2.0f, a.noise / 100f, a.kontras / 100f * 0.4f, a.warna / 100f * 0.6f, a.detail / 100f * 1.3f)

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        host = FrameLayout(this).apply { background = bg() }
        setContentView(host)
        blobs()
        isi = FrameLayout(this).apply { fitsSystemWindows = true }
        host.addView(isi, FrameLayout.LayoutParams(-1, -1))
        if (prefs.getBoolean("tertaut", false)) { linked = true; home() } else splash()
        pewaktu.postDelayed({ if (!linked && layar == 0) connectScreen() }, 12000)
        thread { safe { Wa.start(filesDir.absolutePath, this) } }
    }

    override fun onResume() {
        super.onResume()
        Kirim.pendengar = { runOnUiThread { tampilProgres() } }
        tampilProgres()
        if (prefs.getBoolean("tertaut", false)) thread { try { Wa.pastikan() } catch (e: Throwable) {} }
    }

    override fun onDestroy() {
        Kirim.pendengar = null
        batalEkspor()
        player?.release(); player = null
        anims.forEach { it.cancel() }; latar.forEach { it.cancel() }
        super.onDestroy()
    }

    override fun onStart() { super.onStart(); terlihat = true }

    override fun onStop() { terlihat = false; player?.pause(); super.onStop() }

    override fun onBackPressed() {
        if (drawerOverlay != null) { tutupDrawer(); return }
        when (layar) {
            4 -> kembali()
            5 -> home()
            2 -> { hentiLayanan(); connectScreen() }
            else -> super.onBackPressed()
        }
    }

    private fun safe(f: () -> Unit) = try { f() } catch (e: Throwable) { note(e.message ?: "Gagal") }

    private fun mulaiLayanan() {
        try {
            val i = Intent(this, KoneksiService::class.java)
            if (Build.VERSION.SDK_INT >= 26) startForegroundService(i) else startService(i)
        } catch (e: Throwable) {}
    }

    private fun hentiLayanan() { try { stopService(Intent(this, KoneksiService::class.java)) } catch (e: Throwable) {} }

    // ---------- animasi dan komponen ----------
    private fun loop(v: View, prop: android.util.Property<View, Float>, a: Float, b: Float, dur: Long, delay: Long = 0, simpan: ArrayList<Animator> = anims) {
        val o = ObjectAnimator.ofFloat(v, prop, a, b)
        o.duration = dur; o.startDelay = delay
        o.repeatCount = ValueAnimator.INFINITE; o.repeatMode = ValueAnimator.REVERSE
        o.interpolator = android.view.animation.AccelerateDecelerateInterpolator()
        o.start(); simpan.add(o)
    }

    private fun blobs() {
        val lapis = FrameLayout(this)
        fun satu(warna: String, ukuran: Int, x: Int, y: Int, dx: Int, dy: Int, dur: Long) {
            val v = View(this)
            v.background = GradientDrawable().apply {
                shape = GradientDrawable.OVAL
                gradientType = GradientDrawable.RADIAL_GRADIENT
                gradientRadius = d(ukuran) / 2f
                setColors(intArrayOf(Color.parseColor(warna), Color.TRANSPARENT))
            }
            val p = FrameLayout.LayoutParams(d(ukuran), d(ukuran)); p.leftMargin = d(x); p.topMargin = d(y)
            lapis.addView(v, p)
            loop(v, View.TRANSLATION_X, 0f, d(dx).toFloat(), dur, 0, latar)
            loop(v, View.TRANSLATION_Y, 0f, d(dy).toFloat(), dur + 2000, 0, latar)
        }
        satu("#B39CC4FF", 340, 100, -100, -40, 30, 9000)
        satu("#992F86F7", 280, -60, 160, 120, 70, 12000)
        satu("#99C9DFFF", 320, -120, 560, 40, -30, 13000)
        host.addView(lapis, FrameLayout.LayoutParams(-1, -1))
    }

    private fun masuk(vs: List<View>) {
        vs.forEachIndexed { i, v ->
            v.alpha = 0f; v.translationY = d(18).toFloat()
            v.animate().alpha(1f).translationY(0f).setStartDelay(i * 90L).setDuration(520).setInterpolator(DecelerateInterpolator()).start()
        }
    }

    private fun logo(ukuran: Int): FrameLayout {
        val f = FrameLayout(this)
        f.clipChildren = false
        val ring = View(this)
        ring.background = GradientDrawable().apply { setColor(Color.TRANSPARENT); cornerRadius = d(ukuran / 3).toFloat(); setStroke(d(2), Color.parseColor("#8C1A6DF0")) }
        f.addView(ring, FrameLayout.LayoutParams(d(ukuran), d(ukuran)))
        f.addView(ImageView(this).apply { setImageResource(R.drawable.logo); scaleType = ImageView.ScaleType.FIT_CENTER }, FrameLayout.LayoutParams(d(ukuran), d(ukuran)))
        for (a in listOf(ObjectAnimator.ofFloat(ring, View.SCALE_X, 0.9f, 1.5f), ObjectAnimator.ofFloat(ring, View.SCALE_Y, 0.9f, 1.5f), ObjectAnimator.ofFloat(ring, View.ALPHA, 0.9f, 0f))) {
            a.duration = 2400; a.repeatCount = ValueAnimator.INFINITE; a.interpolator = DecelerateInterpolator(); a.start(); anims.add(a)
        }
        loop(f, View.TRANSLATION_Y, -d(3).toFloat(), d(3).toFloat(), 1600)
        return f
    }

    // ---------- kerangka layar ----------
    private fun screen(title: String?, scroll: Boolean = true, withInfo: Boolean = true, back: Boolean = false, aksiKembali: () -> Unit = { kembali() }) {
        TransitionManager.beginDelayedTransition(isi, TransitionSet().addTransition(Fade()).setDuration(220))
        anims.forEach { it.cancel() }; anims.clear()
        isi.removeAllViews()
        cmp = null; cmpBar = null; pillTv = null
        for (i in sbs.indices) sbs[i] = null
        sbKej = null; barisPreset = null
        root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_HORIZONTAL
            clipChildren = false
            setPadding(d(18), d(12), d(18), d(12))
        }
        if (scroll) isi.addView(ScrollView(this).apply { isFillViewport = true; clipChildren = false; addView(root) }, FrameLayout.LayoutParams(-1, -1))
        else isi.addView(root, FrameLayout.LayoutParams(-1, -1))
        if (title != null) {
            val bar = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
            if (back) {
                val tb = FrameLayout(this).apply {
                    background = GradientDrawable().apply { shape = GradientDrawable.OVAL; setColor(Color.WHITE) }
                    elevation = d(3).toFloat(); isClickable = true
                    setOnClickListener { aksiKembali() }
                    addView(Panah(this@MainActivity, hijau), FrameLayout.LayoutParams(-1, -1))
                    tekan()
                }
                bar.addView(tb, lp(d(44), d(44)).apply { rightMargin = d(12) })
            }
            bar.addView(TextView(this).apply { text = title; textSize = 22f; setTextColor(gelap); typeface = Typeface.DEFAULT_BOLD })
            root.addView(bar, lp(-1, -2))
        }
        if (withInfo) info = text("", 14f, redup)
    }

    private fun text(s: String, size: Float, color: Int = gelap, parent: LinearLayout = root) = TextView(this).apply {
        text = s; textSize = size; setTextColor(color); gravity = Gravity.CENTER
        setPadding(0, d(6), 0, d(6)); parent.addView(this, lp(-1, -2))
    }

    private fun kartu(): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        background = bulat(kaca, 26, Color.WHITE)
        elevation = d(4).toFloat()
        setPadding(d(18), d(14), d(18), d(18))
        root.addView(this, lp(-1, -2).apply { topMargin = d(12) })
    }

    private fun button(s: String, utama: Boolean = true, parent: LinearLayout = root, bobot: Float = 0f, f: () -> Unit) = Button(this).apply {
        text = s; isAllCaps = false; textSize = 15f; stateListAnimator = null; maxLines = 1
        setTextColor(if (utama) Color.WHITE else hijau)
        background = if (utama) gradTombol(28) else bulat(Color.parseColor("#E6FFFFFF"), 28, Color.WHITE)
        elevation = d(3).toFloat()
        setOnClickListener { f() }
        tekan()
        val l = if (bobot > 0f) lp(0, d(52), bobot).apply { marginStart = d(4); marginEnd = d(4) } else lp(-1, d(56))
        l.topMargin = d(10)
        parent.addView(this, l)
    }

    private fun chips(nama: List<String>, pilih: Int, parent: LinearLayout = root, f: (Int) -> Unit): LinearLayout {
        val row = LinearLayout(this)
        val semua = mutableListOf<Button>()
        fun warnai(sel: Int) {
            semua.forEachIndexed { i, bt ->
                val on = i == sel
                bt.setTextColor(if (on) Color.WHITE else gelap)
                bt.background = if (on) gradTombol(22) else bulat(Color.parseColor("#D9FFFFFF"), 22, Color.parseColor("#C5D7F2"))
            }
        }
        nama.forEachIndexed { i, n ->
            val bt = Button(this).apply {
                text = n; isAllCaps = false; textSize = 14f; stateListAnimator = null; minWidth = 0; minimumWidth = 0
                setPadding(d(16), 0, d(16), 0)
                setOnClickListener { warnai(i); pop(); f(i) }
                tekan()
            }
            semua.add(bt)
            row.addView(bt, lp(-2, d(42)).apply { rightMargin = d(8) })
        }
        warnai(pilih)
        parent.addView(HorizontalScrollView(this).apply { isHorizontalScrollBarEnabled = false; addView(row) }, lp(-1, -2).apply { topMargin = d(8) })
        return row
    }

    private fun slider(p: LinearLayout, nama: String, awal: Int, maks: Int = 100, fmt: (Int) -> String = { "$it" },
                       onVal: (Int) -> Unit, onStop: () -> Unit = {}): SeekBar {
        val row = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
        val v = TextView(this).apply { text = fmt(awal); setTextColor(redup); textSize = 14f }
        row.addView(TextView(this).apply { text = nama; setTextColor(gelap); textSize = 15f }, lp(0, -2, 1f))
        row.addView(v)
        p.addView(row, lp(-1, -2).apply { topMargin = d(12) })
        val sb = SeekBar(this).apply {
            max = maks; progress = awal
            progressTintList = ColorStateList.valueOf(hijau)
            thumbTintList = ColorStateList.valueOf(hijau)
            progressBackgroundTintList = ColorStateList.valueOf(Color.parseColor("#D3E2F8"))
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(s: SeekBar, pr: Int, user: Boolean) { v.text = fmt(pr); onVal(pr) }
                override fun onStartTrackingTouch(s: SeekBar) {}
                override fun onStopTrackingTouch(s: SeekBar) { onStop() }
            })
        }
        p.addView(sb, lp(-1, -2))
        return sb
    }

    private fun tabBar(nama: List<String>, pilih: Int, f: (Int) -> Unit): FrameLayout {
        val bar = FrameLayout(this).apply { background = bulat(Color.parseColor("#C8FFFFFF"), 26, Color.WHITE); setPadding(d(4), d(4), d(4), d(4)) }
        val ind = View(this).apply { background = bulat(Color.WHITE, 22); elevation = d(3).toFloat() }
        bar.addView(ind, FrameLayout.LayoutParams(1, d(44)))
        val row = LinearLayout(this)
        val btns = nama.map { n ->
            Button(this).apply { text = n; isAllCaps = false; textSize = 14f; stateListAnimator = null; background = null; setTextColor(gelap); typeface = Typeface.DEFAULT_BOLD }
        }
        var lebar = 0
        var aktif = pilih
        fun geser(i: Int, animasi: Boolean) {
            aktif = i
            val tx = (i * lebar).toFloat()
            if (animasi) ind.animate().translationX(tx).setDuration(240).setInterpolator(DecelerateInterpolator()).start() else ind.translationX = tx
            btns.forEachIndexed { j, b -> b.setTextColor(if (j == i) hijau else gelap) }
        }
        btns.forEachIndexed { i, b ->
            row.addView(b, lp(0, d(44), 1f))
            b.setOnClickListener { geser(i, true); f(i) }
            b.tekan()
        }
        bar.addView(row, FrameLayout.LayoutParams(-1, d(44)))
        bar.addOnLayoutChangeListener { _, l, _, r, _, _, _, _, _ ->
            val w = (r - l - d(8)) / nama.size
            if (w > 0 && w != lebar) {
                lebar = w
                ind.layoutParams = (ind.layoutParams as FrameLayout.LayoutParams).apply { width = w }
                geser(aktif, false)
            }
        }
        return bar
    }

    private fun setAtur(a: Atur) {
        atur = a
        val v = intArrayOf(a.tajam, a.detail, a.noise, a.kontras, a.warna)
        for (i in 0..4) sbs[i]?.progress = v[i]
        sbKej?.progress = ((a.tajam - 25) * 100 / 70).coerceIn(0, 100)
        atur = a
        if (isVideo) sinkronEfek()
    }

    // ---------- awal dan tautkan nomor ----------
    private fun splash() {
        layar = 0
        screen(null, scroll = false, withInfo = false)
        root.gravity = Gravity.CENTER
        root.addView(logo(96), lp(d(96), d(96)))
        text("Pixora", 30f).typeface = Typeface.DEFAULT_BOLD
        info = text("Menyambungkan WhatsApp...", 14f, redup)
    }

    private fun langkah(n: Int): LinearLayout {
        val row = LinearLayout(this).apply { gravity = Gravity.CENTER }
        listOf("Nomor", "Kode", "Selesai").forEachIndexed { i, t ->
            val on = i + 1 <= n
            val item = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
            item.addView(View(this).apply { background = bulat(if (on) hijau2 else Color.parseColor("#C5D7F2"), 4) }, lp(d(if (i + 1 == n) 22 else 8), d(8)))
            item.addView(TextView(this).apply { text = t; textSize = 12f; typeface = Typeface.DEFAULT_BOLD; setTextColor(if (on) hijau else redup); setPadding(d(6), 0, 0, 0) })
            row.addView(item, lp(-2, -2).apply { leftMargin = d(8); rightMargin = d(8) })
        }
        return row
    }

    private fun normalisasi(s: String): String {
        val x = s.filter { it.isDigit() }
        return when {
            x.startsWith("62") -> x
            x.startsWith("0") -> "62" + x.drop(1)
            x.startsWith("8") -> "62$x"
            else -> x
        }
    }

    private fun goyang(v: View) { ObjectAnimator.ofFloat(v, View.TRANSLATION_X, 0f, -d(10).toFloat(), d(10).toFloat(), -d(8).toFloat(), d(8).toFloat(), 0f).setDuration(350).start() }

    private fun connectScreen() {
        layar = 1
        screen(null, scroll = true, withInfo = false)
        root.addView(View(this), lp(1, d(24)))
        val lg = logo(76)
        root.addView(lg, lp(d(76), d(76)))
        val judul = text("Tautkan WhatsApp", 30f).apply { typeface = Typeface.DEFAULT_BOLD; setPadding(0, d(16), 0, d(4)) }
        val sub = text("Cukup nomor WhatsApp-mu. Tidak perlu memindai QR dari HP lain.", 14f, redup)
        val k = kartu()
        text("Nomor WhatsApp", 13f, redup, k).apply { gravity = Gravity.START; typeface = Typeface.DEFAULT_BOLD }
        val baris = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
        baris.addView(TextView(this).apply { text = "+62"; textSize = 16f; typeface = Typeface.DEFAULT_BOLD; setTextColor(gelap); gravity = Gravity.CENTER; background = bulat(Color.WHITE, 20, Color.parseColor("#C5D7F2")) }, lp(d(64), d(54)))
        val et = EditText(this).apply {
            hint = "812 3456 7890"; textSize = 17f; setTextColor(gelap); setHintTextColor(redup); setSingleLine()
            inputType = InputType.TYPE_CLASS_PHONE
            setPadding(d(16), 0, d(16), 0)
            background = bulat(Color.WHITE, 20, Color.parseColor("#C5D7F2"))
        }
        baris.addView(et, lp(0, d(54), 1f).apply { leftMargin = d(10) })
        k.addView(baris, lp(-1, -2).apply { topMargin = d(10) })
        text("Boleh mengetik 0812... juga. Pixora mengubahnya otomatis.", 12f, redup, k).gravity = Gravity.START
        info = text("", 13f, merah)
        root.addView(View(this), lp(1, 0, 1f))
        root.addView(langkah(1), lp(-2, -2).apply { topMargin = d(8) })
        lateinit var tb: Button
        tb = button("Minta kode tautan") {
            val n = normalisasi(et.text.toString())
            if (n.length < 10) { goyang(et); info.setTextColor(merah); info.text = "Nomor terlalu pendek. Periksa lagi nomormu."; return@button }
            if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED)
                requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 21)
            tb.isEnabled = false; tb.text = "Meminta kode..."
            info.setTextColor(redup); info.text = ""
            mulaiLayanan()
            thread {
                try {
                    Wa.start(filesDir.absolutePath, this)
                    val c = Wa.pair(n)
                    runOnUiThread { kodeScreen(n, c) }
                } catch (e: Throwable) {
                    hentiLayanan()
                    runOnUiThread { tb.isEnabled = true; tb.text = "Minta kode tautan"; info.setTextColor(merah); info.text = ramahTaut(e) }
                }
            }
        }
        text("Data tautan hanya disimpan di HP-mu.", 12f, redup)
        masuk(listOf(lg, judul, sub, k))
    }

    private fun ramahTaut(e: Throwable): String {
        val m = (e.message ?: e.toString())
        val l = m.lowercase()
        val isi = when {
            "resolve" in l || "network" in l || "connection" in l || "timeout" in l -> "Tidak ada koneksi internet yang stabil. Coba lagi."
            "phone" in l || "number" in l || "invalid" in l -> "Nomor tidak dikenali WhatsApp. Periksa lagi nomormu."
            else -> "Gagal meminta kode. Coba lagi sebentar lagi."
        }
        return "$isi\nKode: ${m.take(100)}"
    }

    private fun kodeScreen(nomor: String, kode: String) {
        layar = 2
        screen("Masukkan kode", scroll = true, withInfo = false, back = true, aksiKembali = { hentiLayanan(); connectScreen() })
        val kk = kartu()
        text("Kode tautan untuk +$nomor", 13f, redup, kk).typeface = Typeface.DEFAULT_BOLD
        val baris = LinearLayout(this).apply { gravity = Gravity.CENTER; clipChildren = false }
        val huruf = kode.replace("-", "").uppercase()
        huruf.forEachIndexed { i, ch ->
            if (i == 4) baris.addView(View(this).apply { background = bulat(Color.parseColor("#9DB6DE"), 2) }, lp(d(10), d(3)).apply { leftMargin = d(2); rightMargin = d(2) })
            val kotak = TextView(this).apply {
                text = ch.toString(); textSize = 24f; typeface = Typeface.DEFAULT_BOLD; setTextColor(hijau); gravity = Gravity.CENTER
                background = bulat(Color.WHITE, 14, Color.parseColor("#C5D7F2")); elevation = d(2).toFloat()
            }
            baris.addView(kotak, lp(d(36), d(50)).apply { leftMargin = d(3); rightMargin = d(3) })
            loop(kotak, View.TRANSLATION_Y, 0f, -d(3).toFloat(), 1300, i * 110L)
        }
        kk.addView(baris, lp(-1, -2).apply { topMargin = d(14); bottomMargin = d(12) })
        val jalur = FrameLayout(this).apply { background = bulat(Color.parseColor("#D3E2F8"), 3) }
        val isiJalur = View(this).apply { background = gradTombol(3); pivotX = 0f }
        jalur.addView(isiJalur, FrameLayout.LayoutParams(-1, -1))
        kk.addView(jalur, lp(-1, d(6)))
        val cd = ValueAnimator.ofFloat(1f, 0f).apply { duration = 120_000; interpolator = android.view.animation.LinearInterpolator(); addUpdateListener { isiJalur.scaleX = it.animatedValue as Float } }
        cd.start(); anims.add(cd)
        val br = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
        br.addView(TextView(this).apply { text = "Berlaku sebentar. Minta kode baru bila ditolak."; textSize = 12f; setTextColor(redup) }, lp(0, -2, 1f))
        br.addView(Button(this).apply {
            text = "Salin kode"; isAllCaps = false; textSize = 13f; stateListAnimator = null; minWidth = 0; minimumWidth = 0
            setTextColor(hijau); background = bulat(Color.WHITE, 17, Color.parseColor("#C5D7F2")); setPadding(d(14), 0, d(14), 0)
            setOnClickListener {
                (getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).setPrimaryClip(ClipData.newPlainText("kode", huruf))
                Toast.makeText(this@MainActivity, "Kode disalin", Toast.LENGTH_SHORT).show(); getar(longArrayOf(0, 30))
            }
            tekan()
        }, lp(-2, d(34)))
        kk.addView(br, lp(-1, -2).apply { topMargin = d(8) })
        val lk = kartu()
        text("Di HP-mu", 13f, redup, lk).apply { gravity = Gravity.START; typeface = Typeface.DEFAULT_BOLD }
        listOf("Buka WhatsApp, lalu ketuk menu Perangkat tertaut.", "Ketuk Tautkan perangkat, lalu pilih Tautkan dengan nomor telepon.", "Masukkan kode di atas, lalu kembali ke Pixora. Pixora tetap berjalan menunggumu.").forEachIndexed { i, t ->
            val r = LinearLayout(this)
            r.addView(TextView(this).apply { text = "${i + 1}"; textSize = 13f; typeface = Typeface.DEFAULT_BOLD; setTextColor(Color.WHITE); gravity = Gravity.CENTER; background = gradTombol(14) }, lp(d(28), d(28)))
            r.addView(TextView(this).apply { text = t; textSize = 14f; setTextColor(gelap); setPadding(d(12), d(2), 0, 0) }, lp(0, -2, 1f))
            lk.addView(r, lp(-1, -2).apply { topMargin = d(12) })
        }
        val tip = kartu()
        text("HP Xiaomi atau sejenisnya", 13f, redup, tip).apply { gravity = Gravity.START; typeface = Typeface.DEFAULT_BOLD }
        text("Agar tidak terputus saat kamu berpindah ke WhatsApp, buka setelan aplikasi Pixora, lalu atur Hemat baterai ke Tanpa batasan dan aktifkan Mulai otomatis.", 13f, gelap, tip).gravity = Gravity.START
        button("Buka setelan aplikasi", false, tip) {
            try { startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName"))) } catch (e: Throwable) {}
        }
        info = text("", 14f, gelap).apply { setPadding(0, d(16), 0, d(6)) }
        val titik = ValueAnimator.ofInt(0, 4).apply {
            duration = 1400; repeatCount = ValueAnimator.INFINITE
            addUpdateListener { info.text = "Menunggu kamu memasukkan kode" + ".".repeat(it.animatedValue as Int) }
        }
        titik.start(); anims.add(titik)
        root.addView(View(this), lp(1, 0, 1f))
        root.addView(langkah(2), lp(-2, -2).apply { topMargin = d(8) })
        lateinit var ulang: Button
        ulang = button("Minta kode baru", false) {
            ulang.isEnabled = false; ulang.text = "Meminta kode..."
            thread {
                try { val c = Wa.pair(nomor); runOnUiThread { kodeScreen(nomor, c) } }
                catch (e: Throwable) { runOnUiThread { ulang.isEnabled = true; ulang.text = "Minta kode baru"; titik.cancel(); info.setTextColor(merah); info.text = ramahTaut(e) } }
            }
        }
        masuk(listOf(kk, lk, tip))
    }

    // ---------- beranda ----------
    private fun updatePill() {
        pillTv?.text = if (terhubung) "WhatsApp terhubung" else "Menyambungkan..."
    }

    private fun home() {
        if (!linked) { connectScreen(); return }
        layar = 3
        screen(null, scroll = true, withInfo = false)
        val atas = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL; clipChildren = false }
        atas.addView(logo(42), lp(d(42), d(42)))
        atas.addView(TextView(this).apply { text = "Pixora"; textSize = 24f; typeface = Typeface.DEFAULT_BOLD; setTextColor(gelap); setPadding(d(10), 0, 0, 0) }, lp(0, -2, 1f))
        val menu = TextView(this).apply {
            text = "MENU"; textSize = 11f; letterSpacing = 0.08f; typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER; setTextColor(hijau); background = bulat(Color.WHITE, 16, Color.parseColor("#D6E4F7"))
            isClickable = true; isFocusable = true; setPadding(d(15), d(11), d(15), d(11)); setOnClickListener { bukaDrawer() }; tekan()
        }
        atas.addView(menu, lp(-2, d(42)).apply { leftMargin = d(8) })
        val pil = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL; background = bulat(kaca, 20, Color.WHITE); setPadding(d(12), d(7), d(12), d(7)) }
        val titik = View(this).apply { background = bulat(hijau2, 4) }
        pil.addView(titik, lp(d(8), d(8)))
        val pt = TextView(this).apply { textSize = 12f; typeface = Typeface.DEFAULT_BOLD; setTextColor(gelap); setPadding(d(8), 0, 0, 0) }
        pil.addView(pt)
        pillTv = pt
        updatePill()
        for (a in listOf(ObjectAnimator.ofFloat(titik, View.SCALE_X, 1f, 1.7f), ObjectAnimator.ofFloat(titik, View.SCALE_Y, 1f, 1.7f), ObjectAnimator.ofFloat(titik, View.ALPHA, 1f, 0.3f))) {
            a.duration = 900; a.repeatCount = ValueAnimator.INFINITE; a.repeatMode = ValueAnimator.REVERSE; a.start(); anims.add(a)
        }
        atas.addView(pil)
        root.addView(atas, lp(-1, -2))
        val teks = SpannableString("Make every detail\nclearer.")
        val aw = teks.indexOf("clearer")
        teks.setSpan(ForegroundColorSpan(hijau), aw, aw + 7, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
        val judul = TextView(this).apply { text = teks; textSize = 32f; typeface = Typeface.DEFAULT_BOLD; setTextColor(gelap); setPadding(0, d(20), 0, d(5)) }
        root.addView(judul, lp(-1, -2))
        val sub = TextView(this).apply { text = "Studio peningkatan kualitas foto dan video, langsung dari perangkatmu."; textSize = 14f; setTextColor(redup); setPadding(0, 0, 0, d(10)) }
        root.addView(sub, lp(-1, -2))
        val demo = FrameLayout(this).apply {
            background = bulat(Color.BLACK, 26); elevation = d(5).toFloat(); clipChildren = true; clipToPadding = true
        }
        val hero = ImageView(this).apply {
            setImageResource(R.drawable.pixora_hero); scaleType = ImageView.ScaleType.CENTER_CROP
            contentDescription = "Pemandangan danau pegunungan untuk Pixora"
        }
        demo.addView(hero, FrameLayout.LayoutParams(-1, d(218)))
        loop(hero, View.SCALE_X, 1.02f, 1.075f, 11000)
        loop(hero, View.SCALE_Y, 1.02f, 1.075f, 11000)
        val shade = View(this).apply {
            background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                intArrayOf(Color.argb(5, 4, 13, 28), Color.argb(190, 4, 13, 28)))
        }
        demo.addView(shade, FrameLayout.LayoutParams(-1, d(218)))
        val heroText = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; gravity = Gravity.BOTTOM; setPadding(d(18), d(12), d(18), d(16))
        }
        heroText.addView(TextView(this).apply { text = "PIXORA MEDIA STUDIO"; textSize = 10f; letterSpacing = 0.14f; typeface = Typeface.DEFAULT_BOLD; setTextColor(Color.parseColor("#C8DEFF")) })
        heroText.addView(TextView(this).apply { text = "Bring details back."; textSize = 23f; typeface = Typeface.DEFAULT_BOLD; setTextColor(Color.WHITE); setPadding(0, d(5), 0, d(3)) })
        heroText.addView(TextView(this).apply { text = "Enhance photos and videos with care."; textSize = 12f; setTextColor(Color.parseColor("#E4ECF8")) })
        demo.addView(heroText, FrameLayout.LayoutParams(-1, -1))
        root.addView(demo, lp(-1, d(218)).apply { topMargin = d(8) })
        val fitur = LinearLayout(this).apply { clipChildren = false; gravity = Gravity.CENTER_VERTICAL }
        listOf("GPU Enhancement", "AI Photo", "Smart Detail").forEachIndexed { i, label ->
            val chip = TextView(this).apply {
                text = label; textSize = 11f; typeface = Typeface.DEFAULT_BOLD
                setTextColor(if (i == 0) Color.WHITE else gelap)
                background = if (i == 0) gradTombol(18) else bulat(Color.WHITE, 18, Color.parseColor("#D9E4F2"))
                setPadding(d(12), d(9), d(12), d(9))
            }
            fitur.addView(chip, lp(-2, -2).apply { rightMargin = d(7) })
            loop(chip, View.TRANSLATION_Y, -d(2).toFloat(), d(2).toFloat(), 2200, i * 250L)
        }
        root.addView(HorizontalScrollView(this).apply { isHorizontalScrollBarEnabled = false; addView(fitur) }, lp(-1, -2).apply { topMargin = d(14) })
        val tipEfek = text("Pemrosesan GPU dan AI berjalan langsung di perangkat.", 12f, redup)
        root.addView(View(this), lp(1, 0, 1f))
        val b1 = button("Pilih foto") { galeri(1) }
        val b2 = button("Pilih video", false) { galeri(2) }
        val ket = text("Diproses di HP-mu. Baru diunggah saat kamu menekan Kirim.", 12f, redup)
        masuk(listOf(atas, judul, sub, demo, tipEfek, b1, b2, ket))
    }

    private fun tutupDrawer() {
        drawerOverlay?.let { isi.removeView(it) }
        drawerOverlay = null
    }

    private fun bukaDrawer() {
        if (drawerOverlay != null) return
        val overlay = FrameLayout(this)
        overlay.setBackgroundColor(Color.argb(125, 3, 12, 28))
        overlay.alpha = 0f
        overlay.setOnClickListener { tutupDrawer() }
        val panel = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(d(20), d(24), d(20), d(20))
            background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                intArrayOf(Color.parseColor("#F8FBFF"), Color.WHITE)).apply {
                cornerRadii = floatArrayOf(0f, 0f, d(26).toFloat(), d(26).toFloat(), d(26).toFloat(), d(26).toFloat(), 0f, 0f)
            }
            elevation = d(18).toFloat()
            isClickable = true
            setOnClickListener { }
        }
        val header = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
        header.addView(logo(48), lp(d(48), d(48)))
        header.addView(LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; setPadding(d(12), 0, 0, 0)
            addView(TextView(this@MainActivity).apply { text = "Pixora"; textSize = 22f; typeface = Typeface.DEFAULT_BOLD; setTextColor(gelap) })
            addView(TextView(this@MainActivity).apply { text = "MEDIA ENHANCEMENT"; textSize = 9f; letterSpacing = 0.12f; setTextColor(redup) })
        }, lp(0, -2, 1f))
        panel.addView(header, lp(-1, -2).apply { bottomMargin = d(26) })
        panel.addView(View(this).apply { setBackgroundColor(Color.parseColor("#E3EAF4")) }, lp(-1, d(1)))
        fun item(label: String, detail: String, action: () -> Unit) {
            val row = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL; setPadding(d(14), d(13), d(14), d(13))
                background = bulat(Color.WHITE, 16, Color.parseColor("#E7EDF5")); isClickable = true; isFocusable = true
                setOnClickListener { tutupDrawer(); action() }; tekan()
            }
            row.addView(TextView(this@MainActivity).apply { text = label; textSize = 15f; typeface = Typeface.DEFAULT_BOLD; setTextColor(gelap) })
            row.addView(TextView(this@MainActivity).apply { text = detail; textSize = 11f; setTextColor(redup); setPadding(0, d(3), 0, 0) })
            panel.addView(row, lp(-1, -2).apply { topMargin = d(10) })
        }
        item("Beranda", "Kembali ke studio Pixora") { home() }
        item("Galeri", "Pilih foto atau video dari perangkat") { galeri(0) }
        item("Riwayat", "Lihat media yang tersedia di galeri") { galeri(0) }
        item("Pengaturan", "Preferensi dan kualitas pemrosesan") {
            AlertDialog.Builder(this).setTitle("Pengaturan Pixora")
                .setMessage("Ekspor saat ini menggunakan pengaturan kualitas dan batas ukuran yang dipilih pada editor. Mode kualitas maksimum tetap mengikuti batas layanan Status jika kamu memilih batas ukuran.")
                .setPositiveButton("Mengerti", null).show()
        }
        item("Tentang Pixora", "Pemrosesan media di perangkat") {
            AlertDialog.Builder(this).setTitle("Tentang Pixora")
                .setMessage("Pixora membantu meningkatkan kualitas foto dan video menggunakan pemrosesan GPU dan AI.")
                .setPositiveButton("Tutup", null).show()
        }
        panel.addView(View(this), lp(1, 0, 1f))
        panel.addView(TextView(this).apply { text = "PIXORA  •  MEDIA STUDIO"; textSize = 10f; letterSpacing = 0.08f; gravity = Gravity.CENTER; setTextColor(redup) }, lp(-1, d(36)))
        val panelLp = FrameLayout.LayoutParams(d(310), -1, Gravity.START)
        overlay.addView(panel, panelLp)
        isi.addView(overlay, FrameLayout.LayoutParams(-1, -1))
        drawerOverlay = overlay
        overlay.animate().alpha(1f).setDuration(180).start()
        panel.translationX = -d(310).toFloat()
        panel.animate().translationX(0f).setDuration(240).setInterpolator(DecelerateInterpolator()).start()
    }

    private fun resetMedia() { cmpFile = null; out = null; volAsli = 100; asliMute = false }

    private fun kembali() { batalEkspor(); player?.release(); player = null; vEfek = null; resetMedia(); home() }

    private fun layarNyala(on: Boolean) {
        val flag = android.view.WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON
        if (on) window.addFlags(flag) else window.clearFlags(flag)
    }

    private fun mulaiProses() {
        try {
            val i = Intent(this, ProsesService::class.java)
            if (Build.VERSION.SDK_INT >= 26) startForegroundService(i) else startService(i)
            prosesAktif = true
        } catch (e: Throwable) {}
    }

    private fun hentiProses() {
        if (!prosesAktif) return
        prosesAktif = false
        // Dikirim sebagai perintah, bukan stopService, supaya tidak mendahului startForeground.
        try { startService(Intent(this, ProsesService::class.java).setAction(ProsesService.SELESAI)) } catch (e: Throwable) {}
    }

    private fun kabari(judul: String, persen: Int, jalan: Boolean) {
        try {
            val nm = getSystemService(android.content.Context.NOTIFICATION_SERVICE) as android.app.NotificationManager
            nm.notify(if (jalan) 6 else 10, ProsesService.notif(this, judul, persen, jalan))
        } catch (e: Throwable) {}
    }

    private fun batalEkspor() {
        hentiProses()
        versi++
        try { trafo?.cancel() } catch (e: Throwable) {}
        trafo = null; sibuk = false; kirimSetelah = false; layarNyala(false)
    }

    /** Pengaturan berubah: hasil lama tidak boleh ikut terkirim. */
    private fun usang() {
        versi++
        val ada = out != null
        out = null; cmpFile = null; cmpBar?.isEnabled = false
        if (ada && isVideo) note("Pengaturan berubah. Video akan dijernihkan ulang sebelum dikirim.")
    }

    // ---------- galeri di dalam Pixora ----------
    private var gridAdapter: GaleriAdapter? = null
    private var kosongTv: TextView? = null

    private fun izinMedia(): Boolean = when {
        Build.VERSION.SDK_INT >= 34 -> checkSelfPermission(Manifest.permission.READ_MEDIA_IMAGES) == PackageManager.PERMISSION_GRANTED ||
            checkSelfPermission(Manifest.permission.READ_MEDIA_VIDEO) == PackageManager.PERMISSION_GRANTED ||
            checkSelfPermission(Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED) == PackageManager.PERMISSION_GRANTED
        Build.VERSION.SDK_INT >= 33 -> checkSelfPermission(Manifest.permission.READ_MEDIA_IMAGES) == PackageManager.PERMISSION_GRANTED ||
            checkSelfPermission(Manifest.permission.READ_MEDIA_VIDEO) == PackageManager.PERMISSION_GRANTED
        else -> checkSelfPermission(Manifest.permission.READ_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED
    }

    private fun izinPenuh(): Boolean = if (Build.VERSION.SDK_INT >= 33)
        checkSelfPermission(Manifest.permission.READ_MEDIA_IMAGES) == PackageManager.PERMISSION_GRANTED &&
            checkSelfPermission(Manifest.permission.READ_MEDIA_VIDEO) == PackageManager.PERMISSION_GRANTED
    else checkSelfPermission(Manifest.permission.READ_EXTERNAL_STORAGE) == PackageManager.PERMISSION_GRANTED

    private fun mintaIzin() {
        val p = when {
            Build.VERSION.SDK_INT >= 34 -> arrayOf(Manifest.permission.READ_MEDIA_IMAGES, Manifest.permission.READ_MEDIA_VIDEO, Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED)
            Build.VERSION.SDK_INT >= 33 -> arrayOf(Manifest.permission.READ_MEDIA_IMAGES, Manifest.permission.READ_MEDIA_VIDEO)
            else -> arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
        }
        requestPermissions(p, 20)
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == 20 && layar == 5) galeri(galeriFilter)
    }

    private fun terapGrid() {
        val l = when (galeriFilter) { 1 -> galeriData.filter { !it.video }; 2 -> galeriData.filter { it.video }; else -> galeriData }
        gridAdapter?.data = l
        gridAdapter?.ulang()
        gridAdapter?.notifyDataSetChanged()
        kosongTv?.text = if (l.isEmpty()) "Belum ada ${when (galeriFilter) { 1 -> "foto"; 2 -> "video"; else -> "foto atau video" }} yang bisa ditampilkan." else ""
    }

    private fun galeri(filter: Int) {
        layar = 5; galeriFilter = filter
        screen("Pilih media", scroll = false, withInfo = false, back = true, aksiKembali = { home() })
        if (!izinMedia()) {
            val k = kartu()
            text("Pixora butuh izin membaca foto dan video agar bisa menampilkan galerimu di sini.", 14f, gelap, k)
            button("Beri izin", true, k) { mintaIzin() }
            button("Cari lewat berkas", false, k) { pick(if (filter == 2) "video/*" else "image/*", 1) }
            return
        }
        if (Build.VERSION.SDK_INT >= 34 && !izinPenuh()) {
            val k = kartu()
            text("Hanya foto dan video yang kamu izinkan yang tampil.", 13f, gelap, k)
            button("Izinkan semua", false, k) { mintaIzin() }
        }
        chips(listOf("Semua", "Foto", "Video"), filter) { galeriFilter = it; terapGrid() }
        val sisi = (resources.displayMetrics.widthPixels - d(36) - 2 * d(4)) / 3
        val adp = GaleriAdapter(this, emptyList(), sisi)
        gridAdapter = adp
        val grid = GridView(this).apply {
            numColumns = 3; horizontalSpacing = d(4); verticalSpacing = d(4)
            stretchMode = GridView.STRETCH_COLUMN_WIDTH
            selector = android.graphics.drawable.ColorDrawable(Color.TRANSPARENT)
            adapter = adp
            setOnItemClickListener { _, v, pos, _ -> val it = adp.data[pos]; adp.tandai(v) { mulaiMedia(it.uri, it.video) } }
        }
        root.addView(grid, lp(-1, 0, 1f).apply { topMargin = d(8) })
        kosongTv = text("Memuat galeri...", 13f, redup)
        thread {
            val data = GaleriData.muat(this)
            runOnUiThread { if (layar == 5) { galeriData = data; terapGrid() } }
        }
    }

    // ---------- editor ----------
    private fun editor() {
        layar = 4
        presetIdx = 0
        screen(if (isVideo) "Jernihkan video" else "Jernihkan foto", scroll = false, withInfo = false, back = true)
        out = null; cmpFile = null; gen++; tab = 0; autoAtur = atur
        val cv = ZoomCompareView(this)
        cmp = cv
        previewBox = FrameLayout(this)
        root.addView(previewBox, lp(-1, 0).apply { weight = 1f; topMargin = d(8) })
        previewBox.addView(cv, FrameLayout.LayoutParams(-1, -1))
        info = TextView(this).apply {
            textSize = 13f; setTextColor(redup); maxLines = 2; gravity = Gravity.CENTER
            ellipsize = TextUtils.TruncateAt.END; setPadding(0, d(6), 0, d(6))
        }
        root.addView(info, lp(-1, -2))
        val kb = buatKirimBox()
        kirimBox = kb
        root.addView(kb, lp(-1, -2).apply { bottomMargin = d(4) })
        cv.onZoom = { z -> if (z > 1f) note("Zoom ${"%.1f".format(z)}x. Ketuk dua kali untuk kembali.") }
        if (!isVideo) cv.set(prevSrc ?: orig!!, null)
        note("Cubit untuk zoom. Geser garis untuk membandingkan.")
        root.addView(tabBar(listOf("Alat", if (isVideo) "Video" else "Hasil"), 0) { tab = it; tampilTab() }, lp(-1, d(52)))
        panelBox = FrameLayout(this).apply { background = bulat(kaca, 24, Color.WHITE) }
        root.addView(panelBox, lp(-1, (resources.displayMetrics.heightPixels * 0.30f).toInt()).apply { topMargin = d(8) })
        val aksi = LinearLayout(this)
        root.addView(aksi, lp(-1, -2))
        button("Kirim ke Status", false, aksi, 1f) { kirimDialog() }
        button(if (isVideo) "Jernihkan video" else "Terapkan HD", true, aksi, 1.3f) { if (isVideo) { faktorBr = 1.0; exportVideo(0, 60000, false) } else terapkanFoto() }
        if (isVideo) siapkanPemutar()
        tampilTab()
        if (!isVideo) refreshPreview()
        tampilProgres()
    }

    private fun pilihPreview() {
        previewBox.removeAllViews()
        val p = player
        if (isVideo && p != null && tab == 0) {
            previewBox.addView(buatPemutar(p), FrameLayout.LayoutParams(-1, -1))
            note("Ketuk untuk memutar. Geser garis untuk membandingkan sebelum dan sesudah.")
        } else {
            p?.pause()
            cmp?.let { previewBox.addView(it, FrameLayout.LayoutParams(-1, -1)) }
        }
    }

    private fun tampilTab() {
        if (layar != 4 || !::previewBox.isInitialized) return
        panelBox.removeAllViews()
        for (i in sbs.indices) sbs[i] = null
        pilihPreview()
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(d(16), d(4), d(16), d(14)) }
        panelBox.addView(ScrollView(this).apply { addView(col) }, FrameLayout.LayoutParams(-1, -1))
        if (tab == 0) tabAlat(col) else tabHasil(col)
    }

    private fun ubah(a: Atur) { atur = a; if (isVideo) sinkronEfek() }

    private fun sinkronEfek() {
        usang()
        val a = atur
        vEfek?.let { it.tajam = a.tajam / 100f * 2.0f; it.noise = a.noise / 100f; it.kontras = a.kontras / 100f * 0.4f; it.warna = a.warna / 100f * 0.6f; it.detail = a.detail / 100f * 1.3f }
        segarkanVideo()
    }

    private fun segarkanVideo() {
        val p = player ?: return
        if (!p.isPlaying && !menungguSegar) {
            // Dibatasi supaya menggeser slider tidak membuat pemutar macet.
            menungguSegar = true
            pewaktu.postDelayed({ menungguSegar = false; player?.let { if (!it.isPlaying) it.seekTo(it.currentPosition) } }, 120)
        }
    }
    private var menungguSegar = false

    private fun ukuranVideo(): Pair<Int, Int> {
        val sisiPendek = max(2, min(vW, vH))
        val target = if (resIdx == 0) 720f else 1080f
        // Resolusi target adalah batas maksimum, bukan perintah memperbesar sumber beresolusi rendah.
        val skala = min(1f, target / sisiPendek)
        val lebar = max(2, (vW * skala).toInt() / 2 * 2)
        val tinggi = max(2, (vH * skala).toInt() / 2 * 2)
        return Pair(lebar, tinggi)
    }

    /** Frame rate hasil akhir sesuai pilihan: 0 seimbang (maks 60), 1 asli, 2 maks 30. */
    private fun fpsKeluar(): Float {
        val a = if (fpsAsli > 0f) fpsAsli else 30f
        return when (fpsIdx) { 0 -> min(a, 60f); 2 -> min(a, 30f); else -> a }
    }

    /** Bit per frame dijaga: 30 fps = 1x, 60 fps = 1,5x, 120 fps = 2x. */
    private fun faktorFps(): Double {
        val f = fpsKeluar().toDouble()
        return if (f <= 31.0) 1.0 else 1.0 + 0.5 * (Math.log(f / 30.0) / Math.log(2.0))
    }

    private fun bacaFps(u: Uri, durMs: Long, m: MediaMetadataRetriever): Float {
        if (Build.VERSION.SDK_INT >= 28 && durMs > 0) {
            val fc = m.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_FRAME_COUNT)?.toFloatOrNull() ?: 0f
            if (fc > 1f) return fc * 1000f / durMs
        }
        try {
            val ex = android.media.MediaExtractor()
            try {
                ex.setDataSource(this, u, null)
                for (i in 0 until ex.trackCount) {
                    val fm = ex.getTrackFormat(i)
                    if ((fm.getString(android.media.MediaFormat.KEY_MIME) ?: "").startsWith("video/") && fm.containsKey(android.media.MediaFormat.KEY_FRAME_RATE)) {
                        return try { fm.getInteger(android.media.MediaFormat.KEY_FRAME_RATE).toFloat() } catch (e: Exception) { fm.getFloat(android.media.MediaFormat.KEY_FRAME_RATE) }
                    }
                }
            } finally { ex.release() }
        } catch (e: Exception) {}
        return 0f
    }

    private fun bitrateUntuk(durS: Double): Int {
        val dasar = (when (resIdx) { 0 -> 4_000_000; else -> 8_000_000 } * faktorFps()).toInt().coerceAtMost(20_000_000)
        val mb = when (batasIdx) { 0 -> 16; 1 -> 32; else -> 0 }
        if (mb == 0) return dasar
        val muat = mb * 1024.0 * 1024.0 * 8 * 0.92 / max(durS, 1.0) - 128_000
        return (min(dasar.toDouble(), muat) * faktorBr).coerceAtLeast(500_000.0).toInt()
    }

    private fun perkiraanMb(): String {
        val durS = min(60.0, max(1.0, durUs / 1e6))
        return "%.0f".format((bitrateUntuk(durS) + 128_000) * durS / 8 / 1048576)
    }

    private fun ramah(e: Throwable): String {
        val m = e.message ?: e.toString()
        val l = m.lowercase()
        val isi = when {
            e is OutOfMemoryError || "outofmemory" in l -> "Memori HP tidak cukup untuk file sebesar ini. Pilih batas ukuran lebih kecil lalu jernihkan lagi."
            "413" in l || "too large" in l || "entity" in l -> "File terlalu besar untuk Status. Pilih batas ukuran yang lebih kecil."
            "timeout" in l || "deadline" in l || "timed out" in l -> "Koneksi lambat atau terputus saat mengunggah. Coba lagi dengan koneksi yang lebih baik."
            "resolve" in l || "no such host" in l || "network" in l || "connection" in l -> "Tidak ada koneksi internet yang stabil."
            "belum tersambung" in l || "not logged" in l -> "WhatsApp belum tersambung. Tunggu sebentar lalu coba lagi, atau tautkan ulang."
            else -> "Gagal mengirim ke Status."
        }
        return "$isi\nKode: ${m.take(120)}"
    }

    private fun siapkanPemutar() {
        player?.release()
        val ef = efek(atur)
        ef.split = 0.5f
        vEfek = ef
        val p = ExoPlayer.Builder(this).build()
        p.setMediaItem(MediaItem.fromUri(media!!))
        // Pratinjau diproses pada resolusi yang sama dengan hasil supaya tampilannya sama.
        val (pw, ph) = ukuranVideo()
        p.setVideoEffects(listOf<Effect>(Presentation.createForWidthAndHeight(pw, ph, Presentation.LAYOUT_SCALE_TO_FIT), ef))
        p.repeatMode = Player.REPEAT_MODE_ONE
        p.volume = if (asliMute) 0f else volAsli / 100f
        p.prepare()
        p.playWhenReady = false
        player = p
    }

    private fun buatPemutar(p: ExoPlayer): View {
        val ef = vEfek!!
        val box = FrameLayout(this).apply {
            background = bulat(Color.parseColor("#0B1220"), 28)
            outlineProvider = ViewOutlineProvider.BACKGROUND
            clipToOutline = true
        }
        val tv = TextureView(this)
        box.addView(tv, FrameLayout.LayoutParams(1, 1, Gravity.CENTER))
        val pis = PemisahView(this, ef)
        box.addView(pis, FrameLayout.LayoutParams(1, 1, Gravity.CENTER))
        val sb = SeekBar(this).apply {
            max = 1000
            progressTintList = ColorStateList.valueOf(Color.WHITE)
            thumbTintList = ColorStateList.valueOf(Color.WHITE)
            progressBackgroundTintList = ColorStateList.valueOf(Color.parseColor("#66FFFFFF"))
        }
        box.addView(sb, FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM).apply { setMargins(d(8), 0, d(8), d(6)) })
        box.addOnLayoutChangeListener { _, l, t, r, b, _, _, _, _ ->
            val w = r - l; val h = b - t
            if (w > 0 && h > 0 && vH > 0) {
                val ar = vW.toFloat() / vH
                var tw = w; var th = (w / ar).toInt()
                if (th > h) { th = h; tw = (h * ar).toInt() }
                for (v in listOf<View>(tv, pis)) {
                    val lpv = v.layoutParams as FrameLayout.LayoutParams
                    if (lpv.width != tw || lpv.height != th) { lpv.width = tw; lpv.height = th; v.layoutParams = lpv }
                }
            }
        }
        p.setVideoTextureView(tv)
        pis.memutar = p.isPlaying
        pis.onTap = { if (p.isPlaying) p.pause() else p.play(); pis.memutar = p.isPlaying; pis.invalidate() }
        pis.onGeser = { segarkanVideo() }
        sb.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(s: SeekBar, pr: Int, user: Boolean) {
                if (user) { val dur = p.duration; if (dur > 0) p.seekTo(dur * pr / 1000) }
            }
            override fun onStartTrackingTouch(s: SeekBar) {}
            override fun onStopTrackingTouch(s: SeekBar) {}
        })
        tickVideo?.let { pewaktu.removeCallbacks(it) }
        val r = object : Runnable {
            override fun run() {
                if (!sb.isAttachedToWindow) return
                val dur = p.duration
                if (dur > 0 && !sb.isPressed) sb.progress = (p.currentPosition * 1000 / dur).toInt()
                if (pis.memutar != p.isPlaying) { pis.memutar = p.isPlaying; pis.invalidate() }
                pewaktu.postDelayed(this, 250)
            }
        }
        tickVideo = r
        pewaktu.postDelayed(r, 250)
        return box
    }

    private fun dariKejernihan(v: Int) = Atur(25 + v * 70 / 100, v * 70 / 100, 15 + v * 25 / 100, v * 28 / 100, v * 25 / 100)

    private fun tabAlat(col: LinearLayout) {
        barisPreset = chips(listOf("Otomatis", "Jernih", "Potret", "Teks", "Malam"), presetIdx, col) { i ->
            presetIdx = i
            setAtur(if (i == 0) autoAtur else preset[i - 1])
            if (!isVideo) refreshPreview()
        }
        val stop = { if (!isVideo) refreshPreview() }
        sbKej = slider(col, "Kejernihan", ((atur.tajam - 25) * 100 / 70).coerceIn(0, 100), onVal = { v ->
            val a = dariKejernihan(v)
            val vals = intArrayOf(a.tajam, a.detail, a.noise, a.kontras, a.warna)
            for (i in 0..4) sbs[i]?.progress = vals[i]
            atur = a
            if (sbKej?.isPressed == true) lepasPreset()
            if (isVideo) sinkronEfek()
        }, onStop = stop)
        sbs[0] = slider(col, "Pertajam", atur.tajam, onVal = { if (atur.tajam != it) { lepasPreset(); ubah(atur.copy(tajam = it)) } }, onStop = stop)
        sbs[1] = slider(col, "Detail halus", atur.detail, onVal = { if (atur.detail != it) { lepasPreset(); ubah(atur.copy(detail = it)) } }, onStop = stop)
        sbs[2] = slider(col, "Kurangi noise", atur.noise, onVal = { if (atur.noise != it) { lepasPreset(); ubah(atur.copy(noise = it)) } }, onStop = stop)
        sbs[3] = slider(col, "Kontras", atur.kontras, onVal = { if (atur.kontras != it) { lepasPreset(); ubah(atur.copy(kontras = it)) } }, onStop = stop)
        sbs[4] = slider(col, "Warna hidup", atur.warna, onVal = { if (atur.warna != it) { lepasPreset(); ubah(atur.copy(warna = it)) } }, onStop = stop)
    }

    private fun lepasPreset() {
        if (presetIdx < 0) return
        presetIdx = -1
        val row = barisPreset ?: return
        for (i in 0 until row.childCount) (row.getChildAt(i) as? Button)?.let { it.setTextColor(gelap); it.background = bulat(Color.parseColor("#D9FFFFFF"), 22, Color.parseColor("#C5D7F2")) }
    }

    private fun tabHasil(col: LinearLayout) {
        if (isVideo) {
            text("Suara asli video", 14f, gelap, col).gravity = Gravity.START
            chips(listOf("Nyala", "Mati"), if (asliMute) 1 else 0, col) { asliMute = it == 1; usang(); player?.volume = if (asliMute) 0f else volAsli / 100f }
            slider(col, "Volume suara asli", volAsli, onVal = { volAsli = it; usang(); if (!asliMute) player?.volume = it / 100f })
        }
        text("Resolusi hasil", 14f, gelap, col).gravity = Gravity.START
        val ket = text("", 13f, redup, col)
        ket.gravity = Gravity.START
        fun ukuran() {
            if (isVideo) {
                val (hw, hh) = ukuranVideo()
                ket.text = "Hasil sekitar $hw x $hh. Asli $vW x $vH. Perkiraan ukuran ${perkiraanMb()} MB."
            } else {
                val o = orig!!
                val (w, h) = targetFoto()
                ket.text = "Hasil $w x $h piksel. Asli ${o.width} x ${o.height}."
            }
        }
        chips(if (isVideo) listOf("720p (disarankan)", "1080p") else listOf("Asli", "2x", "4x"), resIdx, col) {
            resIdx = it; usang(); ukuran()
            if (isVideo && !sibuk) siapkanPemutar()
        }
        if (!isVideo) {
            text("Mode penjernih", 14f, gelap, col).gravity = Gravity.START
            val tipAi = text("", 12f, redup, col)
            tipAi.gravity = Gravity.START
            fun tipA() {
                tipAi.text = when (aiIdx) {
                    1 -> "Klasik: cepat, menajamkan dan meredam noise."
                    2 -> "AI: menambah detail pada foto sampai sekitar 1 MP. Butuh beberapa puluh detik."
                    else -> "Otomatis: AI untuk foto sampai sekitar 1 MP, klasik untuk foto yang lebih besar."
                }
            }
            tipA()
            chips(listOf("Otomatis", "Klasik", "AI"), aiIdx, col) { aiIdx = it; usang(); tipA() }
        }
        if (isVideo) {
            text("Frame rate hasil", 14f, gelap, col).gravity = Gravity.START
            val tipFps = text("", 12f, redup, col)
            tipFps.gravity = Gravity.START
            fun tipF() {
                val asli = if (fpsAsli > 0f) "${"%.0f".format(fpsAsli)} fps" else "tidak terbaca"
                tipFps.text = when (fpsIdx) {
                    0 -> "Maksimal 60 fps. Paling seimbang untuk WhatsApp. Video asli: $asli."
                    1 -> "Memakai fps asli ($asli) dengan bitrate lebih tinggi. File lebih besar dan lebih berat diputar."
                    else -> "30 fps. Paling tajam, tetapi gerakan kurang mulus. Video asli: $asli."
                }
            }
            tipF()
            chips(listOf("Seimbang", "Asli", "30 fps"), fpsIdx, col) { fpsIdx = it; usang(); ukuran(); tipF() }
            text("Batas ukuran file", 14f, gelap, col).gravity = Gravity.START
            chips(listOf("16 MB", "32 MB", "Bebas"), batasIdx, col) { batasIdx = it; usang(); ukuran() }
        }
        ukuran()
        if (isVideo) {
            slider(col, "Posisi frame", min(100, (tPos * 100 / max(durUs, 1L)).toInt()),
                fmt = { "%.1f dtk".format(durUs / 1e6 * it / 100) }, onVal = {}, onStop = {})
                .setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                    override fun onProgressChanged(s: SeekBar, p: Int, u: Boolean) {}
                    override fun onStartTrackingTouch(s: SeekBar) {}
                    override fun onStopTrackingTouch(s: SeekBar) {
                        tPos = durUs * s.progress / 100
                        val u = media!!
                        thread { frameAt(u, tPos)?.let { f -> videoFrame = f; runOnUiThread { cmp?.set(f, null) } } }
                    }
                })
            val sb = slider(col, "Periksa hasil", 0, fmt = { "$it%" }, onVal = {}, onStop = {})
            sb.isEnabled = cmpFile != null
            sb.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(s: SeekBar, p: Int, u: Boolean) {}
                override fun onStartTrackingTouch(s: SeekBar) {}
                override fun onStopTrackingTouch(s: SeekBar) { bandingkan(s.progress) }
            })
            cmpBar = sb
            button("Pratinjau 3 detik", false, col) { exportVideo(tPos, 3000, true) }
        }
        button("Reset zoom", false, col) { cmp?.reset() }
    }

    private fun kirimDialog() {
        if (sibuk) { note("Tunggu, masih memproses..."); return }
        if (out == null) {
            if (isVideo) { kirimSetelah = true; faktorBr = 1.0; exportVideo(0, 60000, false) } else note("Tekan Terapkan HD dulu")
            return
        }
        val et = EditText(this).apply { hint = "Keterangan (boleh kosong)"; setPadding(d(20), d(12), d(20), d(12)) }
        AlertDialog.Builder(this).setTitle("Kirim ke Status").setView(et)
            .setPositiveButton("Kirim") { _, _ -> send(et.text.toString()) }
            .setNegativeButton("Batal", null).show()
    }

    private fun targetFoto(): Pair<Int, Int> {
        val o = orig!!
        val f = when (resIdx) { 0 -> 1f; 1 -> 2f; else -> 4f }
        val long = max(o.width, o.height)
        val tl = min(4096, (long * f).toInt())
        val k = tl.toFloat() / long
        return Pair(max(2, (o.width * k).toInt()), max(2, (o.height * k).toInt()))
    }

    private fun refreshPreview() {
        val src = prevSrc ?: return
        out = null
        val g = ++gen
        val a = atur
        note("Menghitung pratinjau...")
        thread {
            try {
                val r = Enhancer.jernihkan(src, a, src.width, src.height)
                runOnUiThread {
                    if (g == gen) { prevAfter = r; cmp?.set(src, r); note("Pratinjau siap. Tekan Terapkan HD untuk hasil penuh.") }
                }
            } catch (e: Throwable) { note("Gagal: ${e.message}") }
        }
    }

    private fun terapkanFoto() {
        if (sibuk) return
        val o = orig ?: return
        sibuk = true
        val a = atur
        val (w, h) = targetFoto()
        val kecil = PenjernihAi.cukupKecil(o)
        val coba = aiIdx != 1 && kecil
        var dipakai = false
        note(if (coba) "Menjernihkan dengan AI, tunggu sebentar..." else "Memproses foto $w x $h, tunggu sebentar...")
        thread {
            try {
                val r = if (coba) {
                    try {
                        val ai = PenjernihAi.jernihkan(this, o, w, h) { p -> runOnUiThread { note("Menjernihkan dengan AI $p%...") } }
                        dipakai = true
                        Enhancer.jernihkan(ai, Atur(25, 15, 0, a.kontras, a.warna), ai.width, ai.height)
                    } catch (e: Throwable) { Enhancer.jernihkan(o, a, w, h) }
                } else Enhancer.jernihkan(o, a, w, h)
                val ket = when {
                    dipakai -> " Dijernihkan dengan AI."
                    aiIdx == 2 && !kecil -> " Foto terlalu besar untuk AI, memakai mode klasik."
                    coba -> " AI tidak bisa dijalankan di HP ini, memakai mode klasik."
                    else -> ""
                }
                val f = File(cacheDir, "hd.jpg")
                f.outputStream().use { r.compress(Bitmap.CompressFormat.JPEG, 97, it) }
                runOnUiThread {
                    sibuk = false
                    gen++
                    cmp?.set(o, r)
                    out = f
                    note("Sudah HD $w x $h (${"%.1f".format(f.length() / 1048576.0)} MB).$ket Cubit foto untuk memeriksa detail.")
                }
            } catch (e: Throwable) { sibuk = false; note("Gagal: ${ramah(e)}") }
        }
    }

    // ---------- video ----------
    private fun frameAt(u: Uri, us: Long): Bitmap? = try {
        val r = MediaMetadataRetriever()
        r.setDataSource(this, u)
        val f = r.getFrameAtTime(us, MediaMetadataRetriever.OPTION_CLOSEST)
        r.release(); f
    } catch (e: Exception) { null }

    private fun bandingkan(pct: Int) {
        val f = cmpFile ?: return
        val t = cmpDurUs * pct / 100
        val off = cmpOffsetUs
        val u = media ?: return
        thread {
            val b = frameAt(u, off + t)
            val a = frameAt(Uri.fromFile(f), t)
            if (b != null && a != null) runOnUiThread { cmp?.set(b, a) }
        }
    }

    private fun volume(v: Float): List<AudioProcessor> {
        if (v >= 0.999f) return listOf()
        val p = ChannelMixingAudioProcessor()
        p.putChannelMixingMatrix(ChannelMixingMatrix.create(1, 1).scaleBy(v))
        p.putChannelMixingMatrix(ChannelMixingMatrix.create(2, 2).scaleBy(v))
        return listOf<AudioProcessor>(p)
    }

    private fun exportVideo(startUs: Long, lenMs: Long, pratinjau: Boolean, ulang: Int = 0, cadangan: Boolean = false) {
        if (sibuk) return
        val u = media ?: return
        sibuk = true
        layarNyala(true)
        mulaiProses()
        // Pemutar dilepas dulu: decoder dan GPU yang dipakai berbarengan membuat proses macet.
        player?.release(); player = null; vEfek = null
        if (layar == 4 && tab == 0) tampilTab()
        val versiAwal = versi
        val mbBatas = when (batasIdx) { 0 -> 16; 1 -> 32; else -> 0 }
        val (w, h) = ukuranVideo()
        // Bitrate dihitung dari durasi klip yang benar-benar diekspor, bukan durasi sumber penuh.
        val durasiKlipS = min(lenMs.coerceAtLeast(1L).toDouble() / 1000.0,
            max(0.001, (durUs - startUs).toDouble() / 1_000_000.0))
        val br = bitrateUntuk(durasiKlipS)
        val klip = MediaItem.ClippingConfiguration.Builder()
            .setStartPositionMs(startUs / 1000).setEndPositionMs(startUs / 1000 + lenMs).build()
        val item = MediaItem.Builder().setUri(u).setClippingConfiguration(klip).build()
        // Jangan paksa 30 fps. Transformer mempertahankan cadence sumber bila
        // decoder/encoder perangkat mendukungnya; video 30 fps tidak diubah
        // menjadi 120 fps palsu dengan menggandakan frame.
        // Video 120 fps dikecilkan rapi ke 60 (atau 30) fps sebelum efek berat, supaya GPU tidak
        // memproses frame yang akan dibuang dan bit per frame cukup untuk tampil HD.
        val batasFps = when (fpsIdx) { 0 -> 60f; 2 -> 30f; else -> 0f }
        val fx = ArrayList<Effect>()
        if (batasFps > 0f && (fpsAsli <= 0f || fpsAsli > batasFps + 1f)) {
            // Kelipatan bulat (120 ke 60, 240 ke 60, 60 ke 30): ambil tiap frame ke-n supaya ritme gerak rata
            // dan tidak patah-patah. Rasio tidak bulat (mis. 90 ke 60) memakai penurun frame bawaan.
            val rasio = if (fpsAsli > 0f) fpsAsli / batasFps else 0f
            val n = Math.round(rasio)
            if (n >= 2 && Math.abs(rasio - n) < 0.08f * n) fx.add(FrameDropEffect.createSimpleFrameDropEffect(fpsAsli, batasFps))
            else fx.add(FrameDropEffect.createDefaultFrameDropEffect(batasFps))
        }
        fx.add(Presentation.createForWidthAndHeight(w, h, Presentation.LAYOUT_SCALE_TO_FIT))
        fx.add(efek(atur))
        val main = EditedMediaItem.Builder(item)
            .setEffects(Effects(if (asliMute) listOf() else volume(volAsli / 100f), fx))
            .setRemoveAudio(asliMute).build()
        val f = File(cacheDir, if (pratinjau) "pv.mp4" else "hd.mp4")
        f.delete()
        // Biarkan MediaCodec memilih level H.264 yang cocok dengan resolusi
        // dan frame rate sumber; level 4.1 tetap dapat membatasi 60/120 fps.
        val vs = VideoEncoderSettings.Builder().setBitrate(br).setBitrateMode(MediaCodecInfo.EncoderCapabilities.BITRATE_MODE_VBR)
        val enc = DefaultEncoderFactory.Builder(this).setRequestedVideoEncoderSettings(vs.build()).setEnableFallback(true).build()
        val ph = ProgressHolder()
        var jalan = true
        fun beres() {
            jalan = false; sibuk = false; trafo = null; layarNyala(false)
            hentiProses()
            if (!terlihat) kabari("Proses video selesai. Ketuk untuk membuka.", 0, false)
            if (layar == 4) { siapkanPemutar(); tampilTab(); if (!terlihat) player?.pause() }
        }
        val t = Transformer.Builder(this).setVideoMimeType(MimeTypes.VIDEO_H264).setAudioMimeType(MimeTypes.AUDIO_AAC)
            .setEncoderFactory(enc)
            .addListener(object : Transformer.Listener {
                override fun onCompleted(c: Composition, r: ExportResult) {
                    jalan = false; trafo = null
                    if (!pratinjau && mbBatas > 0 && ulang < 2 && f.length() > mbBatas * 1048576L * 0.95) {
                        faktorBr *= mbBatas * 1048576.0 * 0.88 / f.length()
                        note("Video melebihi batas $mbBatas MB. Mengecilkan otomatis...")
                        sibuk = false
                        exportVideo(startUs, lenMs, false, ulang + 1, cadangan)
                        return
                    }
                    if (pratinjau) {
                        cmpFile = f; cmpOffsetUs = startUs; cmpDurUs = min(3_000_000L, max(durUs - startUs, 1L))
                        beres()
                        cmpBar?.apply { isEnabled = true; progress = 0 }
                        bandingkan(0)
                        note("Pratinjau siap. Buka tab Video, geser Periksa hasil, cubit untuk zoom.")
                        return
                    }
                    note("Memeriksa hasil video...")
                    thread {
                        Faststart.perbaiki(f)
                        val rp = Periksa.video(f, mbBatas)
                        runOnUiThread {
                            if (media != u) return@runOnUiThread
                            val lanjutKirim = kirimSetelah
                            kirimSetelah = false
                            beres()
                            if (versi != versiAwal) note("Pengaturan berubah saat memproses. Tekan Jernihkan video lagi.")
                            else if (!rp.ok) note("Pemeriksaan gagal: ${rp.kritis.joinToString("; ")}. Jernihkan ulang dengan pengaturan lain.")
                            else {
                                out = f; cmpFile = f; cmpOffsetUs = 0; cmpDurUs = min(60_000_000L, durUs)
                                cmpBar?.apply { isEnabled = true; progress = 0 }
                                bandingkan(0)
                                note("Video siap: ${rp.ringkas}." + if (rp.peringatan.isNotEmpty()) " Catatan: ${rp.peringatan.joinToString("; ")}." else " Semua pemeriksaan lolos.")
                                if (lanjutKirim) kirimDialog()
                            }
                        }
                    }
                }
                override fun onError(c: Composition, r: ExportResult, e: ExportException) {
                    jalan = false; trafo = null; sibuk = false
                    if (!cadangan) {
                        note("Proses gagal, mencoba cara lain...")
                        resIdx = 0; fpsIdx = if (fpsIdx == 1) 0 else fpsIdx; tampilTab()
                        exportVideo(startUs, lenMs, pratinjau, ulang, true)
                    } else { kirimSetelah = false; beres(); note("Gagal: ${e.message}") }
                }
            }).build()
        trafo = t
        val komposisi = Composition.Builder(listOf(EditedMediaItemSequence(listOf(main), false)))
            .setHdrMode(if (cadangan) Composition.HDR_MODE_TONE_MAP_HDR_TO_SDR_USING_MEDIACODEC else Composition.HDR_MODE_TONE_MAP_HDR_TO_SDR_USING_OPEN_GL)
            .build()
        val batasMacet = if (fpsKeluar() > 61f) 90_000L else 45_000L
        var jejak = ""
        var bergerak = android.os.SystemClock.elapsedRealtime()
        pewaktu.post(object : Runnable {
            override fun run() {
                if (!jalan || trafo !== t) return
                val st = t.getProgress(ph)
                val persen = if (st == Transformer.PROGRESS_STATE_AVAILABLE) ph.progress else 0
                if (st == Transformer.PROGRESS_STATE_AVAILABLE) note("Memproses video $persen%")
                if (prosesAktif && !jejak.startsWith("$persen:")) kabari("Menjernihkan video $persen%", persen, true)
                val kini = android.os.SystemClock.elapsedRealtime()
                val baru = "$persen:${f.length()}"
                if (baru != jejak) { jejak = baru; bergerak = kini }
                // Macet 45 detik: batalkan dan ulangi otomatis, tidak perlu ditekan berkali-kali.
                if (kini - bergerak > batasMacet) {
                    jalan = false
                    try { t.cancel() } catch (e: Throwable) {}
                    trafo = null; sibuk = false
                    if (!cadangan) {
                        note("Proses macet, mengulang otomatis di 720p...")
                        resIdx = 0; fpsIdx = if (fpsIdx == 1) 0 else fpsIdx; tampilTab()
                        exportVideo(startUs, lenMs, pratinjau, ulang, true)
                    } else { kirimSetelah = false; beres(); note("Proses video macet di HP ini. Tutup aplikasi lain lalu coba lagi.") }
                    return
                }
                pewaktu.postDelayed(this, 500)
            }
        })
        note("Memproses video...")
        try { t.start(komposisi, f.absolutePath) } catch (e: Throwable) {
            kirimSetelah = false; beres(); note("Gagal: ${e.message}")
        }
    }

    // ---------- pilih berkas ----------
    private fun pick(type: String, code: Int) {
        val i = Intent(Intent.ACTION_OPEN_DOCUMENT).setType(type).addCategory(Intent.CATEGORY_OPENABLE)
        startActivityForResult(i, code)
    }

    override fun onActivityResult(q: Int, r: Int, d: Intent?) {
        val u = d?.data ?: return
        if (q == 1) mulaiMedia(u, contentResolver.getType(u)?.startsWith("video") == true)
    }

    private fun mulaiMedia(u: Uri, video: Boolean) {
        batalEkspor()
        media = u; resetMedia()
        isVideo = video
        resIdx = if (video) 0 else 1
        fpsIdx = 0; fpsAsli = 0f; aiIdx = 0
        Toast.makeText(this, "Memuat...", Toast.LENGTH_SHORT).show()
        thread {
            try {
                if (isVideo) {
                    val m = MediaMetadataRetriever()
                    m.setDataSource(this, u)
                    val w = m.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)!!.toInt()
                    val h = m.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)!!.toInt()
                    val rot = m.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toInt() ?: 0
                    durUs = (m.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLong() ?: 0L) * 1000
                    fpsAsli = bacaFps(u, durUs / 1000, m)
                    m.release()
                    if (rot == 90 || rot == 270) { vW = h; vH = w } else { vW = w; vH = h }
                    tPos = 0
                    val f0 = frameAt(u, 0)
                    videoFrame = f0
                    if (f0 != null) atur = Enhancer.otomatis(f0)
                    runOnUiThread { editor(); if (f0 != null) cmp?.set(f0, null) }
                } else {
                    val o = muatFoto(u)
                    val k = min(1f, 1280f / max(o.width, o.height))
                    prevSrc = if (k < 1f) Bitmap.createScaledBitmap(o, (o.width * k).toInt(), (o.height * k).toInt(), true) else o
                    orig = o; prevAfter = null
                    atur = Enhancer.otomatis(prevSrc!!)
                    runOnUiThread { editor() }
                }
            } catch (e: Throwable) {
                runOnUiThread { Toast.makeText(this, "Gagal memuat media: ${e.message ?: "berkas tidak bisa dibaca"}", Toast.LENGTH_LONG).show() }
            }
        }
    }

    private fun muatFoto(u: Uri): Bitmap {
        val batas = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        contentResolver.openInputStream(u)!!.use { BitmapFactory.decodeStream(it, null, batas) }
        val sisi = max(batas.outWidth, batas.outHeight)
        var skala = 1
        while (sisi / (skala * 2) >= 4096) skala *= 2
        val opsi = BitmapFactory.Options().apply { inSampleSize = skala }
        var b = contentResolver.openInputStream(u)!!.use { BitmapFactory.decodeStream(it, null, opsi) }!!
        val putar = try {
            contentResolver.openInputStream(u)!!.use {
                when (android.media.ExifInterface(it).getAttributeInt(android.media.ExifInterface.TAG_ORIENTATION, 1)) {
                    6 -> 90f
                    3 -> 180f
                    8 -> 270f
                    else -> 0f
                }
            }
        } catch (e: Exception) { 0f }
        if (putar != 0f) {
            val m = Matrix().apply { postRotate(putar) }
            b = Bitmap.createBitmap(b, 0, 0, b.width, b.height, m, true)
        }
        val s = max(b.width, b.height)
        if (s > 4096) {
            val k = 4096f / s
            b = Bitmap.createScaledBitmap(b, (b.width * k).toInt(), (b.height * k).toInt(), true)
        }
        return b
    }

    // ---------- kirim ----------
    private fun buatKirimBox(): LinearLayout {
        val b = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; background = bulat(kaca, 20, Color.WHITE)
            setPadding(d(14), d(10), d(14), d(10)); visibility = View.GONE
        }
        val baris = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
        val pct = TextView(this).apply { textSize = 22f; typeface = Typeface.DEFAULT_BOLD; setTextColor(hijau); text = "0%" }
        val ket = TextView(this).apply { textSize = 12f; setTextColor(redup); setPadding(d(12), 0, 0, 0) }
        baris.addView(pct, lp(-2, -2)); baris.addView(ket, lp(0, -2, 1f))
        val pb = android.widget.ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = 100
            progressTintList = ColorStateList.valueOf(hijau)
            progressBackgroundTintList = ColorStateList.valueOf(Color.parseColor("#D3E2F8"))
        }
        b.addView(baris, lp(-1, -2))
        b.addView(pb, lp(-1, d(10)).apply { topMargin = d(6) })
        b.addView(TextView(this).apply { text = "Kamu boleh keluar dari Pixora. Notifikasi muncul saat selesai."; textSize = 12f; setTextColor(redup); setPadding(0, d(6), 0, 0) })
        pctTv = pct; ketKirim = ket; pbKirim = pb
        return b
    }

    private fun tampilProgres() {
        val kb = kirimBox ?: return
        if (layar != 4) return
        if (Kirim.aktif) {
            kb.visibility = View.VISIBLE
            pbKirim?.progress = Kirim.persen
            pctTv?.text = "${Kirim.persen}%"
            ketKirim?.text = Kirim.teks
        } else {
            kb.visibility = View.GONE
            val s = Kirim.selesai
            if (s != null) { Kirim.selesai = null; hasil(s, Kirim.pesanAkhir) }
        }
    }

    private fun send(cap: String) {
        val f = out ?: return note(if (isVideo) "Tekan Jernihkan video dulu" else "Tekan Terapkan HD dulu")
        if (Kirim.aktif) { note("Masih mengirim status sebelumnya. Tunggu sampai selesai."); return }
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED)
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 21)
        // Disalin ke file terpisah supaya tidak tertimpa bila video dijernihkan lagi saat mengunggah.
        val salinan = File(cacheDir, "kirim.${f.extension}")
        try { f.copyTo(salinan, overwrite = true) } catch (e: Throwable) { note("Gagal menyiapkan file: ${e.message}"); return }
        val batas = if (isVideo) when (batasIdx) { 0 -> 16; 1 -> 32; else -> 0 } else 0
        val i = Intent(this, KirimService::class.java)
            .putExtra("path", salinan.absolutePath).putExtra("cap", cap).putExtra("video", f.extension == "mp4").putExtra("batas", batas)
        Kirim.pendengar = { runOnUiThread { tampilProgres() } }
        Kirim.mulai()
        try {
            if (Build.VERSION.SDK_INT >= 26) startForegroundService(i) else startService(i)
        } catch (e: Throwable) {
            Kirim.akhir(StatusKirim.GAGAL, "Tidak bisa memulai pengiriman: ${e.message}")
        }
        tampilProgres()
    }

    private fun hasil(status: StatusKirim, s: String) {
        info.text = s
        info.setTextColor(Color.WHITE)
        info.maxLines = 5
        info.textSize = 17f
        info.typeface = Typeface.DEFAULT_BOLD
        val warna = when (status) {
            StatusKirim.TERKONFIRMASI -> hijau
            StatusKirim.GAGAL -> merah
            StatusKirim.PERLU_DICEK -> Color.parseColor("#9A6700")
        }
        info.background = bulat(warna, 24)
        info.setPadding(d(16), d(12), d(16), d(12))
        info.scaleX = 0.9f; info.scaleY = 0.9f
        info.animate().scaleX(1f).scaleY(1f).setDuration(260).setInterpolator(android.view.animation.OvershootInterpolator(3f)).start()
        Toast.makeText(this, s.lines().first(), Toast.LENGTH_LONG).show()
        val pola = when (status) {
            StatusKirim.TERKONFIRMASI -> longArrayOf(0, 70, 90, 70)
            StatusKirim.GAGAL -> longArrayOf(0, 350)
            StatusKirim.PERLU_DICEK -> longArrayOf(0, 120)
        }
        getar(pola)
    }

    @Suppress("DEPRECATION")
    private fun getar(pola: LongArray) {
        try {
            val v = getSystemService(VIBRATOR_SERVICE) as Vibrator
            if (Build.VERSION.SDK_INT >= 26) v.vibrate(VibrationEffect.createWaveform(pola, -1)) else v.vibrate(pola, -1)
        } catch (e: Exception) {}
    }

    // ---------- WhatsApp ----------
    override fun code(s: String) = runOnUiThread { if (!linked && layar == 0) connectScreen() }

    override fun ready() = runOnUiThread {
        terhubung = true
        updatePill()
        prefs.edit().putBoolean("tertaut", true).apply()
        hentiLayanan()
        if (!linked) {
            linked = true
            if (layar == 2) getar(longArrayOf(0, 60, 80, 60))
            if (layar != 4 && layar != 5) home()
        } else if (layar == 0 || layar == 1 || layar == 2) home()
    }

    override fun loggedOut() = runOnUiThread {
        linked = false; terhubung = false
        prefs.edit().putBoolean("tertaut", false).apply()
        thread { safe { Wa.start(filesDir.absolutePath, this) } }
        if (layar == 4 || layar == 5) Toast.makeText(this, "Tautan WhatsApp terputus. Tautkan ulang setelah selesai.", Toast.LENGTH_LONG).show()
        else connectScreen()
    }

    override fun note(s: String) = runOnUiThread {
        if (!::info.isInitialized) return@runOnUiThread
        info.text = s
        info.setTextColor(redup)
        info.textSize = if (layar == 4) 13f else 14f
        info.typeface = Typeface.DEFAULT
        info.background = null
        if (layar == 4) info.maxLines = 2
        info.setPadding(0, d(6), 0, d(6))
    }
}
