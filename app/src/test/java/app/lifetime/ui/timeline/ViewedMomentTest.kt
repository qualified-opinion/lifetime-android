package app.lifetime.ui.timeline

import android.app.Application
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.dp
import app.lifetime.data.MediaType
import app.lifetime.data.Moment
import app.lifetime.data.MomentSource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28], application = Application::class)
class ViewedMomentTest {
    @get:Rule val compose = createComposeRule()

    // One captioned moment a day, so each day is a heading and a post.
    private val day = 24 * 60 * 60 * 1000L
    private val timeline = buildTimeline(
        (1L..40L).map { id ->
            Moment(
                id = id, type = MediaType.PHOTO, source = MomentSource.CAMERA, relativePath = "$id.jpg",
                mimeType = "image/jpeg", capturedAt = (1000 - id) * day, addedAt = 0,
                caption = if (id % 2 == 0L) "Words" else null,
            )
        },
    )

    @Test fun findsTheRowOfPlainAndCaptionedMoments() {
        listOf(1L, 2L, 39L, 40L).forEach { id ->
            val shown = when (val row = timeline.rows[timeline.rowOf(id)]) {
                is TimelineRow.Grid -> row.moments.map { it.id }
                is TimelineRow.Post -> listOf(row.moment.id)
                else -> emptyList()
            }
            assertEquals(listOf(id), shown)
        }
        assertEquals(-1, timeline.rowOf(99))
    }

    @Test fun theTimelineMovesOnlyToMomentsThatAreOutOfSight() {
        val list = LazyListState()
        val viewed = mutableStateOf<Long?>(1L)
        compose.setContent {
            FollowViewedMoment(viewed.value, timeline, list) { viewed.value = null }
            LazyColumn(state = list, modifier = Modifier.height(400.dp)) {
                items(timeline.rows, key = { it.key }) { Box(Modifier.fillMaxWidth().height(100.dp)) }
            }
        }
        compose.runOnIdle {
            assertEquals(0, list.firstVisibleItemIndex)
            assertNull(viewed.value)
            viewed.value = 30L
        }
        compose.runOnIdle {
            assertEquals(timeline.rowOf(30), list.firstVisibleItemIndex)
            assertNull(viewed.value)
            viewed.value = 99L
        }
        compose.runOnIdle {
            assertEquals(timeline.rowOf(30), list.firstVisibleItemIndex)
            assertNull(viewed.value)
        }
    }
}
