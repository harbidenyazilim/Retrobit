package com.retrobit.app.ui.components

import android.view.KeyEvent
import android.view.InputDevice
import com.retrobit.app.ui.player.ControllerPorts
import com.retrobit.app.ui.player.PadCapabilities
import com.retrobit.app.data.SettingsData
import java.util.concurrent.CountDownLatch
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Uses compile-time key constants only; never constructs Android events or navigation. */
class GamepadInputTest {
    private val faceKeys = listOf(
        KeyEvent.KEYCODE_BUTTON_1 to KeyEvent.KEYCODE_BUTTON_A,
        KeyEvent.KEYCODE_BUTTON_2 to KeyEvent.KEYCODE_BUTTON_B,
        KeyEvent.KEYCODE_BUTTON_3 to KeyEvent.KEYCODE_BUTTON_X,
        KeyEvent.KEYCODE_BUTTON_4 to KeyEvent.KEYCODE_BUTTON_Y
    )

    private val otherKeys = listOf(
        KeyEvent.KEYCODE_BUTTON_SELECT,
        KeyEvent.KEYCODE_BUTTON_START,
        KeyEvent.KEYCODE_BUTTON_L1,
        KeyEvent.KEYCODE_BUTTON_R1,
        KeyEvent.KEYCODE_BUTTON_L2,
        KeyEvent.KEYCODE_BUTTON_R2,
        KeyEvent.KEYCODE_DPAD_LEFT,
        KeyEvent.KEYCODE_DPAD_RIGHT,
        KeyEvent.KEYCODE_DPAD_UP,
        KeyEvent.KEYCODE_DPAD_DOWN,
        KeyEvent.KEYCODE_ENTER,
        KeyEvent.KEYCODE_UNKNOWN,
        -99
    )

    private fun source(deviceId: Int, keyCode: Int, scanCode: Int = 0) =
        PhysicalKeySource(deviceId, keyCode, GamepadInput.bindingId(keyCode, scanCode))

    @Test
    fun loneMenuButtonIsForwardedImmediately() {
        val combo = ImmediateMenuCombo()
        val select = source(3, KeyEvent.KEYCODE_BUTTON_SELECT)
        val target = 0 to KeyEvent.KEYCODE_BUTTON_SELECT
        assertEquals(MenuComboAction.Forward(select, target), combo.onKey(select, select.keyCode, target, true, false))
        assertEquals(MenuComboAction.Release(select), combo.onKey(select, select.keyCode, target, false, false))
    }

    @Test
    fun menuChordReleasesPartnerAndSwallowsBothUntilRelease() {
        val combo = ImmediateMenuCombo()
        val select = source(3, KeyEvent.KEYCODE_BUTTON_SELECT)
        val start = source(3, KeyEvent.KEYCODE_BUTTON_START)
        val selectTarget = 0 to KeyEvent.KEYCODE_BUTTON_SELECT
        val startTarget = 0 to KeyEvent.KEYCODE_BUTTON_START
        assertEquals(MenuComboAction.Forward(select, selectTarget), combo.onKey(select, select.keyCode, selectTarget, true, false))
        assertEquals(MenuComboAction.Release(select), combo.onKey(start, start.keyCode, startTarget, true, false))
        assertEquals(MenuComboAction.Swallow, combo.onKey(select, select.keyCode, selectTarget, false, false))
        assertEquals(MenuComboAction.Swallow, combo.onKey(start, start.keyCode, startTarget, false, false))
    }

    @Test
    fun menuChordLatchesUntilBothPartnersRelease() {
        val combo = ImmediateMenuCombo()
        val select = source(3, KeyEvent.KEYCODE_BUTTON_SELECT)
        val start = source(3, KeyEvent.KEYCODE_BUTTON_START)
        val selectTarget = 0 to KeyEvent.KEYCODE_BUTTON_SELECT
        val startTarget = 0 to KeyEvent.KEYCODE_BUTTON_START
        combo.onKey(select, select.keyCode, selectTarget, true, false)
        combo.onKey(start, start.keyCode, startTarget, true, false)
        assertEquals(MenuComboAction.Swallow, combo.onKey(select, select.keyCode, selectTarget, false, false))
        assertEquals(MenuComboAction.Swallow, combo.onKey(select, select.keyCode, selectTarget, true, false))
        assertEquals(MenuComboAction.Swallow, combo.onKey(select, select.keyCode, selectTarget, false, false))
        assertEquals(MenuComboAction.Swallow, combo.onKey(start, start.keyCode, startTarget, false, false))
        assertEquals(MenuComboAction.Forward(select, selectTarget), combo.onKey(select, select.keyCode, selectTarget, true, false))
    }

    @Test
    fun menuRepeatsUnknownReleasesAndOtherPadsDoNotFormAChord() {
        val combo = ImmediateMenuCombo()
        val select = source(3, KeyEvent.KEYCODE_BUTTON_SELECT)
        val otherStart = source(4, KeyEvent.KEYCODE_BUTTON_START)
        val target = 0 to KeyEvent.KEYCODE_BUTTON_SELECT
        assertEquals(MenuComboAction.Forward(select, target), combo.onKey(select, select.keyCode, target, true, false))
        assertEquals(MenuComboAction.Swallow, combo.onKey(select, select.keyCode, target, true, true))
        assertEquals(MenuComboAction.Forward(otherStart, 1 to otherStart.keyCode),
            combo.onKey(otherStart, otherStart.keyCode, 1 to otherStart.keyCode, true, false))
        assertEquals(MenuComboAction.Swallow, combo.onKey(source(9, KeyEvent.KEYCODE_BUTTON_START),
            KeyEvent.KEYCODE_BUTTON_START, 1 to KeyEvent.KEYCODE_BUTTON_START, false, false))
    }

