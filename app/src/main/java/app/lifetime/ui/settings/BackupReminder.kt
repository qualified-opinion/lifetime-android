package app.lifetime.ui.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import app.lifetime.ui.components.Formatting
import java.util.concurrent.TimeUnit

/** When to say that moments aren't backed up. Plain Kotlin, so the timing is tested on the JVM. */
object BackupReminder {
    val FIRST_AFTER: Long = TimeUnit.DAYS.toMillis(7)
    val REPEAT_AFTER: Long = TimeUnit.DAYS.toMillis(30)
    val SNOOZE: Long = TimeUnit.DAYS.toMillis(7)

    /**
     * [firstAddedAt] and [newestAddedAt] are null while there are no moments. Never backed up: due
     * a week after the first moment. Otherwise a month after the last backup, and only when
     * something was added since.
     */
    fun isDue(now: Long, lastBackupAt: Long, snoozedUntil: Long, firstAddedAt: Long?, newestAddedAt: Long?): Boolean = when {
        firstAddedAt == null || newestAddedAt == null || now < snoozedUntil -> false
        lastBackupAt == 0L -> now - firstAddedAt >= FIRST_AFTER
        else -> newestAddedAt > lastBackupAt && now - lastBackupAt >= REPEAT_AFTER
    }
}

/** One quiet line above the timeline, gone with a tap. */
@Composable
fun BackupReminderCard(lastBackupAt: Long, onBackUp: () -> Unit, onLater: () -> Unit) {
    Surface(
        color = MaterialTheme.colorScheme.surfaceContainer,
        shape = RoundedCornerShape(16.dp),
        modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 8.dp),
    ) {
        Column(Modifier.padding(start = 16.dp, end = 8.dp, top = 14.dp, bottom = 4.dp)) {
            Text(
                if (lastBackupAt == 0L) "Your moments have no backup yet" else "Time for a new backup",
                style = MaterialTheme.typography.titleSmall,
            )
            Text(
                if (lastBackupAt == 0L) {
                    "They live only on this phone. A backup keeps them safe if it is lost or the app is removed."
                } else {
                    "The last one was on ${Formatting.shortDate(lastBackupAt)}. You have added moments since."
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 2.dp, end = 8.dp),
            )
            Row(Modifier.fillMaxWidth()) {
                Spacer(Modifier.weight(1f))
                TextButton(onClick = onLater) { Text("Later") }
                TextButton(onClick = onBackUp) { Text("Back up") }
            }
        }
    }
}
