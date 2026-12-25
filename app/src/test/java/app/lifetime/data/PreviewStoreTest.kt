package app.lifetime.data

import android.app.Application
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.exifinterface.media.ExifInterface
import androidx.room.Room
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.ZoneOffset
import kotlin.random.Random

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [33], application = Application::class)
class PreviewStoreTest {
    @get:Rule val tmp = TemporaryFolder()

    private val media by lazy { File(tmp.root, "media") }
    private val previews by lazy { File(tmp.root, "cache/previews") }
    private val store by lazy { PreviewStore(media, previews) }

    @Before fun folders() {
        media.mkdirs()
    }

    @Test fun aLargePhotoGetsASmallCopyThatIsKept() = runBlocking {
        val photo = photo("2026/12/a.jpg")
        val original = photo.readBytes()

        val preview = store.previewFor(photo, "image/jpeg")!!

        assertEquals(PreviewStore.LONG_SIDE to 750, sizeOf(preview))
        assertTrue(preview.length() < photo.length())
        assertTrue(photo.readBytes().contentEquals(original))
        val made = preview.lastModified()
        assertEquals(preview, store.previewFor(photo, "image/jpeg"))
        assertEquals(made, preview.lastModified())
        assertEquals(listOf(preview.name), preview.parentFile!!.list()!!.toList())
    }

    @Test fun aPhotoTakenUprightStaysUpright() = runBlocking {
        val photo = photo("2026/12/upright.jpg")
        ExifInterface(photo).apply {
            setAttribute(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_ROTATE_90.toString())
            saveAttributes()
        }

        assertEquals(750 to PreviewStore.LONG_SIDE, sizeOf(store.previewFor(photo, "image/jpeg")!!))
    }

    @Test fun theOriginalIsShownWhenThereIsNothingToGain() = runBlocking {
        val small = File(media, "small.jpg").apply { writeBytes(ByteArray(1_000)) }
        val broken = File(media, "broken.jpg").apply { writeBytes(Random(1).nextBytes(400_000)) }
        val outside = File(tmp.root, "elsewhere.jpg").apply { writeBytes(ByteArray(400_000)) }

        assertNull(store.previewFor(small, "image/jpeg"))
        assertNull(store.previewFor(broken, "image/jpeg"))
        assertNull(store.previewFor(outside, "image/jpeg"))
        assertNull(store.previewFor(File(media, "missing.jpg"), "image/jpeg"))
        assertTrue(previews.walk().none { it.isFile })
    }

    @Test fun previewsClearedByThePhoneAreMadeAgain() = runBlocking {
        val photo = photo("2026/12/a.jpg")
        store.previewFor(photo, "image/jpeg")
        previews.deleteRecursively()

        assertNotNull(store.previewFor(photo, "image/jpeg"))
    }

    @Test fun sweepingRemovesOnlyPreviewsWithoutAnOriginal() = runBlocking {
        val kept = photo("2026/12/kept.jpg")
        val gone = photo("2026/11/gone.jpg")
        val keptPreview = store.previewFor(kept, "image/jpeg")!!
        val gonePreview = store.previewFor(gone, "image/jpeg")!!
        gone.delete()

        store.sweep()

        assertTrue(keptPreview.isFile)
        assertFalse(gonePreview.exists())
        assertTrue(kept.isFile)
    }

    @Test fun deletingAMomentRemovesItsPreview() = runBlocking {
        val context = RuntimeEnvironment.getApplication()
        val database = Room.inMemoryDatabaseBuilder(context, LifetimeDatabase::class.java).build()
        try {
            val storage = MediaStorage(media, File(tmp.root, "incoming")) { ZoneOffset.UTC }
            val repository = MomentRepository(
                context, database.momentDao(), storage, MediaMetadataReader(), forgetPreview = store::forget,
            )
            val capture = repository.newCaptureFile(MediaType.PHOTO)
            photo("source.jpg").copyTo(capture, overwrite = true)
            val moment = repository.addCaptured(capture, MediaType.PHOTO, 1_000)
            val preview = store.previewFor(storage.fileFor(moment), "image/jpeg")!!

            repository.delete(moment)

            assertFalse(preview.exists())
            assertFalse(storage.fileFor(moment).exists())
        } finally {
            database.close()
        }
    }

    /** 1600 x 1000 of noise, which stays well above the size that needs no preview. */
    private fun photo(path: String): File {
        val random = Random(7)
        val bitmap = Bitmap.createBitmap(1600, 1000, Bitmap.Config.ARGB_8888)
        bitmap.setPixels(IntArray(1600 * 1000) { random.nextInt() or (0xFF shl 24) }, 0, 1600, 0, 0, 1600, 1000)
        return File(media, path).apply {
            parentFile!!.mkdirs()
            outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 90, it) }
        }
    }

    private fun sizeOf(file: File): Pair<Int, Int> {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.path, bounds)
        return bounds.outWidth to bounds.outHeight
    }
}
