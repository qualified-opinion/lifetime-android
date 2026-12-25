package app.lifetime.ui.timeline

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import app.lifetime.data.Moment
import app.lifetime.ui.components.Formatting
import app.lifetime.ui.components.MomentThumbnail
import app.lifetime.ui.theme.JournalText
import java.io.File
import java.time.LocalDate

private val PageMargin = 16.dp
private val PhotoGap = 4.dp

/** The journal itself: months, days, and each day's photos, videos and words. */
@Composable
internal fun TimelineList(
    state: TimelineState,
    listState: LazyListState,
    fileFor: (Moment) -> File?,
    onOpenMoment: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    // Checked again whenever the app comes back, so "Today" is right after midnight.
    var today by remember { mutableStateOf(LocalDate.now()) }
    LifecycleResumeEffect(Unit) {
        today = LocalDate.now()
        onPauseOrDispose { }
    }
    LazyColumn(
        state = listState,
        contentPadding = PaddingValues(bottom = 160.dp),
        modifier = modifier.fillMaxSize(),
    ) {
        state.rows.forEach { row ->
            // Rows glide into place when a moment is added, captioned or deleted.
            when (row) {
                is TimelineRow.Month -> item(key = row.key, contentType = "month") {
                    MonthHeading(row.firstDay, Modifier.animateItem())
                }
                is TimelineRow.Day -> item(key = row.key, contentType = "day") {
                    DayHeading(row, today, Modifier.animateItem())
                }
                is TimelineRow.Grid -> item(key = row.key, contentType = if (row.lead) "lead" else "grid${row.columns}") {
                    if (row.lead) {
                        LeadRow(row, fileFor, onOpenMoment, Modifier.animateItem())
                    } else {
                        GridRow(row, fileFor, onOpenMoment, Modifier.animateItem())
                    }
                }
                is TimelineRow.Post -> item(key = row.key, contentType = "post") {
                    PostRow(row.moment, fileFor(row.moment), Modifier.animateItem()) { onOpenMoment(row.moment.id) }
                }
            }
        }
    }
}

@Composable
private fun MonthHeading(firstDay: LocalDate, modifier: Modifier = Modifier) {
    Text(
        Formatting.monthLabel(firstDay),
        style = MaterialTheme.typography.headlineMedium,
        color = MaterialTheme.colorScheme.primary,
        modifier = modifier
            .fillMaxWidth()
            .padding(start = PageMargin, end = PageMargin, top = 28.dp, bottom = 4.dp)
            .semantics { heading() },
    )
}

/** The date like a journal page: a large day number with the weekday beside it. */
@Composable
private fun DayHeading(row: TimelineRow.Day, today: LocalDate, modifier: Modifier = Modifier) {
    val label = Formatting.dayParts(row.date, today)
    val moments = if (row.count == 1) "1 moment" else "${row.count} moments"
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = modifier
            .fillMaxWidth()
            .padding(start = PageMargin, end = PageMargin, top = 28.dp, bottom = 12.dp)
            .semantics(mergeDescendants = true) { heading() },
    ) {
        Text(row.date.dayOfMonth.toString(), style = MaterialTheme.typography.displaySmall)
        Spacer(Modifier.width(14.dp))
        Column {
            Text(label.title, style = MaterialTheme.typography.titleMedium)
            Text(
                listOfNotNull(label.detail, moments).joinToString(" · "),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun GridRow(
    row: TimelineRow.Grid,
    fileFor: (Moment) -> File?,
    onOpenMoment: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    // A moment on its own keeps its own shape; several together line up as squares.
    val ratio = if (row.columns == 1) naturalRatio(row.moments.first()) else 1f
    Row(
        horizontalArrangement = Arrangement.spacedBy(PhotoGap),
        modifier = modifier.fillMaxWidth().padding(horizontal = PageMargin, vertical = PhotoGap / 2),
    ) {
        row.moments.forEach { moment ->
            MomentThumbnail(
                moment = moment,
                file = fileFor(moment),
                onClick = { onOpenMoment(moment.id) },
                modifier = Modifier.weight(1f).aspectRatio(ratio),
            )
        }
        // Keep cells the same size if a row isn't full.
        repeat(row.columns - row.moments.size) { Spacer(Modifier.weight(1f)) }
    }
}

/** Three moments as one large photo with two smaller ones beside it. */
@Composable
private fun LeadRow(
    row: TimelineRow.Grid,
    fileFor: (Moment) -> File?,
    onOpenMoment: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(PhotoGap),
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = PageMargin, vertical = PhotoGap / 2)
            .aspectRatio(3f / 2f),
    ) {
        val lead = row.moments.first()
        MomentThumbnail(
            moment = lead,
            file = fileFor(lead),
            onClick = { onOpenMoment(lead.id) },
            modifier = Modifier.weight(2f).fillMaxHeight(),
        )
        Column(
            verticalArrangement = Arrangement.spacedBy(PhotoGap),
            modifier = Modifier.weight(1f).fillMaxHeight(),
        ) {
            row.moments.drop(1).forEach { moment ->
                MomentThumbnail(
                    moment = moment,
                    file = fileFor(moment),
                    onClick = { onOpenMoment(moment.id) },
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                )
            }
        }
    }
}

/** A captioned moment: the photo or video at full width, then its words and the time, like a journal entry. */
@Composable
private fun PostRow(moment: Moment, file: File?, modifier: Modifier = Modifier, onOpen: () -> Unit) {
    Column(modifier.fillMaxWidth().padding(horizontal = PageMargin, vertical = PhotoGap / 2)) {
        MomentThumbnail(
            moment = moment,
            file = file,
            onClick = onOpen,
            modifier = Modifier.fillMaxWidth().aspectRatio(naturalRatio(moment)),
        )
        Column(
            Modifier
                .fillMaxWidth()
                .clickable(onClick = onOpen)
                .padding(start = 2.dp, end = 2.dp, top = 12.dp, bottom = 20.dp),
        ) {
            Text(moment.caption.orEmpty(), style = JournalText, maxLines = 6, overflow = TextOverflow.Ellipsis)
            Text(
                Formatting.time(moment.capturedAt),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 4.dp),
            )
        }
    }
}

/** Width over height as it was taken, held between a 4:5 portrait and a 16:9 landscape. */
private fun naturalRatio(moment: Moment): Float =
    if (moment.width > 0 && moment.height > 0) {
        (moment.width.toFloat() / moment.height).coerceIn(4f / 5f, 16f / 9f)
    } else {
        4f / 3f
    }
