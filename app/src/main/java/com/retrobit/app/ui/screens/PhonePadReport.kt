package com.retrobit.app.ui.screens

internal object PhonePadReport {
    const val ID = 0

    // Generic Desktop gamepad, 16 buttons, eight-way hat with null, pad, and two sticks.
    fun descriptor(): ByteArray = (
        "05 01 09 05 A1 01 05 09 19 01 29 10 15 00 25 01 75 01 95 10 81 02 " +
        "05 01 09 39 15 00 25 07 35 00 46 3B 01 65 14 75 04 95 01 81 42 75 04 95 01 81 03 " +
        "65 00 09 30 09 31 09 32 09 35 15 81 25 7F 35 81 45 7F 75 08 95 04 81 02 C0"
    ).split(" ").map { it.toInt(16).toByte() }.toByteArray()

    // Generic Desktop gamepad button order used by Android's generic key layout.
    private val buttons = listOf("A", "B", null, "X", "Y", null, "L1", "R1",
        "L2", "R2", "SELECT", "START", null, "L3", "R3")
    private val hat = intArrayOf(7, 0, 1, 6, 8, 2, 5, 4, 3)

    fun labelForKey(code: Int): String? = when (code) {
        android.view.KeyEvent.KEYCODE_DPAD_UP -> "↑"
        android.view.KeyEvent.KEYCODE_DPAD_DOWN -> "↓"
        android.view.KeyEvent.KEYCODE_DPAD_LEFT -> "←"
        android.view.KeyEvent.KEYCODE_DPAD_RIGHT -> "→"
        android.view.KeyEvent.KEYCODE_BUTTON_THUMBL -> "L3"
        android.view.KeyEvent.KEYCODE_BUTTON_THUMBR -> "R3"
        android.view.KeyEvent.KEYCODE_BUTTON_A -> "A"
        android.view.KeyEvent.KEYCODE_BUTTON_B -> "B"
        android.view.KeyEvent.KEYCODE_BUTTON_X -> "X"
        android.view.KeyEvent.KEYCODE_BUTTON_Y -> "Y"
        android.view.KeyEvent.KEYCODE_BUTTON_L1 -> "L1"
        android.view.KeyEvent.KEYCODE_BUTTON_R1 -> "R1"
        android.view.KeyEvent.KEYCODE_BUTTON_L2 -> "L2"
        android.view.KeyEvent.KEYCODE_BUTTON_R2 -> "R2"
        android.view.KeyEvent.KEYCODE_BUTTON_START -> "START"
        android.view.KeyEvent.KEYCODE_BUTTON_SELECT -> "SELECT"
        else -> null
    }

    private val keys = (android.view.KeyEvent.KEYCODE_DPAD_UP..android.view.KeyEvent.KEYCODE_DPAD_RIGHT)
        .plus(android.view.KeyEvent.KEYCODE_BUTTON_A..android.view.KeyEvent.KEYCODE_BUTTON_MODE)
        .mapNotNull { code -> labelForKey(code)?.let { it to code } }.toMap()
    private val directions = listOf("↑", "↑→", "→", "↓→", "↓", "↓←", "←", "↑←", "")

    fun decode(report: ByteArray): Set<Int> {
        val mask = (report[0].toInt() and 255) or ((report[1].toInt() and 255) shl 8)
        return buildSet {
            buttons.forEachIndexed { index, label -> if (mask and (1 shl index) != 0) keys[label]?.let(::add) }
            directions.getOrNull(report[2].toInt()).orEmpty().forEach { keys[it.toString()]?.let(::add) }
        }
    }

    fun encode(pressed: Set<String>, axes: ByteArray): ByteArray {
        require(axes.size == 4)
        var mask = 0
        buttons.forEachIndexed { index, label ->
            if (label != null && label in pressed) mask = mask or (1 shl index)
        }
        val x = ("→" in pressed).compareTo("←" in pressed)
        val y = ("↓" in pressed).compareTo("↑" in pressed)
        return byteArrayOf(mask.toByte(), (mask shr 8).toByte(), hat[(y + 1) * 3 + x + 1].toByte()) + axes
    }
}
