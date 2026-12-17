package com.retrobit.app.ui

import android.view.KeyEvent
import com.retrobit.app.ui.player.RemotePadGeometry
import com.retrobit.app.ui.player.RemotePadKeySources
import com.retrobit.app.ui.player.RemotePadRect
import com.retrobit.app.ui.player.controlDeckBounds
import com.retrobit.app.ui.player.remoteFaceMappings
import com.retrobit.app.ui.player.remotePadGeometry
import com.retrobit.app.ui.player.remotePadBounds
import com.retrobit.app.ui.player.remotePadPlacement
import com.retrobit.app.ui.player.remotePadMove
import com.retrobit.app.ui.player.remoteUtilityKeys
import com.retrobit.app.data.TouchElementIds
import com.retrobit.app.data.SettingsData
import com.retrobit.app.data.TouchElementPref
import com.retrobit.app.data.TouchOrientationLayout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RemotePadLayoutPolicyTest {
    // Diamond bounds include 1.06x circular targets and 2dp recess margins on each side.
    private val diamondExtent = 160f * 0.64f + 52f * 1.06f + 4f

    private fun rectangles(g: RemotePadGeometry): List<RemotePadRect> =
        listOfNotNull(g.direction, g.face, g.stick, g.rightStick, g.menu) + g.leftKeys + g.rightKeys + g.centerKeys

    private fun assertFits(g: RemotePadGeometry, width: Float, height: Float) = assertFits(
        rectangles(g).mapIndexed { index, rect -> index.toString() to rect }.toMap(), width, height, "geometry"
    )

    private fun assertFits(rects: Map<String, RemotePadRect>, width: Float, height: Float, label: String) {
        rects.forEach { (id, r) ->
            assertTrue("$label positive target size: $id $r", r.width > 0f && r.height > 0f)
            assertTrue("$label target inside surface: $id $r", r.x >= -0.001f && r.y >= -0.001f &&
                r.x + r.width <= width + 0.001f && r.y + r.height <= height + 0.001f)
        }
        val entries = rects.entries.toList()
        entries.forEachIndexed { i, (id, a) ->
            entries.drop(i + 1).forEach { (other, b) ->
                assertTrue("$label targets overlap: $id $a / $other $b",
                    a.x + a.width <= b.x + 0.001f || b.x + b.width <= a.x + 0.001f ||
                        a.y + a.height <= b.y + 0.001f || b.y + b.height <= a.y + 0.001f)
            }
        }
    }

    @Test
    fun actualConsoleTargetsStayDisjointInBothOrientationsAndAtLargeScale() {
        val consoles = listOf("nes" to "nes", "snes" to "sfc", "n64" to "z64", "gb" to "gb",
            "gb" to "gbc", "gba" to "gba", "genesis" to "md", "genesis" to "gg", "genesis" to "sms",
            "ps1" to "cue", "psp" to "iso", "neogeo" to "neo")
        val sizes = listOf(200f to 100f, 320f to 512f, 393f to 873f, 568f to 264f,
            800f to 336f, 1280f to 744f)
        val groupIds = setOf(TouchElementIds.FACE, TouchElementIds.LEFT, TouchElementIds.RIGHT, TouchElementIds.CENTER)
        for ((console, ext) in consoles) for ((w, h) in sizes) for (scale in listOf(1f, 1.15f, 1.3f)) {
            val label = "$ext ${w}x$h scale=$scale"
            val prefs = TouchOrientationLayout(buttonScale = scale)
            val remote = remotePadBounds(console, "game.$ext", false, w, h, prefs)
            assertFits(remote.filterKeys { it !in groupIds }, w, h, "$label PhonePad")
            assertFits(remote.filterKeys { !it.startsWith("face.") && !it.startsWith("key.") },
                w, h, "$label PhonePad groups")
            for (theme in listOf(SettingsData.TOUCH_THEME_CONSOLE, SettingsData.TOUCH_THEME_MINIMAL)) {
                val deck = controlDeckBounds(console, "game.$ext", w, h, w < h, theme,
                    prefs.copy(enabledButtons = setOf(TouchElementIds.QUICK_SAVE, TouchElementIds.QUICK_LOAD)))
                assertTrue("$label exit remains available", TouchElementIds.EXIT in deck)
                assertFits(deck.mapValues { (_, box) ->
                    RemotePadRect(box.cx - box.w / 2f, box.cy - box.h / 2f, box.w, box.h)
                }, w, h, "$label $theme ControlDeck")
            }
        }
    }

    @Test
    fun railsPutExitAboveTheFaceAndLeaveAGutterBelowTheN64Dpad() {
        val deck = controlDeckBounds("n64", "game.z64", 800f, 336f, false, SettingsData.TOUCH_THEME_CONSOLE)
        val exit = deck.getValue(TouchElementIds.EXIT)
        val start = deck.getValue(TouchElementIds.key("START"))
        assertTrue(exit.cy < 336f * 0.25f)
        assertTrue(exit.cy + exit.h / 2f < start.cy - start.h / 2f)
        val dpad = deck.getValue(TouchElementIds.DPAD)
        for (id in listOf(TouchElementIds.MENU, "speed_toggle")) {
            val utility = deck.getValue(id)
            assertTrue("D-pad and $id need a positive gap", dpad.cy + dpad.h / 2f < utility.cy - utility.h / 2f)
        }
    }

    private fun sony(width: Float, height: Float) = remotePadGeometry(width, height,
        diamondExtent, diamondExtent, analog = true, rightAnalog = true,
        leftKeys = 2, rightKeys = 2, centerKeys = 2, utilities = true)

    @Test
    fun wideSonyUsesFullSurfaceAndLargeFaceTargets() {
        val g = sony(800f, 336f)
        assertFits(g, 800f, 336f)
        assertTrue(52f * g.faceScale * 1.06f >= 68f)
        assertTrue(g.leftKeys.all { it.height == 48f && it.width >= 48f })
        assertTrue(g.rightKeys.all { it.height == 48f && it.width >= 48f })
        assertTrue(g.centerKeys.all { it.height == 48f && it.width >= 48f })
    }

    @Test
    fun compactSonyKeepsFaceAndStickTargetsAtLeast48Dp() {
        val g = sony(568f, 264f)
        assertFits(g, 568f, 264f)
        assertTrue(52f * g.faceScale * 1.06f >= 48f)
        assertTrue(requireNotNull(g.stick).width >= 48f)
        assertTrue(requireNotNull(g.rightStick).width >= 48f)
    }

    @Test
    fun portraitAndWideSurfacesNeverOverlapSystemAndGameplayTargets() {
        listOf(360f to 584f, 568f to 264f, 640f to 304f, 800f to 336f, 1280f to 744f).forEach { (w, h) ->
            assertFits(sony(w, h), w, h)
            // PSP: one stick, one shoulder per side.
            assertFits(remotePadGeometry(w, h, diamondExtent, diamondExtent, true,
                leftKeys = 1, rightKeys = 1, centerKeys = 2, utilities = true), w, h)
            // N64: outer primary stick and inner D-pad.
            assertFits(remotePadGeometry(w, h, 225f, 172f, true, stickAbove = true,
                leftKeys = 2, rightKeys = 1, centerKeys = 1, utilities = true), w, h)
            // Game Boy: large staggered pair, no shoulder row.
            assertFits(remotePadGeometry(w, h, 137.45f, 132.89f, false, centerKeys = 2, utilities = true), w, h)
            // Genesis: six face keys without separate shoulder targets.
            assertFits(remotePadGeometry(w, h, 204f, 133f, false, centerKeys = 2, utilities = true), w, h)
        }
    }

    @Test
    fun navigationHasOnlyDirectionFaceAndSelectStartAcrossSurfaceSizes() {
        listOf(320f to 512f, 568f to 264f, 800f to 336f).forEach { (w, h) ->
            val g = remotePadGeometry(w, h, diamondExtent, diamondExtent, analog = false)
            assertFits(g, w, h)
            assertNull(g.stick)
            assertNull(g.rightStick)
            assertTrue(g.leftKeys.isEmpty() && g.rightKeys.isEmpty())
            assertEquals(2, g.centerKeys.size)
            assertTrue(52f * g.faceScale * 1.06f >= 48f)
        }
    }

    @Test
    fun n64PrioritizesOuterStickInsteadOfDpad() {
        val g = remotePadGeometry(800f, 336f, 225f, 172f, true, stickAbove = true,
            leftKeys = 2, rightKeys = 1, centerKeys = 1, utilities = true)
        assertTrue(requireNotNull(g.stick).cx < requireNotNull(g.direction).cx)
    }

    @Test
    fun neoGeoUsesPrimaryArcadeStickWithoutDpad() {
        for ((w, h) in listOf(320f to 512f, 568f to 264f, 800f to 336f)) {
            val bounds = remotePadBounds("neogeo", "pad.", false, w, h)
            assertNull(bounds[TouchElementIds.DPAD])
            val stick = requireNotNull(bounds[TouchElementIds.STICK])
            assertTrue(stick.width > 0f && stick.height > 0f)
            assertTrue(stick.x >= -0.001f && stick.y >= -0.001f &&
                stick.x + stick.width <= w + 0.001f && stick.y + stick.height <= h + 0.001f)
        }
    }

    @Test
    fun utilitiesHaveAReservedTopPocketEvenOnCompactSonyPads() {
        for ((w, h) in listOf(320f to 512f, 360f to 584f, 568f to 264f, 800f to 336f)) {
            val g = sony(w, h)
            assertFits(g, w, h)
            val menu = requireNotNull(g.menu)
            assertEquals(w / 2f, menu.cx, 0.001f)
            assertTrue(menu.y + menu.height <= g.face.y)
            assertTrue(g.leftKeys.all { it.x + it.width <= menu.x })
            assertTrue(g.rightKeys.all { it.x >= menu.x + menu.width })
            assertEquals(2, g.centerKeys.size)
        }
    }

    @Test
    fun actualDefaultAndEditedBoundsKeepEveryHitTargetInsideTheViewport() {
        for ((w, h) in listOf(320f to 512f, 568f to 264f, 800f to 336f)) {
            for ((console, variant) in listOf("ps1" to "", "psp" to "", "n64" to "", "neogeo" to "",
                "gb" to "gbc", "genesis" to "", "genesis" to "gg", "genesis" to "sms")) {
                val defaults = remotePadBounds(console, "pad.$variant", false, w, h)
                assertEquals(w / 2f, defaults.getValue(TouchElementIds.MENU).cx, 0.001f)
                val main = defaults.filterKeys { !it.startsWith("face.") && !it.startsWith("key.") }.values.toList()
                main.forEachIndexed { i, a ->
                    main.drop(i + 1).forEach { b ->
                        assertTrue("Default groups overlap: $console $a / $b",
                            a.x + a.width <= b.x + 0.001f || b.x + b.width <= a.x + 0.001f ||
                                a.y + a.height <= b.y + 0.001f || b.y + b.height <= a.y + 0.001f)
                    }
                }
                for (offset in listOf(-4096f, 4096f)) {
                    val edited = TouchOrientationLayout(elements = defaults.keys.associateWith {
                        TouchElementPref(dx = offset, dy = -offset, scale = 1.5f)
                    }, buttonScale = 1.3f)
                    for (layout in listOf(TouchOrientationLayout(), edited)) {
                        remotePadBounds(console, "pad.$variant", false, w, h, layout).forEach { (id, rect) ->
                            assertTrue("$console $id: $rect", rect.width > 0f && rect.height > 0f &&
                                rect.x >= -0.001f && rect.y >= -0.001f &&
                                rect.x + rect.width <= w + 0.001f && rect.y + rect.height <= h + 0.001f)
                        }
                    }
                }
            }
            val nav = remotePadBounds("generic", "pad.", true, w, h)
            assertTrue(TouchElementIds.MENU !in nav)
        }
    }

    @Test
    fun globalEnlargementKeepsThePs1FaceAndRightStickApartWithoutChangingDragAnchors() {
        val enlarged = TouchOrientationLayout(buttonScale = 1.3f)
        val face = TouchElementIds.FACE
        val stick = TouchElementIds.RIGHT_STICK
        for ((w, h) in listOf(568f to 264f, 320f to 512f, 800f to 336f, 200f to 150f)) {
            val base = remotePadBounds("ps1", "pad.", false, w, h)
            val scaled = remotePadBounds("ps1", "pad.", false, w, h, enlarged)
            val buttons = scaled.getValue(face)
            val right = scaled.getValue(stick)
            assertTrue("$w x $h: $buttons / $right", if (w < h) buttons.y + buttons.height < right.y
                else right.x + right.width < buttons.x)
            assertTrue(buttons.width >= base.getValue(face).width - 0.001f)
            assertTrue(right.width >= base.getValue(stick).width - 0.001f)
        }
        val base = remotePadBounds("ps1", "pad.", false, 568f, 264f, enlarged)
        val moved = remotePadMove("ps1", "pad.", false, 568f, 264f, enlarged, stick, -8f, -6f)
        val adjusted = remotePadBounds("ps1", "pad.", false, 568f, 264f, moved)
        assertEquals(base.getValue(stick).cx - 8f, adjusted.getValue(stick).cx, 0.001f)
        assertEquals(base.getValue(stick).cy - 6f, adjusted.getValue(stick).cy, 0.001f)
        assertEquals(base.getValue(face), adjusted.getValue(face))
    }

    @Test
    fun globalEnlargementAlsoRespectsClearanceInASavedLayout() {
        val w = 800f
        val h = 336f
        val stickId = TouchElementIds.RIGHT_STICK
        val faceId = TouchElementIds.FACE
        val stock = remotePadBounds("ps1", "game.cue", false, w, h)
        val stick = stock.getValue(stickId)
        val gap = stock.getValue(faceId).x - (stick.x + stick.width)
        val edited = TouchOrientationLayout(
            elements = mapOf(stickId to TouchElementPref(dx = gap - 3f)),
            buttonScale = 1.3f
        )
        val bounds = remotePadBounds("ps1", "game.cue", false, w, h, edited)
        val enlargedStick = bounds.getValue(stickId)
        assertTrue(enlargedStick.x + enlargedStick.width < bounds.getValue(faceId).x)
    }

    @Test
    fun editingAGroupMovesItsChildrenAndAnIndividualEditLeavesSiblingsAlone() {
        val original = remotePadBounds("ps1", "pad.", false, 800f, 336f)
        val group = TouchOrientationLayout(elements = mapOf(TouchElementIds.FACE to TouchElementPref(dx = -10f, dy = 8f)))
        val moved = remotePadBounds("ps1", "pad.", false, 800f, 336f, group)
        val triangle = TouchElementIds.face("ps_triangle")
        val cross = TouchElementIds.face("ps_cross")
        for (id in original.keys.filter { it.startsWith("face.") }) {
            assertEquals(original.getValue(id).cx - 10f, moved.getValue(id).cx, 0.001f)
            assertEquals(original.getValue(id).cy + 8f, moved.getValue(id).cy, 0.001f)
        }
        assertEquals(original.getValue(TouchElementIds.DPAD), moved.getValue(TouchElementIds.DPAD))
        val individual = group.copy(elements = group.elements + (triangle to TouchElementPref(dx = -6f)))
        val adjusted = remotePadBounds("ps1", "pad.", false, 800f, 336f, individual)
        assertEquals(moved.getValue(triangle).cx - 6f, adjusted.getValue(triangle).cx, 0.001f)
        assertEquals(moved.getValue(cross), adjusted.getValue(cross))
    }

    @Test
    fun hugeScaledPlacementClampsTheTargetRatherThanJustItsCentre() {
        val placed = remotePadPlacement(RemotePadRect(100f, 100f, 500f, 500f),
            TouchElementPref(dx = 4096f, dy = -4096f, scale = 1.5f), 320f, 200f, 1.3f)
        assertEquals(RemotePadRect(120f, 0f, 200f, 200f), placed)
    }

    @Test
    fun aClampedSavedControlCanBeDraggedBackImmediatelyWithoutAccumulatingOvershoot() {
        val id = TouchElementIds.DPAD
        val saved = TouchOrientationLayout(elements = mapOf(id to TouchElementPref(dx = 4096f, dy = 4096f)))
        val visible = remotePadBounds("ps1", "pad.", false, 568f, 264f, saved).getValue(id)
        val moved = remotePadMove("ps1", "pad.", false, 568f, 264f, saved, id, -8f, -6f)
        val after = remotePadBounds("ps1", "pad.", false, 568f, 264f, moved).getValue(id)
        assertEquals(visible.cx - 8f, after.cx, 0.001f)
        assertEquals(visible.cy - 6f, after.cy, 0.001f)
        val edge = remotePadMove("ps1", "pad.", false, 568f, 264f, moved, id, 10000f, 10000f)
        val returned = remotePadMove("ps1", "pad.", false, 568f, 264f, edge, id, -8f, -6f)
        val returnedBounds = remotePadBounds("ps1", "pad.", false, 568f, 264f, returned).getValue(id)
        assertEquals(after.cx, returnedBounds.cx, 0.001f)
        assertEquals(after.cy, returnedBounds.cy, 0.001f)
    }

    @Test
    fun editingAndLayoutDisposalSealOldSourcesAgainstLatePointerEvents() {
        val sources = RemotePadKeySources()
        sources.update("menu", remoteUtilityKeys(TouchElementIds.MENU))
        sources.update("face", setOf(KeyEvent.KEYCODE_BUTTON_A))
        assertEquals(remoteUtilityKeys(TouchElementIds.MENU) + KeyEvent.KEYCODE_BUTTON_A, sources.close())
        assertEquals(emptySet<Int>() to emptySet<Int>(), sources.update("menu", emptySet()))
        assertEquals(emptySet<Int>() to emptySet<Int>(), sources.update("face", setOf(KeyEvent.KEYCODE_BUTTON_A)))
        assertTrue(sources.close().isEmpty())
    }

    @Test
    fun cancellingMenuChordPreservesSeparatelyHeldSelect() {
        val sources = RemotePadKeySources()
        val select = KeyEvent.KEYCODE_BUTTON_SELECT
        val start = KeyEvent.KEYCODE_BUTTON_START
        assertEquals(emptySet<Int>() to setOf(select), sources.update("select", setOf(select)))
        assertEquals(emptySet<Int>() to setOf(start), sources.update("menu", setOf(select, start)))
        assertEquals(setOf(start) to emptySet<Int>(), sources.update("menu", emptySet()))
        assertEquals(setOf(select), sources.held("select"))
        assertEquals(setOf(select) to emptySet<Int>(), sources.update("select", emptySet()))
    }

    @Test
    fun layoutCancellationReleasesEverySourceOnlyOnce() {
        val sources = RemotePadKeySources()
        sources.update("dpad", setOf(KeyEvent.KEYCODE_DPAD_UP))
        sources.update("face", setOf(KeyEvent.KEYCODE_BUTTON_A))
        assertEquals(setOf(KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_BUTTON_A), sources.releaseAll())
        assertEquals(emptySet<Int>() to emptySet<Int>(), sources.update("face", emptySet()))
        assertTrue(sources.releaseAll().isEmpty())
    }

    @Test
    fun navigationUsesPhysicalAndroidKeysWithoutChangingConsoleMappings() {
        val navigation = remoteFaceMappings("ps1", "pad.", true)
        assertEquals(mapOf("A" to KeyEvent.KEYCODE_BUTTON_A, "B" to KeyEvent.KEYCODE_BUTTON_B,
            "X" to KeyEvent.KEYCODE_BUTTON_X, "Y" to KeyEvent.KEYCODE_BUTTON_Y), navigation)
        for (console in listOf("ps1", "psp")) {
            val sony = remoteFaceMappings(console, "pad.", false)
            assertEquals(KeyEvent.KEYCODE_BUTTON_B, sony["ps_cross"])
            assertEquals(KeyEvent.KEYCODE_BUTTON_A, sony["ps_circle"])
            assertEquals(KeyEvent.KEYCODE_BUTTON_X, sony["ps_triangle"])
            assertEquals(KeyEvent.KEYCODE_BUTTON_Y, sony["ps_square"])
        }
        val genesis = remoteFaceMappings("genesis", "pad.md", false)
        assertEquals(KeyEvent.KEYCODE_BUTTON_Y, genesis["A"])
        assertEquals(KeyEvent.KEYCODE_BUTTON_B, genesis["B"])
        assertEquals(KeyEvent.KEYCODE_BUTTON_A, genesis["C"])
        assertEquals(KeyEvent.KEYCODE_BUTTON_L1, genesis["X"])
        assertEquals(KeyEvent.KEYCODE_BUTTON_X, genesis["Y"])
        assertEquals(KeyEvent.KEYCODE_BUTTON_R1, genesis["Z"])
        val n64 = remoteFaceMappings("n64", "pad.z64", false)
        assertEquals(KeyEvent.KEYCODE_BUTTON_B, n64["A"])
        assertEquals(KeyEvent.KEYCODE_BUTTON_Y, n64["B"])
        val sms = remoteFaceMappings("genesis", "pad.sms", false)
        assertEquals(setOf("1", "2"), sms.keys)
        assertEquals(KeyEvent.KEYCODE_BUTTON_B, sms["1"])
        assertEquals(KeyEvent.KEYCODE_BUTTON_A, sms["2"])
    }
}
