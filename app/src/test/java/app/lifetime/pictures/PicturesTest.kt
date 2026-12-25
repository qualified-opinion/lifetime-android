package app.lifetime.pictures

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.view.WindowManager
import android.view.inspector.WindowInspector
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.swipe
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.performScrollToIndex
import app.lifetime.LifetimeApp
import app.lifetime.MainActivity
import app.lifetime.data.LifetimeDatabase
import app.lifetime.data.MediaType
import app.lifetime.data.Moment
import app.lifetime.data.MomentSource
import coil3.SingletonImageLoader
import coil3.annotation.DelicateCoilApi
import coil3.imageDecoderEnabled
import coil3.request.allowHardware
import coil3.request.crossfade
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.ByteArrayOutputStream
import java.io.File
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.util.Base64

/** Spare branch only: prints pictures of the real screens, filled with drawn sample photos. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [33])
class PicturesTest {
    @get:Rule(order = 0) val seed = object : ExternalResource() {
        @OptIn(DelicateCoilApi::class)
        override fun before() {
            val app = RuntimeEnvironment.getApplication() as LifetimeApp
            app.container.preferences.setPrivacyScreen(false)
            app.container.preferences.snoozeBackupReminder(Long.MAX_VALUE)
            // Hardware bitmaps can't be drawn onto the picture's canvas.
            SingletonImageLoader.setUnsafe(app.newImageLoader(app).newBuilder().allowHardware(false).imageDecoderEnabled(false).crossfade(false).build())
            seedMoments(app)
        }
    }
    @get:Rule(order = 1) val compose = createAndroidComposeRule<MainActivity>()

    @Test @Config(qualifiers = LIGHT) fun lightTimeline() = timeline("light")
    @Test @Config(qualifiers = DARK) fun darkTimeline() = timeline("dark")
    @Test @Config(qualifiers = LIGHT) fun lightMenu() = menu("light")
    @Test @Config(qualifiers = DARK) fun darkMenu() = menu("dark")
    @Test @Config(qualifiers = LIGHT) fun viewer() = viewer("light")
    @Test @Config(qualifiers = DARK) fun viewerDark() = viewer("dark")

    private fun timeline(mode: String) {
        settle()
        picture("$mode-1-timeline")
        compose.onNode(hasScrollToIndexAction()).performScrollToIndex(6)
        settle()
        picture("$mode-2-timeline-further")
        compose.onNode(hasScrollToIndexAction()).performScrollToIndex(13)
        settle()
        picture("$mode-3-timeline-older")
    }

    private fun menu(mode: String) {
        settle()
        preferences().snoozeBackupReminder(0)
        settle()
        picture("$mode-7-reminder")
        compose.onNodeWithText("Later").performClick()
        compose.onNodeWithContentDescription("Settings").performClick()
        settle()
        picture("$mode-4-menu")
        compose.onNodeWithContentDescription("Back").performClick()
        settle()
        compose.onNodeWithContentDescription("Capture").assertExists()
    }

    private fun viewer(mode: String) {
        settle()
        compose.onAllNodesWithContentDescription("Photo")[0].performClick()
        settle()
        if (mode == "dark") picture("5-viewer")
        compose.onNodeWithText("Caption").performClick()
        settle()
        picture("$mode-6-caption")
        compose.onNodeWithText("Cancel").performClick()
        settle()
        compose.onNodeWithContentDescription("Delete").assertDoesNotExist()
        compose.onNodeWithText("Delete").assertExists()
        compose.onRoot().performTouchInput { swipe(center, center + Offset(0f, 700f), 250) }
        settle()
        compose.onNodeWithText("Delete").assertDoesNotExist()
        compose.onNodeWithContentDescription("Capture").assertExists()
    }

    private fun preferences() = (RuntimeEnvironment.getApplication() as LifetimeApp).container.preferences

    private fun settle() {
        repeat(25) {
            Thread.sleep(80)
            compose.mainClock.advanceTimeBy(64)
            compose.waitForIdle()
        }
    }

    private fun picture(name: String) {
        compose.runOnIdle {
            val views = WindowInspector.getGlobalWindowViews()
            val base = compose.activity.window.decorView
            val bitmap = Bitmap.createBitmap(base.width, base.height, Bitmap.Config.ARGB_8888)
            val canvas = Canvas(bitmap)
            views.filter { it.width > 0 }.forEach { view ->
                val params = view.layoutParams as? WindowManager.LayoutParams
                if (params != null && params.flags and WindowManager.LayoutParams.FLAG_DIM_BEHIND != 0) {
                    canvas.drawColor(Color.argb((params.dimAmount * 255).toInt(), 0, 0, 0))
                }
                val at = IntArray(2).also(view::getLocationOnScreen)
                canvas.save()
                canvas.translate(at[0].toFloat(), at[1].toFloat())
                view.draw(canvas)
                canvas.restore()
            }
            val out = ByteArrayOutputStream()
            bitmap.compress(Bitmap.CompressFormat.JPEG, 82, out)
            val chunks = Base64.getEncoder().encodeToString(out.toByteArray()).chunked(6000)
            chunks.forEachIndexed { i, c -> println("PIC|$name|$i|${chunks.size}|$c|") }
        }
    }

    private companion object {
        const val LIGHT = "w400dp-h860dp-notnight-xhdpi"
        const val DARK = "w400dp-h860dp-night-xhdpi"
    }
}

private fun seedMoments(app: LifetimeApp) = runBlocking {
    val today = LocalDate.now()
    var n = 0
    val list = ArrayList<Moment>()
    fun add(sample: String, daysAgo: Long, time: String, w: Int, h: Int, caption: String? = null, videoMs: Long = 0) {
        val at = today.minusDays(daysAgo).atTime(LocalTime.parse(time)).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        val path = "samples/${n++}-$sample.jpg"
        val file = File(app.filesDir, "media/$path").apply { parentFile!!.mkdirs() }
        PicturesTest::class.java.getResourceAsStream("/samples/$sample.jpg")!!.use { i -> file.outputStream().use(i::copyTo) }
        list += Moment(
            type = if (videoMs > 0) MediaType.VIDEO else MediaType.PHOTO, source = MomentSource.CAMERA,
            relativePath = path, mimeType = "image/jpeg", capturedAt = at, addedAt = at, width = w, height = h,
            durationMs = videoMs, sizeBytes = file.length(), caption = caption,
        )
    }
    add("c", 0, "18:24", 900, 1200, "Stayed on the beach until the light was gone. Nobody wanted to be the first to pack up.")
    add("h", 0, "08:15", 900, 900)
    add("d", 0, "07:40", 1200, 900)
    add("i", 1, "17:40", 1200, 900)
    add("b", 1, "16:05", 900, 1200)
    add("f", 1, "15:20", 900, 900, videoMs = 42_000)
    add("e", 1, "11:12", 900, 900)
    add("a", 1, "06:31", 1200, 900)
    add("a", 4, "05:58", 1200, 900, "Up before the sun for this one. Worth it.")
    add("g", 6, "22:10", 900, 1200)
    listOf("d", "h", "i", "f").forEachIndexed { i, s -> add(s, 9, "1$i:00", 900, 900) }
    listOf("b", "e", "a").forEachIndexed { i, s -> add(s, 40, "1$i:30", 900, 900) }
    listOf("c", "i", "d", "h", "g", "f", "b").forEachIndexed { i, s -> add(s, 400, "1$i:15", 900, 900) }

    val field = app.container.javaClass.getDeclaredField("database").apply { isAccessible = true }
    val dao = (field.get(app.container) as LifetimeDatabase).momentDao()
    list.forEach { dao.insert(it) }
}
