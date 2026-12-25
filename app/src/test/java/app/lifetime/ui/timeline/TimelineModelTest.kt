package app.lifetime.ui.timeline

import app.lifetime.data.MediaType
import app.lifetime.data.Moment
import app.lifetime.data.MomentSource
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.util.TimeZone

class TimelineModelTest {

    private lateinit var originalZone: TimeZone

    @Before
    fun setZone() {
        originalZone = TimeZone.getDefault()
        TimeZone.setDefault(TimeZone.getTimeZone("Europe/Berlin"))
    }

    @After
    fun restoreZone() = TimeZone.setDefault(originalZone)

    private var nextId = 1L
    private fun moment(iso: String, caption: String? = null) = Moment(
        id = nextId++,
        type = MediaType.PHOTO,
        source = MomentSource.CAMERA,
        relativePath = "x.jpg",
        mimeType = "image/jpeg",
        capturedAt = Instant.parse(iso).toEpochMilli(),
        addedAt = 0,
        caption = caption,
    )

    @Test
    fun groupsByMonthAndDayNewestFirst() {
        val moments = listOf(
            moment("2026-10-16T10:00:00Z"),
            moment("2026-10-16T09:00:00Z"),
            moment("2026-10-02T09:00:00Z"),
            moment("2025-12-31T09:00:00Z"),
        )
        val rows = buildTimeline(moments).rows

        val kinds = rows.map { it::class.simpleName }
        assertEquals(
            listOf("Month", "Day", "Grid", "Day", "Grid", "Month", "Day", "Grid"),
            kinds,
        )
        val days = rows.filterIsInstance<TimelineRow.Day>()
        assertEquals(listOf(2, 1, 1), days.map { it.count })
    }

    @Test
    fun dayUsesLocalTimeNotUtc() {
        // 23:30 UTC on 31 Dec 2025 is already New Year's Day in Berlin.
        val state = buildTimeline(listOf(moment("2025-12-31T23:30:00Z")))
        val day = state.rows.filterIsInstance<TimelineRow.Day>().single()
        assertEquals(LocalDate.of(2026, 1, 1), day.date)
    }

    @Test
    fun gridLayoutPerDayCount() {
        fun columnsFor(count: Int): List<Int> {
            val moments = (0 until count).map { moment("2026-10-16T%02d:00:00Z".format(it)) }
            return buildTimeline(moments).rows.filterIsInstance<TimelineRow.Grid>().map { it.columns }
        }
        assertEquals(listOf(1), columnsFor(1))
        assertEquals(listOf(2), columnsFor(2))
        assertEquals(listOf(3), columnsFor(3))
        assertEquals(listOf(2, 2), columnsFor(4))
        assertEquals(listOf(2, 3), columnsFor(5))
        assertEquals(listOf(3, 3), columnsFor(6))
        assertEquals(listOf(2, 2, 3), columnsFor(7))
        assertEquals(listOf(2, 3, 3), columnsFor(8))
    }

    @Test
    fun dayIndexPointsAtDayHeaders() {
        val state = buildTimeline(listOf(moment("2026-10-16T10:00:00Z"), moment("2026-09-01T10:00:00Z")))
        state.dayIndex.forEach { (date, index) ->
            assertEquals(date, (state.rows[index] as TimelineRow.Day).date)
        }
    }

    @Test
    fun captionedMomentsBecomePostsInTimeOrder() {
        val moments = listOf(
            moment("2026-10-16T18:00:00Z"),
            moment("2026-10-16T17:00:00Z"),
            moment("2026-10-16T16:00:00Z", caption = "Sunset at the lake"),
            moment("2026-10-16T15:00:00Z"),
            moment("2026-10-16T14:00:00Z", caption = "Lunch"),
        )
        val rows = buildTimeline(moments).rows
        assertEquals(listOf("Month", "Day", "Grid", "Post", "Grid", "Post"), rows.map { it::class.simpleName })

        val grids = rows.filterIsInstance<TimelineRow.Grid>()
        assertEquals(listOf(2, 1), grids.map { it.columns })
        assertEquals(listOf(moments[0], moments[1]), grids[0].moments)
        assertEquals(listOf(moments[3]), grids[1].moments)
        assertEquals(listOf(moments[2], moments[4]), rows.filterIsInstance<TimelineRow.Post>().map { it.moment })

        // Keys must stay unique for the LazyColumn.
        assertEquals(rows.size, rows.map { it.key }.toSet().size)
        assertEquals(5, rows.filterIsInstance<TimelineRow.Day>().single().count)
    }

    @Test
    fun dayWithOnlyCaptionsHasNoGrid() {
        val rows = buildTimeline(listOf(moment("2026-10-16T10:00:00Z", caption = "One"), moment("2026-10-16T09:00:00Z", caption = "Two"))).rows
        assertEquals(listOf("Month", "Day", "Post", "Post"), rows.map { it::class.simpleName })
    }

    @Test
    fun dayIndexStillPointsAtDayHeadersWithPosts() {
        val state = buildTimeline(
            listOf(
                moment("2026-10-16T10:00:00Z", caption = "Hi"),
                moment("2026-10-16T09:00:00Z"),
                moment("2026-09-01T10:00:00Z", caption = "Older"),
            ),
        )
        assertEquals(2, state.dayIndex.size)
        state.dayIndex.forEach { (date, index) ->
            assertEquals(date, (state.rows[index] as TimelineRow.Day).date)
        }
    }

    @Test
    fun rowsAreAlwaysFullAndKeepEveryMomentInOrder() {
        (1..20).forEach { count ->
            val moments = (0 until count).map { moment("2026-10-16T01:%02d:00Z".format(59 - it)) }
            val grids = buildTimeline(moments).rows.filterIsInstance<TimelineRow.Grid>()
            assertTrue("$count", grids.all { it.moments.size == it.columns })
            assertEquals(moments, grids.flatMap { it.moments })
        }
    }

    @Test
    fun threesOpenWithOneLargePhoto() {
        fun leads(count: Int) = buildTimeline((0 until count).map { moment("2026-10-16T%02d:00:00Z".format(it)) })
            .rows.filterIsInstance<TimelineRow.Grid>().map { it.lead }
        assertEquals(listOf(true), leads(3))
        assertEquals(listOf(true, false), leads(6))
        assertEquals(listOf(false, false), leads(5))
        assertEquals(listOf(false), leads(1))
    }

    @Test
    fun monthAtFollowsTheRowInView() {
        val state = buildTimeline(listOf(moment("2026-10-16T10:00:00Z", caption = "Hi"), moment("2026-09-01T10:00:00Z")))
        // Month, Day, Post, Month, Day, Grid
        val october = LocalDate.of(2026, 10, 1)
        val september = LocalDate.of(2026, 9, 1)
        assertEquals(
            listOf(october, october, october, september, september, september),
            state.rows.indices.map(state::monthAt),
        )
        assertEquals(null, state.monthAt(99))
        assertEquals(null, TimelineState().monthAt(0))
    }
}
