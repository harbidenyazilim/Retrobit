package com.retrobit.app.data

import kotlinx.serialization.Serializable

/** One movable pad element. Offsets are dp from the factory spot; [scale] and [alpha] multiply it. */
@Serializable
data class TouchElementPref(
    val dx: Float = 0f,
    val dy: Float = 0f,
    val scale: Float = 1f,
    val alpha: Float = 1f
) {
    fun sanitized(): TouchElementPref = TouchElementPref(
        dx = dx.coerceIn(-4096f, 4096f),
        dy = dy.coerceIn(-4096f, 4096f),
        scale = scale.coerceIn(0.7f, 1.5f),
        alpha = alpha.coerceIn(0.2f, 1f)
    )

    val isDefault: Boolean
        get() = dx == 0f && dy == 0f && scale == 1f && alpha == 1f
}

/** Custom placement for one console in one orientation; only non-default elements are kept. */
@Serializable
data class TouchOrientationLayout(
    val elements: Map<String, TouchElementPref> = emptyMap(),
    val buttonScale: Float = 1f,
    val opacity: Float = 1f,
    val deckFraction: Float = 0.42f,
    val enabledButtons: Set<String> = emptySet(),
    val profile: String = ""
) {
    fun sanitized(): TouchOrientationLayout = TouchOrientationLayout(
        elements.mapValues { it.value.sanitized() }.filterValues { !it.isDefault },
        buttonScale.coerceIn(0.7f, 1.3f), opacity.coerceIn(0.3f, 1f), deckFraction.coerceIn(0.30f, 0.58f),
        enabledButtons.intersect(TouchElementIds.OPTIONAL),
        profile.takeIf { it in TouchLayoutProfiles.SUPPORTED } ?: ""
    )

    fun pref(id: String): TouchElementPref = elements[id] ?: TouchElementPref()

    val isEmpty: Boolean
        get() = elements.isEmpty() && buttonScale == 1f && opacity == 1f && deckFraction == 0.42f && enabledButtons.isEmpty() && profile.isEmpty()
}

@Serializable
data class TouchConsoleLayout(
    val landscape: TouchOrientationLayout = TouchOrientationLayout(),
    val portrait: TouchOrientationLayout = TouchOrientationLayout()
) {
    fun orientation(portrait: Boolean): TouchOrientationLayout =
        if (portrait) this.portrait else landscape

    fun withOrientation(portrait: Boolean, layout: TouchOrientationLayout): TouchConsoleLayout =
        if (portrait) copy(portrait = layout) else copy(landscape = layout)

    fun sanitized(): TouchConsoleLayout =
        TouchConsoleLayout(landscape = landscape.sanitized(), portrait = portrait.sanitized())

    val isEmpty: Boolean
        get() = landscape.isEmpty && portrait.isEmpty
}

/** Stored root. [version] gates the format; unknown versions are treated as unreadable. */
@Serializable
data class TouchLayoutStore(
    val version: Int = CURRENT_VERSION,
    val consoles: Map<String, TouchConsoleLayout> = emptyMap()
) {
    companion object {
        const val CURRENT_VERSION = 1
    }
}

/** Phone HID layouts have their own storage and keys, never the emulator overlay's console map. */
@Serializable
data class PhonePadLayoutStore(
    val version: Int = CURRENT_VERSION,
    val layouts: Map<String, TouchConsoleLayout> = emptyMap()
) {
    companion object {
        const val CURRENT_VERSION = 1
        const val MENU_KEY = "menu"

        fun key(consoleId: String, variant: String, navigation: Boolean): String =
            if (navigation) MENU_KEY else "${consoleId.lowercase(java.util.Locale.ROOT)}/${variant.lowercase(java.util.Locale.ROOT)}"
    }
}

/** Preserves placement, size, and opacity/alpha on the remote PhonePad surface. */
fun TouchOrientationLayout.forPhonePad(): TouchOrientationLayout = TouchOrientationLayout(
    elements = elements.filterKeys {
        it in setOf(TouchElementIds.DPAD, TouchElementIds.STICK, TouchElementIds.RIGHT_STICK,
            TouchElementIds.FACE, TouchElementIds.LEFT, TouchElementIds.RIGHT, TouchElementIds.CENTER,
            TouchElementIds.MENU) || it.startsWith("key.") || it.startsWith("face.")
    }.mapValues { (_, pref) ->
        TouchElementPref(
            dx = if (pref.dx.isFinite()) pref.dx.coerceIn(-4096f, 4096f) else 0f,
            dy = if (pref.dy.isFinite()) pref.dy.coerceIn(-4096f, 4096f) else 0f,
            scale = if (pref.scale.isFinite()) pref.scale.coerceIn(0.7f, 1.5f) else 1f,
            alpha = if (pref.alpha.isFinite()) pref.alpha.coerceIn(0.25f, 1f) else 1f
        )
    }.filterValues { !it.isDefault },
    buttonScale = if (buttonScale.isFinite()) buttonScale.coerceIn(0.7f, 1.3f) else 1f,
    opacity = if (opacity.isFinite()) opacity.coerceIn(0.25f, 1f) else 1f
)

