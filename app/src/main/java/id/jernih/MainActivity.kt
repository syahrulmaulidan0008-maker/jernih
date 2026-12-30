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
import android.provider.OpenableColumns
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
import androidx.media3.exoplayer.SeekParameters
import androidx.media3.common.PlaybackException
import androidx.media3.transformer.Composition
import androidx.media3.transformer.DefaultEncoderFactory
import androidx.media3.transformer.EditedMediaItem
import androidx.media3.transformer.EditedMediaItemSequence
import androidx.media3.transformer.EncoderSelector
import androidx.media3.transformer.EncoderUtil
import androidx.media3.transformer.Effects
import androidx.media3.transformer.ExportException
import androidx.media3.transformer.ExportResult
import androidx.media3.transformer.ProgressHolder
import androidx.media3.transformer.Transformer
import androidx.media3.transformer.VideoEncoderSettings
import com.google.common.collect.ImmutableList
import java.io.ByteArrayOutputStream
import java.io.File
import kotlin.concurrent.thread
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import wa.Wa

@OptIn(androidx.media3.common.util.UnstableApi::class)
class MainActivity : Activity(), wa.Events {
    private lateinit var host: FrameLayout
    private lateinit var isi: FrameLayout
    private lateinit var konten: FrameLayout
    private var navBar: KNavBar? = null
    private var navAktif = -1
    private lateinit var root: LinearLayout
    private lateinit var info: TextView
    private var detailEksporTerakhir: String? = null
    private lateinit var panelBox: FrameLayout
    private lateinit var previewBox: FrameLayout
    private val anims = ArrayList<Animator>()
    private val pewaktu = Handler(Looper.getMainLooper())
    private val prefs by lazy { getSharedPreferences("pixora", Context.MODE_PRIVATE) }

    // 0 awal, 1 nomor, 2 kode, 3 beranda, 4 editor, 5 galeri
    private var layar = 0
    private var linked = false
    private var terhubung = false
    private var pill: KPill? = null
    private var lapBanding: KBandingVideo? = null
    private var ringkasan: KRingkasan? = null
    private var prosesView: KProses? = null
    private var waktuMulaiProses = 0L
    private var persenProses = 0
    private var tahapKustom: String? = null
    /** Mode pratinjau video: LIVE = efek GPU langsung, HASIL = asli dan hasil olahan berdampingan, POSTER = satu frame. */
    private enum class ModePreview { NONE, LIVE, HASIL, POSTER }
    private var modePreview = ModePreview.NONE
    private var pemutarAsli: ExoPlayer? = null
    private var pemutarHasil: ExoPlayer? = null
    private var posisiBanding = 0.5f
    private var ketAsli: TextView? = null
    private var pbExport: KProgress? = null
    private var aurora: AuroraView? = null
    private var media: Uri? = null
    private var isVideo = false
    private var out: File? = null
    private var galeriFilter = 0
    private var galeriData: List<ItemGaleri> = emptyList()

    private var orig: Bitmap? = null
    private var prevSrc: Bitmap? = null
    private var prevAfter: Bitmap? = null
    private var videoFrame: Bitmap? = null
    private var atur = Atur(42, 14, 28, 8, 8)
    private var autoAtur = Atur(42, 14, 28, 8, 8)
    private var resIdx = 1
    /** Mode Maksimal: resolusi dan fps sumber tidak pernah diturunkan. */
    private var maksimal = false
    /** Di atas ini video asli tidak dikirim otomatis: penerima sering gagal mengunduh atau memutarnya. */
    private val BATAS_KIRIM_ASLI = 32L * 1024 * 1024

    private fun resAktif() = Perencana.resolusiAktif(maksimal, resIdx)
    /** Ringan adalah bawaan; mati bila pengguna memilih Maksimal atau kualitas asli. */
    private fun hemat() = !maksimal && resIdx != Perencana.RES_ASLI
    private var trekAudioSumber = 1
    private fun fpsAktif() = Perencana.fpsAktif(maksimal, fpsIdx)
    private var fpsIdx = 0
    private var aiIdx = 0
    private var fpsAsli = 0f
    // Metadata sumber untuk menghindari encode ulang pada MP4/AVC yang sudah layak.
    private var mimeKontainerSumber = ""
    private var mimeVideoSumber = ""
    private var mimeAudioSumber = ""
    private var ukuranSumberByte = 0L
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
    private var barisPreset: KChips? = null
    private var sbKej: SeekBar? = null
    private var kirimSetelah = false
    private var simpanSetelah = false
    private var prosesAktif = false
    private var terlihat = true
    private var player: ExoPlayer? = null
    private var vEfek: JernihEffect? = null
    private var vDeblok: DeblokEffect? = null
    private var tickVideo: Runnable? = null
    private var volAsli = 100
    private var asliMute = false
    private var faktorBr = 1.0
    private var kirimBox: LinearLayout? = null
    private var pbKirim: KProgress? = null
    private var pctTv: TextView? = null
    private var ketKirim: TextView? = null

    private val hijau = Tema.aksenTerang
    private val hijau2 = Tema.sian
    private val gelap = Tema.teks
    private val redup = Tema.teks2
    private val merah = Tema.rendah
    private val preset = listOf(Atur(46, 18, 30, 8, 8), Atur(45, 30, 45, 8, 10), Atur(95, 70, 15, 30, 0), Atur(55, 50, 65, 25, 18))

