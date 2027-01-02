package com.vpspilot.feature.servers

import org.junit.Assert.*
import org.junit.Test

class PortTest {
    @Test fun connectsWithoutAuthentication() {
        val host = "127.0.0.1"
        val port = java.net.ServerSocket(0, 1, java.net.InetAddress.getByName(host)).use {
            assertTrue((measureSshPort(host, it.localPort).first ?: 0) > 0)
            it.localPort
        }
        assertNull(measureSshPort(host, port).first)
    }
}
