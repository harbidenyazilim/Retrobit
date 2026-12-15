/*
 * Retrobit UI Sound Engine — Orion tactile soundscape blended with Retrobit arcade tones.
 * Portions derived from Orion Store (https://github.com/RookieEnough/Orion-Store),
 * Copyright (C) The Orion Store Authors, licensed under GPL-3.0-only.
 * SPDX-License-Identifier: GPL-3.0-or-later
 */
package com.retrobit.app.ui.components

import android.app.NotificationManager
import android.app.UiModeManager
import android.content.Context
import android.content.res.Configuration
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.SoundPool
import android.os.SystemClock
import android.view.KeyEvent
import androidx.annotation.RawRes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.retrobit.app.R
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlin.math.PI
import kotlin.math.pow
import kotlin.math.sin

/**
 * Tactile Orion soundscape for menus & navigation, blended with crisp synthesized tones
 * for Retrobit's built-in arcade mini-games.
 */
enum class UiSound(
    val durationMs: Int,
    val cooldownMs: Long,
    @RawRes val rawRes: Int = 0,
    val volume: Float = 0.56f,
    val replacesClick: Boolean = false
) {
    // Orion tactile UI sounds
    Move(42, 45, R.raw.orion_dial_tick, volume = 0.44f, replacesClick = true),
    Confirm(86, 95, R.raw.orion_ui_click, volume = 0.58f, replacesClick = true),
    Back(140, 140, R.raw.orion_dock_swipe, volume = 0.54f),
    CarouselStep(140, 130, R.raw.orion_carousel_swipe, volume = 0.52f),
    RowSwipe(110, 115, R.raw.orion_card_row_swipe, volume = 0.44f),
    TabSwitch(140, 140, R.raw.orion_pill_nav, volume = 0.54f),
    Search(120, 150, R.raw.orion_search_activate, volume = 0.54f),
    Favorite(180, 160, R.raw.orion_wishlist_add, volume = 0.60f),
    ThemeSwitch(220, 160, R.raw.orion_orbit_add, volume = 0.58f),
    Success(260, 180, R.raw.orion_app_installed, volume = 0.60f),
    Blocked(180, 160, R.raw.orion_install_blocked, volume = 0.54f),
    Delete(180, 160, R.raw.orion_apk_delete, volume = 0.56f),

    // Retrobit built-in mini-game arcade synth tones
    Score(130, 100, rawRes = 0, volume = 0.34f),
    Collision(55, 85, rawRes = 0, volume = 0.34f),
    GameOver(230, 600, rawRes = 0, volume = 0.38f)
}

val LocalUiSounds = staticCompositionLocalOf { UiSounds() }

/** Main-thread API. Missing/failed loads are silent, never queued for later playback. */
class UiSounds internal constructor() {
    private var pool: SoundPool? = null
    private val samples = IntArray(UiSound.entries.size)
    private val loaded = HashSet<Int>()
    private val lastPlayed = LongArray(UiSound.entries.size) { -10_000L }
    private val recent = LongArray(16) { -10_000L }
    private var recentIndex = 0
    private var activeClickStream = 0
    private var clickSuppressUntil = 0L
    private var enabled = false
    private var gameplayOwners = 0
    private var lastKeyTime = Long.MIN_VALUE
    private var lastKeyCode = -1
    private var audioManager: AudioManager? = null
    private var notificationManager: NotificationManager? = null
    private var isTvDevice = false

    internal fun setEnabled(value: Boolean) {
        enabled = value
        if (!value) release()
    }

    internal fun attachSystemServices(context: Context) {
        audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
        notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager
        val uiMode = context.getSystemService(UiModeManager::class.java)?.currentModeType
        isTvDevice = uiMode == Configuration.UI_MODE_TYPE_TELEVISION
    }

    /** Respect silent/vibrate/DND on phones; Android TV boxes stay audible unless muted via media volume. */
    private fun deviceIsQuiet(): Boolean {
        if (isTvDevice) return false
        val ringer = audioManager?.ringerMode ?: AudioManager.RINGER_MODE_NORMAL
        val filter = notificationManager?.currentInterruptionFilter ?: NotificationManager.INTERRUPTION_FILTER_ALL
        return ringer != AudioManager.RINGER_MODE_NORMAL ||
            (filter != NotificationManager.INTERRUPTION_FILTER_ALL &&
                filter != NotificationManager.INTERRUPTION_FILTER_UNKNOWN)
    }

