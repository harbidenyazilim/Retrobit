package com.retrobit.app.ui.player

import android.content.Intent
import android.os.SystemClock
import android.util.Log
import androidx.test.core.app.ActivityScenario
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.retrobit.app.RetrobitApplication
import com.retrobit.app.data.LibraryGame
import com.retrobit.app.data.SettingsData
import com.retrobit.app.ui.screens.PhonePadLan
import com.retrobit.app.ui.screens.PhonePadLobby
import com.swordfish.libretrodroid.LibretroDroid
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean
import kotlin.math.ceil
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PhonePadPlayerLatencyTest {
    @Test
    fun signedPhonePadTapsReachGambatteThroughTheRealPlayer() {
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        val context = instrumentation.targetContext
        val useExternalPeer = InstrumentationRegistry.getArguments().getString("externalPhonePadPeer") == "true"
        // The test creates a cartridge entry and the core's SRAM only in the isolated QA app.
        assumeTrue(context.packageName.endsWith(".phonepadtouchqa"))
        val container = (context.applicationContext as RetrobitApplication).container
        val directory = File(context.filesDir, "phonepad-qa").apply { mkdirs() }
        val rom = File(directory, "input-probe-v2.gb")
        val cartridge = inputProbeCartridge()
        if (rom.exists()) check(rom.readBytes().contentEquals(cartridge)) else rom.writeBytes(cartridge)
        val game = LibraryGame("qa-phonepad-input-probe-v2", "Game Boy input probe v2", "gb",
            rom.absolutePath, fileName = rom.name)
        // MuMu exposes a permanent emulated pad. The cartridge reads only port 1.
        val ports = ControllerPorts()
        val hardware = android.view.InputDevice.getDeviceIds().toList()
            .mapNotNull { android.view.InputDevice.getDevice(it) }
            .filter { ports.isPadCached(it) }.take(3)
        val previous = runBlocking { container.settingsRepository.settings.first() }
        try {
            runBlocking {
                container.libraryRepository.loaded.first { it }
                if (container.libraryRepository.library.value.none { it.id == game.id }) {
                    check(container.libraryRepository.addLibraryGames(listOf(game)).any { it.id == game.id })
                }
                hardware.forEachIndexed { i, pad ->
                    container.settingsRepository.setGamepadDevicePlayer(pad.descriptor, i + 2)
                }
                container.settingsRepository.setStartupBehavior(SettingsData.STARTUP_FRESH)
                container.settingsRepository.setAutoSaveState(false)
            }
            val intent = Intent(context, RetroPlayerActivity::class.java)
                .putExtra(RetroPlayerActivity.EXTRA_LIBRARY_ID, game.id)
            val start = SystemClock.elapsedRealtime()
            ActivityScenario.launch<RetroPlayerActivity>(intent).use {
                Log.i("RetroPerf", "activity_ms=${SystemClock.elapsedRealtime()-start}")
                lateinit var code: String
                instrumentation.runOnMainSync {
                    PhonePadLobby.start()
                    code = checkNotNull(PhonePadLobby.code)
                }
                try {
                    if (useExternalPeer) verifyExternalTaps(context.cacheDir, code)
                    else measureLoopback(code)
                } finally {
                    instrumentation.runOnMainSync { PhonePadLobby.stop() }
                }
            }
        } finally {
            runBlocking {
                hardware.forEach { container.settingsRepository.setGamepadDevicePlayer(it.descriptor, null) }
                previous.gamepadDevicePlayers.forEach { (key, seat) ->
                    container.settingsRepository.setGamepadDevicePlayer(key, seat)
                }
                container.settingsRepository.setStartupBehavior(previous.startupBehavior)
                container.settingsRepository.setAutoSaveState(previous.autoSaveState)
            }
        }
    }

    private fun measureLoopback(code: String) {
        val ready = AtomicBoolean()
        val instrumentation = InstrumentationRegistry.getInstrumentation()
        PhonePadLan.Client(code, "127.0.0.1") { connected, layout ->
            ready.set(connected && layout.substringBefore('/') == "gb")
        }.use { client ->
            await("Game Boy layout acknowledgement", timeout = 25_000) { ready.get() }
            instrumentation.runOnMainSync { PhonePadLobby.showCode = false }
            awaitFreshCartridge()
            val samples = List(32) { index ->
                val start = SystemClock.elapsedRealtimeNanos()
                instrumentation.runOnMainSync {
                    client.key("A", true)
                    client.key("A", false)
                }
                await("the ROM sees tap ${index + 1}") { readSram()[0].toInt() == index + 1 }
                val received = SystemClock.elapsedRealtimeNanos()
                await("the ROM sees the release") { readSram()[1] == 0.toByte() }
                (received - start) / 1_000_000.0
            }.sorted()
            val p50 = samples[ceil(samples.size * 0.50).toInt() - 1]
            val p95 = samples[ceil(samples.size * 0.95).toInt() - 1]
            Log.i("PhonePadQa", "sender_to_sram_upper_bound_ms count=${samples.size} " +
                "p50=$p50 p95=$p95 max=${samples.last()}")
            assertEquals(32, readSram()[0].toInt())
        }
    }

    private fun verifyExternalTaps(cacheDir: File, code: String) {
        val token = File(cacheDir, "phonepad-test-session")
        val ready = File(cacheDir, "phonepad-test-peer-ready")
        val start = File(cacheDir, "phonepad-test-start")
        val done = File(cacheDir, "phonepad-test-peer-done")
        check(listOf(token, ready, start, done).none(File::exists)) {
            "Another external PhonePad test is still active"
        }
        try {
            token.writeText(code)
            // The peer signals only after the TV acknowledges the active Game Boy layout.
            await("external peer readiness", timeout = 45_000) { ready.exists() }
            awaitFreshCartridge()
            check(start.createNewFile())
            await("the ROM sees the external taps and release", timeout = 10_000) {
                val ram = readSram()
                ram[0].toInt() == 32 && ram[1] == 0.toByte()
            }
            await("the peer observes the final acknowledgement") { done.exists() }
            Log.i("PhonePadQa", "external_peer_rom_presses=32")
        } finally {
            token.delete()
            ready.delete()
            start.delete()
            done.delete()
        }
    }

    private fun awaitFreshCartridge() {
        await("the cartridge starts with a zero press count") {
            val ram = readSram()
            ram[2] == 0x5a.toByte() && ram[0] == 0.toByte() && ram[1] == 0.toByte()
        }
    }

    private fun readSram(): ByteArray {
        val bytes = LibretroDroid.serializeSRAM()
        assertTrue("The cartridge's SRAM must be available", bytes.size >= 3)
        return bytes
    }

    private fun await(label: String, timeout: Long = 5_000, condition: () -> Boolean) {
        val deadline = SystemClock.elapsedRealtime() + timeout
        while (SystemClock.elapsedRealtime() < deadline) {
            if (condition()) return
            SystemClock.sleep(2)
        }
        throw AssertionError("Timed out waiting for $label")
    }
}
