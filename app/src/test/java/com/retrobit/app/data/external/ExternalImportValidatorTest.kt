package com.retrobit.app.data.external

import com.retrobit.app.data.external.ExternalImportValidationException.Reason
import java.net.URLEncoder
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class ExternalImportValidatorTest {
    private val validator = ExternalImportValidator()
    private val endpoint = "https://source.test"

    @Test
    fun parsesRomBiosAndPackLinks() {
        val rom = validator.parseUri(
            importLink("rom", "psp", "Sample Image.chd", "$endpoint/file?key=a%2Bb&flag=1") + "&size=4096"
        ) as ExternalImportRequest.Rom
        assertEquals("Sample Image.chd", rom.item.filename)
        assertEquals("PSP", rom.item.platform)
        assertEquals(4096L, rom.item.size)
        assertEquals("$endpoint/file?key=a%2Bb&flag=1", rom.item.url)

        val bios = validator.parseUri(importLink("bios", "ps1", "firmware.bin")) as ExternalImportRequest.Bios
        assertEquals("PS1", bios.item.platform)
        assertNull(bios.item.size)

        val manifest = encode("$endpoint/pack.json")
        val pack = validator.parseUri("retrobit://import?v=1&type=pack&name=Sample+Pack&manifest=$manifest")
            as ExternalImportRequest.Pack
        assertEquals("Sample Pack", pack.name)
        assertEquals("$endpoint/pack.json", pack.manifestUrl)
    }

    @Test
    fun rejectsMalformedAndUnsupportedLinks() {
        val valid = importLink("rom", "nes", "sample.nes")
        listOf(
            valid.replace("v=1", "v=2"),
            valid.replace("type=rom", "type=other"),
            valid + "&console=gba",
            valid + "#fragment",
            valid.replace("://import?", "://import/path?"),
            valid.replace("://import?", "://user@import?"),
            valid.replace("://import?", "://import:123?"),
            valid.replace(Regex("&url=.*"), ""),
            "retrobit://import?v=1&type=pack&name=Example"
        ).forEach { link -> assertThrows(IllegalArgumentException::class.java) { validator.parseUri(link) } }
    }

    @Test
    fun validatesCatalogLinksAndSupportsOptionalNames() {
        val url = "$endpoint/feed.json?category=sample"
        val base = "retrobit://catalog?v=1&feed=${encode(url)}"
        val unnamed = validator.parseUri(base) as ExternalImportRequest.CatalogFeed
        assertEquals(url, unnamed.source.url)
        assertEquals("source.test", unnamed.source.displayName)
        val named = validator.parseUri("$base&name=Personal+Archive") as ExternalImportRequest.CatalogFeed
        assertEquals("Personal Archive", named.source.displayName)

        listOf(
            base.replace("v=1", "v=0"),
            "retrobit://catalog?v=1&name=Missing",
            "$base&feed=${encode(url)}",
            "retrobit://catalog?v=1&feed=${encode("http://source.test/feed.json")}",
            "retrobit://catalog?v=1&feed=shortcode"
        ).forEach { link -> assertThrows(IllegalArgumentException::class.java) { validator.parseUri(link) } }
    }

    @Test
    fun parsesPackAndCountsBiosTowardItemLimit() {
        val rom = """{"type":"rom","console":"gb","platform":"GBC","title":"Sample","filename":"sample.gbc","size":10,"url":"$endpoint/item"}"""
        val bios = """{"type":"bios","console":"ps1","filename":"firmware.bin","size":12,"url":"$endpoint/bios"}"""
        val manifest = validator.parsePack(packJson(listOf(rom), listOf(bios)))
        assertEquals("Sample Pack", manifest.name)
        assertEquals("GBC", manifest.items.single().platform)
        assertNull(manifest.items.single().boxart)
        assertEquals("bios", manifest.bios.single().type)
        assertEquals(200, validator.parsePack(packJson(List(199) { rom }, listOf(bios))).entries.size)
        assertThrows(IllegalArgumentException::class.java) {
            validator.parsePack(packJson(List(200) { rom }, listOf(bios)))
        }
        assertThrows(IllegalArgumentException::class.java) {
            validator.parsePack(packJson(listOf(rom)).replace("retrobit-pack/v1", "retrobit-pack/v2"))
        }
        assertThrows(IllegalArgumentException::class.java) {
            validator.parsePack(packJson(listOf(rom.replace("GBC", "PSP"))))
        }
        assertThrows(IllegalArgumentException::class.java) { validator.parsePack(packJson(emptyList())) }
    }

    @Test
    fun validatesMultipartItemsTogether() {
        val launch = """{"type":"rom","console":"ps1","set":"disc-a","filename":"sample.cue","url":"$endpoint/cue"}"""
        val track = """{"type":"rom","console":"ps1","set":"disc-a","filename":"track.bin","url":"$endpoint/track"}"""
        val manifest = validator.parsePack(packJson(listOf(track, launch)))
        assertEquals("sample.cue", manifest.items.single().filename)
        assertEquals("track.bin", manifest.items.single().parts.single().filename)
    }

    @Test
    fun parsesCatalogAndValidatesItemPayloads() {
        val feed = """
            {
              "schema":"retrobit-open-catalog/v1",
              "name":"Personal Archive",
              "version":"1.0",
              "total":2,
              "offset":0,
              "limit":1,
              "consoles":["psp","ps1"],
              "packs":[{"id":"disc-pack","name":"Disc Pack","count":1,"size":200}],
              "items":[{"id":"sample","console":"psp","title":"Sample","filename":"sample.iso",
                         "size":200,"boxart":"$endpoint/art","url":"$endpoint/file"}],
              "bios":[{"id":"firmware","console":"ps1","filename":"firmware.bin","url":"$endpoint/bios"}]
            }
        """.trimIndent()
        val catalog = validator.parseCatalog(feed)
        val item = validator.validateItem(catalog.items.single().toPackItem(), "rom")
        assertEquals("Sample", item.title)
        assertEquals("$endpoint/art", item.boxart)
        assertEquals(listOf("psp", "ps1"), catalog.consoles)
        assertEquals("disc-pack", catalog.packs.single().id)
        assertEquals("sample.iso", catalog.items.single().filename)
        assertEquals("bios", catalog.bios.single().toPackItem().type)
        assertEquals(1, catalog.nextOffset)
        assertThrows(IllegalArgumentException::class.java) {
            validator.parseCatalog(feed.replace("retrobit-open-catalog/v1", "retrobit-open-catalog/v2"))
        }
        assertThrows(IllegalArgumentException::class.java) {
            validator.parseCatalog(feed.replace("sample.iso", "sample.nes"))
        }
        assertThrows(IllegalArgumentException::class.java) {
            validator.parseCatalog(feed.replace("\"psp\"", "\"unknown\""))
        }
        assertThrows(IllegalArgumentException::class.java) {
            validator.parseCatalog(feed.replace(endpoint, "http://source.test"))
        }
    }

    @Test
    fun acceptsCatalogPageLimitOf500AndRejects501() {
        fun feed(limit: Int) =
            """{"schema":"retrobit-open-catalog/v1","name":"Archive","total":0,"limit":$limit}"""

        assertEquals(500, validator.parseCatalog(feed(500)).limit)
        assertThrows(IllegalArgumentException::class.java) { validator.parseCatalog(feed(501)) }
    }

    @Test
    fun allowsOnlyExplicitPrivateIpv4HttpOptIn() {
        val local = ExternalImportValidator(allowLocalNetwork = true)
        listOf("10.0.0.7", "172.16.0.1", "172.31.255.254", "192.168.0.42", "127.0.0.1", "localhost",
            "LOCALHOST").forEach { host ->
            val address = "http://$host:8000/feed"
            val error = assertThrows(ExternalImportValidationException::class.java) { validator.validateUrl(address) }
            assertEquals(Reason.LOCAL_HTTP_DISABLED, error.reason)
            assertEquals(address, local.validateUrl(address))
        }
        listOf(
            "http://172.15.0.1", "http://172.32.0.1", "http://localhost.source.test",
            "http://192.168.001.1", "http://192.168.1.1.source.test", "http://[::1]",
            "http://source.test", "https://user@source.test", "https:/source.test", "file:///sample"
        ).forEach { address -> assertThrows(IllegalArgumentException::class.java) { local.validateUrl(address) } }
        assertEquals(endpoint, validator.validateUrl(endpoint))
    }

    @Test
    fun distinguishesUnsupportedSchemesAndPublicHttpFromDisabledPrivateHttp() {
        val privateUrl = "http://192.168.0.42:8000/feed"
        val link = "retrobit://catalog?v=1&feed=${encode(privateUrl)}"
        assertEquals(Reason.LOCAL_HTTP_DISABLED, assertThrows(ExternalImportValidationException::class.java) {
            validator.parseUri(link)
        }.reason)
        for (allowLocalNetwork in listOf(false, true)) {
            val policy = ExternalImportValidator(allowLocalNetwork)
            for (url in listOf("http://source.test/feed", "ftp://192.168.0.42/feed", "file:///feed")) {
                assertEquals(Reason.HTTPS_REQUIRED, assertThrows(ExternalImportValidationException::class.java) {
                    policy.source(url, null)
                }.reason)
            }
        }
    }

    @Test
    fun catalogArtworkFallsBackToSnapAndUsesTheSamePolicyAsTheRom() {
        val local = ExternalImportValidator(allowLocalNetwork = true)
        val boxartUrl = "http://192.168.0.42:8000/kapak-ö.png"
        val snapUrl = "$endpoint/snap.png"
        val game = OpenCatalogItem(
            id = "qa-green-screen",
            console = "nes",
            title = "QA Green Screen",
            filename = "qa-green-screen.nes",
            url = "$endpoint/game",
            boxart = boxartUrl,
            snap = snapUrl
        )
        val item = game.toPackItem()
        val validated = local.validateItem(item, "rom")
        assertEquals("QA Green Screen", validated.title)
        assertEquals("http://192.168.0.42:8000/kapak-%C3%B6.png", validated.boxart)
        assertEquals(Reason.LOCAL_HTTP_DISABLED, assertThrows(ExternalImportValidationException::class.java) {
            validator.validateItem(item, "rom")
        }.reason)
        assertEquals(snapUrl, validator.validateItem(game.copy(boxart = " ").toPackItem(), "rom").boxart)
        assertNull(validator.validateItem(game.copy(boxart = null, snap = null).toPackItem(), "rom").boxart)
        assertNull(validator.validateItem(item.copy(title = " ", boxart = null), "rom").title)
    }

    @Test
    fun rejectsUnsafeFilenamesAndUnsupportedConsolesOrExtensions() {
        listOf("../sample.nes", "x..y.nes", "dir/sample.nes", "dir\\sample.nes", "nul\u0000.nes",
            "new\nline.nes", "sample.iso", ".nes").forEach { name ->
            assertThrows(IllegalArgumentException::class.java) { validator.parseUri(importLink("rom", "nes", name)) }
        }
        assertThrows(IllegalArgumentException::class.java) {
            validator.parseUri(importLink("rom", "unsupported", "sample.zip"))
        }
        assertEquals("sample.7Z", validator.validateFilename("sample.7Z", "nes"))
        assertEquals("sample.zip", validator.validateFilename("sample.zip", "neogeo"))
    }

    @Test
    fun rejectsHtmlContentTypes() {
        assertTrue(ExternalImportValidator.isHtmlContentType("text/html; charset=UTF-8"))
        assertTrue(ExternalImportValidator.isHtmlContentType(" TEXT/HTML "))
        assertTrue(ExternalImportValidator.isHtmlContentType("application/xhtml"))
        assertTrue(ExternalImportValidator.isHtmlContentType("application/xhtml+xml"))
        assertFalse(ExternalImportValidator.isHtmlContentType("application/json"))
        assertFalse(ExternalImportValidator.isHtmlContentType(null))
    }

    @Test
    fun capsSingleBiosSizeAtSixteenMebibytes() {
        val link = importLink("bios", "ps1", "firmware.bin")
        val limit = 16L * 1024 * 1024
        val accepted = validator.parseUri("$link&size=$limit") as ExternalImportRequest.Bios
        assertEquals(limit, accepted.item.size)
        val handheld = validator.parseUri(importLink("bios", "gba", "firmware.bin"))
            as ExternalImportRequest.Bios
        assertEquals("GBA", handheld.item.platform)
        assertThrows(IllegalArgumentException::class.java) { validator.parseUri("$link&size=${limit + 1}") }
        assertThrows(IllegalArgumentException::class.java) { validator.parseUri("$link&size=-1") }
        assertThrows(IllegalArgumentException::class.java) {
            validator.parsePack(packJson(emptyList(), listOf(
                """{"type":"bios","console":"ps1","filename":"firmware.bin","size":${limit + 1},"url":"$endpoint/file"}"""
            )))
        }
    }

    @Test
    fun acceptsMultiPartCatalogItemsWhosePartsIncludePrimaryFileAndSubdomainRedirects() {
        val catalog = validator.parseCatalog(
            """
            {
              "schema": "retrobit-open-catalog/v1",
              "name": "Local Archive",
              "total": 1,
              "offset": 0,
              "limit": 50,
              "consoles": ["ps1"],
              "items": [
                {
                  "id": "ps1-disc-sample",
                  "console": "ps1",
                  "platform": "PS1",
                  "title": "Sample Disc",
                  "filename": "Sample Disc.cue",
                  "size": 1024,
                  "url": "$endpoint/disc/Sample%20Disc.cue",
                  "parts": [
                    {"filename": "Sample Disc (Track 1).bin", "size": 900, "url": "$endpoint/disc/track1.bin"},
                    {"filename": "Sample Disc.cue", "size": 124, "url": "$endpoint/disc/Sample%20Disc.cue"}
                  ]
                }
              ]
            }
            """.trimIndent()
        )
        val item = catalog.items.single().toPackItem()
        assertEquals(listOf(900L, 124L), item.downloadParts().map { it.size })
        val implicitCue = item.copy(parts = item.parts.take(1))
        assertNull(implicitCue.downloadParts().first().size)
        assertNull(validator.validateItem(item.copy(size = 0, parts = emptyList()), "rom").size)
        assertTrue(ExternalDownloadImporter.isAllowedRedirectHost("source.test", "cdn1.source.test"))
        assertTrue(ExternalDownloadImporter.isAllowedRedirectHost("source.test", "SOURCE.TEST"))
        assertFalse(ExternalDownloadImporter.isAllowedRedirectHost("source.test", "evilsource.test"))
        assertFalse(ExternalDownloadImporter.isAllowedRedirectHost("source.test", "other.example"))
    }

    private fun importLink(type: String, console: String, filename: String, url: String = "$endpoint/file") =
        "retrobit://import?v=1&type=$type&console=$console&filename=${encode(filename)}&url=${encode(url)}"

    private fun packJson(items: List<String>, bios: List<String> = emptyList()) =
        """{"schema":"retrobit-pack/v1","name":"Sample Pack","items":[${items.joinToString()}],"bios":[${bios.joinToString()}]}"""

    private fun encode(value: String) = URLEncoder.encode(value, "UTF-8")
}
