package win.lorin.tvremote

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import java.util.concurrent.ExecutorService
import java.util.concurrent.Executors

/** The site icons of the saved pages, one small file each. Icons of other pages are never stored. */
class Icons(private val folder: File) {
    fun save(url: String, icon: Bitmap) = disk.execute { write(url, icon) }

    fun remove(url: String) = disk.execute { file(url).delete() }

    private fun write(url: String, icon: Bitmap) {
        // The website chose the size, so a huge one is made smaller.
        val scale = minOf(1f, MAX_PX.toFloat() / maxOf(icon.width, icon.height))
        val width = (icon.width * scale).toInt().coerceAtLeast(1)
        val height = (icon.height * scale).toInt().coerceAtLeast(1)
        val small = Bitmap.createScaledBitmap(icon, width, height, true)
        val unfinished = File(folder, "new")
        try {
            folder.mkdirs()
            unfinished.outputStream().use { small.compress(Bitmap.CompressFormat.PNG, 100, it) }
            unfinished.renameTo(file(url)) // so the start page never reads half an icon
        } catch (_: IOException) {
            unfinished.delete() // the start page shows a letter instead
        }
    }

    /** A white tile with the page's icon, or with the first letter of its name when it has none. */
    fun tile(page: Bookmarks.Bookmark, size: Int): Bitmap {
        val tile = Bitmap.createBitmap(size, size, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(tile)
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply { color = Color.WHITE }
        val whole = size.toFloat()
        canvas.drawRoundRect(0f, 0f, whole, whole, whole / 5, whole / 5, paint)
        val icon = BitmapFactory.decodeFile(file(page.url).path)
        if (icon != null) {
            val scale = whole * .76f / maxOf(icon.width, icon.height)
            val halfWidth = icon.width * scale / 2
            val halfHeight = icon.height * scale / 2
            val middle = whole / 2
            canvas.drawBitmap(
                icon, null, RectF(middle - halfWidth, middle - halfHeight, middle + halfWidth, middle + halfHeight), paint,
            )
        } else {
            paint.color = Look.background
            paint.textSize = whole * .62f
            paint.textAlign = Paint.Align.CENTER
            paint.typeface = Typeface.DEFAULT_BOLD
            canvas.drawText(page.letter, whole / 2, whole / 2 - (paint.ascent() + paint.descent()) / 2, paint)
        }
        return tile
    }

    private fun file(url: String): File {
        val hash = MessageDigest.getInstance("SHA-256").digest(url.toByteArray())
        return File(folder, hash.joinToString("") { "%02x".format(it) } + ".png")
    }

    private companion object {
        const val MAX_PX = 128

        // One thread, so that saving and removing the same page happen in order.
        val disk: ExecutorService = Executors.newSingleThreadExecutor()
    }
}
