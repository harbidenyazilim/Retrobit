package com.retrobit.app.ui.screens

import androidx.activity.ComponentActivity
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.retrobit.app.R
import com.retrobit.app.ui.theme.RetrobitTheme
import java.util.concurrent.atomic.AtomicBoolean
import org.junit.Assert.assertEquals
import org.junit.Assume.assumeNotNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@OptIn(ExperimentalTestApi::class)
@RunWith(AndroidJUnit4::class)
class PhonePadTvQrTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    @Test
    fun tvRendersDirectPairingCodeAndAcceptsLanClient() {
        val address = PhonePadQr.localAddress(compose.activity)
        InstrumentationRegistry.getArguments().getString("expectedTvAddress")?.let {
            assertEquals(it, address)
        }
        assumeNotNull(address)
        val qrLabel = compose.activity.getString(R.string.pad_lan_qr_scan)
        compose.setContent { RetrobitTheme { PhonePadPairingDialog() } }
        compose.runOnIdle { PhonePadLobby.start() }
        try {
            val direct = readPairingQr(qrLabel)
            assertEquals(address, direct.address)
            val paired = AtomicBoolean()
            PhonePadLan.Client(direct.code, requireNotNull(direct.address)) { connected, _ ->
                paired.set(connected)
            }.use {
                compose.waitUntil(8_000) { paired.get() }
            }
        } finally {
            compose.runOnIdle { PhonePadLobby.stop() }
        }
    }

    @Test
    fun shortCodeDiscoversHostOnLocalNetwork() {
        val connected = AtomicBoolean()
        val shortCode = PhonePadShortCode.generate(java.security.SecureRandom())
        PhonePadLan.Host(PhonePadLan.newCode(), shortCode).use {
            PhonePadLan.Client(shortCode, "", discoveryFallback = true) { ready, _ ->
                connected.set(ready)
            }.use {
                compose.waitUntil(10_000) { connected.get() }
            }
        }
    }

    @Test
    fun shortCodeConnectsAndPhoneButtonsCloseTheDialog() {
        val connected = AtomicBoolean()
        val escaped = mutableListOf<android.view.KeyEvent>()
        val remote = RemotePadInput(key = { escaped.add(it) })
        compose.setContent { RetrobitTheme { PhonePadPairingDialog() } }
        compose.runOnIdle { PhonePadLobby.start() }
        try {
            val shortCode = requireNotNull(PhonePadLobby.shortCode)
            PhonePadLan.Client(shortCode, "127.0.0.1") { ready, _ -> connected.set(ready) }.use {
                compose.waitUntil(8_000) { connected.get() }
                compose.runOnIdle {
                    val now = android.os.SystemClock.uptimeMillis()
                    remote.update(0, PhonePadReport.encode(setOf("B"), ByteArray(4)), now)
                    remote.update(0, PhonePadReport.encode(emptySet(), ByteArray(4)), now + 16)
                }
                compose.waitUntil(3_000) { !PhonePadLobby.showCode }
                assertEquals(0, escaped.size)
                org.junit.Assert.assertNotNull(PhonePadLobby.code)
                compose.runOnIdle { PhonePadLobby.start() }
                compose.waitForIdle()
                compose.runOnIdle {
                    val now = android.os.SystemClock.uptimeMillis()
                    remote.update(0, PhonePadReport.encode(setOf("A"), ByteArray(4)), now)
                    remote.update(0, PhonePadReport.encode(emptySet(), ByteArray(4)), now + 16)
                }
                compose.waitUntil(3_000) { !PhonePadLobby.showCode }
                assertEquals(0, escaped.size)
            }
        } finally {
            compose.runOnIdle { PhonePadLobby.stop() }
        }
    }

    private fun readPairingQr(label: String): PhonePadQr.Ticket {
        val bitmap = compose.onNodeWithContentDescription(label).captureToImage().asAndroidBitmap()
        return try {
            requireNotNull(PhonePadQr.read(bitmap)) { "The pairing QR could not be decoded" }
        } finally {
            bitmap.recycle()
        }
    }
}
