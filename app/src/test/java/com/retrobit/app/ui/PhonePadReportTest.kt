package com.retrobit.app.ui

import android.bluetooth.BluetoothProfile
import com.retrobit.app.R
import com.retrobit.app.ui.screens.PhonePadReport
import com.retrobit.app.ui.screens.PhonePadWifiState
import com.retrobit.app.ui.screens.PhonePadConnectionState
import com.retrobit.app.ui.screens.PhonePadReportFailureAction
import com.retrobit.app.ui.screens.PhonePadReportHostState
import com.retrobit.app.ui.screens.phonePadReportHostState
import com.retrobit.app.ui.screens.phonePadHidConnectionState
import com.retrobit.app.ui.screens.phonePadRegistrationLost
import com.retrobit.app.ui.screens.phonePadAutomaticRegistrationAllowed
import com.retrobit.app.ui.screens.phonePadRegistrationTerminalMessage
import com.retrobit.app.ui.screens.PhoneHidConnectResult
import com.retrobit.app.ui.screens.PHONE_PAD_MAX_REGISTRATION_RETRIES
import com.retrobit.app.ui.screens.PHONE_PAD_MAX_REPORT_RETRIES
import com.retrobit.app.ui.screens.PHONE_PAD_MAX_TRANSITIONAL_POLLS
import com.retrobit.app.ui.screens.PHONE_PAD_REPORT_WARMUP_MILLIS
import com.retrobit.app.ui.screens.phonePadReportWarmupRemaining
import com.retrobit.app.ui.screens.phonePadReconnectConsumesAttempt
import com.retrobit.app.ui.screens.phonePadReconnectDelay
import com.retrobit.app.ui.screens.phonePadReconnectNextDelay
import com.retrobit.app.ui.screens.phonePadRegistrationFailureStatus
import com.retrobit.app.ui.screens.phonePadRegistrationRetryAllowed
import com.retrobit.app.ui.screens.phonePadRegistrationRemainingMillis
import com.retrobit.app.ui.screens.phonePadReconnectAllowed
import com.retrobit.app.ui.screens.phonePadTerminalAwareMessage
import com.retrobit.app.ui.screens.phonePadTransitionalPollAllowed
import com.retrobit.app.ui.screens.phonePadReportFailureAction
import com.retrobit.app.ui.screens.phonePadReportRetryAllowed
import com.retrobit.app.ui.player.PhoneConsoleLink
import com.retrobit.app.ui.player.ControllerNeutralGate
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.assertEquals
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class PhonePadReportTest {
    @Test fun wifiKeepsControlsVisibleOnlyAfterSuccessfulPairing() {
        val searching = PhonePadWifiState.SEARCHING
        assertEquals(searching, searching.onAck(false))
        assertFalse(searching.controlsVisible)
        val connected = searching.onAck(true)
        val reconnecting = connected.onAck(false)
        assertEquals(PhonePadWifiState.RECONNECTING, reconnecting)
        assertTrue(reconnecting.controlsVisible)
        assertEquals(reconnecting, reconnecting.onAck(false))
        assertEquals(connected, reconnecting.onAck(true))
        assertEquals(PhonePadWifiState.IDLE, PhonePadWifiState.IDLE.onAck(true))
    }

    @Test fun hidDescriptorAndEncoderAgreeOnTheUnnumberedGamepadReport() {
        val descriptor = PhonePadReport.descriptor().map { it.toUByte().toInt() }
        assertEquals(listOf(0x05, 0x01, 0x09, 0x05, 0xa1, 0x01), descriptor.take(6))
        var offset = 0
        var fieldSize = 0
        var fieldCount = 0
        val fields = mutableListOf<Triple<Int, Int, Int>>()
        while (offset < descriptor.size) {
            val header = descriptor[offset++]
            assertTrue(header != 0xfe)
            val length = (header and 3).let { if (it == 3) 4 else it }
            assertTrue(offset + length <= descriptor.size)
            when (header and 0xfc) {
                0x74 -> fieldSize = descriptor[offset]
                0x94 -> fieldCount = descriptor[offset]
                0x80 -> fields += Triple(fieldSize, fieldCount, descriptor[offset])
                0x84 -> throw AssertionError("The gamepad descriptor must have no Report ID item")
            }
            offset += length
        }
        assertEquals(0xc0, descriptor.last())
        assertEquals(0, PhonePadReport.ID)
        assertEquals(listOf(Triple(1, 16, 2), Triple(4, 1, 0x42), Triple(4, 1, 3), Triple(8, 4, 2)), fields)
        assertEquals(fields.sumOf { (size, count) -> size * count },
            PhonePadReport.encode(emptySet(), ByteArray(4)).size * Byte.SIZE_BITS)
    }

    @Test fun firstReportsWaitForTheHidInterruptChannelWarmup() {
        val readyAt = 10_000L + PHONE_PAD_REPORT_WARMUP_MILLIS
        assertEquals(PHONE_PAD_REPORT_WARMUP_MILLIS, phonePadReportWarmupRemaining(readyAt, 10_000L))
        assertEquals(0L, phonePadReportWarmupRemaining(readyAt, readyAt))
        assertEquals(0L, phonePadReportWarmupRemaining(readyAt, readyAt + 1_000L))
    }

    @Test fun neutralReleasesAllControls() {
        assertArrayEquals(byteArrayOf(0, 0, 8, 0, 0, 0, 0), PhonePadReport.encode(emptySet(), ByteArray(4)))
    }

    @Test fun diagonalButtonsAndIndependentSticksShareOneReport() {
        val axes = byteArrayOf(-127, 127, 0, 31)
        assertArrayEquals(byteArrayOf(1, 12, 1, -127, 127, 0, 31),
            PhonePadReport.encode(setOf("↑", "→", "A", "SELECT", "START"), axes))
    }

    @Test fun menuConfirmAndBackUseDistinctAndroidButtons() {
        assertArrayEquals(byteArrayOf(1, 0, 8, 0, 0, 0, 0),
            PhonePadReport.encode(setOf("A"), ByteArray(4)))
        assertArrayEquals(byteArrayOf(2, 0, 8, 0, 0, 0, 0),
            PhonePadReport.encode(setOf("B"), ByteArray(4)))
        assertArrayEquals(byteArrayOf(0, 0, 8, 0, 0, 0, 0),
            PhonePadReport.encode(emptySet(), ByteArray(4)))
    }

    @Test fun pauseAndResumeSwitchBetweenMenuAndConsoleLayouts() {
        assertEquals("psp/", PhoneConsoleLink.layoutFor("psp", "game.iso", true))
        assertEquals("/", PhoneConsoleLink.layoutFor("psp", "game.iso", false))
        assertEquals("psp/", PhoneConsoleLink.layoutFor("psp", "game.iso", true))
        assertEquals("" to "", PhoneConsoleLink.parseLayout("/"))
    }

    @Test fun handheldVariantIsNormalizedButMenuNeverRetainsIt() {
        assertEquals("gb/gbc", PhoneConsoleLink.layoutFor("gb", "game.GBC", true))
        assertEquals("/", PhoneConsoleLink.layoutFor("gb", "game.GBC", false))
        assertEquals("gb" to "gbc", PhoneConsoleLink.parseLayout("gb/gbc"))
        assertEquals("genesis" to "gg", PhoneConsoleLink.parseLayout("genesis/gg"))
    }

    @Test fun unknownConsoleAndVariantCannotSelectAGameLayout() {
        assertEquals("/", PhoneConsoleLink.layoutFor("unknown", "game.gbc", true))
        assertEquals("" to "", PhoneConsoleLink.parseLayout("unknown/gbc"))
        assertEquals("psp" to "", PhoneConsoleLink.parseLayout("psp/invalid"))
    }

    @Test fun heldGameplayDirectionMustReturnToNeutralBeforeMenuNavigation() {
        val gate = ControllerNeutralGate()
        assertTrue(gate.update(11, true))
        gate.reset()
        assertFalse(gate.update(11, true))
        assertTrue(gate.update(11, false))
        assertTrue(gate.update(11, true))
    }

    @Test fun menuNeutralGateDoesNotBlockFreshInputOrAnotherController() {
        val gate = ControllerNeutralGate()
        gate.update(11, true)
        gate.reset()
        assertTrue(gate.update(22, true))
        assertFalse(gate.update(11, true))
        gate.remove(11)
        assertTrue(gate.update(11, true))
        gate.reset()
        gate.clear()
        assertTrue(gate.update(22, true))
    }

    @Test fun analogNeutralGateSurvivesPlayerSwapAndIsIndependentForEachStickAndDevice() {
        val left = ControllerNeutralGate()
        val right = ControllerNeutralGate()
        assertTrue(left.update(11, true))
        assertTrue(right.update(22, true))
        left.reset()
        right.reset()
        assertFalse(left.update(11, true))
        assertTrue(right.update(11, true))
        assertFalse(right.update(22, true))
        assertTrue(left.update(22, true))
        assertTrue(left.update(11, false))
        assertTrue(left.update(11, true))
        assertFalse(right.update(22, true))
    }

    @Test fun stickMovedInMenuMustRecenterBeforeGameplayEvenWithoutAnotherReset() {
        val gate = ControllerNeutralGate()
        assertFalse(gate.update(11, true, blockWhilePressed = true))
        assertFalse(gate.update(11, true))
        assertTrue(gate.update(11, false))
        assertTrue(gate.update(11, true))
    }

    @Test fun utilityHoldsEncodeExistingHostChordsAndCancellationPreservesOtherSources() {
        val sources = com.retrobit.app.ui.player.RemotePadKeySources()
        val held = mutableSetOf<Int>()
        fun update(source: String, keys: Set<Int>): ByteArray {
            val (released, pressed) = sources.update(source, keys)
            held.removeAll(released)
            held.addAll(pressed)
            return PhonePadReport.encode(held.mapNotNull(PhonePadReport::labelForKey).toSet(), ByteArray(4))
        }
        val menu = com.retrobit.app.ui.player.remoteUtilityKeys(com.retrobit.app.data.TouchElementIds.MENU)
        assertArrayEquals(byteArrayOf(0, 12, 8, 0, 0, 0, 0), update("menu", menu))
        update("shoulder", setOf(android.view.KeyEvent.KEYCODE_BUTTON_L1))
        assertArrayEquals(byteArrayOf(64, 12, 8, 0, 0, 0, 0), update("menu", menu))
        assertArrayEquals(byteArrayOf(64, 0, 8, 0, 0, 0, 0), update("menu", emptySet()))
        assertArrayEquals(byteArrayOf(0, 0, 8, 0, 0, 0, 0), update("shoulder", emptySet()))
        assertEquals(null, PhonePadReport.labelForKey(android.view.KeyEvent.KEYCODE_BACK))
    }

    @Test fun opposingDirectionsCancel() {
        assertArrayEquals(byteArrayOf(0, 0, 8, 0, 0, 0, 0),
            PhonePadReport.encode(setOf("↑", "↓", "←", "→"), ByteArray(4)))
    }

    @Test fun transientDisconnectKeepsControlsVisibleForReconnect() {
        val connected = PhonePadConnectionState().registrationChanged(true, connected = true)
        val disconnected = connected.registrationChanged(true)
        assertFalse(disconnected.connected)
        assertTrue(disconnected.registered)
        assertTrue(disconnected.controlsVisible)
        assertTrue(disconnected.connectionChanged(true).connected)
    }

    @Test fun registrationLossKeepsPriorSessionButIsNotConnected() {
        val connected = PhonePadConnectionState().registrationChanged(true, connected = true)
        val lost = connected.registrationChanged(false)
        assertFalse(lost.registered)
        assertFalse(lost.connected)
        assertTrue(lost.controlsVisible)
        assertFalse(PhonePadConnectionState().registrationChanged(false).controlsVisible)
    }

    @Test fun restoredSessionKeepsControlsVisibleUntilAnotherHostConnects() {
        val connected = PhonePadConnectionState().registrationChanged(true, connected = true)
        val restored = PhonePadConnectionState(hasConnectedBefore = connected.controlsVisible)
        assertTrue(restored.controlsVisible)
        assertFalse(restored.connected)
        assertFalse(restored.registered)
        assertTrue(restored.registrationChanged(true).controlsVisible)
        assertTrue(restored.connectionChanged(true).controlsVisible)
    }

    @Test fun reconnectBackoffIsBounded() {
        assertEquals(800L, phonePadReconnectDelay(0))
        assertEquals(1_600L, phonePadReconnectDelay(1))
        assertEquals(3_200L, phonePadReconnectDelay(2))
        assertEquals(5_000L, phonePadReconnectDelay(3))
        assertEquals(5_000L, phonePadReconnectDelay(100))
    }

    @Test fun transitionalHidConnectionsDoNotConsumeReconnectBudget() {
        assertFalse(phonePadReconnectConsumesAttempt(PhoneHidConnectResult.CONNECTED))
        assertFalse(phonePadReconnectConsumesAttempt(PhoneHidConnectResult.IN_PROGRESS))
        assertFalse(phonePadReconnectConsumesAttempt(PhoneHidConnectResult.BLOCKED))
        assertFalse(phonePadReconnectConsumesAttempt(PhoneHidConnectResult.UNAVAILABLE))
        assertTrue(phonePadReconnectConsumesAttempt(PhoneHidConnectResult.STARTED))
        assertTrue(phonePadReconnectConsumesAttempt(PhoneHidConnectResult.FAILED))
    }

    @Test fun acceptedFifthHidAttemptKeepsPollingButTerminalFailureStops() {
        assertEquals(5_000L, phonePadReconnectNextDelay(PhoneHidConnectResult.STARTED, 5))
        assertEquals(800L, phonePadReconnectNextDelay(PhoneHidConnectResult.IN_PROGRESS, 5, 1))
        assertNull(phonePadReconnectNextDelay(PhoneHidConnectResult.CONNECTED, 5))
        assertNull(phonePadReconnectNextDelay(PhoneHidConnectResult.FAILED, 5))
        assertNull(phonePadReconnectNextDelay(PhoneHidConnectResult.BLOCKED, 5))
    }

    @Test fun transitionalPollsHaveTheirOwnBoundedBudget() {
        repeat(PHONE_PAD_MAX_TRANSITIONAL_POLLS) { assertTrue(phonePadTransitionalPollAllowed(it)) }
        assertFalse(phonePadTransitionalPollAllowed(PHONE_PAD_MAX_TRANSITIONAL_POLLS))
        assertEquals(800L, phonePadReconnectNextDelay(PhoneHidConnectResult.IN_PROGRESS, 0, 1))
        assertEquals(800L, phonePadReconnectNextDelay(PhoneHidConnectResult.UNAVAILABLE, 0, 4))
        assertNull(phonePadReconnectNextDelay(PhoneHidConnectResult.IN_PROGRESS, 0, 5))
        assertNull(phonePadReconnectNextDelay(PhoneHidConnectResult.UNAVAILABLE, 0, 100))
        assertEquals(5_000L, phonePadReconnectNextDelay(PhoneHidConnectResult.STARTED, 5, 5))
    }

    @Test fun terminalFailureSurvivesTransientRegistrationMessages() {
        assertEquals(R.string.pad_connect_failed,
            phonePadTerminalAwareMessage(R.string.pad_connect_failed, true, R.string.pad_wait))
        assertEquals(R.string.pad_connect_failed,
            phonePadTerminalAwareMessage(R.string.pad_connect_failed, true, R.string.pad_pair_hint))
        assertEquals(R.string.pad_connect_failed,
            phonePadTerminalAwareMessage(R.string.pad_connect_failed, true, R.string.pad_reconnecting))
        assertEquals(R.string.pad_permission,
            phonePadTerminalAwareMessage(R.string.pad_connect_failed, true, R.string.pad_permission))
        assertEquals(R.string.pad_pair_hint,
            phonePadTerminalAwareMessage(R.string.pad_connect_failed, false, R.string.pad_pair_hint))
    }

    @Test fun rfcommListenerBackoffIsBounded() {
        assertEquals(250L, PhoneConsoleLink.listenerRetryDelay(1))
        assertEquals(500L, PhoneConsoleLink.listenerRetryDelay(2))
        assertEquals(1_000L, PhoneConsoleLink.listenerRetryDelay(3))
        assertEquals(2_000L, PhoneConsoleLink.listenerRetryDelay(4))
        assertEquals(2_000L, PhoneConsoleLink.listenerRetryDelay(100))
    }

    @Test fun automaticRetryBudgetsStopWithoutUserReset() {
        repeat(3) { assertTrue(phonePadRegistrationRetryAllowed(it)) }
        assertFalse(phonePadRegistrationRetryAllowed(3))
        assertFalse(phonePadRegistrationRetryAllowed(100))
        repeat(5) { assertTrue(phonePadReconnectAllowed(it)) }
        assertFalse(phonePadReconnectAllowed(5))
        assertFalse(phonePadReconnectAllowed(100))
        assertTrue(phonePadRegistrationRetryAllowed(0))
        assertTrue(phonePadReconnectAllowed(0))
        repeat(5) { assertTrue(phonePadReportRetryAllowed(it)) }
        assertFalse(phonePadReportRetryAllowed(5))
        assertFalse(phonePadReportRetryAllowed(100))
        assertTrue(phonePadReportRetryAllowed(0))
    }

    @Test fun pausedReportFailuresWaitForResumeWithoutDisconnecting() {
        assertEquals(PhonePadReportFailureAction.WAIT_FOR_RESUME,
            phonePadReportFailureAction(PHONE_PAD_MAX_REPORT_RETRIES, foreground = false,
                closed = false, hostState = PhonePadReportHostState.DISCONNECTED))
        assertEquals(PhonePadReportFailureAction.RETRY,
            phonePadReportFailureAction(0, foreground = true, closed = false,
                hostState = PhonePadReportHostState.CONNECTED))
    }

    @Test fun hidConnectionStateQueryFailureIsUnavailableButPermissionLossStillPropagates() {
        assertEquals(BluetoothProfile.STATE_CONNECTED,
            phonePadHidConnectionState { BluetoothProfile.STATE_CONNECTED })
        assertNull(phonePadHidConnectionState { throw IllegalStateException("stack transitioning") })
        assertThrows(SecurityException::class.java) {
            phonePadHidConnectionState { throw SecurityException("permission revoked") }
        }
    }

    @Test fun exhaustedReportRetriesOnlyDisconnectAnActuallyGoneHost() {
        assertEquals(PhonePadReportHostState.DISCONNECTED,
            phonePadReportHostState(BluetoothProfile.STATE_DISCONNECTED))
        assertEquals(PhonePadReportHostState.UNKNOWN, phonePadReportHostState(null))
        assertEquals(PhonePadReportFailureAction.DISCONNECTED,
            phonePadReportFailureAction(PHONE_PAD_MAX_REPORT_RETRIES, true, false,
                PhonePadReportHostState.DISCONNECTED))
        assertEquals(PhonePadReportFailureAction.KEEP_CONNECTED,
            phonePadReportFailureAction(PHONE_PAD_MAX_REPORT_RETRIES, true, false,
                PhonePadReportHostState.UNKNOWN))
        assertEquals(PhonePadReportFailureAction.KEEP_CONNECTED,
            phonePadReportFailureAction(PHONE_PAD_MAX_REPORT_RETRIES, true, false,
                PhonePadReportHostState.CONNECTED))
        assertEquals(PhonePadReportFailureAction.IGNORE,
            phonePadReportFailureAction(PHONE_PAD_MAX_REPORT_RETRIES, true, true,
                PhonePadReportHostState.DISCONNECTED))
    }

    @Test fun registrationCommandFailureIsRetryableWhileBluetoothRemainsAvailable() {
        assertEquals(R.string.pad_reconnecting, phonePadRegistrationFailureStatus(true))
        assertEquals(R.string.pad_bluetooth, phonePadRegistrationFailureStatus(false))
    }

    @Test fun firstAsynchronousRegistrationFailureIsRetryableWhenBluetoothRemainsAvailable() {
        assertTrue(phonePadRegistrationLost(wasRegistered = false, registered = false, canRegisterAgain = true))
        assertTrue(phonePadRegistrationLost(wasRegistered = true, registered = false, canRegisterAgain = false))
        assertFalse(phonePadRegistrationLost(wasRegistered = false, registered = false, canRegisterAgain = false))
        assertFalse(phonePadRegistrationLost(wasRegistered = false, registered = true, canRegisterAgain = true))
    }

    @Test fun recreationCannotRearmExhaustedOrTerminalRegistration() {
        assertTrue(phonePadAutomaticRegistrationAllowed(0, terminal = false))
        assertTrue(phonePadAutomaticRegistrationAllowed(PHONE_PAD_MAX_REGISTRATION_RETRIES - 1, terminal = false))
        assertFalse(phonePadAutomaticRegistrationAllowed(PHONE_PAD_MAX_REGISTRATION_RETRIES, terminal = false))
        assertFalse(phonePadAutomaticRegistrationAllowed(0, terminal = true))
        assertEquals(R.string.pad_connect_failed, phonePadRegistrationTerminalMessage(R.string.pad_wait))
        assertEquals(R.string.pad_connect_failed, phonePadRegistrationTerminalMessage(R.string.pad_reconnecting))
        assertEquals(R.string.pad_permission, phonePadRegistrationTerminalMessage(R.string.pad_permission))
        assertEquals(R.string.pad_bluetooth, phonePadRegistrationTerminalMessage(R.string.pad_bluetooth))
    }

    @Test fun registrationTimeoutUsesForegroundTimeOnly() {
        val pausedAt = 9_500L
        val remaining = phonePadRegistrationRemainingMillis(10_000L, 1_000L, pausedAt)
        assertEquals(1_500L, remaining)
        val resumedAt = 60_000L
        assertEquals(500L, phonePadRegistrationRemainingMillis(remaining, resumedAt, resumedAt + 1_000L))
        assertEquals(0L, phonePadRegistrationRemainingMillis(remaining, resumedAt, resumedAt + 2_000L))
    }

    @Test fun transientLayoutMessagesCannotClearTheLastValidConsoleLayout() {
        assertEquals(null, PhoneConsoleLink.phoneConsoleLayoutUpdate(""))
        assertEquals(null, PhoneConsoleLink.phoneConsoleLayoutUpdate("unknown/gbc"))
        assertEquals("" to "", PhoneConsoleLink.phoneConsoleLayoutUpdate("/"))
        assertEquals("psp" to "", PhoneConsoleLink.phoneConsoleLayoutUpdate("psp/"))
    }
}
