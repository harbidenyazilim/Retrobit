package com.retrobit.app.ui.player

import android.content.Intent
import android.graphics.Bitmap
import android.os.SystemClock
import android.util.Log
import androidx.test.platform.app.InstrumentationRegistry
import com.retrobit.app.RetrobitApplication
import com.retrobit.app.data.LibraryGame
import com.retrobit.app.data.SettingsData
import com.retrobit.app.data.external.CloudRomPayload
import com.retrobit.app.data.external.CustomCatalogSource
import com.retrobit.app.data.external.OpenCatalogBios
import java.io.File
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assume.assumeTrue
import org.junit.Test

/** Opt-in real catalog check, isolated from the user's installation. */
class CatalogDeviceTest {
    @Test fun launchFromFeed() {
        val args = InstrumentationRegistry.getArguments()
        val runner = InstrumentationRegistry.getInstrumentation()
        val app = runner.targetContext.applicationContext as RetrobitApplication
        val platform = args.getString("platform")
        assumeTrue(app.packageName == "com.retrobit.testlab" && platform != null)
        val source = CustomCatalogSource("https://retrobit-rom.pages.dev/api/feed")
        val data = app.container
        val console = if (platform == "NeoGeo") "neogeo" else "genesis"
        val game = runBlocking {
            data.libraryRepository.loaded.first { it }
            data.settingsRepository.apply {
                setOnboardingDone(true)
                setIntroShown(true)
                setStartupBehavior(SettingsData.STARTUP_FRESH)
                setAutoSaveState(false)
                setDefaultShader(args.getString("shader") ?: SettingsData.SHADER_CRT)
            }
            val start = SystemClock.elapsedRealtime()
            val page = data.externalDownloadImporter.fetchCatalog(source, false, console,
                q = args.getString("query") ?: if (console == "neogeo") "Puzzle Bobble" else "Sonic The Hedgehog",
                limit = 30)
            val item = page.items.first { it.platform == platform && !it.title.contains("Knuckles") }
            val payload = CloudRomPayload(item.toPackItem(), source.url,
                page.bios.filter { it.console == console }.map(OpenCatalogBios::toPackItem))
            val id = "lab_" + item.id.hashCode().toUInt().toString(16)
            val row = LibraryGame(id, item.title, console, "cloud://$console/$id",
                fileName = item.filename, coverUrl = item.boxart,
                pendingEntry = data.externalDownloadImporter.encodeCloudPayload(payload))
            data.libraryRepository.addLibraryGames(listOf(row))
            val saved = data.libraryRepository.library.value.first { it.id == id }
            Log.i("RetroLab", "feed_ms=${SystemClock.elapsedRealtime()-start} game=${item.filename}")
            if (args.getString("uncached") == "true") {
                val probe = saved.copy(id = "probe_" + SystemClock.elapsedRealtime())
                data.externalDownloadImporter.prepareCloudRom(probe, false)
                Log.i("RetroLab", "uncached_ms=${SystemClock.elapsedRealtime()-start}")
            }
            val file = data.externalDownloadImporter.prepareCloudRom(saved, false)
            Log.i("RetroLab", "prepared_ms=${SystemClock.elapsedRealtime()-start} file=${file.name}")
            saved
        }
        val start = SystemClock.elapsedRealtime()
        val activity = runner.startActivitySync(Intent(app, RetroPlayerActivity::class.java)
            .putExtra(RetroPlayerActivity.EXTRA_LIBRARY_ID, game.id).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        Log.i("RetroLab", "activity_ms=${SystemClock.elapsedRealtime()-start}")
        val prefix = args.getString("label") ?: "lab"
        require(prefix.matches(Regex("[a-zA-Z0-9_-]+")))
        var picture = false
        for (at in listOf(1500L, 5000L, 10000L, 15000L, 21000L)) {
            SystemClock.sleep((at - (SystemClock.elapsedRealtime() - start)).coerceAtLeast(0))
            val image = checkNotNull(runner.uiAutomation.takeScreenshot())
            // Ignore the launcher, boot artwork and black transitions between screens.
            if (at >= 10000 && (console != "neogeo" || at >= 15000)) {
                var bright = 0
                for (y in image.height / 5 until image.height * 4 / 5 step 12) {
                    for (x in image.width / 3 until image.width * 2 / 3 step 12) {
                        val c = image.getPixel(x, y)
                        if (maxOf(c ushr 16 and 255, c ushr 8 and 255, c and 255) > 110) bright++
                    }
                }
                Log.i("RetroLab", "at=$at bright=$bright")
                if (bright > 35) picture = true
            }
            val path = File(app.filesDir, "$prefix-$at.png")
            path.outputStream().use { image.compress(Bitmap.CompressFormat.PNG, 95, it) }
            image.recycle()
            Log.i("RetroLab", "captured=${path.name}")
        }
        check(picture) { "No visible picture in late frames" }
        if (args.getString("speed") == "true") {
            val pad = android.view.InputDevice.SOURCE_GAMEPAD
            fun button(key: Int, action: Int) = runner.runOnMainSync {
                val now = SystemClock.uptimeMillis()
                activity.dispatchKeyEvent(android.view.KeyEvent(now, now, action, key, 0, 0, 13, 0, 0, pad))
            }
            val field = RetroPlayerActivity::class.java.getDeclaredField("controller").apply { isAccessible = true }
            val controller = field.get(activity) as PlayerController
            button(android.view.KeyEvent.KEYCODE_BUTTON_L1, 0)
            button(android.view.KeyEvent.KEYCODE_BUTTON_R1, 0)
            SystemClock.sleep(750)
            check(controller.fastForwardSpeed == 1)
            SystemClock.sleep(600)
            check(controller.fastForwardSpeed > 1) { "Speed hold inactive" }
            button(android.view.KeyEvent.KEYCODE_BUTTON_R1, 1)
            button(android.view.KeyEvent.KEYCODE_BUTTON_L1, 1)
        }
        SystemClock.sleep(args.getString("wait")?.toLongOrNull() ?: 1000L)
        runner.runOnMainSync { activity.finish() }
    }
}
