package id.jernih

import android.content.ContentUris
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.MediaStore
import android.util.LruCache
import android.util.Size
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.animation.DecelerateInterpolator
import android.view.animation.OvershootInterpolator
import android.widget.AbsListView
import android.widget.BaseAdapter
import android.widget.FrameLayout
import android.widget.ImageView
import android.widget.TextView
import java.util.concurrent.Executors

class ItemGaleri(val uri: Uri, val video: Boolean, val tanggal: Long, val durasiMs: Long)

object GaleriData {
    private val cache = LruCache<String, Bitmap>(120)
    val pemuat: java.util.concurrent.ExecutorService = Executors.newFixedThreadPool(3)

    fun muat(ctx: Context, maks: Int = 900): List<ItemGaleri> {
        val out = ArrayList<ItemGaleri>()
        val cr = ctx.contentResolver
        try {
            cr.query(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, arrayOf(MediaStore.Images.Media._ID, MediaStore.Images.Media.DATE_ADDED),
                null, null, MediaStore.Images.Media.DATE_ADDED + " DESC")?.use { c ->
                var n = 0
                while (c.moveToNext() && n < maks) {
                    out.add(ItemGaleri(ContentUris.withAppendedId(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, c.getLong(0)), false, c.getLong(1), 0L)); n++
                }
            }
        } catch (e: Exception) {}
        try {
            cr.query(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, arrayOf(MediaStore.Video.Media._ID, MediaStore.Video.Media.DATE_ADDED, MediaStore.Video.Media.DURATION),
                null, null, MediaStore.Video.Media.DATE_ADDED + " DESC")?.use { c ->
                var n = 0
                while (c.moveToNext() && n < maks) {
                    out.add(ItemGaleri(ContentUris.withAppendedId(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, c.getLong(0)), true, c.getLong(1), c.getLong(2))); n++
                }
            }
        } catch (e: Exception) {}
        out.sortByDescending { it.tanggal }
        return if (out.size > maks) out.subList(0, maks).toList() else out
    }

    /** Video di folder Pixora (hasil jernih dan hasil naikkan fps), terbaru lebih dulu. */
    @Suppress("DEPRECATION")
    fun muatPixora(ctx: Context, maks: Int = 300): List<ItemGaleri> {
        val out = ArrayList<ItemGaleri>()
        try {
            val (pilih, arg) = if (Build.VERSION.SDK_INT >= 29)
                "${MediaStore.MediaColumns.RELATIVE_PATH} LIKE ?" to arrayOf("%Pixora/%")
            else "${MediaStore.Video.Media.DATA} LIKE ?" to arrayOf("%/Pixora/%")
            ctx.contentResolver.query(
                MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
                arrayOf(MediaStore.Video.Media._ID, MediaStore.Video.Media.DATE_ADDED, MediaStore.Video.Media.DURATION),
                pilih, arg, MediaStore.Video.Media.DATE_ADDED + " DESC"
            )?.use { c ->
                var n = 0
                while (c.moveToNext() && n < maks) {
                    out.add(ItemGaleri(ContentUris.withAppendedId(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, c.getLong(0)), true, c.getLong(1), c.getLong(2))); n++
                }
            }
        } catch (e: Exception) {}
        return out
    }

    @Suppress("DEPRECATION")
    fun thumb(ctx: Context, it: ItemGaleri): Bitmap? {
        val key = it.uri.toString()
        cache.get(key)?.let { return it }
        val b: Bitmap? = try {
            if (Build.VERSION.SDK_INT >= 29) ctx.contentResolver.loadThumbnail(it.uri, Size(320, 320), null)
            else {
                val id = ContentUris.parseId(it.uri)
                if (it.video) MediaStore.Video.Thumbnails.getThumbnail(ctx.contentResolver, id, MediaStore.Video.Thumbnails.MINI_KIND, null)
                else MediaStore.Images.Thumbnails.getThumbnail(ctx.contentResolver, id, MediaStore.Images.Thumbnails.MINI_KIND, null)
            }
        } catch (e: Exception) { null }
        if (b != null) cache.put(key, b)
        return b
    }
}

