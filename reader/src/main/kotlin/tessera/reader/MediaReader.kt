package tessera.reader

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import tessera.core.Cleaner
import tessera.core.CleanRules
import tessera.core.Clean
import tessera.core.Clutter
import tessera.core.Media
import tessera.core.Picture
import tessera.core.Print
import tessera.core.Store
import java.security.MessageDigest
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

/** Reads the photo library. It changes nothing: removing is a question that Android asks. */
class MediaReader(private val context: Context) {
    private val r = context.contentResolver

    private fun has(p: String) = context.checkSelfPermission(p) == PackageManager.PERMISSION_GRANTED
    fun seesAll() = if (Build.VERSION.SDK_INT >= 33) has(Manifest.permission.READ_MEDIA_IMAGES) && has(Manifest.permission.READ_MEDIA_VIDEO) else has(Manifest.permission.READ_EXTERNAL_STORAGE)
    fun seesPicked() = Build.VERSION.SDK_INT >= 34 && has(Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED)

    fun uri(m: Media): Uri = ContentUris.withAppendedId(if (m.video) MediaStore.Video.Media.EXTERNAL_CONTENT_URI else MediaStore.Images.Media.EXTERNAL_CONTENT_URI, m.id)

    fun all(): List<Media> = list(false) + list(true)
    private fun list(video: Boolean): List<Media> {
        val fav = Build.VERSION.SDK_INT >= 30; val c = MediaStore.MediaColumns._ID
        val cols = listOfNotNull(c, MediaStore.MediaColumns.DISPLAY_NAME, MediaStore.MediaColumns.RELATIVE_PATH, MediaStore.MediaColumns.SIZE, MediaStore.MediaColumns.DATE_TAKEN, MediaStore.MediaColumns.DATE_MODIFIED, MediaStore.MediaColumns.WIDTH, MediaStore.MediaColumns.HEIGHT,
            MediaStore.MediaColumns.DURATION.takeIf { video }, MediaStore.MediaColumns.IS_FAVORITE.takeIf { fav }).toTypedArray()
        val out = ArrayList<Media>()
        r.query(if (video) MediaStore.Video.Media.EXTERNAL_CONTENT_URI else MediaStore.Images.Media.EXTERNAL_CONTENT_URI, cols, null, null, null)?.use { q ->
            val at = { n: String -> q.getColumnIndex(n) }; val length = at(MediaStore.MediaColumns.DURATION); val star = at(MediaStore.MediaColumns.IS_FAVORITE)
            while (q.moveToNext()) { val taken = q.getLong(4)
                out += Media(q.getLong(0), video, q.getString(1).orEmpty(), q.getString(2).orEmpty(), q.getLong(3), if (taken > 0) taken else q.getLong(5) * 1000, q.getInt(6), q.getInt(7), if (length >= 0) q.getLong(length) else 0, star >= 0 && q.getInt(star) == 1) }
        }
        return out
    }

    /**
     * Finds clutter. What was learned about each file is kept in [store], so the next search only looks at new ones.
     * Set [stop] to end early: what has been learned so far is still kept, and null comes back.
     */
    fun search(store: Store, rules: CleanRules, now: Long, stop: AtomicBoolean, progress: (Int, Int) -> Unit): Clean? {
        val all = all(); val id = { m: Media -> "${m.key}:${m.size}" }; val live = all.map(id).toSet()
        val prints = ConcurrentHashMap(store.prints().filterKeys { it in live }); val digests = ConcurrentHashMap(store.digests().filterKeys { it in live })
        val look = if (Clutter.SIMILAR in rules.kinds || Clutter.BLURRY in rules.kinds) all.filter { !it.video && !it.isScreenshot && !prints.containsKey(id(it)) } else emptyList()
        val hash = if (Clutter.COPIES in rules.kinds) Cleaner.mayBeCopies(all).flatten().filter { !digests.containsKey(id(it)) } else emptyList()
        val done = AtomicInteger(); val of = look.size + hash.size; progress(0, of)
        val pool = Executors.newFixedThreadPool((Runtime.getRuntime().availableProcessors() / 2).coerceIn(1, 4)) { Thread({ android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_BACKGROUND); it.run() }, "photos") }
        fun step(body: () -> Unit) = pool.execute { if (!stop.get()) { runCatching(body); progress(done.incrementAndGet(), of) } }
        for (m in look) step { prints[id(m)] = print(m) }
        for (m in hash) step { digest(m, stop)?.let { digests[id(m)] = it } }
        pool.shutdown(); while (!pool.awaitTermination(500, TimeUnit.MILLISECONDS)) { /* It stops itself between two files. */ }
        store.savePrints(prints); store.saveDigests(digests)
        if (stop.get()) return null
        return Cleaner.find(all, all.mapNotNull { m -> prints[id(m)]?.let { m.key to it } }.toMap(), all.mapNotNull { m -> digests[id(m)]?.let { m.key to it } }.toMap(), rules, now)
    }

    /**
     * A copy 512 dots long is made from the photo itself. Android's own small pictures often come from a tiny one stored
     * inside the photo, and those would make every photo look blurry.
     */
    private fun print(m: Media): Print {
        val size = BitmapFactory.Options().apply { inJustDecodeBounds = true }; r.openInputStream(uri(m))?.use { BitmapFactory.decodeStream(it, null, size) }
        val long = maxOf(size.outWidth, size.outHeight); if (long <= 0) return Print(null)
        var sample = 1; while (long / (sample * 2) >= SIDE) sample *= 2
        val b = r.openInputStream(uri(m))?.use { BitmapFactory.decodeStream(it, null, BitmapFactory.Options().apply { inSampleSize = sample }) } ?: return Print(null)
        val k = SIDE.toFloat() / maxOf(b.width, b.height); val s = if (k < 1) Bitmap.createScaledBitmap(b, (b.width * k).toInt().coerceAtLeast(1), (b.height * k).toInt().coerceAtLeast(1), true) else b
        val w = s.width; val h = s.height; val p = IntArray(w * h); s.getPixels(p, 0, w, 0, 0, w, h); if (s !== b) s.recycle(); b.recycle()
        for (i in p.indices) { val c = p[i]; p[i] = ((c shr 16 and 255) * 77 + (c shr 8 and 255) * 150 + (c and 255) * 29) shr 8 }
        return Picture.of(p, w, h)
    }

    private fun digest(m: Media, stop: AtomicBoolean): String? {
        val d = MessageDigest.getInstance("SHA-256"); val buffer = ByteArray(1 shl 16)
        r.openInputStream(uri(m))?.use { i -> while (true) { if (stop.get()) return null; val n = i.read(buffer); if (n < 0) break; d.update(buffer, 0, n) } } ?: return null
        return d.digest().joinToString("") { "%02x".format(it) }
    }

    /** Only for Android 10, where the app removes the files itself after its own question. Gives how many went. */
    fun delete(files: List<Media>): Int = files.count { runCatching { r.delete(uri(it), null, null) > 0 }.getOrDefault(false) }

    private companion object { const val SIDE = 512 }
}
