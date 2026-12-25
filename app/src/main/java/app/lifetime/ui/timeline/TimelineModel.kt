package app.lifetime.ui.timeline

import app.lifetime.data.Moment
import app.lifetime.ui.components.Formatting
import java.time.LocalDate

/** One row of the timeline list. Each row is one LazyColumn item, so indices line up. */
sealed interface TimelineRow {
    val key: String

    data class Month(val firstDay: LocalDate) : TimelineRow {
        override val key = "m${firstDay.year}-${firstDay.monthValue}"
    }

    data class Day(val date: LocalDate, val count: Int) : TimelineRow {
        override val key = "d$date"
    }

    /**
     * A row of 1–3 thumbnails. [columns] decides the layout for that row; a [lead] row shows
     * its first moment large with the other two beside it.
     */
    data class Grid(
        val date: LocalDate,
        val index: Int,
        val moments: List<Moment>,
        val columns: Int,
        val lead: Boolean = false,
    ) : TimelineRow {
        override val key = "g$date-$index"
    }

    /** A moment with a caption, shown like a post: full width with its words under it. */
    data class Post(val date: LocalDate, val moment: Moment) : TimelineRow {
        override val key = "p${moment.id}"
    }
}

data class TimelineState(
    val rows: List<TimelineRow> = emptyList(),
    /** Days in timeline order (newest first) with the row index of their header. */
    val dayIndex: List<Pair<LocalDate, Int>> = emptyList(),
    val totalMoments: Int = 0,
    val loading: Boolean = true,
) {
    /** The first day of the month that the row at [index] belongs to. */
    fun monthAt(index: Int): LocalDate? = when (val row = rows.getOrNull(index)) {
        is TimelineRow.Month -> row.firstDay
        is TimelineRow.Day -> row.date.withDayOfMonth(1)
        is TimelineRow.Grid -> row.date.withDayOfMonth(1)
        is TimelineRow.Post -> row.date.withDayOfMonth(1)
        null -> null
    }
}

/**
 * Turns a newest-first list of moments into month / day sections.
 *
 * Layout per day: a captioned moment is a [TimelineRow.Post]. The uncaptioned moments between
 * posts form grids: one shows large in its own shape, two sit side by side, three are one large
 * with two beside it, and more fill whole rows of two or three, so no row ends with a gap.
 * Everything stays in time order.
 */
fun buildTimeline(moments: List<Moment>): TimelineState {
    val rows = ArrayList<TimelineRow>()
    val dayIndex = ArrayList<Pair<LocalDate, Int>>()
    val byDay = moments.groupBy { Formatting.localDate(it.capturedAt) } // keeps newest-first order

    var lastMonth: Pair<Int, Int>? = null
    for ((date, items) in byDay) {
        if (date.year to date.monthValue != lastMonth) {
            rows += TimelineRow.Month(date.withDayOfMonth(1))
            lastMonth = date.year to date.monthValue
        }
        dayIndex += date to rows.size
        rows += TimelineRow.Day(date, items.size)

        var gridIndex = 0
        val run = ArrayList<Moment>()
        fun flushGrid() {
            gridChunks(run).forEachIndexed { i, chunk ->
                val lead = i == 0 && chunk.size == 3 && run.size % 3 == 0
                rows += TimelineRow.Grid(date, gridIndex++, chunk, columns = chunk.size, lead = lead)
            }
            run.clear()
        }
        for (moment in items) {
            if (moment.caption == null) {
                run += moment
            } else {
                flushGrid()
                rows += TimelineRow.Post(date, moment)
            }
        }
        flushGrid()
    }
    return TimelineState(rows = rows, dayIndex = dayIndex, totalMoments = moments.size, loading = false)
}

/** Rows of three, starting with one or two rows of two when the count doesn't divide evenly. */
private fun gridChunks(items: List<Moment>): List<List<Moment>> {
    val inPairs = when (items.size % 3) {
        1 -> 4
        2 -> 2
        else -> 0
    }
    return items.take(inPairs).chunked(2) + items.drop(inPairs).chunked(3)
}
