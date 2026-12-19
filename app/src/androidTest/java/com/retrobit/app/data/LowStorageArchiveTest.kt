package com.retrobit.app.data

import androidx.core.content.FileProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.retrobit.app.RetrobitApplication
import java.io.File
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class LowStorageArchiveTest {
    @Test
    fun extractsOnlySelectedPayloadAndReusesReadyCache() = runBlocking {
        val app = InstrumentationRegistry.getInstrumentation().targetContext.applicationContext as RetrobitApplication
        val folder = File(app.cacheDir, "showcase").apply { mkdirs() }
        val zip = File(folder, "low-storage-test.zip")
        ZipOutputStream(zip.outputStream()).use { out ->
            listOf("NES/first.nes" to "first", "NES/second.nes" to "second").forEach { (name, content) ->
                out.putNextEntry(ZipEntry(name)); out.write(content.toByteArray()); out.closeEntry()
            }
            val bytes = java.io.ByteArrayOutputStream()
            ZipOutputStream(bytes).use { nested ->
                nested.putNextEntry(ZipEntry("Super Mario 64.z64"))
                nested.write("nested n64".toByteArray())
                nested.closeEntry()
            }
            out.putNextEntry(ZipEntry("N64/Super Mario 64.zip"))
            out.write(bytes.toByteArray())
            out.closeEntry()
        }
        val uri = FileProvider.getUriForFile(app, "${app.packageName}.files", zip).toString()
        val testId = java.util.UUID.randomUUID().toString()
        fun game(name: String) = LibraryGame(id = "$testId-$name", title = "$testId-$name", consoleId = "nes", filePath =
            android.net.Uri.parse(uri).buildUpon().fragment("NES/$name.nes").build().toString(),
            fileName = "$name.nes", pendingEntry = "NES/$name.nes")
        try {
            val games = listOf(game("first"), game("second"))
            assertEquals(2, app.container.libraryRepository.addLibraryGames(games).size)
            val first = requireNotNull(app.container.romImporter.prepareRom(game("first")))
            assertEquals("first", first.readText())
            val folder = requireNotNull(first.parentFile)
            assertEquals(setOf(first.name, ".ready"), folder.list()!!.toSet())
            assertEquals(first.name, File(folder, ".ready").readText())
            val second = requireNotNull(app.container.romImporter.prepareRom(game("second")))
            assertNotEquals(first.parentFile, second.parentFile)
            // The cache keeps one previous cartridge even on constrained TVs.
            assertEquals(first.canonicalFile, app.container.romImporter.prepareRom(game("first"))?.canonicalFile)
            assertEquals("second", second.readText())
            assertNull(app.container.romImporter.prepareRom(game("missing")))
            val nestedPath = "N64/Super Mario 64.zip!/Super Mario 64.z64"
            val n64 = LibraryGame(id = "$testId-n64", title = "Super Mario 64", consoleId = "n64",
                filePath = android.net.Uri.parse(uri).buildUpon().fragment(nestedPath).build().toString(),
                fileName = "Super Mario 64.z64", pendingEntry = nestedPath)
            assertEquals("nested n64", requireNotNull(app.container.romImporter.prepareRom(n64)).readText())
            assertTrue(zip.exists())
        } finally {
            app.container.libraryRepository.removeLibraryGame("$testId-first")
            app.container.libraryRepository.removeLibraryGame("$testId-second")
            zip.delete()
        }
    }
}
