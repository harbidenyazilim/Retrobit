package com.retrobit.app.ui.components

import android.view.InputDevice
import com.retrobit.app.ui.player.PadCapabilities
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class GamepadSessionTest {
    private val pad = GamepadSession.ConnectedDevice(11, "usb-pad",
        PadCapabilities(sources = InputDevice.SOURCE_GAMEPAD, buttonCount = 2))

    @Before
    @After
    fun reset() = GamepadSession.refreshDevices(emptyList())

    @Test
    fun classifiedDeviceEvidenceAllowsMaskedEventSources() {
        GamepadSession.noteConnectedDevice(0x3, pad.copy(capabilities = PadCapabilities(
            sources = 0x3, controllerNumber = 1, hasJoystickAxes = true)))
        assertTrue(GamepadSession.inputSeen)
    }

    @Test
    fun realInputRecoversMaskedDeviceAndSurvivesResumeScanWhileConnected() {
        val masked = pad.copy(capabilities = PadCapabilities(sources = 0x3, hasJoystickAxes = true))
        GamepadSession.noteConnectedDevice(InputDevice.SOURCE_JOYSTICK, masked)
        GamepadSession.noteConnectedDevice(InputDevice.SOURCE_KEYBOARD, masked)
        GamepadSession.refreshDevices(listOf(masked))
        assertTrue(GamepadSession.inputSeen)
        GamepadSession.refreshDevices(emptyList())
        assertFalse(GamepadSession.inputSeen)
        GamepadSession.refreshDevices(listOf(masked))
        assertFalse(GamepadSession.inputSeen)
    }

    @Test
    fun disconnectingMostRecentPadKeepsOtherConnectedInputEvidence() {
        val other = pad.copy(id = 22, descriptor = "bluetooth-pad")
        GamepadSession.noteConnectedDevice(InputDevice.SOURCE_GAMEPAD, pad)
        GamepadSession.noteConnectedDevice(InputDevice.SOURCE_GAMEPAD, other)
        GamepadSession.refreshDevices(listOf(pad))
        assertTrue(GamepadSession.inputSeen)
        GamepadSession.refreshDevices(emptyList())
        assertFalse(GamepadSession.inputSeen)
    }

    @Test
    fun resumeScanRejectsReusedDeviceIdEvenWithPadCapabilities() {
        GamepadSession.noteConnectedDevice(InputDevice.SOURCE_GAMEPAD, pad)
        GamepadSession.refreshDevices(listOf(pad.copy(descriptor = "different-device")))
        assertFalse(GamepadSession.inputSeen)
    }

    @Test
    fun changedDeviceCannotKeepVirtualOrKeyboardEvidence() {
        listOf(pad.capabilities.copy(isVirtual = true), PadCapabilities(
            sources = InputDevice.SOURCE_KEYBOARD, buttonCount = 32, isAlphabeticKeyboard = true)).forEach {
            GamepadSession.noteConnectedDevice(InputDevice.SOURCE_GAMEPAD, pad)
            GamepadSession.refreshDevices(listOf(pad.copy(capabilities = it)))
            assertFalse(GamepadSession.inputSeen)
        }
    }

    @Test
    fun miBoxRemoteAndInternalSearchNeverCreateConnectedPadEvidence() {
        val devices = listOf(
            pad.copy(capabilities = PadCapabilities(sources = InputDevice.SOURCE_JOYSTICK, buttonCount = 1)),
            pad.copy(capabilities = PadCapabilities(sources = InputDevice.SOURCE_GAMEPAD,
                controllerNumber = 1, buttonCount = 4, isExternal = false))
        )
        devices.forEach {
            GamepadSession.noteConnectedDevice(InputDevice.SOURCE_JOYSTICK, it)
            GamepadSession.refreshDevices(listOf(it))
            assertFalse(GamepadSession.inputSeen)
        }
    }

    @Test
    fun rawSourceAloneNegativeIdsAndVirtualDevicesNeverCount() {
        listOf(pad.copy(id = -1), pad.copy(capabilities = PadCapabilities()),
            pad.copy(capabilities = pad.capabilities.copy(isVirtual = true))).forEach {
            GamepadSession.noteConnectedDevice(InputDevice.SOURCE_GAMEPAD, it)
            assertFalse(GamepadSession.inputSeen)
        }
    }
}