    @Test
    fun leavingGameplayReleasesForwardedMenuInput() {
        val combo = ImmediateMenuCombo()
        val start = source(3, KeyEvent.KEYCODE_BUTTON_START)
        val target = 0 to KeyEvent.KEYCODE_BUTTON_START
        combo.onKey(start, start.keyCode, target, true, false)
        assertTrue(combo.release(start))
        assertFalse(combo.release(start))
        assertEquals(MenuComboAction.Swallow, combo.onKey(start, start.keyCode, target, false, false))
    }

    @Test
    fun physicalSourceIdentityIncludesScanCodeAndRawScanlessBinding() {
        val first = source(3, KeyEvent.KEYCODE_DPAD_CENTER, 304)
        val second = source(3, KeyEvent.KEYCODE_DPAD_CENTER, 315)
        val scanlessFirst = source(3, KeyEvent.KEYCODE_BUTTON_A)
        val scanlessSecond = source(3, KeyEvent.KEYCODE_BUTTON_B)
        assertFalse(first == second)
        assertFalse(scanlessFirst == scanlessSecond)
        assertEquals(first, PhysicalKeySource(3, KeyEvent.KEYCODE_BUTTON_A, first.bindingId))
        assertEquals(setOf(first, second), setOf(first, second,
            PhysicalKeySource(3, KeyEvent.KEYCODE_BUTTON_A, first.bindingId)))
    }

    @Test
    fun heldConfirmConsumesOnlyItsMatchingRelease() {
        assertFalse(GamepadKeyGuard.consumeCenterUp(1_000L))
        GamepadKeyGuard.armCenterUp(1_000L)
        assertTrue(GamepadKeyGuard.consumeCenterUp(1_001L))
        assertFalse(GamepadKeyGuard.consumeCenterUp(1_002L))
    }

    @Test
    fun heldConfirmExpiresBeforeALaterPress() {
        GamepadKeyGuard.armCenterUp(1_000L)
        assertFalse(GamepadKeyGuard.consumeCenterUp(4_001L))
        assertFalse(GamepadKeyGuard.consumeCenterUp(4_002L))
        GamepadKeyGuard.armCenterUp(5_000L)
        assertTrue(GamepadKeyGuard.consumeCenterUp(8_000L))
    }

    @Test
    fun physicalBindingsDistinguishButtonsWithTheSameAndroidKey() {
        val bindings = mapOf("s:304" to KeyEvent.KEYCODE_BUTTON_A, "s:315" to KeyEvent.KEYCODE_BUTTON_START)
        assertEquals(KeyEvent.KEYCODE_BUTTON_A, GamepadInput.physicalKey(KeyEvent.KEYCODE_DPAD_CENTER, 304, bindings))
        assertEquals(KeyEvent.KEYCODE_BUTTON_START, GamepadInput.physicalKey(KeyEvent.KEYCODE_DPAD_CENTER, 315, bindings))
    }

    @Test
    fun scanlessBindingsUseAndroidKeysOnlyForScanlessEvents() {
        val bindings = mapOf("k:23" to KeyEvent.KEYCODE_BUTTON_A)
        assertEquals("k:23", GamepadInput.bindingId(KeyEvent.KEYCODE_DPAD_CENTER, 0))
        assertEquals("s:315", GamepadInput.bindingId(KeyEvent.KEYCODE_DPAD_CENTER, 315))
        assertEquals(KeyEvent.KEYCODE_BUTTON_A, GamepadInput.physicalKey(KeyEvent.KEYCODE_DPAD_CENTER, 0, bindings))
        assertEquals(KeyEvent.KEYCODE_DPAD_CENTER, GamepadInput.physicalKey(KeyEvent.KEYCODE_DPAD_CENTER, 315, bindings))
    }

    @Test
    fun absentPhysicalBindingsPreserveAutomaticMapping() {
        otherKeys.forEach { key ->
            assertEquals(key, GamepadInput.physicalKey(key, 123, emptyMap()))
        }
        assertEquals(KeyEvent.KEYCODE_BUTTON_1, GamepadInput.physicalKey(KeyEvent.KEYCODE_BUTTON_1, 0, emptyMap()))
    }

    @Test
    fun learnedPhysicalButtonsStillFollowConsoleLayout() {
        val physical = GamepadInput.physicalKey(KeyEvent.KEYCODE_DPAD_CENTER, 304,
            mapOf("s:304" to KeyEvent.KEYCODE_BUTTON_A))
        assertEquals(KeyEvent.KEYCODE_BUTTON_A, GamepadInput.mappedKey(physical, SettingsData.GAMEPAD_XBOX, emptyMap()))
        assertEquals(KeyEvent.KEYCODE_BUTTON_B, GamepadInput.mappedKey(physical, SettingsData.GAMEPAD_NINTENDO, emptyMap()))
    }

