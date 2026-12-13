package com.navadeep.kanso.tv.launcher.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDateTime

class ClockTextTest {
    @Test fun afternoonIs24Hour() {
        val c = clockText(LocalDateTime.of(2026, 12, 13, 18, 32))
        assertEquals("18:32", c.time)
        assertNull(c.meridiem)
    }

    @Test fun morningIsPaddedAndMidnightIsZero() {
        assertEquals("06:05", clockText(LocalDateTime.of(2026, 12, 13, 6, 5)).time)
        assertEquals("00:00", clockText(LocalDateTime.of(2026, 12, 13, 0, 0)).time)
    }

    @Test fun dateLine() {
        assertEquals("Sunday, 13 December", clockText(LocalDateTime.of(2026, 12, 13, 18, 32)).date)
    }
}
