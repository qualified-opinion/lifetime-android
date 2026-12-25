package app.lifetime.ui.settings

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.MutableTransitionState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.slideInVertically
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.ArrowBack
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Restore
import androidx.compose.material.icons.outlined.VisibilityOff
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.lifetime.ui.components.Formatting
import app.lifetime.ui.timeline.BusyBar

/** Backup and privacy in one place, each choice with a line saying what it does. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    momentCount: Int,
    lastBackupAt: Long,
    busyLabel: String?,
    busyProgress: Float?,
    snackbar: SnackbarHostState,
    blockScreenshots: Boolean,
    appLock: Boolean,
    onBack: () -> Unit,
    onBackUp: () -> Unit,
    onRestore: () -> Unit,
    onBlockScreenshots: (Boolean) -> Unit,
    onToggleAppLock: () -> Unit,
) {
    BackHandler(onBack = onBack)
    val idle = busyLabel == null
    val entrance = remember { MutableTransitionState(false).apply { targetState = true } }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            TopAppBar(
                title = { Text("Settings", style = MaterialTheme.typography.titleLarge) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Outlined.ArrowBack, contentDescription = "Back")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                    scrolledContainerColor = MaterialTheme.colorScheme.background,
                ),
            )
        },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) {
            AnimatedVisibility(
                visibleState = entrance,
                enter = fadeIn(tween(180)) + slideInVertically(tween(240)) { it / 16 },
            ) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp),
                ) {
                    SectionTitle("Backup")
                    SettingsCard {
                        ActionRow(
                            icon = Icons.Outlined.Archive,
                            title = "Back up everything",
                            detail = "Saves every photo, video and caption in one .zip file. Keep it somewhere other than this phone.",
                            enabled = idle && momentCount > 0,
                            onClick = onBackUp,
                        )
                        ActionRow(
                            icon = Icons.Outlined.Restore,
                            title = "Restore from a backup",
                            detail = "Adds what is in a backup to your timeline. Nothing you have is replaced.",
                            enabled = idle,
                            onClick = onRestore,
                        )
                    }
                    Note(
                        if (lastBackupAt == 0L) {
                            "No backup on record yet. Your moments live only on this phone, and removing the app deletes them."
                        } else {
                            "Last backup: ${Formatting.fullDateTime(lastBackupAt)}"
                        },
                    )
                    SectionTitle("Privacy")
                    SettingsCard {
                        SwitchRow(
                            icon = Icons.Outlined.VisibilityOff,
                            title = "Block screenshots",
                            detail = "Also hides your timeline in the list of recent apps.",
                            checked = blockScreenshots,
                            onChange = onBlockScreenshots,
                        )
                        SwitchRow(
                            icon = Icons.Outlined.Lock,
                            title = "App lock",
                            detail = "Asks for your fingerprint, face or PIN when you open Lifetime.",
                            checked = appLock,
                            onChange = { onToggleAppLock() },
                        )
                    }
                    Note(
                        when (momentCount) {
                            0 -> "Everything stays on this phone."
                            1 -> "1 moment, only on this phone."
                            else -> "$momentCount moments, only on this phone."
                        },
                    )
                    Spacer(Modifier.height(32.dp))
                }
            }
            BusyBar(busyLabel, busyProgress, Modifier.align(Alignment.TopCenter))
        }
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleLarge,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 4.dp, top = 20.dp, bottom = 4.dp).semantics { heading() },
    )
}

@Composable
private fun SettingsCard(content: @Composable () -> Unit) {
    Surface(color = MaterialTheme.colorScheme.surfaceContainer, shape = RoundedCornerShape(20.dp)) {
        Column(Modifier.fillMaxWidth().padding(vertical = 6.dp)) { content() }
    }
}

@Composable
private fun Note(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = 4.dp),
    )
}

@Composable
private fun ActionRow(icon: ImageVector, title: String, detail: String, enabled: Boolean, onClick: () -> Unit) {
    SettingsRow(
        icon, title, detail,
        Modifier.clickable(enabled = enabled, role = Role.Button, onClick = onClick).alpha(if (enabled) 1f else 0.5f),
    )
}

@Composable
private fun SwitchRow(icon: ImageVector, title: String, detail: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    SettingsRow(icon, title, detail, Modifier.toggleable(checked, role = Role.Switch, onValueChange = onChange)) {
        Switch(checked = checked, onCheckedChange = null)
    }
}

@Composable
private fun SettingsRow(
    icon: ImageVector,
    title: String,
    detail: String,
    modifier: Modifier,
    trailing: @Composable () -> Unit = {},
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        modifier = modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
    ) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(24.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        trailing()
    }
}
