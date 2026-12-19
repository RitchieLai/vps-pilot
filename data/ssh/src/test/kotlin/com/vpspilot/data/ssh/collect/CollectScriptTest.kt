package com.vpspilot.data.ssh.collect

import org.junit.Assert.*
import org.junit.Test

class CollectScriptTest {
    @Test fun preservesMissingMetrics() {
        val sep = CollectScript.SEP
        assertEquals(listOf("cpu", "", "net"), CollectScript.split("banner${sep}cpu${sep}  ${sep}net${sep}"))
        assertTrue(CollectScript.split("not framed").isEmpty())
    }

    @Test fun framedCommandsRunOnLinux() {
        org.junit.Assume.assumeTrue(java.io.File("/proc/stat").exists())
        for ((script, count) in listOf(CollectScript.FIRST_SAMPLE to 12, CollectScript.NEXT_SAMPLE to 8)) {
            val process = ProcessBuilder("/bin/sh", "-c", script).start()
            val parts = CollectScript.split(process.inputStream.bufferedReader().use { it.readText() })
            assertEquals(0, process.waitFor())
            assertEquals(count, parts.size)
            assertTrue(parts[0].startsWith("cpu"))
            assertTrue(parts[1].contains("MemTotal"))
        }
    }
}
