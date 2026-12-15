package com.retrobit.app.data.external

import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.util.function.LongSupplier
import kotlinx.coroutines.runBlocking
import okhttp3.HttpUrl
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class ExternalDownloadImporterTest {
    @Test
    fun coalescesSmallReadsAndReportsStartTimedUpdatesAndCompletion() = runBlocking {
        val size = 64L * 1024 * 1024
        var reads = 0L
        var writes = 0
        val input = object : InputStream() {
            override fun read(): Int = error("Expected a bulk read")
            override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
                if (reads == 8192L) return -1
                reads++
                return minOf(length, 8192)
            }
        }
        val sink = object : OutputStream() {
            override fun write(value: Int) = error("Expected a bulk write")
            override fun write(buffer: ByteArray, offset: Int, length: Int) {
                assertEquals(256 * 1024, length)
                writes++
            }
        }
        val events = mutableListOf<Long>()
        val bytes = copyExternalStream(input, sink, size, expected = size, clock = LongSupplier { reads }) {
            events += it
        }
        assertEquals(size, bytes)
        assertEquals(256, writes)
        assertEquals((0L until 8192L step 150).map { it * 8192 } + size, events)
        assertEquals(56, events.size)
    }

    @Test
    fun unknownLengthFlushesPartialBufferAndReportsLastByte() = runBlocking {
        val data = ByteArray(133) { it.toByte() }
        val sink = ByteArrayOutputStream()
        val events = mutableListOf<Long>()
        copyExternalStream(data.inputStream(), sink, 200, ByteArray(32), clock = LongSupplier { 0 }) {
            events += it
        }
        assertArrayEquals(data, sink.toByteArray())
        assertEquals(listOf(0L, 133L), events)
    }

    @Test
    fun rejectsEmptyOverLimitAndIncorrectlySizedBodies() {
        fun reject(length: Int, expected: Long?) {
            assertThrows(IllegalStateException::class.java) {
                runBlocking {
                    copyExternalStream(ByteArray(length).inputStream(), ByteArrayOutputStream(), 8, ByteArray(4), expected)
                }
            }
        }
        reject(0, null)
        reject(9, null)
        reject(5, 4)
        reject(4, 5)
        reject(9, 9)
    }

    private val origin = HttpUrl.Builder().scheme("https").host("unit.invalid").build()

    private fun fetch(
        start: HttpUrl = origin,
        redirect: (Request) -> String?
    ): String = runBlocking {
        val shared = OkHttpClient.Builder().addInterceptor { chain ->
            val request = chain.request()
            assertEquals("identity", request.header("Accept-Encoding"))
            val location = redirect(request)
            Response.Builder().request(request).protocol(Protocol.HTTP_2)
                .code(if (location == null) 200 else 302).message("test")
                .apply {
                    if (location != null) header("Location", location)
                    if (request.url.encodedPath == "/html") header("Content-Type", "text/html; charset=utf-8")
                }
                .body("ok".toResponseBody()).build()
        }.build()
        ExternalImportHttp(shared).withResponse(start.toString(), ExternalImportValidator(true)) { it.string() }
    }

    @Test
    fun allowsSixRedirectsIncludingRelativePathsAndSubdomains() {
        var redirects = 0
        val child = origin.newBuilder().host("child." + origin.host).build()
        assertEquals("ok", fetch {
            when (++redirects) {
                1 -> child.toString()
                in 2..6 -> "/next/$redirects"
                else -> null
            }
        })
        assertEquals(7, redirects)
        var requests = 0
        assertThrows(IllegalStateException::class.java) {
            fetch {
                requests++
                "/loop"
            }
        }
        assertEquals(7, requests)
    }

    @Test
    fun rejectsUnrelatedHostsDowngradesInvalidHopsAndHtml() {
        val privateHost = origin.newBuilder().host("192.168.0.1").build()
        assertThrows(IllegalStateException::class.java) {
            fetch { if (it.url == origin) origin.newBuilder().host("unrelated.invalid").build().toString() else null }
        }
        assertThrows(IllegalStateException::class.java) {
            fetch(privateHost) { if (it.url.isHttps) privateHost.newBuilder().scheme("http").build().toString() else null }
        }
        assertThrows(IllegalArgumentException::class.java) { fetch { "/next#fragment" } }
        assertThrows(IllegalStateException::class.java) { fetch { if (it.url == origin) "/html" else null } }
    }
}
