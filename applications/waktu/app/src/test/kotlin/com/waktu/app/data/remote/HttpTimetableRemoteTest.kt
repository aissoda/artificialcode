package com.waktu.app.data.remote

import com.sun.net.httpserver.HttpServer
import com.waktu.app.data.timetable.TimetableException
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.net.InetSocketAddress
import java.net.URLDecoder
import java.time.LocalDate

class HttpTimetableRemoteTest {
    @Test
    fun `reads a response within the byte limit`() {
        val payload = """{"prayerTime":[],"status":"OK!","zone":"PRK02"}"""

        val result = readBoundedUtf8(payload.byteInputStream(), 128)

        assertEquals(payload, result)
    }

    @Test
    fun `allows a response exactly at the byte limit`() {
        val payload = "a".repeat(32)

        assertEquals(payload, readBoundedUtf8(payload.byteInputStream(), 32))
    }

    @Test
    fun `rejects a response larger than the byte limit`() {
        val oversized = "a".repeat(33)
        try {
            readBoundedUtf8(oversized.byteInputStream(), 32)
            fail("Expected oversized response to be rejected")
        } catch (error: TimetableException.InvalidPayload) {
            assertTrue(error.message.orEmpty().contains("had saiz"))
        }
    }

    @Test
    fun `retrofit posts zone and date range as form data`() = runTest {
        var method = ""
        var query = ""
        var body = ""
        val payload = """{"prayerTime":[],"status":"OK!","zone":"PRK02"}"""
        val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0)
        server.createContext("/index.php") { exchange ->
            method = exchange.requestMethod
            query = URLDecoder.decode(exchange.requestURI.rawQuery.orEmpty(), Charsets.UTF_8.name())
            body = exchange.requestBody.bufferedReader().use { it.readText() }
            val bytes = payload.toByteArray()
            exchange.responseHeaders.add("Content-Type", "application/json")
            exchange.sendResponseHeaders(200, bytes.size.toLong())
            exchange.responseBody.use { it.write(bytes) }
        }
        server.start()
        try {
            val remote = HttpTimetableRemote(baseUrl = "http://127.0.0.1:${server.address.port}/")

            val result = remote.fetch(
                zone = "PRK02",
                start = LocalDate.of(2026, 1, 1),
                end = LocalDate.of(2026, 12, 31),
            )

            assertEquals(payload, result)
            assertEquals("POST", method)
            assertTrue(query.contains("r=esolatApi/takwimsolat"))
            assertTrue(query.contains("period=duration"))
            assertTrue(query.contains("zone=PRK02"))
            assertEquals("datestart=2026-01-01&dateend=2026-12-31", body)
        } finally {
            server.stop(0)
        }
    }
}
