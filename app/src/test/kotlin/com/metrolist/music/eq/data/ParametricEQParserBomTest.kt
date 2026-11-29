package com.metrolist.music.eq.data

import org.junit.Assert.assertEquals
import org.junit.Test

class ParametricEQParserBomTest {
    @Test
    fun `preamp is read when the file starts with a UTF-8 BOM`() {
        val eq = ParametricEQParser.parseText(
            "﻿Preamp: -5.2 dB\nFilter 1: ON PK Fc 100 Hz Gain 3.0 dB Q 1.41",
        )
        assertEquals(-5.2, eq.preamp, 1e-9)
        assertEquals(1, eq.bands.size)
        assertEquals(FilterType.PK, eq.bands[0].filterType)
        assertEquals(100.0, eq.bands[0].frequency, 1e-9)
    }
}
