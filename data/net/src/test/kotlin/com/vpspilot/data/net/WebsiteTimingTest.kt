package com.vpspilot.data.net

import com.vpspilot.core.model.TestMode
import java.net.InetAddress
import java.net.ServerSocket
import kotlin.concurrent.thread
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

class WebsiteTimingTest {
    @Test fun delayedBodyAndRedirect() = runBlocking {
        ServerSocket(0, 2, InetAddress.getByName("127.0.0.1")).use { server ->
            val worker = thread(isDaemon = true) {
                repeat(2) { index ->
                    server.accept().use { socket ->
                        socket.soTimeout = 5000
                        val reader = socket.getInputStream().bufferedReader()
                        while (!reader.readLine().isNullOrEmpty()) Unit
                        val out = socket.getOutputStream()
                        val headers = if (index == 0)
                            "302 Found\r\nLocation: /result\r\nContent-Length: 0"
                        else "200 OK\r\nContent-Length: 80000"
                        out.write("HTTP/1.1 $headers\r\nConnection: close\r\n\r\n".toByteArray())
                        if (index == 1) {
                            Thread.sleep(60)
                            out.write(ByteArray(80000))
                        }
                    }
                }
            }
            val result = WebsiteTester().test("http://127.0.0.1:${server.localPort}/go", "local", TestMode.DIRECT)
            worker.join(1000)
            assertTrue(result.success)
            assertTrue(result.totalMs >= 50)
            assertEquals(65536L, result.responseSize)
            assertEquals(1, result.redirectCount)
        }
    }
}