    @Test
    fun canonicalKeyMapsNumberedFaceButtons() {
        faceKeys.forEach { (numbered, canonical) ->
            assertEquals("key=$numbered", canonical, GamepadInput.canonicalKey(numbered))
        }
    }

    @Test
    fun dpadCenterUsesTheCanonicalFaceButtonIdentity() {
        assertEquals(KeyEvent.KEYCODE_BUTTON_A, GamepadInput.canonicalKey(KeyEvent.KEYCODE_DPAD_CENTER))
        assertEquals(KeyEvent.KEYCODE_BUTTON_A,
            mapped(KeyEvent.KEYCODE_DPAD_CENTER, SettingsData.GAMEPAD_XBOX))
        assertEquals(KeyEvent.KEYCODE_BUTTON_B,
            mapped(KeyEvent.KEYCODE_DPAD_CENTER, SettingsData.GAMEPAD_NINTENDO))
        assertEquals(KeyEvent.KEYCODE_BUTTON_X,
            mapped(KeyEvent.KEYCODE_DPAD_CENTER, SettingsData.GAMEPAD_CUSTOM,
                mapOf(KeyEvent.KEYCODE_DPAD_CENTER to KeyEvent.KEYCODE_BUTTON_X)))
    }

    @Test
    fun motionQueueCoalescesEachAxisToItsNewestQueuedSample() {
        val queued = mutableListOf<() -> Unit>()
        val sent = mutableListOf<CoreMotionSample>()
        val queue = CoalescingMotionQueue({ queued += it }, { sent += it })
        queue.submit(0, GLRetroMotionSource.LEFT, 0.1f, 0.2f)
        queue.submit(0, GLRetroMotionSource.LEFT, 0.3f, 0.4f)
        queue.submit(1, GLRetroMotionSource.RIGHT, -0.5f, 0.6f)
        assertEquals(1, queued.size)
        queued.removeAt(0).invoke()
        assertEquals(listOf(
            CoreMotionSample(0, GLRetroMotionSource.LEFT, 0.3f, 0.4f),
            CoreMotionSample(1, GLRetroMotionSource.RIGHT, -0.5f, 0.6f)
        ), sent)
    }

    @Test
    fun motionQueueDrainsSamplesProducedWhileThePreviousBatchRuns() {
        val queued = mutableListOf<() -> Unit>()
        val sent = mutableListOf<CoreMotionSample>()
        lateinit var queue: CoalescingMotionQueue
        queue = CoalescingMotionQueue({ queued += it }) { sample ->
            sent += sample
            if (sent.size == 1) queue.submit(sample.port, sample.source, 0.9f, -0.8f)
        }
        queue.submit(0, GLRetroMotionSource.LEFT, 0.1f, 0.2f)
        queued.removeAt(0).invoke()
        assertEquals(listOf(CoreMotionSample(0, GLRetroMotionSource.LEFT, 0.1f, 0.2f)), sent)
        queued.removeAt(0).invoke()
        assertEquals(listOf(
            CoreMotionSample(0, GLRetroMotionSource.LEFT, 0.1f, 0.2f),
            CoreMotionSample(0, GLRetroMotionSource.LEFT, 0.9f, -0.8f)
        ), sent)
    }

    @Test
    fun motionQueueDoesNotMoveALaterSampleAheadOfAQueuedKeyEvent() {
        val queued = mutableListOf<() -> Unit>()
        val events = mutableListOf<String>()
        val queue = CoalescingMotionQueue({ queued += it }) { events += "motion:${it.x}" }
        queue.submit(0, GLRetroMotionSource.LEFT, 0.1f, 0f)
        queue.flush()
        queued += { events += "key" }
        queue.submit(0, GLRetroMotionSource.LEFT, 0.2f, 0f)
        queued.removeAt(0).invoke()
        queued.removeAt(0).invoke()
        queued.removeAt(0).invoke()
        assertEquals(listOf("motion:0.1", "key", "motion:0.2"), events)
    }

    @Test
    fun clearingMotionQueueDropsOnlySamplesThatHaveNotReachedTheCore() {
        val queued = mutableListOf<() -> Unit>()
        val sent = mutableListOf<CoreMotionSample>()
        val queue = CoalescingMotionQueue({ queued += it }, { sent += it })
        queue.submit(0, GLRetroMotionSource.LEFT, 0.1f, 0.2f)
        queue.clear()
        queued.removeAt(0).invoke()
        assertTrue(sent.isEmpty())
        queue.submit(0, GLRetroMotionSource.LEFT, 0f, 0f)
        queued.removeAt(0).invoke()
        assertEquals(listOf(CoreMotionSample(0, GLRetroMotionSource.LEFT, 0f, 0f)), sent)
    }

    @Test
    fun freshMotionCannotRunBeforeAQueuedReset() {
        val queued = mutableListOf<() -> Unit>()
        val applied = mutableListOf<Float>()
        val queue = CoalescingMotionQueue({ queued += it }) { applied += it.x }
        queue.submit(0, GLRetroMotionSource.LEFT, -1f, 0f)
        queue.clear()
        queued += { applied += 0f }
        queue.submit(0, GLRetroMotionSource.LEFT, 1f, 0f)
        while (queued.isNotEmpty()) queued.removeAt(0).invoke()
        assertEquals(listOf(0f, 1f), applied)
    }

    private object GLRetroMotionSource {
        const val LEFT = 1
        const val RIGHT = 2
    }