    /** Suppress menu move/confirm tones while a mini-game supplies meaningful action sounds. */
    fun beginGameplay(): () -> Unit {
        gameplayOwners++
        return { gameplayOwners = (gameplayOwners - 1).coerceAtLeast(0) }
    }

    /** Observes only: callers must still dispatch/return false. MainActivity already maps A/B. */
    fun observeKey(event: KeyEvent) {
        if (event.action != KeyEvent.ACTION_DOWN || event.repeatCount != 0) return
        if (lastKeyTime == event.eventTime && lastKeyCode == event.keyCode) return
        lastKeyTime = event.eventTime
        lastKeyCode = event.keyCode
        val sound = when (event.keyCode) {
            KeyEvent.KEYCODE_BACK, KeyEvent.KEYCODE_ESCAPE,
            KeyEvent.KEYCODE_BUTTON_B, KeyEvent.KEYCODE_BUTTON_2 -> UiSound.Back
            KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER, KeyEvent.KEYCODE_NUMPAD_ENTER,
            KeyEvent.KEYCODE_BUTTON_A, KeyEvent.KEYCODE_BUTTON_1 ->
                if (gameplayOwners == 0) UiSound.Confirm else null
            KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT,
            KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_DOWN ->
                if (gameplayOwners == 0) UiSound.Move else null
            else -> null
        }
        sound?.let(::play)
    }

    fun play(sound: UiSound) {
        if (!enabled || deviceIsQuiet()) return
        val current = pool ?: return
        val sample = samples[sound.ordinal]
        if (sample == 0 || sample !in loaded) return
        val now = SystemClock.uptimeMillis()
        // Suppress raw click when a richer gesture sound (favorite, theme switch, tab switch) just fired.
        if (sound == UiSound.Confirm && now < clickSuppressUntil) return
        if (now - lastPlayed[sound.ordinal] < sound.cooldownMs ||
            now - recent[recentIndex] < 1_000
        ) return
        // Non-linear Orion gain curve (vol^1.4) keeps quiet sounds silky and non-fatiguing.
        val gain = sound.volume.coerceIn(0f, 1f).toDouble().pow(1.4).toFloat().coerceIn(0f, 1f)
        if (sound.replacesClick) {
            if (activeClickStream != 0) current.stop(activeClickStream)
            val stream = current.play(sample, gain, gain, 1, 0, 1f)
            if (stream == 0) return
            activeClickStream = stream
        } else {
            if (activeClickStream != 0) {
                current.stop(activeClickStream)
                activeClickStream = 0
            }
            val stream = current.play(sample, gain, gain, 2, 0, 1f)
            if (stream == 0) return
            if (sound != UiSound.RowSwipe && sound != UiSound.CarouselStep) {
                clickSuppressUntil = now + 150L
            }
        }
        lastPlayed[sound.ordinal] = now
        recent[recentIndex] = now
        recentIndex = (recentIndex + 1) % recent.size
    }

    internal fun createPool(): SoundPool? {
        release()
        if (!enabled) return null
        // Media attributes follow media volume and allow clean capture in screen recordings.
        val current = SoundPool.Builder().setMaxStreams(4).setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                .build()
        ).build()
        pool = current
        current.setOnLoadCompleteListener { source, sample, status ->
            if (source === pool && status == 0) loaded.add(sample)
        }
        return current
    }

    internal fun loadEntry(expected: SoundPool, context: Context, sound: UiSound, synthFile: File?) {
        if (pool !== expected) return
        runCatching {
            val id = if (sound.rawRes != 0) {
                expected.load(context, sound.rawRes, 1)
            } else if (synthFile != null) {
                expected.load(synthFile.absolutePath, 1)
            } else 0
            if (id != 0) samples[sound.ordinal] = id
        }
    }

    internal fun release(expected: SoundPool? = pool) {
        if (pool !== expected) return // A cancelled IO job must not release a newer session.
        pool?.setOnLoadCompleteListener(null)
        pool?.release()
        pool = null
        loaded.clear()
        samples.fill(0)
        activeClickStream = 0
        clickSuppressUntil = 0L
    }
}

