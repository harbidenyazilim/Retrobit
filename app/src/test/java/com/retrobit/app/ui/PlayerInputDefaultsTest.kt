package com.retrobit.app.ui

import android.view.KeyEvent
import com.retrobit.app.data.CoreManager
import com.retrobit.app.data.GamepadPrefs
import com.retrobit.app.data.SettingsData
import com.retrobit.app.data.TouchElementIds
import com.retrobit.app.data.TouchLayoutProfiles
import com.retrobit.app.data.TouchOrientationLayout
import com.retrobit.app.ui.components.GamepadProfiles
import com.retrobit.app.ui.player.PlayerController
import com.retrobit.app.ui.player.ShoulderChord
import com.retrobit.app.ui.player.forPlayer
import com.retrobit.app.ui.player.touchPadElementIds
import com.swordfish.libretrodroid.ShaderConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlayerInputDefaultsTest {
    @Test fun shoulderHoldCancelsOnReleaseOrFocusLossAndOnlyFiresOnce() = kotlinx.coroutines.runBlocking {
        val chord = ShoulderChord()
        var toggles = 0
        fun pressBoth() {
            chord.update(1, KeyEvent.KEYCODE_BUTTON_L1, true)
            if (chord.update(1, KeyEvent.KEYCODE_BUTTON_R2, true)) chord.startHold(1, this) { toggles++ }
        }
        pressBoth()
        kotlinx.coroutines.delay(30)
        assertEquals(0, toggles)
        chord.update(1, KeyEvent.KEYCODE_BUTTON_R2, false)
        pressBoth()
        chord.clear()
        pressBoth()
        kotlinx.coroutines.delay(700)
        assertEquals(0, toggles)
        kotlinx.coroutines.delay(450)
        assertEquals(1, toggles)
        pressBoth()
        kotlinx.coroutines.delay(650)
        assertEquals(1, toggles)
    }


    @Test fun megaDriveSelectionDoesNotOverrideGearsystem() {
        val md = checkNotNull(CoreManager.coreFor("genesis", "game.bin"))
        assertEquals("blastem", md.coreName)
        assertEquals("gen", md.variables["blastem_system_type"])
        for (ext in listOf("sms", "gg", "sg")) {
            val other = checkNotNull(CoreManager.coreFor("genesis", "game.$ext"))
            assertEquals("gearsystem", other.coreName)
            assertFalse("blastem_system_type" in other.variables)
        }
    }

    @Test fun explicitCrtUsesOneMaskAndKeepsLightGeolithBypass() {
        val controller = PlayerController()
        try {
            for (id in listOf("genesis", "ps1", "gba", "n64")) {
                controller.consoleId = id
                assertEquals(SettingsData.SHADER_CRT, controller.resolvedShader(SettingsData.SHADER_CRT))
                assertEquals(ShaderConfig.Sharp, controller.shaderConfigFor(SettingsData.SHADER_CRT))
            }
            controller.consoleId = "neogeo"
            controller.constrainedDevice = true
            assertEquals(SettingsData.SHADER_DEFAULT, controller.resolvedShader(SettingsData.SHADER_AUTO))
            assertEquals(SettingsData.SHADER_CRT, controller.resolvedShader(SettingsData.SHADER_CRT))
            assertEquals(ShaderConfig.Default, controller.shaderConfigFor(SettingsData.SHADER_CRT))
        } finally {
            controller.dispose()
        }
    }

    @Test fun ps1StartsDigitalAndRespectsConsoleAndGameOverrides() {
        val digital = GamepadProfiles.PRESET_PS1_DIGITAL
        val dualShock = GamepadProfiles.PRESET_PS1_DUALSHOCK
        val defaults = SettingsData()
        assertEquals(digital, defaults.effectiveConsolePreset("one", "ps1"))
        val console = defaults.copy(gamepadConsolePresets = mapOf("ps1" to dualShock))
        val game = console.copy(gamepadGameOverrides = mapOf("one" to GamepadPrefs(consolePreset = digital)))
        assertEquals(digital, game.effectiveConsolePreset("one", "ps1"))
        assertEquals(dualShock, game.effectiveConsolePreset("two", "ps1"))
        val explicit = defaults.copy(gamepadGameOverrides = mapOf("one" to GamepadPrefs(consolePreset = dualShock)))
        assertEquals(dualShock, explicit.effectiveConsolePreset("one", "ps1"))
    }

    @Test fun ps1TouchSticksAndThumbButtonsFollowThePlayerPreset() {
        val digital = TouchOrientationLayout().forPlayer("ps1")
        assertEquals(TouchLayoutProfiles.DIGITAL, digital.profile)
        val analog = digital.forPlayer("ps1", ps1Digital = false)
        val buttons = touchPadElementIds("ps1", "game.cue")
        val dualShock = touchPadElementIds("ps1", "game.cue", profile = analog.profile)
        for (id in listOf(TouchElementIds.STICK, TouchElementIds.RIGHT_STICK,
            TouchElementIds.key("L3"), TouchElementIds.key("R3"))) {
            assertFalse(id in buttons)
            assertTrue(id in dualShock)
        }
    }

    @Test fun triggerAxisAndDigitalButtonShareOneHold() {
        val chord = ShoulderChord()
        val key = KeyEvent.KEYCODE_BUTTON_R2
        check(!chord.update(1, KeyEvent.KEYCODE_BUTTON_L1, true))
        check(!chord.update(1, KeyEvent.KEYCODE_BUTTON_R1, true))
        check(chord.update(1, key, true, axis = true))
        check(!chord.update(1, key, true))
        check(!chord.update(1, key, false, axis = true))
        check(!chord.update(1, key, true))
        check(!chord.update(1, key, false))
        check(chord.update(1, key, true))
    }

    @Test fun shouldersToggleOnlyOnTheSamePadsChordEdge() {
        val chord = ShoulderChord()
        val left = KeyEvent.KEYCODE_BUTTON_L1
        val right = KeyEvent.KEYCODE_BUTTON_R2
        assertFalse(chord.update(1, left, true))
        assertFalse(chord.update(2, right, true))
        assertTrue(chord.update(1, right, true))
        assertFalse(chord.update(1, right, true))
        assertFalse(chord.update(1, left, false))
        assertTrue(chord.update(1, left, true))
        chord.clear()
        assertFalse(chord.update(1, left, true))
    }

    @Test fun padLabelsFollowTheCoreAndSwappedKeys() {
        val a = KeyEvent.KEYCODE_BUTTON_A
        val b = KeyEvent.KEYCODE_BUTTON_B
        fun label(console: String, rom: String, prefs: GamepadPrefs = GamepadPrefs()) =
            com.retrobit.app.ui.player.mappedConsoleKeys(console, rom, "default", prefs)[a]
        assertEquals("B", label("neogeo", "test.neo"))
        assertEquals("A", label("neogeo", "test.neo", GamepadPrefs(SettingsData.GAMEPAD_CUSTOM, mapOf(a to b))))
        assertEquals("2", label("genesis", "test.sms"))
        assertEquals("2", label("genesis", "test.sg"))
        assertEquals("C", label("genesis", "test.md"))
    }
}
