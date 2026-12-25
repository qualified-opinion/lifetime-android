package app.lifetime.ui.timeline

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.FileDownload
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.MoreVert
import androidx.compose.material.icons.outlined.PhotoCamera
import androidx.compose.material.icons.outlined.PhotoLibrary
import androidx.compose.material.icons.outlined.Restore
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material.icons.outlined.WbSunny
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import app.lifetime.LifetimeApp
import app.lifetime.ui.components.Formatting
import app.lifetime.ui.lock.DeviceUnlock
import app.lifetime.ui.lock.findFragmentActivity
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TimelineScreen(
    onOpenCamera: () -> Unit,
    onOpenMoment: (Long) -> Unit,
    viewedMoment: Long? = null,
    onViewedMomentFollowed: () -> Unit = {},
) {
    val context = LocalContext.current
    val app = context.applicationContext as LifetimeApp
    val vm: TimelineViewModel = viewModel { TimelineViewModel(app.container.repository) }
    val state by vm.state.collectAsStateWithLifecycle()
    val busy by vm.busy.collectAsStateWithLifecycle()
    val privacyScreen by app.container.preferences.privacyScreen.collectAsStateWithLifecycle()
    val appLockOn by app.container.preferences.appLock.collectAsStateWithLifecycle()

    val snackbar = remember { SnackbarHostState() }
    LaunchedEffect(Unit) { vm.messages.collect { snackbar.showSnackbar(it) } }

    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    var showDatePicker by rememberSaveable { mutableStateOf(false) }
    var menuOpen by remember { mutableStateOf(false) }

    // The Files picker grants access to original documents. Photo-picker copies can
    // redact GPS even when ACCESS_MEDIA_LOCATION has already been granted.
    val pickMedia = rememberLauncherForActivityResult(
        OriginalMediaPicker(),
    ) { uris -> vm.import(uris) }
    val openPicker = {
        pickMedia.launch(Unit)
    }
    val mediaLocationPermission = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { _ -> openPicker() } // A denial still continues the import.
    val launchImport = launchImport@{
        if (busy != null) return@launchImport
        if (Build.VERSION.SDK_INT >= 29 && !vm.mediaLocationRequested &&
            ContextCompat.checkSelfPermission(app, Manifest.permission.ACCESS_MEDIA_LOCATION) != PackageManager.PERMISSION_GRANTED
        ) {
            vm.mediaLocationRequested = true
            Toast.makeText(app, "To keep photo locations, allow access if asked, then select the original files.", Toast.LENGTH_LONG).show()
            mediaLocationPermission.launch(Manifest.permission.ACCESS_MEDIA_LOCATION)
        } else {
            openPicker()
        }
    }
    val idle = busy == null

    FollowViewedMoment(viewedMoment, state, listState, onViewedMomentFollowed)

    // Turning the lock on asks for the phone's unlock first, so it is known to work.
    val toggleAppLock = toggle@{
        val appLock = app.container.appLock
        if (appLockOn) return@toggle appLock.turnOff()
        val activity = context.findFragmentActivity() ?: return@toggle
        if (!DeviceUnlock.hasScreenLock(context)) {
            scope.launch { snackbar.showSnackbar("Set a screen lock in the phone's settings first.") }
            return@toggle
        }
        DeviceUnlock.ask(activity, "Turn on app lock") { result ->
            if (result == DeviceUnlock.Result.UNLOCKED) appLock.turnOn()
        }
    }

    // Providers label zips differently, so accept the common types and let the restore check it.
    val restoreLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument(),
    ) { uri -> if (uri != null) vm.restore(uri) }

    // "Save as" dialog for the export zip, so the user chooses where it lands.
    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/zip"),
    ) { uri -> if (uri != null) vm.export(uri) }

    val scrollBehavior = TopAppBarDefaults.pinnedScrollBehavior()
    val expandedFab by remember { derivedStateOf { listState.firstVisibleItemIndex < 2 } }
    // Once the first heading has scrolled away, the bar says which month is in view.
    val monthInView by remember(state) {
        derivedStateOf { listState.firstVisibleItemIndex.takeIf { it > 0 }?.let(state::monthAt) }
    }

    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            TopAppBar(
                scrollBehavior = scrollBehavior,
                // The bar stays the colour of the page, so photos are the only thing that stands out.
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                    scrolledContainerColor = MaterialTheme.colorScheme.background,
                ),
                title = {
                    AnimatedContent(
                        targetState = monthInView,
                        transitionSpec = { fadeIn(tween(220)) togetherWith fadeOut(tween(120)) },
                        label = "month in view",
                    ) { month ->
                        Text(
                            if (month == null) "Lifetime" else Formatting.monthLabel(month),
                            style = MaterialTheme.typography.titleLarge,
                        )
                    }
                },
                actions = {
                    if (state.totalMoments > 0) {
                        IconButton(onClick = { showDatePicker = true }) {
                            Icon(Icons.Outlined.CalendarMonth, contentDescription = "Jump to date")
                        }
                    }
                    IconButton(onClick = { menuOpen = true }) {
                        Icon(Icons.Outlined.MoreVert, contentDescription = "More")
                    }
                    DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                        DropdownMenuItem(
                            text = { Text("Import photos and videos") },
                            leadingIcon = { Icon(Icons.Outlined.PhotoLibrary, null) },
                            enabled = idle,
                            onClick = { menuOpen = false; launchImport() },
                        )
                        DropdownMenuItem(
                            text = { Text("Export everything (.zip)") },
                            leadingIcon = { Icon(Icons.Outlined.FileDownload, null) },
                            enabled = idle && state.totalMoments > 0,
                            onClick = {
                                menuOpen = false
                                exportLauncher.launch("lifetime-export-${LocalDate.now()}.zip")
                            },
                        )
                        DropdownMenuItem(
                            text = { Text("Restore from export (.zip)") },
                            leadingIcon = { Icon(Icons.Outlined.Restore, null) },
                            enabled = idle,
                            onClick = {
                                menuOpen = false
                                restoreLauncher.launch(arrayOf("application/zip", "application/x-zip-compressed", "application/octet-stream"))
                            },
                        )
                        DropdownMenuItem(
                            text = { Text("Block screenshots") },
                            leadingIcon = { Icon(Icons.Outlined.VisibilityOff, null) },
                            trailingIcon = { Switch(checked = privacyScreen, onCheckedChange = null) },
                            onClick = { app.container.preferences.setPrivacyScreen(!privacyScreen) },
                        )
                        DropdownMenuItem(
                            text = { Text("App lock") },
                            leadingIcon = { Icon(Icons.Outlined.Lock, null) },
                            trailingIcon = { Switch(checked = appLockOn, onCheckedChange = null) },
                            onClick = { menuOpen = false; toggleAppLock() },
                        )
                    }
                },
            )
        },
        floatingActionButton = {
            if (state.totalMoments > 0) {
                Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    SmallFloatingActionButton(onClick = launchImport) {
                        Icon(Icons.Outlined.PhotoLibrary, contentDescription = "Import photos and videos")
                    }
                    ExtendedFloatingActionButton(
                        onClick = onOpenCamera,
                        expanded = expandedFab,
                        icon = { Icon(Icons.Outlined.PhotoCamera, null) },
                        text = { Text("Capture") },
                    )
                }
            }
        },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) {
            when {
                state.loading -> Unit
                state.totalMoments == 0 -> EmptyTimeline(
                    onCapture = onOpenCamera,
                    onImport = launchImport,
                )
                else -> TimelineList(
                    state = state,
                    listState = listState,
                    fileFor = vm::fileFor,
                    onOpenMoment = onOpenMoment,
                )
            }
            AnimatedVisibility(visible = busy != null, modifier = Modifier.align(Alignment.TopCenter)) {
                Surface(color = MaterialTheme.colorScheme.surfaceContainerHigh) {
                    Column(Modifier.fillMaxWidth()) {
                        val progress = busy?.progress
                        if (progress != null) {
                            LinearProgressIndicator(progress = { progress }, modifier = Modifier.fillMaxWidth())
                        } else {
                            LinearProgressIndicator(Modifier.fillMaxWidth())
                        }
                        Text(
                            busy?.label.orEmpty(),
                            style = MaterialTheme.typography.labelMedium,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                        )
                    }
                }
            }
        }
    }

    if (showDatePicker) {
        val initial = state.dayIndex.firstOrNull()?.first ?: LocalDate.now()
        val pickerState = rememberDatePickerState(
            initialSelectedDateMillis = initial.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
        )
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(onClick = {
                    showDatePicker = false
                    val millis = pickerState.selectedDateMillis ?: return@TextButton
                    // The picker reports midnight UTC of the chosen day.
                    val date = Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate()
                    val index = vm.rowIndexFor(date) ?: return@TextButton
                    scope.launch { listState.scrollToItem(index) }
                }) { Text("Go") }
            },
            dismissButton = { TextButton(onClick = { showDatePicker = false }) { Text("Cancel") } },
        ) {
            DatePicker(state = pickerState, showModeToggle = true)
        }
    }
}

@Composable
private fun EmptyTimeline(onCapture: () -> Unit, onImport: () -> Unit) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
        modifier = Modifier.fillMaxSize().padding(32.dp),
    ) {
        Icon(
            Icons.Outlined.WbSunny,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(64.dp),
        )
        Spacer(Modifier.height(20.dp))
        Text("Your lifetime starts here", style = MaterialTheme.typography.headlineMedium, textAlign = TextAlign.Center)
        Spacer(Modifier.height(8.dp))
        Text(
            "Capture a moment, or bring in photos and videos you already have. Everything stays on this phone.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(28.dp))
        FilledTonalButton(onClick = onCapture) {
            Icon(Icons.Outlined.PhotoCamera, null)
            Spacer(Modifier.size(8.dp))
            Text("Capture a moment")
        }
        Spacer(Modifier.height(8.dp))
        TextButton(onClick = onImport) {
            Icon(Icons.Outlined.PhotoLibrary, null)
            Spacer(Modifier.size(8.dp))
            Text("Import photos and videos")
        }
    }
}