@Composable
fun rememberUiSounds(enabled: Boolean): UiSounds {
    val context = LocalContext.current.applicationContext
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val sounds = remember { UiSounds().apply { attachSystemServices(context) } }
    SideEffect { sounds.setEnabled(enabled) }
    DisposableEffect(sounds, lifecycle) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE || event == Lifecycle.Event.ON_STOP ||
                event == Lifecycle.Event.ON_DESTROY
            ) sounds.release()
        }
        lifecycle.addObserver(observer)
        onDispose {
            lifecycle.removeObserver(observer)
            sounds.release()
        }
    }
    LaunchedEffect(sounds, lifecycle, enabled) {
        if (!enabled) return@LaunchedEffect
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            var session: SoundPool? = null
            try {
                session = runCatching { sounds.createPool() }.getOrNull()
                if (session != null) {
                    val active = session
                    // Load tap & tick immediately for zero-latency cold start.
                    val priority = listOf(UiSound.Confirm, UiSound.Move, UiSound.CarouselStep, UiSound.Back)
                    withContext(Dispatchers.IO) {
                        priority.forEach { sounds.loadEntry(active, context, it, null) }
                    }
                    // Defer remaining WAVs + mini-game synths slightly so first frames stay buttery.
                    delay(280)
                    val synthFiles = withContext(Dispatchers.IO) {
                        runCatching { cachedSynthSounds(context) }.getOrDefault(emptyMap())
                    }
                    withContext(Dispatchers.IO) {
                        UiSound.entries
                            .filterNot { it in priority }
                            .forEach { sounds.loadEntry(active, context, it, synthFiles[it]) }
                    }
                }
                awaitCancellation()
            } finally {
                sounds.release(session)
            }
        }
    }
    return sounds
}

private val uiSoundCacheLock = Any()

private fun cachedSynthSounds(context: Context): Map<UiSound, File> = synchronized(uiSoundCacheLock) {
    UiSound.entries.filter { it.rawRes == 0 }.associateWith { sound ->
        val file = File(context.cacheDir, "ui-tone-v2-${sound.name}.wav")
        val bytes = synthesizeUiSound(sound)
        if (!file.isFile || file.length() != bytes.size.toLong()) file.writeBytes(bytes)
        file
    }
}

/** Mono 16-bit little-endian PCM at 22.05 kHz, with attack/release to avoid clicks. */
internal fun synthesizeUiSound(sound: UiSound): ByteArray {
    val rate = 22_050
    val count = rate * sound.durationMs / 1_000
    val dataSize = count * 2
    val wav = ByteBuffer.allocate(44 + dataSize).order(ByteOrder.LITTLE_ENDIAN)
    wav.put("RIFF".toByteArray(Charsets.US_ASCII)).putInt(36 + dataSize)
    wav.put("WAVEfmt ".toByteArray(Charsets.US_ASCII)).putInt(16)
    wav.putShort(1.toShort()).putShort(1.toShort()).putInt(rate).putInt(rate * 2)
    wav.putShort(2.toShort()).putShort(16.toShort())
    wav.put("data".toByteArray(Charsets.US_ASCII)).putInt(dataSize)
    var phase = 0.0
    repeat(count) { i ->
        val t = i.toDouble() / rate
        val p = i.toDouble() / (count - 1).coerceAtLeast(1)
        val frequency = when (sound) {
            UiSound.Score -> when { p < 0.33 -> 523.25; p < 0.66 -> 659.25; else -> 783.99 }
            UiSound.Collision -> 210.0 - 90.0 * p
            UiSound.GameOver -> 330.0 - 165.0 * p
            else -> 440.0 - 80.0 * p
        }
        phase += 2 * PI * frequency / rate
        val envelope = minOf(1.0, t / 0.006, (1 - p) / 0.22).coerceAtLeast(0.0)
        val tone = sin(phase) * 0.85 + sin(phase * 2) * 0.15
        wav.putShort((tone * envelope * 0.32 * Short.MAX_VALUE).toInt().toShort())
    }
    return wav.array()
}