    @Test
    fun canonicalKeyPreservesFaceAndOtherKeys() {
        (faceKeys.map { it.second } + otherKeys).forEach { key ->
            assertEquals("key=$key", key, GamepadInput.canonicalKey(key))
        }
    }

    @Test
    fun xboxUsesCanonicalIdentityForAllKeys() {
        faceKeys.forEach { (numbered, canonical) ->
            assertEquals(canonical, mapped(numbered, SettingsData.GAMEPAD_XBOX))
            assertEquals(canonical, mapped(canonical, SettingsData.GAMEPAD_XBOX))
        }
        otherKeys.forEach { key ->
            assertEquals(key, mapped(key, SettingsData.GAMEPAD_XBOX))
        }
    }

    @Test
    fun xboxIgnoresCustomMappings() {
        val custom = mapOf(
            KeyEvent.KEYCODE_BUTTON_1 to KeyEvent.KEYCODE_BUTTON_Y,
            KeyEvent.KEYCODE_BUTTON_A to KeyEvent.KEYCODE_BUTTON_X
        )
        assertEquals(
            KeyEvent.KEYCODE_BUTTON_A,
            mapped(KeyEvent.KEYCODE_BUTTON_1, SettingsData.GAMEPAD_XBOX, custom)
        )
        assertEquals(
            KeyEvent.KEYCODE_BUTTON_A,
            mapped(KeyEvent.KEYCODE_BUTTON_A, SettingsData.GAMEPAD_XBOX, custom)
        )
    }

    @Test
    fun nintendoSwapsCanonicalAndNumberedFaceButtons() {
        val expected = listOf(
            KeyEvent.KEYCODE_BUTTON_B,
            KeyEvent.KEYCODE_BUTTON_A,
            KeyEvent.KEYCODE_BUTTON_Y,
            KeyEvent.KEYCODE_BUTTON_X
        )
        faceKeys.zip(expected).forEach { (keys, target) ->
            assertEquals(target, mapped(keys.first, SettingsData.GAMEPAD_NINTENDO))
            assertEquals(target, mapped(keys.second, SettingsData.GAMEPAD_NINTENDO))
        }
    }

    @Test
    fun nintendoPreservesOtherKeysAndIgnoresCustomMappings() {
        otherKeys.forEach { key ->
            assertEquals(
                key,
                mapped(key, SettingsData.GAMEPAD_NINTENDO, mapOf(key to KeyEvent.KEYCODE_BUTTON_A))
            )
        }
        assertEquals(
            KeyEvent.KEYCODE_BUTTON_B,
            mapped(
                KeyEvent.KEYCODE_BUTTON_1,
                SettingsData.GAMEPAD_NINTENDO,
                mapOf(KeyEvent.KEYCODE_BUTTON_1 to KeyEvent.KEYCODE_BUTTON_Y)
            )
        )
    }

    @Test
    fun unknownLayoutFallsBackToCanonicalIdentity() {
        listOf("", "unknown").forEach { layout ->
            faceKeys.forEach { (numbered, canonical) ->
                assertEquals(canonical, mapped(numbered, layout, mapOf(numbered to 0)))
            }
        }
    }

    @Test
    fun customUnmappedKeysUseCanonicalIdentityRatherThanNintendoSwaps() {
        listOf(emptyMap(), mapOf(KeyEvent.KEYCODE_BUTTON_START to KeyEvent.KEYCODE_BUTTON_SELECT))
            .forEach { custom ->
                faceKeys.forEach { (numbered, canonical) ->
                    assertEquals(canonical, mapped(numbered, SettingsData.GAMEPAD_CUSTOM, custom))
                    assertEquals(canonical, mapped(canonical, SettingsData.GAMEPAD_CUSTOM, custom))
                }
                assertEquals(
                    KeyEvent.KEYCODE_DPAD_LEFT,
                    mapped(KeyEvent.KEYCODE_DPAD_LEFT, SettingsData.GAMEPAD_CUSTOM, custom)
                )
            }
    }

    @Test
    fun customExactPhysicalKeyTakesPriorityOverCanonicalFallback() {
        faceKeys.forEach { (numbered, canonical) ->
            val custom = mapOf(
                numbered to KeyEvent.KEYCODE_DPAD_LEFT,
                canonical to KeyEvent.KEYCODE_DPAD_RIGHT
            )
            assertEquals(
                KeyEvent.KEYCODE_DPAD_LEFT,
                mapped(numbered, SettingsData.GAMEPAD_CUSTOM, custom)
            )
            assertEquals(
                KeyEvent.KEYCODE_DPAD_RIGHT,
                mapped(canonical, SettingsData.GAMEPAD_CUSTOM, custom)
            )
        }
    }

    @Test
    fun customNumberedKeyFallsBackToItsCanonicalMapping() {
        faceKeys.forEach { (numbered, canonical) ->
            assertEquals(
                KeyEvent.KEYCODE_BUTTON_START,
                mapped(
                    numbered,
                    SettingsData.GAMEPAD_CUSTOM,
                    mapOf(canonical to KeyEvent.KEYCODE_BUTTON_START)
                )
            )
        }
    }

