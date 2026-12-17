package com.vpspilot.data.net

import com.sun.net.httpserver.HttpServer
import com.vpspilot.core.model.TestMode
import java.net.InetSocketAddress
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class WebsiteTimingTest {
    @Test fun delayedBodyAndRedirect() = runBlocking {
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/go") {
            it.responseHeaders.add("Location", "/result")
            it.sendResponseHeaders(302, -1)
            it.close()
        }
        server.createContext("/result") {
            it.sendResponseHeaders(200, 0)
            Thread.sleep(60)
            it.responseBody.use { body -> body.write(ByteArray(80000)) }
        }
        server.start()
        try {
            val result = WebsiteTester().test("http://127.0.0.1:${server.address.port}/go", "local", TestMode.DIRECT)
            assertTrue(result.success)
            assertTrue(result.totalMs >= 50)
            assertEquals(65536L, result.responseSize)
            assertEquals(1, result.redirectCount)
        } finally {
            server.stop(0)
        }
    }
}
