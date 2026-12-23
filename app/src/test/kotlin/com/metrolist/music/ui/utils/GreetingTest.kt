package com.metrolist.music.ui.utils

import com.metrolist.music.R
import org.junit.Assert.assertEquals
import org.junit.Test

class GreetingTest {
    @Test
    fun `greets by the time of day`() {
        assertEquals(R.string.good_morning, greetingFor(8))
        assertEquals(R.string.good_afternoon, greetingFor(17))
        assertEquals(R.string.good_evening, greetingFor(23))
        assertEquals(R.string.good_evening, greetingFor(3))
    }
}