    private fun d(v: Int) = (v * resources.displayMetrics.density).toInt()
    private fun lp(w: Int, h: Int, wt: Float = 0f) = LinearLayout.LayoutParams(w, h, wt)
    private fun bulat(c: Int, r: Int, garis: Int = 0) = GradientDrawable().apply { setColor(c); cornerRadius = d(r).toFloat(); if (garis != 0) setStroke(d(1), garis) }
    private fun gradTombol(r: Int) = GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, intArrayOf(Tema.aksen, Tema.sian)).apply { cornerRadius = d(r).toFloat() }
    private fun kaca(r: Int = 24) = KacaDrawable(this, r.toFloat())
    /** [k] adalah pengali kekuatan dari Perencana: bit sempit berarti penajam dilunakkan dan noise diredam lebih banyak. */
    private fun efek(a: Atur, k: Float = 1f) = JernihEffect(a.tajam / 100f * 2.0f * k, min(1f, a.noise / 100f + (1f - k) * 0.15f), a.kontras / 100f * 0.4f, a.warna / 100f * 0.6f, a.detail / 100f * 1.3f * k)

    /**
     * Kekuatan penghalus kotak 0..1. Mengikuti slider "Kurangi noise" dan naik sendiri untuk sumber
     * beresolusi rendah (video kiriman yang sudah dikompres). Sumber di atas 1080p dilewati: kotak
     * kompresinya kecil relatif terhadap bingkai dan biaya GPU-nya besar.
     */
    private fun kuatDeblok(a: Atur): Float {
        // Nilai netral berarti jangan sentuh sumber sama sekali. Resolusi rendah saja bukan
        // bukti bahwa video perlu dihaluskan; deblocking yang tak perlu dapat mengaburkan tekstur.
        if (a.noise <= 0) return 0f
        if (vW > 0 && min(vW, vH) > 1080) return 0f
        val dasar = a.noise / 100f * 0.8f + if (vW > 0 && min(vW, vH) <= 720) 0.2f else 0f
        return dasar.coerceIn(0f, 1f)
    }

    override fun onCreate(b: Bundle?) {
        super.onCreate(b)
        Rupa.muat(this)
        window.setBackgroundDrawable(android.graphics.drawable.ColorDrawable(Tema.ink0))
        window.statusBarColor = Tema.ink0
        window.navigationBarColor = Tema.ink0
        if (Build.VERSION.SDK_INT >= 23) window.decorView.systemUiVisibility = View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR
        host = FrameLayout(this).apply { setBackgroundColor(Tema.ink0) }
        setContentView(host)
        aurora = AuroraView(this)
        host.addView(aurora, FrameLayout.LayoutParams(-1, -1))
        isi = FrameLayout(this).apply { fitsSystemWindows = true }
        host.addView(isi, FrameLayout.LayoutParams(-1, -1))
        konten = FrameLayout(this)
        isi.addView(konten, FrameLayout.LayoutParams(-1, -1))
        if (prefs.getBoolean("tertaut", false)) { linked = true; bukaTabTerakhir() } else splash()
        if (b == null) tampilPembuka()
        pewaktu.postDelayed({ if (!linked && layar == 0) connectScreen() }, 12000)
        thread { safe { Wa.start(filesDir.absolutePath, this) }; runOnUiThread { if (layar == 6 && !isFinishing) statusScreen() } }
    }

    override fun onResume() {
        super.onResume()
        Kirim.pendengar = { runOnUiThread { tampilProgres() } }
        tampilProgres()
        if (prefs.getBoolean("tertaut", false)) thread { try { Wa.pastikan() } catch (e: Throwable) {} }
    }

    override fun onDestroy() {
        Kirim.pendengar = null
        if (FpsKerja.pendengar === fpsPendengar) FpsKerja.pendengar = null
        batalEkspor()
        player?.release(); player = null; lepasPemutarHasil()
        anims.forEach { it.cancel() }
        super.onDestroy()
    }

    override fun onStart() { super.onStart(); terlihat = true }

    override fun onStop() { terlihat = false; player?.pause(); pemutarAsli?.pause(); pemutarHasil?.pause(); super.onStop() }

    override fun onBackPressed() {
        pembuka?.let { it.tutup(); return }
        if (layarHasil != null) { tutupHasil(); return }
        when (layar) {
            4 -> kembali()
            5 -> if (galeriKode != 0) naikFps() else mundur()
            6, 7, 8 -> mundur()
            9 -> naikFps()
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

    private fun masuk(vs: List<View>) {
        vs.forEachIndexed { i, v ->
            v.alpha = 0f; v.translationY = d(18).toFloat()
            v.animate().alpha(1f).translationY(0f).setStartDelay(i * 80L).setDuration(480).setInterpolator(DecelerateInterpolator()).start()
        }
    }

    private fun logo(ukuran: Int): View {
        val v = KLogo(this, R.drawable.logo)
        loop(v, View.TRANSLATION_Y, -d(3).toFloat(), d(3).toFloat(), 1800)
        return v
    }

    // ---------- kerangka layar ----------
    private fun screen(title: String?, scroll: Boolean = true, withInfo: Boolean = true, back: Boolean = false, nav: Int = -1, aksiKembali: () -> Unit = { kembali() }) {
        val arah = if (nav >= 0 && navAktif >= 0) (if (nav > navAktif) 1 else if (nav < navAktif) -1 else 0) else 0
        pudarkanLayarLama(arah)
        sembunyikanProses(); tutupHasil()
        anims.forEach { it.cancel() }; anims.clear()
        konten.removeAllViews()
        cmp = null; cmpBar = null; pill = null; lapBanding = null; ringkasan = null; prosesView = null; pbExport = null; modePreview = ModePreview.NONE
        for (i in sbs.indices) sbs[i] = null
        sbKej = null; barisPreset = null
        root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_HORIZONTAL
            clipChildren = false
            setPadding(d(18), d(12), d(18), if (nav >= 0) d(106) else d(12))
        }
        if (scroll) konten.addView(ScrollView(this).apply { isFillViewport = true; clipChildren = false; isVerticalScrollBarEnabled = false; overScrollMode = View.OVER_SCROLL_NEVER; addView(root) }, FrameLayout.LayoutParams(-1, -1))
        else konten.addView(root, FrameLayout.LayoutParams(-1, -1))
        if (title != null) {
            val bar = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
            if (back) {
                val tb = KTombolIkon(this, Ikon.KEMBALI)
                tb.setOnClickListener { aksiKembali() }
                bar.addView(tb, lp(d(44), d(44)).apply { rightMargin = d(12) })
            }
            bar.addView(TextView(this).apply { text = title; textSize = if (resources.configuration.screenWidthDp < 400) 18.5f else 21f; val tv = this; post { val lebar = tv.width - tv.paddingLeft - tv.paddingRight; val perlu = tv.paint.measureText(title); if (lebar > 0 && perlu > lebar) tv.setTextSize(android.util.TypedValue.COMPLEX_UNIT_PX, tv.textSize * lebar / perlu * 0.98f) }; setTextColor(gelap); typeface = Rupa.tebal; maxLines = 1; ellipsize = TextUtils.TruncateAt.END }, lp(0, -2, 1f))
            bar.addView(Rupa.seni(this, R.drawable.logo), lp(d(36), d(36)))
            root.addView(bar, lp(-1, -2))
        }
        if (withInfo) info = text("", 14f, redup)
        if (nav >= 0) tampilNav(nav) else sembunyiNav()
        masukkanLayarBaru(arah)
    }

    private fun text(s: String, size: Float, color: Int = gelap, parent: LinearLayout = root) = TextView(this).apply {
        typeface = Rupa.biasa
        text = s; textSize = size; setTextColor(color); gravity = Gravity.CENTER
        setPadding(0, d(6), 0, d(6)); parent.addView(this, lp(-1, -2))
    }

    private fun kartu(): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        background = KacaDrawable(this@MainActivity, 26f, Tema.kaca, 0, true)
        setPadding(d(18), d(14), d(18), d(24))
        root.addView(this, lp(-1, -2).apply { topMargin = d(12) })
    }

    private fun button(s: String, utama: Boolean = true, parent: LinearLayout = root, bobot: Float = 0f, ikon: Ikon? = null, f: () -> Unit): KButton =
        KButton(this, if (utama) Gaya.UTAMA else Gaya.KACA, ikon).apply {
            text = s
            setOnClickListener { f() }
            val l = if (bobot > 0f) lp(0, d(64), bobot) else lp(-1, d(64))
            l.topMargin = d(4)
            parent.addView(this, l)
        }

    /** [bungkus] = true menurunkan chip yang tidak muat ke baris berikutnya, jadi tidak ada yang terpotong di tepi layar. */
    private fun chips(nama: List<String>, pilih: Int, parent: LinearLayout = root, bungkus: Boolean = false, f: (Int) -> Unit): KChips {
        val k = KChips(this, nama, pilih, f, bungkus)
        if (bungkus) parent.addView(k, lp(-1, -2).apply { topMargin = d(4) })
        else parent.addView(HorizontalScrollView(this).apply {
            isHorizontalScrollBarEnabled = false; overScrollMode = View.OVER_SCROLL_NEVER; addView(k)
        }, lp(-1, -2).apply { topMargin = d(6) })
        return k
    }

    /** Judul bagian di panel: huruf kapital kecil berwarna lembut, jarak konsisten antar bagian. */
    private fun bagian(parent: LinearLayout, judul: String) {
        parent.addView(TextView(this).apply {
            text = judul.uppercase(); textSize = 10.5f; typeface = Rupa.tebal; letterSpacing = 0.1f
            setTextColor(Tema.teks3); setPadding(d(2), 0, 0, 0)
        }, lp(-1, -2).apply { topMargin = if (parent.childCount == 0) d(10) else d(20) })
    }

    private fun petunjuk(s: String, parent: LinearLayout): TextView =
        text(s, 12f, redup, parent).apply { gravity = Gravity.START; setPadding(d(2), d(6), 0, d(2)) }

    private fun slider(p: LinearLayout, nama: String, awal: Int, maks: Int = 100, fmt: (Int) -> String = { "$it" },
                       onVal: (Int) -> Unit, onStop: () -> Unit = {}): SeekBar {
        val row = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
        val v = TextView(this).apply {
            text = fmt(awal); setTextColor(Tema.aksen); textSize = 12f; typeface = Rupa.tebal; gravity = Gravity.CENTER
            setPadding(d(10), d(3), d(2), d(3))
        }
        row.addView(TextView(this).apply { text = nama; setTextColor(gelap); textSize = 14f; typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL) }, lp(0, -2, 1f))
        row.addView(v)
        p.addView(row, lp(-1, -2).apply { topMargin = d(12) })
        val sb = KSlider(this).apply {
            max = maks; progress = awal
            setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
                override fun onProgressChanged(s: SeekBar, pr: Int, user: Boolean) { v.text = fmt(pr); onVal(pr) }
                override fun onStartTrackingTouch(s: SeekBar) {}
                override fun onStopTrackingTouch(s: SeekBar) { onStop() }
            })
        }
        p.addView(sb, lp(-1, -2))
        return sb
    }

    private fun tabBar(nama: List<String>, pilih: Int, f: (Int) -> Unit): View = KTab(this, nama, pilih, f)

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
        root.addView(logo(110), lp(d(110), d(110)))
        text("Pixora", 32f).typeface = Rupa.tebal
        info = text("Menyambungkan WhatsApp...", 14f, redup)
    }

    private fun langkah(n: Int): View = KLangkah(this, n)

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

    private fun kotakInput(): KacaDrawable = KacaDrawable(this, 18f, Tema.kacaKuat)

    private fun connectScreen() {
        layar = 1
        screen(null, scroll = true, withInfo = false)
        val lg = KGerak(this, R.raw.g_link, R.drawable.still_link)
        root.addView(lg, lp(d(240), d(240)))
        val judul = text("Tautkan WhatsApp", 24f).apply { typeface = Rupa.tebal }
        val sub = text("Data tautan hanya disimpan di HP-mu.", 13.5f, redup)
        val k = kartu()
        text("Nomor WhatsApp", 13f, redup, k).apply { gravity = Gravity.START; typeface = Rupa.tebal }
        val baris = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
        baris.addView(TextView(this).apply { text = "+62"; textSize = 16f; typeface = Rupa.tebal; setTextColor(gelap); gravity = Gravity.CENTER; background = kotakInput() }, lp(d(64), d(54)))
        val bg = kotakInput()
        val et = EditText(this).apply {
            hint = "812 3456 7890"; textSize = 17f; setTextColor(gelap); setHintTextColor(Tema.teks3); setSingleLine()
            inputType = InputType.TYPE_CLASS_PHONE
            setPadding(d(16), 0, d(16), 0)
            background = bg
            setOnFocusChangeListener { _, ada -> bg.fokus = if (ada) 1f else 0f }
        }
        baris.addView(et, lp(0, d(54), 1f).apply { leftMargin = d(10) })
        k.addView(baris, lp(-1, -2).apply { topMargin = d(10) })
        info = text("", 13f, merah)
        lateinit var tb: KButton
        tb = button("Minta kode tautan", true, root, 0f, Ikon.KIRIM) {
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
        val petunjukKode = kartu()
        text("Masukkan kode di HP-mu", 15f, gelap, petunjukKode).apply { gravity = Gravity.START; typeface = Rupa.tebal }
        text("WhatsApp, Perangkat tertaut, Tautkan dengan nomor telepon.", 13f, redup, petunjukKode).gravity = Gravity.START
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
        screen("Tautkan WhatsApp", scroll = true, withInfo = false, back = true, aksiKembali = { hentiLayanan(); connectScreen() })
        root.addView(KGerak(this, R.raw.g_link, R.drawable.still_link), lp(d(190), d(190)))
        val kk = kartu()
        text("Masukkan kode di HP-mu", 16f, gelap, kk).typeface = Rupa.tebal
        text("Kode tautan untuk +$nomor", 13f, redup, kk).typeface = Rupa.tebal
        val baris = LinearLayout(this).apply { gravity = Gravity.CENTER; clipChildren = false }
        val huruf = kode.replace("-", "").uppercase()
        huruf.forEachIndexed { i, ch ->
            if (i == 4) baris.addView(View(this).apply { background = bulat(Tema.teks3, 2) }, lp(d(10), d(3)).apply { leftMargin = d(2); rightMargin = d(2) })
            val kotak = TextView(this).apply {
                text = ch.toString(); textSize = 24f; typeface = Rupa.tebal; setTextColor(Tema.sian); gravity = Gravity.CENTER
                background = KacaDrawable(this@MainActivity, 14f, Tema.kacaKuat)
            }
            baris.addView(kotak, lp(d(36), d(50)).apply { leftMargin = d(3); rightMargin = d(3) })
            loop(kotak, View.TRANSLATION_Y, 0f, -d(3).toFloat(), 1300, i * 110L)
        }
        kk.addView(baris, lp(-1, -2).apply { topMargin = d(14); bottomMargin = d(12) })
        val jalur = KProgress(this)
        jalur.set(100)
        kk.addView(jalur, lp(-1, d(6)))
        val cd = ValueAnimator.ofInt(100, 0).apply { duration = 120_000; interpolator = android.view.animation.LinearInterpolator(); addUpdateListener { jalur.set(it.animatedValue as Int) } }
        cd.start(); anims.add(cd)
        val br = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
        br.addView(TextView(this).apply { text = "Berlaku sebentar. Minta kode baru bila ditolak."; textSize = 12f; setTextColor(redup) }, lp(0, -2, 1f))
        br.addView(KButton(this, Gaya.KACA).apply {
            text = "Salin kode"
            setOnClickListener {
                (getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).setPrimaryClip(ClipData.newPlainText("kode", huruf))
                Toast.makeText(this@MainActivity, "Kode disalin", Toast.LENGTH_SHORT).show(); getar(longArrayOf(0, 30))
            }
        }, lp(d(116), d(48)))
        kk.addView(br, lp(-1, -2).apply { topMargin = d(8) })
        val lk = kartu()
        text("Di HP-mu", 13f, redup, lk).apply { gravity = Gravity.START; typeface = Rupa.tebal }
        listOf("Buka WhatsApp, lalu ketuk menu Perangkat tertaut.", "Ketuk Tautkan perangkat, lalu pilih Tautkan dengan nomor telepon.", "Masukkan kode di atas, lalu kembali ke Pixora. Pixora tetap berjalan menunggumu.").forEachIndexed { i, t ->
            val r = LinearLayout(this)
            r.addView(TextView(this).apply { text = "${i + 1}"; textSize = 13f; typeface = Rupa.tebal; setTextColor(Color.WHITE); gravity = Gravity.CENTER; background = gradTombol(14) }, lp(d(28), d(28)))
            r.addView(TextView(this).apply { text = t; textSize = 14f; setTextColor(gelap); setPadding(d(12), d(2), 0, 0) }, lp(0, -2, 1f))
            lk.addView(r, lp(-1, -2).apply { topMargin = d(12) })
        }
        val tip = kartu()
        text("HP Xiaomi atau sejenisnya", 13f, redup, tip).apply { gravity = Gravity.START; typeface = Rupa.tebal }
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
        root.addView(langkah(2), lp(-1, -2).apply { topMargin = d(8) })
        lateinit var ulang: KButton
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
        pill?.let { it.teks = if (terhubung) "Terhubung" else "Menyambungkan..."; it.hidup = terhubung }
    }

    private fun home() {
        catatTab(0)
        if (!linked) { connectScreen(); return }
        layar = 3
        screen(null, scroll = true, withInfo = false, nav = 0)
        val atas = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL; clipChildren = false }
        atas.addView(logo(46), lp(d(46), d(46)))
        val nama = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(d(8), 0, 0, 0) }
        nama.addView(TextView(this).apply { text = "Pixora"; textSize = 21f; typeface = Rupa.tebal; setTextColor(gelap); includeFontPadding = false })
        nama.addView(TextView(this).apply { text = "Penjernih video"; maxLines = 1; textSize = 12f; typeface = Rupa.biasa; setTextColor(redup) })
        atas.addView(nama, lp(0, -2, 1f))
        val pl = KPill(this)
        pill = pl
        updatePill()
        atas.addView(pl, lp(-2, d(34)))
        root.addView(atas, lp(-1, -2))
        val judul = TextView(this).apply {
            val s = SpannableString("Video\nStatus-mu,\nkini jernih.")
            val aw = s.indexOf("kini")
            s.setSpan(ForegroundColorSpan(Tema.aksen), aw, s.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            text = s; textSize = if (resources.configuration.screenWidthDp < 380) 26f else 29f; typeface = Rupa.tebal; setTextColor(gelap); includeFontPadding = false
        }
        val hero = FrameLayout(this).apply { clipChildren = false }
        val sisiHero = d((resources.configuration.screenWidthDp * 0.50f).toInt().coerceIn(150, 194))
        hero.addView(KVideoIkon(this, R.raw.v_home, R.drawable.poster_home), FrameLayout.LayoutParams(sisiHero, sisiHero, Gravity.END or Gravity.CENTER_VERTICAL).apply { rightMargin = -d(8) })
        hero.addView(judul, FrameLayout.LayoutParams(-2, -2, Gravity.START or Gravity.CENTER_VERTICAL))
        root.addView(hero, lp(-1, d(194)).apply { topMargin = d(4) })
        val sub = TextView(this).apply { text = "Resolusi dan bitrate pas,\ntidak burik di WhatsApp."; textSize = 13.5f; typeface = Rupa.biasa; setTextColor(redup) }
        root.addView(sub, lp(-1, -2).apply { bottomMargin = d(6) })
        val b1 = button("Pilih video", true, root, 0f, Ikon.VIDEO) { galeri(2) }
        val b2 = Rupa.barisPilih(this, R.drawable.fit_image, "Pilih foto", "Dijernihkan dengan AI") { galeri(1) }
        root.addView(b2, lp(-1, -2).apply { topMargin = d(6) })
        val jdlFitur = TextView(this).apply { text = "Fitur penjernih"; textSize = 15f; typeface = Rupa.tebal; setTextColor(gelap) }
        root.addView(jdlFitur, lp(-1, -2).apply { topMargin = d(14) })
        val fitur = LinearLayout(this)
        listOf(
            Triple(R.drawable.fit_link, "Anti burik", "Tanpa halo"),
            Triple(R.drawable.nav_fps, "Bitrate cerdas", "Otomatis"),
            Triple(R.drawable.nav_galeri, "AI Foto", "Di HP-mu")
        ).forEachIndexed { i, (ik, jd, kt) -> fitur.addView(Rupa.fitur(this, ik, jd, kt), lp(0, -1, 1f).apply { if (i > 0) leftMargin = d(8) }) }
        root.addView(fitur, lp(-1, -2).apply { topMargin = d(8) })
        root.addView(View(this), lp(1, 0, 1f))
        val ket = text("Baru diunggah saat kamu menekan Kirim.", 12f, redup)
        ket.setPadding(0, d(8), 0, 0)
        val panduan = text("Bingung? Lihat panduan \u203A", 13f, Tema.aksen)
        panduan.typeface = Rupa.tebal; panduan.setPadding(0, d(10), 0, d(10))
        panduan.setOnClickListener { bukaWebsite("#cara") }
        masuk(listOf(atas, judul, sub, b1, b2, fitur, ket, panduan))
    }

    /** Item bilah bawah: 0 Beranda, 1 Galeri, 2 Status, 3 Tentang. */
    private var pembuka: KPembuka? = null

    private fun tampilPembuka() {
        if (pembuka != null) return
        val p = KPembuka(this) {
            pembuka?.let { host.removeView(it) }; pembuka = null
            warnaBilah(Tema.ink0, true)
        }
        pembuka = p
        warnaBilah(Color.parseColor("#0038C8"), false)
        window.navigationBarColor = Color.parseColor("#3590F4")
        host.addView(p, FrameLayout.LayoutParams(-1, -1))
    }

    private fun warnaBilah(warna: Int, terang: Boolean) {
        window.statusBarColor = warna; window.navigationBarColor = warna
        if (Build.VERSION.SDK_INT >= 23) window.decorView.systemUiVisibility =
            if (terang) View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR else 0
    }

    /** Urutan tab yang pernah dibuka; tombol kembali menelusurinya mundur. */
    private val riwayat = ArrayList<Int>()

    private fun catatTab(i: Int) {
        if (riwayat.isEmpty() && i != 0) riwayat.add(0)
        riwayat.remove(i)
        riwayat.add(i)
        prefs.edit().putInt("tabTerakhir", i).apply()
    }

    private fun bukaTab(i: Int) {
        when (i) { 1 -> galeri(0); 2 -> statusScreen(); 3 -> naikFps(); 4 -> tentang(); else -> home() }
    }

    private fun bukaTabTerakhir() = bukaTab(prefs.getInt("tabTerakhir", 0))

    private fun mundur() {
        if (riwayat.isNotEmpty()) riwayat.removeAt(riwayat.lastIndex)
        bukaTab(riwayat.lastOrNull() ?: 0)
    }

    private fun navPilih(i: Int): Boolean {
        when (i) {
            0 -> if (layar != 3) home() else return false
            1 -> if (layar != 5 || galeriKode != 0) galeri(0) else return false
            2 -> if (layar != 6) statusScreen() else return false
            3 -> if (layar != 8) naikFps() else return false
            else -> if (layar != 7) tentang() else return false
        }
        return true
    }

    private var tiraiNav: View? = null

    private fun tampilNav(aktif: Int) {
        var bar = navBar
        if (bar == null) {
            bar = KNavBar(this, listOf(Ikon.BERANDA to "Beranda", Ikon.GALERI to "Galeri", Ikon.RIWAYAT to "Status", Ikon.VIDEO to "FPS", Ikon.INFO to "Tentang"), aktif) { navPilih(it) }
            bar.sumber = konten
            val t = View(this).apply { background = GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM, intArrayOf(Tema.alpha(Tema.ink0, 0f), Tema.ink0, Tema.ink0)) }
            isi.addView(t, FrameLayout.LayoutParams(-1, d(86), Gravity.BOTTOM))
            tiraiNav = t
            isi.addView(bar, FrameLayout.LayoutParams(-1, -2, Gravity.BOTTOM).apply { setMargins(d(14), 0, d(14), d(4)) })
            navBar = bar
        }
        tiraiNav?.visibility = View.VISIBLE
        val sedangTersembunyi = bar.visibility != View.VISIBLE || navAktif < 0
        bar.animate().cancel()
        bar.visibility = View.VISIBLE
        // Bilah tetap hidup antar layar, jadi penandanya meluncur ke tab baru, bukan muncul ulang.
        bar.pilih(aktif, animasi = !sedangTersembunyi)
        if (sedangTersembunyi) {
            bar.alpha = 0f; bar.translationY = d(90).toFloat()
            bar.animate().alpha(1f).translationY(0f).setStartDelay(80).setDuration(320).setInterpolator(DecelerateInterpolator()).start()
        }
        navAktif = aktif
    }

    private fun sembunyiNav() {
        val bar = navBar ?: return
        if (navAktif < 0) return
        navAktif = -1
        tiraiNav?.visibility = View.GONE
        bar.animate().cancel()
        bar.animate().alpha(0f).translationY(d(90).toFloat()).setDuration(220).setInterpolator(DecelerateInterpolator())
            .withEndAction { if (navAktif < 0) bar.visibility = View.GONE }.start()
    }

    private val mulus = android.view.animation.PathInterpolator(0.2f, 0.9f, 0.2f, 1f)

    /** Layar lama memudar cepat sambil bergeser sedikit (cuplikan bitmap), supaya tidak bertumpuk dengan layar baru. */
    private fun pudarkanLayarLama(arah: Int) {
        if (konten.childCount == 0 || konten.width == 0 || konten.height == 0) return
        try {
            val bmp = Bitmap.createBitmap(konten.width, konten.height, Bitmap.Config.ARGB_8888)
            konten.draw(android.graphics.Canvas(bmp))
            val iv = ImageView(this).apply { setImageBitmap(bmp); isClickable = false }
            isi.addView(iv, isi.indexOfChild(konten) + 1, FrameLayout.LayoutParams(-1, -1))
            iv.animate().alpha(0f).translationX(-arah * d(44).toFloat()).scaleX(0.98f).scaleY(0.98f).setDuration(300).setInterpolator(mulus)
                .withEndAction { isi.removeView(iv); bmp.recycle() }.start()
        } catch (e: Throwable) { /* tanpa animasi keluar bila memori tidak cukup */ }
    }

    /** Layar baru masuk sedikit tertunda dari arah tab dituju (atau naik sedikit bila bukan perpindahan tab). */
    private fun masukkanLayarBaru(arah: Int) {
        val wadah = konten.getChildAt(0) ?: return
        wadah.alpha = 0f
        if (arah != 0) wadah.translationX = arah * d(44).toFloat() else wadah.translationY = d(14).toFloat()
        wadah.scaleX = 0.98f; wadah.scaleY = 0.98f
        wadah.animate().alpha(1f).translationX(0f).translationY(0f).scaleX(1f).scaleY(1f).setStartDelay(50).setDuration(500)
            .setInterpolator(mulus).start()
    }

    /** Hero mengisi ruang layar: sekitar 30% tinggi layar, dibatasi 200 sampai 320 dp. */
    private fun tinggiHero(): Int {
        val tinggiDp = resources.displayMetrics.heightPixels / resources.displayMetrics.density
        return d((tinggiDp * 0.30f).coerceIn(200f, 320f).toInt())
    }

    private fun resetMedia() {
        cmpFile = null; out = null; volAsli = 100; asliMute = false
        // Jangan bawa koreksi bitrate dari ekspor media sebelumnya ke video yang baru dipilih.
        faktorBr = 1.0; kirimSetelah = false; simpanSetelah = false
        mimeKontainerSumber = ""; mimeVideoSumber = ""; mimeAudioSumber = ""; ukuranSumberByte = 0L
    }

    // ---------- status terkirim dan hapus ----------
    private fun waktuLalu(detik: Long): String {
        val m = (System.currentTimeMillis() / 1000 - detik) / 60
        return when {
            m < 1 -> "baru saja"
            m < 60 -> "$m menit lalu"
            else -> "${m / 60} jam ${m % 60} menit lalu"
        }
    }

    private fun daftarStatus(): List<Triple<String, Long, Pair<Boolean, Int>>> = try {
        val a = org.json.JSONArray(Wa.riwayat())
        (0 until a.length()).map { val o = a.getJSONObject(it); Triple(o.getString("id"), o.getLong("waktu"), Pair(o.getBoolean("video"), o.getInt("n"))) }
    } catch (e: Throwable) { emptyList() }

    private fun statusScreen() {
        catatTab(2)
        layar = 6
        screen("Status terkirim", scroll = true, withInfo = true, back = true, nav = 2, aksiKembali = { mundur() })
        root.removeView(info)
        root.addView(KGerak(this, R.raw.g_sent, R.drawable.still_sent), lp(d(220), d(220)))
        info.text = "Status aktif 24 jam. Di sini kamu bisa menariknya lebih cepat."
        info.gravity = Gravity.START
        root.addView(info, lp(-1, -2))
        val daftar = daftarStatus()
        if (daftar.isEmpty()) {
            text("Belum ada status dari Pixora yang masih aktif.", 14f, redup, kartu())
            return
        }
        for ((id, waktu, meta) in daftar) {
            val k = kartu()
            val r = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
            r.addView(Rupa.seni(this, if (meta.first) R.drawable.fit_video else R.drawable.fit_image), lp(d(52), d(52)))
            val t = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(d(12), 0, d(8), 0) }
            t.addView(TextView(this).apply { text = if (meta.first) "Video" else "Foto"; textSize = 15f; typeface = Rupa.tebal; setTextColor(gelap) })
            t.addView(TextView(this).apply { text = "${waktuLalu(waktu)} \u00B7 sekitar ${meta.second} kontak"; textSize = 12.5f; typeface = Rupa.biasa; setTextColor(redup) })
            r.addView(t, lp(0, -2, 1f))
            val h = KSampah(this)
            h.setOnClickListener { hapusStatus(id, meta.second) { statusScreen() } }
            r.addView(h, lp(d(44), d(44)))
            k.addView(r, lp(-1, -2))
        }
    }

    // ---------- Naikkan FPS (Beta) ----------
    private var fpsUri: Uri? = null
    private var fpsNama = ""
    private var fpsInfo: FpsBaca.Info? = null
    private var fpsThumb: Bitmap? = null
    private var fpsTargetIdx = 0
    private var fpsResIdx = 0
    private var fpsRasioIdx = 0
    private var fpsIsi = true
    private var fpsRasioKustom: Pair<Int, Int>? = null
    private var fpsRender: (() -> Unit)? = null
    private var fpsRenderGaleri: (() -> Unit)? = null
    private var fpsHasilTampil: FpsKerja.Hasil? = null
    private var fpsAdp: GaleriAdapter? = null
    private val fpsKemampuan = HashMap<String, String>()

    /** Dipanggil [FpsKerja] dari thread mana pun; hanya layar yang sedang tampil yang digambar ulang. */
    private val fpsPendengar: () -> Unit = {
        runOnUiThread {
            when (layar) {
                8 -> fpsRender?.invoke()
                9 -> fpsRenderGaleri?.invoke()
            }
        }
    }

    private val fpsTarget = intArrayOf(60, 90, 120)
    private val fpsSisi = intArrayOf(0, 480, 720, 1080, 1440, 2160)
    private val fpsRasioNama = listOf("Asli", "9:16", "1:1", "4:5", "5:4", "3:4", "4:3", "2:3", "3:2", "16:9", "21:9", "1:2", "2:1", "Kustom")
    private val fpsRasioNilai = listOf(0 to 0, 9 to 16, 1 to 1, 4 to 5, 5 to 4, 3 to 4, 4 to 3, 2 to 3, 3 to 2, 16 to 9, 21 to 9, 1 to 2, 2 to 1, 0 to 0)

    private fun rasioSekarang(): Pair<Int, Int> =
        if (fpsRasioIdx == fpsRasioNama.size - 1) (fpsRasioKustom ?: (0 to 0)) else fpsRasioNilai[fpsRasioIdx]

    private fun tolakSibuk() =
        Toast.makeText(this, "Tunggu video yang sedang diolah selesai, atau batalkan dulu.", Toast.LENGTH_SHORT).show()

    private fun naikFps() {
        catatTab(3)
        layar = 8
        screen("Naikkan FPS (Beta)", scroll = true, withInfo = false, back = true, nav = 3, aksiKembali = { mundur() })
        root.addView(Rupa.seni(this, R.drawable.art_fps), lp(-1, d(190)))
        FpsKerja.pendengar = fpsPendengar
        fpsRenderGaleri = null

        root.addView(Rupa.barisPilih(this, R.drawable.nav_galeri, "Pilih dari galeri Pixora", "Video hasil buatan Pixora") { if (FpsKerja.aktif) tolakSibuk() else galeriPixoraFps() }, lp(-1, -2))
        root.addView(Rupa.barisPilih(this, R.drawable.fit_video, "Pilih dari berkas lain", "Video dari folder mana pun") { if (FpsKerja.aktif) tolakSibuk() else galeri(2, 7) }, lp(-1, -2).apply { topMargin = d(8) })
        root.addView(Rupa.barisPilih(this, R.drawable.fit_wand, "Cek fps video apa pun", "Baca fps tanpa mengolah") { galeri(2, 8) }, lp(-1, -2).apply { topMargin = d(8) })
        val ketSumber = text("", 13f, gelap)
        ketSumber.gravity = Gravity.START
        ketSumber.text = fpsInfo?.let { "Video dipilih: ${if (fpsNama.isNotEmpty()) fpsNama + "\n" else ""}${it.ringkas()}" } ?: "Belum ada video dipilih."

        val kOpsi = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        root.addView(kOpsi, lp(-1, -2))
        val sim = KRasioSim(this)
        kOpsi.addView(sim, lp(-1, d(250)))
        sim.visibility = if (fpsInfo == null) View.GONE else View.VISIBLE
        val ketDukung = text("", 12f, redup, kOpsi)
        ketDukung.gravity = Gravity.START
        fun segarkan() {
            val info = fpsInfo
            val (rw, rh) = rasioSekarang()
            val ws = info?.lebar ?: 1080
            val hs = info?.tinggi ?: 1920
            val (w, h) = NaikFpsRumus.ukuranKeluaran(ws, hs, rw, rh, fpsSisi[fpsResIdx])
            val nama = if (rw > 0 && rh > 0) "$rw:$rh" else "rasio asli"
            sim.set(fpsThumb, ws, hs, w, h, fpsIsi, "$w x $h, $nama, ${if (fpsIsi) "isi" else "pas"}")
            if (info == null) { ketDukung.text = "Pilih video dulu untuk melihat kemampuan HP."; return }
            val fps = fpsTarget[fpsTargetIdx]
            var dasar = "Hasil: ${w}x$h pada $fps fps (dari ${"%.1f".format(info.ukur.fpsRata)} fps). "
            if (info.ukur.fpsRata >= fps - 1.0) dasar += "Video ini sudah mendekati atau melebihi fps tujuan. "
            val kunciUji = "${info.lebar}x${info.tinggi}|$rw:$rh|${fpsSisi[fpsResIdx]}|$fps"
            val tersimpan = fpsKemampuan[kunciUji]
            if (tersimpan != null) { ketDukung.text = dasar + tersimpan; return }
            if (FpsKerja.aktif) { ketDukung.text = dasar + "Pemeriksaan kemampuan HP ditunda selama ada video yang diolah."; return }
            ketDukung.text = dasar + "Menguji kemampuan HP..."
            val opsiUji = PenaikFps.Opsi(fps, fpsSisi[fpsResIdx], rw, rh, fpsIsi)
            thread {
                val ringkas = try { PenaikFps(this).ringkasKemampuan(info.lebar, info.tinggi, opsiUji) } catch (e: Throwable) { "Pengujian kemampuan gagal: ${e.message}" }
                fpsKemampuan[kunciUji] = ringkas
                runOnUiThread { if (layar == 8) ketDukung.text = dasar + ringkas }
            }
        }
        text("FPS tujuan", 14f, gelap, kOpsi).gravity = Gravity.START
        chips(listOf("60", "90", "120"), fpsTargetIdx, kOpsi) { fpsTargetIdx = it; segarkan() }
        text("Resolusi (sisi pendek)", 14f, gelap, kOpsi).gravity = Gravity.START
        chips(listOf("Asli", "480", "720", "1080", "1440", "4K"), fpsResIdx, kOpsi, true) { fpsResIdx = it; segarkan() }
        text("Rasio layar", 14f, gelap, kOpsi).gravity = Gravity.START
        val pendek = listOf(0, 1, 9, fpsRasioNama.size - 1)
        val semua = fpsRasioIdx !in pendek
        val tampil = if (semua) fpsRasioNama.indices.toList() else pendek
        val label = tampil.map { fpsRasioNama[it] } + if (semua) emptyList() else listOf("Lainnya")
        val wadahRasio = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        kOpsi.addView(wadahRasio, lp(-1, -2))
        fun pilihRasio(i: Int) {
            if (i == fpsRasioNama.size - 1) dialogRasioKustom { naikFps() } else { val dulu = fpsRasioIdx; fpsRasioIdx = i; if ((dulu == 0) != (i == 0)) naikFps() else segarkan() }
        }
        chips(label, tampil.indexOf(fpsRasioIdx), wadahRasio, true) { p ->
            if (p < tampil.size) pilihRasio(tampil[p])
            else { wadahRasio.removeAllViews(); chips(fpsRasioNama, fpsRasioIdx, wadahRasio, true) { pilihRasio(it) } }
        }
        text("Bila HP tidak sanggup ukuran yang dipilih, Pixora otomatis menurunkan resolusi dan menjaga fps tujuan.", 12f, redup, kOpsi).gravity = Gravity.START
        if (fpsRasioIdx != 0) {
            text("Bila rasio berbeda dari video", 14f, gelap, kOpsi).gravity = Gravity.START
            chips(listOf("Isi (potong)", "Pas (bar hitam)"), if (fpsIsi) 0 else 1, kOpsi, true) { fpsIsi = it == 0; segarkan() }
        }
        segarkan()

        val kAksi = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        root.addView(kAksi, lp(-1, -2))
        val proses = KProsesFps(this)
        proses.visibility = View.GONE
        kAksi.addView(proses, lp(-1, d(240)).apply { bottomMargin = d(8) })
        val status = text("", 13f, gelap, kAksi)
        status.gravity = Gravity.START
        val tombolMulai = button("Mulai naikkan FPS", true, kAksi, 0f, Ikon.KILAT) {}
        val tombolBatal = button("Batalkan", false, kAksi, 0f, Ikon.KEMBALI) {}
        val kHasil = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        kAksi.addView(kHasil, lp(-1, -2))
        tombolMulai.setOnClickListener { mulaiNaikFps() }
        tombolBatal.setOnClickListener { FpsKerja.batal = true; status.text = "Membatalkan..." }

        fpsHasilTampil = null
        fpsRender = {
            val t = FpsKerja.tahap
            proses.visibility = if (t == FpsKerja.Tahap.JALAN) View.VISIBLE else View.GONE
            if (t == FpsKerja.Tahap.JALAN) proses.set(FpsKerja.thumb ?: fpsThumb, FpsKerja.persen, FpsKerja.teks, "Sedang diolah: ${FpsKerja.namaSumber}")
            tombolMulai.visibility = if (t == FpsKerja.Tahap.JALAN) View.GONE else View.VISIBLE
            tombolBatal.visibility = if (t == FpsKerja.Tahap.JALAN) View.VISIBLE else View.GONE
            status.setOnClickListener(null)
            status.isClickable = false
            when (t) {
                FpsKerja.Tahap.JALAN -> {
                    if (!FpsKerja.batal) status.text = "Aman ditinggal: proses terus berjalan walau kamu pindah tab atau keluar dari aplikasi."
                    if (fpsHasilTampil != null) { kHasil.removeAllViews(); fpsHasilTampil = null }
                }
                FpsKerja.Tahap.GAGAL -> {
                    status.text = FpsKerja.pesanGagal + if (FpsKerja.detailGagal.isNotEmpty()) "\nKetuk untuk detail teknis." else ""
                    if (FpsKerja.detailGagal.isNotEmpty()) {
                        val detail = FpsKerja.detailGagal
                        status.setOnClickListener { tampilkanDetailGalatEkspor(detail) }
                        status.isClickable = true
                    }
                    kHasil.removeAllViews(); fpsHasilTampil = null
                }
                FpsKerja.Tahap.SELESAI -> {
                    val h = FpsKerja.hasil
                    if (h != null && h !== fpsHasilTampil) { fpsHasilTampil = h; tampilHasilNaikFps(status, kHasil, h) }
                }
                FpsKerja.Tahap.KOSONG -> { status.text = ""; kHasil.removeAllViews(); fpsHasilTampil = null }
            }
        }
        fpsRender?.invoke()
        text("Eksperimen: frame baru dibuat dari gerakan video dan diproses di latar. Hasil disimpan ke galeri, tidak dikirim ke WhatsApp.", 12f, redup)
    }

    private fun galeriPixoraFps() {
        layar = 9
        screen("Video buatan Pixora", scroll = false, withInfo = false, back = true, nav = 3, aksiKembali = { naikFps() })
        FpsKerja.pendengar = fpsPendengar
        fpsRender = null
        if (!izinMedia()) {
            val k = kartu()
            text("Pixora butuh izin membaca video agar bisa menampilkan hasil buatannya di sini.", 14f, gelap, k)
            button("Beri izin", true, k) { mintaIzin() }
            button("Cari lewat berkas", false, k) { pick("video/*", 7) }
            return
        }
        text("Pilih video hasil Pixora yang mau dinaikkan fps-nya.", 13f, redup)
        val tile = KProsesFps(this)
        tile.ringkas = true
        tile.visibility = View.GONE
        root.addView(tile, lp(-1, d(130)).apply { topMargin = d(8) })
        val sisi = (resources.displayMetrics.widthPixels - d(36) - 2 * d(4)) / 3
        val adp = GaleriAdapter(this, emptyList(), sisi)
        fpsAdp = adp
        val grid = GridView(this).apply {
            numColumns = 3; horizontalSpacing = d(4); verticalSpacing = d(4)
            stretchMode = GridView.STRETCH_COLUMN_WIDTH
            selector = android.graphics.drawable.ColorDrawable(Color.TRANSPARENT)
            adapter = adp
            isVerticalScrollBarEnabled = false
            setOnItemClickListener { _, v, pos, _ ->
                val item = adp.data[pos]
                adp.tandai(v) { if (FpsKerja.aktif) tolakSibuk() else { fpsPilih(item.uri); naikFps() } }
            }
        }
        root.addView(grid, lp(-1, 0, 1f).apply { topMargin = d(8) })
        kosongTv = text("Memuat video Pixora...", 13f, redup)
        var terakhir = FpsKerja.tahap
        fun muat() {
            thread {
                val data = GaleriData.muatPixora(this)
                runOnUiThread {
                    if (layar == 9) {
                        adp.data = data; adp.ulang(); adp.notifyDataSetChanged()
                        kosongTv?.text = if (data.isEmpty()) "Belum ada video buatan Pixora. Jernihkan video dulu, lalu hasilnya muncul di sini." else ""
                    }
                }
            }
        }
        fpsRenderGaleri = {
            val t = FpsKerja.tahap
            tile.visibility = if (t == FpsKerja.Tahap.JALAN) View.VISIBLE else View.GONE
            if (t == FpsKerja.Tahap.JALAN) tile.set(FpsKerja.thumb, FpsKerja.persen, FpsKerja.teks, "Sedang diolah: ${FpsKerja.namaSumber}")
            if (t != terakhir && t == FpsKerja.Tahap.SELESAI) muat()   // hasil baru langsung muncul di daftar
            terakhir = t
        }
        fpsRenderGaleri?.invoke()
        muat()
    }

    private fun dialogRasioKustom(selesai: () -> Unit) {
        val baris = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL; gravity = Gravity.CENTER; setPadding(d(8), d(8), d(8), d(8)) }
        fun isian(petunjuk: String) = android.widget.EditText(this).apply {
            inputType = android.text.InputType.TYPE_CLASS_NUMBER
            hint = petunjuk
            gravity = Gravity.CENTER
            filters = arrayOf(android.text.InputFilter.LengthFilter(3))
            setTextColor(gelap)
        }
        val a = isian("Lebar")
        val b = isian("Tinggi")
        baris.addView(a, lp(0, -2, 1f))
        baris.addView(TextView(this).apply { text = " : "; textSize = 20f; setTextColor(gelap) }, lp(-2, -2))
        baris.addView(b, lp(0, -2, 1f))
        PixDialog.Builder(this).setTitle("Rasio kustom")
            .setMessage("Masukkan perbandingan lebar : tinggi, misalnya 7 : 5.")
            .setView(baris)
            .setPositiveButton("Pakai") { _, _ ->
                val x = a.text.toString().toIntOrNull()
                val y = b.text.toString().toIntOrNull()
                if (x != null && y != null && x in 1..100 && y in 1..100) {
                    fpsRasioKustom = x to y
                    fpsRasioIdx = fpsRasioNama.size - 1
                } else {
                    Toast.makeText(this, "Isi dua angka antara 1 dan 100.", Toast.LENGTH_LONG).show()
                }
                selesai()
            }
            .setNegativeButton("Batal") { _, _ -> selesai() }
            .show()
    }

    private fun namaBerkas(u: Uri): String {
        try {
            contentResolver.query(u, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
                if (c.moveToFirst()) { val n = c.getString(0); if (!n.isNullOrEmpty()) return n }
            }
        } catch (e: Throwable) { }
        return u.lastPathSegment ?: "video"
    }

    private fun fpsPilih(u: Uri) {
        fpsUri = u
        fpsInfo = null
        fpsThumb = null
        thread {
            val info = FpsBaca.baca(this, u)
            val gambar = if (info != null) FpsKerja.ambilThumb(this, u) else null
            val nama = namaBerkas(u)
            runOnUiThread {
                fpsInfo = info
                fpsThumb = gambar
                fpsNama = nama
                if (info == null) {
                    fpsUri = null
                    Toast.makeText(this, "Video ini tidak bisa dibaca.", Toast.LENGTH_LONG).show()
                }
                if (layar == 8) naikFps()
            }
        }
    }

    private fun cekFpsLain(u: Uri) {
        thread {
            val info = FpsBaca.baca(this, u)
            runOnUiThread {
                val pesan = if (info == null) "Video ini tidak bisa dibaca." else
                    "Terbaca ${"%.2f".format(info.ukur.fpsRata)} fps (median ${"%.2f".format(info.ukur.fpsMedian)}), header ${"%.0f".format(info.fpsHeader)} fps.\n" +
                        "${info.ukur.frame} frame dalam ${"%.2f".format(info.ukur.durasiDetik)} detik, ukuran ${info.lebar}x${info.tinggi}.\n" +
                        "Kelancaran ${"%.0f".format(info.ukur.stabilPersen)}% frame tepat waktu; selang ${info.ukur.deltaMin} sampai ${info.ukur.deltaMaks} mikrodetik."
                PixDialog.Builder(this).setTitle("Fps yang terbaca").setMessage(pesan).setPositiveButton("Tutup", null).show()
            }
        }
    }

    private fun mulaiNaikFps() {
        val u = fpsUri
        if (u == null || fpsInfo == null) { Toast.makeText(this, "Pilih video dulu.", Toast.LENGTH_SHORT).show(); return }
        if (FpsKerja.aktif) { tolakSibuk(); return }
        if (sibuk) { Toast.makeText(this, "Tunggu proses lain selesai.", Toast.LENGTH_SHORT).show(); return }
        if (Build.VERSION.SDK_INT < 29 && checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.WRITE_EXTERNAL_STORAGE), 22)
            Toast.makeText(this, "Izinkan akses penyimpanan, lalu ketuk Mulai lagi.", Toast.LENGTH_LONG).show()
            return
        }
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 23)   // tidak memblokir: proses tetap jalan
        }
        val (rw, rh) = rasioSekarang()
        val opsi = PenaikFps.Opsi(fpsTarget[fpsTargetIdx], fpsSisi[fpsResIdx], rw, rh, fpsIsi)
        FpsKerja.mulai(if (fpsNama.isNotEmpty()) fpsNama else "video", fpsThumb)
        try {
            FpsService.mulai(this, u, opsi)
        } catch (e: Throwable) {
            FpsKerja.gagal("Layanan latar tidak bisa dimulai: ${ramah(e)}", e.stackTraceToString().take(2000))
        }
    }

    private fun tampilHasilNaikFps(status: TextView, kHasil: LinearLayout, h: FpsKerja.Hasil) {
        kHasil.removeAllViews()
        val cek = h.cek
        val terbaca = cek?.ukur?.fpsRata ?: 0.0
        val sesuai = cek != null && abs(terbaca - h.sasaranFps) <= max(1.5, h.sasaranFps * 0.03)
        status.text = if (cek == null) "Selesai dan tersimpan, tetapi fps hasil tidak bisa dibaca ulang."
        else if (sesuai) "Selesai. Fps hasil terbaca ${"%.1f".format(terbaca)}, sesuai target ${h.sasaranFps} fps."
        else "Selesai, tetapi fps hasil terbaca ${"%.1f".format(terbaca)}, tidak sesuai target ${h.sasaranFps} fps."
        text("Tersimpan di galeri: Movies/Pixora/${h.nama}", 13f, gelap, kHasil).gravity = Gravity.START
        text(h.ringkas, 12f, redup, kHasil).gravity = Gravity.START
        if (cek != null) {
            text("Pemeriksaan ulang: ${cek.ringkas()}", 12f, redup, kHasil).gravity = Gravity.START
            val lancar = cek.ukur.stabilPersen
            text("Kelancaran: ${"%.0f".format(lancar)}% selang antar frame tepat waktu." +
                if (lancar < 90.0) " Banyak frame tidak tepat waktu, jadi gerakan bisa terasa tersendat." else "", 12f, redup, kHasil).gravity = Gravity.START
        }
        for (w in h.peringatan) text(w, 12f, redup, kHasil).gravity = Gravity.START
        button("Putar hasil", false, kHasil, 0f, Ikon.MAIN) {
            try {
                startActivity(Intent(Intent.ACTION_VIEW).setDataAndType(h.uriGaleri, "video/mp4").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION))
            } catch (e: Throwable) {
                Toast.makeText(this, "Tidak ada pemutar video.", Toast.LENGTH_LONG).show()
            }
        }
        button("Periksa ulang fps hasil", false, kHasil, 0f, Ikon.CEK) {
            thread {
                val ulang = FpsBaca.baca(this, h.uriGaleri)
                runOnUiThread {
                    val teks = if (ulang == null) "Berkas hasil tidak bisa dibaca." else
                        "Terbaca ${"%.2f".format(ulang.ukur.fpsRata)} fps, ${ulang.ukur.frame} frame, kelancaran ${"%.0f".format(ulang.ukur.stabilPersen)}%."
                    Toast.makeText(this, teks, Toast.LENGTH_LONG).show()
                }
            }
        }
        button("Tutup hasil", false, kHasil, 0f, Ikon.KEMBALI) { FpsKerja.bersihkan() }
    }

    // ---------- Tentang, pembaruan, dan kontak admin ----------
    private fun tentang() {
        catatTab(4)
        layar = 7
        screen("Tentang Pixora", scroll = true, withInfo = false, back = true, nav = 4, aksiKembali = { mundur() })
        root.addView(Rupa.seni(this, R.drawable.art_about), lp(-1, d(200)))
        text("Pixora", 23f).apply { typeface = Rupa.tebal; setPadding(0, 0, 0, 0) }
        text("Video Status-mu, kini jernih.\nVersi ${Pembaruan.versiTerpasang(this)}", 13f, redup)

        lateinit var kUpdate: LinearLayout
        lateinit var statusUpdate: TextView
        lateinit var tombolUpdate: KButton
        root.addView(Rupa.barisPilih(this, R.drawable.fit_wand, "Cek pembaruan", "Pembaruan aplikasi") {
            kUpdate.visibility = View.VISIBLE
            cekPembaruan(statusUpdate, tombolUpdate)
        }, lp(-1, -2).apply { topMargin = d(6) })
        kUpdate = kartu()
        kUpdate.visibility = View.GONE
        statusUpdate = text("Memeriksa...", 13.5f, redup, kUpdate)
        tombolUpdate = button("Cek pembaruan", true, kUpdate, 0f, Ikon.UNDUH) {}
        tombolUpdate.setOnClickListener { cekPembaruan(statusUpdate, tombolUpdate) }

        root.addView(Rupa.barisPilih(this, R.drawable.fit_shield, "Periksa dan pasang APK", "Pilih berkas APK") { pick("*/*", 9) }, lp(-1, -2).apply { topMargin = d(10) })
        root.addView(Rupa.barisPilih(this, R.drawable.fit_link, "Panduan di website", "studiopixo.my.id") { bukaWebsite("#cara") }, lp(-1, -2).apply { topMargin = d(10) })
        root.addView(Rupa.barisPilih(this, R.drawable.nav_tentang, "Bagikan laporan diagnostik", "Bila ekspor atau kirim gagal") { bagikanLaporanDiagnostik(detailEksporTerakhir) }, lp(-1, -2).apply { topMargin = d(10) })

        val j = text("Ada kendala? Hubungi admin", 15f)
        j.typeface = Rupa.tebal; j.gravity = Gravity.START; j.setPadding(0, d(14), 0, d(6))
        val kontak = listOf(Ikon.WHATSAPP, Ikon.INSTAGRAM, Ikon.TIKTOK)
        chips(listOf("WhatsApp", "Instagram", "TikTok"), -1, root, true) { bukaKontak(kontak[it]) }
    }

    private fun periksaApkDipilih(u: Uri) {
        thread {
            val dir = File(cacheDir, "pembaruan").apply { mkdirs() }
            val f = File(dir, "periksa.apk")
            try {
                (contentResolver.openInputStream(u) ?: throw java.io.IOException("Berkas tidak bisa dibuka")).use { masuk -> f.outputStream().use { masuk.copyTo(it) } }
            } catch (e: Throwable) {
                runOnUiThread { Toast.makeText(this, "Berkas tidak bisa dibaca: ${e.message}", Toast.LENGTH_LONG).show() }
                return@thread
            }
            val info = Pembaruan.periksaApk(this, f)
            val laporan = StringBuilder()
            laporan.append("Ukuran ${"%.1f".format(info.ukuran / 1048576.0)} MB\nSHA-256 ${info.sha256.take(16)}...${info.sha256.takeLast(8)}\n")
            if (info.dapatDibaca) {
                laporan.append("APK: ${info.versi} (kode ${info.kode}), ${info.abiApk.joinToString().ifEmpty { "tanpa pustaka native" }}\n")
                laporan.append(if (info.paketTerpasang) "Terpasang: ${info.versiTerpasang} (kode ${info.kodeTerpasang})\n" else "Belum terpasang di HP ini\n")
                laporan.append("Tanda tangan: ${when (info.tandaTanganSama) { true -> "sama dengan yang terpasang"; false -> "BERBEDA dari yang terpasang"; null -> "tidak bisa dibandingkan" }}\n")
                laporan.append("HP mendukung: ${info.abiHp.joinToString()}\nRuang kosong: ${info.ruangKosong / 1048576} MB\n")
            }
            laporan.append("\n").append(Pembaruan.kesimpulan(info, packageName).joinToString("\n\n"))
            runOnUiThread {
                val b = PixDialog.Builder(this).setTitle("Hasil pemeriksaan APK").setMessage(laporan.toString())
                if (info.dapatDibaca) b.setPositiveButton("Pasang") { _, _ -> pasangApkDiagnostik(f) }
                b.setNegativeButton("Tutup", null).show()
            }
        }
    }

    /** Memasang lewat PackageInstaller supaya kegagalannya menampilkan kode galat asli. */
    private fun pasangApkDiagnostik(apk: File) {
        if (!Pembaruan.izinPasang(this)) {
            PixDialog.Builder(this).setTitle("Izinkan pemasangan")
                .setMessage("Android perlu izin agar Pixora boleh memasang aplikasi. Buka pengaturan, aktifkan izin untuk Pixora, lalu coba lagi.")
                .setPositiveButton("Buka pengaturan") { _, _ -> try { Pembaruan.bukaPengaturanIzin(this) } catch (e: Throwable) { } }
                .setNegativeButton("Nanti", null).show()
            return
        }
        try {
            PemasangApk.pasang(this, apk) { h ->
                runOnUiThread {
                    if (!h.berhasil) PixDialog.Builder(this).setTitle("Pemasangan gagal").setMessage(h.pesan).setPositiveButton("Tutup", null).show()
                }
            }
        } catch (e: Throwable) {
            PixDialog.Builder(this).setTitle("Pemasangan gagal").setMessage("Pemasangan tidak bisa dimulai: ${e.message ?: e.javaClass.simpleName}").setPositiveButton("Tutup", null).show()
        }
    }

    private fun cekPembaruan(status: TextView, tombol: KButton) {
        tombol.isEnabled = false
        tombol.text = "Memeriksa..."
        thread {
            val hasil = Pembaruan.cek(this)
            runOnUiThread {
                tombol.isEnabled = true
                when (hasil) {
                    is Pembaruan.Hasil.Terbaru -> {
                        status.text = "Pixora sudah versi terbaru (${Pembaruan.versiTerpasang(this)})."
                        tombol.text = "Cek lagi"
                    }
                    is Pembaruan.Hasil.Gagal -> {
                        status.text = hasil.pesan
                        tombol.text = "Coba lagi"
                    }
                    is Pembaruan.Hasil.Ada -> {
                        val mb = if (hasil.ukuran > 0) " (${"%.1f".format(hasil.ukuran / 1048576.0)} MB)" else ""
                        status.text = "Versi ${hasil.versi} tersedia$mb." + if (hasil.catatan.isNotEmpty()) "\n\n${hasil.catatan}" else ""
                        tombol.text = "Unduh dan pasang"
                        tombol.setOnClickListener { unduhDanPasang(hasil, status, tombol) }
                    }
                }
            }
        }
    }

    private fun unduhDanPasang(h: Pembaruan.Hasil.Ada, status: TextView, tombol: KButton) {
        if (!Pembaruan.izinPasang(this)) {
            PixDialog.Builder(this).setTitle("Izinkan pemasangan")
                .setMessage("Android perlu izin agar Pixora boleh memasang pembaruan. Buka pengaturan, aktifkan izin untuk Pixora, lalu kembali dan ketuk Unduh dan pasang lagi.")
                .setPositiveButton("Buka pengaturan") { _, _ -> try { Pembaruan.bukaPengaturanIzin(this) } catch (e: Throwable) { Toast.makeText(this, "Buka Pengaturan lalu izinkan Pixora memasang aplikasi.", Toast.LENGTH_LONG).show() } }
                .setNegativeButton("Nanti", null).show()
            return
        }
        tombol.isEnabled = false
        tombol.text = "Mengunduh..."
        thread {
            try {
                val apk = Pembaruan.unduh(this, h) { p -> runOnUiThread { status.text = "Mengunduh versi ${h.versi}... $p%" } }
                runOnUiThread {
                    tombol.isEnabled = true
                    if (!Pembaruan.cocokTandatangan(this, apk)) {
                        status.text = "Pembaruan tidak bisa dipasang di atas versi ini: tanda tangannya berbeda atau file rusak. Hapus Pixora sekali, lalu pasang versi baru. Setelah itu pembaruan berjalan tanpa hapus."
                        tombol.text = "Cek lagi"
                        tombol.setOnClickListener { cekPembaruan(status, tombol) }
                    } else {
                        status.text = "Unduhan selesai. Ikuti layar pemasangan Android."
                        tombol.text = "Pasang sekarang"
                        tombol.setOnClickListener { pasangApkDiagnostik(apk) }
                        pasangApkDiagnostik(apk)
                    }
                }
            } catch (e: Throwable) {
                runOnUiThread {
                    tombol.isEnabled = true
                    tombol.text = "Coba lagi"
                    status.text = "Unduhan gagal: ${e.message ?: e.javaClass.simpleName}"
                    tombol.setOnClickListener { unduhDanPasang(h, status, tombol) }
                }
            }
        }
    }

    /** Membuka website Pixora di browser. */
    private fun bukaWebsite(bagian: String) {
        try {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://studiopixo.my.id/$bagian")))
        } catch (e: Throwable) {
            Toast.makeText(this, "Tidak ada browser. Buka studiopixo.my.id di perangkat lain.", Toast.LENGTH_LONG).show()
        }
    }

    private fun bukaKontak(ikon: Ikon) {
        val tautan = when (ikon) {
            Ikon.WHATSAPP -> Kontak.tautanWhatsapp()
            Ikon.INSTAGRAM -> Kontak.tautanInstagram()
            else -> Kontak.tautanTiktok()
        }
        if (tautan == null) {
            Toast.makeText(this, "Kontak ini belum diatur oleh admin.", Toast.LENGTH_LONG).show()
            return
        }
        try {
            startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(tautan)))
        } catch (e: Throwable) {
            Toast.makeText(this, "Tidak ada aplikasi untuk membuka tautan ini.", Toast.LENGTH_LONG).show()
        }
    }

    /** Menarik status dari semua penerima. Berhasil berarti server WhatsApp menerima perintah hapus. */
    private fun hapusStatus(id: String, n: Int, selesai: () -> Unit) {
        PixDialog.Builder(this).setDanger().setTitle("Hapus status ini?")
            .setMessage("Pixora akan menarik status dari sekitar $n kontak. Yang sudah sempat melihatnya tidak bisa dibatalkan, dan status yang sudah dihapus tidak bisa dikembalikan.")
            .setPositiveButton("Hapus") { _, _ ->
                note("Menghapus status...")
                thread {
                    try {
                        // Start aman dipanggil berulang; memastikan klien WhatsApp aktif walau aplikasi baru dibuka.
                        Wa.start(filesDir.absolutePath, this)
                        val jumlah = Wa.hapus(id)
                        runOnUiThread {
                            Toast.makeText(this, "Status dihapus untuk sekitar $jumlah kontak", Toast.LENGTH_LONG).show()
                            selesai()
                        }
                    } catch (e: Throwable) {
                        runOnUiThread { note("Gagal menghapus status: ${ramah(e)}") }
                    }
                }
            }
            .setNegativeButton("Batal", null).show()
    }

    private fun kembali() {
        if (!sibuk) { keluarEditor(); return }
        PixDialog.Builder(this).setTitle("Batalkan proses?")
            .setMessage("Video masih diproses. Keluar dari editor akan membatalkannya.")
            .setNegativeButton("Lanjutkan", null)
            .setPositiveButton("Batalkan") { _, _ -> if (layar == 4) keluarEditor() }
            .setDanger().show()
    }

    private fun keluarEditor() { batalEkspor(); player?.release(); player = null; lepasPemutarHasil(); vEfek = null; vDeblok = null; modePreview = ModePreview.NONE; resetMedia(); bukaTab(riwayat.lastOrNull() ?: 0) }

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

    private var urutanEkspor = 0

    private fun batalEkspor() {
        urutanEkspor++
        hentiProses()
        versi++
        try { trafo?.cancel() } catch (e: Throwable) {}
        trafo = null; sibuk = false; kirimSetelah = false; simpanSetelah = false; layarNyala(false)
        aurora?.jeda(false); pbExport?.visibility = View.GONE
        sembunyikanProses()
    }

    /** Pengaturan berubah: hasil lama tidak boleh ikut terkirim. */
    private fun usang() {
        versi++
        val ada = out != null
        out = null; cmpFile = null; cmpBar?.isEnabled = false
        if (ada && isVideo) {
            note("Pengaturan berubah. Video akan dijernihkan ulang sebelum dikirim.")
            // Hasil lama tidak berlaku lagi: kembali ke pratinjau langsung yang mengikuti pengaturan baru.
            if (layar == 4 && !sibuk && modePreview == ModePreview.HASIL) { lepasPemutarHasil(); siapkanPemutar(pasang = false); pilihPreview(true) }
        }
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
        if (requestCode == 20 && layar == 5) galeri(galeriFilter, galeriKode)
    }

    private fun terapGrid() {
        val l = when (galeriFilter) { 1 -> galeriData.filter { !it.video }; 2 -> galeriData.filter { it.video }; else -> galeriData }
        gridAdapter?.data = l
        gridAdapter?.ulang()
        gridAdapter?.notifyDataSetChanged()
        kosongTv?.text = if (l.isEmpty()) "Belum ada ${when (galeriFilter) { 1 -> "foto"; 2 -> "video"; else -> "foto atau video" }} yang bisa ditampilkan." else ""
    }

    /** 0 = galeri biasa; 7 = pilih video untuk naik FPS; 8 = cek fps video. */
    private var galeriKode = 0

    private fun galeri(filter: Int, kode: Int = 0) {
        if (kode == 0) catatTab(1)
        layar = 5; galeriFilter = filter; galeriKode = kode
        screen(if (kode == 0) "Pilih media" else "Pilih video", scroll = false, withInfo = false, back = true, nav = if (kode == 0) 1 else 3, aksiKembali = { if (kode == 0) mundur() else naikFps() })
        root.clipChildren = true
        val seniGaleri = Rupa.seni(this, R.drawable.art_gal)
        if (resources.displayMetrics.heightPixels / resources.displayMetrics.density >= 600) root.addView(seniGaleri, lp(-1, d(120)))
        if (!izinMedia()) {
            val k = kartu()
            text("Pixora butuh izin membaca foto dan video agar bisa menampilkan galerimu di sini.", 14f, gelap, k)
            button("Beri izin", true, k) { mintaIzin() }
            button("Cari lewat berkas", false, k) { pick(if (filter == 2) "video/*" else "image/*", if (kode == 0) 1 else kode) }
            return
        }
        if (Build.VERSION.SDK_INT >= 34 && !izinPenuh()) {
            val k = kartu()
            text("Hanya foto dan video yang kamu izinkan yang tampil.", 13f, gelap, k)
            button("Izinkan semua", false, k) { mintaIzin() }
        }
        val urut = intArrayOf(0, 2, 1)
        if (kode == 0) chips(listOf("Semua", "Video", "Foto"), urut.indexOf(filter)) { galeriFilter = urut[it]; terapGrid() }
        val sisi = (resources.displayMetrics.widthPixels - d(36) - 2 * d(4)) / 3
        val adp = GaleriAdapter(this, emptyList(), sisi)
        gridAdapter = adp
        val grid = GridView(this).apply {
            numColumns = 3; horizontalSpacing = d(4); verticalSpacing = d(4)
            stretchMode = GridView.STRETCH_COLUMN_WIDTH
            selector = android.graphics.drawable.ColorDrawable(Color.TRANSPARENT)
            adapter = adp
            isVerticalScrollBarEnabled = false
            setOnItemClickListener { _, v, pos, _ -> val it = adp.data[pos]; adp.tandai(v) {
                if (kode == 0) mulaiMedia(it.uri, it.video) else { naikFps(); onActivityResult(kode, RESULT_OK, Intent().setData(it.uri)) }
            } }
            // ilustrasi mengecil halus saat daftar digulir, dan kembali saat di puncak
            var kecil = false
            setOnScrollListener(object : android.widget.AbsListView.OnScrollListener {
                override fun onScrollStateChanged(v: android.widget.AbsListView?, s: Int) {}
                override fun onScroll(v: android.widget.AbsListView, awal: Int, tampak: Int, total: Int) {
                    if (seniGaleri.parent == null || total <= 15) return
                    val diPuncak = awal == 0 && (v.getChildAt(0)?.top ?: 0) >= -d(8)
                    if (diPuncak != kecil) return
                    kecil = !diPuncak
                    val a = ValueAnimator.ofInt(seniGaleri.layoutParams.height, if (kecil) 0 else d(120))
                    a.duration = 260; a.interpolator = mulus
                    a.addUpdateListener { n -> val h = n.animatedValue as Int; seniGaleri.layoutParams.height = h; seniGaleri.alpha = h / d(120).toFloat(); seniGaleri.requestLayout() }
                    a.start(); anims.add(a)
                }
            })
        }
        root.addView(grid, lp(-1, 0, 1f).apply { topMargin = d(8) })
        kosongTv = text("Memuat galeri...", 13f, redup)
        thread {
            val data = GaleriData.muat(this)
            runOnUiThread { if (layar == 5) { galeriData = data; terapGrid() } }
        }
        if (layar == 5 && izinMedia()) root.addView(Rupa.barisPilih(this, R.drawable.nav_galeri, "Cari lewat berkas", if (kode == 0) "Video atau foto dari folder lain" else "Video dari folder lain") {
            pick(when (galeriFilter) { 2 -> "video/*"; 1 -> "image/*"; else -> "*/*" }, if (kode == 0) 1 else kode)
        }, lp(-1, -2).apply { topMargin = d(8) })
    }

    // ---------- editor ----------
    private fun editor() {
        layar = 4
        presetIdx = 0
        screen(if (isVideo) "Jernihkan video" else "Jernihkan foto", scroll = false, withInfo = false, back = true)
        (root.getChildAt(0) as? LinearLayout)?.let { it.removeViewAt(it.childCount - 1); it.addView(Rupa.seni(this, R.drawable.art_edit), lp(d(56), d(44))) }
        out = null; cmpFile = null; gen++; tab = 0; autoAtur = atur
        if (!isVideo) root.addView(TextView(this).apply {
            text = "Tingkatkan detail foto dengan hasil yang tetap natural."
            textSize = 12.5f; setTextColor(redup); gravity = Gravity.START
            maxLines = 2; setPadding(d(4), d(2), d(4), d(8))
        }, lp(-1, -2))
        val cv = ZoomCompareView(this)
        cmp = cv
        previewBox = FrameLayout(this)
        root.addView(previewBox, lp(-1, 0).apply { weight = 1f; topMargin = d(12); bottomMargin = d(6) })
        previewBox.background = bulat(Color.WHITE, 26, Color.parseColor("#DCE8FA"))
        previewBox.clipToOutline = true
        previewBox.elevation = d(3).toFloat()
        previewBox.addView(cv, FrameLayout.LayoutParams(-1, -1))
        info = TextView(this).apply {
            textSize = 13f; setTextColor(redup); maxLines = 2; gravity = Gravity.CENTER
            ellipsize = TextUtils.TruncateAt.END; setPadding(0, d(6), 0, d(6))
        }
        root.addView(info, lp(-1, -2).apply { topMargin = d(4); bottomMargin = d(4) })
        val kb = buatKirimBox()
        kirimBox = kb
        root.addView(kb, lp(-1, -2).apply { bottomMargin = d(4) })
        cv.onZoom = { z -> if (z > 1f) note("Zoom ${"%.1f".format(z)}x. Ketuk dua kali untuk kembali.") }
        if (!isVideo) cv.set(prevSrc ?: orig!!, null)
        val barisTab = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
        chipTab = KChips(this, listOf("Alat", if (isVideo) "Video" else "Hasil"), 0, { tab = it; tampilTab() })
        barisTab.addView(chipTab, lp(-2, -2))
        barisTab.addView(View(this), lp(0, 1, 1f))
        barisTab.addView(KChips(this, listOf("Pratinjau"), -1, { if (isVideo) pratinjauPenuh() else refreshPreview() }), lp(-2, -2))
        root.addView(barisTab, lp(-1, -2))
        panelBox = FrameLayout(this)
        root.addView(panelBox, lp(-1, (resources.displayMetrics.heightPixels * 0.37f).toInt().coerceAtLeast(d(220))).apply { topMargin = d(6) })
        val aksi = LinearLayout(this)
        root.addView(aksi, lp(-1, -2).apply { topMargin = d(6) })
        button("Kirim ke Status", true, aksi, 1f, Ikon.KIRIM) { kirimDialog() }
        if (isVideo) siapkanPemutar()
        tampilTab()
        if (!isVideo) refreshPreview()
        tampilProgres()
    }

    private fun pilihPreview(paksa: Boolean = false) {
        if (!::previewBox.isInitialized) return
        val mau = when {
            !isVideo || sibuk -> ModePreview.POSTER
            out?.exists() == true -> ModePreview.HASIL
            else -> ModePreview.LIVE
        }
        // Pratinjau tidak bergantung pada tab Alat atau Video: dibangun ulang hanya bila modenya berubah.
        if (!paksa && mau == modePreview && previewBox.childCount > 0) return
        tickVideo?.let { pewaktu.removeCallbacks(it) }
        modePreview = mau
        previewBox.removeAllViews()
        lapBanding = null
        when (mau) {
            ModePreview.LIVE -> {
                lepasPemutarHasil()
                if (player == null) siapkanPemutar(pasang = false)
                previewBox.addView(buatPemutar(player!!), FrameLayout.LayoutParams(-1, -1))
            }
            ModePreview.HASIL -> {
                player?.release(); player = null; vEfek = null; vDeblok = null
                previewBox.addView(buatPembandingHasil(out!!), FrameLayout.LayoutParams(-1, -1))
            }
            else -> {
                player?.pause(); lepasPemutarHasil()
                cmp?.let { (it.parent as? android.view.ViewGroup)?.removeView(it); previewBox.addView(it, FrameLayout.LayoutParams(-1, -1)) }
            }
        }
        prosesView?.let { if (sibuk) { (it.parent as? android.view.ViewGroup)?.removeView(it); previewBox.addView(it, FrameLayout.LayoutParams(-1, -1)) } }
        segarkanKualitas()
    }

    private fun tampilTab() {
        if (layar != 4 || !::previewBox.isInitialized) return
        panelBox.removeAllViews()
        for (i in sbs.indices) sbs[i] = null
        pilihPreview()
        val col = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; setPadding(d(2), 0, d(2), d(14)) }
        panelBox.addView(ScrollView(this).apply { isVerticalScrollBarEnabled = false; overScrollMode = View.OVER_SCROLL_NEVER; addView(col) }, FrameLayout.LayoutParams(-1, -1))
        if (tab == 0) tabAlat(col) else {
            val k = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; background = KacaDrawable(this@MainActivity, 24f); setPadding(d(14), d(4), d(14), d(14)) }
            col.addView(k, lp(-1, -2))
            tabHasil(k)
        }
        segarkanKualitas()
    }

    private fun ubah(a: Atur) { atur = a; if (isVideo) sinkronEfek() }

    /** Pengaturan diubah pengguna: hasil lama usang, efek pratinjau diperbarui. */
    private fun sinkronEfek() {
        usang()
        terapEfek()
        segarkanVideo()
    }

    /** Hanya menyalin nilai ke efek pratinjau. Tidak menghapus hasil ekspor yang sudah jadi. */
    private fun terapEfek() {
        val a = atur
        val k = if (vW > 0) rencana().kekuatan else 1f
        vDeblok?.kekuatan = kuatDeblok(a)
        vEfek?.let { it.tajam = a.tajam / 100f * 2.0f * k; it.noise = min(1f, a.noise / 100f + (1f - k) * 0.15f); it.kontras = a.kontras / 100f * 0.4f; it.warna = a.warna / 100f * 0.6f; it.detail = a.detail / 100f * 1.3f * k }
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

    private fun masukan(modeRes: Int = resAktif(), modeFps: Int = fpsAktif()) = Perencana.Masukan(
        vW, vH, fpsAsli, min(60.0, max(1.0, durUs / 1e6)),
        0,
        modeRes, modeFps, !asliMute, faktorBr,
        Perencana.bpsSumber(sumberVideo()),
        atur != Atur(0, 0, 0, 0, 0) || presetIdx != 0,
        hemat()
    )

    /** Satu-satunya sumber kebenaran untuk resolusi, fps, bitrate, pratinjau, dan ekspor. */
    private fun rencana(modeRes: Int = resAktif(), modeFps: Int = fpsAktif()): Perencana.Rencana =
        Perencana.rencanakan(masukan(modeRes, modeFps))

    /** Memperbarui lencana, alat ukur kualitas, dan kekuatan efek setiap kali pengaturan berubah. */
    private fun segarkanKualitas() {
        if (!isVideo || vW <= 0) return
        val m = masukan()
        val r = Perencana.rencanakan(m)
        val pertahankan = bolehPertahankanSumber(0L, 60_000L, 0)
        val fpsTeks = { f: Float -> "%.0f fps".format(f) }
        val lencanaTeks: String
        val lencanaWarna: Int
        if (pertahankan) {
            val bpsAsli = Perencana.bpsSumber(sumberVideo())
            lencanaTeks = (if (modePreview == ModePreview.HASIL) "Hasil · " else "Asli · ") + "${min(vW, vH)}p · ${fpsTeks(fpsAsli)}"
            lencanaWarna = Tema.warnaSkor(90)
            ringkasan?.set("Asli · tanpa encode ulang", Tema.sian, listOf(
                KRingkasan.Stat("Resolusi", "${min(vW, vH)}p", "$vW x $vH"),
                KRingkasan.Stat("Frame rate", fpsTeks(fpsAsli), "sama dengan asli"),
                KRingkasan.Stat("Bitrate", if (bpsAsli > 0.0) "%.1f Mbps".format(bpsAsli / 1e6) else "tidak terbaca", "bitrate sumber"),
                KRingkasan.Stat("Ukuran", if (ukuranSumberByte > 0L) "%.0f MB".format(ukuranSumberByte / 1048576.0) else "-", "file asli")
            ), "Sumber kompatibel dan cukup bersih. Pixora akan menyalin video asli tanpa encode ulang.")
        } else {
            val awalP = min(vW, vH)
            val arahRes = if (r.resolusi != awalP) "${awalP}p → ${r.resolusi}p" else "${r.resolusi}p"
            val arahFps = if (abs(r.fps - fpsAsli) > 0.5f) "${"%.0f".format(fpsAsli)} → ${"%.0f".format(r.fps)} fps" else "${"%.0f".format(r.fps)} fps"
            lencanaTeks = (if (modePreview == ModePreview.HASIL) "Hasil · " else "") + "$arahRes · $arahFps · ${r.tingkat.label}"
            lencanaWarna = Tema.warnaSkor(r.skor)
            ringkasan?.set(r.tingkat.label, Tema.warnaSkor(r.skor), listOf(
                KRingkasan.Stat("Resolusi", "${r.resolusi}p", if (r.resolusi != awalP) "${r.lebar} x ${r.tinggi} · dari ${awalP}p" else "${r.lebar} x ${r.tinggi}"),
                KRingkasan.Stat("Frame rate", "%.0f fps".format(r.fps), if (fpsAsli > 0f && abs(fpsAsli - r.fps) < 1f) "sama dengan asli" else "asli ${"%.0f".format(fpsAsli)} fps"),
                KRingkasan.Stat("Bitrate", "%.1f Mbps".format(r.bitrate / 1e6), "%.3f bit/piksel".format(r.bpp)),
                KRingkasan.Stat("Ukuran", "± %.0f MB".format(r.perkiraanMb), "perkiraan, tanpa batas")
            ), Perencana.saran(r, m))
        }
        lapBanding?.let { it.lencanaTeks = lencanaTeks; it.lencanaWarna = lencanaWarna; it.invalidate() }
        segarkanKetAsli()
        terapEfek()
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

    private fun bacaUkuranSumber(u: Uri): Long {
        var ukuran = 0L
        try {
            contentResolver.query(u, arrayOf(OpenableColumns.SIZE), null, null, null)?.use { c ->
                if (c.moveToFirst()) {
                    val i = c.getColumnIndex(OpenableColumns.SIZE)
                    if (i >= 0 && !c.isNull(i)) ukuran = c.getLong(i).coerceAtLeast(0L)
                }
            }
        } catch (_: Throwable) {}
        if (ukuran > 0L) return ukuran
        return try {
            contentResolver.openAssetFileDescriptor(u, "r")?.use { it.length.coerceAtLeast(0L) } ?: 0L
        } catch (_: Throwable) { 0L }
    }

    private fun bacaMimeSumber(u: Uri): Pair<String, String> {
        var video = ""
        var audio = ""
        var trek = 0
        val ex = android.media.MediaExtractor()
        try {
            ex.setDataSource(this, u, null)
            for (i in 0 until ex.trackCount) {
                val mime = ex.getTrackFormat(i).getString(android.media.MediaFormat.KEY_MIME) ?: continue
                if (mime.startsWith("video/") && video.isEmpty()) video = mime
                else if (mime.startsWith("audio/")) { trek++; if (audio.isEmpty()) audio = mime }
            }
        } catch (_: Throwable) {
        } finally {
            try { ex.release() } catch (_: Throwable) {}
        }
        trekAudioSumber = maxOf(1, trek)
        return Pair(video, audio)
    }

    private fun sumberVideo(): Perencana.Sumber = Perencana.Sumber(
        mimeKontainerSumber, mimeVideoSumber, mimeAudioSumber,
        vW, vH, fpsAsli, durUs / 1_000_000.0, ukuranSumberByte, trekAudioSumber
    )

    /** Mengapa video ini tidak bisa dikirim apa adanya (null bila bisa). Dipakai kartu "Kualitas asli". */
    private fun alasanTidakLangsung(): String? {
        val klipUtuh = durUs > 0L && durUs <= 60_000_000L
        val netral = atur == Atur(0, 0, 0, 0, 0)
        return Perencana.alasanTidakLangsung(
            sumberVideo(), 0, resAktif(), fpsAktif(), netral,
            audioAsli = !asliMute && volAsli >= 100, klipUtuh = klipUtuh, hemat = hemat()
        )
    }

    private fun segarkanKetAsli() {
        val t = ketAsli ?: return
        val a = alasanTidakLangsung()
        t.text = if (a == null) "Video ini dikirim apa adanya: tanpa encode ulang, kualitasnya sama persis dengan video di perangkatmu."
        else "Akan di-encode ulang karena $a." + if (hemat()) " Mode ringan menjaga frame rate dan mengecilkan ukuran agar lancar di Status." else " Pixora memakai bitrate minimal sama dengan video asli agar detail tetap terjaga."
    }

    /** Satu ketukan: tanpa efek, resolusi dan fps asli, tanpa batas ukuran, suara asli penuh. */
    private fun terapkanKualitasAsli() {
        if (sibuk) return
        resIdx = Perencana.RES_ASLI; fpsIdx = Perencana.FPS_ASLI
        presetIdx = 0; atur = Atur(0, 0, 0, 0, 0); autoAtur = atur
        asliMute = false; volAsli = 100
        usang(); terapEfek()
        siapkanPemutar()
        tampilTab()
        note("Mode kualitas asli aktif. Tidak ada efek tambahan, resolusi dan frame rate dipertahankan.")
    }

    private fun klipUtuhSumber(startUs: Long, lenMs: Long): Boolean {
        val durasiMs = durUs / 1000L
        return startUs <= 0L && durUs > 0L && durUs <= 60_000_000L &&
            lenMs >= min(60_000L, durasiMs) - 500L
    }

    private fun bolehPertahankanSumber(startUs: Long, lenMs: Long, batasMb: Int): Boolean {
        val klipUtuh = klipUtuhSumber(startUs, lenMs)
        val netral = atur == Atur(0, 0, 0, 0, 0) && presetIdx == 0
        return Perencana.bolehPertahankanAsli(
            sumberVideo(), batasMb, resAktif(), fpsAktif(), netral,
            audioAsli = !asliMute && volAsli >= 100,
            klipUtuh = klipUtuh, hemat = hemat()
        )
    }

    /**
     * Diagnostik encoder H.264 pada perangkat. Informasi ini sangat penting bila MediaCodec
     * menolak configure(): nama codec, klasifikasi hardware/software, format warna dan mode bitrate.
     */
    private fun diagnostikEncoderH264(): String = try {
        val mime = MimeTypes.VIDEO_H264
        val codecs = EncoderUtil.getSupportedEncoders(mime)
        if (codecs.isEmpty()) {
            "Tidak ada encoder H.264 yang terdaftar oleh Android."
        } else codecs.joinToString("\n") { codec ->
            val hw = try { EncoderUtil.isHardwareAccelerated(codec, mime) } catch (_: Throwable) { true }
            val warna = try { EncoderUtil.getSupportedColorFormats(codec, mime).joinToString() } catch (_: Throwable) { "tidak tersedia" }
            val bitrate = try { EncoderUtil.getSupportedBitrateRange(codec, mime).toString() } catch (_: Throwable) { "tidak tersedia" }
            val vbr = try { EncoderUtil.isBitrateModeSupported(codec, mime, MediaCodecInfo.EncoderCapabilities.BITRATE_MODE_VBR) } catch (_: Throwable) { false }
            val cbr = try { EncoderUtil.isBitrateModeSupported(codec, mime, MediaCodecInfo.EncoderCapabilities.BITRATE_MODE_CBR) } catch (_: Throwable) { false }
            "${codec.name} | ${if (hw) "hardware" else "software"} | warna=[$warna] | bitrate=$bitrate | VBR=$vbr | CBR=$cbr"
        }
    } catch (e: Throwable) {
        "Gagal membaca daftar encoder: ${e.javaClass.simpleName}: ${e.message ?: "tanpa pesan"}"
    }

    /** Rincian error mencakup rantai sebab dan inventaris codec agar tidak menebak-nebak lagi. */
    private fun rincianGalatEkspor(e: Throwable): String {
        android.util.Log.e("PixoraExport", "Ekspor video gagal", e)
        val bagian = LinkedHashSet<String>()
        var saat: Throwable? = e
        var kedalaman = 0
        while (saat != null && kedalaman < 12) {
            val pesan = (saat.message ?: saat.javaClass.simpleName)
                .replace('\n', ' ').replace('\r', ' ').trim()
            if (pesan.isNotEmpty()) bagian.add("${saat.javaClass.name}: $pesan")
            saat = saat.cause
            kedalaman++
        }
        val hasil = bagian.joinToString("\n\nPenyebab berikutnya: ")
        val lengkap = "$hasil\n\nDaftar encoder H.264 perangkat:\n${diagnostikEncoderH264()}"
        android.util.Log.e("PixoraExport", lengkap)
        return lengkap.ifBlank { e.javaClass.name }.take(6000)
    }

    /** Tampilkan detail teknis dalam area gulir; jangan memaksanya ke label status yang pendek. */
    /** Menyusun laporan (perangkat, codec, galat, log) di thread latar lalu membuka menu bagikan. */
    private fun bagikanLaporanDiagnostik(detail: String?) {
        Toast.makeText(this, "Menyusun laporan...", Toast.LENGTH_SHORT).show()
        thread {
            val teks = try { Diagnostik.laporan(this, detail) } catch (e: Throwable) { "Laporan gagal disusun: ${e.message}\n\n${detail ?: ""}" }
            runOnUiThread {
                try { Diagnostik.bagikan(this, teks) } catch (e: Throwable) {
                    Toast.makeText(this, "Laporan tidak bisa dibagikan: ${e.message}", Toast.LENGTH_LONG).show()
                }
            }
        }
    }

    private fun tampilkanDetailGalatEkspor(detail: String) {
        detailEksporTerakhir = detail.ifBlank { "Tidak ada detail tambahan dari sistem Android." }
        runOnUiThread {
            if (::info.isInitialized) {
                val pesan = info.text?.toString().orEmpty().substringBefore("\nKetuk pesan ini untuk detail teknis.")
                info.text = "$pesan\nKetuk pesan ini untuk detail teknis."
                info.maxLines = if (layar == 4) 4 else 3
                info.ellipsize = TextUtils.TruncateAt.END
                info.setOnClickListener { detailEksporTerakhir?.let { tampilkanDetailGalatEkspor(it) } }
                info.isClickable = true
                info.isFocusable = true
            }
            val teks = detailEksporTerakhir ?: "Tidak ada detail tambahan dari sistem Android."
            val isi = TextView(this).apply {
                text = teks
                textSize = 12f
                setTextColor(gelap)
                setPadding(d(16), d(12), d(16), d(12))
                setTextIsSelectable(true)
            }
            val gulir = ScrollView(this).apply {
                addView(isi, FrameLayout.LayoutParams(-1, -2))
                isFillViewport = true
            }
            PixDialog.Builder(this)
                .setTitle("Detail kegagalan ekspor")
                .setView(gulir)
                .setPositiveButton("Tutup", null)
                .setNeutralButton("Salin detail") { _, _ ->
                    val clipboard = getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                    clipboard.setPrimaryClip(ClipData.newPlainText("Pixora export error", teks))
                    Toast.makeText(this, "Detail error disalin", Toast.LENGTH_SHORT).show()
                }
                .setNegativeButton("Bagikan laporan") { _, _ -> bagikanLaporanDiagnostik(teks) }
                .show()
        }
    }

    /**
     * Pilih hanya encoder yang benar-benar mendukung input Surface dan mode bitrate yang diminta.
     * Mode bitrate yang tidak didukung dapat membuat MediaCodec gagal saat dibuat, dan Media3
     * tidak otomatis mengganti mode tersebut. Untuk mode DEFAULT, utamakan HW yang kompatibel;
     * bila tidak ada, gunakan SW yang kompatibel.
     */
    private fun selectorKompatibel(
        modeBitrate: Int,
        hanyaSoftware: Boolean,
        bitrateDiminta: Int? = null
    ): EncoderSelector = EncoderSelector { mimeType ->
        val kandidat = try {
            EncoderUtil.getSupportedEncoders(mimeType).mapNotNull { codec ->
                val hardware = try { EncoderUtil.isHardwareAccelerated(codec, mimeType) } catch (_: Throwable) { true }
                val dukungSurface = try {
                    EncoderUtil.getSupportedColorFormats(codec, mimeType)
                        .contains(MediaCodecInfo.CodecCapabilities.COLOR_FormatSurface)
                } catch (_: Throwable) { false }
                val dukungMode = try {
                    EncoderUtil.isBitrateModeSupported(codec, mimeType, modeBitrate)
                } catch (_: Throwable) { false }
                val dukungBitrate = bitrateDiminta == null || try {
                    EncoderUtil.getSupportedBitrateRange(codec, mimeType).contains(bitrateDiminta)
                } catch (_: Throwable) { false }
                if (dukungSurface && dukungMode && dukungBitrate && (!hanyaSoftware || !hardware)) codec to hardware else null
            }
        } catch (e: Throwable) {
            android.util.Log.e("PixoraExport", "Tidak dapat membaca daftar encoder $mimeType", e)
            emptyList()
        }
        val software = kandidat.filter { !it.second }.map { it.first }
        val hardware = kandidat.filter { it.second }.map { it.first }
        val pilihan = if (hanyaSoftware) software else if (hardware.isNotEmpty()) hardware else software
        android.util.Log.i(
            "PixoraExport",
            "Encoder $mimeType mode=$modeBitrate bitrate=$bitrateDiminta hanyaSoftware=$hanyaSoftware: " +
                if (pilihan.isEmpty()) "tidak ada kandidat yang cocok" else pilihan.joinToString { it.name }
        )
        ImmutableList.copyOf(pilihan)
    }

    /**
     * Kirim parameter performa sebagai RATE_UNSET agar Media3 tidak menyisipkan operating-rate
     * dan priority otomatis. Bitrate eksplisit hanya dipakai pada profil utama; profil cadangan
     * membiarkan encoder memakai default bitrate yang sesuai dengan codec terpilih.
     */
    private fun pengaturanEncoderAman(bitrate: Int? = null, modeBitrate: Int): VideoEncoderSettings {
        val builder = VideoEncoderSettings.Builder()
            .setBitrateMode(modeBitrate)
            .setEncoderPerformanceParameters(VideoEncoderSettings.RATE_UNSET, VideoEncoderSettings.RATE_UNSET)
        if (bitrate != null && bitrate > 0) builder.setBitrate(bitrate)
        return builder.build()
    }

    private fun ramah(e: Throwable): String {
        val m = e.message ?: e.toString()
        val l = m.lowercase()
        val isi = when {
            e is OutOfMemoryError || "outofmemory" in l -> "Memori HP tidak cukup untuk file sebesar ini. Pilih klip lebih pendek atau resolusi lebih rendah lalu jernihkan lagi."
            "413" in l || "too large" in l || "entity" in l -> "File terlalu besar untuk Status. Coba lagi, atau pilih klip lebih pendek atau resolusi lebih rendah."
            "timeout" in l || "deadline" in l || "timed out" in l -> "Koneksi lambat atau terputus saat mengunggah. Coba lagi dengan koneksi yang lebih baik."
            "resolve" in l || "no such host" in l || "network" in l || "connection" in l -> "Tidak ada koneksi internet yang stabil."
            "belum tersambung" in l || "not logged" in l -> "WhatsApp belum tersambung. Tunggu sebentar lalu coba lagi, atau tautkan ulang."
            else -> "Gagal mengirim ke Status."
        }
        return "$isi\nKode: ${m.take(120)}"
    }

    private fun siapkanPemutar(pasang: Boolean = true) {
        val posisi = player?.currentPosition ?: 0L
        val sedangMain = player?.let { it.playWhenReady && it.playbackState != Player.STATE_ENDED } == true
        player?.release()
        val r = rencana()
        val ef = efek(atur, r.kekuatan)
        ef.split = posisiBanding
        vEfek = ef
        val p = ExoPlayer.Builder(this).build()
        p.setMediaItem(MediaItem.fromUri(media!!))
        // Pratinjau memakai rantai efek yang sama dengan hasil supaya tampilannya sama.
        val db = DeblokEffect(kuatDeblok(atur))
        vDeblok = db
        val fx = ArrayList<Effect>()
        // Frame rate pratinjau mengikuti pilihan di tab Video, jadi gerak di layar sama dengan hasil.
        if (fpsAsli > 0f && fpsAsli > r.fps + 1f && fpsAktif() != Perencana.FPS_ASLI) fx.add(FrameDropEffect.createDefaultFrameDropEffect(r.fps))
        fx.add(db); fx.add(SkalaEffect(r.resolusi, true)); fx.add(ef)
        p.setVideoEffects(fx)
        // Diputar sekali dari awal sampai akhir (tidak berulang). SeekParameters.EXACT memastikan frame dirender ulang
        // tepat di posisi yang sama saat pengaturan diubah dalam keadaan jeda.
        p.repeatMode = Player.REPEAT_MODE_OFF
        p.setSeekParameters(SeekParameters.EXACT)
        p.volume = if (asliMute) 0f else volAsli / 100f
        p.prepare()
        if (posisi > 0L) p.seekTo(posisi)
        p.playWhenReady = sedangMain
        player = p
        if (pasang && layar == 4 && ::previewBox.isInitialized && modePreview == ModePreview.LIVE) pilihPreview(true)
    }

    /** Menghitung kotak video (rasio sebenarnya, di tengah kartu) dan membagikannya ke lapisan kontrol dan semua tampilan video. */
    private fun pasangUkuranVideo(box: FrameLayout, videos: List<View>, ov: KBandingVideo) {
        box.addOnLayoutChangeListener { _, l, t, r, b, _, _, _, _ ->
            val w = r - l; val h = b - t
            if (w > 0 && h > 0 && vW > 0 && vH > 0) {
                val (tw, th) = LogikaEditor.kotakVideo(w, h, vW, vH)
                for (v in videos) {
                    val lpv = v.layoutParams as FrameLayout.LayoutParams
                    if (lpv.width != tw || lpv.height != th) { lpv.width = tw; lpv.height = th; v.layoutParams = lpv }
                }
                val kiri = (w - tw) / 2f; val atas = (h - th) / 2f
                ov.rectVideo.set(kiri, atas, kiri + tw, atas + th)
                ov.invalidate()
            }
        }
    }

    private fun kotakVideo(): FrameLayout = FrameLayout(this).apply {
        background = bulat(Color.parseColor("#0B1220"), 28)
        outlineProvider = android.view.ViewOutlineProvider.BACKGROUND; clipToOutline = true
    }

    /** Pratinjau langsung: video asli dengan efek GPU. Kiri garis = sebelum, kanan = sesudah, tetap berjalan saat diputar. */
    private fun buatPemutar(p: ExoPlayer): View {
        val ef = vEfek!!
        val box = kotakVideo()
        val tv = TextureView(this)
        box.addView(tv, FrameLayout.LayoutParams(1, 1, Gravity.CENTER))
        val ov = KBandingVideo(this)
        lapBanding = ov
        box.addView(ov, FrameLayout.LayoutParams(-1, -1))
        ov.p = posisiBanding; ef.split = ov.p
        pasangUkuranVideo(box, listOf(tv), ov)
        p.setVideoTextureView(tv)
        ov.onTap = {
            if (p.playbackState == Player.STATE_ENDED) { p.seekTo(0); p.play() }
            else if (p.playWhenReady) p.pause() else p.play()
            ov.memutar = p.playWhenReady && p.playbackState != Player.STATE_ENDED
        }
        // Garis digambar oleh lapisan kontrol (bukan shader), jadi garis dan gagang selalu di x yang sama.
        ov.onGeser = { x -> posisiBanding = x; ef.split = x; segarkanVideo() }
        ov.onCari = { f, _ -> val dur = p.duration; if (dur > 0) { p.seekTo((dur * f).toLong()); segarkanVideo() } }
        val tik = object : Runnable {
            override fun run() {
                if (player !== p || ov.parent == null) return
                ov.setWaktu(p.currentPosition, max(0L, p.duration))
                ov.memutar = p.playWhenReady && p.playbackState != Player.STATE_ENDED
                pewaktu.postDelayed(this, 100)
            }
        }
        tickVideo = tik
        pewaktu.postDelayed(tik, 120)
        return box
    }

    /**
     * Pratinjau hasil: video asli (kiri garis) dan hasil olahan (kanan garis) diputar berdampingan dari 0 sampai akhir.
     * Pemutar hasil adalah pemandu; pemutar asli diselaraskan tiap 100 ms dan di-seek bila selisih lebih dari 160 ms.
     */
    private fun buatPembandingHasil(f: File): View {
        lepasPemutarHasil()
        val box = kotakVideo()
        val tvA = TextureView(this)
        val klip = KKlipKanan(this)
        val tvB = TextureView(this)
        klip.addView(tvB, FrameLayout.LayoutParams(-1, -1))
        box.addView(tvA, FrameLayout.LayoutParams(1, 1, Gravity.CENTER))
        box.addView(klip, FrameLayout.LayoutParams(1, 1, Gravity.CENTER))
        val ov = KBandingVideo(this)
        lapBanding = ov
        box.addView(ov, FrameLayout.LayoutParams(-1, -1))
        pasangUkuranVideo(box, listOf(tvA, klip), ov)
        ov.p = posisiBanding
        klip.addOnLayoutChangeListener { _, l, _, r, _, _, _, _, _ -> klip.bagianKiri = ov.p * (r - l) }

        val pA = ExoPlayer.Builder(this).build()
        pA.setMediaItem(MediaItem.fromUri(media!!)); pA.volume = 0f; pA.repeatMode = Player.REPEAT_MODE_OFF
        pA.setVideoTextureView(tvA); pA.prepare(); pA.playWhenReady = false
        val pB = ExoPlayer.Builder(this).build()
        pB.setMediaItem(MediaItem.fromUri(Uri.fromFile(f))); pB.volume = 1f; pB.repeatMode = Player.REPEAT_MODE_OFF
        pB.setVideoTextureView(tvB); pB.prepare(); pB.playWhenReady = false
        pemutarAsli = pA; pemutarHasil = pB
        var asliGagal = false
        // Satu decoder saja: dipakai bila hasil sama dengan asli, atau HP tidak sanggup memutar keduanya.
        fun satuPemutar() {
            if (asliGagal) return
            asliGagal = true
            try { pA.release() } catch (_: Throwable) {}
            if (pemutarAsli === pA) pemutarAsli = null
            tvA.visibility = View.INVISIBLE
            ov.p = 0f; klip.bagianKiri = 0f; ov.invalidate()
        }
        var cobaLagi = true
        pA.addListener(object : Player.Listener {
            override fun onPlayerError(error: PlaybackException) { pewaktu.post { satuPemutar(); if (pemutarHasil === pB) pB.prepare() } }
        })
        pB.addListener(object : Player.Listener {
            override fun onPlayerError(error: PlaybackException) {
                pewaktu.post {
                    if (pemutarHasil !== pB) return@post
                    if (cobaLagi) { cobaLagi = false; satuPemutar(); pB.prepare() }
                    else note("Pratinjau tidak bisa diputar di HP ini. Videonya tetap bisa dikirim.")
                }
            }
        })
        if (ukuranSumberByte > 0L && f.length() == ukuranSumberByte) pewaktu.post { satuPemutar() }

        ov.onTap = {
            if (pB.playbackState == Player.STATE_ENDED) { pB.seekTo(0); pA.seekTo(0); pB.play(); if (!asliGagal) pA.play() }
            else if (pB.playWhenReady) { pB.pause(); pA.pause() }
            else { pB.play(); if (!asliGagal) pA.play() }
        }
        ov.onGeser = { x -> if (asliGagal) { ov.p = 0f; ov.invalidate() } else { posisiBanding = x; klip.bagianKiri = x * klip.width } }
        ov.onCari = { fr, _ -> val dur = pB.duration; if (dur > 0) { val t = (dur * fr).toLong(); pB.seekTo(t); if (!asliGagal) pA.seekTo(t) } }
        val tik = object : Runnable {
            override fun run() {
                if (pemutarHasil !== pB || ov.parent == null) return
                val posB = pB.currentPosition
                val usai = pB.playbackState == Player.STATE_ENDED
                val main = pB.playWhenReady && !usai
                if (!asliGagal) {
                    val k = LogikaEditor.sinkronkan(pA.currentPosition, posB, pB.playWhenReady, pB.playbackState == Player.STATE_READY, usai, pA.playWhenReady)
                    if (k.mainkan) pA.play()
                    if (k.jeda) pA.pause()
                    if (k.seekKe >= 0L) pA.seekTo(k.seekKe)
                }
                ov.setWaktu(posB, max(0L, pB.duration))
                ov.memutar = main
                pewaktu.postDelayed(this, 100)
            }
        }
        tickVideo = tik
        pewaktu.postDelayed(tik, 120)
        return box
    }

    private fun lepasPemutarHasil() {
        pemutarAsli?.release(); pemutarAsli = null
        pemutarHasil?.release(); pemutarHasil = null
    }

    /** Memutar dari detik 0 sampai akhir, memakai pengaturan Alat dan Video yang sedang aktif. */
    private fun pratinjauPenuh() {
        if (!isVideo) return
        if (sibuk) { note("Tunggu, video masih diproses."); return }
        if (modePreview == ModePreview.HASIL) {
            val b = pemutarHasil ?: return
            pemutarAsli?.seekTo(0); b.seekTo(0); pemutarAsli?.play(); b.play()
        } else {
            if (modePreview != ModePreview.LIVE) pilihPreview(true)
            player?.let { it.seekTo(0); it.play() }
        }
        note("Memutar dari awal sampai akhir. Geser garis untuk membandingkan sebelum dan sesudah.")
    }

    // ---------- kartu proses ----------
    /** [segar] = false pada percobaan ulang encoder: pesan tahap sebelumnya (mis. "Encoder utama gagal...") dipertahankan. */
    private fun tampilkanProses(judul: String, tanpaPersen: Boolean, segar: Boolean = true) {
        if (layar != 4 || !::previewBox.isInitialized) return
        waktuMulaiProses = android.os.SystemClock.elapsedRealtime()
        persenProses = 0
        if (segar) tahapKustom = null
        val v = prosesView ?: KProses(this).also { prosesView = it }
        v.judul = judul
        v.onBatal = { batalkanProsesDariUi() }
        (v.parent as? android.view.ViewGroup)?.removeView(v)
        tutupHasil()
        isi.addView(v, FrameLayout.LayoutParams(-1, -1))
        v.perbarui(if (tanpaPersen) -1 else 0, tahapKustom ?: if (tanpaPersen) "Mempertahankan file asli..." else tahapDefault(0), "")
    }

    private fun tahapDefault(persen: Int): String = FormatProses.tahap(persen, atur != Atur(0, 0, 0, 0, 0))

    private fun perbaruiProses(persen: Int) {
        val v = prosesView ?: return
        if (v.parent == null) return
        if (persen > 0 && persen != persenProses) tahapKustom = null
        persenProses = persen
        val lalu = android.os.SystemClock.elapsedRealtime() - waktuMulaiProses
        v.perbarui(persen, tahapKustom ?: tahapDefault(persen), FormatProses.sisa(lalu, persen))
    }

    private fun sembunyikanProses() { prosesView?.let { (it.parent as? android.view.ViewGroup)?.removeView(it) } }

    /** Mengembalikan pratinjau setelah proses berakhir tanpa hasil (gagal atau dibatalkan). */
    private fun pulihkanPreview() {
        if (layar != 4 || !isVideo || sibuk) return
        if (out == null) siapkanPemutar(pasang = false)
        pilihPreview(true)
    }

    private fun batalkanProsesDariUi() {
        if (!sibuk) return
        batalEkspor()
        sembunyikanProses()
        pulihkanPreview()
        note("Proses dibatalkan. Atur ulang bila perlu, lalu tekan Kirim ke Status.")
    }

    private fun dariKejernihan(v: Int) = Atur(25 + v * 70 / 100, v * 70 / 100, 15 + v * 25 / 100, v * 28 / 100, v * 25 / 100)

    private fun tabAlat(col: LinearLayout) {
        bagian(col, "Gaya")
        barisPreset = chips(listOf("Otomatis", "Jernih", "Potret", "Teks", "Malam"), presetIdx, col, bungkus = true) { i ->
            presetIdx = i
            setAtur(if (i == 0) autoAtur else preset[i - 1])
            if (!isVideo) refreshPreview()
        }
        val geser = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; background = KacaDrawable(this@MainActivity, 24f); setPadding(d(14), 0, d(14), d(8)) }
        col.addView(geser, lp(-1, -2).apply { topMargin = d(10) })
        val stop = { if (!isVideo) refreshPreview() }
        sbKej = slider(geser, "Kejernihan", ((atur.tajam - 25) * 100 / 70).coerceIn(0, 100), onVal = { v ->
            val a = dariKejernihan(v)
            val vals = intArrayOf(a.tajam, a.detail, a.noise, a.kontras, a.warna)
            for (i in 0..4) sbs[i]?.progress = vals[i]
            atur = a
            if (sbKej?.isPressed == true) lepasPreset()
            if (isVideo) sinkronEfek()
        }, onStop = stop)
        sbs[0] = slider(geser, "Pertajam", atur.tajam, onVal = { if (atur.tajam != it) { lepasPreset(); ubah(atur.copy(tajam = it)) } }, onStop = stop)
        sbs[1] = slider(geser, "Detail halus", atur.detail, onVal = { if (atur.detail != it) { lepasPreset(); ubah(atur.copy(detail = it)) } }, onStop = stop)
        sbs[2] = slider(geser, "Kurangi noise", atur.noise, onVal = { if (atur.noise != it) { lepasPreset(); ubah(atur.copy(noise = it)) } }, onStop = stop)
        sbs[3] = slider(geser, "Kontras", atur.kontras, onVal = { if (atur.kontras != it) { lepasPreset(); ubah(atur.copy(kontras = it)) } }, onStop = stop)
        sbs[4] = slider(geser, "Warna hidup", atur.warna, onVal = { if (atur.warna != it) { lepasPreset(); ubah(atur.copy(warna = it)) } }, onStop = stop)
    }

    private fun lepasPreset() {
        if (presetIdx < 0) return
        presetIdx = -1
        barisPreset?.pilih(-1)
    }

    private fun tabHasil(col: LinearLayout) {
        if (isVideo) {
            // Ringkasan hasil tanpa cincin skor: pil kualitas dan empat angka yang paling menentukan.
            val rk = KRingkasan(this)
            ringkasan = rk
            col.addView(rk, lp(-1, -2).apply { topMargin = d(10) })
            bagian(col, "Kualitas asli")
            val ka = text("", 12.5f, redup, col)
            ka.gravity = Gravity.START
            ketAsli = ka
            button("Pertahankan kualitas asli", false, col, 0f, Ikon.VIDEO) { terapkanKualitasAsli() }
            petunjuk("Pixora tidak mengompres ulang saat mengunggah. Pemrosesan di sisi WhatsApp berada di luar kendali Pixora.", col)
        }
        bagian(col, "Resolusi")
        val ket = text("", 12.5f, redup, col)
        ket.gravity = Gravity.START
        fun ukuran() {
            if (isVideo) {
                val r = rencana()
                ket.text = "Hasil ${r.lebar} x ${r.tinggi}. Asli $vW x $vH." + if (r.turunDariPilihan) " Pembesaran dibatasi maksimal 2x agar artefak sumber tidak ikut diperbesar berlebihan." else ""
                segarkanKualitas()
            } else {
                val o = orig!!
                val (w, h) = targetFoto()
                ket.text = "Hasil $w x $h piksel. Asli ${o.width} x ${o.height}."
            }
        }
        chips(if (isVideo) listOf("Otomatis", "720p", "1080p", "1440p", "4K", "Asli") else listOf("Asli", "2x", "4x"),
            if (isVideo) when (resIdx) { Perencana.RES_ASLI -> 5; Perencana.RES_2160 -> 4; Perencana.RES_1440 -> 3; else -> resIdx.coerceIn(0, 2) } else resIdx.coerceIn(0, 2), col, bungkus = true) {
            resIdx = if (isVideo) when (it) { 3 -> Perencana.RES_1440; 4 -> Perencana.RES_2160; 5 -> Perencana.RES_ASLI; else -> it } else it; usang(); ukuran()
            if (isVideo && !sibuk) siapkanPemutar()
        }
        if (!isVideo) {
            bagian(col, "Mode penjernih")
            val tipAi = text("", 12f, redup, col)
            tipAi.gravity = Gravity.START
            fun tipA() {
                tipAi.text = when (aiIdx) {
                    1 -> "Klasik: cepat, menajamkan CAS dan menghaluskan noise."
                    2 -> "AI: rekonstruksi detail untuk semua ukuran foto. Butuh beberapa detik."
                    else -> "Otomatis: AI untuk foto sampai 4 MP, klasik untuk foto resolusi sangat tinggi."
                }
            }
            tipA()
            chips(listOf("Otomatis", "Klasik", "AI"), aiIdx, col, bungkus = true) { aiIdx = it; usang(); tipA() }
        }
        if (isVideo) {
            bagian(col, "Frame rate")
            val tipFps = text("", 12f, redup, col)
            tipFps.gravity = Gravity.START
            fun tipF() {
                val asli = if (fpsAsli > 0f) "${"%.0f".format(fpsAsli)} fps" else "tidak terbaca"
                tipFps.text = when (fpsIdx) {
                    0 -> "Otomatis: gerakan sumber dipertahankan sampai 120 fps. Bila bitrate terbatas, resolusi diturunkan lebih dahulu, baru fps (120, 60, 30). Video asli: $asli."
                    1 -> "Memakai fps sumber ($asli) tanpa batas otomatis. File bisa lebih besar dan bitrate per frame bisa menipis."
                    else -> "30 fps. Pilihan untuk mengutamakan detail pada bitrate terbatas. Video asli: $asli."
                }
            }
            tipF()
            chips(listOf("Otomatis", "Asli", "30 fps"), fpsIdx, col, bungkus = true) { fpsIdx = it; usang(); ukuran(); tipF(); if (!sibuk) siapkanPemutar() }
            bagian(col, "Ukuran dan bitrate")
            petunjuk("Tanpa batas ukuran file. Hasil tidak pernah lebih rendah dari bitrate video asli.", col)
            bagian(col, "Mode kompres")
            val tipMaks = text("", 12f, redup, col)
            tipMaks.gravity = Gravity.START
            fun tipM() {
                tipMaks.text = if (maksimal) "Maksimal: selama resolusi dan fps masih Otomatis, keduanya mengikuti video asli dan tidak pernah diturunkan; pilihanmu sendiri tetap dihormati. Bila encoder hardware gagal, Pixora memakai encoder software dengan fps dan resolusi yang sama, dan bila itu gagal juga, video asli dikirim apa adanya. Bitrate encoder software dibatasi 12 Mbps."
                else "Standar: bila encoder gagal, resolusi dan fps diturunkan bertahap supaya proses selalu selesai."
            }
            tipM()
            chips(listOf("Standar", "Maksimal"), if (maksimal) 1 else 0, col, bungkus = true) { maksimal = it == 1; usang(); ukuran(); tipM(); if (!sibuk) siapkanPemutar() }
            bagian(col, "Suara asli")
            chips(listOf("Nyala", "Mati"), if (asliMute) 1 else 0, col, bungkus = true) { asliMute = it == 1; usang(); player?.volume = if (asliMute) 0f else volAsli / 100f; segarkanKualitas() }
            slider(col, "Volume", volAsli, onVal = { volAsli = it; usang(); if (!asliMute) player?.volume = it / 100f })
        }
        ukuran()
        bagian(col, "Simpan")
        button("Simpan ke galeri", false, col, 0f, Ikon.GALERI) { simpanKeGaleri() }
        if (!isVideo) button("Reset zoom", false, col) { cmp?.reset() }
    }

    private var layarHasil: View? = null
    private var tombolKirim: KTombolKirim? = null
    private var ketTombol: TextView? = null
    private var chipTab: KChips? = null
    private fun tutupHasil() {
        tombolKirim = null; ketTombol = null; layarHasil?.let { isi.removeView(it) }; layarHasil = null }

    /** "Video siap dibagikan": muncul setelah diproses, sebelum dikirim. Semua angka dibaca dari berkas hasil. */
    /** Cuplikan dari tengah video: frame detik ke-0 sering hitam. */
    private fun frameTengah(buka: (MediaMetadataRetriever) -> Unit): Bitmap? {
        val r = MediaMetadataRetriever()
        return try {
            buka(r)
            val ms = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
            val b = r.getFrameAtTime(ms * 500L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC) ?: r.getFrameAtTime(0)
            b?.let { val s = 720f / maxOf(it.width, it.height); if (s < 1f) Bitmap.createScaledBitmap(it, (it.width * s).toInt(), (it.height * s).toInt(), true) else it }
        } catch (e: Throwable) { null } finally { try { r.release() } catch (e: Throwable) {} }
    }

    private fun tampilHasil() {
        val f = out ?: return
        tutupHasil()
        player?.pause(); pemutarHasil?.pause(); pemutarAsli?.pause()
        val asli: Bitmap?; var jadi: Bitmap? = null
        var rincian = ""
        if (isVideo) {
            asli = media?.let { frameTengah { r -> r.setDataSource(this, it) } } ?: videoFrame
            jadi = frameTengah { r -> r.setDataSource(f.absolutePath) }
            try {
                val r = MediaMetadataRetriever()
                r.setDataSource(f.absolutePath)
                var w = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toInt() ?: 0
                var h = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toInt() ?: 0
                val rot = r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toInt() ?: 0
                if (rot == 90 || rot == 270) { val t = w; w = h; h = t }
                val br = (r.extractMetadata(MediaMetadataRetriever.METADATA_KEY_BITRATE)?.toLong() ?: 0L) / 1_000_000.0
                r.release()
                rincian = "$w x $h, ${"%.1f".format(br)} Mbps, ${"%.1f".format(f.length() / 1_048_576.0)} MB"
            } catch (e: Throwable) { rincian = "${"%.1f".format(f.length() / 1_048_576.0)} MB" }
        } else {
            asli = prevSrc ?: orig
            jadi = android.graphics.BitmapFactory.decodeFile(f.absolutePath, android.graphics.BitmapFactory.Options().apply { inSampleSize = 2 })
            rincian = "${"%.1f".format(f.length() / 1_048_576.0)} MB"
        }
        val kol = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; gravity = Gravity.CENTER_HORIZONTAL; setPadding(d(18), d(12), d(18), d(16)) }
        val kepala = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
        val kembali = KTombolIkon(this, Ikon.KEMBALI)
        kembali.setOnClickListener { tutupHasil() }
        kepala.addView(kembali, lp(d(44), d(44)).apply { rightMargin = d(12) })
        kepala.addView(TextView(this).apply { text = if (isVideo) "Video siap dibagikan" else "Foto siap dibagikan"; maxLines = 1; textSize = if (resources.configuration.screenWidthDp < 400) 17.5f else 20f; typeface = Rupa.tebal; setTextColor(gelap) }, lp(0, -2, 1f))
        kepala.addView(Rupa.seni(this, R.drawable.logo), lp(d(36), d(36)))
        kol.addView(kepala, lp(-1, -2))
        kol.addView(Rupa.seni(this, R.drawable.art_done), lp(d(110), d(110)))
        val a = asli; val j = jadi
        val kotakHasil = FrameLayout(this)
        fun putarHasil() { kotakHasil.removeAllViews(); kotakHasil.addView(KPutarHasil(this, f), FrameLayout.LayoutParams(-1, -1)) }
        if (a != null && j != null) kotakHasil.addView(KBandingGambar(this, a, j), FrameLayout.LayoutParams(-1, -1))
        if (isVideo) {
            kotakHasil.addView(TextView(this).apply {
                text = "\u25B6  Putar hasil"; textSize = 13f; typeface = Rupa.tebal; setTextColor(Color.WHITE); gravity = Gravity.CENTER
                setPadding(d(18), 0, d(18), 0); background = bulat(Color.argb(190, 7, 18, 74), 22)
                setOnClickListener { putarHasil() }
            }, FrameLayout.LayoutParams(-2, d(44), Gravity.BOTTOM or Gravity.CENTER_HORIZONTAL).apply { bottomMargin = d(10) })
        }
        if (isVideo || (a != null && j != null)) kol.addView(kotakHasil, lp(-1, d(220)))
        val k = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL; background = KacaDrawable(this@MainActivity, 20f); setPadding(d(14), d(12), d(14), d(12)) }
        k.addView(TextView(this).apply { text = "Siap dikirim"; textSize = 15f; typeface = Rupa.tebal; setTextColor(gelap) })
        k.addView(TextView(this).apply { text = rincian; textSize = 13f; typeface = Rupa.biasa; setTextColor(redup) })
        kol.addView(k, lp(-1, -2).apply { topMargin = d(10) })
        fun keTab() { tutupHasil(); tab = 1; chipTab?.pilih(1); tampilTab() }
        kol.addView(Rupa.barisPilih(this, R.drawable.fit_image, "Kualitas gambar", "Ubah resolusi dan mode") { keTab() }, lp(-1, -2).apply { topMargin = d(8) })
        if (isVideo) kol.addView(Rupa.barisPilih(this, R.drawable.nav_fps, "Kelancaran", "Ubah frame rate") { keTab() }, lp(-1, -2).apply { topMargin = d(8) })
        val bgEt = kotakInput()
        val et = EditText(this).apply {
            hint = "Keterangan (boleh kosong)"; textSize = 15f; typeface = Rupa.biasa; setTextColor(gelap); setHintTextColor(Tema.teks3)
            setPadding(d(16), d(12), d(16), d(12)); background = bgEt
            setOnFocusChangeListener { _, ada -> bgEt.fokus = if (ada) 1f else 0f }
        }
        kol.addView(et, lp(-1, -2).apply { topMargin = d(8) })
        val tk = KTombolKirim(this)
        val ketKirimTombol = TextView(this).apply { textSize = 13f; typeface = Rupa.biasa; setTextColor(redup); gravity = Gravity.CENTER; minHeight = d(20) }
        tombolKirim = tk; ketTombol = ketKirimTombol
        tk.setOnClickListener {
            if (tk.bisaKirim) { send(et.text.toString()); tampilProgres() }
        }
        kol.addView(tk, lp(-1, d(70)).apply { topMargin = d(10) })
        kol.addView(ketKirimTombol, lp(-1, -2).apply { bottomMargin = d(6) })
        val baris = LinearLayout(this)
        if (isVideo) button("Pratinjau", false, baris, 1f, Ikon.MAIN) { putarHasil() }
        button("Simpan", false, baris, 1f, Ikon.UNDUH) { simpanKeGaleri() }
        kol.addView(baris, lp(-1, -2))
        val s = ScrollView(this).apply { setBackgroundColor(Tema.ink0); isClickable = true; isVerticalScrollBarEnabled = false; addView(kol) }
        isi.addView(s, FrameLayout.LayoutParams(-1, -1))
        layarHasil = s
        s.alpha = 0f; s.translationY = d(24).toFloat()
        s.animate().alpha(1f).translationY(0f).setDuration(340).setInterpolator(mulus).start()
        if (Kirim.aktif) tampilProgres()
    }

    private fun kirimDialog() {
        if (sibuk) { note("Tunggu, masih memproses..."); return }
        if (out == null) {
            kirimSetelah = true
            if (isVideo) { faktorBr = 1.0; exportVideo(0, 60000, false) } else terapkanFoto()
            return
        }
        tampilHasil()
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
        val urutan = urutanEkspor
        val a = atur
        val (w, h) = targetFoto()
        val cocokOtomatis = PenjernihAi.cocokOtomatis(o)
        val coba = aiIdx == 2 || (aiIdx == 0 && cocokOtomatis)
        var dipakai = false
        note(if (coba) "Menjernihkan dengan AI, tunggu sebentar..." else "Memproses foto $w x $h, tunggu sebentar...")
        thread {
            try {
                val r = if (coba) {
                    try {
                        val ai = PenjernihAi.jernihkan(this, o, w, h) { p -> runOnUiThread { note("Menjernihkan dengan AI $p%...") } }
                        dipakai = true
                        try {
                            // Terapkan sentuhan akhir sesuai pengaturan pengguna (halus, tajam CAS, kontras, warna).
                            val pAkhir = Atur(
                                tajam = (a.tajam * 0.55f).roundToInt(),
                                detail = (a.detail * 0.45f).roundToInt(),
                                noise = (a.noise * 0.40f).roundToInt(),
                                kontras = a.kontras,
                                warna = a.warna
                            )
                            Enhancer.jernihkan(ai, pAkhir, ai.width, ai.height)
                        } finally {
                            if (!ai.isRecycled) ai.recycle()
                        }
                    } catch (e: Throwable) { Enhancer.jernihkan(o, a, w, h) }
                } else Enhancer.jernihkan(o, a, w, h)
                val ket = when {
                    dipakai -> " Dijernihkan dengan AI."
                    coba -> " AI tidak bisa dijalankan di HP ini, memakai mode klasik."
                    else -> ""
                }
                val f = File(cacheDir, "hd_${System.nanoTime()}.jpg")
                f.outputStream().use { r.compress(Bitmap.CompressFormat.JPEG, 97, it) }
                runOnUiThread {
                    // Dibatalkan atau media sudah diganti selagi memproses: buang hasilnya.
                    if (urutan != urutanEkspor) { f.delete(); return@runOnUiThread }
                    cacheDir.listFiles()?.forEach { if (it.name.startsWith("hd_") && it.name != f.name) it.delete() }
                    sibuk = false
                    gen++
                    cmp?.set(o, r)
                    out = f
                    note("Sudah HD $w x $h (${"%.1f".format(f.length() / 1048576.0)} MB).$ket Cubit foto untuk memeriksa detail.")
                    val lanjutKirim = kirimSetelah
                    val lanjutSimpan = simpanSetelah
                    kirimSetelah = false; simpanSetelah = false
                    if (lanjutKirim) kirimDialog() else if (lanjutSimpan) simpanKeGaleri()
                }
            } catch (e: Throwable) { runOnUiThread { if (urutan == urutanEkspor) { sibuk = false; kirimSetelah = false; simpanSetelah = false; note("Gagal: ${ramah(e)}") } } }
        }
    }

    /** Menyimpan hasil ke galeri (Movies/Pixora atau Pictures/Pixora). Memproses dulu bila hasil belum ada. */
    private fun simpanKeGaleri() {
        if (sibuk) { note("Tunggu, masih memproses..."); return }
        val f = out
        if (f == null) {
            simpanSetelah = true
            if (isVideo) { faktorBr = 1.0; exportVideo(0, 60000, false) } else terapkanFoto()
            return
        }
        if (Build.VERSION.SDK_INT < 29 && checkSelfPermission(Manifest.permission.WRITE_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.WRITE_EXTERNAL_STORAGE), 22)
            note("Izinkan akses penyimpanan, lalu tekan Simpan ke galeri lagi.")
            return
        }
        val video = isVideo
        thread {
            try {
                val nama = "Pixora_" + java.text.SimpleDateFormat("yyyyMMdd_HHmmss", java.util.Locale.US).format(java.util.Date()) + "." + f.extension
                val mime = if (video) "video/mp4" else "image/jpeg"
                val folder = if (video) android.os.Environment.DIRECTORY_MOVIES else android.os.Environment.DIRECTORY_PICTURES
                if (Build.VERSION.SDK_INT >= 29) {
                    val v = android.content.ContentValues().apply {
                        put(android.provider.MediaStore.MediaColumns.DISPLAY_NAME, nama)
                        put(android.provider.MediaStore.MediaColumns.MIME_TYPE, mime)
                        put(android.provider.MediaStore.MediaColumns.RELATIVE_PATH, "$folder/Pixora")
                        put(android.provider.MediaStore.MediaColumns.IS_PENDING, 1)
                    }
                    val koleksi = if (video) android.provider.MediaStore.Video.Media.EXTERNAL_CONTENT_URI else android.provider.MediaStore.Images.Media.EXTERNAL_CONTENT_URI
                    val uri = contentResolver.insert(koleksi, v) ?: throw java.io.IOException("Galeri menolak membuat berkas")
                    try {
                        (contentResolver.openOutputStream(uri) ?: throw java.io.IOException("Tidak bisa menulis ke galeri")).use { o -> f.inputStream().use { it.copyTo(o) } }
                        val selesai = android.content.ContentValues().apply { put(android.provider.MediaStore.MediaColumns.IS_PENDING, 0) }
                        contentResolver.update(uri, selesai, null, null)
                    } catch (e: Throwable) { contentResolver.delete(uri, null, null); throw e }
                } else {
                    @Suppress("DEPRECATION")
                    val dir = File(android.os.Environment.getExternalStoragePublicDirectory(folder), "Pixora")
                    dir.mkdirs()
                    val tujuan = File(dir, nama)
                    f.copyTo(tujuan, overwrite = true)
                    android.media.MediaScannerConnection.scanFile(this, arrayOf(tujuan.absolutePath), arrayOf(mime), null)
                }
                runOnUiThread {
                    note("Tersimpan di galeri: ${if (video) "Movies" else "Pictures"}/Pixora/$nama")
                    Toast.makeText(this, "Tersimpan di galeri", Toast.LENGTH_SHORT).show()
                }
            } catch (e: Throwable) { runOnUiThread { note("Gagal menyimpan ke galeri: ${ramah(e)}") } }
        }
    }

    // ---------- video ----------
    private fun frameAt(u: Uri, us: Long): Bitmap? {
        val r = MediaMetadataRetriever()
        return try {
            r.setDataSource(this, u)
            r.getFrameAtTime(us.coerceAtLeast(0L), MediaMetadataRetriever.OPTION_CLOSEST)
        } catch (e: Exception) {
            null
        } finally {
            try { r.release() } catch (_: Exception) {}
        }
    }

    /** Analisis beberapa momen video agar Auto tidak ditentukan satu frame yang kebetulan tajam/buram. */
    private fun otomatisVideo(u: Uri, durasiUs: Long, frameAwal: Bitmap): Atur {
        val hasil = ArrayList<Atur>(3)
        hasil.add(Enhancer.otomatisVideo(frameAwal))
        val waktu = longArrayOf(durasiUs / 3L, durasiUs * 2L / 3L).filter { it > 0L }.distinct()
        for (t in waktu) {
            val frame = frameAt(u, t) ?: continue
            try {
                hasil.add(Enhancer.otomatisVideo(frame))
            } finally {
                if (!frame.isRecycled) frame.recycle()
            }
        }
        fun rata(pilih: (Atur) -> Int): Int = hasil.map(pilih).average().roundToInt()
        return Atur(
            rata { it.tajam }, rata { it.detail }, rata { it.noise },
            rata { it.kontras }, rata { it.warna }
        )
    }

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

    private fun exportVideo(
        startUs: Long,
        lenMs: Long,
        pratinjau: Boolean,
        ulang: Int = 0,
        tahapCadangan: Int = 0,
        paksaEncode: Boolean = false,
        riwayatEncoder: List<String> = emptyList(),
        salinDarurat: Boolean = false
    ) {
        if (tahapCadangan == 0 && ulang == 0 && !paksaEncode) {
            detailEksporTerakhir = null
            if (::info.isInitialized) { info.setOnClickListener(null); info.isClickable = false; info.isFocusable = false }
        }
        val strategi = StrategiEncoder.untukTahap(if (salinDarurat) 0 else tahapCadangan, maksimal)
        if (strategi == null) {
            note("Strategi encoder tidak dikenal. Batalkan ekspor dan coba lagi.")
            return
        }
        val cadangan = tahapCadangan > 0
        if (sibuk) return
        val u = media ?: return
        // Dua proses video sekaligus menghabiskan memori encoder.
        if (FpsKerja.aktif) {
            kirimSetelah = false; simpanSetelah = false
            note("Proses Naikkan FPS masih berjalan. Tunggu selesai, lalu coba lagi.")
            return
        }
        sibuk = true
        val urutanIni = urutanEkspor
        layarNyala(true)
        mulaiProses()
        // Pemutar dilepas dulu: decoder dan GPU yang dipakai berbarengan membuat proses macet.
        player?.release(); player = null; vEfek = null; vDeblok = null
        lepasPemutarHasil()
        if (layar == 4) { pilihPreview(true); tampilkanProses("Menjernihkan video", false, segar = tahapCadangan == 0 && ulang == 0) }
        val versiAwal = versi
        val mbBatas = 0
        // Pratinjau 3 detik memakai rencana video penuh: bila memakai anggaran 3 detik, bitrate-nya
        // jauh lebih tinggi dari hasil akhir dan pratinjau akan tampak lebih bagus daripada kenyataan.
        // Profil fallback dihitung lokal; pilihan pengguna pada UI tidak pernah ditimpa.
        val modeResEfektif = if (maksimal) resAktif() else if (cadangan) {
            // Batas berlaku pada ukuran HASIL (termasuk video kecil yang dinaikkan), bukan ukuran sumber.
            val diminta = rencana(resIdx, fpsAktif()).resolusi
            StrategiEncoder.modeResolusiEfektif(strategi, diminta).let { if (it == Perencana.RES_OTOMATIS) resIdx else it }
        } else resIdx
        val modeFpsEfektif = StrategiEncoder.modeFpsEfektif(strategi, fpsAktif())
        // Mode Maksimal: shader Pixora hanya ditinggalkan pada tahap yang memintanya. Mode Standar: semua tahap cadangan.
        val tanpaShader = if (maksimal) strategi.tanpaShader else cadangan
        var rc = rencana(modeResEfektif, modeFpsEfektif)
        // FPS pilihan pengguna dipertahankan. Bila chip tidak sanggup, resolusinya yang diturunkan ke 720p.
        val panjang = max(vW, vH).toLong() * rc.resolusi / max(1, min(vW, vH))
        if (tahapCadangan == 0 && rc.resolusi > 720 && !PembatasEncoder.hardwareSanggup(panjang.toInt(), rc.resolusi, rc.fps)) {
            rc = rencana(Perencana.RES_720, modeFpsEfektif)
            note("HP ini tidak sanggup 1080p di ${rc.fps.roundToInt()} fps, jadi dibuat ${rc.resolusi}p dengan FPS tetap.")
        }
        // Encoder software di HP ini hanya menerima sampai 12 Mbps; tanpa pembatasan, tahap software tidak punya kandidat.
        val br = if (strategi.jalur == StrategiEncoder.Jalur.SOFTWARE_SAJA) min(rc.bitrate, 12_000_000) else rc.bitrate
        aurora?.jeda(true)
        // Saat preview digeser tepat ke ujung video, helper mengambil segmen terakhir yang utuh.
        val rentangKlip = RentangKlip.hitung(startUs, lenMs, durUs)
        if (rentangKlip == null) {
            sibuk = false; layarNyala(false); hentiProses(); sembunyikanProses(); pulihkanPreview()
            note("Rentang video tidak valid. Geser posisi pratinjau sedikit ke kiri lalu coba lagi.")
            return
        }
        val klip = MediaItem.ClippingConfiguration.Builder()
            .setStartPositionMs(rentangKlip.mulaiMs).setEndPositionMs(rentangKlip.akhirMs).build()
        val item = MediaItem.Builder().setUri(u).setClippingConfiguration(klip).build()
        // Jangan paksa 30 fps. Transformer mempertahankan cadence sumber bila
        // decoder/encoder perangkat mendukungnya; video 30 fps tidak diubah
        // menjadi 120 fps palsu dengan menggandakan frame.
        // Video 120 fps dikecilkan rapi ke 60 (atau 30) fps sebelum efek berat, supaya GPU tidak
        // memproses frame yang akan dibuang dan bit per frame cukup untuk tampil HD.
        val batasFps = rc.fps
        val fx = ArrayList<Effect>()
        if (!tanpaShader) {
            if (modeFpsEfektif != Perencana.FPS_ASLI && (fpsAsli <= 0f || fpsAsli > batasFps + 1f)) {
                // Kelipatan bulat (120 ke 60, 60 ke 30): ambil tiap frame ke-n supaya ritme gerak rata
                // dan tidak patah-patah. Rasio tidak bulat (mis. 90 ke 60) memakai penurun frame bawaan.
                val rasio = if (fpsAsli > 0f) fpsAsli / batasFps else 0f
                val n = Math.round(rasio)
                if (n >= 2 && Math.abs(rasio - n) < 0.08f * n) fx.add(FrameDropEffect.createSimpleFrameDropEffect(fpsAsli, batasFps))
                else fx.add(FrameDropEffect.createDefaultFrameDropEffect(batasFps))
            }
            // Jalur normal: deblocking -> skala -> enhancement.
            fx.add(DeblokEffect(kuatDeblok(atur)))
            fx.add(SkalaEffect(rc.resolusi, true))
            fx.add(efek(atur, rc.kekuatan))
        } else {
            // Jalur kompatibilitas hanya menggunakan efek bawaan Media3, bukan shader kustom Pixora.
            // Presentation mempertahankan rasio aspek dan membulatkan sisi yang dihitung ke genap.
            if (modeFpsEfektif != Perencana.FPS_ASLI && (fpsAsli <= 0f || fpsAsli > batasFps + 1f)) {
                fx.add(FrameDropEffect.createDefaultFrameDropEffect(batasFps))
            }
            if (vW > 0 && vH > 0 && min(vW, vH) > rc.resolusi) {
                val skalaAman = rc.resolusi.toFloat() / min(vW, vH).toFloat()
                val lebarAman = max(8, (vW * skalaAman).roundToInt() / 8 * 8)
                val tinggiAman = max(8, (vH * skalaAman).roundToInt() / 8 * 8)
                fx.add(Presentation.createForWidthAndHeight(
                    lebarAman, tinggiAman, Presentation.LAYOUT_STRETCH_TO_FIT
                ))
            }
        }
        val main = EditedMediaItem.Builder(item)
            .setEffects(Effects(if (asliMute) listOf() else volume(volAsli / 100f), fx))
            .setRemoveAudio(asliMute).build()
        // Setiap percobaan memakai file sementara unik. Jangan memakai ulang hd.mp4 yang mungkin
        // masih menjadi hasil sebelumnya atau masih dibuka muxer setelah percobaan gagal.
        val jenisKeluaran = if (pratinjau) "preview" else "export"
        val f = File(cacheDir, "pixora_${jenisKeluaran}_${System.nanoTime()}_${tahapCadangan}_${ulang}.mp4")
        // Biarkan MediaCodec memilih level H.264 yang cocok dengan resolusi dan frame rate sumber.
        // Media3 memakai interval keyframe default yang paling kompatibel dengan perangkat.
        // Encoder normal memakai bitrate terencana. Jalur kompatibilitas sengaja TIDAK
        // memaksakan bitrate/VBR custom: beberapa encoder vendor menolak format tersebut.
        // Stage 0: bitrate VBR terencana. Fallback bergantian SW-VBR, SW-CBR, HW-CBR, HW-VBR.
        // Operating-rate/priority tetap dinonaktifkan karena vendor codec dapat menolak parameter ini.
        val modeBitrate = when (strategi.modeBitrate) {
            StrategiEncoder.ModeBitrate.VBR -> MediaCodecInfo.EncoderCapabilities.BITRATE_MODE_VBR
            StrategiEncoder.ModeBitrate.CBR -> MediaCodecInfo.EncoderCapabilities.BITRATE_MODE_CBR
        }
        // Decoder dan encoder dipilih terpisah: bila hanya decoder chip yang tidak sanggup, encoder chip tetap dipakai.
        val dekoderBerat = DekoderSoftware.melampauiChip(mimeVideoSumber, vW, vH, fpsAsli)
        val dekoderLunak = strategi.jalur == StrategiEncoder.Jalur.SOFTWARE_SAJA || dekoderBerat ||
            riwayatEncoder.any { "type=VideoDecoder" in it }
        if (dekoderLunak && strategi.jalur != StrategiEncoder.Jalur.SOFTWARE_SAJA)
            note("Video ${min(vW, vH)}p di atas kemampuan decoder HP ini. Memakai decoder cadangan, prosesnya lebih lama.")
        val selector = selectorKompatibel(
            modeBitrate = modeBitrate,
            hanyaSoftware = strategi.jalur == StrategiEncoder.Jalur.SOFTWARE_SAJA,
            bitrateDiminta = if (strategi.gunakanBitrateRencana) br else null
        )
        val pengaturanEncoder = pengaturanEncoderAman(
            if (strategi.gunakanBitrateRencana) br else null,
            modeBitrate
        )
        val enc = DefaultEncoderFactory.Builder(this)
            .setVideoEncoderSelector(selector)
            .setRequestedVideoEncoderSettings(pengaturanEncoder)
            .setEnableFallback(true)
            .build()
        val ph = ProgressHolder()
        var jalan = true
        fun beres() {
            jalan = false; sibuk = false; trafo = null; layarNyala(false)
            aurora?.jeda(false); pbExport?.visibility = View.GONE
            hentiProses()
            sembunyikanProses()
            if (!terlihat) kabari("Proses video selesai. Ketuk untuk membuka.", 0, false)
            if (layar == 4) { if (out == null) siapkanPemutar(pasang = false); pilihPreview(true); tampilTab(); if (!terlihat) player?.pause() }
        }
        fun cobaProfilBerikutnya(detail: String) {
            if (tahapCadangan == 0 && "type=VideoEncoder" in detail && riwayatEncoder.none { "[ulang-chip]" in it }) {
                note("Encoder chip belum siap. Mencoba sekali lagi...")
                val urutan = urutanEkspor
                pewaktu.postDelayed({
                    if (urutan == urutanEkspor) exportVideo(startUs, lenMs, pratinjau, ulang, 0, paksaEncode = paksaEncode,
                        riwayatEncoder = riwayatEncoder + "[ulang-chip] Tahap 0 gagal: ${detail.take(1400)}", salinDarurat = salinDarurat)
                }, 1500)
                return
            }
            val tahapBerikut = tahapCadangan + 1
            // Simpan ringkasan tahap sebelumnya agar dialog akhir menjelaskan seluruh percobaan,
            // bukan hanya kegagalan encoder yang terakhir.
            val riwayatBaru = (riwayatEncoder + "Tahap $tahapCadangan gagal: ${detail.take(1400)}").takeLast(5)
            val profil = StrategiEncoder.untukTahap(tahapBerikut, maksimal)
            if (profil == null && !pratinjau && klipUtuhSumber(startUs, lenMs) &&
                ukuranSumberByte in 1L..BATAS_KIRIM_ASLI && min(vW, vH) <= 1080) {
                // Jaring pengaman semua mode: bila setiap strategi encoder gagal, kirim video asli apa adanya
                // daripada berakhir dengan galat.
                note("Encoder HP ini tidak sanggup mengompres video ini. Mengirim video asli apa adanya...")
                faktorBr = 1.0
                exportVideo(
                    startUs, lenMs, false, ulang, tahapBerikut,
                    paksaEncode = true, riwayatEncoder = riwayatBaru, salinDarurat = true
                )
                return
            }
            if (profil == null) {
                kirimSetelah = false; simpanSetelah = false
                beres()
                note("Ekspor gagal setelah semua strategi encoder dicoba. Buka detail teknis untuk diagnosis.")
                tampilkanDetailGalatEkspor((riwayatBaru + detail).joinToString("\n\n---\n\n").take(10000))
                return
            }
            val resolusiTeks = profil.batasSisiPendek?.let { "${it}p" } ?: if (maksimal) "resolusi asli" else "resolusi otomatis"
            val modeTeks = when (profil.jalur) {
                StrategiEncoder.Jalur.SOFTWARE_SAJA -> "encoder software"
                StrategiEncoder.Jalur.DEFAULT -> "encoder standar perangkat"
            }
            val bitrateTeks = when (profil.modeBitrate) {
                StrategiEncoder.ModeBitrate.VBR -> "VBR"
                StrategiEncoder.ModeBitrate.CBR -> "CBR"
            }
            val fpsTeks = profil.batasFps?.let { "maks. ${it} fps" } ?: "FPS sumber"
            note("Encoder utama gagal. Mencoba $resolusiTeks / $fpsTeks, $modeTeks ($bitrateTeks)" + (if (profil.gunakanBitrateRencana) ", bitrate tetap sesuai rencana." else ", bitrate bawaan codec (kualitas bisa turun)."))
            faktorBr = 1.0
            // Codec yang gagal dilepas secara tertunda oleh sistem. Beri jeda sebelum membuat yang baru.
            sibuk = true
            val urutan = urutanEkspor
            System.gc()
            pewaktu.postDelayed({
                if (urutan == urutanEkspor) {
                    sibuk = false
                    exportVideo(
                        startUs, lenMs, pratinjau, ulang, tahapBerikut,
                        paksaEncode = true, riwayatEncoder = riwayatBaru
                    )
                }
            }, 2_000)
        }
        // Bila sumber sudah MP4/H.264 yang cukup bersih dan semua pengaturan masih netral,
        // salin byte aslinya. Ini menghindari generasi kompresi baru yang tidak diperlukan.
        if (!pratinjau && (salinDarurat || (!paksaEncode && bolehPertahankanSumber(startUs, lenMs, mbBatas)))) {
            tampilkanProses(if (salinDarurat) "Mengirim video asli" else "Menyalin video asli", true)
            note(if (salinDarurat) "Mengirim video asli apa adanya tanpa encode ulang..." else "Video sumber sudah bagus. Mempertahankan file asli tanpa encode ulang...")
            thread {
                var hasil: Periksa.Hasil? = null
                var gagal: Throwable? = null
                try {
                    u.let { uri ->
                        val input = contentResolver.openInputStream(uri) ?: throw IllegalStateException("Tidak bisa membuka video sumber")
                        input.use { ins -> f.outputStream().buffered(1 shl 16).use { outs -> ins.copyTo(outs, 1 shl 16) } }
                    }
                    // Faststart hanya memindahkan indeks MP4; video/audio tidak dikompresi ulang.
                    Faststart.perbaiki(f)
                    hasil = Periksa.video(f, mbBatas, salinan = true)
                    if (hasil?.ok != true) throw IllegalStateException("Sumber tidak lolos pemeriksaan kompatibilitas: " + (hasil?.kritis?.joinToString("; ") ?: "tanpa hasil"))
                } catch (e: Throwable) {
                    gagal = e
                }
                runOnUiThread {
                    if (urutanIni != urutanEkspor || media != u) { f.delete(); return@runOnUiThread }
                    if (gagal != null || hasil?.ok != true) {
                        f.delete()
                        beres()
                        val alasanSalin = "Salin langsung gagal: " +
                            (gagal?.message ?: gagal?.toString() ?: hasil?.kritis?.joinToString("; ") ?: "alasan tidak diketahui")
                        if (salinDarurat) {
                            kirimSetelah = false; simpanSetelah = false
                            note("Ekspor gagal: encoder HP tidak sanggup dan video asli juga tidak bisa disalin. Ketuk untuk detail teknis.")
                            tampilkanDetailGalatEkspor((riwayatEncoder + alasanSalin).joinToString("\n\n---\n\n").take(10000))
                        } else {
                            note("Sumber tidak dapat dipertahankan langsung; Pixora mencoba ekspor kompatibel...")
                            exportVideo(
                                startUs, lenMs, false, ulang, tahapCadangan, paksaEncode = true,
                                riwayatEncoder = riwayatEncoder + alasanSalin
                            )
                        }
                    } else {
                        val rp = hasil!!
                        val lanjutKirim = kirimSetelah
                        val lanjutSimpan = simpanSetelah
                        kirimSetelah = false; simpanSetelah = false
                        out = f; cmpFile = f; cmpOffsetUs = 0L; cmpDurUs = min(60_000_000L, durUs)
                        beres()
                        cmpBar?.apply { isEnabled = true; progress = 0 }
                        if (modePreview != ModePreview.HASIL) pilihPreview(true)
                        note((if (salinDarurat) "Encoder HP ini tidak sanggup mengompres video ini, jadi video asli dikirim apa adanya (tanpa penjernihan). " else "") + "Video asli dipertahankan: ${rp.ringkas}. Tidak ada encode ulang." +
                            if (rp.peringatan.isNotEmpty()) " Catatan: ${rp.peringatan.joinToString("; ")}." else "")
                        if (riwayatEncoder.isNotEmpty()) {
                            detailEksporTerakhir = riwayatEncoder.joinToString("\n\n---\n\n").take(10000)
                            info.text = "${info.text}\nKetuk pesan ini untuk detail teknis."
                            info.maxLines = 7
                            info.ellipsize = TextUtils.TruncateAt.END
                            info.setOnClickListener { detailEksporTerakhir?.let { tampilkanDetailGalatEkspor(it) } }
                            info.isClickable = true; info.isFocusable = true
                        }
                        if (lanjutKirim) kirimDialog() else if (lanjutSimpan) simpanKeGaleri()
                    }
                }
            }
            return
        }

        val t = try {
            Transformer.Builder(this).setVideoMimeType(MimeTypes.VIDEO_H264).setAudioMimeType(MimeTypes.AUDIO_AAC)
            .setEncoderFactory(PembatasEncoder(enc, batasFps))
            .apply { if (dekoderLunak) setAssetLoaderFactory(DekoderSoftware.pabrik(this@MainActivity)) }
            .addListener(object : Transformer.Listener {
                override fun onCompleted(c: Composition, r: ExportResult) {
                    jalan = false; trafo = null
                    val targetByte = mbBatas * 1048576.0 * 0.975
                    if (!pratinjau && mbBatas > 0 && ulang < 2 && f.length() > targetByte) {
                        // Koreksi bitrate proporsional dan kecil. Versi sebelumnya mengulang saat file
                        // baru melewati 95% batas lalu memangkas bitrate 12%, membuang kualitas tanpa perlu.
                        val koreksiUkuran = (targetByte / f.length().toDouble() * 0.99).coerceIn(0.25, 0.99)
                        faktorBr *= koreksiUkuran
                        note("Menyesuaikan ukuran file tanpa menurunkan kualitas lebih dari yang diperlukan...")
                        runCatching { f.delete() }
                        sibuk = false
                        exportVideo(startUs, lenMs, false, ulang + 1, tahapCadangan, paksaEncode = true)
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
                        var hasilPeriksa: Periksa.Hasil? = null
                        var galatPemeriksaan: Throwable? = null
                        try {
                            Faststart.perbaiki(f)
                            hasilPeriksa = Periksa.video(f, mbBatas)
                        } catch (e: Throwable) {
                            galatPemeriksaan = e
                            android.util.Log.e("PixoraExport", "Pemeriksaan pasca-ekspor gagal", e)
                        }
                        runOnUiThread {
                            if (urutanIni != urutanEkspor || media != u) { f.delete(); return@runOnUiThread }
                            val lanjutKirim = kirimSetelah
                            val lanjutSimpan = simpanSetelah
                            kirimSetelah = false; simpanSetelah = false
                            beres()
                            val rp = hasilPeriksa
                            when {
                                galatPemeriksaan != null -> {
                                    runCatching { f.delete() }
                                    out = null; cmpFile = null
                                    note("Video berhasil diekspor, tetapi pemeriksaan hasil gagal. Detail teknis dapat dilihat di log aplikasi.")
                                    tampilkanDetailGalatEkspor(rincianGalatEkspor(galatPemeriksaan!!))
                                }
                                versi != versiAwal -> {
                                    runCatching { f.delete() }
                                    note("Pengaturan berubah saat memproses. Tekan Jernihkan video lagi.")
                                }
                                rp == null -> {
                                    runCatching { f.delete() }
                                    note("Pemeriksaan hasil tidak mengembalikan data. Coba ekspor sekali lagi.")
                                }
                                !rp.ok -> {
                                    runCatching { f.delete() }
                                    note("Pemeriksaan gagal: ${rp.kritis.joinToString("; ")}. Jernihkan ulang dengan pengaturan lain.")
                                }
                                else -> {
                                    detailEksporTerakhir = null
                                    info.setOnClickListener(null); info.isClickable = false; info.isFocusable = false
                                    out = f; cmpFile = f; cmpOffsetUs = 0; cmpDurUs = min(60_000_000L, durUs)
                                    cmpBar?.apply { isEnabled = true; progress = 0 }
                                    if (modePreview != ModePreview.HASIL) pilihPreview(true)
                                    val bpsAsli = Perencana.bpsSumber(sumberVideo())
                                    val bpsHasil = if (rp.durasiMs > 0L) f.length() * 8.0 / (rp.durasiMs / 1000.0) else 0.0
                                    val banding = if (bpsAsli > 0.0 && bpsHasil > 0.0) {
                                        val rendah = bpsHasil < bpsAsli * 0.95
                                        " Asli ${"%.1f".format(bpsAsli / 1e6)} Mbps, hasil ${"%.1f".format(bpsHasil / 1e6)} Mbps" +
                                            (if (rendah) " (PERHATIAN: lebih rendah dari asli)." else " (tidak lebih rendah dari asli).")
                                    } else ""
                                    val infoCadangan = if (tahapCadangan > 0) " Encoder utama gagal di HP ini, jadi hasil memakai ${rc.resolusi}p (tahap $tahapCadangan)." else ""
                                    note("Video siap: ${rp.ringkas}.$banding$infoCadangan" + if (rp.peringatan.isNotEmpty()) " Catatan: ${rp.peringatan.joinToString("; ")}." else if (tahapCadangan > 0 || riwayatEncoder.isNotEmpty()) "" else " Semua pemeriksaan lolos.")
                                    if (riwayatEncoder.isNotEmpty()) {
                                        // Penyebab kegagalan tahap sebelumnya tetap bisa dibaca walau tahap cadangan berhasil.
                                        detailEksporTerakhir = riwayatEncoder.joinToString("\n\n---\n\n").take(10000)
                                        info.text = "${info.text}\nKetuk pesan ini untuk detail teknis."
                                        info.maxLines = 7
                                        info.ellipsize = TextUtils.TruncateAt.END
                                        info.setOnClickListener { detailEksporTerakhir?.let { tampilkanDetailGalatEkspor(it) } }
                                        info.isClickable = true; info.isFocusable = true
                                    }
                                    if (lanjutKirim) kirimDialog() else if (lanjutSimpan) simpanKeGaleri()
                                }
                            }
                        }
                    }
                }
                override fun onError(c: Composition, r: ExportResult, e: ExportException) {
                    jalan = false; trafo = null; sibuk = false
                    runCatching { f.delete() }
                    val detailGalat = rincianGalatEkspor(e)
                    android.util.Log.e("PixoraExport", "Tahap encoder $tahapCadangan gagal", e)
                    if (tahapCadangan < 4) {
                        aurora?.jeda(false)
                        cobaProfilBerikutnya(detailGalat)
                    } else {
                        kirimSetelah = false; simpanSetelah = false
                        beres()
                        note("Ekspor gagal setelah mencoba encoder software dan hardware. Detail disimpan untuk diagnosis.")
                        tampilkanDetailGalatEkspor(
                            (riwayatEncoder + "Tahap $tahapCadangan gagal: $detailGalat")
                                .joinToString("\n\n---\n\n").take(10000)
                        )
                    }
                }
            }).build()
        } catch (e: Throwable) {
            val detailGalat = rincianGalatEkspor(e)
            runCatching { f.delete() }
            // Tidak memulihkan pratinjau di sini: percobaan berikutnya langsung memakai GPU dan decoder lagi, dan beres() memulihkannya bila semua profil habis.
            sibuk = false; layarNyala(false); aurora?.jeda(false); hentiProses()
            if (tahapCadangan < 4) cobaProfilBerikutnya(detailGalat)
            else {
                beres()
                note("Pixora gagal menyiapkan encoder setelah semua profil kompatibilitas dicoba.")
                tampilkanDetailGalatEkspor(
                    (riwayatEncoder + "Tahap $tahapCadangan gagal menyiapkan encoder: $detailGalat")
                        .joinToString("\n\n---\n\n").take(10000)
                )
            }
            return
        }
        trafo = t
        val komposisi = try {
            Composition.Builder(listOf(EditedMediaItemSequence(listOf(main), false)))
                .setHdrMode(if (tanpaShader) Composition.HDR_MODE_TONE_MAP_HDR_TO_SDR_USING_MEDIACODEC else Composition.HDR_MODE_TONE_MAP_HDR_TO_SDR_USING_OPEN_GL)
                .build()
        } catch (e: Throwable) {
            val detailGalat = rincianGalatEkspor(e)
            runCatching { f.delete() }
            trafo = null; sibuk = false
            beres()
            note("Gagal menyiapkan komposisi video. Buka detail teknis untuk diagnosis.")
            tampilkanDetailGalatEkspor(
                (riwayatEncoder + "Tahap $tahapCadangan gagal menyiapkan komposisi: $detailGalat")
                    .joinToString("\n\n---\n\n").take(10000)
            )
            return
        }
        val durasiAktifMs = max(1L, min(lenMs, max(1L, durUs / 1000L - startUs / 1000L)))
        val batasMacet = when {
            tahapCadangan in 1..2 -> max(240_000L, min(900_000L, durasiAktifMs * 12L))
            tahapCadangan >= 3 || rc.fps > 61f -> max(120_000L, min(360_000L, durasiAktifMs * 6L))
            else -> max(90_000L, min(240_000L, durasiAktifMs * 4L))
        }
        var jejak = ""
        var bergerak = android.os.SystemClock.elapsedRealtime()
        pewaktu.post(object : Runnable {
            override fun run() {
                if (!jalan || trafo !== t) return
                val st = t.getProgress(ph)
                val persen = if (st == Transformer.PROGRESS_STATE_AVAILABLE) ph.progress else 0
                if (st == Transformer.PROGRESS_STATE_AVAILABLE) perbaruiProses(persen)
                if (prosesAktif && !jejak.startsWith("$persen:")) kabari("Menjernihkan video $persen%", persen, true)
                val kini = android.os.SystemClock.elapsedRealtime()
                val baru = "$persen:${f.length()}"
                if (baru != jejak) { jejak = baru; bergerak = kini }
                // Batas tanpa kemajuan lebih longgar untuk encoder software yang memang lebih lambat.
                if (kini - bergerak > batasMacet) {
                    jalan = false
                    try { t.cancel() } catch (e: Throwable) {}
                    runCatching { f.delete() }
                    trafo = null; sibuk = false; aurora?.jeda(false)
                    if (tahapCadangan < 4) {
                        cobaProfilBerikutnya("Transformer tidak menunjukkan kemajuan selama ${batasMacet / 1000} detik pada tahap encoder $tahapCadangan.")
                    } else {
                        kirimSetelah = false; simpanSetelah = false; beres()
                        note("Pemrosesan video tidak menunjukkan kemajuan setelah semua profil dicoba. Coba tutup aplikasi lain dan periksa ruang penyimpanan.")
                        tampilkanDetailGalatEkspor(
                            (riwayatEncoder + "Tahap $tahapCadangan macet setelah ${batasMacet / 1000} detik. File: ${f.name}, ukuran sementara: ${f.length()} byte.")
                                .joinToString("\n\n---\n\n").take(10000)
                        )
                    }
                    return
                }
                pewaktu.postDelayed(this, 500)
            }
        })
        note("Memproses video...")
        try { t.start(komposisi, f.absolutePath) } catch (e: Throwable) {
            val detailGalat = rincianGalatEkspor(e)
            runCatching { f.delete() }
            jalan = false; trafo = null; sibuk = false
            if (tahapCadangan < 4) {
                cobaProfilBerikutnya(detailGalat)
            } else {
                kirimSetelah = false; simpanSetelah = false; beres()
                note("Pixora tidak dapat memulai proses ekspor. Buka detail teknis untuk diagnosis.")
                tampilkanDetailGalatEkspor(
                    (riwayatEncoder + "Tahap $tahapCadangan gagal memulai ekspor: $detailGalat")
                        .joinToString("\n\n---\n\n").take(10000)
                )
            }
        }
    }

    // ---------- pilih berkas ----------
    private fun pick(type: String, code: Int) {
        val i = Intent(Intent.ACTION_OPEN_DOCUMENT).setType(type).addCategory(Intent.CATEGORY_OPENABLE)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION)
        startActivityForResult(i, code)
    }

    override fun onActivityResult(q: Int, r: Int, d: Intent?) {
        val u = d?.data ?: return
        if (q == 1) mulaiMedia(u, contentResolver.getType(u)?.startsWith("video") == true)
        else if (q == 7) {
            try { contentResolver.takePersistableUriPermission(u, Intent.FLAG_GRANT_READ_URI_PERMISSION) } catch (e: Throwable) { }
            fpsPilih(u)
        }
        else if (q == 8) cekFpsLain(u)
        else if (q == 9) periksaApkDipilih(u)
    }

    private val pemuat = java.util.concurrent.Executors.newSingleThreadExecutor()
    @Volatile private var muatId = 0

    private fun mulaiMedia(u: Uri, video: Boolean) {
        batalEkspor()
        val id = ++muatId
        // Hasil kirim lama sudah diberitahukan lewat notifikasi; jangan muncul di media baru.
        if (!Kirim.aktif) Kirim.selesai = null
        media = u; resetMedia()
        isVideo = video
        if (video) { atur = Atur(0, 0, 0, 0, 0); autoAtur = atur }
        resIdx = if (video) 0 else 1
        fpsIdx = 0; fpsAsli = 0f; aiIdx = 0
        Toast.makeText(this, "Memuat...", Toast.LENGTH_SHORT).show()
        pemuat.execute {
            if (id != muatId) return@execute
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
                    mimeKontainerSumber = contentResolver.getType(u) ?: ""
                    val mime = bacaMimeSumber(u)
                    mimeVideoSumber = mime.first
                    mimeAudioSumber = mime.second
                    ukuranSumberByte = bacaUkuranSumber(u)
                    tPos = 0
                    val f0 = frameAt(u, 0)
                    videoFrame = f0
                    if (f0 != null) {
                        val sumber = sumberVideo()
                        val bppSumber = Perencana.bppSumber(sumber)
                        val ambangAsli = when (mimeVideoSumber) {
                            // HEVC/AV1 lebih efisien daripada AVC; jangan menilai kualitasnya dengan
                            // ambang bitrate H.264 yang sama agar video bagus tidak ikut diproses.
                            "video/hevc", "video/av01", "video/x-vnd.on2.vp9" -> if (fpsAsli > 30.5f) 0.040f else 0.045f
                            else -> if (fpsAsli > 30.5f) 0.055f else Perencana.BPP_TARGET
                        }
                        // Sumber berkualitas memadai tidak perlu ditajamkan atau di-denoise lagi.
                        // Sumber yang sudah terkompresi berat tetap mendapat auto-enhancement konservatif.
                        atur = if (bppSumber >= ambangAsli) Atur(0, 0, 0, 0, 0)
                            else otomatisVideo(u, durUs, f0)
                        autoAtur = atur
                    }
                    runOnUiThread { if (id == muatId) { editor(); if (f0 != null) cmp?.set(f0, null) } }
                } else {
                    val o = muatFoto(u)
                    val k = min(1f, 1280f / max(o.width, o.height))
                    prevSrc = if (k < 1f) Bitmap.createScaledBitmap(o, (o.width * k).toInt(), (o.height * k).toInt(), true) else o
                    orig = o; prevAfter = null
                    atur = Enhancer.otomatis(prevSrc!!)
                    runOnUiThread { if (id == muatId) { editor() } }
                }
            } catch (e: Throwable) {
                runOnUiThread { Toast.makeText(this, "Gagal memuat media: ${e.message ?: "berkas tidak bisa dibaca"}", Toast.LENGTH_LONG).show() }
            }
        }
    }

    private fun muatFoto(u: Uri): Bitmap {
        if (Build.VERSION.SDK_INT >= 28) {
            try {
                val src = android.graphics.ImageDecoder.createSource(contentResolver, u)
                return android.graphics.ImageDecoder.decodeBitmap(src) { dec, info, _ ->
                    dec.allocator = android.graphics.ImageDecoder.ALLOCATOR_SOFTWARE
                    val w = info.size.width
                    val h = info.size.height
                    val maks = max(w, h)
                    if (maks > 4096) {
                        val k = 4096f / maks
                        dec.setTargetSize(max(2, (w * k).roundToInt()), max(2, (h * k).roundToInt()))
                    }
                }
            } catch (_: Throwable) {
                // Lanjut ke BitmapFactory untuk berkas/provider yang tidak didukung ImageDecoder.
            }
        }
        val batas = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        contentResolver.openInputStream(u)?.use { BitmapFactory.decodeStream(it, null, batas) }
            ?: throw java.io.IOException("Tidak bisa membuka berkas foto")
        val sisi = max(batas.outWidth, batas.outHeight)
        var skala = 1
        while (sisi > 0 && sisi / (skala * 2) >= 4096) skala *= 2
        val opsi = BitmapFactory.Options().apply {
            inSampleSize = skala
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }
        var b = contentResolver.openInputStream(u)?.use { BitmapFactory.decodeStream(it, null, opsi) }
            ?: throw java.io.IOException("Format foto tidak bisa dibaca")
        val orientasi = try {
            contentResolver.openInputStream(u)?.use {
                android.media.ExifInterface(it).getAttributeInt(
                    android.media.ExifInterface.TAG_ORIENTATION,
                    android.media.ExifInterface.ORIENTATION_NORMAL
                )
            } ?: android.media.ExifInterface.ORIENTATION_NORMAL
        } catch (_: Exception) { android.media.ExifInterface.ORIENTATION_NORMAL }
        val m = Matrix()
        when (orientasi) {
            android.media.ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> m.setScale(-1f, 1f)
            android.media.ExifInterface.ORIENTATION_ROTATE_180 -> m.setRotate(180f)
            android.media.ExifInterface.ORIENTATION_FLIP_VERTICAL -> m.setScale(1f, -1f)
            android.media.ExifInterface.ORIENTATION_TRANSPOSE -> { m.setRotate(90f); m.postScale(-1f, 1f) }
            android.media.ExifInterface.ORIENTATION_ROTATE_90 -> m.setRotate(90f)
            android.media.ExifInterface.ORIENTATION_TRANSVERSE -> { m.setRotate(-90f); m.postScale(-1f, 1f) }
            android.media.ExifInterface.ORIENTATION_ROTATE_270 -> m.setRotate(270f)
        }
        if (!m.isIdentity) {
            val rot = Bitmap.createBitmap(b, 0, 0, b.width, b.height, m, true)
            if (rot !== b) b.recycle()
            b = rot
        }
        val s = max(b.width, b.height)
        if (s > 4096) {
            val k = 4096f / s
            val kecil = Bitmap.createScaledBitmap(b, max(2, (b.width * k).roundToInt()), max(2, (b.height * k).roundToInt()), true)
            if (kecil !== b) b.recycle()
            b = kecil
        }
        if (b.config != Bitmap.Config.ARGB_8888) {
            val c8 = b.copy(Bitmap.Config.ARGB_8888, false)
            b.recycle()
            b = c8
        }
        return b
    }

    // ---------- kirim ----------
    private fun buatKirimBox(): LinearLayout {
        val b = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL; background = kaca(20)
            setPadding(d(14), d(10), d(14), d(10)); visibility = View.GONE
        }
        val baris = LinearLayout(this).apply { gravity = Gravity.CENTER_VERTICAL }
        val pct = TextView(this).apply { textSize = 22f; typeface = Rupa.tebal; setTextColor(hijau); text = "0%" }
        val ket = TextView(this).apply { textSize = 12f; setTextColor(redup); setPadding(d(12), 0, 0, 0) }
        baris.addView(pct, lp(-2, -2)); baris.addView(ket, lp(0, -2, 1f))
        val pb = KProgress(this)
        b.addView(baris, lp(-1, -2))
        b.addView(pb, lp(-1, d(10)).apply { topMargin = d(6) })
        b.addView(TextView(this).apply { text = "Kamu boleh keluar dari Pixora. Notifikasi muncul saat selesai."; textSize = 12f; setTextColor(redup); setPadding(0, d(6), 0, 0) })
        pctTv = pct; ketKirim = ket; pbKirim = pb
        return b
    }

    private fun tampilProgres() {
        val kb = kirimBox ?: return
        if (layar != 4) return
        val tk = tombolKirim
        if (tk != null && Kirim.sumber == out?.let { tandaBerkas(it) }) {
            // Layar "siap dibagikan" terbuka: tombolnya sendiri yang menjadi bilah progres.
            kb.visibility = View.GONE
            if (Kirim.aktif) { tk.jalan(Kirim.persen); ketTombol?.text = Kirim.teks; return }
            val s = Kirim.selesai ?: return
            Kirim.selesai = null
            tk.akhir(s); ketTombol?.text = Kirim.pesanAkhir
            hasil(s, Kirim.pesanAkhir)
            return
        }
        if (Kirim.aktif) {
            kb.visibility = View.VISIBLE
            pbKirim?.set(Kirim.persen)
            pctTv?.text = "${Kirim.persen}%"
            ketKirim?.text = Kirim.teks
        } else {
            kb.visibility = View.GONE
            val s = Kirim.selesai
            if (s != null) { Kirim.selesai = null; hasil(s, Kirim.pesanAkhir) }
        }
    }

    private fun tandaBerkas(f: File) = "${f.absolutePath}:${f.length()}:${f.lastModified()}"

    private fun send(cap: String) {
        val f = out ?: return note(if (isVideo) "Tekan Jernihkan video dulu" else "Tekan Terapkan HD dulu")
        if (Kirim.aktif) { note("Masih mengirim status sebelumnya. Tunggu sampai selesai."); return }
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED)
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 21)
        // Disalin ke file terpisah supaya tidak tertimpa bila video dijernihkan lagi saat mengunggah.
        val salinan = File(cacheDir, "kirim.${f.extension}")
        try { f.copyTo(salinan, overwrite = true) } catch (e: Throwable) { note("Gagal menyiapkan file: ${e.message}"); return }
        val batas = 0
        val i = Intent(this, KirimService::class.java)
            .putExtra("path", salinan.absolutePath).putExtra("cap", cap).putExtra("video", f.extension == "mp4").putExtra("batas", batas)
        Kirim.pendengar = { runOnUiThread { tampilProgres() } }
        Kirim.sumber = tandaBerkas(f)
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
        info.typeface = Rupa.tebal
        val warna = when (status) {
            StatusKirim.TERKONFIRMASI -> Color.parseColor("#0E9F6E")
            StatusKirim.GAGAL -> Color.parseColor("#C62828")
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
        if (status != StatusKirim.GAGAL) {
            val terbaru = daftarStatus().firstOrNull()
            if (terbaru != null && (info.parent as? LinearLayout)?.findViewWithTag<View>("hapusStatus") == null) {
                val parent = info.parent as? LinearLayout
                if (parent != null) {
                    val b = KButton(this, Gaya.BAHAYA, null).apply {
                        text = "Hapus status ini"; tag = "hapusStatus"
                        setOnClickListener { hapusStatus(terbaru.first, terbaru.third.second) { tampilTab(); parent.removeView(this) } }
                    }
                    parent.addView(b, parent.indexOfChild(info) + 1, lp(-1, d(64)))
                }
            }
        }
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
            if (layar == 2) { getar(longArrayOf(0, 60, 80, 60)); tampilPembuka() }
            if (layar != 4 && layar != 5) home()
        } else if (layar == 0 || layar == 1 || layar == 2) home()
    }

    override fun loggedOut() = runOnUiThread {
        linked = false; terhubung = false
        prefs.edit().putBoolean("tertaut", false).apply()
        thread { safe { Wa.start(filesDir.absolutePath, this) }; runOnUiThread { if (layar == 6 && !isFinishing) statusScreen() } }
        if (layar == 4 || layar == 5) Toast.makeText(this, "Tautan WhatsApp terputus. Tautkan ulang setelah selesai.", Toast.LENGTH_LONG).show()
        else connectScreen()
    }

    override fun note(s: String) = runOnUiThread {
        if (!::info.isInitialized) return@runOnUiThread
        // Selama proses, pesan tahap (encoder cadangan, pemeriksaan hasil) tampil di kartu proses.
        if (sibuk && prosesView?.parent != null && s.isNotBlank()) { tahapKustom = s; perbaruiProses(persenProses) }
        val adaDetail = detailEksporTerakhir != null
        info.text = if (adaDetail) "$s\nKetuk pesan ini untuk detail teknis." else s
        info.setTextColor(redup)
        info.textSize = if (layar == 4) 13f else 14f
        info.typeface = Typeface.DEFAULT
        info.background = null
        info.maxLines = if (layar == 4) 4 else 3
        info.ellipsize = TextUtils.TruncateAt.END
        info.isClickable = adaDetail
        info.isFocusable = adaDetail
        info.setOnClickListener(if (adaDetail) View.OnClickListener {
            detailEksporTerakhir?.let { tampilkanDetailGalatEkspor(it) }
        } else null)
        info.setPadding(0, d(6), 0, d(6))
    }
}