    @Test
    fun customMappingIsOnePassAndPreservesTheConfiguredTarget() {
        val custom = mapOf(
            KeyEvent.KEYCODE_BUTTON_A to KeyEvent.KEYCODE_BUTTON_2,
            KeyEvent.KEYCODE_BUTTON_2 to KeyEvent.KEYCODE_BUTTON_Y,
            KeyEvent.KEYCODE_BUTTON_START to KeyEvent.KEYCODE_UNKNOWN
        )
        assertEquals(
            KeyEvent.KEYCODE_BUTTON_2,
            mapped(KeyEvent.KEYCODE_BUTTON_1, SettingsData.GAMEPAD_CUSTOM, custom)
        )
        assertEquals(
            KeyEvent.KEYCODE_UNKNOWN,
            mapped(KeyEvent.KEYCODE_BUTTON_START, SettingsData.GAMEPAD_CUSTOM, custom)
        )
        // A physical-key-only mapping does not apply backwards to its canonical key.
        assertEquals(
            KeyEvent.KEYCODE_BUTTON_A,
            mapped(
                KeyEvent.KEYCODE_BUTTON_A,
                SettingsData.GAMEPAD_CUSTOM,
                mapOf(KeyEvent.KEYCODE_BUTTON_1 to KeyEvent.KEYCODE_BUTTON_Y)
            )
        )
    }

    @Test
    fun menuPairAcceptsSelectAndStart() {
        assertTrue(
            GamepadInput.menuPairHeld(setOf(KeyEvent.KEYCODE_BUTTON_SELECT, KeyEvent.KEYCODE_BUTTON_START))
        )
    }

    @Test
    fun menuPairRejectsL2AndR2() {
        assertFalse(
            GamepadInput.menuPairHeld(setOf(KeyEvent.KEYCODE_BUTTON_L2, KeyEvent.KEYCODE_BUTTON_R2))
        )
    }

    @Test
    fun menuPairRejectsEmptySingleAndAllUnrelatedPairs() {
        assertFalse(GamepadInput.menuPairHeld(emptySet()))
        val candidates = otherKeys + faceKeys.flatMap { listOf(it.first, it.second) }
        val accepted = setOf(
            setOf(KeyEvent.KEYCODE_BUTTON_SELECT, KeyEvent.KEYCODE_BUTTON_START)
        )
        candidates.forEachIndexed { index, first ->
            assertFalse("single=$first", GamepadInput.menuPairHeld(setOf(first)))
            candidates.drop(index + 1).forEach { second ->
                val pair = setOf(first, second)
                assertEquals("pair=$pair", pair in accepted, GamepadInput.menuPairHeld(pair))
            }
        }
    }

    @Test
    fun menuPairAllowsAdditionalHeldKeys() {
        assertTrue(
            GamepadInput.menuPairHeld(
                setOf(KeyEvent.KEYCODE_BUTTON_SELECT, KeyEvent.KEYCODE_BUTTON_START, KeyEvent.KEYCODE_BUTTON_A)
            )
        )
        assertFalse(
            GamepadInput.menuPairHeld(
                setOf(KeyEvent.KEYCODE_BUTTON_L2, KeyEvent.KEYCODE_BUTTON_R2, KeyEvent.KEYCODE_BUTTON_L1)
            )
        )
        assertTrue(
            GamepadInput.menuPairHeld(
                setOf(
                    KeyEvent.KEYCODE_BUTTON_SELECT, KeyEvent.KEYCODE_BUTTON_START,
                    KeyEvent.KEYCODE_BUTTON_L2, KeyEvent.KEYCODE_BUTTON_R2
                )
            )
        )
    }

    @Test
    fun joystickMotionSupportsStandardAndMaskedControllerSources() {
        val masked = PadCapabilities(sources = 0x3, controllerNumber = 1, hasJoystickAxes = true)
        listOf(InputDevice.SOURCE_JOYSTICK, InputDevice.SOURCE_GAMEPAD, 0x3, 0).forEach {
            assertTrue(ControllerPorts.isJoystickMotion(it, masked))
        }
        assertTrue(ControllerPorts.isJoystickMotion(InputDevice.SOURCE_JOYSTICK,
            PadCapabilities(sources = InputDevice.SOURCE_JOYSTICK, hasJoystickAxes = true)))
        assertFalse(ControllerPorts.isJoystickMotion(0x3, PadCapabilities(buttonCount = 2)))
    }

    @Test
    fun mixedHidMouseTouchAndKeyboardMotionNeverBecomeNavigation() {
        val pad = PadCapabilities(sources = InputDevice.SOURCE_GAMEPAD,
            controllerNumber = 1, hasJoystickAxes = true)
        listOf(InputDevice.SOURCE_MOUSE, InputDevice.SOURCE_TOUCHSCREEN, InputDevice.SOURCE_TOUCHPAD,
            InputDevice.SOURCE_STYLUS, InputDevice.SOURCE_TRACKBALL, InputDevice.SOURCE_KEYBOARD,
            InputDevice.SOURCE_DPAD).forEach {
            assertFalse(ControllerPorts.isJoystickMotion(it, pad))
        }
        assertFalse(ControllerPorts.isJoystickMotion(InputDevice.SOURCE_JOYSTICK, pad.copy(isVirtual = true)))
        assertFalse(ControllerPorts.isJoystickMotion(0x3, PadCapabilities(sources = 0x3, hasJoystickAxes = true)))
    }

