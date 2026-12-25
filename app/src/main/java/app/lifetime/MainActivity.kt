package app.lifetime

import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import app.lifetime.ui.camera.CameraScreen
import app.lifetime.ui.lock.LockScreen
import app.lifetime.ui.theme.LifetimeTheme
import app.lifetime.ui.timeline.TimelineScreen
import app.lifetime.ui.viewer.ViewerScreen
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.launch

// A FragmentActivity (still a ComponentActivity) because BiometricPrompt needs one.
class MainActivity : FragmentActivity() {
    private val container get() = (application as LifetimeApp).container

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val preferences = container.preferences
        // Collecting starts right away, so the flags are set before the first frame.
        lifecycleScope.launch {
            combine(preferences.privacyScreen, preferences.appLock, ::Pair).collect { (privacyScreen, appLock) ->
                applyWindowPrivacy(privacyScreen, appLock)
            }
        }
        setContent {
            LifetimeTheme {
                val locked by container.appLock.locked.collectAsStateWithLifecycle()
                Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
                    // Not opened before the first unlock: a sheet that was open when the app was
                    // closed would come back above the lock. Its saved state waits until then.
                    var opened by remember { mutableStateOf(!locked) }
                    if (!locked) opened = true
                    // Kept composed while locked so unlocking returns to the same screen.
                    // Camera unbinds while locked so preview/LED are not live under the lock UI.
                    Box(Modifier.fillMaxSize().then(if (locked) Modifier.clearAndSetSemantics {} else Modifier)) {
                        if (opened) LifetimeNavHost(cameraActive = !locked)
                    }
                    if (locked) LockScreen(container.appLock)
                }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        container.appLock.onAppShown()
    }

    override fun onStop() {
        super.onStop()
        if (!isChangingConfigurations) container.appLock.onAppHidden()
    }

    /** FLAG_SECURE blanks recents and blocks screenshots; with the lock on, recents stay blank (13+). */
    private fun applyWindowPrivacy(privacyScreen: Boolean, appLock: Boolean) {
        if (privacyScreen) window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        else window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
        if (Build.VERSION.SDK_INT >= 33) setRecentsScreenshotEnabled(!privacyScreen && !appLock)
    }
}

/** Short enough to feel immediate, long enough to see where you came from. */
private const val SCREEN_FADE_MS = 180
private const val SCREEN_SLIDE_MS = 240

/** The moment last shown in the viewer, handed back to the screen that opened it. */
private const val VIEWED_MOMENT = "viewedMoment"

private object Routes {
    const val TIMELINE = "timeline"
    const val CAMERA = "camera"
    const val MOMENT = "moment/{id}"
    fun moment(id: Long) = "moment/$id"
}

@androidx.compose.runtime.Composable
private fun LifetimeNavHost(cameraActive: Boolean) {
    val nav = rememberNavController()
    // Each screen closes only itself, so a second quick tap on Back can't close the timeline too.
    NavHost(
        navController = nav,
        startDestination = Routes.TIMELINE,
        enterTransition = { fadeIn(tween(SCREEN_FADE_MS)) },
        exitTransition = { fadeOut(tween(SCREEN_FADE_MS)) },
    ) {
        composable(Routes.TIMELINE) { entry ->
            val viewed by entry.savedStateHandle.getStateFlow<Long?>(VIEWED_MOMENT, null).collectAsStateWithLifecycle()
            TimelineScreen(
                onOpenCamera = { nav.navigate(Routes.CAMERA) },
                onOpenMoment = { nav.navigate(Routes.moment(it)) },
                viewedMoment = viewed,
                onViewedMomentFollowed = { entry.savedStateHandle[VIEWED_MOMENT] = null },
            )
        }
        composable(
            Routes.CAMERA,
            enterTransition = { slideInVertically(tween(SCREEN_SLIDE_MS)) { it / 6 } + fadeIn(tween(SCREEN_FADE_MS)) },
            popExitTransition = { slideOutVertically(tween(SCREEN_SLIDE_MS)) { it / 6 } + fadeOut(tween(SCREEN_FADE_MS)) },
        ) {
            CameraScreen(
                cameraActive = cameraActive,
                onClose = { nav.popBackStack(Routes.CAMERA, inclusive = true) },
                onOpenMoment = { nav.navigate(Routes.moment(it)) },
            )
        }
        composable(
            Routes.MOMENT,
            arguments = listOf(navArgument("id") { type = NavType.LongType }),
            enterTransition = { scaleIn(tween(SCREEN_SLIDE_MS), initialScale = 0.94f) + fadeIn(tween(SCREEN_FADE_MS)) },
            popExitTransition = { scaleOut(tween(SCREEN_FADE_MS), targetScale = 0.94f) + fadeOut(tween(SCREEN_FADE_MS)) },
        ) { entry ->
            ViewerScreen(
                momentId = entry.arguments?.getLong("id") ?: 0L,
                onShown = { id -> nav.previousBackStackEntry?.savedStateHandle?.set(VIEWED_MOMENT, id) },
                onBack = { nav.popBackStack(Routes.MOMENT, inclusive = true) },
            )
        }
    }
}
