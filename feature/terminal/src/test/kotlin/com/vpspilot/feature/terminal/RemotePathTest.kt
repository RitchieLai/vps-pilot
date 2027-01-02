package com.vpspilot.feature.terminal

import org.junit.Assert.*
import org.junit.Test

class RemotePathTest {
    @Test fun rejectTraversalAndGlob() {
        for (part in listOf("", ".", "..", "../etc", "x/y", "a*", "?", "a\\b", "test\n")) {
            assertFalse(safePart(part))
        }
        assertTrue(safePart("服务器 01"))
        assertTrue(safePart(".config"))
    }
}
