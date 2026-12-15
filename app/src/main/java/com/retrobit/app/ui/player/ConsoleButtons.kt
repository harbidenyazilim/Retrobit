package com.retrobit.app.ui.player

import android.view.KeyEvent

data class ConsoleButtonSpec(val retroKeyCode: Int, val label: String)

private val consoleButtons = mapOf(
    "nes" to listOf(
        ConsoleButtonSpec(KeyEvent.KEYCODE_BUTTON_A, "A"),
        ConsoleButtonSpec(KeyEvent.KEYCODE_BUTTON_B, "B"),
        ConsoleButtonSpec(KeyEvent.KEYCODE_BUTTON_START, "Start"),
        ConsoleButtonSpec(KeyEvent.KEYCODE_BUTTON_SELECT, "Select")
    ),
    "gb" to listOf(
        ConsoleButtonSpec(KeyEvent.KEYCODE_BUTTON_A, "A"),
        ConsoleButtonSpec(KeyEvent.KEYCODE_BUTTON_B, "B"),
        ConsoleButtonSpec(KeyEvent.KEYCODE_BUTTON_START, "Start"),
        ConsoleButtonSpec(KeyEvent.KEYCODE_BUTTON_SELECT, "Select")
    ),
    "gba" to listOf(
        ConsoleButtonSpec(KeyEvent.KEYCODE_BUTTON_A, "A"),
        ConsoleButtonSpec(KeyEvent.KEYCODE_BUTTON_B, "B"),
        ConsoleButtonSpec(KeyEvent.KEYCODE_BUTTON_L1, "L"),
        ConsoleButtonSpec(KeyEvent.KEYCODE_BUTTON_R1, "R"),
        ConsoleButtonSpec(KeyEvent.KEYCODE_BUTTON_START, "Start"),
        ConsoleButtonSpec(KeyEvent.KEYCODE_BUTTON_SELECT, "Select")
    ),
    "snes" to listOf(
        ConsoleButtonSpec(KeyEvent.KEYCODE_BUTTON_A, "A"),
        ConsoleButtonSpec(KeyEvent.KEYCODE_BUTTON_B, "B"),
        ConsoleButtonSpec(KeyEvent.KEYCODE_BUTTON_X, "X"),
        ConsoleButtonSpec(KeyEvent.KEYCODE_BUTTON_Y, "Y"),
        ConsoleButtonSpec(KeyEvent.KEYCODE_BUTTON_L1, "L"),
        ConsoleButtonSpec(KeyEvent.KEYCODE_BUTTON_R1, "R"),
        ConsoleButtonSpec(KeyEvent.KEYCODE_BUTTON_START, "Start"),
        ConsoleButtonSpec(KeyEvent.KEYCODE_BUTTON_SELECT, "Select")
    ),
    "genesis" to listOf(
        ConsoleButtonSpec(KeyEvent.KEYCODE_BUTTON_Y, "A"),
        ConsoleButtonSpec(KeyEvent.KEYCODE_BUTTON_B, "B"),
        ConsoleButtonSpec(KeyEvent.KEYCODE_BUTTON_A, "C"),
        ConsoleButtonSpec(KeyEvent.KEYCODE_BUTTON_L1, "X"),
        ConsoleButtonSpec(KeyEvent.KEYCODE_BUTTON_X, "Y"),
        ConsoleButtonSpec(KeyEvent.KEYCODE_BUTTON_R1, "Z"),
        ConsoleButtonSpec(KeyEvent.KEYCODE_BUTTON_START, "Start"),
        ConsoleButtonSpec(KeyEvent.KEYCODE_BUTTON_SELECT, "Mode")
    ),
    "n64" to listOf(
        ConsoleButtonSpec(KeyEvent.KEYCODE_BUTTON_B, "A"),
        ConsoleButtonSpec(KeyEvent.KEYCODE_BUTTON_Y, "B"),
        ConsoleButtonSpec(KeyEvent.KEYCODE_BUTTON_L2, "Z"),
        ConsoleButtonSpec(KeyEvent.KEYCODE_BUTTON_SELECT, "L"),
        ConsoleButtonSpec(KeyEvent.KEYCODE_BUTTON_R2, "R"),
        ConsoleButtonSpec(KeyEvent.KEYCODE_BUTTON_START, "Start"),
        ConsoleButtonSpec(KeyEvent.KEYCODE_BUTTON_X, "C-Up"),
        ConsoleButtonSpec(KeyEvent.KEYCODE_BUTTON_A, "C-Down"),
        ConsoleButtonSpec(KeyEvent.KEYCODE_BUTTON_L1, "C-Left"),
        ConsoleButtonSpec(KeyEvent.KEYCODE_BUTTON_R1, "C-Right")
    ),
    "ps1" to listOf(
        ConsoleButtonSpec(KeyEvent.KEYCODE_BUTTON_B, "Cross (×)"),
        ConsoleButtonSpec(KeyEvent.KEYCODE_BUTTON_A, "Circle (○)"),
        ConsoleButtonSpec(KeyEvent.KEYCODE_BUTTON_Y, "Square (□)"),
        ConsoleButtonSpec(KeyEvent.KEYCODE_BUTTON_X, "Triangle (△)"),
        ConsoleButtonSpec(KeyEvent.KEYCODE_BUTTON_L1, "L1"),
        ConsoleButtonSpec(KeyEvent.KEYCODE_BUTTON_R1, "R1"),
        ConsoleButtonSpec(KeyEvent.KEYCODE_BUTTON_L2, "L2"),
        ConsoleButtonSpec(KeyEvent.KEYCODE_BUTTON_R2, "R2"),
        ConsoleButtonSpec(KeyEvent.KEYCODE_BUTTON_THUMBL, "L3"),
        ConsoleButtonSpec(KeyEvent.KEYCODE_BUTTON_THUMBR, "R3"),
        ConsoleButtonSpec(KeyEvent.KEYCODE_BUTTON_START, "Start"),
        ConsoleButtonSpec(KeyEvent.KEYCODE_BUTTON_SELECT, "Select")
    ),
    "psp" to listOf(
        ConsoleButtonSpec(KeyEvent.KEYCODE_BUTTON_B, "Cross (×)"),
        ConsoleButtonSpec(KeyEvent.KEYCODE_BUTTON_A, "Circle (○)"),
        ConsoleButtonSpec(KeyEvent.KEYCODE_BUTTON_Y, "Square (□)"),
        ConsoleButtonSpec(KeyEvent.KEYCODE_BUTTON_X, "Triangle (△)"),
        ConsoleButtonSpec(KeyEvent.KEYCODE_BUTTON_L1, "L"),
        ConsoleButtonSpec(KeyEvent.KEYCODE_BUTTON_R1, "R"),
        ConsoleButtonSpec(KeyEvent.KEYCODE_BUTTON_START, "Start"),
        ConsoleButtonSpec(KeyEvent.KEYCODE_BUTTON_SELECT, "Select")
    ),
    "neogeo" to listOf(
        ConsoleButtonSpec(KeyEvent.KEYCODE_BUTTON_B, "A"),
        ConsoleButtonSpec(KeyEvent.KEYCODE_BUTTON_A, "B"),
        ConsoleButtonSpec(KeyEvent.KEYCODE_BUTTON_Y, "C"),
        ConsoleButtonSpec(KeyEvent.KEYCODE_BUTTON_X, "D"),
        ConsoleButtonSpec(KeyEvent.KEYCODE_BUTTON_START, "Start"),
        ConsoleButtonSpec(KeyEvent.KEYCODE_BUTTON_SELECT, "Coin/Select")
    )
)

