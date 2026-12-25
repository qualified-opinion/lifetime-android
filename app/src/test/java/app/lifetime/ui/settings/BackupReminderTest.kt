package app.lifetime.ui.settings

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BackupReminderTest {
    private val day = 24 * 60 * 60 * 1000L

    private fun due(now: Long, last: Long = 0, snoozed: Long = 0, first: Long? = 100 * day, newest: Long? = first) =
        BackupReminder.isDue(now, last, snoozed, first, newest)

    @Test fun quietWithNothingToLose() = assertFalse(due(now = 500 * day, first = null))

    @Test fun firstReminderComesAWeekAfterTheFirstMoment() {
        assertFalse(due(now = 107 * day - 1))
        assertTrue(due(now = 107 * day))
    }

    @Test fun laterRemindersComeAMonthAfterTheLastBackup() {
        assertFalse(due(now = 139 * day, last = 110 * day, newest = 120 * day))
        assertTrue(due(now = 140 * day, last = 110 * day, newest = 120 * day))
    }

    @Test fun quietWhenNothingWasAddedSinceTheLastBackup() =
        assertFalse(due(now = 400 * day, last = 110 * day, newest = 109 * day))

    @Test fun laterMeansLater() {
        assertFalse(due(now = 120 * day, snoozed = 121 * day))
        assertTrue(due(now = 121 * day, snoozed = 121 * day))
    }
}
