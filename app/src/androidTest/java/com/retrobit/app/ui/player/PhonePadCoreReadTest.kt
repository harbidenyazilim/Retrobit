package com.retrobit.app.ui.player

import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.retrobit.app.RetrobitApplication
import com.swordfish.libretrodroid.GLRetroView
import com.swordfish.libretrodroid.GLRetroViewData
import com.swordfish.libretrodroid.LibretroDroid
import java.util.concurrent.CompletableFuture
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PhonePadCoreReadTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun gambatteReadsARemoteTapAndIgnoresATapClearedBeforeTheFrame() {
        val player = mutableStateOf<GLRetroView?>(null)
        val frames = AtomicInteger()
        val profile = androidx.test.platform.app.InstrumentationRegistry.getArguments().getString("profileFrames") == "true"
        val stamps = LongArray(720)
        compose.setContent {
            val lifecycle = LocalLifecycleOwner.current.lifecycle
            AndroidView(
                factory = { context ->
                    val cores = (context.applicationContext as RetrobitApplication).container.coreManager
                    val core = requireNotNull(cores.coreFor("gb", "input-probe.gb"))
                    check(cores.isAvailable(core))
                    val data = GLRetroViewData(context).apply {
                        coreFilePath = cores.coreFile(core).absolutePath
                        gameFileBytes = inputProbeCartridge()
                        rumbleEventsEnabled = false
                    }
                    GLRetroView(context, data).also {
                        lifecycle.addObserver(it)
                        player.value = it
                    }
                },
                modifier = Modifier.fillMaxSize()
            )
            player.value?.let { view ->
                DisposableEffect(view, lifecycle) {
                    onDispose {
                        if (lifecycle.currentState != Lifecycle.State.DESTROYED) {
                            lifecycle.removeObserver(view)
                            view.onPause()
                            view.onDestroy()
                        }
                    }
                }
                LaunchedEffect(view) {
                    view.getGLRetroEvents().collect { event ->
                        if (event is GLRetroView.GLRetroEvents.FrameRendered) {
                            val index = frames.get()
                            if (profile && index < stamps.size) stamps[index] = android.os.SystemClock.elapsedRealtimeNanos()
                            frames.incrementAndGet()
                        }
                    }
                }
            }
        }
        compose.waitUntil(12_000) { frames.get() >= 3 }
        val view = compose.runOnIdle { requireNotNull(player.value) }
        if (profile) {
            compose.waitUntil(30_000) { frames.get() >= stamps.size }
            val gaps = (61 until stamps.size).map { (stamps[it] - stamps[it - 1]) / 1000 }.sorted()
            val rate = gaps.size * 1e9 / (stamps.last() - stamps[60])
            android.util.Log.i("RetroPerf", "core_events_hz=$rate gap_us p50=${gaps[gaps.size/2]} p95=${gaps[gaps.size*95/100]} max=${gaps.last()}")
        }
        assertEquals(0x5a, ram(view, 2))
        assertEquals(0, ram(view, 0))

        view.sendKeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_BUTTON_A, 0)
        compose.waitUntil(5_000) { ram(view, 0) == 1 && ram(view, 1) == 1 }
        view.sendKeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_BUTTON_A, 0)
        compose.waitUntil(5_000) { ram(view, 1) == 0 }

        val queued = CompletableFuture<Int>()
        view.queueEvent {
            LibretroDroid.onKeyEvent(0, KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_BUTTON_A)
            LibretroDroid.onKeyEvent(0, CORE_REMOTE_KEY_RELEASE, KeyEvent.KEYCODE_BUTTON_A)
            queued.complete(frames.get())
        }
        val previousFrame = queued.get(3, TimeUnit.SECONDS)
        compose.waitUntil(5_000) { frames.get() >= previousFrame + 5 }
        val result = ram(view, 0)
        println("Game Boy ROM press count after held A and a same-frame A tap: $result")
        assertEquals(2, result)
        assertEquals(0, ram(view, 1))

        val resetQueued = CompletableFuture<Int>()
        view.queueEvent {
            LibretroDroid.onKeyEvent(0, KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_BUTTON_A)
            LibretroDroid.onKeyEvent(0, CORE_REMOTE_KEY_RELEASE, KeyEvent.KEYCODE_BUTTON_A)
            LibretroDroid.onKeyEvent(0, KeyEvent.ACTION_UP, KeyEvent.KEYCODE_BUTTON_A)
            resetQueued.complete(frames.get())
        }
        val resetFrame = resetQueued.get(3, TimeUnit.SECONDS)
        compose.waitUntil(5_000) { frames.get() >= resetFrame + 5 }
        assertEquals(2, ram(view, 0))

        // Measure the Java input queue through the actual core. This excludes the
        // physical transport and display, and includes the observation round trip.
        val samples = List(24) { i ->
            val start = android.os.SystemClock.elapsedRealtimeNanos()
            view.sendKeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_BUTTON_A, 0)
            compose.waitUntil(5_000) { ram(view, 0) == 3 + i }
            val micros = (android.os.SystemClock.elapsedRealtimeNanos()-start)/1000
            view.sendKeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_BUTTON_A, 0)
            compose.waitUntil(5_000) { ram(view, 1) == 0 }
            micros
        }.sorted()
        android.util.Log.i("RetroPerf", "core_key_us p50=${samples[11]} p95=${samples[22]}")

    }

    private fun ram(view: GLRetroView, address: Int): Int {
        val result = CompletableFuture<Int>()
        view.queueEvent {
            val value = view.serializeSRAM(useEmulationThread = false).getOrNull(address)
            result.complete(value?.toInt()?.and(0xff) ?: -1)
        }
        return result.get(2, TimeUnit.SECONDS)
    }
}

/** Original Game Boy test program. The CPU keeps the count in C and mirrors it to SRAM. */
internal fun inputProbeCartridge(): ByteArray = ByteArray(0x8000).apply {
    put(0x0100, 0x00, 0xc3, 0x50, 0x01) // Jump to the program after the header.
    "PAD INPUT TEST".encodeToByteArray().copyInto(this, 0x0134)
    put(0x0147, 0x03, 0x00, 0x02) // MBC1 with battery RAM, 32 KiB ROM, 8 KiB RAM.
    this[0x014d] = (0x0134..0x014c).fold(0) { sum, index -> sum - this[index].toUByte().toInt() - 1 }.toByte()
    put(0x0150,
        0x3e, 0x0a, 0xea, 0x00, 0x00, // Enable cartridge RAM.
        0x21, 0x00, 0xa0, 0xaf, 0x22, 0x22, 0x36, 0x5a, // Clear counter and set marker.
        0x3e, 0x10, 0xe0, 0x00, 0x01, 0x00, 0x00, // Select the button row and clear B/C.
        0xf0, 0x00, 0x2f, 0xe6, 0x01, 0xea, 0x01, 0xa0, // Store the active-high A bit.
        0xb8, 0x28, 0x05, 0x47, 0xb7, 0x28, 0x01, 0x0c, // Increment C on a rising edge.
        0x79, 0xea, 0x00, 0xa0, 0x18, 0xea // Mirror C to SRAM on every poll.
    )
}

private fun ByteArray.put(offset: Int, vararg bytes: Int) {
    bytes.forEachIndexed { index, value -> this[offset + index] = value.toByte() }
}
