package com.metrolist.music.ui.component

import org.junit.Assert.assertEquals
import org.junit.Test

class QuickAccessTest {
    @Test
    fun `six shortcuts come first and the random tile closes the second page`() {
        val slots = quickAccessSlots(items = 26, perPage = 6)
        assertEquals(listOf(0, 1, 2, 3, 4, 5), slots.take(6))
        assertEquals(11, slots.indexOf(null))
        assertEquals((0 until 26).toList(), slots.filterNotNull())
    }

    @Test
    fun `with few shortcuts the random tile goes last`() {
        assertEquals(listOf(0, 1, 2, null), quickAccessSlots(items = 3, perPage = 6))
    }
}
