package com.retrobit.app.ui.player

/** Arcadune's edge-only stick mirror. Opposing directions occupy separate bits. */
object StickDpad {
    const val THRESHOLD = 0.8f
    private const val SECTOR = 0.38268343f
    const val LEFT = 1
    const val RIGHT = 2
    const val UP = 4
    const val DOWN = 8

    fun of(x: Float, y: Float): Int {
        val squared = x * x + y * y
        if (squared < THRESHOLD * THRESHOLD) return 0
        val boundary = SECTOR * kotlin.math.sqrt(squared)
        val horizontal = when {
            x > boundary -> RIGHT
            x < -boundary -> LEFT
            else -> 0
        }
        val vertical = when {
            y > boundary -> DOWN
            y < -boundary -> UP
            else -> 0
        }
        return horizontal or vertical
    }

    fun dx(direction: Int): Int = (direction and RIGHT) / RIGHT - (direction and LEFT)
    fun dy(direction: Int): Int = (direction and DOWN) / DOWN - (direction and UP) / UP

    fun shouldMirrorLeftStickToDpad(consoleId: String, consolePreset: String): Boolean = when (consoleId) {
        "nes", "snes", "gb", "gba", "genesis", "neogeo" -> true
        "ps1" -> consolePreset == "ps1_digital" || consolePreset == "digital" ||
            consolePreset == "default" || consolePreset == "auto" || consolePreset == "ps1_auto"
        else -> false
    }
}