class GaleriAdapter(private val ctx: Context, var data: List<ItemGaleri>, private val sisi: Int) : BaseAdapter() {
    private val ex = GaleriData.pemuat
    private val ui = Handler(Looper.getMainLooper())
    private val dens = ctx.resources.displayMetrics.density
    private val sudah = HashSet<Int>()
    private var sibuk = false

    /** Dipanggil saat daftar berganti agar kotak foto muncul lagi dengan animasi. */
    fun ulang() { sudah.clear(); sibuk = false }

    /** Kotak mengecil dan lencana centang memantul, lalu [selesai] dijalankan. */
    fun tandai(v: View, selesai: () -> Unit) {
        if (sibuk) return
        sibuk = true
        val f = v as FrameLayout
        f.animate().scaleX(0.88f).scaleY(0.88f).setDuration(160).start()
        f.getChildAt(2).animate().alpha(1f).scaleX(1f).scaleY(1f).setDuration(240).setInterpolator(OvershootInterpolator(3f))
            .withEndAction { sibuk = false; selesai() }.start()
    }

    override fun getCount() = data.size
    override fun getItem(p: Int) = data[p]
    override fun getItemId(p: Int) = p.toLong()

    private fun wkt(ms: Long): String { val s = ms / 1000; return "${s / 60}:${"%02d".format(s % 60)}" }

    override fun getView(p: Int, v: View?, parent: ViewGroup?): View {
        val sel: FrameLayout
        if (v == null) {
            sel = FrameLayout(ctx)
            sel.layoutParams = AbsListView.LayoutParams(sisi, sisi)
            sel.background = GradientDrawable().apply { setColor(Color.parseColor("#E1E9FB")); cornerRadius = 16f * dens }
            val iv = ImageView(ctx).apply { scaleType = ImageView.ScaleType.CENTER_CROP }
            sel.addView(iv, FrameLayout.LayoutParams(-1, -1))
            val lb = TextView(ctx).apply {
                textSize = 11f; setTextColor(Color.WHITE); typeface = Rupa.tebal
                setPadding((7 * dens).toInt(), (3 * dens).toInt(), (7 * dens).toInt(), (3 * dens).toInt())
                background = GradientDrawable().apply { setColor(Color.argb(150, 10, 30, 70)); cornerRadius = 9f * dens }
            }
            sel.addView(lb, FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM or Gravity.END).apply { setMargins(0, 0, (6 * dens).toInt(), (6 * dens).toInt()) })
            val cek = Centang(ctx)
            sel.addView(cek, FrameLayout.LayoutParams((24 * dens).toInt(), (24 * dens).toInt(), Gravity.TOP or Gravity.END).apply { setMargins(0, (7 * dens).toInt(), (7 * dens).toInt(), 0) })
            sel.tekan()
            sel.clipToOutline = true
            sel.outlineProvider = android.view.ViewOutlineProvider.BACKGROUND
        } else sel = v as FrameLayout
        val item = data[p]
        val cek = sel.getChildAt(2)
        sel.animate().cancel(); cek.animate().cancel()
        sel.alpha = 1f; sel.scaleX = 1f; sel.scaleY = 1f
        cek.alpha = 0f; cek.scaleX = 0.4f; cek.scaleY = 0.4f
        if (sudah.add(p)) {
            sel.alpha = 0f; sel.scaleX = 0.88f; sel.scaleY = 0.88f
            sel.animate().alpha(1f).scaleX(1f).scaleY(1f).setStartDelay((p % 3) * 40L).setDuration(320).setInterpolator(DecelerateInterpolator()).start()
        }
        val iv = sel.getChildAt(0) as ImageView
        val lb = sel.getChildAt(1) as TextView
        lb.visibility = if (item.video) View.VISIBLE else View.GONE
        if (item.video) lb.text = wkt(item.durasiMs)
        val key = item.uri.toString()
        iv.tag = key
        iv.setImageDrawable(null)
        ex.execute {
            val b = GaleriData.thumb(ctx, item)
            ui.post { if (iv.tag == key) { iv.setImageBitmap(b); iv.alpha = 0f; iv.animate().alpha(1f).setDuration(260).start() } }
        }
        return sel
    }
}
