package com.retrobit.app.ui.screens

import android.content.Intent
import android.content.res.Resources
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.click
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.performTouchInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.core.app.ActivityScenario
import androidx.test.platform.app.InstrumentationRegistry
import com.retrobit.app.R
import com.retrobit.app.data.ConsoleCatalog
import com.retrobit.app.data.PhonePadConnectionMethod
import java.io.Closeable
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.SocketException
import java.net.SocketTimeoutException
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PhonePadWifiRecoveryTest {
    @get:Rule
    val compose = createEmptyComposeRule()

    private lateinit var activityResources: Resources

    @Test
    fun tvShowsWifiByDefaultAndKeepsTheStabilityNoteInBluetooth() {
        launchPhonePad("receiver", "tv").use {
            compose.onNodeWithText(text(R.string.pad_wifi_method)).assertIsSelected()
            compose.onNodeWithText(text(R.string.pad_host_steps)).assertExists()
            compose.onNodeWithText(text(R.string.pad_waiting_title)).assertDoesNotExist()
            compose.onNodeWithText(text(R.string.pad_bluetooth_method)).performClick()
            compose.onNodeWithText(text(R.string.pad_host_bluetooth)).assertExists()
            compose.onNodeWithText(text(R.string.pad_wifi_preferred)).assertExists()
        }
        launchPhonePad("receiver", "tv").use {
            compose.onNodeWithText(text(R.string.pad_wifi_method)).assertIsSelected()
        }
    }

    @Test
    fun senderLongPressToolsAndDoubleBack() =
        launchPhonePad("sender", "phone").use { scenario ->
            LocalPadHost().use { host ->
                host.reply = true
                enterPairingCode(host.code)
                compose.onNodeWithText(text(R.string.pad_lan_join)).performScrollTo().assertIsEnabled().performClick()
                awaitText("PSP")
                compose.onNodeWithText(text(R.string.pad_edit_layout)).performScrollTo().performTouchInput { longClick(center) }
                compose.onNodeWithText(text(R.string.pad_save_layout)).assertExists()
                compose.onNodeWithText(text(R.string.pad_cancel_layout)).performClick()
                compose.onNodeWithText(text(R.string.pad_haptic_on)).performScrollTo().performTouchInput { longClick(center) }
                awaitText(text(R.string.pad_haptic_off))
                compose.onNodeWithText(text(R.string.pad_haptic_off)).performTouchInput { longClick(center) }
                awaitText(text(R.string.pad_haptic_on))
                compose.onNodeWithText(text(R.string.pad_float_on)).performScrollTo().performTouchInput { longClick(center) }
                awaitText(text(R.string.pad_float_off))
                compose.onNodeWithText(text(R.string.pad_float_off)).performTouchInput { longClick(center) }
                awaitText(text(R.string.pad_float_on))
                val direction = compose.onNodeWithContentDescription(text(R.string.pad_direction_control))
                val before = host.directionReports
                direction.performTouchInput { down(Offset(center.x * 1.5f, center.y)) }
                val waitUntilReports = host.reports + 5
                compose.waitUntil(5_000) { host.reports >= waitUntilReports }
                assertEquals("Floating pad should start neutral", before, host.directionReports)
                direction.performTouchInput { moveTo(Offset(center.x * 1.9f, center.y)) }
                compose.waitUntil(5_000) { host.directionReports > before }
                direction.performTouchInput { up() }
                compose.onNodeWithContentDescription("ps_circle").performTouchInput { click(center) }
                compose.waitUntil(5_000) { host.confirmPresses > 0 && !host.confirmHeld }
                compose.onNodeWithText(text(R.string.pad_menu_controls)).performScrollTo().performTouchInput { longClick(center) }
                compose.onNodeWithText(text(R.string.pad_float_on)).assertDoesNotExist()
                val menuDirection = compose.onNodeWithContentDescription(text(R.string.pad_direction_control))
                val priorMenu = host.directionReports
                menuDirection.performTouchInput { down(Offset(center.x * 1.6f, center.y)) }
                compose.waitUntil(5_000) { host.directionReports > priorMenu }
                menuDirection.performTouchInput { up() }
                androidx.test.espresso.Espresso.pressBack()
                compose.onNodeWithText(text(R.string.pad_hold_hint)).assertExists()
                androidx.test.espresso.Espresso.pressBackUnconditionally()
                compose.waitUntil(3_000) { scenario.state == androidx.lifecycle.Lifecycle.State.DESTROYED }
            }
        }

    @Test
    fun senderKeepsATapAndTheLatestAxesDuringABurst() {
        LocalPadHost().use { host ->
            host.reply = true
            PhonePadLan.Client(host.code, "127.0.0.1") { _, _ -> }.use { client ->
                compose.waitUntil(5_000) { host.reports > 0 }
                compose.runOnIdle {
                    client.key("A", true)
                    repeat(4_096) { index ->
                        client.axis(0, (index % 127) / 127f, -0.2f)
                    }
                    client.key("A", false)
                    client.axis(0, 0.75f, -0.5f)
                }
                compose.waitUntil(5_000) { host.confirmPresses > 0 && !host.confirmHeld && host.leftX == 95 }
                assertEquals(1, host.confirmPresses)
                assertEquals(-63, host.leftY)
            }
        }
    }

    @Test
    fun keepsConsoleLayoutAcrossDisconnectAndAllowsReturningToPairing() =
        launchPhonePad("sender", "phone").use {
        LocalPadHost().use { host ->
            val join = text(R.string.pad_lan_join)
            val reconnecting = text(R.string.pad_lan_reconnecting)
            enterPairingCode(host.code)
            compose.onNodeWithText(join).performScrollTo().assertIsEnabled().performClick()
            awaitText(text(R.string.pad_lan_search))

            host.reply = true
            awaitText("PSP")
            compose.onNodeWithContentDescription("ps_circle").performTouchInput { click(center) }
            compose.waitUntil(5_000) { host.confirmPresses == 1 && !host.confirmHeld }
            host.reply = false
            awaitText(reconnecting)
            compose.onNodeWithText("PSP").assertExists()
            val cross = compose.onNodeWithContentDescription("ps_cross").fetchSemanticsNode().boundsInRoot.center
            compose.onRoot().performTouchInput { down(cross) }
            host.reply = true
            awaitText(reconnecting, present = false)
            compose.onNodeWithText("PSP").assertExists()
            val circle = compose.onNodeWithContentDescription("ps_circle").fetchSemanticsNode().boundsInRoot.center
            compose.onRoot().performTouchInput {
                moveTo(circle)
                up()
            }
            val nextReports = host.reports + 8
            compose.waitUntil(5_000) { host.reports >= nextReports }
            assertEquals(1, host.confirmPresses)
            compose.onNodeWithContentDescription("ps_circle").performTouchInput { click(center) }
            compose.waitUntil(5_000) { host.confirmPresses == 2 && !host.confirmHeld }

            host.reply = false
            awaitText(reconnecting)
            compose.onNodeWithText(text(R.string.pad_lan_pair_again)).performClick()
            awaitText(text(R.string.pad_lan_code))
            compose.onNodeWithText("PSP").assertDoesNotExist()
        }
    }

    private fun launchPhonePad(role: String, layout: String): ActivityScenario<PhonePadActivity> {
        val intent = Intent(
            InstrumentationRegistry.getInstrumentation().targetContext, PhonePadActivity::class.java,
        ).putExtra("role", role).putExtra("layout_mode", layout)
        if (role == "sender") intent.putExtra("method", PhonePadConnectionMethod.WIFI.storedValue)
        return ActivityScenario.launch<PhonePadActivity>(intent).also { scenario ->
            scenario.onActivity { activityResources = it.resources }
        }
    }

    private fun text(id: Int) = activityResources.getString(id)

    private fun enterPairingCode(value: String) {
        val enterCode = text(R.string.pad_lan_enter_code)
        awaitText(enterCode)
        compose.onNodeWithText(text(R.string.pad_wifi_method)).assertIsSelected()
        if (compose.onAllNodes(hasSetTextAction()).fetchSemanticsNodes().isEmpty()) {
            compose.onNodeWithText(enterCode).performScrollTo().performClick()
        }
        val field = hasText(text(R.string.pad_lan_code)) and hasSetTextAction()
        compose.waitUntil(5_000) {
            compose.onAllNodes(field).fetchSemanticsNodes().size == 1
        }
        compose.onNode(field).performScrollTo().performTextReplacement(value)
    }

    private fun awaitText(label: String, present: Boolean = true) {
        compose.waitUntil(12_000) {
            compose.onAllNodesWithText(label).fetchSemanticsNodes().isNotEmpty() == present
        }
    }

    private class LocalPadHost : Closeable {
        private val key = ByteArray(16) { it.toByte() }
        val code = key.joinToString("") { "%02x".format(it) }
        @Volatile var reply = false
        @Volatile var reports = 0
            private set
        @Volatile var confirmPresses = 0
            private set
        @Volatile var confirmHeld = false
            private set
        @Volatile var leftX = 0
            private set
        @Volatile var leftY = 0
            private set
        @Volatile var directionReports = 0
            private set
        private val layout = ByteArray(7).apply {
            this[0] = (ConsoleCatalog.consoles.indexOfFirst { it.id == "psp" } + 1).toByte()
        }
        private val socket = DatagramSocket(39376).apply { soTimeout = 40 }
        private val worker = Thread(::respond).apply { start() }

        private fun respond() {
            val datagram = DatagramPacket(ByteArray(PadDatagram.SIZE + 1), PadDatagram.SIZE + 1)
            while (!socket.isClosed) {
                try {
                    datagram.length = datagram.data.size
                    socket.receive(datagram)
                    if (!reply) continue
                    val frame = PadDatagram.decode(key, datagram.data.copyOf(datagram.length)) ?: continue
                    if (frame.kind != PadDatagram.INPUT) continue
                    val pressed = frame.report[0].toInt() and 1 != 0
                    if (frame.report[2].toInt() != 8) directionReports++
                    if (pressed && !confirmHeld) confirmPresses++
                    confirmHeld = pressed
                    leftY = frame.report[4].toInt()
                    leftX = frame.report[3].toInt()
                    reports++
                    val ack = PadDatagram.encode(key, frame.copy(kind = PadDatagram.ACK, report = layout))
                    socket.send(DatagramPacket(ack, ack.size, datagram.socketAddress))
                } catch (_: SocketTimeoutException) {
                } catch (failure: SocketException) {
                    if (!socket.isClosed) throw failure
                }
            }
        }

        override fun close() {
            socket.close()
            worker.join()
        }
    }
}