    @Test
    fun directionIsNeutralStrictlyInsideHalfAxisDeadzone() {
        listOf(-0.4999f, -0.12f, 0f, 0.12f, 0.4999f).forEach { x ->
            listOf(-0.4999f, 0f, 0.4999f).forEach { y ->
                assertEquals("x=$x y=$y", 0, GamepadInput.direction(x, y))
            }
        }
    }

    @Test
    fun directionActivatesAtExactlyHalfAxis() {
        assertEquals(KeyEvent.KEYCODE_DPAD_LEFT, GamepadInput.direction(-0.5f, 0f))
        assertEquals(KeyEvent.KEYCODE_DPAD_RIGHT, GamepadInput.direction(0.5f, 0f))
        assertEquals(KeyEvent.KEYCODE_DPAD_UP, GamepadInput.direction(0f, -0.5f))
        assertEquals(KeyEvent.KEYCODE_DPAD_DOWN, GamepadInput.direction(0f, 0.5f))
    }

    @Test
    fun directionUsesDominantHorizontalAxisInEveryQuadrant() {
        listOf(-0.8f, 0.8f).forEach { y ->
            assertEquals(KeyEvent.KEYCODE_DPAD_LEFT, GamepadInput.direction(-0.9f, y))
            assertEquals(KeyEvent.KEYCODE_DPAD_RIGHT, GamepadInput.direction(0.9f, y))
        }
    }

    @Test
    fun directionUsesDominantVerticalAxisInEveryQuadrant() {
        listOf(-0.8f, 0.8f).forEach { x ->
            assertEquals(KeyEvent.KEYCODE_DPAD_UP, GamepadInput.direction(x, -0.9f))
            assertEquals(KeyEvent.KEYCODE_DPAD_DOWN, GamepadInput.direction(x, 0.9f))
        }
    }

    @Test
    fun directionBreaksEqualMagnitudeTiesUsingVerticalAxis() {
        listOf(0.5f, 0.9f).forEach { magnitude ->
            listOf(-magnitude, magnitude).forEach { x ->
                assertEquals(KeyEvent.KEYCODE_DPAD_UP, GamepadInput.direction(x, -magnitude))
                assertEquals(KeyEvent.KEYCODE_DPAD_DOWN, GamepadInput.direction(x, magnitude))
            }
        }
    }

    @Test
    fun deadzoneDefaultIncludesBothThresholdEndpoints() {
        listOf(-0.12f, -0.1f, 0f, 0.1f, 0.12f).forEach { value ->
            assertEquals("value=$value", 0f, GamepadInput.deadzone(value), 0f)
        }
    }

    @Test
    fun deadzoneNeverUsesAFlatBelowTheMinimum() {
        listOf(-0.5f, 0f, 0.05f, 0.12f).forEach { flat ->
            listOf(-0.12f, 0f, 0.12f).forEach { value ->
                assertEquals("value=$value flat=$flat", 0f, GamepadInput.deadzone(value, flat), 0f)
            }
            assertEquals(0.1201f, GamepadInput.deadzone(0.1201f, flat), 0f)
            assertEquals(-0.1201f, GamepadInput.deadzone(-0.1201f, flat), 0f)
        }
    }

    @Test
    fun deadzoneUsesLargerDeviceFlatInclusively() {
        listOf(-0.4f, -0.2f, 0f, 0.2f, 0.4f).forEach { value ->
            assertEquals("value=$value", 0f, GamepadInput.deadzone(value, 0.4f), 0f)
        }
    }

    @Test
    fun deadzonePreservesValuesOutsideThresholdWithoutRescaling() {
        listOf(-1f, -0.6f, -0.1201f, 0.1201f, 0.6f, 1f).forEach { value ->
            assertEquals(value, GamepadInput.deadzone(value), 0f)
        }
        assertEquals(0.4001f, GamepadInput.deadzone(0.4001f, 0.4f), 0f)
        assertEquals(-0.4001f, GamepadInput.deadzone(-0.4001f, 0.4f), 0f)
    }

    @Test
    fun deadzoneClampsOutputToUnitRange() {
        listOf(1.01f, 2f, Float.POSITIVE_INFINITY).forEach { value ->
            assertEquals(1f, GamepadInput.deadzone(value), 0f)
        }
        listOf(-1.01f, -2f, Float.NEGATIVE_INFINITY).forEach { value ->
            assertEquals(-1f, GamepadInput.deadzone(value), 0f)
        }
    }

    @Test
    fun shoulderAliasesAndSwapsAreLayoutIndependent() {
        val aliases = listOf(
            KeyEvent.KEYCODE_BUTTON_5 to KeyEvent.KEYCODE_BUTTON_L1,
            KeyEvent.KEYCODE_L to KeyEvent.KEYCODE_BUTTON_L1,
            KeyEvent.KEYCODE_BUTTON_6 to KeyEvent.KEYCODE_BUTTON_R1,
            KeyEvent.KEYCODE_R to KeyEvent.KEYCODE_BUTTON_R1,
            KeyEvent.KEYCODE_BUTTON_7 to KeyEvent.KEYCODE_BUTTON_L2,
            KeyEvent.KEYCODE_BUTTON_8 to KeyEvent.KEYCODE_BUTTON_R2
        )
        var mapping = emptyMap<Int, Int>()
        GamepadInput.swapPairs.drop(2).forEach { (first, second) ->
            mapping = GamepadInput.togglePair(mapping, first, second)
        }
        listOf(SettingsData.GAMEPAD_XBOX, SettingsData.GAMEPAD_NINTENDO, SettingsData.GAMEPAD_CUSTOM).forEach { layout ->
            aliases.forEach { (alias, canonical) ->
                assertEquals(canonical, GamepadInput.canonicalKey(alias))
                assertEquals(mapping[canonical], mapped(alias, layout, mapping))
                assertEquals(mapping[canonical], mapped(canonical, layout, mapping))
            }
        }
    }

