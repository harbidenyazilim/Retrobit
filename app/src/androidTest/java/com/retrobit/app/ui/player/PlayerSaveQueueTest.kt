package com.retrobit.app.ui.player

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.flow.first
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PlayerSaveQueueTest {
    @Test
    fun pendingSnapshotsSurviveControllerDisposalAndKeepTheirOrder() = runBlocking {
        val root = InstrumentationRegistry.getInstrumentation().targetContext.cacheDir
            .resolve("save-queue-" + java.util.UUID.randomUUID())
        assertTrue(root.mkdirs())
        try {
            val controller = PlayerController().apply {
                savesDir = root
                gameId = "queue-test"
            }
            val first = byteArrayOf(1, 2, 3)
            val last = byteArrayOf(4, 5, 6)
            assertTrue(controller.saveAutoStateNow(first))
            assertTrue(controller.saveAutoStateNow(last))
            controller.dispose()
            awaitPendingSaveWrites()
            assertArrayEquals(last, root.resolve("queue-test_auto.state").readBytes())
            assertArrayEquals(first, root.resolve("queue-test_auto.prev1.state").readBytes())
        } finally {
            root.deleteRecursively()
        }
    }
    @Test
    fun gamePauseWritesAutoStateAndSram() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        org.junit.Assume.assumeTrue(context.packageName.endsWith(".saveqa"))
        val container = (context.applicationContext as com.retrobit.app.RetrobitApplication).container
        val id = "saveqa-" + java.util.UUID.randomUUID()
        val rom = context.filesDir.resolve("$id.gb")
        rom.writeBytes(inputProbeCartridge())
        val game = com.retrobit.app.data.LibraryGame(id, "Save QA", "gb", rom.absolutePath, fileName = rom.name)
        runBlocking {
            kotlinx.coroutines.withTimeout(30_000) { container.libraryRepository.loaded.first { it } }
            check(container.libraryRepository.addLibraryGames(listOf(game)).any { it.id == id })
            container.settingsRepository.setStartupBehavior(com.retrobit.app.data.SettingsData.STARTUP_FRESH)
            container.settingsRepository.setAutoSaveState(true)
        }
        val intent = android.content.Intent(context, RetroPlayerActivity::class.java)
            .putExtra(RetroPlayerActivity.EXTRA_LIBRARY_ID, id)
        androidx.test.core.app.ActivityScenario.launch<RetroPlayerActivity>(intent).use { scenario ->
            val field = RetroPlayerActivity::class.java.getDeclaredField("controller").apply { isAccessible = true }
            val deadline = android.os.SystemClock.uptimeMillis() + 30_000
            var ready = false
            while (!ready && android.os.SystemClock.uptimeMillis() < deadline) {
                scenario.onActivity { activity ->
                    val controller = field.get(activity) as PlayerController
                    ready = controller.coreLoaded && controller.inputReady
                }
                if (!ready) android.os.SystemClock.sleep(100)
            }
            assertTrue("Game Boy core did not start", ready)
            scenario.moveToState(androidx.lifecycle.Lifecycle.State.CREATED)
            runBlocking { awaitPendingSaveWrites() }
            val saves = container.coreManager.savesDirectory
            assertTrue("Automatic state was not saved", saves.resolve("${id}_auto.state").length() > 0)
            assertTrue("SRAM was not saved", saves.resolve("$id.srm").length() > 0)
        }
    }

}
