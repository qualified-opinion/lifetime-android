package app.lifetime.ui.lock

import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.withResumed
import app.lifetime.lock.AppLock

/**
 * Covers the whole app while locked. The caption sheet, the details sheet and every question
 * the app asks are windows above the activity, so the lock is a window too, opened after them:
 * a cover drawn inside the activity would leave their words readable. The caller hides the
 * content underneath from accessibility. Asks for the unlock once on its own, then on tap.
 */
@Composable
fun LockScreen(appLock: AppLock) {
    val context = LocalContext.current
    val activity = context.findFragmentActivity()
    val lifecycle = LocalLifecycleOwner.current.lifecycle

    val noScreenLock = {
        if (appLock.onNoScreenLock()) {
            Toast.makeText(context, "App lock turned off: this phone has no screen lock.", Toast.LENGTH_LONG).show()
        }
    }
    val ask = ask@{
        if (activity == null) return@ask
        if (!DeviceUnlock.hasScreenLock(context)) return@ask noScreenLock()
        DeviceUnlock.ask(activity, "Unlock Lifetime") { result ->
            when (result) {
                DeviceUnlock.Result.UNLOCKED -> appLock.unlocked()
                DeviceUnlock.Result.NO_SCREEN_LOCK -> noScreenLock()
                DeviceUnlock.Result.CANCELLED -> Unit
            }
        }
    }

    // Once per lock: a cancel shows the button instead of asking again in a loop.
    LaunchedEffect(Unit) { lifecycle.withResumed { ask() } }

    // Behind the window, so nothing shows at its edges or in the moment before it appears.
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {}
    Dialog(
        onDismissRequest = { activity?.moveTaskToBack(true) },
        properties = DialogProperties(
            dismissOnClickOutside = false,
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
        ),
    ) {
        val window = (LocalView.current.parent as? DialogWindowProvider)?.window
        SideEffect {
            // At once and fully dark behind: a fade would show what is being hidden.
            window?.setWindowAnimations(0)
            window?.setDimAmount(1f)
        }
        LockedNotice(onUnlock = ask)
    }
}

@Composable
private fun LockedNotice(onUnlock: () -> Unit) {
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(
            Modifier.fillMaxSize().padding(32.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Icon(
                Icons.Outlined.Lock,
                contentDescription = null,
                modifier = Modifier.size(48.dp),
                tint = MaterialTheme.colorScheme.primary,
            )
            Spacer(Modifier.height(16.dp))
            Text("Lifetime is locked", style = MaterialTheme.typography.titleLarge)
            Spacer(Modifier.height(24.dp))
            FilledTonalButton(onClick = onUnlock) { Text("Unlock") }
        }
    }
}
