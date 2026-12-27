package com.ege.newswidget

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Going back from a story must keep the list where it was (1023 jumped to the start once a category was chosen). */
class ToTopTest {
    @Test fun comingBackAfterAMenuChoiceDoesNotJump() {
        // A menu choice was tap 1 for "WORLD"; the list saw it and was then scrolled; a story opened and closed.
        assertFalse(ToTop(1, "WORLD").jumps(seen = 1))
    }

    @Test fun aNewTapForThisListJumps() = assertTrue(ToTop(2, "WORLD").jumps(seen = 1))

    @Test fun aTapForAnotherCategoryDoesNotJump() = assertFalse(ToTop(2, null).jumps(seen = 1))

    @Test fun noTapYet() = assertFalse(ToTop().jumps(seen = 0))
}
