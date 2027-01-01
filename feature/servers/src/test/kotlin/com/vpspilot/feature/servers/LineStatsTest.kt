package com.vpspilot.feature.servers

import org.junit.Assert.*
import org.junit.Test

class LineStatsTest {
    @Test fun observedDelays() {
        val s = LineStats(listOf(1312,3277,0,3305))
        assertEquals(3277, s.median)
        assertEquals(2631, s.mean)
        assertEquals(1965, s.jitter)
        assertEquals(25, s.timeoutRate)
        assertEquals(1 to 2, s.hints(297))
    }
    @Test fun unavailableAndEven() {
        val s = LineStats(listOf(0,-1))
        assertNull(s.mean)
        assertNull(s.jitter)
        assertNull(s.median)
        assertEquals(1, s.errors)
        assertEquals(300, LineStats(listOf(400,200)).median)
        assertEquals(listOf(0,1,1,2,2,3,3), listOf(200,201,500,501,1000,1001,3305).map(::delayBand))
    }
}