/** Shared by DataStore and regression tests, including the unknown-version recovery path. */
object PhonePadLayoutCodec {
    private val json = kotlinx.serialization.json.Json { ignoreUnknownKeys = true }

    fun decode(raw: String): Map<String, TouchConsoleLayout>? =
        if (raw.isBlank()) emptyMap() else runCatching {
            val store = json.decodeFromString(PhonePadLayoutStore.serializer(), raw)
            require(store.version == PhonePadLayoutStore.CURRENT_VERSION)
            store.layouts.mapValues { (_, layout) ->
                TouchConsoleLayout(layout.landscape.forPhonePad(), layout.portrait.forPhonePad())
            }.filterValues { !it.isEmpty }
        }.getOrNull()

    fun encode(layouts: Map<String, TouchConsoleLayout>): String =
        json.encodeToString(PhonePadLayoutStore.serializer(), PhonePadLayoutStore(layouts = layouts))

    fun updated(
        layouts: Map<String, TouchConsoleLayout>, key: String, portrait: Boolean, layout: TouchOrientationLayout
    ): Map<String, TouchConsoleLayout> {
        val next = (layouts[key] ?: TouchConsoleLayout()).withOrientation(portrait, layout.forPhonePad())
        return if (next.isEmpty) layouts - key else layouts + (key to next)
    }
}

/** An edit is a draft until Save; Reset and Cancel cannot overwrite the stored layout. */
data class PhonePadLayoutEditor(
    val original: TouchOrientationLayout,
    val draft: TouchOrientationLayout = original
) {
    fun move(id: String, dx: Float, dy: Float): PhonePadLayoutEditor {
        val pref = draft.pref(id)
        return copy(draft = draft.copy(elements = draft.elements +
            (id to pref.copy(dx = pref.dx + dx, dy = pref.dy + dy))).forPhonePad())
    }

    fun resize(id: String?, scale: Float): PhonePadLayoutEditor = copy(draft =
        if (id == null) draft.copy(buttonScale = scale).forPhonePad()
        else draft.copy(elements = draft.elements + (id to draft.pref(id).copy(scale = scale))).forPhonePad())

    fun reset(): PhonePadLayoutEditor = copy(draft = TouchOrientationLayout())
    fun finish(save: Boolean): TouchOrientationLayout = if (save) draft.forPhonePad() else original
}

/** Portable layout file for SAF import/export. */
@Serializable
data class TouchLayoutFile(
    val version: Int = TouchLayoutStore.CURRENT_VERSION,
    val consoleId: String = "",
    val portrait: Boolean = false,
    val elements: Map<String, TouchElementPref> = emptyMap(),
    val buttonScale: Float = 1f,
    val opacity: Float = 1f,
    val deckFraction: Float = 0.42f,
    val enabledButtons: Set<String> = emptySet(),
    val profile: String = ""
)

data class TouchScreenBounds(val left: Float, val top: Float, val width: Float, val height: Float)

fun touchScreenBounds(
    width: Float, height: Float, portrait: Boolean, layout: TouchOrientationLayout,
    aspect: Float, sideInset: Float = 0f
): TouchScreenBounds {
    val band = if (portrait) height * (1f - layout.deckFraction) else height
    val availableWidth = width * (1f - sideInset * 2f)
    val pref = layout.pref(TouchElementIds.SCREEN)
    val fittedWidth = minOf(availableWidth, band * aspect)
    val scale = pref.scale.coerceIn(0.7f, 1f)
    val w = minOf(fittedWidth * scale, availableWidth)
    val h = minOf(w / aspect, band)
    return TouchScreenBounds(
        ((width - w) / 2f + pref.dx).coerceIn(0f, (width - w).coerceAtLeast(0f)),
        ((band - h) / 2f + pref.dy).coerceIn(0f, (band - h).coerceAtLeast(0f)), w, h
    )
}

object TouchLayoutProfiles {
    const val DIGITAL = "digital"
    const val THREE_BUTTON = "threeButton"
    const val ARCADE_4 = "arcade4"
    const val ARCADE_6 = "arcade6"
    val SUPPORTED = setOf(DIGITAL, THREE_BUTTON, ARCADE_4, ARCADE_6)
}

object TouchElementIds {
    const val SCREEN = "screen"
    const val FAST_FORWARD = "fastForward"
    const val QUICK_SAVE = "quickSave"
    const val QUICK_LOAD = "quickLoad"
    val OPTIONAL = setOf(FAST_FORWARD, QUICK_SAVE, QUICK_LOAD)
    const val DPAD = "dpad"
    const val STICK = "stick"
    const val LEFT = "left"
    const val RIGHT = "right"
    const val FACE = "face"
    const val CENTER = "center"
    const val MENU = "menu"
    const val EXIT = "exit"
    const val RIGHT_STICK = "rightStick"
    fun key(label: String): String = "key.$label"

    fun face(label: String): String = "face.$label"
}
