package com.xdynamicisland.app

import com.xdynamicisland.app.features.Offline
import org.junit.Assert.assertEquals
import org.junit.Test

class OfflineTest {
    @Test
    fun numbersBecomeDigits() {
        assertEquals("set a timer for 25 minutes", Offline.digits("set a timer for twenty five minutes"))
        assertEquals("set an alarm for 7:30 pm", Offline.digits("set an alarm for seven thirty p m"))
        assertEquals("150 plus 2", Offline.digits("one hundred and fifty plus two"))
        assertEquals("200 and then", Offline.digits("two hundred and then"))
    }

    @Test
    fun sums() {
        assertEquals("That is 100.", Offline.sum("what is 25 times 4"))
        assertEquals("That is 2.5.", Offline.sum("5 divided by 2"))
        assertEquals("You cannot divide by zero, sir.", Offline.sum("5 divided by 0"))
        assertEquals(null, Offline.sum("who won the match"))
    }
}
