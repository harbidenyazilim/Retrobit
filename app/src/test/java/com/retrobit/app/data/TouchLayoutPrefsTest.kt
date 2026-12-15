package com.retrobit.app.data

import com.retrobit.app.ui.player.touchControlsVisible
import com.retrobit.app.ui.player.touchLandscapeInset
import com.retrobit.app.ui.player.touchPadElementIds
import com.retrobit.app.ui.player.touchScreenAspect
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TouchLayoutPrefsTest {
    @Test fun consoleColoursFollowEntitlementWithoutChangingTheSavedLayout() {
        val prefs = SettingsData(touchTheme = SettingsData.TOUCH_THEME_MINIMAL,
            touchConsoleThemes = mapOf("ps1" to SettingsData.TOUCH_THEME_CONSOLE))
        assertEquals(SettingsData.TOUCH_THEME_MINIMAL, prefs.touchThemeFor("ps1"))
        val supporter = prefs.copy(supporterUnlocked = true)
        assertEquals(SettingsData.TOUCH_THEME_CONSOLE, supporter.touchThemeFor("ps1"))
        assertEquals(SettingsData.TOUCH_THEME_MINIMAL, supporter.touchThemeFor("nes"))
        assertEquals(SettingsData.TOUCH_THEME_MINIMAL, SettingsData().touchThemeFor("nes"))
    }
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    @Test fun phonePadSerializationKeepsConsoleVariantsMenuAndOrientationsIndependent() {
        val edited = TouchOrientationLayout(elements = mapOf(
            TouchElementIds.MENU to TouchElementPref(dx = 12f),
            "rewind" to TouchElementPref(dy = 8f),
            TouchElementIds.face("A") to TouchElementPref(scale = 1.2f)
        ), buttonScale = 1.1f)
        val keys = listOf(PhonePadLayoutStore.key("gb", "", false),
            PhonePadLayoutStore.key("gb", "gbc", false), PhonePadLayoutStore.key("genesis", "gg", false),
            PhonePadLayoutStore.key("genesis", "sms", false), PhonePadLayoutStore.key("genesis", "", false),
            PhonePadLayoutStore.key("generic", "gbc", true))
        assertEquals(6, keys.distinct().size)
        assertEquals("menu", keys.last())
        assertEquals("gb/gbc", PhonePadLayoutStore.key("GB", "GBC", false))
        var stored = emptyMap<String, TouchConsoleLayout>()
        keys.forEachIndexed { i, key ->
            stored = PhonePadLayoutCodec.updated(stored, key, false,
                edited.copy(elements = edited.elements + (TouchElementIds.DPAD to TouchElementPref(dx = i.toFloat()))))
        }
        stored = PhonePadLayoutCodec.updated(stored, keys.first(), true, edited)
        val decoded = PhonePadLayoutCodec.decode(PhonePadLayoutCodec.encode(stored))!!
        assertEquals(stored, decoded)
        val settings = SettingsData(phonePadLayouts = decoded,
            touchLayouts = mapOf("gb" to TouchConsoleLayout(landscape = TouchOrientationLayout(buttonScale = 0.7f))))
        assertEquals(edited.forPhonePad(), settings.phonePadLayout("gb", "", false, true))
        assertEquals(1f, settings.phonePadLayout("gb", "gbc", false, false).pref(TouchElementIds.DPAD).dx, 0f)
        assertEquals(5f, settings.phonePadLayout("generic", "", true, false).pref(TouchElementIds.DPAD).dx, 0f)
        assertTrue(settings.phonePadLayout("nes", "", false, false).isEmpty)
        assertEquals(0.7f, settings.touchLayout("gb", false).buttonScale, 0f)
        assertEquals(SettingsData.TOUCH_THEME_MINIMAL, settings.touchThemeFor("gb"))
        val reset = PhonePadLayoutCodec.updated(decoded, keys.first(), false, TouchOrientationLayout())
        assertEquals(edited.forPhonePad(), reset.getValue(keys.first()).portrait)
        assertTrue(reset.getValue(keys.first()).landscape.isEmpty)
        assertEquals(decoded.getValue(keys[1]), reset.getValue(keys[1]))
    }

    @Test fun phonePadIgnoresLegacyRewindEntriesWithoutDeletingOtherControls() {
        val legacy = TouchOrientationLayout(elements = mapOf(
            "rewind" to TouchElementPref(dx = 30f),
            TouchElementIds.MENU to TouchElementPref(dx = 12f)
        ))
        val stored = PhonePadLayoutCodec.encode(mapOf("gb/" to TouchConsoleLayout(landscape = legacy)))
        val decoded = PhonePadLayoutCodec.decode(stored)!!
        assertFalse("rewind" in decoded.getValue("gb/").landscape.elements)
        assertEquals(12f, decoded.getValue("gb/").landscape.pref(TouchElementIds.MENU).dx, 0f)
    }

    @Test fun phonePadDraftResetCancelAndSaveNeverMutateTheOriginal() {
        val saved = TouchOrientationLayout(elements = mapOf(TouchElementIds.DPAD to TouchElementPref(dx = 20f)))
        val editor = PhonePadLayoutEditor(saved).move(TouchElementIds.DPAD, 5f, -8f)
            .resize(TouchElementIds.MENU, 1.4f).resize(null, 1.2f)
        assertEquals(saved, editor.finish(save = false))
        assertEquals(20f, saved.pref(TouchElementIds.DPAD).dx, 0f)
        assertEquals(25f, editor.finish(save = true).pref(TouchElementIds.DPAD).dx, 0f)
        assertEquals(1.4f, editor.finish(save = true).pref(TouchElementIds.MENU).scale, 0f)
        val reset = editor.reset()
        assertTrue(reset.finish(save = true).isEmpty)
        assertEquals(saved, reset.finish(save = false))
    }

    @Test fun phonePadCodecRejectsCorruptAndFutureStoresAndIgnoresOverlayOnlyFields() {
        assertEquals(emptyMap<String, TouchConsoleLayout>(), PhonePadLayoutCodec.decode(""))
        assertEquals(null, PhonePadLayoutCodec.decode("broken"))
        assertEquals(null, PhonePadLayoutCodec.decode("""{"version":2,"layouts":{}}"""))
        assertEquals(emptyMap<String, TouchConsoleLayout>(), PhonePadLayoutCodec.decode("{}"))
        val overlay = TouchOrientationLayout(elements = mapOf(
            TouchElementIds.SCREEN to TouchElementPref(dx = 20f),
            TouchElementIds.EXIT to TouchElementPref(dx = 12f),
            TouchElementIds.DPAD to TouchElementPref(dx = Float.NaN, dy = Float.POSITIVE_INFINITY, scale = Float.NaN),
            TouchElementIds.MENU to TouchElementPref(alpha = 0.2f)
        ), opacity = 0.3f, deckFraction = 0.58f, enabledButtons = TouchElementIds.OPTIONAL,
            profile = TouchLayoutProfiles.DIGITAL, buttonScale = Float.NaN)
        val phonePad = overlay.forPhonePad()
        assertFalse(phonePad.elements.containsKey(TouchElementIds.SCREEN))
        assertFalse(phonePad.elements.containsKey(TouchElementIds.EXIT))
        assertFalse(phonePad.elements.containsKey(TouchElementIds.DPAD))
        assertEquals(0.3f, phonePad.opacity, 0.001f)
        assertEquals(0.25f, phonePad.pref(TouchElementIds.MENU).alpha, 0.001f)
        assertEquals(TouchOrientationLayout().deckFraction, phonePad.deckFraction, 0.001f)
        assertTrue(phonePad.enabledButtons.isEmpty())
        assertEquals("", phonePad.profile)
        assertFalse(overlay.isEmpty)
    }

    @Test fun orientationPicksTheMatchingSide() {
        val landscape = TouchOrientationLayout(mapOf(TouchElementIds.DPAD to TouchElementPref(dx = 10f)))
        val portrait = TouchOrientationLayout(mapOf(TouchElementIds.DPAD to TouchElementPref(dy = 20f)))
        val layout = TouchConsoleLayout(landscape = landscape, portrait = portrait)
        assertEquals(landscape, layout.orientation(portrait = false))
        assertEquals(portrait, layout.orientation(portrait = true))
        assertEquals(portrait, layout.withOrientation(true, portrait).orientation(true))
    }

    @Test fun sanitizeClampsValuesAndDropsDefaults() {
        val layout = TouchOrientationLayout(
            mapOf(
                TouchElementIds.DPAD to TouchElementPref(dx = 9000f, dy = -9000f, scale = 5f, alpha = 0f),
                TouchElementIds.STICK to TouchElementPref()
            )
        ).sanitized()
        val dpad = layout.elements.getValue(TouchElementIds.DPAD)
        assertEquals(4096f, dpad.dx)
        assertEquals(-4096f, dpad.dy)
        assertEquals(1.5f, dpad.scale)
        assertEquals(0.2f, dpad.alpha)
        assertFalse(layout.elements.containsKey(TouchElementIds.STICK))
    }

    @Test fun storeRoundTripsAndKeepsOnlyCustomConsoleSides() {
        val store = TouchLayoutStore(
            consoles = mapOf(
                "nes" to TouchConsoleLayout(
                    landscape = TouchOrientationLayout(
                        mapOf(TouchElementIds.FACE to TouchElementPref(dx = 12f, alpha = 0.6f))
                    )
                ),
                "psx" to TouchConsoleLayout(portrait = TouchOrientationLayout())
            )
        )
        val decoded = json.decodeFromString(
            TouchLayoutStore.serializer(),
            json.encodeToString(TouchLayoutStore.serializer(), store)
        )
        assertEquals(store, decoded)
        assertEquals(TouchLayoutStore.CURRENT_VERSION, decoded.version)
        assertFalse(decoded.consoles.getValue("nes").landscape.isEmpty)
        assertTrue(decoded.consoles.getValue("nes").portrait.isEmpty)
        assertTrue(decoded.consoles.getValue("psx").orientation(false).isEmpty)
    }

    @Test fun portableFileDefaultsStayReadable() {
        val file = json.decodeFromString(TouchLayoutFile.serializer(), "{}")
        assertEquals(TouchLayoutStore.CURRENT_VERSION, file.version)
        assertFalse(file.portrait)
        assertTrue(file.elements.isEmpty())
        assertEquals(emptySet<String>(), file.enabledButtons)
    }

    @Test fun settingsAccessorReturnsEmptyForUnknownConsole() {
        assertEquals(
            TouchOrientationLayout(),
            SettingsData().touchLayout("unknown", portrait = false)
        )
        val known = SettingsData(
            touchLayouts = mapOf(
                "nes" to TouchConsoleLayout(
                    portrait = TouchOrientationLayout(mapOf(TouchElementIds.DPAD to TouchElementPref(dy = 40f)))
                )
            )
        )
        assertEquals(40f, known.touchLayout("nes", portrait = true).pref(TouchElementIds.DPAD).dy)
        assertTrue(known.touchLayout("nes", portrait = false).isEmpty)
    }

    @Test fun oldPortableFileUsesFactoryDeckAndKeepsOffsets() {
        val old = """{"version":1,"consoleId":"nes","portrait":true,"elements":{"dpad":{"dx":23}}}"""
        val file = json.decodeFromString(TouchLayoutFile.serializer(), old)
        assertEquals(23f, file.elements.getValue(TouchElementIds.DPAD).dx)
        assertEquals(0.42f, file.deckFraction)
        assertEquals(1f, file.buttonScale)
        assertEquals(1f, file.opacity)
        assertEquals(emptySet<String>(), file.enabledButtons)
    }

    @Test fun panelOnlyEditSurvivesRoundTripAndLeavesOtherSideIntact() {
        val side = TouchOrientationLayout(opacity = 0.55f)
        val upright = TouchOrientationLayout(buttonScale = 1.2f, deckFraction = 0.5f)
        val layout = TouchConsoleLayout(landscape = side).withOrientation(true, upright).sanitized()
        val decoded = json.decodeFromString(TouchConsoleLayout.serializer(),
            json.encodeToString(TouchConsoleLayout.serializer(), layout))
        assertEquals(side, decoded.landscape)
        assertEquals(upright, decoded.portrait)
        assertFalse(decoded.portrait.isEmpty)
        assertTrue(decoded.withOrientation(true, TouchOrientationLayout()).portrait.isEmpty)
    }

    @Test fun consoleThemeOverridesOnlyTheChosenConsole() {
        val settings = SettingsData(supporterUnlocked = true, touchTheme = "minimal", touchConsoleThemes = mapOf("snes" to "console"))
        assertEquals("minimal", settings.touchThemeFor("gb"))
        assertEquals("console", settings.touchThemeFor("snes"))
    }

    @Test fun enabledButtonsAloneMakeAnOrientationNonEmpty() {
        assertEquals(emptySet<String>(), TouchOrientationLayout().enabledButtons)
        assertTrue(TouchOrientationLayout().isEmpty)
        for (id in TouchElementIds.OPTIONAL) {
            val layout = TouchOrientationLayout(enabledButtons = setOf(id)).sanitized()
            assertEquals(setOf(id), layout.enabledButtons)
            assertTrue(layout.elements.isEmpty())
            assertFalse(layout.isEmpty)
            assertFalse(TouchConsoleLayout(portrait = layout).isEmpty)
        }
    }

    @Test fun enabledButtonsSanitizationIntersectsOnlyOptionalIds() {
        val invalid = setOf(TouchElementIds.SCREEN, TouchElementIds.DPAD, TouchElementIds.MENU,
            TouchElementIds.key("A"), "unknown")
        val original = TouchOrientationLayout(enabledButtons = TouchElementIds.OPTIONAL + invalid)
        val sanitized = original.sanitized()
        assertEquals(TouchElementIds.OPTIONAL, sanitized.enabledButtons)
        assertEquals(sanitized, sanitized.sanitized())
        assertTrue(original.enabledButtons.containsAll(invalid))
        assertTrue(TouchOrientationLayout(enabledButtons = invalid).sanitized().isEmpty)
    }

    @Test fun enabledButtonsDecodeAsASetAndRoundTrip() {
        val encoded = """{"enabledButtons":["quickSave","fastForward","quickSave"]}"""
        val layout = json.decodeFromString(TouchOrientationLayout.serializer(), encoded)
        assertEquals(setOf(TouchElementIds.QUICK_SAVE, TouchElementIds.FAST_FORWARD), layout.enabledButtons)
        assertEquals(layout, json.decodeFromString(TouchOrientationLayout.serializer(),
            json.encodeToString(TouchOrientationLayout.serializer(), layout)))
    }

    @Test fun versionOnePortableFileRoundTripsScreenAndOptionalButtons() {
        val file = TouchLayoutFile(
            version = 1,
            consoleId = "gba",
            portrait = true,
            elements = mapOf(
                TouchElementIds.SCREEN to TouchElementPref(dx = 14f, dy = -20f, scale = 0.7f),
                TouchElementIds.QUICK_SAVE to TouchElementPref(dx = -16f, alpha = 0.6f)
            ),
            buttonScale = 1.2f,
            opacity = 0.55f,
            deckFraction = 0.5f,
            enabledButtons = TouchElementIds.OPTIONAL
        )
        val decoded = json.decodeFromString(TouchLayoutFile.serializer(),
            json.encodeToString(TouchLayoutFile.serializer(), file))
        assertEquals(file, decoded)
        assertEquals(1, decoded.version)
        assertEquals(TouchElementIds.OPTIONAL, decoded.enabledButtons)
        assertEquals(0.7f, decoded.elements.getValue(TouchElementIds.SCREEN).scale, 0f)
    }

    @Test fun legacyOrientationJsonDefaultsToDisabledOptionalButtons() {
        val old = """{"elements":{"dpad":{"dx":23}}}"""
        val layout = json.decodeFromString(TouchOrientationLayout.serializer(), old)
        assertEquals(emptySet<String>(), layout.enabledButtons)
        assertEquals(23f, layout.pref(TouchElementIds.DPAD).dx, 0f)
        assertEquals(TouchElementPref(), layout.pref(TouchElementIds.SCREEN))
        assertEquals(0.42f, layout.deckFraction, 0f)
        assertEquals(1f, layout.buttonScale, 0f)
        assertEquals(1f, layout.opacity, 0f)
    }

    @Test fun legacyStoreJsonDefaultsBothOrientationsIndependently() {
        val old = """{"version":1,"consoles":{"nes":{"landscape":{"elements":{"dpad":{"dx":23}}}}}}"""
        val store = json.decodeFromString(TouchLayoutStore.serializer(), old)
        val layout = store.consoles.getValue("nes")
        assertEquals(1, store.version)
        assertTrue(layout.landscape.enabledButtons.isEmpty())
        assertTrue(layout.portrait.enabledButtons.isEmpty())
        assertEquals(23f, layout.landscape.pref(TouchElementIds.DPAD).dx, 0f)
        assertTrue(layout.portrait.isEmpty)
    }

    @Test fun screenAndEnabledButtonsRemainIndependentAcrossOrientations() {
        val landscape = TouchOrientationLayout(
            elements = mapOf(TouchElementIds.SCREEN to TouchElementPref(dx = 12f)),
            enabledButtons = setOf(TouchElementIds.FAST_FORWARD)
        )
        val portrait = TouchOrientationLayout(
            elements = mapOf(TouchElementIds.SCREEN to TouchElementPref(dy = -24f, scale = 0.7f)),
            enabledButtons = setOf(TouchElementIds.QUICK_SAVE, TouchElementIds.QUICK_LOAD)
        )
        val layout = TouchConsoleLayout(landscape = landscape).withOrientation(true, portrait).sanitized()
        val decoded = json.decodeFromString(TouchConsoleLayout.serializer(),
            json.encodeToString(TouchConsoleLayout.serializer(), layout))
        assertEquals(landscape, decoded.orientation(false))
        assertEquals(portrait, decoded.orientation(true))
        val changed = decoded.withOrientation(false, landscape.copy(enabledButtons = emptySet())).sanitized()
        assertEquals(portrait, changed.portrait)
        assertTrue(changed.landscape.enabledButtons.isEmpty())
        val reset = decoded.withOrientation(true, TouchOrientationLayout())
        assertEquals(landscape, reset.landscape)
        assertTrue(reset.portrait.isEmpty)
    }

    @Test fun profileOnlyEditMakesAnOrientationNonEmpty() {
        assertEquals("", TouchOrientationLayout().profile)
        assertTrue(TouchOrientationLayout().isEmpty)
        for (profile in TouchLayoutProfiles.SUPPORTED) {
            val layout = TouchOrientationLayout(profile = profile).sanitized()
            assertEquals(profile, layout.profile)
            assertTrue(layout.elements.isEmpty())
            assertFalse(layout.isEmpty)
            assertFalse(TouchConsoleLayout(landscape = layout).isEmpty)
            assertFalse(TouchConsoleLayout(portrait = layout).isEmpty)
        }
    }

    @Test fun profileSanitizationKeepsOnlyKnownValuesWithoutChangingGeometry() {
        val original = TouchOrientationLayout(
            elements = mapOf(TouchElementIds.SCREEN to TouchElementPref(dx = 12f, scale = 0.7f)),
            buttonScale = 1.2f, opacity = 0.55f, deckFraction = 0.5f,
            enabledButtons = setOf(TouchElementIds.QUICK_SAVE)
        )
        for (profile in TouchLayoutProfiles.SUPPORTED + "") {
            val layout = original.copy(profile = profile)
            assertEquals(layout, layout.sanitized())
            assertEquals(layout, layout.sanitized().sanitized())
        }
        for (profile in listOf("unknown", "Digital", "threebutton", "dualAnalog", "sixButton")) {
            assertEquals(original, original.copy(profile = profile).sanitized())
            assertTrue(TouchOrientationLayout(profile = profile).sanitized().isEmpty)
        }
    }

    @Test fun versionOneLayoutsWithoutProfileUseTheDefaultIndependently() {
        val file = json.decodeFromString(TouchLayoutFile.serializer(),
            """{"version":1,"consoleId":"ps1","portrait":true,"elements":{"stick":{"dx":23}}}""")
        assertEquals("", file.profile)
        assertEquals(23f, file.elements.getValue(TouchElementIds.STICK).dx, 0f)
        assertEquals("", json.decodeFromString(TouchLayoutFile.serializer(), "{}").profile)
        assertEquals("", json.decodeFromString(TouchOrientationLayout.serializer(), "{}").profile)
        val store = json.decodeFromString(TouchLayoutStore.serializer(),
            """{"version":1,"consoles":{"ps1":{"landscape":{"elements":{"rightStick":{"dy":20}}}},"genesis":{"portrait":{"elements":{"face.Z":{"dx":12}}}}}}""")
        assertEquals(1, store.version)
        for (console in store.consoles.values) {
            assertEquals("", console.landscape.profile)
            assertEquals("", console.portrait.profile)
        }
        assertEquals(20f, store.consoles.getValue("ps1").landscape.pref(TouchElementIds.RIGHT_STICK).dy, 0f)
        assertEquals(12f, store.consoles.getValue("genesis").portrait.pref(TouchElementIds.face("Z")).dx, 0f)
        assertTrue(store.consoles.getValue("ps1").portrait.isEmpty)
        assertTrue(store.consoles.getValue("genesis").landscape.isEmpty)
    }

    @Test fun versionOnePortableFilesRoundTripProfilesAndGeometry() {
        for ((consoleId, profile) in listOf("ps1" to TouchLayoutProfiles.DIGITAL,
            "genesis" to TouchLayoutProfiles.THREE_BUTTON)) {
            for (portrait in listOf(false, true)) {
                val layout = TouchOrientationLayout(
                    elements = mapOf(
                        TouchElementIds.SCREEN to TouchElementPref(dx = 14f, dy = -20f, scale = 0.7f),
                        TouchElementIds.FACE to TouchElementPref(dx = -16f, alpha = 0.6f)
                    ),
                    buttonScale = 1.2f, opacity = 0.55f, deckFraction = 0.5f,
                    enabledButtons = TouchElementIds.OPTIONAL, profile = profile
                )
                val file = TouchLayoutFile(consoleId = consoleId, portrait = portrait,
                    elements = layout.elements, buttonScale = layout.buttonScale, opacity = layout.opacity,
                    deckFraction = layout.deckFraction, enabledButtons = layout.enabledButtons, profile = layout.profile)
                val decoded = json.decodeFromString(TouchLayoutFile.serializer(),
                    json.encodeToString(TouchLayoutFile.serializer(), file))
                assertEquals(file, decoded)
                assertEquals(1, decoded.version)
                val imported = TouchOrientationLayout(decoded.elements, decoded.buttonScale, decoded.opacity,
                    decoded.deckFraction, decoded.enabledButtons, decoded.profile).sanitized()
                assertEquals(layout, imported)
            }
        }
        val unknown = json.decodeFromString(TouchLayoutFile.serializer(), """{"profile":"unknown"}""")
        assertTrue(TouchOrientationLayout(profile = unknown.profile).sanitized().isEmpty)
    }

    @Test fun storeRoundTripsProfileOnlyEditsAndKeepsOrientationsIndependent() {
        val store = TouchLayoutStore(consoles = mapOf(
            "ps1" to TouchConsoleLayout(landscape = TouchOrientationLayout(profile = TouchLayoutProfiles.DIGITAL)),
            "genesis" to TouchConsoleLayout(portrait = TouchOrientationLayout(profile = TouchLayoutProfiles.THREE_BUTTON))
        ))
        val decoded = json.decodeFromString(TouchLayoutStore.serializer(),
            json.encodeToString(TouchLayoutStore.serializer(), store))
        assertEquals(store, decoded)
        assertEquals(1, decoded.version)
        val ps1 = decoded.consoles.getValue("ps1").sanitized()
        val genesis = decoded.consoles.getValue("genesis").sanitized()
        assertFalse(ps1.landscape.isEmpty)
        assertTrue(ps1.portrait.isEmpty)
        assertTrue(genesis.landscape.isEmpty)
        assertFalse(genesis.portrait.isEmpty)
        val upright = TouchOrientationLayout(opacity = 0.55f)
        val edited = ps1.withOrientation(true, upright).sanitized()
        assertEquals(ps1.landscape, edited.landscape)
        assertEquals(upright, edited.portrait)
        val defaultLandscape = edited.withOrientation(false, edited.landscape.copy(profile = "")).sanitized()
        assertTrue(defaultLandscape.landscape.isEmpty)
        assertEquals(upright, defaultLandscape.portrait)
        assertEquals(genesis.portrait, genesis.withOrientation(false, upright).sanitized().portrait)
    }

    @Test fun switchingProfilesPreservesHiddenElementAndScreenPreferences() {
        val factoryProfile = TouchOrientationLayout(elements = mapOf(
            TouchElementIds.SCREEN to TouchElementPref(dx = 12f, scale = 0.7f),
            TouchElementIds.STICK to TouchElementPref(dx = 20f),
            TouchElementIds.RIGHT_STICK to TouchElementPref(dy = -18f),
            TouchElementIds.face("Z") to TouchElementPref(dx = -10f),
            TouchElementIds.key("MODE") to TouchElementPref(dy = 16f)
        ), buttonScale = 1.2f, opacity = 0.55f, deckFraction = 0.5f,
            enabledButtons = setOf(TouchElementIds.QUICK_LOAD))
        for (profile in TouchLayoutProfiles.SUPPORTED) {
            val switched = factoryProfile.copy(profile = profile).sanitized()
            assertEquals(factoryProfile.elements, switched.elements)
            assertEquals(factoryProfile, switched.copy(profile = "").sanitized())
            for (portrait in listOf(false, true)) {
                assertEquals(touchScreenBounds(400f, 800f, portrait, factoryProfile, 4f / 3f),
                    touchScreenBounds(400f, 800f, portrait, switched, 4f / 3f))
            }
        }
    }

    @Test fun connectedPadHidesTouchUnlessTheEyeRevealsIt() {
        assertTrue(touchControlsVisible(overlayVisible = true, padPresent = false, touchForced = false))
        assertFalse(touchControlsVisible(overlayVisible = true, padPresent = true, touchForced = false))
        assertTrue(touchControlsVisible(overlayVisible = true, padPresent = true, touchForced = true))
        assertFalse(touchControlsVisible(overlayVisible = true, padPresent = true, touchForced = false))
        for (pad in listOf(false, true)) {
            for (forced in listOf(false, true)) {
                // A hidden overlay (including TV mode) wins even over the eye override.
                assertFalse(touchControlsVisible(overlayVisible = false, padPresent = pad, touchForced = forced))
            }
        }
    }

    @Test fun gbaUsesGameBoyShellRailsButMinimalThemeKeepsTheFullStage() {
        assertEquals(0.20f, touchLandscapeInset("gba", "game.GBA", SettingsData.TOUCH_THEME_CONSOLE), 0f)
        assertEquals(touchLandscapeInset("gb", "game.gb", SettingsData.TOUCH_THEME_CONSOLE),
            touchLandscapeInset("gba", "game.gba", SettingsData.TOUCH_THEME_CONSOLE), 0f)
        assertEquals(0f, touchLandscapeInset("gba", "game.gba", SettingsData.TOUCH_THEME_MINIMAL), 0f)
        assertEquals(0f, touchLandscapeInset("nes", "game.nes", SettingsData.TOUCH_THEME_CONSOLE), 0f)
    }

    @Test fun gbaEditorListsOnlyTheABPairAndKeepsShouldersAndCustomPreferences() {
        val ids = touchPadElementIds("gba", "game.gba")
        assertEquals(setOf(TouchElementIds.face("A"), TouchElementIds.face("B")),
            ids.filter { it.startsWith("face.") }.toSet())
        assertTrue(ids.containsAll(setOf(TouchElementIds.LEFT, TouchElementIds.RIGHT,
            TouchElementIds.key("L"), TouchElementIds.key("R"),
            TouchElementIds.key("SELECT"), TouchElementIds.key("START"))))
        val custom = TouchOrientationLayout(elements = mapOf(
            TouchElementIds.FACE to TouchElementPref(dx = 12f, dy = -10f),
            TouchElementIds.face("A") to TouchElementPref(dx = 8f, scale = 0.8f),
            TouchElementIds.face("B") to TouchElementPref(dy = 6f),
            TouchElementIds.face("AB") to TouchElementPref(dx = 20f)
        ))
        val decoded = json.decodeFromString(TouchOrientationLayout.serializer(),
            json.encodeToString(TouchOrientationLayout.serializer(), custom))
        assertEquals(custom, decoded.sanitized())
        assertFalse(TouchElementIds.face("AB") in ids)
    }

    @Test fun gbaViewportKeepsThreeToTwoOnSmallPhonesAndTabletsWithScreenEdits() {
        for ((width, height) in listOf(320f to 480f, 480f to 320f, 360f to 640f,
            640f to 360f, 800f to 1280f, 1280f to 800f)) {
            val portrait = height > width
            val aspect = touchScreenAspect("gba", "game.GBA")
            assertEquals(3f / 2f, aspect, 0f)
            for (theme in listOf(SettingsData.TOUCH_THEME_CONSOLE, SettingsData.TOUCH_THEME_MINIMAL)) {
                val inset = if (portrait) 0f else touchLandscapeInset("gba", "game.gba", theme)
                for (custom in listOf(TouchOrientationLayout(), TouchOrientationLayout(
                    elements = mapOf(TouchElementIds.SCREEN to TouchElementPref(dx = 12f, dy = -10f, scale = 0.7f)),
                    deckFraction = 0.58f))) {
                    val bounds = touchScreenBounds(width, height, portrait, custom, aspect, inset)
                    val band = if (portrait) height * (1f - custom.deckFraction) else height
                    assertTrue(bounds.width > 0f && bounds.height > 0f)
                    assertTrue(bounds.left >= 0f && bounds.top >= 0f)
                    assertTrue(bounds.left + bounds.width <= width + 0.001f)
                    assertTrue(bounds.top + bounds.height <= band + 0.001f)
                    assertEquals(aspect, bounds.width / bounds.height, 0.001f)
                    if (custom.isEmpty) {
                        assertEquals(width / 2f, bounds.left + bounds.width / 2f, 0.001f)
                        assertTrue(bounds.left >= width * inset - 0.001f)
                        assertTrue(bounds.left + bounds.width <= width * (1f - inset) + 0.001f)
                    }
                }
            }
        }
    }

    @Test fun portraitFactoryScreenIsCenteredAbovePoint42Deck() {
        val layout = TouchOrientationLayout()
        val bounds = touchScreenBounds(400f, 800f, true, layout, 4f / 3f)
        assertEquals(0.42f, layout.deckFraction, 0f)
        assertEquals(400f, bounds.width, 0.001f)
        assertEquals(300f, bounds.height, 0.001f)
        assertEquals(0f, bounds.left, 0.001f)
        assertEquals(82f, bounds.top, 0.001f)
        assertEquals(200f, bounds.left + bounds.width / 2f, 0.001f)
        assertEquals(232f, bounds.top + bounds.height / 2f, 0.001f)
    }

    @Test fun screenOffsetsMoveTheScreenWithoutUsingPadOffsets() {
        val centered = TouchOrientationLayout(
            elements = mapOf(TouchElementIds.SCREEN to TouchElementPref(scale = 0.7f))
        )
        val moved = centered.copy(elements = centered.elements + mapOf(
            TouchElementIds.SCREEN to TouchElementPref(dx = 20f, dy = -30f, scale = 0.7f),
            TouchElementIds.DPAD to TouchElementPref(dx = 4096f, dy = 4096f)
        ))
        val before = touchScreenBounds(400f, 800f, true, centered, 4f / 3f)
        val after = touchScreenBounds(400f, 800f, true, moved, 4f / 3f)
        assertEquals(before.left + 20f, after.left, 0.001f)
        assertEquals(before.top - 30f, after.top, 0.001f)
        assertEquals(before.width, after.width, 0.001f)
        assertEquals(before.height, after.height, 0.001f)
        assertEquals(after, touchScreenBounds(400f, 800f, true,
            moved.copy(elements = moved.elements - TouchElementIds.DPAD), 4f / 3f))
    }

    @Test fun screenOffsetsClampAtBothEdgesOfThePortraitBand() {
        val band = 800f * (1f - 0.42f)
        for (offset in listOf(-4096f, 4096f)) {
            val layout = TouchOrientationLayout(elements = mapOf(
                TouchElementIds.SCREEN to TouchElementPref(dx = offset, dy = offset, scale = 0.7f)
            ))
            val bounds = touchScreenBounds(400f, 800f, true, layout, 4f / 3f)
            assertEquals(if (offset < 0f) 0f else 400f - bounds.width, bounds.left, 0.001f)
            assertEquals(if (offset < 0f) 0f else band - bounds.height, bounds.top, 0.001f)
        }
    }

    @Test fun sideInsetReducesAndCentersTheLandscapeScreen() {
        val layout = TouchOrientationLayout()
        val full = touchScreenBounds(1000f, 600f, false, layout, 16f / 9f)
        assertEquals(full, touchScreenBounds(1000f, 600f, false, layout, 16f / 9f, sideInset = 0f))
        val inset = touchScreenBounds(1000f, 600f, false, layout, 16f / 9f, sideInset = 0.1f)
        assertTrue(inset.width < full.width)
        assertEquals(800f, inset.width, 0.001f)
        assertEquals(450f, inset.height, 0.001f)
        assertEquals(100f, inset.left, 0.001f)
        assertEquals(75f, inset.top, 0.001f)
    }

    @Test fun pointSevenScreenScaleShrinksAndRecentersTheFittedScreen() {
        val factory = TouchOrientationLayout()
        val full = touchScreenBounds(400f, 800f, true, factory, 4f / 3f)
        val smaller = factory.copy(elements = mapOf(
            TouchElementIds.SCREEN to TouchElementPref(scale = 0.7f)
        ))
        val bounds = touchScreenBounds(400f, 800f, true, smaller, 4f / 3f)
        assertEquals(full.width * 0.7f, bounds.width, 0.001f)
        assertEquals(full.height * 0.7f, bounds.height, 0.001f)
        assertEquals(60f, bounds.left, 0.001f)
        assertEquals(127f, bounds.top, 0.001f)
    }

    @Test fun screenBoundsStayContainedAcrossAspectsScalesAndOrientations() {
        val viewports = listOf(400f to 800f, 800f to 400f, 1920f to 1080f)
        val offsets = listOf(-4096f to 4096f, 0f to 0f, 4096f to -4096f)
        for ((width, height) in viewports) {
            val portrait = height > width
            for (aspect in listOf(4f / 3f, 16f / 9f, 2f / 3f)) {
                for (scale in listOf(0.7f, 1f, 1.5f)) {
                    for ((dx, dy) in offsets) {
                        for (deck in listOf(0.30f, 0.42f, 0.58f)) {
                            for (inset in listOf(0f, 0.1f)) {
                                val layout = TouchOrientationLayout(
                                    elements = mapOf(TouchElementIds.SCREEN to TouchElementPref(dx, dy, scale)),
                                    deckFraction = deck
                                )
                                val bounds = touchScreenBounds(width, height, portrait, layout, aspect, inset)
                                val band = if (portrait) height * (1f - deck) else height
                                val context = "viewport=$width/$height aspect=$aspect scale=$scale offset=$dx/$dy deck=$deck inset=$inset"
                                assertTrue(context, bounds.width > 0f && bounds.height > 0f)
                                assertTrue(context, bounds.left >= -0.001f && bounds.top >= -0.001f)
                                assertTrue(context, bounds.left + bounds.width <= width + 0.001f)
                                assertTrue(context, bounds.top + bounds.height <= band + 0.001f)
                                assertEquals(context, aspect, bounds.width / bounds.height, 0.001f)
                            }
                        }
                    }
                }
            }
        }
    }
}