    @Test
    fun pairTogglePreservesOtherPairsAndClearsAliases() {
        val first = KeyEvent.KEYCODE_BUTTON_L2
        val second = KeyEvent.KEYCODE_BUTTON_R2
        val original = mapOf(KeyEvent.KEYCODE_BUTTON_A to KeyEvent.KEYCODE_BUTTON_B)
        val swapped = GamepadInput.togglePair(original + (KeyEvent.KEYCODE_BUTTON_7 to second), first, second)
        assertTrue(GamepadInput.pairSwapped(swapped, first, second))
        assertFalse(swapped.containsKey(KeyEvent.KEYCODE_BUTTON_7))
        assertEquals(original, GamepadInput.togglePair(swapped, first, second))
    }

    @Test
    fun physicalTriggerMergerDoesNotCreateASwappedComboOrPrematureRelease() {
        val sources = PhysicalTriggerSources()
        val left = KeyEvent.KEYCODE_BUTTON_L2
        val right = KeyEvent.KEYCODE_BUTTON_R2
        val mapping = GamepadInput.togglePair(emptyMap(), left, right)
        assertTrue(sources.update(KeyEvent.KEYCODE_BUTTON_7, "digital", true))
        assertTrue(sources.update(left, "axis", true))
        assertEquals(right, mapped(left, SettingsData.GAMEPAD_XBOX, mapping))
        assertFalse(sources.held(right))
        fun combo() = sources.held(left) && sources.held(right)
        assertFalse(combo())
        assertTrue(sources.update(left, "digital", false)) // Axis still owns this physical trigger.
        assertFalse(combo())
        sources.update(right, "axis", true)
        assertTrue(combo())
        assertFalse(sources.update(left, "axis", false))
        assertFalse(combo())
        sources.clear()
        assertFalse(sources.held(left))
        assertFalse(sources.held(right))
    }

    @Test
    fun digitalTriggerAliasesAndDevicesMergeWithoutStuckKeys() {
        val sources = PhysicalTriggerSources()
        val left = KeyEvent.KEYCODE_BUTTON_L2
        sources.update(left, "digital:device1:L2", true)
        sources.update(KeyEvent.KEYCODE_BUTTON_7, "digital:device1:7", true)
        sources.update(left, "digital:device2:L2", true)
        assertTrue(sources.update(left, "digital:device1:L2", false))
        assertTrue(sources.update(left, "digital:device1:7", false))
        assertFalse(sources.update(left, "digital:device2:L2", false))
    }

    @Test
    fun dispatchTraceRejectsPartnerKeyAndOtherDeviceMotion() {
        val select = source(3, KeyEvent.KEYCODE_BUTTON_SELECT)
        val start = source(3, KeyEvent.KEYCODE_BUTTON_START)
        val keyTrace = InputDispatchTrace(keySource = start)
        keyTrace.markKey(select)
        assertFalse(keyTrace.forwarded)
        keyTrace.markKey(start)
        assertTrue(keyTrace.forwarded)

        val motionTrace = InputDispatchTrace(motionDeviceId = 3)
        motionTrace.markMotion(4)
        assertFalse(motionTrace.forwarded)
        motionTrace.markMotion(3)
        assertTrue(motionTrace.forwarded)
        assertTrue(motionTrace.claimQueueSample())
        assertFalse(motionTrace.claimQueueSample())
        assertFalse(InputDispatchTrace(sampleLatency = false).claimQueueSample())
    }

    @Test
    fun motionQueueKeepsOnlyTheNewestPhysicalLatencyOwner() {
        val queued = mutableListOf<() -> Unit>()
        val sent = mutableListOf<CoreMotionSample>()
        val queue = CoalescingMotionQueue({ queued += it }, { sent += it })
        val first = InputDispatchTrace(motionDeviceId = 3)
        val second = InputDispatchTrace(motionDeviceId = 3)
        queue.submit(0, GLRetroMotionSource.LEFT, 0.1f, 0f, first, 10L)
        queue.submit(0, GLRetroMotionSource.LEFT, 0.2f, 0f, second, 20L)
        queued.removeAt(0).invoke()
        assertEquals(listOf(CoreMotionSample(0, GLRetroMotionSource.LEFT, 0.2f, 0f, second, 20L)), sent)
    }

    @Test
    fun inputLatencyProbeReturnsOnlyDueImmutableReports() {
        val probe = InputLatencyProbe()
        val due = (1..128).map { probe.record(1_000L, 1_000L + it) }
        val reports = due.filterNotNull()
        assertEquals(listOf(64L, 128L), reports.map { it.sampleCount })
        assertEquals(listOf(0L, 0L), reports.map { it.generation })
        assertEquals(126, due.count { it == null })

        val snapshot = probe.snapshot()
        assertEquals(128L, snapshot.sampleCount)
        assertEquals(64L, snapshot.p50)
        assertEquals(122L, snapshot.p95)
        assertEquals(128L, snapshot.max)
    }

