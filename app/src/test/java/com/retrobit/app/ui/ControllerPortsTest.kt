package com.retrobit.app.ui

import android.view.InputDevice
import com.retrobit.app.ui.player.ControllerPorts
import com.retrobit.app.ui.player.ControllerMotionSources
import com.retrobit.app.ui.player.PadCapabilities
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ControllerPortsTest {
    private fun seat(ports: ControllerPorts, id: Int): Int = requireNotNull(ports.add(id, null))

    @Test
    fun assignsSeparatePlayersAndKeepsRemainingSeatOnDisconnect() {
        val ports = ControllerPorts()
        assertEquals(0, seat(ports, 11))
        assertEquals(1, seat(ports, 22))
        assertEquals(2, ports.padCount)
        assertEquals(0, ports.release(11))
        assertEquals(1, ports.release(22))
    }

    @Test
    fun reconnectUsesFreeSeatWithoutCompactingOtherPlayers() {
        val ports = ControllerPorts()
        seat(ports, 11)
        seat(ports, 22)
        ports.release(11)
        assertEquals(0, seat(ports, 33))
        assertEquals(1, ports.release(22))
        assertEquals(0, ports.release(33))
    }

    @Test
    fun rotatesPlayersWithoutLosingDevices() {
        val ports = ControllerPorts()
        seat(ports, 11)
        seat(ports, 22)
        assertTrue(ports.rotate())
        assertEquals(1, ports.release(11))
        assertEquals(0, ports.release(22))
    }

    @Test
    fun rotationLeavesAnInactivePhoneInItsReservedSeat() {
        val ports = ControllerPorts()
        seat(ports, 11)
        seat(ports, -1000)
        seat(ports, -1001)
        assertTrue(ports.rotate { it != -1000 })
        assertEquals(mapOf(11 to 2, -1000 to 1, -1001 to 0), ports.assignments())
        assertFalse(ports.rotate { it == -1001 })
    }

    @Test
    fun rotationPreservesGapsInUsedSeats() {
        val ports = ControllerPorts()
        seat(ports, 11)
        seat(ports, 22)
        seat(ports, 33)
        ports.release(22)
        assertTrue(ports.rotate())
        assertEquals(2, ports.release(11))
        assertEquals(0, ports.release(33))
    }

    @Test
    fun recognizesStandardGamepadAndJoystickSources() {
        assertTrue(ControllerPorts.hasPadCapabilities(InputDevice.SOURCE_GAMEPAD, 0, true))
        assertTrue(ControllerPorts.hasPadCapabilities(InputDevice.SOURCE_JOYSTICK, 0, true))
    }

    @Test
    fun recognizesControllerWhenSourcesAreMaskedPerApp() {
        assertTrue(ControllerPorts.hasPadCapabilities(0x3, 1, true))
    }

    @Test
    fun maskedSourcesNeedBothControllerNumberAndJoystickAxes() {
        assertFalse(ControllerPorts.hasPadCapabilities(InputDevice.SOURCE_KEYBOARD, 0, true))
        assertFalse(ControllerPorts.hasPadCapabilities(InputDevice.SOURCE_DPAD, 1, false))
        assertFalse(ControllerPorts.hasPadCapabilities(InputDevice.SOURCE_MOUSE, 0, false))
    }

    @Test
    fun advertisedSourcesNeedGamingAxesOrButtons() {
        listOf(InputDevice.SOURCE_GAMEPAD, InputDevice.SOURCE_JOYSTICK,
            InputDevice.SOURCE_GAMEPAD or InputDevice.SOURCE_KEYBOARD).forEach {
            assertFalse(ControllerPorts.isPad(PadCapabilities(sources = it)))
            assertTrue(ControllerPorts.isPad(PadCapabilities(sources = it, hasJoystickAxes = true)))
            assertTrue(ControllerPorts.isPad(PadCapabilities(sources = it, buttonCount = 2)))
        }
    }

    @Test
    fun miBoxRemoteVolumeAxisDoesNotCountAsGameplayEvidence() {
        val remote = PadCapabilities(sources = InputDevice.SOURCE_KEYBOARD or
            InputDevice.SOURCE_DPAD or InputDevice.SOURCE_JOYSTICK, buttonCount = 1)
        assertFalse(ControllerPorts.isPad(remote))
        assertFalse(ControllerPorts.hasPadInputEvidence(InputDevice.SOURCE_JOYSTICK, remote))
    }

    @Test
    fun latencyEligibilityAcceptsPhysicalPadsButRejectsVirtualKeyboardAndTouchSources() {
        val pad = PadCapabilities(sources = InputDevice.SOURCE_GAMEPAD, hasJoystickAxes = true)
        assertTrue(ControllerPorts.hasPadInputEvidence(InputDevice.SOURCE_KEYBOARD, pad))
        assertTrue(ControllerPorts.hasPadInputEvidence(InputDevice.SOURCE_GAMEPAD, pad))
        assertFalse(ControllerPorts.hasPadInputEvidence(InputDevice.SOURCE_GAMEPAD,
            pad.copy(isVirtual = true)))
        assertFalse(ControllerPorts.hasPadInputEvidence(InputDevice.SOURCE_KEYBOARD,
            PadCapabilities(sources = InputDevice.SOURCE_KEYBOARD, isAlphabeticKeyboard = true)))
        assertFalse(ControllerPorts.hasPadInputEvidence(InputDevice.SOURCE_TOUCHSCREEN,
            PadCapabilities(sources = InputDevice.SOURCE_TOUCHSCREEN)))
    }

    @Test
    fun numberedVendorButtonsOfTvRemotesAreNotPadButtonEvidence() {
        val numbered = android.view.KeyEvent.KEYCODE_BUTTON_1..android.view.KeyEvent.KEYCODE_BUTTON_16
        assertFalse(ControllerPorts.padButtons.any { it in numbered })
        assertTrue(android.view.KeyEvent.KEYCODE_BUTTON_A in ControllerPorts.padButtons)
    }

    @Test
    fun internalVirtualSearchCannotClaimPlayerOneDespiteAdvertisedButtons() {
        val phantom = PadCapabilities(sources = InputDevice.SOURCE_KEYBOARD or
            InputDevice.SOURCE_DPAD or InputDevice.SOURCE_GAMEPAD,
            controllerNumber = 1, buttonCount = 4, isExternal = false)
        assertFalse(ControllerPorts.isPad(phantom))
        assertFalse(ControllerPorts.hasPadInputEvidence(InputDevice.SOURCE_GAMEPAD, phantom))
    }

    @Test
    fun builtInAnalogHandheldControllerRemainsUsable() {
        assertTrue(ControllerPorts.isPad(PadCapabilities(sources = InputDevice.SOURCE_GAMEPAD,
            hasJoystickAxes = true, isExternal = false)))
    }

    @Test
    fun eightBitDoCompositeStylusSourceDoesNotHideRealGamingAxes() {
        val pad = PadCapabilities(sources = InputDevice.SOURCE_KEYBOARD or InputDevice.SOURCE_GAMEPAD or
            InputDevice.SOURCE_STYLUS or InputDevice.SOURCE_JOYSTICK,
            controllerNumber = 2, hasJoystickAxes = true)
        assertTrue(ControllerPorts.isPad(pad))
        assertTrue(ControllerPorts.isJoystickMotion(InputDevice.SOURCE_JOYSTICK, pad))
    }

    @Test
    fun controllerNumberAloneCannotRecoverAnAdvertisedPhantom() {
        val phantom = PadCapabilities(sources = InputDevice.SOURCE_GAMEPAD, controllerNumber = 1)
        assertFalse(ControllerPorts.isPad(phantom))
        assertFalse(ControllerPorts.hasPadInputEvidence(InputDevice.SOURCE_GAMEPAD, phantom))
    }

    @Test
    fun nonGamingDevicesDoNotTakeRealControllersFirstTwoSeats() {
        val candidates = listOf(
            7 to PadCapabilities(sources = InputDevice.SOURCE_GAMEPAD, controllerNumber = 1,
                buttonCount = 4, isExternal = false),
            8 to PadCapabilities(sources = InputDevice.SOURCE_JOYSTICK, buttonCount = 1),
            11 to PadCapabilities(sources = InputDevice.SOURCE_GAMEPAD, controllerNumber = 2,
                hasJoystickAxes = true),
            12 to PadCapabilities(sources = InputDevice.SOURCE_GAMEPAD, controllerNumber = 3,
                hasJoystickAxes = true)
        )
        val ports = ControllerPorts()
        ports.seedSeats(candidates.filter { ControllerPorts.isPad(it.second) }.map { it.first to null })
        assertEquals(mapOf(11 to 0, 12 to 1), ports.assignments())
    }

    @Test
    fun digitalOnlyUsbBluetoothAndPhoneHidPadsUseButtonCapabilities() {
        listOf(0, 0x3, InputDevice.SOURCE_KEYBOARD, InputDevice.SOURCE_DPAD).forEach {
            assertTrue(ControllerPorts.isPad(PadCapabilities(sources = it, buttonCount = 2)))
        }
        assertFalse(ControllerPorts.isPad(PadCapabilities(sources = InputDevice.SOURCE_KEYBOARD, buttonCount = 1)))
    }

    @Test
    fun remotesMiceAndStandaloneBuiltInAxesAreNotPads() {
        listOf(InputDevice.SOURCE_DPAD, InputDevice.SOURCE_KEYBOARD, InputDevice.SOURCE_MOUSE,
            InputDevice.SOURCE_TOUCHSCREEN, InputDevice.SOURCE_CLASS_JOYSTICK, 0x3).forEach {
            assertFalse(ControllerPorts.isPad(PadCapabilities(sources = it, hasJoystickAxes = true)))
        }
        assertFalse(ControllerPorts.isPad(PadCapabilities(controllerNumber = 1)))
        assertFalse(ControllerPorts.isPad(PadCapabilities(sources = InputDevice.SOURCE_MOUSE, buttonCount = 16)))
        assertFalse(ControllerPorts.isPad(PadCapabilities(sources = InputDevice.SOURCE_TOUCHSCREEN, buttonCount = 16)))
    }

    @Test
    fun virtualPhantomIsRejectedRegardlessOfCapabilities() {
        assertFalse(ControllerPorts.isPad(PadCapabilities(sources = InputDevice.SOURCE_GAMEPAD,
            controllerNumber = 1, hasJoystickAxes = true, buttonCount = 16, isVirtual = true)))
        assertFalse(ControllerPorts.hasPadInputEvidence(InputDevice.SOURCE_JOYSTICK,
            PadCapabilities(controllerNumber = 1, hasJoystickAxes = true, isVirtual = true)))
    }

    @Test
    fun alphabeticKeyboardKeyMapCannotMasqueradeAsDigitalPad() {
        assertFalse(ControllerPorts.isPad(PadCapabilities(sources = InputDevice.SOURCE_KEYBOARD,
            buttonCount = 32, isAlphabeticKeyboard = true)))
        assertFalse(ControllerPorts.isPad(PadCapabilities(sources = InputDevice.SOURCE_GAMEPAD,
            buttonCount = 32, isAlphabeticKeyboard = true)))
        assertTrue(ControllerPorts.isPad(PadCapabilities(sources = InputDevice.SOURCE_GAMEPAD,
            hasJoystickAxes = true, isAlphabeticKeyboard = true)))
    }

    @Test
    fun maskedXiaomiMuMuControllerNeedsIdentityAndAxes() {
        assertTrue(ControllerPorts.isPad(PadCapabilities(sources = 0x3, controllerNumber = 1, hasJoystickAxes = true)))
        assertTrue(ControllerPorts.isPad(PadCapabilities(sources = 0x3, controllerNumber = 1,
            hasJoystickAxes = true, isAlphabeticKeyboard = true)))
        assertFalse(ControllerPorts.isPad(PadCapabilities(sources = 0x3, controllerNumber = 1)))
        assertFalse(ControllerPorts.isPad(PadCapabilities(sources = 0x3, hasJoystickAxes = true)))
    }

    @Test
    fun actualPadInputCanRecoverMaskedCapabilitiesButNotUnrelatedInput() {
        val masked = PadCapabilities(sources = 0x3, hasJoystickAxes = true)
        assertFalse(ControllerPorts.isPad(masked))
        assertTrue(ControllerPorts.hasPadInputEvidence(InputDevice.SOURCE_JOYSTICK, masked))
        assertFalse(ControllerPorts.hasPadInputEvidence(InputDevice.SOURCE_MOUSE, masked))
        assertFalse(ControllerPorts.hasPadInputEvidence(InputDevice.SOURCE_JOYSTICK, PadCapabilities()))
        assertFalse(ControllerPorts.hasPadInputEvidence(InputDevice.SOURCE_JOYSTICK,
            masked.copy(isAlphabeticKeyboard = true)))
    }

    @Test
    fun extraControllersNeverExceedNativePortBounds() {
        val ports = ControllerPorts()
        repeat(ControllerPorts.MAX_PORTS) { id ->
            assertEquals(id, ports.add(id, null))
        }
        for (id in ControllerPorts.MAX_PORTS until 8) {
            assertNull(ports.add(id, null))
        }
        assertEquals(ControllerPorts.MAX_PORTS, ports.padCount)
        assertEquals(2, ports.release(2))
        assertEquals(2, ports.add(99, null))
    }

    @Test
    fun neutralSharedStickDoesNotReleaseAnotherController() {
        val motion = ControllerMotionSources()
        assertEquals(1f to 0f, motion.update(11, 0, 0, 1f, 0f))
        assertEquals(1f to 0f, motion.update(22, 0, 0, 0f, 0f))
        assertEquals(0f to 0f, motion.update(11, 0, 0, 0f, 0f))
    }

    @Test
    fun sharedStickReturnsToRemainingHoldOnReleaseAndDisconnect() {
        val motion = ControllerMotionSources()
        motion.update(11, 0, 0, 1f, 0f)
        assertEquals(-1f to 0f, motion.update(22, 0, 0, -1f, 0f))
        assertEquals(1f to 0f, motion.update(22, 0, 0, 0f, 0f))
        motion.update(22, 0, 0, -1f, 0f)
        assertEquals(mapOf((0 to 0) to (1f to 0f)), motion.removeDevice(22))
        assertEquals(mapOf((0 to 0) to (0f to 0f)), motion.removeDevice(11))
    }

    @Test
    fun analogPlayersAndStickSourcesStayIndependent() {
        val motion = ControllerMotionSources()
        motion.update(11, 0, 0, 1f, 0f)
        motion.update(22, 1, 0, -1f, 0f)
        motion.update(11, 0, 1, 0f, 1f)
        assertEquals(1f to 0f, motion.update(33, 0, 0, 0f, 0f))
        assertEquals(-1f to 0f, motion.update(33, 1, 0, 0f, 0f))
        assertEquals(mapOf((0 to 0) to (0f to 0f), (0 to 1) to (0f to 0f)), motion.removeDevice(11))
        assertEquals(-1f to 0f, motion.update(33, 1, 0, 0f, 0f))
        motion.clear()
        assertEquals(0f to 0f, motion.update(33, 1, 0, 0f, 0f))
    }

    @Test
    fun seedAutomaticallyAssignsPlayerOneAndPlayerTwo() {
        val ports = ControllerPorts()
        ports.seedSeats(listOf(11 to null, 22 to null))
        assertEquals(mapOf(11 to 0, 22 to 1), ports.assignments())
    }

    @Test
    fun seedConsumesZeroBasedPreferencesAndReservesFixedSeatsFirst() {
        val ports = ControllerPorts()
        ports.seedSeats(listOf(11 to null, 22 to 0, 33 to 2))
        assertEquals(0, ports.seatFor(22))
        assertEquals(2, ports.seatFor(33))
        assertEquals(1, ports.seatFor(11))
    }

    @Test
    fun seedKeepsAllFourZeroBasedFixedSeats() {
        val ports = ControllerPorts()
        ports.seedSeats(listOf(11 to 3, 22 to 2, 33 to 1, 44 to 0))
        assertEquals(mapOf(11 to 3, 22 to 2, 33 to 1, 44 to 0), ports.assignments())
    }

    @Test
    fun invalidPreferenceDoesNotTakeAnotherPadsFixedSeat() {
        val ports = ControllerPorts()
        ports.seedSeats(listOf(11 to -1, 22 to 0))
        assertEquals(0, ports.seatFor(22))
        assertEquals(1, ports.seatFor(11))
    }

    @Test
    fun normalSeedAndNewPadKeepExistingRotatedSeats() {
        val ports = ControllerPorts()
        ports.seedSeats(listOf(11 to null, 22 to null))
        assertTrue(ports.rotate())
        ports.seedSeats(listOf(33 to null, 22 to null, 11 to null))
        assertEquals(mapOf(11 to 1, 22 to 0, 33 to 2), ports.assignments())
        assertNull(ports.add(11, 0))
        assertEquals(1, ports.seatFor(11))
    }

    @Test
    fun explicitPreferenceChangeCanClearAndReseedConnectedPlayers() {
        val ports = ControllerPorts()
        ports.seedSeats(listOf(11 to null, 22 to null))
        ports.clear()
        ports.seedSeats(listOf(11 to 1, 22 to 0))
        assertEquals(mapOf(11 to 1, 22 to 0), ports.assignments())
    }

    @Test
    fun rotatedFixedSeatsSurviveReconnectWithNewDeviceId() {
        val ports = ControllerPorts()
        ports.seedSeats(listOf(11 to null, 22 to null))
        assertTrue(ports.rotate())
        val savedSeat = ports.seatFor(11)
        assertEquals(1, ports.release(11))
        assertEquals(1, ports.add(33, savedSeat))
        assertEquals(0, ports.seatFor(22))
    }

    @Test
    fun automaticPlayersKeepMotionIsolatedOnDisconnect() {
        val ports = ControllerPorts()
        val motion = ControllerMotionSources()
        val first = seat(ports, 11)
        val second = seat(ports, 22)
        motion.update(11, first, 0, 1f, 0f)
        motion.update(22, second, 0, -1f, 0f)
        assertEquals(0f to 0f, motion.update(11, first, 0, 0f, 0f))
        assertEquals(-1f to 0f, motion.update(33, second, 0, 0f, 0f))
        motion.update(11, first, 0, 1f, 0f)
        assertEquals(mapOf((second to 0) to (0f to 0f)), motion.removeDevice(22))
        assertEquals(1f to 0f, motion.update(33, first, 0, 0f, 0f))
        assertEquals(1, ports.release(22))
        assertEquals(0, ports.seatFor(11))
    }

    @Test
    fun fixedSeatWinsOverArrivalOrder() {
        val ports = ControllerPorts()
        assertEquals(2, ports.add(11, 2))
        assertEquals(0, ports.add(22, null))
        assertEquals(1, ports.add(33, null))
    }

    @Test
    fun duplicateFixedSeatFallsBackToLowestFreeSeat() {
        val ports = ControllerPorts()
        assertEquals(1, ports.add(11, 1))
        assertEquals(0, ports.add(22, 1))
    }

    @Test
    fun occupiedFixedSeatIsNotOverwritten() {
        val ports = ControllerPorts()
        assertEquals(0, ports.add(11, null))
        assertEquals(1, ports.add(22, null))
        assertEquals(2, ports.add(33, 0))
        assertEquals(0, ports.seatFor(11))
    }

    @Test
    fun outOfRangeFixedSeatIsIgnored() {
        val ports = ControllerPorts()
        assertEquals(0, ports.add(11, 4))
        assertEquals(1, ports.add(22, -1))
    }

    @Test
    fun assignmentsExposeOnlyConnectedPads() {
        val ports = ControllerPorts()
        ports.add(11, 0)
        ports.add(22, 1)
        ports.release(11)
        assertEquals(mapOf(22 to 1), ports.assignments())
    }

    @Test
    fun onePadCannotRotateAndRemoteUsesPlayerOne() {
        val ports = ControllerPorts()
        seat(ports, 11)
        assertFalse(ports.rotate())
        assertEquals(0, ports.portFor(null))
        assertEquals(1, ports.padCount)
    }
}
