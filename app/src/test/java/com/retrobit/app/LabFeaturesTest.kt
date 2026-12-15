package com.retrobit.app

import android.view.KeyEvent
import com.retrobit.app.data.ConsoleCatalog
import com.retrobit.app.data.CoreManager
import com.retrobit.app.data.NeoGeoZipConverter
import com.retrobit.app.data.SettingsData
import java.io.File
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream
import com.retrobit.app.ui.components.AnalogTuning
import com.retrobit.app.ui.components.ControllerVendor
import com.retrobit.app.ui.components.GamepadInput
import com.retrobit.app.ui.components.GamepadProfiles
import com.retrobit.app.ui.player.TurboEngine
import com.retrobit.app.ui.screens.PhonePadQuality
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LabFeaturesTest {

    @Test
    fun neoGeoBiosClassificationAndParentheticalFolderHintsWork() {
        assertTrue(NeoGeoZipConverter.isInstallableBiosZip("aes.zip"))
        assertTrue(NeoGeoZipConverter.isInstallableBiosZip("neogeo.zip"))
        assertTrue(NeoGeoZipConverter.isInstallableBiosZip("neocd.zip"))
        assertTrue(NeoGeoZipConverter.isNeoGeoBiosZip("nneogeo.zip"))
        for (name in listOf("neocd.zip", "NEOCDZ.ZIP")) {
            assertTrue(NeoGeoZipConverter.isNeoGeoBiosZip(name))
            assertTrue(NeoGeoZipConverter.isInstallableBiosZip(name))
        }
        assertFalse(NeoGeoZipConverter.isInstallableBiosZip("nneogeo.zip"))
        assertFalse(NeoGeoZipConverter.isNeoGeoBiosZip("kof95.zip"))

        assertEquals("neogeo", ConsoleCatalog.consoleForExtension("neo")?.id)
        assertEquals("geolith", CoreManager.coreFor("neogeo", "kof95.neo")?.coreName)
        assertNull(ConsoleCatalog.get("mame"))
        assertNull(ConsoleCatalog.consoleForExtension("zip"))
        assertEquals("genesis", ConsoleCatalog.consoleHint("rom set/Sega Mega Drive (Sega Genesis)/roms/Gargoyles (4) [!].bin"))
        assertEquals("nes", ConsoleCatalog.consoleHint("rom set/Nintendo NES/roms/Lunar Pool (U).zip"))
    }

    @Test
    fun neoGeoZipConverterHandles2MbA20SwapBigEndianAndInterleavesCroms() {
        // 1. Classification accepts MVS/AES chip-ROM zips and rejects Neo Geo Pocket .ngc zips
        assertTrue(
            NeoGeoZipConverter.looksLikeNeoGeoZip(
                listOf("084-p1.rom", "084-s1.rom", "084-m1.rom", "084-v1.rom", "084-c1.rom", "084-c2.rom")
            )
        )
        assertFalse(
            NeoGeoZipConverter.looksLikeNeoGeoZip(listOf("Metal Slug - 2nd Mission (JUE) [!].ngc"))
        )

        // 2. 2 MB P1 with "EN-OEG" at 0x100100 (like KOF '95) swaps the two 1 MB halves and reads NGH 0x0084
        val p1TwoMb = ByteArray(0x200000)
        val sig = byteArrayOf(0x45, 0x4E, 0x2D, 0x4F, 0x45, 0x47, 0x00, 0x4F, 0x84.toByte(), 0x00)
        System.arraycopy(sig, 0, p1TwoMb, 0x100100, sig.size)
        val normalized = NeoGeoZipConverter.normalizeP1(p1TwoMb)
        assertFalse(normalized.wasBigEndian)
        assertEquals(0x0084, normalized.ngh)
        assertEquals(0x45.toByte(), normalized.data[0x100])
        assertEquals(0x4E.toByte(), normalized.data[0x101])

        // 3. Full ZIP -> .neo round trip verifies NEO\x01 header, sizes, NGH and C1/C2 byte interleave
        val tmpZip = File.createTempFile("ng-test-", ".zip")
        val tmpNeo = File.createTempFile("ng-test-", ".neo")
        try {
            val p1 = ByteArray(512).apply {
                // Big-endian "NEO-GE" at 0x100 with NGH 0x0043 -> converter must 16-bit byte-swap to "EN-OEG"
                "NEO-GEO".toByteArray(Charsets.US_ASCII).copyInto(this, 0x100)
                this[0x107] = 0x01
                this[0x108] = 0x00
                this[0x109] = 0x43
            }
            val s1 = ByteArray(64) { 0x11 }
            val m1 = ByteArray(64) { 0x22 }
            val v1 = ByteArray(64) { 0x33 }
            val c1 = byteArrayOf(0xA0.toByte(), 0xA1.toByte(), 0xA2.toByte(), 0xA3.toByte())
            val c2 = byteArrayOf(0xB0.toByte(), 0xB1.toByte(), 0xB2.toByte(), 0xB3.toByte())
            ZipOutputStream(FileOutputStream(tmpZip)).use { z ->
                fun put(name: String, data: ByteArray) {
                    z.putNextEntry(ZipEntry(name)); z.write(data); z.closeEntry()
                }
                put("043-p1.rom", p1); put("043-s1.rom", s1); put("043-m1.rom", m1)
                put("043-v1.rom", v1); put("043-c1.rom", c1); put("043-c2.rom", c2)
            }
            assertTrue(NeoGeoZipConverter.convertZipToNeo(tmpZip, tmpNeo, "3 Count Bout"))
            val out = tmpNeo.readBytes()
            assertEquals(4096 + 512 + 64 + 64 + 64 + 8, out.size)
            assertEquals('N'.code.toByte(), out[0])
            assertEquals('E'.code.toByte(), out[1])
            assertEquals('O'.code.toByte(), out[2])
            assertEquals(0x01.toByte(), out[3])
            val hdr = ByteBuffer.wrap(out, 4, 40).order(ByteOrder.LITTLE_ENDIAN)
            assertEquals(512, hdr.int) // PSize
            assertEquals(64, hdr.int)  // SSize
            assertEquals(64, hdr.int)  // MSize
            assertEquals(64, hdr.int)  // V1Size
            assertEquals(0, hdr.int)   // V2Size
            assertEquals(8, hdr.int)   // CSize
            hdr.int; hdr.int; hdr.int  // Year, Genre, Screenshot
            assertEquals(0x0043, hdr.int) // NGH
            // P1 was 16-bit byte-swapped from "NEO-GE" to "EN-OEG"
            assertEquals('E'.code.toByte(), out[4096 + 0x100])
            assertEquals('N'.code.toByte(), out[4096 + 0x101])
            // C-ROM interleaved: [c1[0], c2[0], c1[1], c2[1], ...]
            val cOff = 4096 + 512 + 64 + 64 + 64
            assertEquals(0xA0.toByte(), out[cOff + 0])
            assertEquals(0xB0.toByte(), out[cOff + 1])
            assertEquals(0xA1.toByte(), out[cOff + 2])
            assertEquals(0xB1.toByte(), out[cOff + 3])
        } finally {
            tmpZip.delete()
            tmpNeo.delete()
        }
    }

    @Test
    fun gamepadVendorAutoDetectionRecognizesMajorVendors() {
        assertEquals(ControllerVendor.XBOX, GamepadProfiles.detectVendor(0x045E, 0x02EA, "Xbox Wireless Controller"))
        assertEquals(ControllerVendor.PLAYSTATION, GamepadProfiles.detectVendor(0x054C, 0x0CE6, "DualSense Wireless Controller"))
        assertEquals(ControllerVendor.NINTENDO, GamepadProfiles.detectVendor(0x057E, 0x2009, "Pro Controller"))
        assertEquals(ControllerVendor.EIGHT_BIT_DO, GamepadProfiles.detectVendor(0x2DC8, 0x6101, "8BitDo Pro 2"))
        assertEquals(ControllerVendor.LOGITECH, GamepadProfiles.detectVendor(0x046D, 0xC21D, "Logitech Gamepad F310"))
        assertEquals(ControllerVendor.GENERIC, GamepadProfiles.detectVendor(0x1234, 0x5678, "Generic USB Pad"))
    }

    @Test
    fun radialAnalogTuningAppliesDeadzoneCurveAndInversion() {
        val linear = AnalogTuning(deadzone = 0.2f, curve = AnalogTuning.CURVE_LINEAR)
        // Inside radial deadzone -> (0, 0)
        val inside = GamepadProfiles.applyRadialStick(0.12f, 0.12f, linear, isRight = false)
        assertEquals(0f, inside.first, 0.0001f)
        assertEquals(0f, inside.second, 0.0001f)

        // Outside deadzone: smooth curve < linear < sharp curve at midpoint
        val midLinear = GamepadProfiles.applyRadialStick(0.6f, 0f, linear, isRight = false).first
        val midSmooth = GamepadProfiles.applyRadialStick(
            0.6f, 0f, linear.copy(curve = AnalogTuning.CURVE_SMOOTH), isRight = false
        ).first
        val midSharp = GamepadProfiles.applyRadialStick(
            0.6f, 0f, linear.copy(curve = AnalogTuning.CURVE_SHARP), isRight = false
        ).first
        assertTrue(midSmooth < midLinear)
        assertTrue(midLinear < midSharp)

        // Right-stick Y inversion flips Y sign only on right stick
        val inverted = GamepadProfiles.applyRadialStick(
            0f, 0.8f, linear.copy(invertRightY = true), isRight = true
        )
        assertTrue(inverted.second < -0.5f)
        val leftUnchanged = GamepadProfiles.applyRadialStick(
            0f, 0.8f, linear.copy(invertRightY = true), isRight = false
        )
        assertTrue(leftUnchanged.second > 0.5f)
    }

    @Test
    fun triggerNormalizationHandlesXInputAndDirectInputRanges() {
        assertEquals(0f, GamepadProfiles.normalizeTrigger(0f, 0f, 1f), 0.001f)
        assertEquals(0.5f, GamepadProfiles.normalizeTrigger(0.5f, 0f, 1f), 0.001f)
        // DirectInput trigger resting at -1.0 -> 0.0 normalized; center 0.0 -> 0.5; full +1.0 -> 1.0
        assertEquals(0f, GamepadProfiles.normalizeTrigger(-1f, -1f, 1f), 0.001f)
        assertEquals(0.5f, GamepadProfiles.normalizeTrigger(0f, -1f, 1f), 0.001f)
        assertEquals(1f, GamepadProfiles.normalizeTrigger(1f, -1f, 1f), 0.001f)
    }

    @Test
    fun keyboardMappingAndPspRightStickVirtualKeysWork() {
        assertEquals(KeyEvent.KEYCODE_DPAD_UP, GamepadProfiles.keyboardToRetroKey(KeyEvent.KEYCODE_W))
        assertEquals(KeyEvent.KEYCODE_BUTTON_B, GamepadProfiles.keyboardToRetroKey(KeyEvent.KEYCODE_Z))
        assertEquals(KeyEvent.KEYCODE_BUTTON_A, GamepadProfiles.keyboardToRetroKey(KeyEvent.KEYCODE_X))
        assertEquals(KeyEvent.KEYCODE_BUTTON_START, GamepadProfiles.keyboardToRetroKey(KeyEvent.KEYCODE_ENTER))
        assertNull(GamepadProfiles.keyboardToRetroKey(KeyEvent.KEYCODE_F12))

        assertEquals(
            setOf(KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_UP),
            GamepadProfiles.pspRightStickVirtualKeys(-0.8f, -0.8f, GamepadProfiles.PRESET_PSP_RSTICK_DPAD)
        )
        assertEquals(
            setOf(KeyEvent.KEYCODE_BUTTON_A, KeyEvent.KEYCODE_BUTTON_B),
            GamepadProfiles.pspRightStickVirtualKeys(0.9f, 0.9f, GamepadProfiles.PRESET_PSP_RSTICK_FACE)
        )
        assertTrue(
            GamepadProfiles.pspRightStickVirtualKeys(0.9f, 0.9f, GamepadProfiles.PRESET_DEFAULT).isEmpty()
        )
    }

    @Test
    fun extendedGenesisAndNumberedCanonicalKeysMapCleanly() {
        assertEquals(KeyEvent.KEYCODE_BUTTON_X, GamepadInput.canonicalKey(KeyEvent.KEYCODE_BUTTON_C))
        assertEquals(KeyEvent.KEYCODE_BUTTON_Y, GamepadInput.canonicalKey(KeyEvent.KEYCODE_BUTTON_Z))
        assertEquals(KeyEvent.KEYCODE_BUTTON_SELECT, GamepadInput.canonicalKey(KeyEvent.KEYCODE_BUTTON_9))
        assertEquals(KeyEvent.KEYCODE_BUTTON_START, GamepadInput.canonicalKey(KeyEvent.KEYCODE_BUTTON_10))
        assertEquals(KeyEvent.KEYCODE_BUTTON_THUMBL, GamepadInput.canonicalKey(KeyEvent.KEYCODE_BUTTON_11))
        assertEquals(KeyEvent.KEYCODE_BUTTON_THUMBR, GamepadInput.canonicalKey(KeyEvent.KEYCODE_BUTTON_12))
        assertEquals(
            KeyEvent.KEYCODE_BUTTON_R2,
            GamepadInput.mappedKey(
                KeyEvent.KEYCODE_BUTTON_A,
                SettingsData.GAMEPAD_CUSTOM,
                mapOf(KeyEvent.KEYCODE_BUTTON_A to KeyEvent.KEYCODE_BUTTON_R2)
            )
        )
    }

    @Test
    fun turboEngineOscillatesAndReleasesCleanly() = runBlocking {
        val events = mutableListOf<Triple<Int, Int, Boolean>>()
        val engine = TurboEngine(this) { port, key, pressed ->
            events += Triple(port, key, pressed)
        }
        engine.rateHz = 20
        engine.turboKeys = setOf(KeyEvent.KEYCODE_BUTTON_A)
        assertTrue(engine.isTurboKey(KeyEvent.KEYCODE_BUTTON_A))
        assertFalse(engine.isTurboKey(KeyEvent.KEYCODE_BUTTON_B))

        assertTrue(engine.onKey(0, KeyEvent.KEYCODE_BUTTON_A, true))
        delay(140L)
        assertTrue(events.any { it.third })
        assertTrue(events.any { !it.third })

        engine.clear()
        assertFalse(events.last().third)
    }

    @Test
    fun phonePadQualityGradesLatencyCleanly() {
        assertEquals(PhonePadQuality.Level.EXCELLENT, PhonePadQuality.from(12, 0).level)
        assertEquals(PhonePadQuality.Level.GOOD, PhonePadQuality.from(40, 2).level)
        assertEquals(PhonePadQuality.Level.FAIR, PhonePadQuality.from(85, 6).level)
        assertEquals(PhonePadQuality.Level.POOR, PhonePadQuality.from(150, 20).level)
    }
}
