package app.lifetime.ui.components

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CaptionSheetTest {
    @Test fun newWordsAreKeptWhenTheSheetIsSwipedAway() {
        assertTrue(keepOnDismiss(null, "Sunday market"))
        assertTrue(keepOnDismiss("Sunday market", "Sunday market with Oma"))
    }

    @Test fun nothingIsSavedWhenNothingChanged() {
        assertFalse(keepOnDismiss(null, ""))
        assertFalse(keepOnDismiss(null, "  \n"))
        assertFalse(keepOnDismiss("Sunday market", "Sunday market "))
    }

    @Test fun anEmptiedBoxDoesNotRemoveTheCaption() {
        assertFalse(keepOnDismiss("Sunday market", ""))
        assertFalse(keepOnDismiss("Sunday market", "   "))
    }
}
