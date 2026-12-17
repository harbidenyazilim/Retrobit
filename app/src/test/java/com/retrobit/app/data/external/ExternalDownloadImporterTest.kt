package com.retrobit.app.data.external

import com.retrobit.app.data.LibraryGame
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.SocketTimeoutException
import java.nio.file.Files
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.function.LongSupplier
import kotlinx.coroutines.runBlocking
import okhttp3.Call
import okhttp3.HttpUrl
import okhttp3.MediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Request
import okhttp3.Response
import okhttp3.ResponseBody
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.Buffer
import okio.Source
import okio.Timeout
import okio.buffer
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class ExternalDownloadImporterTest {
    @Test
    fun decodesCatalogTitleEntitiesIncludingNestedAmpersands() {
        assertEquals("& ' ' ' \" < >", decodeHtmlEntities("&amp; &apos; &#39; &#x27; &quot; &lt; &gt;"))
        assertEquals("A & B's \"Game\"", decodeHtmlEntities("A &amp;amp; B&amp;#39;s &amp;amp;quot;Game&amp;quot;"))
        assertEquals("A & B &unknown; &amp", decodeHtmlEntities("A & B &unknown; &amp"))
    }

    @Test
    fun convertsCatalogTitleWithoutChangingItsFilenameOrUrl() {
        val item = OpenCatalogItem("game", "nes", title = "Game &amp; More", filename = "A&amp;B.nes", url = "https://unit.invalid/rom?a=1&b=2")
        val pack = item.toPackItem()
        assertEquals("Game & More", pack.title)
        assertEquals(item.filename, pack.filename)
        assertEquals(item.url, pack.url)
    }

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
        assertEquals(listOf(0L) + (1L until 8192L step 150).map { it * 8192 } + size, events)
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
        assertEquals(listOf(0L, 32L, 133L), events)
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

    @Test
    fun streamsVerifiedCatalogPagesAndCarriesForwardMatchingBios() = runBlocking {
        val source = CustomCatalogSource("https://unit.invalid/api/feed?token=test&verified=0&bios=0&packs=1")
        val requests = mutableListOf<HttpUrl>()
        val client = OkHttpClient.Builder().addInterceptor { chain ->
            val request = chain.request()
            requests += request.url
            val response = Response.Builder().request(request).protocol(Protocol.HTTP_1_1).message("test")
            val json = when (request.url.queryParameter("offset")) {
                "0" -> """{
                    "schema":"retrobit-open-catalog/v1","name":"Archive","total":3,"offset":0,"limit":400,
                    "items":[
                        {"id":"nes","console":"nes","title":"NES","filename":"sample.nes","verified":true,
                         "url":"https://unit.invalid/nes"},
                        {"id":"invalid","console":"nes","title":"Invalid","filename":"wrong.iso","verified":true,
                         "url":"https://unit.invalid/invalid"}
                    ],
                    "bios":[{"id":"ps1-bios","console":"ps1","filename":"firmware.bin",
                             "url":"https://unit.invalid/firmware"}]
                }"""
                "2" -> {
                    if (requests.size == 2) {
                        return@addInterceptor response.code(503).body("retry".toResponseBody()).build()
                    }
                    """{
                        "schema":"retrobit-open-catalog/v1","name":"Archive","total":3,"offset":2,"limit":400,
                        "items":[{"id":"ps1","console":"ps1","title":"Disc &amp;amp; Extras","filename":"Sample.chd",
                                  "url":"https://unit.invalid/disc","verified":true,
                                  "genre":"Role-Playing","year":1998,"region":"Japan",
                                  "boxart":"https://unit.invalid/cover.png"}]
                    }"""
                }
                else -> error("Unexpected catalog offset in ${request.url}")
            }
            response.code(200).body(json.toResponseBody()).build()
        }.build()

        val batches = mutableListOf<List<LibraryGame>>()
        val progress = mutableListOf<Pair<Int, Int>>()
        ExternalImportHttp(client).fetchCatalogShelfPages(source, false, true, pageSize = 400) { games, fetched, total ->
            batches += games
            progress += fetched to total
        }

        assertEquals(listOf("0", "2", "2"), requests.map { it.queryParameter("offset") })
        assertEquals(listOf(null, "0", "0"), requests.map { it.queryParameter("bios") })
        requests.forEach { url ->
            assertEquals("/api/feed", url.encodedPath)
            assertEquals("test", url.queryParameter("token"))
            assertEquals("400", url.queryParameter("limit"))
            assertEquals(listOf("1"), url.queryParameterValues("verified"))
            assertEquals(listOf("0"), url.queryParameterValues("packs"))
        }
        assertEquals(listOf(2 to 3, 3 to 3), progress)
        val nes = batches[0].single()
        assertEquals("nes", nes.consoleId)
        assertTrue(nes.isCloudRom)
        assertFalse(checkNotNull(nes.pendingEntry).contains("\"bios\""))
        val olderItem = checkNotNull(CloudRoms.decode(nes.pendingEntry)).item
        assertNull(olderItem.genre)
        assertNull(olderItem.year)
        assertNull(olderItem.region)
        val disc = batches[1].single()
        assertEquals("Disc & Extras", disc.title)
        assertEquals("cloud://ps1/sample.chd:1339712488", disc.filePath)
        assertEquals("cloud_16f077b612c3c892", disc.id)
        assertEquals("https://unit.invalid/cover.png", disc.coverUrl)
        val payload = checkNotNull(CloudRoms.decode(disc.pendingEntry))
        assertEquals(disc.title, payload.item.title)
        assertEquals(source.url, payload.catalogUrl)
        assertEquals("Role-Playing", payload.item.genre)
        assertEquals(1998, payload.item.year)
        assertEquals("Japan", payload.item.region)
        assertEquals("firmware.bin", payload.bios.single().filename)
        assertEquals("ps1", payload.bios.single().console)
        assertNull(disc.unpackedPath)
    }

    @Test fun threeMiBRangesUseWireSizeAcrossFormatsAndMirrors() = runBlocking {
        val chunk = 768 * 1024
        val data = ByteArray(4 * chunk) { (it * 31 + (it ushr 16)).toByte() }
        val total = data.size.toLong()
        val root = Files.createTempDirectory("rom-formats").toFile()
        try {
            for ((index, ext) in listOf("chd", "bin", "neo", "zip", "7z", "cue", "iso", "pbp").withIndex()) {
                val target = root.resolve("game.$ext")
                val requests = ConcurrentLinkedQueue<IntRange>()
                val concurrent = CountDownLatch(4)
                val client = OkHttpClient.Builder().addInterceptor { chain ->
                    val request = chain.request()
                    assertNull(request.header("If-Range"))
                    val range = checkNotNull(request.header("Range")) { "Unexpected full download of $ext" }
                    val (start, end) = range.removePrefix("bytes=").split('-').map(String::toInt)
                    if (end != 0) {
                        requests.add(start..end)
                        concurrent.countDown()
                        assertTrue(concurrent.await(5, TimeUnit.SECONDS))
                    }
                    Response.Builder().request(request).protocol(Protocol.HTTP_1_1).code(206).message("test")
                        .header("Content-Range", "bytes $start-$end/$total")
                        .header("ETag", "\"mirror-$end\"")
                        .body(data.copyOfRange(start, end + 1).toResponseBody()).build()
                }.build()
                val hint = when (index % 4) {
                    0 -> total
                    1 -> total - 1
                    2 -> total + 1
                    else -> null
                }
                val progress = mutableListOf<Long>()
                val reservations = mutableListOf<Long>()
                val written = ExternalImportHttp(client, constrained = index % 2 == 0).downloadToFile(
                    RbPackPart(target.name, origin.toString(), hint), target, total,
                    ExternalImportValidator(), ByteArray(8192), reserve = { reservations.add(it) }
                ) { bytes, size ->
                    assertEquals(total, size)
                    progress.add(bytes)
                }
                assertEquals(total, written)
                assertEquals(listOf(total), reservations)
                assertEquals(List(4) { it * chunk until (it + 1) * chunk }, requests.sortedBy { it.first })
                assertEquals(0L, progress.first())
                assertTrue(progress[1] in 1L..8192L)
                assertEquals(total, progress.last())
                assertArrayEquals(data, target.readBytes())
            }
        } finally {
            root.deleteRecursively()
        }
    }

    @Test fun parallelRangesResumeOnlyTheStalledChunk() = runBlocking {
        val chunk = 768 * 1024
        val data = ByteArray(6 * chunk + 1) { (it * 31 + (it ushr 19)).toByte() }
        val requests = ConcurrentLinkedQueue<IntRange>()
        val concurrent = CountDownLatch(6)
        val client = OkHttpClient.Builder().addInterceptor { chain ->
            val request = chain.request()
            assertEquals("Retrobit/1.0", request.header("User-Agent"))
            assertEquals("GET", request.method)
            val response = Response.Builder().request(request).protocol(Protocol.HTTP_1_1)
                .message("test").header("ETag", "\"v1\"")
            if (request.header("Range") == "bytes=0-0") {
                assertNull(request.header("If-Range"))
                assertEquals(5000, chain.connectTimeoutMillis())
                assertEquals(6000, chain.readTimeoutMillis())
                assertEquals(TimeUnit.SECONDS.toNanos(7), chain.call().timeout().timeoutNanos())
                response.code(206).header("Content-Range", "bytes 0-0/${data.size}")
                    .body(data.copyOf(1).toResponseBody()).build()
            } else {
                assertNull(request.header("If-Range"))
                val (start, end) = request.header("Range")!!.removePrefix("bytes=").split('-').map(String::toInt)
                requests.add(start..end)
                concurrent.countDown()
                assertTrue(concurrent.await(5, TimeUnit.SECONDS))
                val body = if (start == chunk) stalledBody(data.copyOfRange(start, start + 12345), chunk.toLong())
                    else data.copyOfRange(start, end + 1).toResponseBody()
                response.code(206).header("Content-Range", "bytes $start-$end/${data.size}").body(body).build()
            }
        }.build()
        val root = Files.createTempDirectory("rom-ranges").toFile()
        try {
            val target = root.resolve("track.bin")
            val progress = mutableListOf<Long>()
            val total = data.size.toLong()
            ExternalImportHttp(client).downloadToFile(
                RbPackPart(target.name, origin.toString(), 0), target, total, ExternalImportValidator(), ByteArray(8192)
            ) { bytes, size ->
                assertEquals(total, size)
                progress.add(bytes)
            }
            assertEquals(listOf(0 until chunk, chunk until 2 * chunk, chunk + 12345 until 2 * chunk,
                2 * chunk until 3 * chunk, 3 * chunk until 4 * chunk, 4 * chunk until 5 * chunk,
                5 * chunk until data.size), requests.sortedBy { it.first })
            assertEquals(0L, progress.first())
            assertEquals(total, progress.last())
            assertTrue(progress.zipWithNext().all { (a, b) -> a <= b })
            assertArrayEquals(data, target.readBytes())
            assertEquals(listOf(target), root.listFiles()?.toList())
        } finally {
            root.deleteRecursively()
        }
    }

    @Test fun missingOrIgnoredRangeSupportFallsBackToOneFullStream() = runBlocking {
        val data = ByteArray(12 * 1024 * 1024) { it.toByte() }
        for (probeSupported in listOf(false, true)) {
            val gets = ConcurrentLinkedQueue<String>()
            val client = OkHttpClient.Builder().addInterceptor { chain ->
                val request = chain.request()
                assertEquals("GET", request.method)
                val range = request.header("Range")
                gets.add(range ?: "full")
                val response = Response.Builder().request(request).protocol(Protocol.HTTP_1_1).message("test")
                if (probeSupported && range == "bytes=0-0") {
                    response.code(206).header("Content-Range", "bytes 0-0/${data.size}")
                        .body(data.copyOf(1).toResponseBody()).build()
                } else {
                    response.code(200).body(if (range == null) data.toResponseBody() else "".toResponseBody()).build()
                }
            }.build()
            val root = Files.createTempDirectory("rom-fallback").toFile()
            try {
                val target = root.resolve("game.bin")
                ExternalImportHttp(client).downloadToFile(
                    RbPackPart(target.name, origin.toString()), target, data.size.toLong(),
                    ExternalImportValidator(), ByteArray(8192)
                ) { _, _ -> }
                assertEquals("bytes=0-0", gets.first())
                assertEquals(probeSupported, gets.any { it != "bytes=0-0" && it.startsWith("bytes=") })
                assertEquals(1, gets.count { it == "full" })
                assertArrayEquals(data, target.readBytes())
            } finally {
                root.deleteRecursively()
            }
        }
    }

    @Test fun retriesStallsBeforeHeadersOrTheFirstBodyByte() = runBlocking {
        for (stalledRange in listOf(null, "bytes=0-0", "bytes=786432-1572863")) {
            for (stallHeaders in listOf(false, true)) {
                verifyStallRecovery(stalledRange, stallHeaders)
            }
        }
    }

    private suspend fun verifyStallRecovery(stalledRange: String?, stallHeaders: Boolean) {
        val data = ByteArray(if (stalledRange != null) 3 * 1024 * 1024 else 6) { it.toByte() }
        val attempts = ConcurrentLinkedQueue<Call>()
        val client = OkHttpClient.Builder().addInterceptor { chain ->
            val request = chain.request()
            val range = request.header("Range")
            val response = Response.Builder().request(request).protocol(Protocol.HTTP_1_1).message("test")
            val (first, last) = range?.removePrefix("bytes=")?.split('-')?.map(String::toInt)
                ?: listOf(0, data.lastIndex)
            val length = last - first + 1
            val stall = range == stalledRange && attempts.isEmpty()
            if (range == stalledRange) {
                assertEquals(if (stall) null else "close", request.header("Connection"))
                attempts.add(chain.call())
            }
            if (stall && stallHeaders) failWhenCanceled(chain.call())
            if (range == null) response.code(200)
            else response.code(206).header("Content-Range", "bytes $first-$last/${data.size}")
            response.body(
                if (stall) zeroByteStall(chain.call(), length.toLong())
                else data.copyOfRange(first, last + 1).toResponseBody()
            ).build()
        }.build()
        val root = Files.createTempDirectory("rom-zero-byte-stall").toFile()
        try {
            val target = root.resolve("game.bin")
            val total = data.size.toLong()
            val started = System.nanoTime()
            val written = ExternalImportHttp(client, firstByteTimeoutMs = 300).downloadToFile(
                RbPackPart(target.name, origin.toString(), total), target, total,
                ExternalImportValidator(), ByteArray(8192)
            ) { _, _ -> }
            assertEquals(2, attempts.size)
            assertTrue(TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - started) < 3000)
            assertTrue(attempts.first().isCanceled())
            assertEquals(total, written)
            assertArrayEquals(data, target.readBytes())
            assertEquals(listOf(target), root.listFiles()?.toList())
        } finally {
            root.deleteRecursively()
        }
    }

    @Test fun resumesStalledDownloadWithPartialContentOrRestartsWithFullResponse() = runBlocking {
        for (supportsRange in listOf(true, false)) {
            val root = Files.createTempDirectory("rom-resume").toFile()
            try {
                val requests = mutableListOf<Pair<String?, String?>>()
                val client = OkHttpClient.Builder().addInterceptor { chain ->
                    val request = chain.request()
                    requests += request.header("Range") to request.header("If-Range")
                    val resumed = requests.size > 1
                    val partial = resumed && supportsRange
                    Response.Builder().request(request).protocol(Protocol.HTTP_1_1)
                        .code(if (partial) 206 else 200).message("test")
                        .header("ETag", "\"catalog-v1\"")
                        .apply { if (partial) header("Content-Range", "bytes 3-5/6") }
                        .body(
                            when {
                                !resumed -> stalledBody()
                                partial -> "def".toResponseBody()
                                else -> "abcdef".toResponseBody()
                            }
                        ).build()
                }.build()
                val target = root.resolve("game.bin")
                val progress = mutableListOf<Long>()
                val part = RbPackPart(target.name, origin.toString(), 6L)
                val written = ExternalImportHttp(client).downloadToFile(
                    part, target, 6, ExternalImportValidator(), ByteArray(8)
                ) { bytes, _ -> progress += bytes }
                assertEquals(listOf((null to null), ("bytes=3-" to "\"catalog-v1\"")), requests)
                assertEquals(if (supportsRange) listOf(0L, 3L, 6L) else listOf(0L, 3L, 0L, 6L), progress)
                assertEquals(6L, written)
                assertEquals("abcdef", target.readText())
                assertEquals(listOf(target), root.listFiles()?.toList())
            } finally {
                root.deleteRecursively()
            }
        }
    }

    @Test fun chunkedEntryUsesActualBytesEvenWhenCatalogSizeDiffers() = runBlocking {
        val client = OkHttpClient.Builder().addInterceptor { chain ->
            val body = object : ResponseBody() {
                private val stream = Buffer().writeUtf8("track")
                override fun source() = stream
                override fun contentLength() = -1L
                override fun contentType(): MediaType? = null
            }
            Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1).code(200)
                .message("test").header("Transfer-Encoding", "chunked").body(body).build()
        }.build()
        val root = Files.createTempDirectory("rom-chunked").toFile()
        try {
            val target = root.resolve("track.bin")
            val http = ExternalImportHttp(client)
            suspend fun fetch(cap: Long) = http.downloadToFile(
                RbPackPart(target.name, origin.toString(), 3), target, cap, ExternalImportValidator(), ByteArray(4)
            ) { _, _ -> }
            assertEquals(5L, fetch(5))
            assertThrows(IllegalStateException::class.java) { runBlocking { fetch(4) } }
            assertEquals("track", target.readText())
            assertEquals(listOf(target), root.listFiles()?.toList())
        } finally {
            root.deleteRecursively()
        }
    }

    @Test fun rejectsHtmlWithoutPublishingRom() {
        val root = Files.createTempDirectory("rom-html").toFile()
        try {
            val client = OkHttpClient.Builder().addInterceptor { chain ->
                Response.Builder().request(chain.request()).protocol(Protocol.HTTP_1_1)
                    .code(200).message("test").header("Content-Type", "text/html; charset=utf-8")
                    .body("<html>Login</html>".toResponseBody()).build()
            }.build()
            val target = root.resolve("game.bin")
            assertThrows(ExternalImportHtmlException::class.java) {
                runBlocking {
                    ExternalImportHttp(client).downloadToFile(
                        RbPackPart(target.name, origin.toString()), target, 64, ExternalImportValidator(), ByteArray(8)
                    ) { _, _ -> }
                }
            }
            assertFalse(target.exists())
            assertEquals(emptyList<java.io.File>(), root.listFiles()?.toList())
        } finally {
            root.deleteRecursively()
        }
    }

    private fun stalledBody(prefix: ByteArray = "abc".toByteArray(), length: Long = 6L): ResponseBody = object : ResponseBody() {
        private val input = object : Source {
            private var position = 0
            override fun read(sink: Buffer, byteCount: Long): Long {
                if (position == prefix.size) throw SocketTimeoutException("test stall")
                val count = minOf(byteCount.toInt(), prefix.size - position)
                sink.write(prefix, position, count)
                position += count
                return count.toLong()
            }
            override fun timeout() = Timeout.NONE
            override fun close() = Unit
        }.buffer()

        override fun contentType(): MediaType? = null
        override fun contentLength() = length
        override fun source() = input
    }

    private fun zeroByteStall(call: Call, length: Long): ResponseBody = object : ResponseBody() {
        private val input = object : Source {
            override fun read(sink: Buffer, byteCount: Long): Long = failWhenCanceled(call)
            override fun timeout() = Timeout.NONE
            override fun close() = Unit
        }.buffer()

        override fun contentType(): MediaType? = null
        override fun contentLength() = length
        override fun source() = input
    }

    private fun failWhenCanceled(call: Call): Nothing {
        val deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(5)
        while (!call.isCanceled() && System.nanoTime() < deadline) Thread.sleep(5)
        check(call.isCanceled()) { "Watchdog did not cancel the stalled call" }
        throw IOException("Canceled")
    }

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

    @Test
    fun validatesCleartextBeforeCallingTheNetworkAndPreservesHttpStatus() {
        val urls = mutableListOf<String>()
        val shared = OkHttpClient.Builder().addInterceptor { chain ->
            val request = chain.request()
            urls += request.url.toString()
            Response.Builder().request(request).protocol(Protocol.HTTP_1_1)
                .code(404).message("Not Found").body("missing".toResponseBody()).build()
        }.build()
        val client = ExternalImportHttp(shared)
        val loopback = "http://localhost:8000/feed"
        fun fetch(url: String, allowLocal: Boolean) = runBlocking {
            client.withResponse(url, ExternalImportValidator(allowLocal)) { it.string() }
        }

        assertThrows(ExternalImportValidationException::class.java) { fetch(loopback, false) }
        assertThrows(ExternalImportValidationException::class.java) { fetch("http://source.test/feed", true) }
        assertEquals(emptyList<String>(), urls)
        assertEquals(404, assertThrows(ExternalImportHttpException::class.java) { fetch(loopback, true) }.status)
        assertEquals(listOf(loopback), urls)
    }
}