fun buttonsForConsole(consoleId: String): List<ConsoleButtonSpec> = consoleButtons[consoleId].orEmpty()

private val punctuation = Regex("[^a-z0-9]+")
private val digitalTitles = listOf(
    "final fantasy vii", "final fantasy 7", "metal gear solid", "castlevania symphony of the night",
    "ridge racer", "wipeout", "wipe out", "parappa the rapper", "oddworld abe s oddysee",
    "oddworld abes oddysee", "chrono cross", "chrono trigger", "xenogears", "suikoden",
    "wild arms", "alundra", "breath of fire iii", "breath of fire 3", "klonoa",
    "mega man x4", "megaman x4", "rayman", "pandemonium", "soul blade", "street fighter alpha"
)

// Match the first installment with optional dump metadata, without claiming its sequels.
private val firstInstallment = Regex(
    """\b(?:crash bandicoot|resident evil|tomb raider|tekken)(?: (?:1|i))?(?:$| (?:usa|europe|japan|pal|ntsc|disc|disk|rev|bin|cue|chd|pbp|iso|director|slus|sles)\b)"""
)

fun isPreDualShockPs1Game(title: String, fileName: String): Boolean {
    fun matches(value: String): Boolean {
        val name = punctuation.replace(value.lowercase(), " ").trim()
        val padded = " $name "
        return firstInstallment.containsMatchIn(name) || " tekken 2 " in padded ||
            digitalTitles.any { " $it " in padded }
    }
    return matches(title) || matches(fileName.substringAfterLast('/').substringAfterLast('\\'))
}
