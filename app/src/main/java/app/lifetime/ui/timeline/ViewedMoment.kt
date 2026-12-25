package app.lifetime.ui.timeline

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.flow.first

/** The row that shows this moment, or -1 if it isn't on the timeline (any more). */
internal fun TimelineState.rowOf(momentId: Long): Int = rows.indexOfFirst { row ->
    when (row) {
        is TimelineRow.Grid -> row.moments.any { it.id == momentId }
        is TimelineRow.Post -> row.moment.id == momentId
        else -> false
    }
}

/**
 * After swiping through the viewer, the timeline is where the viewer left off. It only moves
 * when that moment isn't on screen already, so opening and closing one photo keeps your place.
 */
@Composable
internal fun FollowViewedMoment(
    viewedMoment: Long?,
    state: TimelineState,
    listState: LazyListState,
    onFollowed: () -> Unit,
) {
    val latest by rememberUpdatedState(state)
    LaunchedEffect(viewedMoment, state.loading) {
        if (viewedMoment == null || state.loading) return@LaunchedEffect
        val visible = snapshotFlow { listState.layoutInfo.visibleItemsInfo }.first { it.isNotEmpty() }
        val row = latest.rowOf(viewedMoment)
        if (row >= 0 && visible.none { it.index == row }) listState.scrollToItem(row)
        onFollowed()
    }
}