    @Test
    fun staleQueuedCoreSamplesDoNotEnterTheNextInputGeneration() {
        val probe = InputLatencyProbe()
        val previous = probe.currentGeneration()
        probe.record(1_000L, 1_004L, previous)
        probe.reset()
        assertNull(probe.record(2_000L, 2_020L, previous))
        assertEquals(0L, probe.snapshot().sampleCount)
        probe.record(2_000L, 2_005L, probe.currentGeneration())
        assertEquals(1L, probe.snapshot().sampleCount)
    }

    @Test
    fun queuedLatencyReportKeepsItsExactSampleWindow() {
        val probe = InputLatencyProbe()
        val queued = checkNotNull((1..64).map { probe.record(1_000L, 1_000L + it) }.last())
        (65..128).forEach { probe.record(1_000L, 1_000L + it) }

        val logged = mutableListOf<InputLatencySnapshot>()
        probe.logIfCurrent(queued) { logged += it }
        assertEquals(1, logged.size)
        assertEquals(64L, logged.single().sampleCount)
        assertEquals(32L, logged.single().p50)
        assertEquals(61L, logged.single().p95)
        assertEquals(64L, logged.single().max)
    }

    @Test
    fun blockedLatencyLoggerDoesNotBlockInputRecording() {
        val probe = InputLatencyProbe()
        val report = checkNotNull((1..64).map { probe.record(1_000L, 1_000L + it) }.last())
        val loggerEntered = CountDownLatch(1)
        val releaseLogger = CountDownLatch(1)
        val executor = Executors.newFixedThreadPool(2)
        try {
            val logging = executor.submit {
                probe.logIfCurrent(report) {
                    loggerEntered.countDown()
                    check(releaseLogger.await(5, TimeUnit.SECONDS))
                }
            }
            assertTrue(loggerEntered.await(1, TimeUnit.SECONDS))
            val recording = executor.submit { probe.record(2_000L, 2_004L) }
            assertNull(recording.get(1, TimeUnit.SECONDS))
            releaseLogger.countDown()
            logging.get(1, TimeUnit.SECONDS)
        } finally {
            releaseLogger.countDown()
            executor.shutdownNow()
        }
    }

    @Test
    fun inputLatencyProbeRingWrapPreservesNewestWindowPercentiles() {
        val probe = InputLatencyProbe()
        (1..128).forEach { probe.record(1_000L, 1_000L + it) }
        (129..160).forEach { probe.record(1_000L, 1_000L + it) }

        val snapshot = probe.snapshot()
        assertEquals(160L, snapshot.sampleCount)
        assertEquals(96L, snapshot.p50)
        assertEquals(154L, snapshot.p95)
        assertEquals(160L, snapshot.max)
    }

    @Test
    fun inputLatencyProbeResetInvalidatesQueuedGeneration() {
        val probe = InputLatencyProbe()
        val stale = checkNotNull((1..64).map { probe.record(1_000L, 1_000L + it) }.last())
        assertEquals(0L, stale.generation)
        assertEquals(64L, stale.sampleCount)

        probe.reset()
        val staleLogs = mutableListOf<InputLatencySnapshot>()
        probe.logIfCurrent(stale) { staleLogs += it }
        assertTrue(staleLogs.isEmpty())
        val empty = probe.snapshot()
        assertEquals(1L, empty.generation)
        assertEquals(0L, empty.sampleCount)
        assertEquals(0L, empty.invalidAgeCount)

        val current = checkNotNull((1..64).map { probe.record(1_000L, 1_000L + it) }.last())
        assertEquals(1L, current.generation)
        val currentLogs = mutableListOf<InputLatencySnapshot>()
        probe.logIfCurrent(current) { currentLogs += it }
        assertEquals(1, currentLogs.size)
        assertEquals(1L, currentLogs.single().generation)
        assertEquals(64L, currentLogs.single().sampleCount)
    }

    @Test
    fun inputLatencyProbeCountsNegativeAgesWithoutClampingThemIntoPercentiles() {
        val probe = InputLatencyProbe()
        probe.record(200L, 150L)
        probe.record(200L, 100L)
        probe.record(200L, 210L)
        probe.record(200L, 220L)

        val snapshot = probe.snapshot()
        assertEquals(4L, snapshot.sampleCount)
        assertEquals(2L, snapshot.invalidAgeCount)
        assertEquals(10L, snapshot.p50)
        assertEquals(20L, snapshot.p95)
        assertEquals(20L, snapshot.max)
    }

    @Test
    fun inputLatencyProbeKeepsRawAgesAndResetClearsState() {
        val probe = InputLatencyProbe()
        probe.record(0L, Long.MAX_VALUE)
        assertEquals(Long.MAX_VALUE, probe.snapshot().max)
        probe.reset()
        probe.record(200L, 150L)
        assertEquals(1L, probe.snapshot().invalidAgeCount)
        probe.reset()
        val snapshot = probe.snapshot()
        assertEquals(0L, snapshot.sampleCount)
        assertEquals(0L, snapshot.invalidAgeCount)
        assertEquals(0L, snapshot.max)
    }

    private fun mapped(key: Int, layout: String, custom: Map<Int, Int> = emptyMap()): Int =
        GamepadInput.mappedKey(key, layout, custom)
}
