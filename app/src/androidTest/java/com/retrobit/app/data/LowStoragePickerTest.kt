package com.retrobit.app.data

import android.app.Activity
import android.content.Intent
import android.provider.DocumentsContract
import android.view.accessibility.AccessibilityNodeInfo
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.retrobit.app.RetrobitApplication
import java.util.concurrent.atomic.AtomicReference
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.flow.first
import org.junit.Assert.*
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Exercises a real SAF grant and the user's existing archive on MuMu. */
@RunWith(AndroidJUnit4::class)
class LowStoragePickerTest {
    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    @Test fun previouslyIndexedGameOpensAfterProcessRestart() = runBlocking {
        assumeTrue(InstrumentationRegistry.getArguments().getString("realArchiveTest") == "true")
        val app = compose.activity.application as RetrobitApplication
        app.container.libraryRepository.loaded.first { it }
        val game = app.container.libraryRepository.library.value.firstOrNull {
            it.filePath.contains("com.alphainventor.filemanager.fileprovider") &&
                it.pendingEntry?.endsWith(".nes", ignoreCase = true) == true
        }
        assertNotNull("The preceding Files+ import is required", game)
        val prepared = app.container.romImporter.prepareRom(requireNotNull(game))
        assertTrue("Persisted URI could not be reopened", prepared?.isFile == true && prepared.length() > 0)
    }

    @Test fun importsAndOpensFromRealDownloadsDocument() = runBlocking {
        assumeTrue(InstrumentationRegistry.getArguments().getString("realArchiveTest") == "true")
        val result = AtomicReference<androidx.activity.result.ActivityResult>()
        val provider = InstrumentationRegistry.getArguments().getString("pickerPackage")
        compose.runOnIdle {
            val launcher = compose.activity.activityResultRegistry.register(
                "real-zip", ActivityResultContracts.StartActivityForResult()
            ) { result.set(it) }
            val initial = DocumentsContract.buildDocumentUri("com.android.externalstorage.documents", "primary:Download")
            val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                .setType("application/zip").putExtra(DocumentsContract.EXTRA_INITIAL_URI, initial)
            if (provider != null) intent.setPackage(provider)
            launcher.launch(intent)
        }
        val ui = InstrumentationRegistry.getInstrumentation().uiAutomation
        fun clickByText(label: String): Boolean {
            val root = ui.rootInActiveWindow ?: return false
            val node = root.findAccessibilityNodeInfosByText(label)
                .firstOrNull { it.text?.toString()?.equals(label, ignoreCase = true) == true } ?: return false
            var clickable: AccessibilityNodeInfo? = node
            while (clickable != null && !clickable.isClickable) clickable = clickable.parent
            return clickable?.performAction(AccessibilityNodeInfo.ACTION_CLICK) == true
        }
        if (provider != null) {
            var opened = false
            repeat(30) { if (!opened) { opened = clickByText("İndirilenler"); Thread.sleep(250) } }
            assertTrue("Files+ downloads folder could not be opened", opened)
        }
        var selected = false
        repeat(40) {
            if (!selected) {
                val root = ui.rootInActiveWindow
                val node = root?.findAccessibilityNodeInfosByText("yeni_roms.zip")
                    ?.firstOrNull { it.text?.toString()?.equals("yeni_roms.zip", ignoreCase = true) == true }
                if (node != null) {
                    var clickable: AccessibilityNodeInfo? = node
                    while (clickable != null && !clickable.isClickable) clickable = clickable.parent
                    selected = clickable?.performAction(AccessibilityNodeInfo.ACTION_CLICK) == true
                } else {
                    fun scroll(n: AccessibilityNodeInfo?): Boolean {
                        if (n == null) return false
                        if (n.isScrollable && n.performAction(AccessibilityNodeInfo.ACTION_SCROLL_FORWARD)) return true
                        for (i in 0 until n.childCount) if (scroll(n.getChild(i))) return true
                        return false
                    }
                    scroll(root)
                }
                Thread.sleep(250)
            }
        }
        assertTrue("Downloads picker did not expose yeni_roms.zip", selected)
        if (provider != null) {
            var confirmed = false
            repeat(20) { if (!confirmed) { confirmed = clickByText("Seç"); Thread.sleep(250) } }
        }
        repeat(40) { if (result.get() == null) Thread.sleep(250) }
        val picked = requireNotNull(result.get())
        assertEquals(Activity.RESULT_OK, picked.resultCode)
        val uri = requireNotNull(picked.data?.data)
        println("picker scheme=${uri.scheme} authority=${uri.authority} flags=${picked.data?.flags}")
        val app = compose.activity.application as RetrobitApplication
        app.contentResolver.openFileDescriptor(uri, "r")?.use { descriptor ->
            val path = java.io.File("/proc/self/fd/${descriptor.fd}")
            try {
                java.util.zip.ZipFile(path).use { println("direct ZipFile entries=${it.size()}") }
            } catch (error: Exception) {
                println("direct ZipFile failure ${error.javaClass.name}: ${error.message}")
            }
        }
        val imported = app.container.romImporter.importCollection(uri, lowStorage = true)
        assertTrue("Import failed: $imported, uri=$uri", imported.imported > 1)
        val indexed = app.container.libraryRepository.library.value.firstOrNull {
            it.filePath.startsWith(uri.toString()) && it.pendingEntry?.endsWith(".nes", ignoreCase = true) == true
        }
        assertNotNull("No indexed NES game", indexed)
        val prepared = app.container.romImporter.prepareRom(requireNotNull(indexed))
        assertTrue("Indexed game did not extract", prepared?.isFile == true && prepared.length() > 0)
        val n64 = app.container.libraryRepository.library.value.firstOrNull {
            it.filePath.startsWith(uri.toString()) && it.consoleId == "n64" && it.pendingEntry?.contains("!/") == true
        }
        assertNotNull("Nested N64 game was not indexed", n64)
        val preparedN64 = app.container.romImporter.prepareRom(requireNotNull(n64))
        assertTrue("Nested N64 game did not extract", preparedN64?.isFile == true && preparedN64.length() > 0)
    }
}
