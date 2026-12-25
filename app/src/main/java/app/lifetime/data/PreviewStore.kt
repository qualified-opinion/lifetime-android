package app.lifetime.data

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.media.MediaMetadataRetriever
import android.os.Build
import android.util.Log
import androidx.exifinterface.media.ExifInterface
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.io.File
import java.util.UUID

/**
 * Small copies of photos and first frames of videos, so the timeline never has to decode a
 * full-size file while it scrolls. They live in the app's private cache:
 *
 *   cache/previews/2026/10/IMG_20261016_143215_120.jpg/<size>-<modified>.jpg
 *
 * Nothing depends on them. The phone may clear them at any time and they are made again when
 * next shown; whenever one can't be made the caller shows the original.
 */
class PreviewStore(private val mediaRoot: File, private val previews: File) {
    // Two at a time: a full-size photo needs tens of megabytes while it is being shrunk.
    // Rows that were scrolled past give up their place in the queue.
    private val making = Semaphore(2)

    /** The preview of [original], made now if needed. Null means: show the original. */
    suspend fun previewFor(original: File, mimeType: String): File? = withContext(Dispatchers.IO) {
        val folder = folderFor(original) ?: return@withContext null
        val length = original.length()
        val target = File(folder, "$length-${original.lastModified()}.jpg")
        val isVideo = mimeType.startsWith("video/")
        when {
            target.isFile -> target
            // Small photos are already quick to show.
            length == 0L || (!isVideo && length < SMALL_ENOUGH_BYTES) -> null
            else -> making.withPermit { if (target.isFile) target else make(original, mimeType, isVideo, target) }
        }
    }

    private fun make(original: File, mimeType: String, isVideo: Boolean, target: File): File? = try {
        val bitmap = if (isVideo) videoFrame(original) else photo(original, mimeType)
        // Deleted while its preview was being made: leave nothing of it behind.
        bitmap?.let { write(it, target) }.also { if (!original.exists()) forget(original) }
    } catch (failure: Exception) {
        Log.w(TAG, "Couldn't make a preview", failure)
        null
    } catch (failure: OutOfMemoryError) {
        Log.w(TAG, "Not enough memory for a preview", failure)
        null
    }

    /** Removes the preview of a deleted moment. */
    fun forget(original: File) {
        folderFor(original)?.deleteRecursively()
    }

    /** Removes previews whose photo or video is gone, e.g. if the app stopped mid-delete. */
    fun sweep() {
        previews.walkBottomUp().filter { it.isDirectory && it != previews }.forEach { folder ->
            val original = File(mediaRoot, folder.relativeTo(previews).path)
            if (!original.exists()) folder.deleteRecursively()
        }
    }

    private fun folderFor(original: File): File? {
        val root = mediaRoot.canonicalFile
        val file = original.canonicalFile
        if (file == root || !file.startsWith(root)) return null
        return File(previews, file.relativeTo(root).path)
    }

    /** Written beside the target and renamed, so a half-written preview is never shown. */
    private fun write(bitmap: Bitmap, target: File): File? {
        val folder = target.parentFile!!.apply { mkdirs() }
        val temp = File(folder, "${UUID.randomUUID()}.tmp")
        try {
            val written = temp.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, QUALITY, it) }
            if (!written || !temp.renameTo(target)) return null
            return target
        } finally {
            temp.delete()
            bitmap.recycle()
        }
    }

    private fun photo(file: File, mimeType: String): Bitmap? = when {
        mimeType == "image/jpeg" -> jpeg(file)
        // Handles HEIC and the rest, turned the right way up.
        Build.VERSION.SDK_INT >= 28 -> ImageDecoder.decodeBitmap(ImageDecoder.createSource(file)) { decoder, info, _ ->
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            val scale = scaleFor(info.size.width, info.size.height)
            if (scale < 1f) decoder.setTargetSize(sized(info.size.width, scale), sized(info.size.height, scale))
        }.takeUnless { it.hasAlpha() } // JPEG can't keep see-through parts.
        else -> null
    }

    private fun jpeg(file: File): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.path, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        val longSide = maxOf(bounds.outWidth, bounds.outHeight)
        var sample = 1
        while (longSide / (sample * 2) >= LONG_SIDE) sample *= 2
        val options = BitmapFactory.Options().apply { inSampleSize = sample }
        val decoded = BitmapFactory.decodeFile(file.path, options) ?: return null
        return fit(decoded, ExifInterface(file))
    }

    private fun videoFrame(file: File): Bitmap? {
        val retriever = MediaMetadataRetriever()
        try {
            retriever.setDataSource(file.path)
            return retriever.getFrameAtTime(0)?.let { fit(it, exif = null) }
        } finally {
            retriever.release()
        }
    }

    /** Shrinks to [LONG_SIDE] and turns the picture the right way up. */
    private fun fit(bitmap: Bitmap, exif: ExifInterface?): Bitmap {
        val scale = scaleFor(bitmap.width, bitmap.height)
        val matrix = Matrix().apply {
            postScale(scale, scale)
            if (exif?.isFlipped == true) postScale(-1f, 1f)
            postRotate((exif?.rotationDegrees ?: 0).toFloat())
        }
        if (matrix.isIdentity) return bitmap
        val fitted = Bitmap.createBitmap(bitmap, 0, 0, bitmap.width, bitmap.height, matrix, true)
        if (fitted !== bitmap) bitmap.recycle()
        return fitted
    }

    private fun scaleFor(width: Int, height: Int) = minOf(1f, LONG_SIDE / maxOf(width, height).toFloat())

    private fun sized(side: Int, scale: Float) = (side * scale).toInt().coerceAtLeast(1)

    companion object {
        private const val TAG = "PreviewStore"

        /** Enough for a photo at the full width of the timeline on an ordinary phone. */
        const val LONG_SIDE = 1200
        const val SMALL_ENOUGH_BYTES = 300_000L
        private const val QUALITY = 82
    }
}
