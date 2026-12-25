package app.lifetime.ui.lock

import android.app.Application
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import app.lifetime.lock.AppLock
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertSame
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowDialog

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], application = Application::class)
class LockScreenTest {
    @get:Rule val compose = createComposeRule()

    @Test fun theLockOpensAboveAnythingAlreadyOpen() {
        var now = 0L
        val lock = AppLock(isEnabled = { true }, setEnabled = {}, clock = { now })
        lock.unlocked()
        val locked = mutableStateOf(false)
        compose.setContent {
            AlertDialog(onDismissRequest = {}, confirmButton = {}, text = { Text("Private words") })
            if (locked.value) LockScreen(lock)
        }
        compose.waitForIdle()
        val question = ShadowDialog.getLatestDialog()

        compose.runOnIdle {
            lock.onAppHidden()
            now = AppLock.GRACE_MILLIS
            lock.onAppShown()
            locked.value = lock.locked.value
        }
        compose.onNode(hasText("Lifetime is locked") and hasAnyAncestor(isDialog())).assertExists()
        val cover = ShadowDialog.getLatestDialog()
        assertNotSame(question, cover)
        assertEquals(true, cover.isShowing)
        assertEquals(1f, cover.window!!.attributes.dimAmount)

        compose.runOnIdle { locked.value = false }
        compose.onNodeWithText("Lifetime is locked").assertDoesNotExist()
        assertEquals(false, cover.isShowing)
        assertSame(true, question.isShowing)
    }
}
