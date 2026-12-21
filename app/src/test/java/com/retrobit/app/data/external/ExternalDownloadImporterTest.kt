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
    @Test fun shelfSyncAddsOnlySelectedConsolesWhileReadingEveryPage() = runBlocking {
        val offsets = mutableListOf<String?>()
        val client = OkHttpClient.Builder().addInterceptor { chain ->
            val request = chain.request()
            val offset = request.url.queryParameter("offset")
            offsets += offset
            val json = if (offset == "0") {
                """{"schema":"retrobit-open-catalog/v1","name":"Test","total":3,"offset":0,"limit":2,"nextOffset":2,
                    "items":[
                      {"id":"n","console":"nes","title":"NES Test","filename":"test.nes","url":"https://unit.invalid/test.nes"},
                      {"id":"s","console":"snes","title":"SNES Test","filename":"test.sfc","url":"https://unit.invalid/test.sfc"}]}"""
            } else {
                """{"schema":"retrobit-open-catalog/v1","name":"Test","total":3,"offset":2,"limit":2,
                    "items":[{"id":"g","console":"gba","title":"GBA Test","filename":"test.gba","url":"https://unit.invalid/test.gba"}]}"""
            }
            Response.Builder().request(request).protocol(Protocol.HTTP_1_1).message("test")
                .code(200).body(json.toResponseBody()).build()
        }.build()
        val games = mutableListOf<LibraryGame>()
        val progress = mutableListOf<Pair<Int, Int>>()
        val skippedInvalidCount = ExternalImportHttp(client).fetchCatalogShelfPages(
            CustomCatalogSource("https://unit.invalid/api/feed"), false, false,
            pageSize = 2, consoles = setOf("nes", "gba")
        ) { batch, fetched, total ->
            games += batch
            progress += fetched to total
        }
        assertEquals(listOf("0", "2"), offsets)
        assertEquals(listOf("nes", "gba"), games.map { it.consoleId })
        assertEquals(listOf(2 to 3, 3 to 3), progress)
        assertEquals(0, skippedInvalidCount)
    }

    @Test fun tagAndConsoleFiltersArePreservedAcrossPages() = runBlocking {
        val params = mutableListOf<HttpUrl>()
        val client = OkHttpClient.Builder().addInterceptor { chain ->
            val request = chain.request()
            params += request.url
            val offset = request.url.queryParameter("offset")
            val json = """{"schema":"retrobit-open-catalog/v1","name":"Test","total":2,
                "limit":1,"offset":$offset,"items":[{"id":"$offset","console":"nes","title":"Demo",
                "filename":"demo.nes","url":"https://unit.invalid/game","tags":["homebrew"]}]}"""
            Response.Builder().request(request).protocol(Protocol.HTTP_1_1).message("test")
                .code(200).body(json.toResponseBody()).build()
        }.build()
        val http = ExternalImportHttp(client)
        val source = CustomCatalogSource("https://unit.invalid/feed?tag=hack")
        var offset: Int? = 0
        while (offset != null) {
            val page = http.fetchCatalog(source, ExternalImportValidator(false),
                console = "nes", tag = "homebrew", limit = 1, offset = offset)
            assertEquals(listOf("homebrew"), page.items.single().tags)
            offset = page.nextOffset
        }
        assertEquals(listOf("0", "1"), params.map { it.queryParameter("offset") })
        params.forEach {
            assertEquals(listOf("homebrew"), it.queryParameterValues("tag"))
            assertEquals("nes", it.queryParameter("console"))
        }
    }

    @Test fun catalogTagsSurviveShelfSerialization() {
        val tags = listOf("hack", "homebrew", "translation")
        val item = OpenCatalogItem("id", "nes", title = "Game", filename = "game.nes",
            url = "https://unit.invalid/game", tags = tags)
        val encoded = CloudRoms.encode(CloudRomPayload(item.toPackItem()))
        assertEquals(tags, CloudRoms.decode(encoded)?.item?.tags)
        val old = CloudRoms.encode(CloudRomPayload(item.copy(tags = null).toPackItem()))
        assertNull(CloudRoms.decode(old)?.item?.tags)
    }

    @Test fun chunkedGameKeepsEstimateUntilActualBytesAreKnown() {
        val part = RbPackPart("game.zip", "https://unit.invalid/game", 400L)
        val sizes = CloudTransferSize(listOf(part), 400L)
        sizes.startPart(part)
        assertEquals(400L, sizes.total(0L, null, part))
        assertEquals(450L, sizes.total(0L, 450L, part))
        val progress = CloudLoadProgress(CloudLoadStage.GAME, part.filename, 450L, 400L, estimated = true)
        assertTrue(progress.fraction!! < 1f)
        assertEquals(1f, progress.copy(totalBytes = 450L, estimated = false).fraction!!, 0f)
    }

    @Test fun multiFileDiscIncludesPreviousAndRemainingParts() {
        val cue = RbPackPart("game.cue", "https://unit.invalid/cue")
        val bin = RbPackPart("game.bin", "https://unit.invalid/bin", 1000L)
        val sizes = CloudTransferSize(listOf(cue, bin), 1100L)
        assertEquals(1100L, sizes.initial)
        sizes.startPart(cue)
        assertEquals(1100L, sizes.total(0, null, cue))
        assertEquals(1125L, sizes.total(0, 125L, cue))
        sizes.startPart(bin)
        assertEquals(1125L, sizes.total(125L, null, bin))
        assertEquals(1150L, sizes.total(125L, 1025L, bin))
    }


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
    fun streamsVerifiedCatalogPagesCountsInvalidEntriesAndCarriesForwardMatchingBios() = runBlocking {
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
                        {"id":"invalid","console":"nes","title":"Invalid","filename":"../evil.nes","verified":true,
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
                                  "genre":"Role-Playing","year":1998,"region":"Japan","tags":["hack","translation"],
                                  "boxart":"https://unit.invalid/cover.png"}]
                    }"""
                }
                else -> error("Unexpected catalog offset in ${request.url}")
            }
            response.code(200).body(json.toResponseBody()).build()
        }.build()

        val batches = mutableListOf<List<LibraryGame>>()
        val progress = mutableListOf<Pair<Int, Int>>()
        val skippedInvalidCount = ExternalImportHttp(client).fetchCatalogShelfPages(source, false, true, pageSize = 400) { games, fetched, total ->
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
        assertEquals(1, skippedInvalidCount)
        val nes = batches[0].single()
        assertEquals("nes", nes.consoleId)
        assertTrue(nes.isCloudRom)
        assertFalse(checkNotNull(nes.pendingEntry).contains("\"bios\""))
        val olderItem = checkNotNull(CloudRoms.decode(nes.pendingEntry)).item
        assertNull(olderItem.genre)
        assertNull(olderItem.year)
        assertNull(olderItem.region)
        val disc = batches[1].single()
        assertEquals(listOf("hack", "translation"), CloudRoms.decode(disc.pendingEntry)?.item?.tags)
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
                assertEquals(8000, chain.connectTimeoutMillis())
                assertEquals(12000, chain.readTimeoutMillis())
                assertEquals(TimeUnit.SECONDS.toNanos(15), chain.call().timeout().timeoutNanos())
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

    private val archiveUrl = "https://archive.org/download/demo/sample.nes"
    private val proxyUrl = "https://catalog.test/api/rom?url=https%3A%2F%2Farchive.org%2Fdownload%2Fdemo.zip%2Fsample.nes"

    private fun reply(request: Request, status: Int = 200) =
        Response.Builder().request(request).protocol(Protocol.HTTP_1_1).code(status).message("test")

    @Test fun knownSmallCloudRomFromCustomCatalogUsesOneFullGet() = runBlocking {
        val url = "https://unit.invalid/rom/demo.nes"
        val data = ByteArray(32 * 1024) { it.toByte() }
        val requests = mutableListOf<Request>()
        val http = ExternalImportHttp(OkHttpClient.Builder().addInterceptor { chain ->
            val request = chain.request()
            requests += request
            if (request.header("Range") == "bytes=0-0") {
                reply(request, 206).header("Content-Range", "bytes 0-0/${data.size}")
                    .body(data.copyOf(1).toResponseBody()).build()
            } else {
                reply(request).body(data.toResponseBody()).build()
            }
        }.build())
        val payload = CloudRomPayload(
            RbPackItem("rom", "nes", filename = "demo.nes", size = data.size.toLong(), url = url,
                parts = listOf(RbPackPart("demo.nes", url))),
            catalogUrl = "https://unit.invalid/feed"
        )
        val validator = ExternalImportValidator()
        val part = validator.validateItem(payload.item, "rom").downloadParts().single()
        val root = Files.createTempDirectory("small-cloud-rom").toFile()
        try {
            val target = root.resolve(part.filename)
            assertEquals(data.size.toLong(), part.size)
            val downloaded = http.downloadToFile(
                part, target, ExternalImportValidator.MAX_ROM_BYTES, validator, ByteArray(8192),
                preferSingleGet = true
            ) { _, _ -> }
            val request = requests.single()
            assertEquals(url, request.url.toString())
            assertEquals("GET", request.method)
            assertNull(request.header("Range"))
            assertEquals(data.size.toLong(), downloaded)
            assertArrayEquals(data, target.readBytes())
        } finally {
            root.deleteRecursively()
        }
    }

    @Test fun smallArchiveAndFullProxyResponsesUseOnlyOneGet() = runBlocking {
        val root = Files.createTempDirectory("archive-single").toFile()
        try {
            for ((url, size) in listOf(archiveUrl to 37, proxyUrl to 23, proxyUrl to 4 * 1024 * 1024)) {
                val data = ByteArray(size) { it.toByte() }
                val requests = mutableListOf<Request>()
                val http = ExternalImportHttp(OkHttpClient.Builder().addInterceptor { chain ->
                    val request = chain.request()
                    requests.add(request)
                    reply(request).body(data.toResponseBody()).build()
                }.build())
                val target = root.resolve("sample.nes")
                http.downloadToFile(RbPackPart(target.name, url, size.toLong()), target,
                    ExternalImportValidator.MAX_ROM_BYTES, ExternalImportValidator(), ByteArray(8192)) { _, _ -> }
                val only = requests.single()
                assertEquals(url, only.url.toString())
                assertEquals(if (size > 1024) "bytes=0-838859" else null, only.header("Range"))
                assertArrayEquals(data, target.readBytes())
            }
        } finally {
            root.deleteRecursively()
        }
    }

    @Test fun archiveMirrorIsReusedAndChangedVersionRestartsSafely() = runBlocking {
        val root = Files.createTempDirectory("archive-mirror").toFile()
        val data = ByteArray(3 * 1024 * 1024) { (it + (it ushr 16)).toByte() }
        try {
            for (changed in listOf(false, true)) {
                val requests = ConcurrentLinkedQueue<Request>()
                val http = ExternalImportHttp(OkHttpClient.Builder().addInterceptor { chain ->
                    val request = chain.request()
                    requests.add(request)
                    val range = request.header("Range")
                    when {
                        request.url.host == "catalog.test" -> reply(request, 302)
                            .header("Location", "https://mirror.catalog.test/data?key=abc")
                            .body("".toResponseBody()).build()
                        range == null -> reply(request).body(data.toResponseBody()).build()
                        else -> {
                            assertEquals("abc", request.url.queryParameter("key"))
                            val (first, last) = range.substringAfter('=').split('-').map(String::toInt)
                            val stale = changed && last != 0
                            reply(request, 206).header("ETag", if (stale) "\"v2\"" else "\"v1\"")
                                .header("Content-Range", "bytes $first-$last/${data.size}")
                                .body((if (stale) ByteArray(last - first + 1)
                                    else data.copyOfRange(first, last + 1)).toResponseBody()).build()
                        }
                    }
                }.build())
                val target = root.resolve("sample.nes")
                http.downloadToFile(RbPackPart(target.name, proxyUrl, if (changed) 8L else data.size.toLong()), target, data.size.toLong(),
                    ExternalImportValidator(), ByteArray(8192)) { _, _ -> }
                assertEquals(1, requests.count { it.url.host == "catalog.test" && it.header("Range") != null })
                assertEquals(if (changed) 2 else 0, requests.count { it.url.host == "catalog.test" && it.header("Range") == null })
                assertArrayEquals(data, target.readBytes())
            }
        } finally {
            root.deleteRecursively()
        }
    }

    @Test fun archivePackBoundsConcurrencyAndKeepsOrderAcrossFailures() = runBlocking {
        val root = Files.createTempDirectory("archive-pack").toFile()
        try {
            for (constrained in listOf(false, true)) {
                val limit = if (constrained) 4 else 6
                val together = CountDownLatch(limit)
                val requests = ConcurrentLinkedQueue<Int>()
                val http = ExternalImportHttp(OkHttpClient.Builder().addInterceptor { chain ->
                    val request = chain.request()
                    assertNull(request.header("Range"))
                    val index = request.url.pathSegments.last().toInt()
                    requests.add(index)
                    together.countDown()
                    assertTrue(together.await(5, TimeUnit.SECONDS))
                    reply(request, if (index == 2) 404 else 200).body(byteArrayOf(index.toByte()).toResponseBody()).build()
                }.build(), constrained)
                val items = List(12) { RbPackItem("rom", "nes", filename = "$it.nes", size = 1, url = "$archiveUrl/$it") }
                val order = mutableListOf<Int>()
                http.withPackDownloads(items, ExternalImportValidator(), { java.io.File.createTempFile("rom-", ".part", root) }) {
                        index, staged ->
                    val result = checkNotNull(staged).await()
                    if (index == 0) assertEquals(limit, requests.size)
                    if (index == 2) assertTrue(result.exceptionOrNull() is ExternalImportHttpException)
                    else assertArrayEquals(byteArrayOf(index.toByte()), checkNotNull(result.getOrThrow()).readBytes())
                    order.add(index)
                }
                assertEquals(items.indices.toList(), order)
                assertEquals(order, requests.sorted())
                assertTrue(root.listFiles()!!.isEmpty())
            }
        } finally {
            root.deleteRecursively()
        }
    }

    @Test fun archivePackCancellationJoinsWritersAndCleansStaging() {
        val root = Files.createTempDirectory("archive-cancel").toFile()
        try {
            val started = CountDownLatch(2)
            val http = ExternalImportHttp(OkHttpClient.Builder().addInterceptor { chain ->
                started.countDown()
                failWhenCanceled(chain.call())
            }.build())
            val items = List(2) { RbPackItem("rom", "nes", filename = "$it.nes", size = 1, url = archiveUrl) }
            assertThrows(java.util.concurrent.CancellationException::class.java) {
                runBlocking {
                    http.withPackDownloads(items, ExternalImportValidator(),
                        { java.io.File.createTempFile("rom-", ".part", root) }) { _, _ ->
                        assertTrue(started.await(5, TimeUnit.SECONDS))
                        throw java.util.concurrent.CancellationException("cancel pack")
                    }
                }
            }
            assertTrue(root.listFiles()!!.isEmpty())
        } finally {
            root.deleteRecursively()
        }
    }

    @Test fun archiveFullResponseOverCapDoesNotReplaceExistingFile() {
        val root = Files.createTempDirectory("archive-limit").toFile()
        try {
            val target = root.resolve("sample.nes").apply { writeText("existing") }
            val data = ByteArray(3 * 1024 * 1024 + 1)
            val http = ExternalImportHttp(OkHttpClient.Builder().addInterceptor { chain ->
                reply(chain.request()).body(data.toResponseBody()).build()
            }.build())
            assertThrows(IllegalStateException::class.java) {
                runBlocking {
                    http.downloadToFile(RbPackPart(target.name, proxyUrl), target, data.size - 1L,
                        ExternalImportValidator(), ByteArray(8192)) { _, _ -> }
                }
            }
            assertEquals("existing", target.readText())
            assertEquals(listOf(target), root.listFiles()!!.toList())
        } finally {
            root.deleteRecursively()
        }
    }

    @Test fun archivePackDoesNotQueuePastLargeOrNonArchiveItems() = runBlocking {
        val root = Files.createTempDirectory("archive-mixed").toFile()
        try {
            val requests = ConcurrentLinkedQueue<String>()
            val http = ExternalImportHttp(OkHttpClient.Builder().addInterceptor { chain ->
                val request = chain.request()
                requests.add(request.url.toString())
                reply(request).body("a".toResponseBody()).build()
            }.build())
            val rom = RbPackItem("rom", "nes", filename = "sample.nes", size = 1L, url = archiveUrl)
            val items = listOf(rom, rom.copy(size = 3L * 1024 * 1024),
                rom.copy(url = "https://notarchive.org/sample.nes"), rom.copy(type = "bios"),
                rom.copy(parts = listOf(RbPackPart("other.nes", archiveUrl))), rom.copy(url = proxyUrl))
            http.withPackDownloads(items, ExternalImportValidator(),
                { java.io.File.createTempFile("rom-", ".part", root) }) { index, staged ->
                if (index == 0 || index == items.lastIndex) {
                    assertEquals("a", checkNotNull(staged!!.await().getOrThrow()).readText())
                } else {
                    assertNull(staged)
                    assertEquals(listOf(archiveUrl), requests.toList())
                }
            }
            assertEquals(listOf(archiveUrl, proxyUrl), requests.toList())
            assertTrue(root.listFiles()!!.isEmpty())
        } finally {
            root.deleteRecursively()
        }
    }

    @Test fun ignoredArchiveProbeResumesWithoutRepeatingTheProbe() = runBlocking {
        val root = Files.createTempDirectory("archive-resume").toFile()
        try {
            val ranges = mutableListOf<String?>()
            val http = ExternalImportHttp(OkHttpClient.Builder().addInterceptor { chain ->
                val request = chain.request()
                ranges.add(request.header("Range"))
                if (ranges.size == 1) {
                    reply(request).header("ETag", "\"v1\"").body(stalledBody()).build()
                } else {
                    assertEquals("\"v1\"", request.header("If-Range"))
                    reply(request, 206).header("ETag", "\"v1\"").header("Content-Range", "bytes 3-5/6")
                        .body("def".toResponseBody()).build()
                }
            }.build())
            val target = root.resolve("sample.nes")
            http.downloadToFile(RbPackPart(target.name, proxyUrl), target, ExternalImportValidator.MAX_ROM_BYTES,
                ExternalImportValidator(), ByteArray(8192)) { _, _ -> }
            assertEquals(listOf("bytes=0-0", "bytes=3-"), ranges)
            assertEquals("abcdef", target.readText())
        } finally {
            root.deleteRecursively()
        }
    }


    @Test fun archiveFirstSliceIsUsedExactlyOnceAndResumesFromItsWrittenOffset() = runBlocking {
        val root = Files.createTempDirectory("archive-prefix").toFile()
        val data = ByteArray(3 * 1024 * 1024) { (it + (it ushr 18)).toByte() }
        val chunk = data.size / 4
        val requests = ConcurrentLinkedQueue<String>()
        try {
            val http = ExternalImportHttp(OkHttpClient.Builder().addInterceptor { chain ->
                val request = chain.request()
                val range = checkNotNull(request.header("Range"))
                requests.add(range)
                val (start, end) = range.substringAfter('=').split('-').map(String::toInt)
                val body = if (start == 0) stalledBody(data.copyOf(10001), chunk.toLong())
                    else data.copyOfRange(start, end + 1).toResponseBody()
                reply(request, 206).header("Content-Range", "bytes $start-$end/${data.size}")
                    .header("ETag", "\"v1\"").body(body).build()
            }.build())
            val target = root.resolve("test.bin")
            val size = data.size.toLong()
            http.downloadToFile(RbPackPart(target.name, proxyUrl, size), target, size,
                ExternalImportValidator(), ByteArray(8192)) { _, _ -> }
            assertEquals("bytes=0-${chunk - 1}", requests.first())
            assertEquals(5, requests.size)
            assertTrue(requests.contains("bytes=10001-${chunk - 1}"))
            assertArrayEquals(data, target.readBytes())
        } finally {
            root.deleteRecursively()
        }
    }

    private val bundleProxy = "https://retrobit-rom.pages.dev/api/rom?url="
    private val parent = "https://archive.org/download/retrobit-test/retrobit-test-part01.zip"

    @Test fun onlyPlainRetrobitBundlesAreEligible() {
        fun parse(target: String) = ArchiveBundle.from(bundleProxy + java.net.URLEncoder.encode(target, "UTF-8"))
        assertNull(parse("$parent/a.bin?token=x"))
        assertNull(parse("$parent/a%2Fb.bin"))
        assertNull(parse("https://archive.org/download/demo/demo.zip/a.bin"))
        assertNull(parse("https://other.test/download/retrobit-demo/demo.zip/a.bin"))
        assertNull(ArchiveBundle.from(proxyUrl))
        assertNull(ArchiveBundle.from("$bundleProxy$parent/a.bin&token=abc"))
        val bundle = checkNotNull(parse("$parent/folder/a.bin"))
        for (size in listOf(0, 21, 22, 32, 4096, 65536)) {
            assertNull(bundle.locate(ByteArray(size), 100000, 9000))
        }
    }

    @Test fun storedBundleUsesOnlyMemberRangesAndVerifiesHeaderAndCrc() = runBlocking {
        val root = Files.createTempDirectory("stored-bundle").toFile()
        val name = "folder/Örnek + sample.bin"
        val url = bundleProxy + java.net.URLEncoder.encode("$parent/folder/%C3%96rnek%20%2B%20sample.bin", "UTF-8")
        val data = ByteArray(8 * 1024 * 1024) { (it * 19 + (it ushr 17)).toByte() }
        val zip = ByteArrayOutputStream()
        java.util.zip.ZipOutputStream(zip).use { out ->
            for ((path, bytes) in listOf("skip.bin" to ByteArray(123), name to data, "after.bin" to ByteArray(37))) {
                out.putNextEntry(java.util.zip.ZipEntry(path).apply {
                    method = java.util.zip.ZipEntry.STORED
                    size = bytes.size.toLong()
                    compressedSize = size
                    crc = java.util.zip.CRC32().apply { update(bytes) }.value
                })
                out.write(bytes)
                out.closeEntry()
            }
        }
        val container = zip.toByteArray()
        val header = 30 + "skip.bin".length + 123
        val payload = header + 30 + name.toByteArray().size
        try {
            for (fault in listOf("none", "crc", "name", "tag", "ignored")) {
                val requested = ConcurrentLinkedQueue<IntRange>()
                val fallback = ConcurrentLinkedQueue<Request>()
                val http = ExternalImportHttp(OkHttpClient.Builder().addInterceptor { chain ->
                    val q = chain.request()
                    val range = q.header("Range")
                    if (q.url.toString() == url) {
                        assertEquals("retrobit-rom.pages.dev", q.url.host)
                        assertTrue(!q.header("X-Retrobit-Sig").isNullOrBlank())
                        fallback.add(q)
                        assertNull(range)
                        reply(q).body(data.toResponseBody()).build()
                    } else {
                        assertEquals(parent, q.url.toString())
                        assertNull(q.header("X-Retrobit-Sig"))
                        val suffix = range == "bytes=-32768"
                        val span = if (suffix) (container.size - 32768)..container.lastIndex else {
                            assertEquals("\"v1\"", q.header("If-Range"))
                            val (a, b) = checkNotNull(range).substringAfter('=').split('-').map(String::toInt)
                            assertTrue(a >= header && b < payload + data.size)
                            (a..b).also { requested.add(it) }
                        }
                        val slice = container.copyOfRange(span.first, span.last + 1)
                        if (span.first == header && fault == "crc") slice[128] = (slice[128].toInt() xor 1).toByte()
                        if (span.first == header && fault == "name") slice[30] = 0
                        val version = if (fault == "tag" && !suffix) "\"v2\"" else "\"v1\""
                        reply(q, if (fault == "ignored" && suffix) 200 else 206)
                            .header("Content-Range", "bytes ${span.first}-${span.last}/${container.size}")
                            .header("ETag", version).body(slice.toResponseBody()).build()
                    }
                }.build())
                val target = root.resolve("sample.bin")
                val total = data.size.toLong()
                http.downloadToFile(RbPackPart(target.name, url, total), target, total,
                    ExternalImportValidator(), ByteArray(8192)) { _, _ -> }
                if (fault == "none") {
                    assertEquals(6, requested.size)
                    assertEquals(payload - header + data.size, requested.sumOf { it.last - it.first + 1 })
                    assertTrue(fallback.isEmpty())
                } else assertEquals(1, fallback.size)
                assertArrayEquals(data, target.readBytes())
                assertEquals(listOf(target), root.listFiles()!!.toList())
            }
        } finally {
            root.deleteRecursively()
        }
    }

    @Test fun largeDirectArchiveKeepsPerRangeRedirectsAndChecksEverySpan() = runBlocking {
        val root = Files.createTempDirectory("archive-direct").toFile()
        val data = ByteArray(5 * 1024 * 1024) { (it + (it ushr 15)).toByte() }
        val requests = ConcurrentLinkedQueue<Request>()
        try {
            val http = ExternalImportHttp(OkHttpClient.Builder().addInterceptor { chain ->
                val q = chain.request()
                requests.add(q)
                val (start, end) = checkNotNull(q.header("Range")).substringAfter('=').split('-').map(String::toInt)
                if (q.url.host == "archive.org") {
                    reply(q, 302).header("Location", "https://mirror.archive.org/game.bin")
                        .body("".toResponseBody()).build()
                } else reply(q, 206).header("ETag", "\"mirror-$end\"")
                    .header("Content-Range", "bytes $start-$end/${data.size}")
                    .body(data.copyOfRange(start, end + 1).toResponseBody()).build()
            }.build())
            val target = root.resolve("test.bin")
            val size = data.size.toLong()
            http.downloadToFile(RbPackPart(target.name, archiveUrl, size), target, size,
                ExternalImportValidator(), ByteArray(8192)) { _, _ -> }
            assertEquals("bytes=0-0", requests.first().header("Range"))
            assertEquals(7, requests.count { it.url.host == "archive.org" })
            assertEquals(7, requests.count { it.url.host == "mirror.archive.org" })
            assertArrayEquals(data, target.readBytes())
        } finally {
            root.deleteRecursively()
        }
    }

    @Test fun discSplitsNeverReassignClaimedBytesOrOverrunTheNewBoundary() {
        val mib = 1024 * 1024
        val start = 3L * 1024 * mib
        val span = DownloadSpan(0, start, start + 11L * mib)
        assertEquals(mib, span.claim(start, mib))
        val tail = checkNotNull(span.split(1))
        assertEquals(start + 6L * mib, tail.first)
        assertEquals(tail.first, span.limit)
        assertEquals(5 * mib, span.claim(start + mib, 6 * mib))
        assertNull(span.split(2))
        assertEquals(0L, span.remaining)
        assertEquals(5L * mib, tail.remaining)
        assertEquals(start + 11L * mib, tail.limit)
    }

    @Test fun discWorkersShareTheSlowRangeWithoutRepeatingTheFirstRequest() = runBlocking {
        val root = Files.createTempDirectory("archive-disc").toFile()
        val total = 32 * 1024 * 1024 + 17
        val data = ByteArray(total) { (it * 31 + (it ushr 16) + (it ushr 21)).toByte() }
        try {
            for (limited in listOf(true, false)) {
                val workers = if (limited) 4 else 8
                val name = if (limited) "disc.chd" else "disc.iso"
                val target = root.resolve(name)
                val slow = total * (workers - 1) / workers
                val original = "bytes=$slow-${total - 1}"
                val shared = CountDownLatch(1)
                val calls = ConcurrentLinkedQueue<String>()
                val http = ExternalImportHttp(OkHttpClient.Builder().addInterceptor { chain ->
                    val request = chain.request()
                    val range = checkNotNull(request.header("Range"))
                    calls.add(range)
                    val (lo, hi) = range.substringAfter('=').split('-').map(String::toInt)
                    if (lo > slow) shared.countDown()
                    if (range == original) assertTrue(shared.await(4, TimeUnit.SECONDS))
                    val bytes = data.copyOfRange(lo, hi + 1)
                    reply(request, 206).header("Content-Range", "bytes $lo-$hi/$total")
                        .header("ETag", "\"disc-v1\"").body(bytes.toResponseBody()).build()
                }.build(), limited)
                val progress = mutableListOf<Long>()
                val reserved = mutableListOf<Long>()
                val written = http.downloadToFile(RbPackPart(name, "$archiveUrl/$name", total.toLong()),
                    target, total.toLong(), ExternalImportValidator(), ByteArray(8192),
                    reserve = { reserved.add(it) }) { bytes, _ -> progress.add(bytes) }
                assertEquals(total.toLong(), written)
                assertEquals(listOf(written), reserved)
                assertEquals("bytes=0-${total / workers - 1}", calls.first())
                assertEquals(1, calls.count { it.startsWith("bytes=0-") })
                assertEquals(0L, shared.count)
                assertTrue(calls.size in (workers + 1)..(workers * 3))
                assertTrue(progress.zipWithNext().all { (a, b) -> a <= b })
                assertEquals(written, progress.last())
                assertArrayEquals(data, target.readBytes())
            }
        } finally {
            root.deleteRecursively()
        }
    }

    @Test fun weakValidatorDisablesSpeculativeDiscSplits() = runBlocking {
        val root = Files.createTempDirectory("archive-weak-tag").toFile()
        try {
            val total = 32 * 1024 * 1024
            val calls = ConcurrentLinkedQueue<String>()
            val http = ExternalImportHttp(OkHttpClient.Builder().addInterceptor { chain ->
                val q = chain.request()
                val range = checkNotNull(q.header("Range"))
                calls.add(range)
                val (lo, hi) = range.substringAfter('=').split('-').map(String::toInt)
                reply(q, 206).header("Content-Range", "bytes $lo-$hi/$total")
                    .header("ETag", "W/\"not-strong\"")
                    .body(ByteArray(hi - lo + 1).toResponseBody()).build()
            }.build(), constrained = true)
            val target = root.resolve("demo.cso")
            val written = http.downloadToFile(RbPackPart(target.name, archiveUrl, total.toLong()), target,
                total.toLong(), ExternalImportValidator(), ByteArray(8192)) { _, _ -> }
            assertEquals(total.toLong(), written)
            assertEquals(4, calls.size)
        } finally {
            root.deleteRecursively()
        }
    }

    @Test fun differentDiscMirrorVersionRetriesOnlyThatSliceOnTheVerifiedMirror() = runBlocking {
        val root = Files.createTempDirectory("archive-disc-repair").toFile()
        try {
            val total = 32 * 1024 * 1024
            val chunk = total / 8
            val data = ByteArray(total) { (it + (it ushr 17)).toByte() }
            val wrong = "bytes=$chunk-${2 * chunk - 1}"
            val retried = ConcurrentLinkedQueue<String>()
            val http = ExternalImportHttp(OkHttpClient.Builder().addInterceptor { chain ->
                val q = chain.request()
                val range = checkNotNull(q.header("Range"))
                val (lo, hi) = range.substringAfter('=').split('-').map(String::toInt)
                if (q.url.host == "archive.org") {
                    val host = if (range == wrong) "stale" else "good"
                    reply(q, 302).header("Location", "https://$host.archive.org/disc.chd")
                        .body("".toResponseBody()).build()
                } else {
                    // Another worker may have claimed the suffix during the retry delay.
                    if (lo == chunk) {
                        assertTrue(hi < 2 * chunk)
                        retried.add(q.url.host)
                    }
                    val stale = q.url.host == "stale.archive.org"
                    reply(q, 206).header("ETag", if (stale) "\"other\"" else "\"good\"")
                        .header("Content-Range", "bytes $lo-$hi/$total")
                        .body((if (stale) ByteArray(hi - lo + 1) else data.copyOfRange(lo, hi + 1)).toResponseBody())
                        .build()
                }
            }.build())
            val target = root.resolve("disc.chd")
            http.downloadToFile(RbPackPart(target.name, archiveUrl, total.toLong()), target,
                total.toLong(), ExternalImportValidator(), ByteArray(8192)) { _, _ -> }
            assertEquals(listOf("stale.archive.org", "good.archive.org"), retried.toList())
            assertArrayEquals(data, target.readBytes())
        } finally {
            root.deleteRecursively()
        }
    }

    @Test fun slowDiscStartRenegotiatesBeforeUsingASingleStream() = runBlocking {
        val root = Files.createTempDirectory("archive-disc-timeout").toFile()
        try {
            val total = 32 * 1024 * 1024
            val calls = ConcurrentLinkedQueue<String>()
            val http = ExternalImportHttp(OkHttpClient.Builder().addInterceptor { chain ->
                val q = chain.request()
                val range = checkNotNull(q.header("Range"))
                calls.add(range)
                if (calls.size == 1) throw SocketTimeoutException("slow first mirror")
                val (lo, hi) = range.substringAfter('=').split('-').map(String::toInt)
                reply(q, 206).header("Content-Range", "bytes $lo-$hi/$total")
                    .body(ByteArray(hi - lo + 1).toResponseBody()).build()
            }.build(), constrained = true)
            val target = root.resolve("sample.chd")
            val written = http.downloadToFile(RbPackPart(target.name, archiveUrl, total.toLong()), target,
                total.toLong(), ExternalImportValidator(), ByteArray(8192)) { _, _ -> }
            assertEquals(total.toLong(), written)
            assertEquals(6, calls.size)
            assertEquals("bytes=0-0", calls.elementAt(1))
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
