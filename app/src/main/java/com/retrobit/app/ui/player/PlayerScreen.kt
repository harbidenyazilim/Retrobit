package com.retrobit.app.ui.player

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.selection.toggleable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.unit.sp
import com.retrobit.app.ui.components.ConsoleIcon
import com.retrobit.app.ui.components.ConsoleWordmark
import com.retrobit.app.ui.components.CrtPowerOff
import com.retrobit.app.ui.components.CrtPowerOn
import com.retrobit.app.data.UiEffect
import com.retrobit.app.ui.components.rememberDeviceLayout
import com.retrobit.app.ui.components.LocalUiEffects
import com.retrobit.app.ui.components.LocalIsTv
import com.retrobit.app.ui.components.LocalPadUse
import com.retrobit.app.ui.components.LocalRetroTheme
import com.retrobit.app.ui.components.consoleStyle
import com.retrobit.app.ui.components.LocalConstrained
import com.retrobit.app.ui.components.focusGlow
import com.retrobit.app.ui.components.gamepadClickable
import com.retrobit.app.ui.components.rememberGamepadPresent
import com.retrobit.app.ui.components.onAccent
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.opengl.GLSurfaceView
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.os.Build
import android.view.KeyEvent
import android.view.PixelCopy
import android.view.SurfaceView
import android.view.View
import com.retrobit.app.ui.components.GamepadProfiles
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Tv
import androidx.activity.ComponentActivity
import com.retrobit.app.ui.screens.PhonePadLan
import com.retrobit.app.ui.screens.TouchLayoutEditor
import com.retrobit.app.ui.screens.openPhonepad
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.offset
import com.retrobit.app.data.TouchScreenBounds
import com.retrobit.app.data.touchScreenBounds
import com.retrobit.app.ui.components.normalizeGameFrame
import com.retrobit.app.ui.components.rememberGameFramePreview
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.DoneAll
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PowerSettingsNew
import androidx.compose.material.icons.rounded.RadioButtonUnchecked
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Smartphone
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Undo
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import com.retrobit.app.data.external.CloudLoadProgress
import com.retrobit.app.data.external.CloudLoadStage
import com.retrobit.app.data.external.ExternalImportHtmlException
import com.retrobit.app.data.external.isCloudOffline
import com.retrobit.app.data.NeoGeoZipConverter
import com.retrobit.app.data.RomCacheLimitException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.job
import kotlinx.coroutines.ensureActive
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.withFrameNanos
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.retrobit.app.R
import com.retrobit.app.RetrobitApplication
import com.retrobit.app.ui.components.regionBadge
import com.retrobit.app.billing.ArcadeReviewTrigger
import com.retrobit.app.billing.ArcadeShopNavigator
import com.retrobit.app.data.ArcadeWalletRepository
import com.retrobit.app.data.ConsoleCatalog
import com.retrobit.app.data.CheatRepository
import com.retrobit.app.data.CoreManager
import com.retrobit.app.data.FrameRateSampler
import com.retrobit.app.data.GamePerformancePolicy
import com.retrobit.app.data.GamePerformancePrefs
import com.retrobit.app.data.LibraryGame
import com.retrobit.app.data.LibretroCore
import com.retrobit.app.data.SettingsData
import com.retrobit.app.data.GamepadPrefs
import com.retrobit.app.data.TouchLayoutProfiles
import com.retrobit.app.data.StartupProgress
import com.retrobit.app.data.StartupRestoreGate
import com.retrobit.app.data.scanStartupProgress
import com.retrobit.app.ui.components.GamepadInput
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.material3.FilterChip
import com.retrobit.app.ui.components.ConsoleGlyph
import com.retrobit.app.ui.components.consoleColor
import com.retrobit.app.ui.components.RequestFocusOnWindowFocus
import com.retrobit.app.ui.components.tvFocus
import com.retrobit.app.ui.theme.consoleGradient
import com.retrobit.app.ui.theme.PixelFont
import com.retrobit.app.ui.theme.TechFont
import com.swordfish.libretrodroid.GLRetroView
import com.swordfish.libretrodroid.GLRetroViewData
import com.swordfish.libretrodroid.LibretroDroid
import com.swordfish.libretrodroid.ShaderConfig
import com.swordfish.libretrodroid.Variable
import com.swordfish.libretrodroid.ViewportAlignment
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume
import java.io.File

internal val playerGamepadKeys = setOf(
    KeyEvent.KEYCODE_BUTTON_A, KeyEvent.KEYCODE_BUTTON_B,
    KeyEvent.KEYCODE_BUTTON_C, KeyEvent.KEYCODE_BUTTON_X,
    KeyEvent.KEYCODE_BUTTON_Y, KeyEvent.KEYCODE_BUTTON_Z,
    KeyEvent.KEYCODE_BUTTON_1, KeyEvent.KEYCODE_BUTTON_2,
    KeyEvent.KEYCODE_BUTTON_3, KeyEvent.KEYCODE_BUTTON_4,
    KeyEvent.KEYCODE_BUTTON_L1, KeyEvent.KEYCODE_BUTTON_R1,
    KeyEvent.KEYCODE_BUTTON_L2, KeyEvent.KEYCODE_BUTTON_R2,
    KeyEvent.KEYCODE_BUTTON_THUMBL, KeyEvent.KEYCODE_BUTTON_THUMBR,
    KeyEvent.KEYCODE_BUTTON_START, KeyEvent.KEYCODE_BUTTON_SELECT,
    KeyEvent.KEYCODE_BUTTON_MODE,
    KeyEvent.KEYCODE_DPAD_UP, KeyEvent.KEYCODE_DPAD_DOWN,
    KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_DPAD_RIGHT,
    KeyEvent.KEYCODE_DPAD_CENTER,
    KeyEvent.KEYCODE_DPAD_UP_LEFT, KeyEvent.KEYCODE_DPAD_UP_RIGHT,
    KeyEvent.KEYCODE_DPAD_DOWN_LEFT, KeyEvent.KEYCODE_DPAD_DOWN_RIGHT
)

// Final saves must finish after activity teardown and before the next session reads them.
// Serialize them on shared IO workers without retaining a dedicated player thread.
private val saveWriteDispatcher = Dispatchers.IO.limitedParallelism(1)
private val saveWriteScope = CoroutineScope(SupervisorJob() + saveWriteDispatcher)

internal suspend fun awaitPendingSaveWrites() {
    withContext(saveWriteDispatcher) { }
}

/** Track physical shoulders per device, independently of in-game remapping. */
internal class ShoulderChord {
    private val held = mutableMapOf<Int, Int>()
    private val timers = mutableMapOf<Int, kotlinx.coroutines.Job>()

    fun startHold(device: Int, scope: kotlinx.coroutines.CoroutineScope, onHeld: () -> Unit) {
        timers[device] = scope.launch {
            delay(1_000L)
            timers.remove(device)
            if (active(held[device] ?: 0)) onHeld()
        }
    }

    private fun active(bits: Int) = bits == 3

    fun update(device: Int, key: Int, down: Boolean): Boolean {
        val bit = when (key) {
            KeyEvent.KEYCODE_BUTTON_L1 -> 1
            KeyEvent.KEYCODE_BUTTON_R1 -> 2
            else -> return false
        }
        val old = held[device] ?: 0
        val next = if (down) old or bit else old and bit.inv()
        if (next == 0) held.remove(device) else held[device] = next
        if (!active(next)) timers.remove(device)?.cancel()
        return !active(old) && active(next)
    }

    fun clear() {
        held.clear()
        timers.values.forEach { it.cancel() }
        timers.clear()
    }
}

class PlayerController {
    internal var lastPadId: Int? = null
    internal val shoulders = ShoulderChord()
    internal var onSpeedHold: (() -> Unit)? = null
    var session: RetainedPlayerSession = RetainedPlayerSession()
    @Volatile var consoleId: String = ""
    @Volatile var writesAllowed: Boolean = false

    fun bindView(current: GLRetroView) {
        if (emulationPaused) pausedTotalMs += SystemClock.elapsedRealtime() - pausedSince
        emulationPaused = false
        view = current
        writesAllowed = false
    }

    fun captureForRecreation() {
        if (!writesAllowed || !coreLoaded) return
        val current = view ?: return
        session.state = runCatching { current.serializeState().takeIf { it.isNotEmpty() } }.getOrNull()
        session.sram = runCatching {
            current.serializeSRAM(useEmulationThread = false).takeIf { it.isNotEmpty() }
        }.getOrNull()
        session.choice = "resume"
    }

    @Volatile
    var view: GLRetroView? = null

    @Volatile
    var sramFile: File? = null
    var rtcFile: File? = null
    @Volatile var rtcRestoreFailed: Boolean = false

    @Volatile
    var savesDir: File? = null

    @Volatile
    var gameId: String = ""

    @Volatile
    var activeSlot: Int = 1

    @Volatile
    var autoSaveEnabled: Boolean = true

    @Volatile
    var onRumbleEvent: ((Int, Float, Float) -> Unit)? = null

    @Volatile
    var onRequestPause: (() -> Unit)? = null

    @Volatile
    var currentShader: String = SettingsData.SHADER_DEFAULT

    /**
     * Pack ids are drawn by a Compose overlay on top of the surface; the engine shader underneath
     * only carries the base look, so these map to the closest preset.
     */
    var romName: String = ""
    @Volatile var constrainedDevice: Boolean = false
    var savesDirectory: File? = null
    var onSaveWriteFailed: (() -> Unit)? = null

    fun resolvedShader(id: String): String {
        if (lightweightGeolith(consoleId, constrainedDevice) && id != SettingsData.SHADER_CRT)
            return SettingsData.SHADER_DEFAULT
        if (id == SettingsData.SHADER_AUTO) return SettingsData.automaticShader(consoleId, romName, constrainedDevice)
        val handheld = ConsoleCatalog.isHandheld(consoleId) || (consoleId == "genesis" && romName.endsWith(".gg", true))
        return if (handheld && (id == SettingsData.SHADER_APERTURE || id == SettingsData.SHADER_SCANLINE)) {
            SettingsData.SHADER_DOTMATRIX
        } else id
    }

    fun shaderConfigFor(id: String): ShaderConfig {
        if (lightweightGeolith(consoleId, constrainedDevice)) return ShaderConfig.Default
        return when (resolvedShader(id)) {
            // Sharp reconstructs the source pixels. Only the overlay modulates the scanlines.
            SettingsData.SHADER_CRT -> ShaderConfig.Sharp
            SettingsData.SHADER_APERTURE, SettingsData.SHADER_SCANLINE -> ShaderConfig.CRT
            SettingsData.SHADER_LCD, SettingsData.SHADER_DOTMATRIX,
            SettingsData.SHADER_GHOST -> ShaderConfig.LCD
            SettingsData.SHADER_SHARP -> ShaderConfig.Sharp
            else -> ShaderConfig.Default
        }
    }

    @Volatile var fastForwardSpeed: Int = 1

    fun setFastForward(enabled: Boolean) {
        val current = view ?: return
        val maxSpeed = com.retrobit.app.data.CoreManager.maxFastForwardSpeed(consoleId)
        val speed = if (enabled && inputReady && !emulationPaused) {
            (if (fastForwardSpeed > 1) fastForwardSpeed else 2).coerceIn(1, maxSpeed)
        } else 1
        if (current.frameSpeed != speed) runCatching { current.frameSpeed = speed }
    }

    fun applySpeed(speed: Int) {
        val maxSpeed = com.retrobit.app.data.CoreManager.maxFastForwardSpeed(consoleId)
        fastForwardSpeed = speed.coerceIn(1, maxSpeed)
        val current = view ?: return
        val target = if (inputReady && !emulationPaused) fastForwardSpeed else 1
        if (current.frameSpeed != target) runCatching { current.frameSpeed = target }
    }

    fun setShader(shaderId: String) {
        currentShader = shaderId
        val v = view ?: return
        val target = shaderConfigFor(shaderId)
        runCatching {
            v.queueEvent {
                runCatching { v.shader = target }
                // A paused view only redraws on request, so show the new filter immediately.
                if (emulationPaused) runCatching { v.requestRender() }
            }
        }
    }

    @Volatile
    var emulationPaused = false
        private set

    private var pausedSince = 0L
    private var pausedTotalMs = 0L

    /** Time spent frozen behind the menu, kept out of the play-time statistic. */
    fun pausedMillis(): Long =
        pausedTotalMs + if (emulationPaused) SystemClock.elapsedRealtime() - pausedSince else 0L

    /**
     * LibretroDroid steps the core inside onDrawFrame, so on-demand rendering freezes the game
     * while the GL thread keeps serving save/load requests. frameSpeed must not be used here.
     */
    fun setEmulationPaused(paused: Boolean) {
        val current = view ?: return
        if (paused == emulationPaused || (paused && !coreLoaded)) return
        if (paused) {
            shoulders.clear()
            setFastForward(false)
        }
        emulationPaused = paused
        val now = SystemClock.elapsedRealtime()
        if (paused) pausedSince = now else pausedTotalMs += now - pausedSince
        runCatching {
            current.renderMode = if (paused) GLSurfaceView.RENDERMODE_WHEN_DIRTY
            else GLSurfaceView.RENDERMODE_CONTINUOUSLY
        }
        runCatching { current.audioEnabled = !paused }
        if (!paused && fastForwardSpeed > 1 && inputReady) {
            runCatching { current.frameSpeed = fastForwardSpeed }
        }
    }

    fun cycleShader(supporterUnlocked: Boolean): String {
        val cycle = SettingsData.FREE_SHADERS +
            if (supporterUnlocked) SettingsData.SUPPORTER_SHADERS else emptyList()
        val index = cycle.indexOf(currentShader)
        val next = cycle[(index + 1).takeIf { it in cycle.indices } ?: 0]
        setShader(next)
        return next
    }

    @Volatile
    var coreLoaded = false

    /** True while the player menu or another overlay owns gamepad input. */
    var onInputReset: (() -> Unit)? = null
    var onDisposeSurface: (() -> Unit)? = null
    var padCount: () -> Int = { 0 }
    var onSwapPlayers: (() -> Boolean)? = null
    var onTouchKey: ((Int, Int) -> Unit)? = null
    var onTouchMotion: ((Int, Float, Float) -> Unit)? = null

    @Volatile
    var menuOpen = false
        set(value) {
            if (value && !field) resetControllerInput()
            field = value
        }

    var pickerOpen = false

    /** True once the emulation surface is ready and no error overlay is shown. */
    @Volatile
    var inputReady = false

    fun stateFileForSlot(slot: Int): File {
        val dir = savesDir ?: return File("")
        val slotFile = File(dir, "${gameId}_slot$slot.state")
        if (slot == 1 && !slotFile.exists()) {
            val legacy = File(dir, "$gameId.state")
            if (legacy.exists()) return legacy
        }
        return slotFile
    }

    fun hasState(slot: Int = activeSlot): Boolean = stateFileForSlot(slot).isFile

    /** Screenshot stored next to a state so the slot picker can show what it contains. */
    fun thumbnailFileForSlot(slot: Int): File? =
        savesDir?.let { File(it, "${gameId}_slot$slot.png") }

    fun autoStateFile(): File? = savesDir?.let { File(it, "${gameId}_auto.state") }

    /** Two rolled-over copies of the newest auto state, so a damaged snapshot is not the only one. */
    private fun previousAutoStateFile(level: Int): File? =
        savesDir?.let { File(it, "${gameId}_auto.prev$level.state") }

    fun autoTimestamp(): Long? =
        autoStateFile()?.takeIf { it.isFile }?.lastModified()?.takeIf { it > 0L }

    fun slotTimestamp(slot: Int): Long? {
        val file = stateFileForSlot(slot)
        return if (file.isFile) file.lastModified() else null
    }

    // JNI snapshots must stay on main so disposal cannot destroy the core while they are queued.
    fun captureState(): ByteArray? {
        if (!writesAllowed) return null
        val current = view ?: return null
        return runCatching { current.serializeState().takeIf { it.isNotEmpty() } }.getOrNull()
    }

    fun saveState(slot: Int, data: ByteArray, thumbnail: Bitmap? = null): Boolean {
        val dir = savesDir ?: return false
        val file = File(dir, "${gameId}_slot$slot.state")
        val saved = runCatching {
            com.retrobit.app.data.AtomicFiles.write(file) { it.write(data) }
            true
        }.getOrDefault(false)
        if (saved && thumbnail != null) writeThumbnail(thumbnailFileForSlot(slot), thumbnail)
        return saved
    }

    private val autoStateScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val autoWriteLock = Any()
    private val autoFrameLock = Any()
    private var autoGeneration = 0L
    private var autoWrittenGeneration = 0L

    /** Last frame captured while the surface was alive; used when exiting torn it down. */
    private var autoFrame: Bitmap? = null

    /**
     * Grabs a frame when the menu opens, while the surface is guaranteed to be alive. Exiting
     * immediately afterwards must not lose the screenshot just because PixelCopy was too slow.
     */
    fun cacheAutoFrame() {
        val current = view ?: return
        autoStateScope.launch {
            val frame = captureFrame(current) ?: return@launch
            synchronized(autoFrameLock) {
                autoFrame?.recycle()
                autoFrame = frame
            }
        }
    }

    /** Only the native snapshot runs between frames. Never wait on the GL latch on main. */
    suspend fun saveAutoState() {
        val current = view ?: return
        val file = autoStateFile() ?: return
        val generation = ++autoGeneration
        val data = withTimeoutOrNull(3_000) {
            suspendCancellableCoroutine<ByteArray?> { continuation ->
                current.queueEvent {
                    if (!continuation.isActive) return@queueEvent
                    val bytes = if (current === view && writesAllowed && coreLoaded && !emulationPaused) {
                        runCatching { current.serializeState(useEmulationThread = false) }.getOrNull()
                    } else null
                    continuation.resume(bytes)
                }
            }
        }?.takeIf { it.isNotEmpty() } ?: return
        if (current !== view || generation != autoGeneration || !writesAllowed) return
        saveWriteScope.launch {
            if (writeAutoState(generation, data, file) && !constrainedDevice) {
                autoStateScope.launch { writeAutoThumbnail(generation, current) }
            }
        }
    }

    /** Capture while the core is alive and commit on the serialized IO queue. */
    fun saveAutoStateNow(preCaptured: ByteArray? = null): Boolean {
        val data = preCaptured?.takeIf { it.isNotEmpty() } ?: captureState() ?: return false
        val file = autoStateFile() ?: return false
        val current = view
        val generation = ++autoGeneration
        saveWriteScope.launch {
            val saved = writeAutoState(generation, data, file)
            if (saved && current != null) {
                autoStateScope.launch { writeAutoThumbnail(generation, current, preferCached = true) }
            } else if (!saved) {
                onSaveWriteFailed?.invoke()
            }
        }
        return true
    }

    private fun writeAutoState(generation: Long, data: ByteArray, file: File): Boolean {
        synchronized(autoWriteLock) {
            // A newer snapshot already landed; an older write must never win.
            if (generation <= autoWrittenGeneration) return false
            val staged = File(file.parentFile, ".${file.name}.next")
            val written = runCatching {
                com.retrobit.app.data.AtomicFiles.write(staged) { it.write(data) }
                true
            }.getOrDefault(false)
            if (!written) {
                android.util.Log.e("PlayerController", "Automatic state write failed: ${file.name}")
                runCatching { staged.delete() }
                return false
            }
            // Rotate only after the replacement snapshot is synced to disk so a failed write
            // never hides the last auto-save behind _auto.prev1.state.
            rotateAutoState(file)
            val moved = runCatching {
                java.nio.file.Files.move(
                    staged.toPath(),
                    file.toPath(),
                    java.nio.file.StandardCopyOption.REPLACE_EXISTING,
                    java.nio.file.StandardCopyOption.ATOMIC_MOVE
                )
                true
            }.recoverCatching {
                java.nio.file.Files.move(
                    staged.toPath(),
                    file.toPath(),
                    java.nio.file.StandardCopyOption.REPLACE_EXISTING
                )
                true
            }.getOrDefault(false)
            if (!moved) {
                android.util.Log.e("PlayerController", "Automatic state commit failed: ${file.name}")
                runCatching { staged.delete() }
                return false
            }
            autoWrittenGeneration = generation
            return true
        }
    }

    /** Renames, never rewrites: rotation must not add another multi-MB write on the pause path. */
    private fun rotateAutoState(current: File) {
        val baseName = current.name.removeSuffix("_auto.state")
        val prev1 = File(current.parentFile, "${baseName}_auto.prev1.state")
        val prev2 = File(current.parentFile, "${baseName}_auto.prev2.state")
        if (!current.isFile || current.length() == 0L) return
        runCatching {
            prev2.delete()
            if (prev1.isFile) {
                java.nio.file.Files.move(
                    prev1.toPath(), prev2.toPath(),
                    java.nio.file.StandardCopyOption.REPLACE_EXISTING
                )
            }
            java.nio.file.Files.move(
                current.toPath(), prev1.toPath(),
                java.nio.file.StandardCopyOption.REPLACE_EXISTING
            )
        }
    }

    private suspend fun writeAutoThumbnail(generation: Long, source: View, preferCached: Boolean = false) {
        val thumbnail = savesDir?.let { File(it, "${gameId}_auto.png") } ?: return
        // A quick exit can tear the surface down before PixelCopy answers; the frame cached when
        // the menu opened still shows the player's last screen.
        var cached = synchronized(autoFrameLock) {
            autoFrame?.copy(Bitmap.Config.ARGB_8888, false)
        }
        if (cached != null && cached.isBlankCapture()) {
            cached.recycle()
            cached = null
        }
        var live = captureFrame(source)
        if (live != null && live.isBlankCapture()) {
            live.recycle()
            live = null
        }
        // On the pause path the cached frame predates the teardown that can blacken PixelCopy.
        val frame = (if (preferCached) cached ?: live else live ?: cached) ?: return
        if (frame !== cached) cached?.recycle() else live?.recycle()
        try {
            synchronized(autoWriteLock) {
                if (generation < autoWrittenGeneration) return
                writeThumbnail(thumbnail, frame)
            }
        } finally {
            frame.recycle()
        }
    }

    /** A torn-down surface can answer PixelCopy with a fully black frame; never publish it. */
    private fun Bitmap.isBlankCapture(): Boolean {
        val stepX = (width / 24).coerceAtLeast(1)
        val stepY = (height / 24).coerceAtLeast(1)
        var dark = 0
        var total = 0
        var y = 0
        while (y < height) {
            var x = 0
            while (x < width) {
                val pixel = getPixel(x, y)
                val luma = ((pixel shr 16 and 0xFF) + (pixel shr 8 and 0xFF) + (pixel and 0xFF)) / 3
                if (luma < 8) dark++
                total++
                x += stepX
            }
            y += stepY
        }
        return total > 0 && dark >= total * 0.995
    }

    /**
     * PixelCopy normally answers within a frame. If the surface is being torn down the callback
     * may never arrive, so the wait is bounded and a late frame is recycled instead of leaked.
     */
    private suspend fun captureFrame(source: View, timeoutMs: Long = 1500L): Bitmap? =
        withContext(Dispatchers.Main) {
            withTimeoutOrNull(timeoutMs) {
                suspendCancellableCoroutine { continuation ->
                    captureGameFrame(source, touchScreenAspect(consoleId, romName)) { frame ->
                        if (continuation.isActive) {
                            continuation.resume(frame)
                        } else {
                            frame?.recycle()
                        }
                    }
                }
            }
        }

    /** 0 = none accepted, 1 = newest, 2..3 = rotated recovery points, oldest last. */
    fun loadAutoState(): Int {
        if (!writesAllowed) return 0
        val current = view ?: return 0
        val candidates = listOfNotNull(
            autoStateFile(),
            previousAutoStateFile(1),
            previousAutoStateFile(2)
        )
        candidates.forEachIndexed { index, file ->
            if (!file.isFile || file.length() == 0L) return@forEachIndexed
            val loaded = runCatching { current.unserializeState(file.readBytes()) }
                .getOrDefault(false)
            if (loaded) {
                return index + 1
            }
        }
        return 0
    }

    private fun writeThumbnail(target: File?, bitmap: Bitmap) {
        if (target == null) return
        runCatching {
            com.retrobit.app.data.AtomicFiles.write(target) { out ->
                check(bitmap.compress(Bitmap.CompressFormat.PNG, 90, out))
            }
        }
    }

    fun loadState(slot: Int = activeSlot): Boolean {
        if (!writesAllowed) return false
        val current = view ?: return false
        val file = stateFileForSlot(slot).takeIf { it.isFile } ?: return false
        val loaded = runCatching {
            current.unserializeState(file.readBytes())
        }.getOrDefault(false)
        return loaded
    }

    /** Removes a user slot and its thumbnail; the automatic recovery state is untouched. */
    fun deleteState(slot: Int): Boolean {
        val dir = savesDir ?: return false
        // Slot 1 may still use the legacy "<game>.state" name.
        val files = listOf(
            stateFileForSlot(slot),
            File(dir, "${gameId}_slot$slot.state"),
            File(dir, "${gameId}_slot$slot.png")
        ).distinct()
        var deleted = false
        for (file in files) {
            if (!file.exists()) continue
            if (!runCatching { file.delete() }.getOrDefault(false)) return false
            deleted = true
        }
        return deleted
    }

    fun pauseForSave(useCapturedSession: Boolean = false) {
        val current = view ?: return
        val ready = coreLoaded
        releaseInput()
        val preState = if (useCapturedSession) session.state else null
        val preSram = if (useCapturedSession) session.sram else null
        // Write the recovery state while the emulation thread is still alive.
        if (ready && autoSaveEnabled) saveAutoStateNow(preState)
        coreLoaded = false
        if (!ready) return
        runCatching { current.audioEnabled = false }
        runCatching { current.onPause() }
        saveSram(preSram)
    }

    fun dispose() {
        autoStateScope.cancel()
        synchronized(autoFrameLock) {
            autoFrame?.recycle()
            autoFrame = null
        }
    }

    fun resetControllerInput() {
        val reset = onInputReset
        if (reset != null) reset() else releaseInput()
    }

    /** Neutralize each affected port together on the GL thread before it next steps the core. */
    fun releaseInput(ports: Set<Int> = setOf(0), pressedKeys: Set<Pair<Int, Int>> = emptySet()) {
        shoulders.clear()
        val current = view ?: return
        setFastForward(false)
        val resetPorts = ports + pressedKeys.map { it.first }
        val extraKeys = pressedKeys.filter { (_, key) -> key !in playerGamepadKeys }
        runCatching {
            current.queueEvent {
                resetPorts.forEach { port ->
                    playerGamepadKeys.forEach { key ->
                        LibretroDroid.onKeyEvent(port, KeyEvent.ACTION_UP, key)
                    }
                    LibretroDroid.onMotionEvent(port, GLRetroView.MOTION_SOURCE_DPAD, 0f, 0f)
                    LibretroDroid.onMotionEvent(port, GLRetroView.MOTION_SOURCE_ANALOG_LEFT, 0f, 0f)
                    LibretroDroid.onMotionEvent(port, GLRetroView.MOTION_SOURCE_ANALOG_RIGHT, 0f, 0f)
                }
                extraKeys.forEach { (port, key) ->
                    LibretroDroid.onKeyEvent(port, KeyEvent.ACTION_UP, key)
                }
            }
        }
    }

    fun saveSram(preCaptured: ByteArray? = null): Boolean {
        if (!writesAllowed) return false
        val current = view ?: return false
        val file = sramFile ?: return false
        val data = runCatching {
            preCaptured?.takeIf { it.isNotEmpty() }
                ?: current.serializeSRAM(useEmulationThread = false)
        }.getOrNull()?.takeIf { it.isNotEmpty() } ?: return false
        val savesDir = savesDirectory ?: file.parentFile
        val rtcTarget = if (rtcRestoreFailed) null else rtcFile
        val rtcData = if (rtcTarget != null) {
            runCatching { current.serializeRTC(useEmulationThread = false) }
                .getOrNull()?.takeIf { it.isNotEmpty() }
        } else null
        saveWriteScope.launch {
            runCatching {
                val sramUnchanged = file.isFile && file.length() == data.size.toLong() &&
                    runCatching { file.readBytes().contentEquals(data) }.getOrDefault(false)
                val rtcUnchanged = rtcTarget == null || rtcData == null || (
                    rtcTarget.isFile && rtcTarget.length() == rtcData.size.toLong() &&
                        runCatching { rtcTarget.readBytes().contentEquals(rtcData) }.getOrDefault(false)
                    )
                if (sramUnchanged && rtcUnchanged) return@runCatching
                // Back up both files before replacing either so saves-previous stays consistent.
                if (savesDir != null) {
                    if (!sramUnchanged) com.retrobit.app.data.SaveBackupManager.backupSramBeforeOverwrite(savesDir, file)
                    if (!rtcUnchanged) {
                        com.retrobit.app.data.SaveBackupManager.backupSramBeforeOverwrite(savesDir, rtcTarget)
                    }
                }
                if (!sramUnchanged) com.retrobit.app.data.AtomicFiles.write(file) { it.write(data) }
                if (!rtcUnchanged) {
                    com.retrobit.app.data.AtomicFiles.write(rtcTarget) { it.write(rtcData) }
                }
            }.onFailure {
                android.util.Log.e("PlayerController", "SRAM write failed", it)
                onSaveWriteFailed?.invoke()
            }
        }
        return true
    }

    fun reset() {
        runCatching { view?.reset(useEmulationThread = false) }
    }

    fun availableDisks(): Int = runCatching { view?.getAvailableDisks() ?: 0 }.getOrDefault(0)

    fun currentDisk(): Int = runCatching { view?.getCurrentDisk() ?: 0 }.getOrDefault(0)

    fun changeDisk(index: Int): Boolean {
        val current = view ?: return false
        return runCatching {
            current.changeDisk(index)
            true
        }.getOrDefault(false)
    }

    fun setCheat(index: Int, enabled: Boolean, code: String) {
        runCatching { view?.setCheat(index, enabled, code) }
    }

    /** Clears all active cheats first (many cores ignore enabled=false), then applies only active codes. */
    fun applyCheatCodes(codes: List<Pair<Int, String>>, onComplete: (() -> Unit)? = null) {
        val current = view ?: run {
            onComplete?.invoke()
            return
        }
        runCatching {
            current.queueEvent {
                try {
                    runCatching { LibretroDroid.resetCheat() }
                    codes.forEach { (idx, code) ->
                        runCatching { LibretroDroid.setCheat(idx, true, code) }
                    }
                } finally {
                    onComplete?.invoke()
                }
            }
        }.onFailure { onComplete?.invoke() }
    }

    /** Re-applies the player's stored switches after a fresh core load. */
    fun applyCheats(entries: List<com.retrobit.app.data.CheatRepository.CheatEntry>) {
        applyCheatCodes(entries.filter { it.enabled }.map { it.index to it.code })
    }
}

// LibretroDroid surfaces share one native core, so ownership must outlive activity boundaries.
private class PlayerSurfaceLifecycle(
    private val activityLifecycle: Lifecycle,
    val view: GLRetroView,
    private val controller: PlayerController
) : LifecycleOwner, LifecycleEventObserver {
    private val registry = LifecycleRegistry(this)
    private var disposed = false
    override val lifecycle: Lifecycle get() = registry

    init {
        active?.dispose()
        active = this
        registry.addObserver(view)
        activityLifecycle.addObserver(this)
        controller.onDisposeSurface = { dispose() }
    }

    override fun onStateChanged(source: LifecycleOwner, event: Lifecycle.Event) {
        if (event == Lifecycle.Event.ON_DESTROY) dispose()
        else if (!disposed) registry.handleLifecycleEvent(event)
    }

    fun dispose() {
        if (disposed) return
        disposed = true
        activityLifecycle.removeObserver(this)
        if (controller.view === view) {
            controller.resetControllerInput()
            controller.inputReady = false
            controller.writesAllowed = false
            controller.coreLoaded = false
            controller.view = null
        }
        controller.onDisposeSurface = null
        // Stop audio and pause the GL thread before destroying the lifecycle observer so AAudio releases immediately.
        runCatching { view.audioEnabled = false }
        runCatching { view.onPause() }
        if (registry.currentState != Lifecycle.State.INITIALIZED &&
            registry.currentState != Lifecycle.State.DESTROYED
        ) {
            registry.currentState = Lifecycle.State.DESTROYED
        }
        registry.removeObserver(view)
        if (active === this) active = null
    }

    private companion object {
        var active: PlayerSurfaceLifecycle? = null
    }
}

internal fun lightweightGeolith(consoleId: String, constrained: Boolean) = constrained && consoleId == "neogeo"

internal fun crtOverlayAspect(consoleId: String, romName: String, screenSize: String): Float {
    val ratio = ScreenSize.ratioOf(screenSize)
    if (ratio >= 0f) return ratio
    return if (consoleId == "neogeo") 320f / 224f else touchScreenAspect(consoleId, romName)
}

private val gearExtensions = setOf("gg", "sms", "sg")

// The front-end draws the glass separately. Lock both layers to the same
// viewport while the overlay is visible, even across core geometry changes.
internal fun playerViewportAspect(consoleId: String, romName: String, screenSize: String, shader: String): Float {
    val overlay = shader == SettingsData.SHADER_CRT || shader in SettingsData.SUPPORTER_SHADERS
    // Gearsystem's 1:1 PAR reports a zero display aspect. This version of
    // LibretroDroid only falls back to width / height for *negative* aspects.
    val gear = consoleId == "genesis" && romName.substringAfterLast('.').lowercase() in gearExtensions
    return if (gear || (overlay && (consoleId == "genesis" || consoleId == "neogeo"))) {
        crtOverlayAspect(consoleId, romName, screenSize)
    } else ScreenSize.ratioOf(screenSize)
}

internal fun playerPrefersLowLatencyAudio(consoleId: String, constrained: Boolean): Boolean =
    consoleId != "gba" && !constrained

internal fun needsMvsBootMask(consoleId: String, variables: Map<String, String>): Boolean =
    consoleId == "neogeo" && variables["geolith_system_type"] == "mvs"

internal fun neoGeoBootDuration(mvs: Boolean, firstPlay: Boolean, restoring: Boolean): Long =
    if (mvs && firstPlay && !restoring) 2_400L else 950L

@Composable
private fun NeoGeoBootMask(surface: SurfaceView?, mvs: Boolean, restoring: Boolean, duration: Long, running: Boolean, animate: Boolean, onDone: () -> Unit) {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val constrained = LocalConstrained.current
    val opacity = remember { Animatable(1f) }
    val progress = remember { Animatable(0f) }
    // The constrained box advances more slowly through MVS power-on diagnostics.
    val baseDuration = if (constrained && mvs && !restoring) 4_500L else duration
    var remaining by remember(baseDuration) { androidx.compose.runtime.mutableLongStateOf(baseDuration) }
    var checks by remember(surface) { mutableIntStateOf(0) }
    LaunchedEffect(running, animate, baseDuration, lifecycle, surface) {
        if (!running) return@LaunchedEffect
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            // Only count time while the game can advance, never while the menu is paused.
            val start = SystemClock.uptimeMillis()
            val sweep = if (animate) launch {
                progress.animateTo(1f, tween(remaining.toInt(), easing = LinearEasing))
            } else null
            try {
                delay(remaining)
            } finally {
                remaining = (remaining - (SystemClock.uptimeMillis() - start)).coerceAtLeast(0L)
                sweep?.cancel()
            }
            // Slow boxes may still be displaying the MVS green memory test.
            // Stop on the first normal picture, failed copy or bounded timeout.
            if (surface != null && mvs && !restoring) {
                while (checks < 24) {
                    checks++
                    val pixels = kotlinx.coroutines.withTimeoutOrNull(450L) { sampleStartupPicture(surface) } ?: break
                    val blank = pixels.all { (it and 0xf0f0f0) == 0 }
                    if (!isMvsMemoryTest(pixels) && (!blank || checks > 6)) break
                    delay(200)
                }
            }
            if (animate) opacity.animateTo(0f, tween(180))
            onDone()
        }
    }
    NeoGeoMarquee(mvs, constrained, { if (animate) progress.value else 1f },
        Modifier.fillMaxSize().graphicsLayer { alpha = opacity.value })
}

internal fun isMvsMemoryTest(pixels: IntArray): Boolean {
    var green = 0
    for (rgb in pixels) {
        val g = rgb ushr 8 and 255
        if (g > 150 && g > (rgb ushr 16 and 255) + 80 && g > (rgb and 255) + 65) green++
    }
    return green > pixels.size / 3
}

@Composable
fun PlayerScreen(
    game: LibraryGame,
    controller: PlayerController,
    onExit: (reason: String) -> Unit
) {
    val context = LocalContext.current
    val app = remember(context) { context.applicationContext as RetrobitApplication }
    // Core options are applied once, so wait for persisted preferences before creating the view.
    val storedSettings = app.container.settingsRepository.settings
        .collectAsStateWithLifecycle(initialValue = null).value ?: return
    PlayerContent(game, controller, onExit, app, storedSettings)
}

@Composable
private fun PlayerContent(
    game: LibraryGame,
    controller: PlayerController,
    onExit: (String) -> Unit,
    app: RetrobitApplication,
    storedSettings: SettingsData
) {
    val context = LocalContext.current
    val wallet = remember(app) { ArcadeWalletRepository.get(app) }
    val coreManager = app.container.coreManager
    val libraryRepository = app.container.libraryRepository
    val importer = app.container.romImporter
    val scope = rememberCoroutineScope()

    val console = remember(game.consoleId) { ConsoleCatalog.get(game.consoleId) }
    var romFile by remember(game.id) { mutableStateOf<File?>(null) }
    val romName = romFile?.name ?: game.pendingEntry?.takeUnless {
        game.isCloudRom || it.substringAfterLast("!/") == NeoGeoZipConverter.PENDING_NEO_ZIP_MARKER
    } ?: game.fileName.ifBlank { game.filePath }
    val lightGeolith = lightweightGeolith(game.consoleId, app.container.constrained)
    var core by remember(game.id) { mutableStateOf(coreManager.coreFor(game.consoleId, romName)) }
    val isTr = remember { java.util.Locale.getDefault().language == "tr" }
    val deviceLayout = rememberDeviceLayout(storedSettings.layoutMode)
    val isTv = deviceLayout == SettingsData.LAYOUT_TV
    val padPresent = isTv || rememberGamepadPresent()
    val padUse = padPresent
    val animatePlayer = storedSettings.animates(UiEffect.PLAYER)
    val portrait = LocalConfiguration.current.orientation == Configuration.ORIENTATION_PORTRAIT

    val sramFile = remember(game.id) { File(coreManager.savesDirectory, "${game.id}.srm") }
    val rtcFile = remember(game.id) { File(coreManager.savesDirectory, "${game.id}.rtc") }
    controller.sramFile = sramFile
    controller.rtcFile = rtcFile
    controller.savesDirectory = coreManager.savesDirectory
    controller.constrainedDevice = app.container.constrained
    controller.savesDir = coreManager.savesDirectory
    controller.gameId = game.id
    controller.consoleId = game.consoleId
    DisposableEffect(game.id, romName) {
        val link = PhoneConsoleLink.publish(context, game.consoleId, romName) {
            controller.coreLoaded && controller.inputReady && !controller.menuOpen
        }
        onDispose { link.close() }
    }

    // Activity state/retained bytes turn an already-started game into Resume on recreation.
    // A saveable copy of the original Fresh choice would otherwise boot fresh after process death.
    var startupChoice by remember(game.id) { mutableStateOf(controller.session.choice) }
    val startupMode = remember(game.id) {
        when (storedSettings.startupBehavior) {
            SettingsData.STARTUP_RESUME, SettingsData.STARTUP_FRESH -> storedSettings.startupBehavior
            else -> SettingsData.STARTUP_ASK
        }
    }
    val firstPlay = remember(game.id) { game.playCount == 0 }
    var startupProgress by remember(game.id) { mutableStateOf<StartupProgress?>(null) }
    var startupFailed by remember { mutableStateOf(false) }
    var sramReadFailed by remember { mutableStateOf(false) }
    var skipBootSram by remember(game.id) { mutableStateOf(false) }
    var startupScanVersion by remember { mutableIntStateOf(0) }
    var bootPrepared by remember { mutableStateOf(false) }
    var bootSram by remember { mutableStateOf<ByteArray?>(null) }
    var sessionReady by remember { mutableStateOf(false) }
    var bootFlash by remember(game.id) { mutableStateOf(false) }
    var exitingCrt by remember(game.id) { mutableStateOf(false) }
    val effectiveGamepad = storedSettings.effectiveGamepad(game.id, game.consoleId)

    // Resolving the initial choice must not cancel the preparation that resolved it.
    LaunchedEffect(game.id, startupScanVersion) {
        bootPrepared = false
        // Do not read a previous game session until all queued snapshots have committed.
        awaitPendingSaveWrites()
        val inventory = withContext(Dispatchers.IO) {
            runCatching { scanStartupProgress(coreManager.savesDirectory, game.id) }
        }
        val available = inventory.getOrNull()
        startupProgress = available
        startupFailed = inventory.isFailure
        if (available == null) return@LaunchedEffect
        val choice = startupChoice ?: when {
            !available.canResume -> SettingsData.STARTUP_FRESH
            startupMode == SettingsData.STARTUP_RESUME -> SettingsData.STARTUP_RESUME
            startupMode == SettingsData.STARTUP_FRESH -> SettingsData.STARTUP_FRESH
            else -> null
        }
        if (choice == null) return@LaunchedEffect
        startupChoice = choice
        controller.session.choice = choice
        controller.onInputReset?.invoke()
        val result = if (skipBootSram) {
            Result.success(null)
        } else {
            withContext(Dispatchers.IO) {
                val cached = controller.session.sram
                if (cached != null) {
                    Result.success(cached)
                } else {
                    when (val read = com.retrobit.app.data.SaveBackupManager.readSramSafely(sramFile)) {
                        com.retrobit.app.data.SramReadResult.Missing -> Result.success(null)
                        is com.retrobit.app.data.SramReadResult.Loaded -> Result.success(read.bytes)
                        is com.retrobit.app.data.SramReadResult.ReadError -> Result.failure(read.cause)
                    }
                }
            }
        }
        sramReadFailed = result.isFailure
        startupFailed = result.isFailure || (choice == SettingsData.STARTUP_RESUME &&
            controller.session.state == null && !available.canResume)
        bootSram = result.getOrNull()
        bootPrepared = !startupFailed
    }

    val displayOverride = storedSettings.gameDisplayOverrides[game.id]
    val consoleDisplay = storedSettings.consoleDisplayPrefs[game.consoleId]
    val supporterUnlocked = storedSettings.supporterUnlocked
    val effectiveSmoothSound = displayOverride?.smoothSound ?: consoleDisplay?.smoothSound ?: storedSettings.smoothSound
    val effectiveScreenSize = displayOverride?.screenSize ?: consoleDisplay?.screenSize ?: storedSettings.screenSize
    val requestedShader = displayOverride?.shader ?: consoleDisplay?.shader ?: storedSettings.defaultShader
    controller.romName = romName
    val preferredShader = if (lightGeolith && requestedShader != SettingsData.SHADER_CRT) SettingsData.SHADER_DEFAULT else requestedShader.let {
        if (!supporterUnlocked && it in SettingsData.SUPPORTER_SHADERS) {
            SettingsData.SHADER_DEFAULT
        } else {
            it
        }
    }
    val slotLimit = if (supporterUnlocked) SettingsData.SUPPORTER_SLOTS else SettingsData.FREE_SLOTS
    val performanceMode = GamePerformancePolicy.normalizeMode(displayOverride?.performance?.mode)
    val pspConstrained = game.consoleId == "psp" && (
        app.container.constrained || Build.SUPPORTED_ABIS.firstOrNull().let {
            it == "armeabi-v7a" || it == "armeabi"
        }
        )
    var activePerformanceMode by remember(game.id) {
        mutableStateOf(GamePerformancePolicy.resolvedMode(displayOverride?.performance))
    }
    // Live samples use automaticMode's hysteresis. Re-reading each persisted sample here
    // would switch back to Balanced as soon as the 50 fps entry threshold is crossed.
    LaunchedEffect(game.id, performanceMode, displayOverride?.performance != null) {
        activePerformanceMode = GamePerformancePolicy.resolvedMode(displayOverride?.performance)
    }
    val cyclePerformanceMode: () -> Unit = {
        val next = GamePerformancePolicy.nextMode(performanceMode)
        activePerformanceMode = GamePerformancePolicy.resolvedMode(
            GamePerformancePrefs(mode = next, averageFps = displayOverride?.performance?.averageFps)
        )
        scope.launch {
            app.container.settingsRepository.setGamePerformance(
                game.id,
                GamePerformancePrefs(
                    mode = next,
                    averageFps = displayOverride?.performance?.averageFps,
                    sampledAt = displayOverride?.performance?.sampledAt ?: 0L
                )
            )
        }
    }

    var activeSlot by remember { mutableIntStateOf(controller.activeSlot) }
    var slotVersion by remember { mutableIntStateOf(0) }
    var currentShader by remember { mutableStateOf(preferredShader) }
    var previewShader by remember { mutableStateOf<String?>(null) }
    var previewShaderSeconds by remember { mutableIntStateOf(0) }
    var supporterUpgradeHighlight by remember { mutableStateOf<String?>(null) }
    var playerSupporterPrice by remember { mutableStateOf<String?>(null) }
    var playerBillingGateway by remember { mutableStateOf<com.retrobit.app.billing.SupporterPurchaseGateway?>(null) }

    LaunchedEffect(preferredShader, previewShader) {
        val target = previewShader ?: preferredShader
        currentShader = target
        controller.setShader(target)
    }

    LaunchedEffect(supporterUnlocked) {
        if (!supporterUnlocked && activeSlot > SettingsData.FREE_SLOTS) {
            activeSlot = 1
            controller.activeSlot = 1
        }
    }

    var attempt by remember { mutableIntStateOf(0) }
    var coreFile by remember { mutableStateOf<File?>(null) }
    var romFailed by remember { mutableStateOf(false) }
    var tokenBlocked by remember(game.id) { mutableStateOf(false) }
    var cacheFailure by remember { mutableStateOf<Int?>(null) }
    var coreFailed by remember { mutableStateOf(false) }
    var playerView by remember { mutableStateOf<GLRetroView?>(null) }
    var surfaceLifecycle by remember { mutableStateOf<PlayerSurfaceLifecycle?>(null) }

    LaunchedEffect(activePerformanceMode, playerView, pspConstrained) {
        if (game.consoleId != "psp") return@LaunchedEffect
        val view = playerView ?: return@LaunchedEffect
        val updates = GamePerformancePolicy.runtimeVariables(activePerformanceMode, pspConstrained)
        if (updates.isNotEmpty()) {
            runCatching { view.updateVariables(*updates.map { (key, value) -> Variable(key, value) }.toTypedArray()) }
            runCatching { view.requestRender() }
        }
    }

    var surfaceReady by remember { mutableStateOf(false) }
    var glError by remember { mutableStateOf<Int?>(null) }
    var viewGeneration by remember { mutableIntStateOf(0) }
    // The stored layout mode arrives a frame after the first composition, so derive the overlay
    // visibility instead of latching it: a TV has no touchscreen to press these buttons with.
    var overlayRequested by remember { mutableStateOf(true) }
    // New games and pad connection changes clear the eye override; ordinary recomposition keeps it.
    var touchForced by remember(game.id, padPresent) { mutableStateOf(false) }
    val overlayVisible = overlayRequested && !isTv
    val showTouch = touchControlsVisible(overlayVisible, padPresent, touchForced)
    // Portrait touch play splits the stage: the picture keeps the top band, the thumbs own the bottom.
    val portraitStage = portrait && showTouch

    var menuVisible by remember { mutableStateOf(false) }
    var autoSaveStamp by remember { mutableStateOf<Long?>(null) }
    var status by remember { mutableStateOf<String?>(null) }

    DisposableEffect(supporterUnlocked) {
        if (supporterUnlocked) {
            previewShader = null
            previewShaderSeconds = 0
            supporterUpgradeHighlight = null
            playerBillingGateway = null
            onDispose { }
        } else {
            val gw = com.retrobit.app.billing.SupporterPurchase.create(app) { result ->
                when (result) {
                    is com.retrobit.app.billing.SupporterPurchaseResult.Price ->
                        playerSupporterPrice = result.label
                    is com.retrobit.app.billing.SupporterPurchaseResult.Purchased -> {
                        val activePreview = previewShader
                        previewShader = null
                        previewShaderSeconds = 0
                        supporterUpgradeHighlight = null
                        scope.launch {
                            app.container.settingsRepository.setSupporter(true, result.source)
                            if (activePreview != null) {
                                app.container.settingsRepository.setGameDisplay(game.id, activePreview)
                            }
                        }
                        status = context.getString(R.string.supporter_unlocked_msg)
                    }
                    com.retrobit.app.billing.SupporterPurchaseResult.Pending ->
                        status = context.getString(R.string.supporter_purchase_pending)
                    is com.retrobit.app.billing.SupporterPurchaseResult.Failed ->
                        status = context.getString(R.string.supporter_purchase_failed)
                    else -> Unit
                }
            }
            playerBillingGateway = gw
            runCatching { gw.start() }
            onDispose {
                runCatching { gw.close() }
                if (playerBillingGateway === gw) playerBillingGateway = null
            }
        }
    }

    LaunchedEffect(previewShader) {
        val active = previewShader ?: return@LaunchedEffect
        var left = 12
        previewShaderSeconds = left
        while (left > 0 && previewShader == active) {
            delay(1_000L)
            if (!menuVisible && supporterUpgradeHighlight == null) {
                left--
                previewShaderSeconds = left
            }
        }
        if (previewShader == active) {
            previewShader = null
            previewShaderSeconds = 0
        }
    }
    var slotBusy by remember { mutableStateOf(false) }
    var quickSaveSlot by remember { mutableStateOf<Int?>(null) }

    val cheatRepository = app.container.cheatRepository
    var cheatPack by remember(game.id) { mutableStateOf<CheatRepository.CheatPack?>(null) }
    var cheatsLoaded by remember(game.id) { mutableStateOf(false) }
    var cheatsSearched by remember(game.id) { mutableStateOf(false) }
    var cheatBusy by remember(game.id) { mutableStateOf(false) }
    var cheatError by remember(game.id) { mutableStateOf<String?>(null) }

    val saveWriteFailedLabel = stringResource(R.string.player_save_write_failed)
    val cheatsCrashDisabledLabel = stringResource(R.string.player_cheats_crash_disabled)
    LaunchedEffect(saveWriteFailedLabel) {
        controller.onSaveWriteFailed = {
            scope.launch(kotlinx.coroutines.Dispatchers.Main.immediate) {
                status = saveWriteFailedLabel
            }
        }
    }

    // The core starts without cheats, so the switches saved for this game are re-applied here.
    LaunchedEffect(game.id, sessionReady) {
        if (!sessionReady) return@LaunchedEffect
        val crashedWithCheats = cheatRepository.checkCrashAndDisableCheats(game.id)
        val stored = cheatRepository.load(game.id)
        if (stored != null) {
            cheatPack = stored
            if (crashedWithCheats) {
                status = cheatsCrashDisabledLabel
            } else {
                val codes = cheatRepository.activeCodesToApply(game.consoleId, stored)
                if (codes.isNotEmpty()) {
                    cheatRepository.markApplying(game.id)
                    controller.applyCheatCodes(codes) {
                        cheatRepository.clearApplying()
                        cheatRepository.markSessionActive(game.id)
                    }
                }
            }
        }
        cheatsLoaded = true
    }

    // An explicit game preset wins over the console preset, including for early PS1 titles.
    val effectivePs1Digital = game.consoleId == "ps1" &&
        storedSettings.effectiveConsolePreset(game.id, game.consoleId) != GamepadProfiles.PRESET_PS1_DUALSHOCK
    fun selectPs1Controller(digital: Boolean) {
        val preset = if (digital) GamepadProfiles.PRESET_PS1_DIGITAL else GamepadProfiles.PRESET_PS1_DUALSHOCK
        scope.launch {
            app.container.settingsRepository.setGamepadForGame(game.id, effectiveGamepad.copy(consolePreset = preset))
        }
    }
    LaunchedEffect(playerView, sessionReady, game.consoleId, effectivePs1Digital) {
        if (!sessionReady || game.consoleId != "ps1") return@LaunchedEffect
        val view = playerView ?: return@LaunchedEffect
        val wantDigital = effectivePs1Digital
        view.queueEvent {
            runCatching {
                val allControllers = view.getControllers()
                for (port in 0 until minOf(4, allControllers.size)) {
                    val types = allControllers[port]
                    val match = if (wantDigital) {
                        types.firstOrNull {
                            val d = it.description?.lowercase(java.util.Locale.ROOT).orEmpty()
                            "standard" in d || "digital" in d || "retropad" in d
                        }
                    } else {
                        types.firstOrNull {
                            val d = it.description?.lowercase(java.util.Locale.ROOT).orEmpty()
                            "dualshock" in d || "analog" in d
                        }
                    }
                    if (match != null && match.id >= 0) view.setControllerType(port, match.id)
                }
            }
        }
    }

    // Auto-select touch Light Gun controller on phones/tablets only (never on TV).
    LaunchedEffect(playerView, sessionReady, isTv, game.id) {
        if (isTv || !sessionReady) return@LaunchedEffect
        val view = playerView ?: return@LaunchedEffect
        if (!LightGunGames.isLightGunGame(game.consoleId, game.title, controller.romName)) return@LaunchedEffect
        val targetPort = if (game.consoleId == "genesis") 0 else 1
        view.queueEvent {
            runCatching {
                val allControllers = view.getControllers()
                if (targetPort < allControllers.size) {
                    val match = allControllers[targetPort].firstOrNull {
                        val d = it.description?.lowercase(java.util.Locale.ROOT).orEmpty()
                        "zapper" in d || "superscope" in d || "super scope" in d || "light phaser" in d || "lightgun" in d
                    }
                    if (match != null && match.id >= 0) view.setControllerType(targetPort, match.id)
                }
            }
        }
    }

    // Collect Libretro rumble events and dispatch to physical controllers / Wi-Fi PhonePads.
    LaunchedEffect(playerView, sessionReady) {
        val view = playerView ?: return@LaunchedEffect
        if (!sessionReady) return@LaunchedEffect
        runCatching {
            view.getRumbleEvents().collect { rumble ->
                controller.onRumbleEvent?.invoke(rumble.port, rumble.strengthWeak, rumble.strengthStrong)
            }
        }
    }

    LaunchedEffect(storedSettings.autoSaveState) {
        controller.autoSaveEnabled = storedSettings.autoSaveState
    }

    // Keep periodic recovery separate from the user's slots. Refresh timestamps on menu open.
    LaunchedEffect(sessionReady, storedSettings.autoSaveState) {
        if (!sessionReady || !storedSettings.autoSaveState) return@LaunchedEffect
        while (true) {
            delay(120_000)
            if (controller.coreLoaded && !controller.emulationPaused) {
                controller.saveAutoState()
            }
        }
    }

    val savedLabel = stringResource(R.string.player_state_saved)
    val stateFailedLabel = stringResource(R.string.player_state_failed)
    val stateLoadedLabel = stringResource(R.string.player_state_loaded)
    val olderStateLoadedLabel = stringResource(R.string.player_state_loaded_older)
    val resetLabel = stringResource(R.string.player_reset_done)
    val cheatOfflineLabel = stringResource(R.string.player_cheats_offline)

    SideEffect {
        controller.menuOpen = menuVisible || quickSaveSlot != null || slotBusy || exitingCrt || supporterUpgradeHighlight != null || startupChoice == null || startupFailed || !sessionReady
        controller.inputReady = sessionReady && surfaceReady && glError == null && !exitingCrt && supporterUpgradeHighlight == null && playerView === controller.view
        controller.setEmulationPaused(menuVisible || quickSaveSlot != null || slotBusy || exitingCrt || supporterUpgradeHighlight != null || !sessionReady || startupFailed || glError != null)
    }

    var firmwareProblem by remember(game.id) { mutableStateOf<String?>(null) }
    var hleInUse by remember(game.id) { mutableStateOf(false) }
    var runtimeVars by remember(game.id) { mutableStateOf<Map<String, String>>(emptyMap()) }
    var uiSpeed by remember(game.id) { mutableIntStateOf(controller.fastForwardSpeed) }
    val speedSteps = remember(game.consoleId) {
        listOf(1, 2, 3, 4, 6, 8).filter { it <= CoreManager.maxFastForwardSpeed(game.consoleId) }
    }
    val cycleSpeed: () -> Unit = {
        val next = speedSteps[(speedSteps.indexOf(controller.fastForwardSpeed) + 1) % speedSteps.size]
        controller.applySpeed(next)
        uiSpeed = next
        if (next > 1) scope.launch {
            app.container.settingsRepository.setLastFastForwardSpeed(next)
        }
        status = context.getString(R.string.player_speed_row, "${next}×")
    }
    val lastSpeed by rememberUpdatedState(storedSettings.lastFastForwardSpeed)
    DisposableEffect(controller, game.id) {
        controller.onSpeedHold = {
            controller.applySpeed(if (controller.fastForwardSpeed > 1) 1 else lastSpeed.coerceAtLeast(2))
            uiSpeed = controller.fastForwardSpeed
            status = context.getString(R.string.player_speed_row, "${uiSpeed}×")
        }
        onDispose {
            controller.shoulders.clear()
            controller.onSpeedHold = null
        }
    }
    val cloud = remember(game.id, attempt) { CloudLaunch() }
    var cloudFailure by remember(game.id, attempt) { mutableStateOf<Exception?>(null) }
    val prepareLaunch = !game.isCloudRom || (startupChoice != null && !startupFailed)
    LaunchedEffect(attempt, game.id, prepareLaunch) {
        if (!prepareLaunch) return@LaunchedEffect
        firmwareProblem = null
        coreFile = null
        romFile = null
        romFailed = false
        tokenBlocked = false
        cacheFailure = null
        cloudFailure = null
        cloud.progress.value = null
        coreFailed = false
        if (core == null) {
            coreFailed = true
            return@LaunchedEffect
        }
        val resolved = try {
            if (game.isCloudRom) {
                cloud.job = coroutineContext.job
                try {
                    val externalImporter = app.container.externalDownloadImporter
                    wallet.refreshDailyRefill()
                    val alreadyCached = withContext(Dispatchers.IO) { externalImporter.isCloudRomCached(game) }
                    val cost = if (alreadyCached || wallet.state.value.hasUnlimitedPass) 0
                        else ArcadeWalletRepository.COST_CLOUD_PLAY
                    var playable: File? = null
                    var saveRequested = false
                    val allowed = wallet.withCharge(cost) { commit ->
                        var cacheHit = false
                        playable = externalImporter.prepareCloudRom(
                            game, storedSettings.allowExternalLocalNetwork,
                            cacheOnly = alreadyCached, onCacheHit = { cacheHit = true }
                        ) { progress -> cloud.progress.value = progress }
                        // A concurrent launch may have populated the cache during the debit.
                        cloud.acceptingSave = false
                        saveRequested = cloud.keepOnDevice
                        if (!cacheHit && !saveRequested) commit()
                    }
                    if (!allowed) {
                        tokenBlocked = true
                        return@LaunchedEffect
                    }
                    if (saveRequested) {
                        val saveCost = if (wallet.state.value.hasUnlimitedPass) 0 else ArcadeWalletRepository.COST_CLOUD_SAVE
                        val saved = wallet.withCharge(saveCost) { commit ->
                            val permanent = externalImporter.persistCloudRomToLibrary(
                                game, storedSettings.allowExternalLocalNetwork
                            ) { cloud.progress.value = it }
                            kotlinx.coroutines.currentCoroutineContext().ensureActive()
                            withContext(NonCancellable) {
                                app.container.libraryRepository.updateGameStorage(game.id, permanent.absolutePath, null)
                                commit()
                            }
                            playable = permanent
                        }
                        if (!saved) {
                            tokenBlocked = true
                            return@LaunchedEffect
                        }
                    }
                    checkNotNull(playable)
                } finally {
                    cloud.job = null
                }
            } else importer.prepareRom(game)
        } catch (limit: RomCacheLimitException) {
            cacheFailure = if (limit.tooLarge) R.string.import_issue_large else R.string.import_issue_storage
            null
        } catch (cancelled: kotlinx.coroutines.CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            if (game.isCloudRom) cloudFailure = error
            null
        }
        if (resolved == null) {
            romFailed = true
            return@LaunchedEffect
        }
        val neoVariables = if (game.consoleId == "neogeo") {
            val fw = withContext(Dispatchers.IO) {
                com.retrobit.app.data.NeoGeoFirmware.read(coreManager.systemDirectory)
            }
            val variables = coreManager.neoGeoVariables(fw, storedSettings.neogeoBiosMode)
            val mode = variables.getValue("geolith_system_type")
            val missing = fw.missing(mode)
            android.util.Log.i("RetroPlayer", "firmware mode=$mode missing=$missing")
            if (missing.isNotEmpty()) {
                val archive = if (mode == "aes") "aes.zip" else "neogeo.zip"
                firmwareProblem = "$archive · " + context.getString(R.string.bios_entries_missing, missing.joinToString(", ")) +
                    "\n" + context.getString(R.string.player_neogeo_incomplete)
                coreFailed = true
                return@LaunchedEffect
            }
            variables
        } else null
        // The prepared file names the real format, e.g. an .sms unpacked for the SEGA card.
        val selected = coreManager.coreFor(game.consoleId, resolved.name)
        core = selected
        if (selected == null || !coreManager.isAvailable(selected)) {
            coreFailed = true
            return@LaunchedEffect
        }
        val (preparedVars, missingPs1Bios) = withContext(Dispatchers.IO) {
            coreManager.prepareSystemAssets(game.consoleId)
            val mode = when {
                game.isCloudRom -> "cloud"
                game.filePath.startsWith("content://") -> "linked"
                else -> "imported"
            }
            val bios = runCatching {
                coreManager.biosChecklist().filter { it.installed && it.consoleId == game.consoleId }
                    .map { it.fileName }.sorted()
            }.getOrDefault(emptyList())
            android.util.Log.i("RetroPlayer", "session_start consoleId=${game.consoleId} " +
                "core=${coreManager.coreFile(selected).name} mode=$mode rom=${resolved.name} " +
                "biosCount=${bios.size} bios=[${bios.joinToString(",")}]")
            val gameOpts = storedSettings.gameDisplayOverrides[game.id]?.coreOptions.orEmpty()
            val variables = neoVariables ?: coreManager.runtimeInitVariables(
                consoleId = game.consoleId,
                settings = storedSettings,
                userOptions = gameOpts,
                smoothSound = effectiveSmoothSound,
                constrained = controller.constrainedDevice || pspConstrained,
                performanceMode = activePerformanceMode,
                armDynarec = Build.SUPPORTED_ABIS.firstOrNull() != "x86_64"
            )
            variables to (game.consoleId == "ps1" && variables["pcsx_rearmed_bios"] == "auto" && !coreManager.hasPs1Bios())
        }
        hleInUse = missingPs1Bios || preparedVars["pcsx_rearmed_bios"] == "HLE"
        val launchNotice = when {
            missingPs1Bios -> R.string.player_ps1_hle_notice
            game.consoleId == "psp" && app.container.constrained -> R.string.player_psp_constrained_notice
            else -> null
        }
        launchNotice?.let { android.widget.Toast.makeText(context, it, android.widget.Toast.LENGTH_LONG).show() }
        runtimeVars = preparedVars
        coreFile = coreManager.coreFile(selected)
        romFile = resolved
    }

    val mvsBoot = needsMvsBootMask(game.consoleId, runtimeVars)
    var neoGeoBootRevealed by remember(game.id, viewGeneration) { mutableStateOf(false) }
    val canShowBoot = (!game.isCloudRom || romFile != null) && startupChoice != null && !startupFailed && !coreFailed && !romFailed &&
        core != null && glError == null && !exitingCrt
    val neoGeoBoot = game.consoleId == "neogeo"
    val showNeoGeoBoot = neoGeoBoot && runtimeVars.isNotEmpty() && !neoGeoBootRevealed && canShowBoot
    val restoringStartup = startupChoice == SettingsData.STARTUP_RESUME || controller.session.state != null
    var bootFlashStarted by remember(game.id, viewGeneration) { mutableStateOf(false) }
    LaunchedEffect(canShowBoot, neoGeoBoot, viewGeneration) {
        if (neoGeoBoot || !canShowBoot) {
            bootFlash = false
        } else if (!bootFlashStarted && animatePlayer) {
            bootFlashStarted = true
            bootFlash = true
        }
    }

    var firstFrameRendered by remember(playerView) { mutableStateOf(false) }
    var frameTimedOut by remember(playerView) { mutableStateOf(false) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    var beforeWarningWrites by remember(playerView) { mutableStateOf(false) }
    var frozen by remember(playerView) { mutableStateOf(false) }
    var pictureChecked by remember(playerView) { mutableStateOf(false) }
    val monitor = !lightGeolith && game.consoleId == "neogeo" && sessionReady && firstFrameRendered &&
        !pictureChecked && !showNeoGeoBoot && !menuVisible && !slotBusy &&
        quickSaveSlot == null && !exitingCrt && glError == null
    LaunchedEffect(playerView, lifecycle, monitor) {
        val view = playerView ?: return@LaunchedEffect
        if (!monitor) return@LaunchedEffect
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            // A GL draw event alone says nothing about whether the core is producing a picture.
            // Sample the game surface only. A failed copy is never a black frame.
            val initial = sampleStartupPicture(view) ?: return@repeatOnLifecycle
            // Once the picture changes, startup succeeded. Avoid ongoing PixelCopy during play.
            for (sample in 1..4) {
                delay(5_000)
                if (controller.view !== view || controller.emulationPaused) return@repeatOnLifecycle
                val next = sampleStartupPicture(view) ?: return@repeatOnLifecycle
                if (!initial.contentEquals(next)) {
                    pictureChecked = true
                    return@repeatOnLifecycle
                }
            }
            pictureChecked = true
            android.util.Log.w("RetroPlayer", "startup_picture_static seconds=20 black=" +
                initial.all { (it and 0xffffff) == 0 })
            beforeWarningWrites = controller.writesAllowed
            frozen = true
            controller.onInputReset?.invoke()
            controller.writesAllowed = false
            sessionReady = false
            controller.setEmulationPaused(true)
        }
    }
    val waitingForFrame = playerView != null && !firstFrameRendered && !startupFailed && glError == null &&
        (!surfaceReady || sessionReady) && !menuVisible && quickSaveSlot == null && !slotBusy && !exitingCrt
    LaunchedEffect(playerView, lifecycle, waitingForFrame) {
        if (!waitingForFrame) return@LaunchedEffect
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            delay(15_000L)
            if (firstFrameRendered || controller.view !== playerView || menuVisible ||
                quickSaveSlot != null || slotBusy || exitingCrt || startupFailed || glError != null) return@repeatOnLifecycle
            controller.writesAllowed = false
            controller.inputReady = false
            sessionReady = false
            frameTimedOut = true
            startupFailed = true
        }
    }

    LaunchedEffect(playerView) {
        // A recreated AndroidView starts with no surface; never inherit readiness from the old one.
        surfaceReady = false
        glError = null
        controller.inputReady = false
        controller.coreLoaded = false
        controller.writesAllowed = false
        sessionReady = false
        val view = playerView ?: return@LaunchedEffect
        val restoreGate = StartupRestoreGate()
        if (core?.coreName == "blastem") launch {
            // GLRetroView.initializeCore() returns early once the game is loaded. A new EGL
            // context then has no texture/program for the retained XRGB8888 software renderer.
            // The event stream replays one event, which can already be the first frame.
            var initialized = false
            view.getGLRetroEvents().collect { event ->
                if (initialized && event is GLRetroView.GLRetroEvents.SurfaceCreated && controller.view === view) {
                    view.queueEvent {
                        if (controller.view !== view || !view.holder.surface.isValid) return@queueEvent
                        val bounds = view.holder.surfaceFrame
                        LibretroDroid.onSurfaceCreated()
                        LibretroDroid.onSurfaceChanged(bounds.width(), bounds.height())
                        view.requestRender()
                    }
                }
                initialized = true
            }
        }
        launch {
            // A preserved EGL surface can resume with a replayed frame. Subscribe just until
            // readiness on each resume. Never cancel a restore halfway through a disk read.
            lifecycle.currentStateFlow.collect { state ->
                if (state != Lifecycle.State.RESUMED) return@collect
                view.getGLRetroEvents().first { event ->
                    if (controller.view !== view || frameTimedOut || glError != null) return@first true
                    val frame = event is GLRetroView.GLRetroEvents.FrameRendered
                    if (!frame && event !is GLRetroView.GLRetroEvents.SurfaceCreated) return@first false
                    if (frame) firstFrameRendered = true
                    surfaceReady = true
                    if (lifecycle.currentState == Lifecycle.State.RESUMED) {
                        controller.coreLoaded = true
                        if (restoreGate.begin()) {
                            // Freeze before reading/restoring. No input, stats, timer or writes yet.
                            controller.setEmulationPaused(true)
                            val restore = startupChoice == SettingsData.STARTUP_RESUME || controller.session.state != null
                            val snapshot = withContext(Dispatchers.IO) {
                                runCatching {
                                    if (restore) controller.session.state ?: startupProgress?.snapshot?.read() else null
                                }
                            }
                            if (controller.view !== view) return@first true
                            val sramOk = runCatching {
                                bootSram?.let { view.unserializeSRAM(it) } ?: true
                            }.getOrDefault(false)
                            if (sramOk && !skipBootSram) {
                                val rtcResult = withContext(Dispatchers.IO) {
                                    com.retrobit.app.data.SaveBackupManager.readSramSafely(rtcFile)
                                }
                                controller.rtcRestoreFailed = when (rtcResult) {
                                    com.retrobit.app.data.SramReadResult.Missing -> false
                                    is com.retrobit.app.data.SramReadResult.ReadError -> true
                                    is com.retrobit.app.data.SramReadResult.Loaded -> {
                                        if (rtcResult.bytes.isEmpty()) false
                                        else !runCatching { view.unserializeRTC(rtcResult.bytes) }.getOrDefault(false)
                                    }
                                }
                            } else {
                                controller.rtcRestoreFailed = false
                            }
                            val result = sramOk && snapshot.fold(onSuccess = { bytes ->
                                runCatching {
                                    if (bytes != null) {
                                        check(bytes.isNotEmpty())
                                        view.unserializeState(bytes)
                                    } else !restore || startupProgress?.sram != null || controller.session.sram != null
                                }.getOrDefault(false)
                            }, onFailure = { false })
                            val accepted = result && glError == null
                            restoreGate.complete(accepted)
                            controller.writesAllowed = restoreGate.writesAllowed
                            sessionReady = accepted
                            sramReadFailed = !sramOk
                            startupFailed = !accepted
                            controller.onInputReset?.invoke()
                        }
                        controller.inputReady = sessionReady && glError == null && !exitingCrt
                        controller.setEmulationPaused(menuVisible || quickSaveSlot != null ||
                            slotBusy || exitingCrt || !sessionReady || startupFailed || glError != null)
                    }
                    frame || startupFailed
                }
            }
        }
        launch {
            view.getGLRetroErrors().collect { error ->
                if (controller.view === view) {
                    controller.inputReady = false
                    controller.writesAllowed = false
                    controller.onInputReset?.invoke()
                    controller.setEmulationPaused(true)
                    glError = error
                }
            }
        }
    }

    // Only Auto needs frame events. Sampling is local to this coroutine, with no
    // per-frame snapshot writes or periodic rewrites of the game preferences map.
    LaunchedEffect(playerView, performanceMode, game.id) {
        val view = playerView ?: return@LaunchedEffect
        if (game.consoleId != "psp" || performanceMode != GamePerformancePolicy.AUTO) return@LaunchedEffect
        val sampler = FrameRateSampler()
        var lastChange = 0L
        var persisted = displayOverride?.performance?.takeIf { it.averageFps != null }
            ?.let(GamePerformancePolicy::resolvedMode)
        view.getGLRetroEvents().collect { event ->
            if (event !is GLRetroView.GLRetroEvents.FrameRendered || controller.view !== view) return@collect
            if (!sessionReady || controller.emulationPaused || view.frameSpeed != 1) {
                sampler.reset()
                return@collect
            }
            val now = SystemClock.uptimeMillis()
            sampler.onFrame(now)
            val fps = sampler.sample(now) ?: return@collect
            val next = GamePerformancePolicy.automaticMode(activePerformanceMode, fps)
            if (next != activePerformanceMode && now - lastChange >= 15_000L) {
                activePerformanceMode = next
                lastChange = now
            }
            if (GamePerformancePolicy.shouldPersistSample(persisted, activePerformanceMode, fps)) {
                persisted = activePerformanceMode
                launch {
                    app.container.settingsRepository.updateGameDisplayPrefs(game.id) { prefs ->
                        if (GamePerformancePolicy.normalizeMode(prefs.performance?.mode) != GamePerformancePolicy.AUTO) prefs
                        else prefs.copy(performance = GamePerformancePrefs(
                            averageFps = fps, sampledAt = System.currentTimeMillis()
                        ))
                    }
                }
            }
        }
    }

    LaunchedEffect(sessionReady) {
        if (sessionReady && !controller.session.markedPlayed) {
            controller.session.markedPlayed = true
            libraryRepository.markPlayed(game.id)
        }
    }

    val cleanExit = remember(game.id) { java.util.concurrent.atomic.AtomicBoolean(false) }
    DisposableEffect(sessionReady, firstFrameRendered, game.id, lifecycle) {
        if (!sessionReady || !firstFrameRendered) {
            onDispose { }
        } else {
            var playedMs = 0L
            var startedAt: Long? = null
            fun activeClock() = SystemClock.elapsedRealtime() - controller.pausedMillis()
            fun stopCounting() {
                startedAt?.let { playedMs += (activeClock() - it).coerceAtLeast(0L) }
                startedAt = null
            }
            val observer = LifecycleEventObserver { _, event ->
                when (event) {
                    Lifecycle.Event.ON_RESUME -> startedAt = activeClock()
                    Lifecycle.Event.ON_PAUSE -> stopCounting()
                    else -> Unit
                }
            }
            lifecycle.addObserver(observer)
            onDispose {
                lifecycle.removeObserver(observer)
                stopCounting()
                val seconds = playedMs / 1000L
                if (seconds >= 5) libraryRepository.recordPlayTime(game.id, seconds)
                if (seconds >= 45L && cleanExit.compareAndSet(true, false)) {
                    // The player composition is already leaving. This write must survive disposal.
                    saveWriteScope.launch {
                        runCatching {
                            if (wallet.recordCompletedSession()) ArcadeReviewTrigger.markReady()
                        }.onFailure { android.util.Log.w("RetroPlayer", "Session accounting failed", it) }
                    }
                }
            }
        }
    }

    LaunchedEffect(status) {
        if (status != null) {
            delay(2200)
            status = null
        }
    }

    val closeMenu: () -> Unit = {
        com.retrobit.app.ui.screens.PhonePadLobby.showCode = false
        controller.resetControllerInput()
        menuVisible = false
        controller.menuOpen = false
        controller.setEmulationPaused(false)
    }

    val openMenu: () -> Unit = {
        if (!menuVisible && sessionReady && surfaceReady && glError == null && controller.view != null) {
            bootFlash = false
            // Own input immediately, not one coroutine/recomposition after BACK was released.
            if (controller.menuOpen) controller.resetControllerInput()
            controller.menuOpen = true
            controller.setEmulationPaused(true)
            controller.currentShader = currentShader
            // Capture here, while the surface is alive: exit may dispose it before PixelCopy.
            controller.cacheAutoFrame()
            controller.saveSram()
            autoSaveStamp = controller.autoTimestamp()
            menuVisible = true
        }
    }
    LaunchedEffect(openMenu) {
        controller.onRequestPause = openMenu
    }

    fun stopAfterFailedRestore() {
        controller.writesAllowed = false
        controller.inputReady = false
        controller.resetControllerInput()
        controller.setEmulationPaused(true)
        sessionReady = false
        menuVisible = false
        quickSaveSlot = null
        startupFailed = true
    }
    fun saveSlot(slot: Int) {
        if (slotBusy || slot !in 1..slotLimit) return
        val glView = controller.view
        controller.releaseInput()
        controller.setEmulationPaused(true)
        val data = controller.captureState()
        if (glView == null || data == null) {
            status = stateFailedLabel
            if (!menuVisible) controller.setEmulationPaused(false)
            return
        }
        slotBusy = true
        captureGameFrame(glView, touchScreenAspect(game.consoleId, controller.romName)) { frame ->
            scope.launch(start = CoroutineStart.UNDISPATCHED) {
                try {
                    val ok = withContext(NonCancellable + Dispatchers.IO) {
                        controller.saveState(slot, data, frame)
                    }
                    status = if (ok) savedLabel else stateFailedLabel
                    if (ok) {
                        activeSlot = slot
                        controller.activeSlot = slot
                        slotVersion++
                    }
                } finally {
                    frame?.recycle()
                    slotBusy = false
                    if (!menuVisible && sessionReady && !startupFailed) controller.setEmulationPaused(false)
                }
            }
        }
    }
    fun quickLoad() {
        if (slotBusy || !controller.hasState(activeSlot)) {
            status = stateFailedLabel
            return
        }
        controller.resetControllerInput()
        controller.setEmulationPaused(true)
        val ok = controller.loadState(activeSlot)
        status = if (ok) stateLoadedLabel else stateFailedLabel
        if (ok) {
            slotVersion++
            controller.setEmulationPaused(false)
        } else stopAfterFailedRestore()
    }

    val finishPlayer = {
        cleanExit.set(sessionReady && !frozen && !frameTimedOut && glError == null &&
            !romFailed && !coreFailed && !startupFailed)
        surfaceLifecycle?.dispose()
        surfaceLifecycle = null
        onExit(when {
            frozen -> "static_frame"
            frameTimedOut -> "no_frame"
            glError != null -> "gl_error"
            romFailed -> "rom_unavailable"
            coreFailed -> "core_unavailable"
            startupFailed -> "startup_failed"
            else -> "user_exit"
        })
    }
    val exitPlayer: () -> Unit = {
        if (!exitingCrt) {
            cloud.job?.cancel()
            cheatRepository.clearSessionActive()
            runCatching { playerView?.audioEnabled = false }
            controller.cacheAutoFrame()
            controller.pauseForSave()
            if (animatePlayer && surfaceReady && glError == null) {
                menuVisible = false
                quickSaveSlot = null
                exitingCrt = true
            } else {
                finishPlayer()
            }
        }
    }

    // A GL/library failure can be a stale surface or a transient driver error; rebuild the view
    // once instead of forcing the player out. The lifecycle observer goes with the old view.
    val retryPlayerView: () -> Unit = {
        val stale = playerView
        if (surfaceLifecycle?.view === stale) {
            // Pause/destroy the old core before constructing another; never save a failed restore.
            surfaceLifecycle?.dispose()
            surfaceLifecycle = null
        }
        if (controller.view === stale) controller.view = null
        controller.onInputReset?.invoke()
        controller.coreLoaded = false
        controller.inputReady = false
        closeMenu()
        playerView = null
        surfaceReady = false
        sessionReady = false
        controller.writesAllowed = false
        glError = null
        viewGeneration++
    }

    BackHandler {
        when {
            exitingCrt -> Unit
            frozen || frameTimedOut -> exitPlayer()
            quickSaveSlot != null -> { quickSaveSlot = null; closeMenu() }
            startupChoice == null || startupFailed -> exitPlayer()
            glError != null -> exitPlayer()
            menuVisible -> closeMenu()
            sessionReady && surfaceReady && controller.view != null -> openMenu()
            else -> exitPlayer()
        }
    }

    CompositionLocalProvider(
        LocalConstrained provides (controller.constrainedDevice && !storedSettings.coolAnimations),
        LocalIsTv provides isTv,
        LocalUiEffects provides storedSettings,
        LocalPadUse provides padUse
    ) {
    BoxWithConstraints(Modifier.fillMaxSize().background(Color.Black).safeDrawingPadding()) {
        val stage = if (portraitStage) {
            portraitStageFor(
                game.consoleId,
                romName,
                maxHeight,
                storedSettings.touchLayout(game.consoleId, true).deckFraction
            )
        } else null
        val touchLayout = storedSettings.touchLayout(game.consoleId, portrait)
        val screen = if (showTouch) {
            touchScreenBounds(
                maxWidth.value, maxHeight.value, portrait, touchLayout,
                touchScreenAspect(game.consoleId, controller.romName),
                if (portrait) 0f else touchLandscapeInset(
                    game.consoleId, controller.romName, storedSettings.touchThemeFor(game.consoleId)
                )
            )
        } else TouchScreenBounds(0f, 0f, maxWidth.value, maxHeight.value)
        val screenModifier = Modifier.offset(screen.left.dp, screen.top.dp)
            .size(screen.width.dp, screen.height.dp)
        val holeFor: (Size) -> Rect = { size ->
            val sx = size.width / maxWidth.value
            val sy = size.height / maxHeight.value
            Rect(screen.left * sx, screen.top * sy,
                (screen.left + screen.width) * sx, (screen.top + screen.height) * sy)
        }
        val shellShape = remember(screen) {
            object : Shape {
                override fun createOutline(
                    size: Size,
                    layoutDirection: LayoutDirection,
                    density: Density
                ): Outline {
                    return Outline.Generic(
                        Path().apply {
                            fillType = PathFillType.EvenOdd
                            addRect(Rect(0f, 0f, size.width, size.height))
                            addRect(holeFor(size))
                        }
                    )
                }
            }
        }
        var softFrame by remember(playerView) { mutableStateOf<ImageBitmap?>(null) }
        LaunchedEffect(playerView, portraitStage, storedSettings.portraitFill, menuVisible) {
            if (controller.constrainedDevice || !portraitStage || storedSettings.portraitFill != SettingsData.FILL_BLUR) {
                softFrame = null
                return@LaunchedEffect
            }
            if (menuVisible) return@LaunchedEffect
            var liveBitmap: Bitmap? = null
            var retiringBitmap: Bitmap? = null
            try {
                while (true) {
                    delay(700)
                    val surface = playerView ?: continue
                    if (surface.width <= 0 || surface.height <= 0) continue
                    val tiny = Bitmap.createBitmap(48, 48, Bitmap.Config.ARGB_8888)
                    val frame = suspendCancellableCoroutine<Bitmap?> { cont ->
                        runCatching {
                            PixelCopy.request(surface, tiny, { result ->
                                if (result == PixelCopy.SUCCESS && cont.isActive) cont.resume(tiny)
                                else {
                                    tiny.recycle()
                                    if (cont.isActive) cont.resume(null)
                                }
                            }, Handler(Looper.getMainLooper()))
                        }.onFailure {
                            tiny.recycle()
                            if (cont.isActive) cont.resume(null)
                        }
                    }
                    if (frame != null) {
                        retiringBitmap?.recycle()
                        retiringBitmap = liveBitmap
                        liveBitmap = frame
                        softFrame = frame.asImageBitmap()
                    }
                }
            } finally {
                if (controller.constrainedDevice || !portraitStage || storedSettings.portraitFill != SettingsData.FILL_BLUR) {
                    softFrame = null
                }
                retiringBitmap?.recycle()
                retiringBitmap = null
                liveBitmap = null
            }
        }
        val shellFill: @Composable () -> Unit = {
            if (stage != null && storedSettings.portraitFill != SettingsData.FILL_BLACK) {
                val shellClip = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        shape = shellShape
                        clip = true
                    }
                when (storedSettings.portraitFill) {
                    SettingsData.FILL_BLUR -> Box(shellClip) {
                        softFrame?.let { image ->
                            Image(image, contentDescription = null, contentScale = ContentScale.Crop,
                                filterQuality = FilterQuality.Medium, modifier = Modifier.fillMaxSize())
                        }
                        Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.38f)))
                        Box(
                            Modifier.fillMaxSize().drawBehind {
                                drawRect(
                                    Brush.verticalGradient(
                                        0f to stage.tint.copy(alpha = 0.10f),
                                        1f to stage.tint.copy(alpha = 0.30f)
                                    )
                                )
                            }
                        )
                    }
                    else -> Box(
                        shellClip.drawBehind {
                            drawRect(
                                Brush.verticalGradient(
                                    0f to Color.Transparent,
                                    0.35f to stage.tint.copy(alpha = 0.22f),
                                    1f to stage.tint.copy(alpha = 0.50f)
                                )
                            )
                            val bodyTop = (size.height - stage.panelHeight.toPx() - 8.dp.toPx())
                                .coerceAtLeast(0f)
                            val corner = minOf(26.dp.toPx(), bodyTop)
                            val body = Path().apply {
                                addRoundRect(
                                    RoundRect(
                                        Rect(0f, bodyTop, size.width, size.height),
                                        CornerRadius(corner)
                                    )
                                )
                            }
                            drawPath(body, stage.tint.copy(alpha = 0.26f))
                            drawLine(
                                Color.White.copy(alpha = 0.16f),
                                Offset(corner, bodyTop + 1.dp.toPx()),
                                Offset(size.width - corner, bodyTop + 1.dp.toPx()),
                                1.5.dp.toPx()
                            )
                        }
                    )
                }
                Box(
                    shellClip.drawBehind {
                        val hole = holeFor(size)
                        val step = 6.dp.toPx()
                        var y = step
                        while (y < size.height) {
                            drawLine(
                                Color.White.copy(alpha = 0.02f),
                                Offset(0f, y),
                                Offset(size.width, y),
                                1f
                            )
                            y += step
                        }
                        val glow = 16.dp.toPx()
                        if (hole.bottom < size.height) {
                            drawRect(
                                Brush.verticalGradient(
                                    0f to stage.tint.copy(alpha = 0.34f),
                                    1f to Color.Transparent
                                ),
                                topLeft = Offset(hole.left, hole.bottom),
                                size = Size(hole.width, glow)
                            )
                        }
                        if (hole.top > 0f) {
                            drawRect(
                                Brush.verticalGradient(
                                    0f to Color.Transparent,
                                    1f to stage.tint.copy(alpha = 0.34f)
                                ),
                                topLeft = Offset(hole.left, hole.top - glow),
                                size = Size(hole.width, glow)
                            )
                        }
                        if (hole.left > 0f) {
                            drawRect(
                                Brush.horizontalGradient(
                                    0f to Color.Transparent,
                                    1f to stage.tint.copy(alpha = 0.30f)
                                ),
                                topLeft = Offset(hole.left - glow, hole.top),
                                size = Size(glow, hole.height)
                            )
                        }
                        if (hole.right < size.width) {
                            drawRect(
                                Brush.horizontalGradient(
                                    0f to stage.tint.copy(alpha = 0.30f),
                                    1f to Color.Transparent
                                ),
                                topLeft = Offset(hole.right, hole.top),
                                size = Size(glow, hole.height)
                            )
                        }
                    }
                )
            }
        }
        val readyCore = coreFile
        val readyRom = romFile
        if (startupChoice != null && bootPrepared && readyCore != null && readyRom != null) {
            key(viewGeneration) {
            AndroidView(
                factory = { ctx ->
                    val data = GLRetroViewData(ctx).apply {
                        coreFilePath = readyCore.absolutePath
                        gameFilePath = readyRom.absolutePath
                        systemDirectory = coreManager.systemDirectory.absolutePath
                        savesDirectory = coreManager.savesDirectory.absolutePath
                        variables = (core?.variables.orEmpty() + runtimeVars)
                            .map { (key, value) -> Variable(key, value) }.toTypedArray()
                        // Loaded and verified once after core surface initialization so a mismatched .srm
                        // does not double-load or permanently block a fresh start.
                        saveRAMState = null
                        shader = controller.shaderConfigFor(preferredShader)
                        viewportAlignment = when (storedSettings.viewportAlignment) {
                            SettingsData.VIEWPORT_TOP -> ViewportAlignment.TOP
                            SettingsData.VIEWPORT_BOTTOM -> ViewportAlignment.BOTTOM
                            else -> ViewportAlignment.CENTER
                        }
                        // GBA's small low-latency buffer is prone to underruns.
                        preferLowLatencyAudio = playerPrefersLowLatencyAudio(
                            game.consoleId, controller.constrainedDevice
                        )
                    }
                    GLRetroView(ctx, data).also { view ->
                        view.aspectRatioOverride = playerViewportAspect(game.consoleId, readyRom.name,
                            effectiveScreenSize, controller.resolvedShader(currentShader))
                        view.fastForwardAudioMode = storedSettings.ffAudioMode
                        view.audioFilter = desiredAudioFilter(game.consoleId, controller.romName, effectiveSmoothSound)
                        // Activity routes ROM input; the native surface must never steal menu focus.
                        view.isFocusable = false
                        view.isFocusableInTouchMode = false
                        controller.inputReady = false
                        controller.coreLoaded = false
                        (ctx as? ComponentActivity)?.lifecycle?.let {
                            surfaceLifecycle = PlayerSurfaceLifecycle(it, view, controller)
                        }
                        controller.bindView(view)
                        playerView = view
                    }
                },
                modifier = screenModifier.focusProperties { canFocus = false },
                onRelease = { released ->
                    if (surfaceLifecycle?.view === released) {
                        surfaceLifecycle?.dispose()
                        surfaceLifecycle = null
                    }
                    if (controller.view === released) {
                        controller.onInputReset?.invoke()
                        controller.inputReady = false
                        controller.coreLoaded = false
                        controller.view = null
                    }
                    if (playerView === released) {
                        playerView = null
                        surfaceReady = false
                    }
                }
            )
            }
            val resolved = controller.resolvedShader(currentShader)
            val viewport = playerViewportAspect(game.consoleId, readyRom.name, effectiveScreenSize, resolved)
            LaunchedEffect(playerView, viewport) {
                playerView?.let { if (it.aspectRatioOverride != viewport) it.aspectRatioOverride = viewport }
            }
            val overlay = resolved == SettingsData.SHADER_CRT || resolved in SettingsData.SUPPORTER_SHADERS ||
                (game.consoleId == "n64" && (resolved == SettingsData.SHADER_LCD || resolved == SettingsData.SHADER_SHARP))
            if (overlay && glError == null) {
                val ratio = crtOverlayAspect(game.consoleId, readyRom.name, effectiveScreenSize)
                val align = when (storedSettings.viewportAlignment) {
                    SettingsData.VIEWPORT_TOP -> Alignment.TopCenter
                    SettingsData.VIEWPORT_BOTTOM -> Alignment.BottomCenter
                    else -> Alignment.Center
                }
                Box(screenModifier, contentAlignment = align) {
                    val width = if (ratio > 0) minOf(screen.width, screen.height * ratio) else screen.width
                    val height = if (ratio > 0) minOf(screen.height, screen.width / ratio) else screen.height
                    ShaderPackOverlay(resolved, Modifier.size(width.dp, height.dp))
                }
            }
        }
        shellFill()

        if (tokenBlocked) {
            OutOfJetonsOverlay(
                wallet = wallet,
                onRefilled = { attempt++ },
                onShop = {
                    ArcadeShopNavigator.requestOpen()
                    exitPlayer()
                },
                onExit = exitPlayer
            )
        } else if (game.isCloudRom && prepareLaunch && romFile == null && !coreFailed && core != null) {
            val failureMessage = when {
                cacheFailure != null -> stringResource(checkNotNull(cacheFailure))
                cloudFailure?.isCloudOffline() == true -> stringResource(R.string.cloud_error_offline)
                cloudFailure is ExternalImportHtmlException -> cloudFailure?.message
                else -> null
            }
            CloudLaunchOverlay(game, storedSettings.customCovers[game.id], isTr, animatePlayer, cloud, romFailed, failureMessage,
                onRetry = { attempt++ }, onExit = exitPlayer)
        } else if (startupChoice != null && !startupFailed && (coreFailed || romFailed || core == null)) {
            CoreSetup(
                game = game,
                core = core,
                isTr = isTr,
                failed = coreFailed || romFailed || core == null,
                failureMessage = when {
                    firmwareProblem != null -> firmwareProblem
                    cacheFailure != null -> stringResource(checkNotNull(cacheFailure))
                    romFailed -> stringResource(R.string.player_error_game)
                    coreFailed || core == null ->
                        if (core == null) stringResource(R.string.player_core_missing)
                        else stringResource(R.string.player_core_failed_desc, core?.displayName ?: "")
                    else -> null
                },
                busyLabel = null,
                onRetry = { attempt++ },
                onExit = exitPlayer
            )
        }

        val canRenderBoot = !frameTimedOut && !frozen && !menuVisible &&
            quickSaveSlot == null && !slotBusy && supporterUpgradeHighlight == null
        val showCrtBoot = bootFlash && canShowBoot && canRenderBoot
        if (canShowBoot && !sessionReady && !showCrtBoot && !frozen) {
            Box(Modifier.fillMaxSize().background(Color.Black))
        }

        val view = playerView
        // The AV1 OSD belongs to CRT startup. Show gameplay chrome only once the OSD is gone.
        if (sessionReady && view != null && canShowBoot && canRenderBoot && !showCrtBoot && !showNeoGeoBoot) {
            Box(
                Modifier
                    .fillMaxSize()
            ) {
                // On a TV BACK or the gamepad combo opens the menu; its Exit action leaves the game.
                if (!isTv && !showTouch) {
                    Row(
                        Modifier
                            .align(Alignment.TopStart)
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (!showTouch) GlassButton(
                            icon = Icons.Rounded.Menu,
                            contentDescription = stringResource(R.string.hint_menu)
                        ) { openMenu() }
                        Spacer(Modifier.width(10.dp))
                        GlassButton(
                            icon = if (showTouch) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                            contentDescription = stringResource(
                                if (showTouch) R.string.player_hide_controls else R.string.player_show_controls
                            )
                        ) {
                            if (padPresent) {
                                touchForced = !showTouch
                                overlayRequested = true
                            } else overlayRequested = !overlayVisible
                        }
                        Spacer(Modifier.width(14.dp))
                        Box(Modifier.weight(1f)) {
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = Color.Black.copy(alpha = 0.38f),
                                modifier = Modifier.widthIn(max = 360.dp)
                            ) {
                                Text(
                                    game.title,
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 7.dp),
                                    color = Color.White.copy(alpha = 0.86f),
                                    style = MaterialTheme.typography.labelMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        Spacer(Modifier.width(8.dp))
                        if (!showTouch) GlassButton(
                            icon = Icons.Rounded.Close,
                            contentDescription = stringResource(R.string.player_exit)
                        ) { exitPlayer() }
                    }
                }

                if (showTouch) {
                    // Touch labels are logical RetroPad keys; physical gamepad preferences do not remap them.
                    TouchControlsOverlay(
                        view = view,
                        consoleId = game.consoleId,
                        romName = romName,
                        sizeSetting = storedSettings.touchSize,
                        opacitySetting = storedSettings.touchOpacity,
                        haptics = storedSettings.touchHaptics,
                        hapticsRelease = storedSettings.touchHapticsRelease,
                        themeSetting = storedSettings.touchThemeFor(game.consoleId),
                        sensitivitySetting = storedSettings.touchSensitivity,
                        onKey = { action, key -> controller.onTouchKey?.invoke(action, key) },
                        onMotion = { source, x, y -> controller.onTouchMotion?.invoke(source, x, y) },
                        preset = storedSettings.touchPreset(game.consoleId),
                        portrait = portrait,
                        custom = touchLayout,
                        ps1Digital = effectivePs1Digital,
                        onMenu = openMenu,
                        speed = uiSpeed,
                        onCycleSpeed = cycleSpeed,
                        onExit = exitPlayer,
                        onQuickSave = {
                            if (controller.hasState(activeSlot)) {
                                controller.resetControllerInput()
                                controller.setEmulationPaused(true)
                                quickSaveSlot = activeSlot
                            } else saveSlot(activeSlot)
                        },
                        onQuickLoad = { quickLoad() },
                        onHideTouch = if (padPresent) ({ touchForced = false }) else null,
                        localFloatingDpad = storedSettings.touchFloatingDpad
                    )
                }

                if (!menuVisible) {
                    status?.let { message ->
                        Surface(
                            modifier = Modifier.align(Alignment.TopCenter).padding(top = 66.dp),
                            shape = RoundedCornerShape(12.dp),
                            color = Color.Black.copy(alpha = 0.75f)
                        ) {
                            Text(
                                message,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                                color = Color.White,
                                style = MaterialTheme.typography.labelMedium
                            )
                        }
                    }
                }

            }
        }

        val isHandheldBoot = ConsoleCatalog.isHandheld(game.consoleId) ||
            (game.consoleId == "genesis" && controller.romName.endsWith(".gg", ignoreCase = true))
        if (showNeoGeoBoot && !frameTimedOut && !frozen) {
            key(viewGeneration) {
                NeoGeoBootMask(
                    surface = playerView,
                    restoring = restoringStartup,
                    mvs = mvsBoot,
                    duration = neoGeoBootDuration(mvsBoot, firstPlay, restoringStartup),
                    running = firstFrameRendered && sessionReady && !menuVisible &&
                        quickSaveSlot == null && !slotBusy,
                    animate = storedSettings.animates(UiEffect.PLAYER),
                    onDone = { neoGeoBootRevealed = true }
                )
            }
        } else if (showCrtBoot) {
            if (isHandheldBoot) {
                com.retrobit.app.ui.components.HandheldPowerOn(
                    console = console,
                    ready = sessionReady,
                    modifier = Modifier.fillMaxSize()
                ) { bootFlash = false }
            } else {
                CrtPowerOn(ready = sessionReady, modifier = Modifier.fillMaxSize()) { bootFlash = false }
            }
        }
        if (exitingCrt) {
            val finishExit = {
                playerView?.visibility = View.INVISIBLE
                finishPlayer()
            }
            if (isHandheldBoot) {
                com.retrobit.app.ui.components.HandheldPowerOff(
                    console = console,
                    modifier = Modifier.fillMaxSize(),
                    onDone = finishExit
                )
            } else {
                CrtPowerOff(Modifier.fillMaxSize(), onDone = finishExit)
            }
        }

        if (glError != null || frameTimedOut || frozen) {
            GlErrorOverlay(code = glError, neoGeo = game.consoleId == "neogeo", onContinue = if (frozen && glError == null) ({
                frozen = false
                controller.writesAllowed = beforeWarningWrites
                sessionReady = true
            }) else null, onRetry = {
                bootPrepared = false
                retryPlayerView()
                startupChoice = controller.session.choice ?: SettingsData.STARTUP_FRESH
                startupFailed = false
                startupScanVersion++
            }, onExit = exitPlayer)
        }

        val askAtStartup = startupMode == SettingsData.STARTUP_ASK
        val showStartupChooser = askAtStartup && startupChoice == null && startupProgress?.canResume == true
        if (glError == null && !frameTimedOut && (showStartupChooser || startupFailed)) {
            val freshEnabled = startupProgress != null || sramReadFailed
            val retryStartup: (String?) -> Unit = { choice ->
                controller.onInputReset?.invoke()
                skipBootSram = false
                if (startupFailed) {
                    bootPrepared = false
                    retryPlayerView()
                    startupFailed = false
                }
                startupChoice = choice
                controller.session.choice = choice
                startupScanVersion++
            }
            val startFresh: () -> Unit = {
                controller.onInputReset?.invoke()
                if (sramReadFailed) {
                    skipBootSram = true
                    controller.session.sram = null
                    sramReadFailed = false
                }
                bootPrepared = false
                if (playerView != null) retryPlayerView()
                controller.session.state = null
                startupChoice = SettingsData.STARTUP_FRESH
                controller.session.choice = SettingsData.STARTUP_FRESH
                startupFailed = false
                startupScanVersion++
            }
            if (askAtStartup) {
                StartupChooser(
                    title = game.title,
                    available = startupProgress,
                    failed = startupFailed,
                    neoGeo = neoGeoBoot,
                    freshEnabled = freshEnabled,
                    onResume = { retryStartup(SettingsData.STARTUP_RESUME) },
                    onFresh = startFresh,
                    onCancel = exitPlayer
                )
            } else {
                StartupRecovery(game.title, neoGeoBoot, freshEnabled,
                    onRetry = { retryStartup(startupChoice) }, onFresh = startFresh, onCancel = exitPlayer)
            }
        }

        quickSaveSlot?.let { slot ->
            val first = remember { FocusRequester() }
            PlayerModal(stringResource(R.string.player_slot_actions_title, slot)) {
                Text(stringResource(R.string.player_slot_actions_desc))
                MenuRow(Icons.Rounded.Save, stringResource(R.string.player_slot_overwrite), true,
                    { quickSaveSlot = null; saveSlot(slot) }, modifier = Modifier.focusRequester(first), compact = true)
                MenuRow(Icons.Rounded.Close, stringResource(R.string.cancel), true,
                    { quickSaveSlot = null; closeMenu() }, compact = true)
            }
            LaunchedEffect(slot, padUse) { withFrameNanos { }; runCatching { first.requestFocus() } }
            RequestFocusOnWindowFocus(first)
        }
        AnimatedVisibility(
            visible = menuVisible && sessionReady && glError == null,
            enter = if (animatePlayer) fadeIn(tween(140)) else EnterTransition.None,
            exit = if (animatePlayer) fadeOut(tween(160)) else ExitTransition.None
        ) {
            fun fetchCheats() {
                if (!cheatsLoaded || cheatBusy) return
                cheatBusy = true
                cheatError = null
                scope.launch {
                    try {
                        when (val result = cheatRepository.fetch(game.consoleId, game.title, romName)) {
                            is CheatRepository.Result.Found -> {
                                val merged = cheatRepository.mergeStates(result.pack, cheatPack)
                                cheatPack = merged
                                cheatRepository.store(game.id, merged)
                                val codes = cheatRepository.activeCodesToApply(game.consoleId, merged)
                                cheatRepository.markApplying(game.id)
                                controller.applyCheatCodes(codes) {
                                    cheatRepository.clearApplying()
                                    if (codes.isNotEmpty()) cheatRepository.markSessionActive(game.id)
                                    else cheatRepository.clearSessionActive()
                                }
                            }
                            CheatRepository.Result.NotFound -> Unit
                            is CheatRepository.Result.Failed -> cheatError = cheatOfflineLabel
                        }
                        cheatsSearched = true
                    } catch (cancelled: kotlinx.coroutines.CancellationException) {
                        throw cancelled
                    } catch (_: Exception) {
                        cheatError = cheatOfflineLabel
                        cheatsSearched = true
                    } finally {
                        cheatBusy = false
                    }
                }
            }
            fun toggleCheat(entry: CheatRepository.CheatEntry) {
                val pack = cheatPack ?: return
                val turningOff = entry.enabled
                val next = pack.copy(
                    entries = pack.entries.map {
                        if (it.index == entry.index) it.copy(enabled = !it.enabled) else it
                    }
                )
                cheatPack = next
                val codes = cheatRepository.activeCodesToApply(
                    game.consoleId,
                    next,
                    justDisabled = if (turningOff) entry else null
                )
                cheatRepository.markApplying(game.id)
                controller.applyCheatCodes(codes) {
                    cheatRepository.clearApplying()
                    if (next.entries.any { it.enabled }) cheatRepository.markSessionActive(game.id)
                    else cheatRepository.clearSessionActive()
                }
                scope.launch { cheatRepository.store(game.id, next) }
            }
            CompositionLocalProvider(LocalRetroTheme provides storedSettings.retroTheme) {
                PlayerMenu(
                    game = game,
                    hleInUse = hleInUse,
                    retro = storedSettings.retroTheme,
                    reducedMotion = !animatePlayer,
                    core = core,
                    isTr = isTr,
                    isTv = isTv,
                    showPhonePad = deviceLayout != SettingsData.LAYOUT_PHONE,
                    activeSlot = activeSlot,
                    slotLimit = slotLimit,
                    onTapSlot = { slot ->
                        if (!slotBusy && slot <= slotLimit) {
                            activeSlot = slot
                            controller.activeSlot = slot
                            // A filled slot loads on tap; an empty one starts a new save.
                            if (controller.hasState(slot)) {
                                val ok = controller.loadState(slot)
                                status = if (ok) stateLoadedLabel else stateFailedLabel
                                if (ok) {
                                    slotVersion++
                                    closeMenu()
                                } else {
                                    stopAfterFailedRestore()
                                }
                            } else {
                                saveSlot(slot)
                            }
                        }
                    },
                    onLockedSlot = { _ ->
                        supporterUpgradeHighlight = context.getString(R.string.premium_perk_slots)
                    },
                    slotTimestamp = { slot -> controller.slotTimestamp(slot) },
                    slotThumbnail = { slot -> controller.thumbnailFileForSlot(slot) },
                    slotVersion = slotVersion,
                    autoSaveStamp = autoSaveStamp,
                    currentShader = currentShader,
                    fastForwardSpeed = uiSpeed,
                    onCycleSpeed = cycleSpeed,
                    onCycleNeoGeoBios = {
                        val next = when (storedSettings.neogeoBiosMode) {
                            SettingsData.NEOGEO_BIOS_AUTO -> SettingsData.NEOGEO_BIOS_AES
                            SettingsData.NEOGEO_BIOS_AES -> SettingsData.NEOGEO_BIOS_MVS
                            else -> SettingsData.NEOGEO_BIOS_AUTO
                        }
                        scope.launch {
                            app.container.settingsRepository.setNeoGeoBiosMode(next)
                            status = context.getString(R.string.player_core_option_restart_hint)
                        }
                    },
                    ps1DigitalActive = effectivePs1Digital,
                    onTogglePs1Controller = { selectPs1Controller(!effectivePs1Digital) },
                    smoothSoundEnabled = effectiveSmoothSound,
                    onToggleSmoothSound = {
                        val next = !effectiveSmoothSound
                        scope.launch {
                            app.container.settingsRepository.updateGameDisplayPrefs(game.id) {
                                it.copy(smoothSound = next)
                            }
                            controller.view?.audioFilter = desiredAudioFilter(game.consoleId, controller.romName, next)
                            if (game.consoleId == "gba") {
                                runCatching {
                                    controller.view?.updateVariables(
                                        Variable("mgba_audio_low_pass_filter", if (next) "enabled" else "disabled")
                                    )
                                }
                            }
                        }
                    },
                    screenSizeValue = effectiveScreenSize,
                    onCycleScreenSize = {
                        val idx = ScreenSize.ALL_VALUES.indexOf(effectiveScreenSize)
                        val next = ScreenSize.ALL_VALUES[(idx + 1) % ScreenSize.ALL_VALUES.size]
                        controller.view?.aspectRatioOverride = playerViewportAspect(game.consoleId,
                            controller.romName, next, controller.resolvedShader(currentShader))
                        scope.launch {
                            app.container.settingsRepository.updateGameDisplayPrefs(game.id) {
                                it.copy(screenSize = next)
                            }
                        }
                    },
                    ffAudioMode = storedSettings.ffAudioMode,
                    onCycleFfAudioMode = {
                        val next = (storedSettings.ffAudioMode + 1) % 3
                        controller.view?.fastForwardAudioMode = next
                        scope.launch {
                            app.container.settingsRepository.setFfAudioMode(next)
                        }
                    },
                    availableDisks = controller.availableDisks(),
                    currentDisk = controller.currentDisk(),
                    onCycleDisk = {
                        val total = controller.availableDisks()
                        if (total > 1) {
                            val next = (controller.currentDisk() + 1) % total
                            if (controller.changeDisk(next)) {
                                status = context.getString(R.string.player_disk_n, next + 1)
                            }
                        }
                    },
                    onUpdateCoreOption = { key, value, forThisGameOnly ->
                        scope.launch {
                            if (forThisGameOnly) {
                                app.container.settingsRepository.setGameCoreOption(game.id, key, value)
                            } else {
                                app.container.settingsRepository.setConsoleCoreOption(game.consoleId, key, value)
                            }
                            if (key in CoreManager.RESTART_ONLY_VARIABLES) {
                                status = context.getString(R.string.player_restart_to_apply)
                            } else {
                                runCatching {
                                    controller.view?.updateVariables(Variable(key, value))
                                }
                            }
                        }
                    },
                    performanceMode = performanceMode,
                    onCyclePerformanceMode = cyclePerformanceMode,
                    supporterUnlocked = supporterUnlocked,
                    touchEditor = { done ->
                        var upright by remember(game.id, portrait) { mutableStateOf(portrait) }
                        val id = game.consoleId
                        TouchLayoutEditor(id, console?.localizedName(isTr) ?: id,
                            romName, upright, storedSettings, consoleStyle(console).accent,
                            storedSettings.touchLayout(id, upright).forPlayer(id, effectivePs1Digital), { upright = it },
                            onSave = { layout ->
                                val direction = upright
                                val digital = layout.profile == TouchLayoutProfiles.DIGITAL
                                if (id == "ps1" && digital != effectivePs1Digital) selectPs1Controller(digital)
                                scope.launch { app.container.settingsRepository.setTouchLayout(id, direction, layout) }
                            }, onClose = done)
                    },
                    onModalInputReset = { controller.onInputReset?.invoke() },
                    onPickerVisibility = { controller.pickerOpen = it },
                    gamepadPrefs = effectiveGamepad.copy(turboKeys = storedSettings.effectiveTurboKeys(game.id, game.consoleId)),
                    romName = romName,
                    lastPad = { controller.lastPadId?.let { android.view.InputDevice.getDevice(it) } },
                    onSaveGamepad = { prefs, applyConsole ->
                        controller.resetControllerInput()
                        if (applyConsole) {
                            val ids = withContext(Dispatchers.IO) {
                                if (!libraryRepository.awaitLoad()) return@withContext emptyList<String>()
                                libraryRepository.library.value.filter { it.consoleId == game.consoleId }.map { it.id }
                            }
                            app.container.settingsRepository.applyGamepadToConsole(game.consoleId, prefs, ids)
                        } else {
                            app.container.settingsRepository.setGamepadForGame(game.id, prefs)
                        }
                    },
                    onSelectShader = { shaderId ->
                        if (!supporterUnlocked && shaderId in SettingsData.SUPPORTER_SHADERS) {
                            previewShader = shaderId
                            closeMenu()
                        } else {
                            previewShader = null
                            previewShaderSeconds = 0
                            currentShader = shaderId
                            controller.setShader(shaderId)
                            scope.launch {
                                app.container.settingsRepository.setGameDisplay(game.id, shaderId)
                            }
                            val name = context.getString(shaderLabelRes(shaderId))
                            status = context.getString(R.string.player_shader, name)
                        }
                    },
                    overlayVisible = showTouch,
                    showControlsToggle = !isTv,
                    cheats = cheatPack,
                    cheatsLoaded = cheatsLoaded,
                    cheatsSearched = cheatsSearched,
                    cheatsBusy = cheatBusy,
                    cheatsError = cheatError,
                    onFetchCheats = { fetchCheats() },
                    onToggleCheat = { toggleCheat(it) },
                    padCount = controller.padCount(),
                    onSwapPlayers = {
                        if (controller.onSwapPlayers?.invoke() == true) {
                            closeMenu()
                            status = context.getString(R.string.player_players_swapped)
                        }
                    },
                    onResume = closeMenu,
                    onOverwriteSlot = { slot -> saveSlot(slot) },
                    onDeleteSlot = { slot ->
                        if (slotBusy) return@PlayerMenu
                        val ok = controller.deleteState(slot)
                        status = if (ok) context.getString(R.string.player_slot_deleted, slot)
                        else context.getString(R.string.player_slot_delete_failed, slot)
                        if (ok) slotVersion++
                    },
                    onLoadAutoState = {
                        if (slotBusy) return@PlayerMenu
                        val loaded = controller.loadAutoState()
                        status = when (loaded) {
                            0 -> stateFailedLabel
                            1 -> stateLoadedLabel
                            else -> olderStateLoadedLabel
                        }
                        if (loaded > 0) closeMenu() else stopAfterFailedRestore()
                    },
                    onReset = {
                        controller.reset()
                        status = resetLabel
                        closeMenu()
                    },
                    onToggleControls = {
                        if (padPresent) {
                            touchForced = !showTouch
                            overlayRequested = true
                        } else overlayRequested = !overlayVisible
                        closeMenu()
                    },
                    onExit = exitPlayer,
                    onDismiss = { closeMenu() }
                )
            }
        }
        AnimatedVisibility(
            visible = previewShader != null && !menuVisible && supporterUpgradeHighlight == null && glError == null,
            enter = if (animatePlayer) fadeIn(tween(180)) else EnterTransition.None,
            exit = if (animatePlayer) fadeOut(tween(200)) else ExitTransition.None,
            modifier = Modifier
                .align(Alignment.TopCenter)
                .safeDrawingPadding()
                .padding(top = 10.dp, start = 12.dp, end = 12.dp)
        ) {
            previewShader?.let { activeShader ->
                val shaderName = stringResource(shaderLabelRes(activeShader))
                Surface(
                    shape = RoundedCornerShape(50),
                    color = Color(0xE810131C),
                    border = BorderStroke(1.2.dp, Color(0xFF9B7BFF).copy(alpha = 0.85f)),
                    shadowElevation = if (animatePlayer) 8.dp else 0.dp
                ) {
                    Row(
                        Modifier.padding(start = 14.dp, end = 6.dp, top = 5.dp, bottom = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            stringResource(R.string.supporter_shader_live_preview_hint, shaderName, previewShaderSeconds),
                            style = MaterialTheme.typography.labelMedium,
                            color = Color.White,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        androidx.compose.material3.Button(
                            onClick = { supporterUpgradeHighlight = shaderName },
                            shape = RoundedCornerShape(50),
                            colors = androidx.compose.material3.ButtonDefaults.buttonColors(
                                containerColor = Color(0xFF9B7BFF),
                                contentColor = Color.White
                            ),
                            contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                            modifier = Modifier.height(30.dp)
                        ) {
                            Text(
                                playerSupporterPrice?.let { "$it · ${stringResource(R.string.supporter_live_preview_unlock)}" }
                                    ?: stringResource(R.string.supporter_live_preview_unlock),
                                style = MaterialTheme.typography.labelSmall,
                                color = Color(0xFFFFD166),
                                fontWeight = FontWeight.Bold
                            )
                        }
                        androidx.compose.material3.TextButton(
                            onClick = {
                                previewShader = null
                                previewShaderSeconds = 0
                            },
                            contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                            modifier = Modifier.height(30.dp)
                        ) {
                            Text("✕", style = MaterialTheme.typography.labelMedium, color = Color.White.copy(alpha = 0.8f))
                        }
                    }
                }
            }
        }
        if (supporterUpgradeHighlight != null) {
            com.retrobit.app.ui.components.SupporterUpgradeDialog(
                supporterPrice = playerSupporterPrice,
                featureHighlight = supporterUpgradeHighlight,
                onBuy = {
                    (context as? android.app.Activity)?.let { act ->
                        runCatching { playerBillingGateway?.purchase(act) }
                            .onFailure { status = context.getString(R.string.supporter_purchase_failed) }
                    }
                },
                onDismiss = { supporterUpgradeHighlight = null }
            )
        }
    }
    }
}

@Composable
private fun PlayerModal(
    title: String,
    onBack: (() -> Unit)? = null,
    backModifier: Modifier = Modifier,
    scrollBody: Boolean = true,
    maxWidth: androidx.compose.ui.unit.Dp = 540.dp,
    content: @Composable () -> Unit
) {
    Box(
        Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.82f))
            .pointerInput(Unit) { detectTapGestures { } },
        contentAlignment = Alignment.Center
    ) {
        BoxWithConstraints(Modifier.fillMaxSize().safeDrawingPadding().padding(16.dp), contentAlignment = Alignment.Center) {
            Surface(
                modifier = Modifier.widthIn(max = maxWidth).fillMaxWidth().heightIn(max = maxHeight),
                shape = RoundedCornerShape(18.dp)
            ) {
                Column(Modifier.padding(18.dp).focusGroup()) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            title,
                            style = MaterialTheme.typography.titleLarge,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        if (onBack != null) {
                            Spacer(Modifier.width(10.dp))
                            ModalBackButton(onBack, backModifier)
                        }
                    }
                    Spacer(Modifier.height(10.dp))
                    val body = Modifier.fillMaxWidth().weight(1f, fill = false)
                    if (scrollBody) MenuOverflowBody(body, content)
                    else Column(body) { content() }
                }
            }
        }
    }
}

/** Visible back target for sub-menus; same effect as gamepad B/BACK without guessing the key. */
@Composable
private fun ModalBackButton(onClick: () -> Unit, modifier: Modifier = Modifier) {
    val accent = LocalMenuAccent.current ?: MaterialTheme.colorScheme.primary
    val retro = LocalRetroTheme.current
    val shape = if (retro) CutCornerShape(topStart = 8.dp, bottomEnd = 8.dp) else RoundedCornerShape(50)
    Surface(
        shape = shape,
        color = if (retro) accent.copy(alpha = 0.16f) else MaterialTheme.colorScheme.surfaceVariant,
        contentColor = if (retro) Color.White else MaterialTheme.colorScheme.onSurface,
        border = BorderStroke(1.dp, accent.copy(alpha = 0.7f)),
        modifier = modifier
            .height(34.dp)
            .tvFocus(shape, if (retro) Color.White else accent)
            .then(if (LocalPadUse.current) Modifier.focusProperties { canFocus = true } else Modifier)
            .clickable(onClick = onClick)
    ) {
        Row(
            Modifier.padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = null, tint = accent, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text(
                stringResource(R.string.hint_back),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun StartupRecovery(
    title: String,
    neoGeo: Boolean,
    freshEnabled: Boolean,
    onRetry: () -> Unit,
    onFresh: () -> Unit,
    onCancel: () -> Unit
) {
    val retryFocus = remember { FocusRequester() }
    PlayerModal(title) {
        Text(stringResource(R.string.player_startup_restore_failed), style = MaterialTheme.typography.bodyMedium)
        if (neoGeo) Text(stringResource(R.string.player_neogeo_bios_hint))
        MenuRow(Icons.Rounded.History, stringResource(R.string.player_startup_retry), true, onRetry,
            modifier = Modifier.focusRequester(retryFocus), compact = true)
        if (freshEnabled) {
            MenuRow(Icons.Rounded.RestartAlt, stringResource(R.string.player_startup_fresh), true, onFresh, compact = true)
        }
        MenuRow(Icons.Rounded.Close, stringResource(R.string.cancel), true, onCancel, compact = true)
    }
    RequestFocusOnWindowFocus(retryFocus)
}

@Composable
private fun StartupChooser(
    title: String,
    available: StartupProgress?,
    failed: Boolean,
    neoGeo: Boolean,
    freshEnabled: Boolean,
    onResume: () -> Unit,
    onFresh: () -> Unit,
    onCancel: () -> Unit
) {
    val firstFocus = remember { FocusRequester() }
    val padUse = LocalPadUse.current
    val resumeEnabled = failed || available?.canResume == true
    PlayerModal(title) {
        Text(
            stringResource(if (failed) R.string.player_startup_restore_failed else R.string.player_startup_prompt),
            style = MaterialTheme.typography.bodyMedium
        )
        Spacer(Modifier.height(10.dp))
        if (failed && neoGeo) Text(stringResource(R.string.player_neogeo_bios_hint))
        if (available == null && !failed) CircularProgressIndicator(Modifier.size(24.dp))
        MenuRow(
            Icons.Rounded.History,
            stringResource(if (failed) R.string.player_startup_retry else R.string.player_startup_resume),
            resumeEnabled, onResume,
            modifier = if (resumeEnabled) Modifier.focusRequester(firstFocus) else Modifier,
            compact = true
        )
        if (available != null && !available.canResume && !failed) {
            Text(stringResource(R.string.player_startup_empty), style = MaterialTheme.typography.labelSmall)
        }
        MenuRow(
            Icons.Rounded.RestartAlt, stringResource(R.string.player_startup_fresh), freshEnabled, onFresh,
            modifier = if (!resumeEnabled && freshEnabled) Modifier.focusRequester(firstFocus) else Modifier,
            compact = true
        )
        Text(stringResource(R.string.player_startup_fresh_desc), style = MaterialTheme.typography.labelSmall)
        MenuRow(
            Icons.Rounded.Close, stringResource(R.string.cancel), true, onCancel,
            modifier = if (!resumeEnabled && !freshEnabled) Modifier.focusRequester(firstFocus) else Modifier,
            compact = true
        )
    }
    LaunchedEffect(resumeEnabled, freshEnabled, padUse) {
        withFrameNanos { }
        runCatching { firstFocus.requestFocus() }
    }
    RequestFocusOnWindowFocus(firstFocus)
}

/** Samples only the emulator surface, excluding Compose overlays. */
private suspend fun sampleStartupPicture(view: SurfaceView): IntArray? =
    suspendCancellableCoroutine { continuation ->
        val sample = Bitmap.createBitmap(48, 32, Bitmap.Config.ARGB_8888)
        try {
            PixelCopy.request(view, sample, { result ->
                val pixels = if (result == PixelCopy.SUCCESS && continuation.isActive) {
                    IntArray(48 * 32).also { sample.getPixels(it, 0, 48, 0, 0, 48, 32) }
                } else null
                sample.recycle()
                if (continuation.isActive) continuation.resume(pixels)
            }, Handler(Looper.getMainLooper()))
        } catch (_: IllegalArgumentException) {
            sample.recycle()
            if (continuation.isActive) continuation.resume(null)
        }
    }

private fun captureGameFrame(
    view: View,
    expectedAspect: Float = 4f / 3f,
    onCaptured: (Bitmap?) -> Unit
) {
    val width = view.width
    val height = view.height
    if (width <= 0 || height <= 0 || view !is SurfaceView) {
        onCaptured(null)
        return
    }
    // PixelCopy scales into the destination, so no full-screen ARGB bitmap is ever allocated.
    val targetW = minOf(480, width)
    val targetH = (height * targetW / width).coerceAtLeast(1)
    val frame = runCatching {
        Bitmap.createBitmap(targetW, targetH, Bitmap.Config.ARGB_8888)
    }.getOrNull() ?: run {
        onCaptured(null)
        return
    }
    runCatching {
        PixelCopy.request(view, frame, { result ->
            if (result == PixelCopy.SUCCESS) {
                val normalized = normalizeGameFrame(frame)
                if (normalized !== frame) frame.recycle()
                val landscape = if (normalized.height > normalized.width) {
                    val cropped = com.retrobit.app.ui.components.cropPortraitGameFrame(normalized, expectedAspect)
                    if (cropped !== normalized) normalized.recycle()
                    cropped
                } else normalized
                onCaptured(landscape)
            } else {
                frame.recycle()
                onCaptured(null)
            }
        }, Handler(Looper.getMainLooper()))
    }.onFailure {
        frame.recycle()
        onCaptured(null)
    }
}

@Composable
private fun PlayerMenuHeading(label: Int) {
    Text(
        stringResource(label),
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        style = MaterialTheme.typography.labelLarge,
        modifier = Modifier.padding(top = 4.dp, bottom = 2.dp),
    )
}

private class CloudLaunch {
    val progress = MutableStateFlow<CloudLoadProgress?>(null)
    var job: kotlinx.coroutines.Job? = null
    var keepOnDevice by mutableStateOf(false)
    var acceptingSave by mutableStateOf(true)
}

@Composable
private fun OutOfJetonsOverlay(
    wallet: ArcadeWalletRepository,
    onRefilled: () -> Unit,
    onShop: () -> Unit,
    onExit: () -> Unit
) {
    val state by wallet.state.collectAsStateWithLifecycle()
    val focus = remember { FocusRequester() }
    val accent = MaterialTheme.colorScheme.primary
    var remaining by remember { androidx.compose.runtime.mutableLongStateOf(0L) }
    LaunchedEffect(state) {
        if (state.tokens > 0 || state.hasUnlimitedPass) {
            onRefilled()
            return@LaunchedEffect
        }
        while (true) {
            val millis = state.nextRefillEpochMs - System.currentTimeMillis()
            remaining = (millis.coerceAtLeast(0) + 999L) / 1000L
            if (millis <= 0) {
                runCatching { wallet.refreshDailyRefill() }
                delay(5000L)
            } else delay(minOf(1000L, millis))
        }
    }
    Box(Modifier.fillMaxSize().background(Color(0xFF080B13)), contentAlignment = Alignment.Center) {
        Column(
            Modifier.padding(16.dp).widthIn(max = 460.dp).fillMaxWidth()
                .background(Color(0xFF151C29), RoundedCornerShape(20.dp))
                .border(1.dp, accent.copy(alpha = 0.45f), RoundedCornerShape(20.dp))
                .verticalScroll(rememberScrollState()).padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(stringResource(R.string.arcade_out_of_tokens_title), color = Color(0xFFFFD46A),
                style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
            Text(stringResource(R.string.arcade_out_of_tokens_desc), color = Color.White,
                style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.Center)
            Text(stringResource(R.string.arcade_daily_refill_timer, android.text.format.DateUtils.formatElapsedTime(remaining)),
                color = accent, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
            PlayerAction(stringResource(R.string.arcade_open_shop), true, onShop, Modifier.focusRequester(focus))
            PlayerAction(stringResource(R.string.player_exit), onClick = onExit)
        }
    }
    RequestFocusOnWindowFocus(focus)
}

@Composable
private fun CloudLaunchOverlay(
    game: LibraryGame, customCover: String?, isTr: Boolean, animate: Boolean, launch: CloudLaunch, failed: Boolean, failureMessage: String?,
    onRetry: () -> Unit, onExit: () -> Unit
) {
    val progress by launch.progress.collectAsStateWithLifecycle()
    val focus = remember { FocusRequester() }
    val console = remember(game.consoleId) { ConsoleCatalog.get(game.consoleId) }
    val app = LocalContext.current.applicationContext as RetrobitApplication
    val walletState by remember(app) { ArcadeWalletRepository.get(app) }.state.collectAsStateWithLifecycle()
    var offerSave by remember(launch) { mutableStateOf(false) }
    LaunchedEffect(launch, failed, progress?.stage) {
        if (!failed && progress?.stage == CloudLoadStage.GAME) {
            delay(240_000L)
            offerSave = true
        }
    }
    val metadata = remember(game.pendingEntry) {
        app.container.externalDownloadImporter.decodeCloudPayload(game.pendingEntry)?.item
    }
    val region = metadata?.region?.trim()?.takeIf { it.isNotEmpty() } ?: game.regionBadge()
    val covers = app.container.coverRepository
    val scope = rememberCoroutineScope()
    var cover by remember(game.id, customCover) { mutableStateOf(customCover ?: game.coverUrl) }
    var recovering by remember(game.id) { mutableStateOf(false) }
    suspend fun artwork(candidate: LibraryGame): String? = try {
        covers.coverForLibrary(candidate)
    } catch (cancelled: kotlinx.coroutines.CancellationException) {
        throw cancelled
    } catch (_: Exception) {
        null
    }
    LaunchedEffect(game, customCover) {
        if (customCover == null) cover = artwork(game)
    }
    fun recoverCover() {
        if (recovering || customCover != null || cover != game.coverUrl) return
        recovering = true
        scope.launch {
            cover = artwork(game.copy(coverUrl = null))
        }
    }
    val accent = consoleColor(console)
    Box(Modifier.fillMaxSize().background(Color(0xFF080B13)), contentAlignment = Alignment.Center) {
        Column(
            Modifier.safeDrawingPadding().padding(12.dp).widthIn(max = 500.dp).fillMaxWidth()
                .background(Color(0xFF151C29), RoundedCornerShape(20.dp))
                .border(1.dp, accent.copy(alpha = 0.4f), RoundedCornerShape(20.dp))
                .verticalScroll(rememberScrollState()).padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                com.retrobit.app.ui.components.GameCover(cover, game.title, console,
                    Modifier.width(100.dp).height(132.dp), framed = false, onUnavailable = { recoverCover() })
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Box(Modifier.size(30.dp).clip(RoundedCornerShape(9.dp)).background(consoleGradient(accent)),
                            contentAlignment = Alignment.Center) {
                            ConsoleGlyph(console?.glyph, Modifier.size(21.dp))
                        }
                        Text(console?.localizedName(isTr) ?: game.consoleId, color = Color.White.copy(alpha = 0.8f),
                            style = MaterialTheme.typography.labelLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                    Text(game.title, style = MaterialTheme.typography.titleLarge, maxLines = 2,
                        overflow = TextOverflow.Ellipsis, color = Color.White)
                    Text(
                        stringResource(R.string.cloud_region, region ?: stringResource(R.string.cloud_metadata_unknown)),
                        color = Color.White.copy(alpha = 0.8f), style = MaterialTheme.typography.labelMedium
                    )
                }
            }
            if (failed) {
                Text(failureMessage ?: stringResource(R.string.cloud_download_failed),
                    color = MaterialTheme.colorScheme.error, textAlign = TextAlign.Center)
                Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                    PlayerAction(stringResource(R.string.retry), true, onRetry, Modifier.focusRequester(focus))
                    PlayerAction(stringResource(R.string.player_exit), onClick = onExit)
                }
            } else {
                CloudTransferBar(progress, accent, animate)
                if (launch.keepOnDevice) {
                    Text(stringResource(R.string.cloud_save_permanent_progress), color = Color.White)
                } else if (offerSave && launch.acceptingSave && progress?.stage == CloudLoadStage.GAME) {
                    TextButton(onClick = { launch.keepOnDevice = true }) {
                        Text(stringResource(R.string.cloud_save_to_device), color = Color.White)
                        Spacer(Modifier.width(8.dp))
                        if (walletState.hasUnlimitedPass) {
                            Text("∞", color = Color.White)
                        } else {
                            com.retrobit.app.ui.screens.ArcadeCoinIcon(16.dp)
                            Spacer(Modifier.width(4.dp))
                            Text(ArcadeWalletRepository.COST_CLOUD_SAVE.toString(), color = Color.White)
                        }
                    }
                }
                PlayerAction(stringResource(R.string.cancel), true, onExit, Modifier.focusRequester(focus))
            }
        }
    }
    LaunchedEffect(failed, launch) { withFrameNanos { }; runCatching { focus.requestFocus() } }
}

@Composable
private fun CloudTransferBar(progress: CloudLoadProgress?, accent: Color, animate: Boolean) {
    val bytes = progress?.downloadedBytes ?: 0L
    val fraction = progress?.fraction
    val stage = progress?.stage
    val stageText = when (stage) {
        null -> stringResource(R.string.cloud_connecting)
        CloudLoadStage.BIOS -> stringResource(R.string.cloud_downloading_bios)
        CloudLoadStage.GAME -> stringResource(R.string.cloud_downloading_title)
        CloudLoadStage.PREPARING -> stringResource(R.string.player_core_preparing)
    }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(stageText, color = Color.White, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        if (fraction != null) {
            val prefix = if (progress.estimated) "≈" else ""
            Text("$prefix${(fraction * 100).toInt()}%", color = Color.White,
                style = MaterialTheme.typography.titleMedium)
        }
    }
    val bar = Modifier.fillMaxWidth().height(9.dp).clip(CircleShape)
    val track = Color.White.copy(alpha = 0.14f)
    if (fraction != null) {
        LinearProgressIndicator(progress = { fraction }, modifier = bar, color = accent, trackColor = track)
    } else LinearProgressIndicator(modifier = bar, color = accent, trackColor = track)
    val context = LocalContext.current
    var elapsed by remember(stage) { mutableStateOf(0L) }
    LaunchedEffect(stage) {
        val start = SystemClock.elapsedRealtime()
        while (true) {
            delay(1000L)
            elapsed = (SystemClock.elapsedRealtime() - start) / 1000
        }
    }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        fun size(n: Long) = android.text.format.Formatter.formatShortFileSize(context, n)
        val stats = buildString {
            append(size(bytes))
            progress?.totalBytes?.takeIf { it > 0 }?.let { append(" / ${size(it)}") }
            if (elapsed >= 2 && bytes > 0 && stage == CloudLoadStage.GAME) {
                append("  ·  ${size(bytes / elapsed)}/s")
            }
        }
        Text(stats, Modifier.weight(1f), color = Color.White.copy(alpha = 0.82f),
            style = MaterialTheme.typography.labelMedium)
        if (elapsed >= 2) {
            if (animate) DownloadPixels(accent)
            Text(android.text.format.DateUtils.formatElapsedTime(elapsed),
                style = MaterialTheme.typography.labelMedium, color = Color.White)
        }
    }
    if (progress?.biosSaved == true) {
        Text(stringResource(R.string.cloud_bios_saved), color = Color.White, style = MaterialTheme.typography.labelSmall)
    }
}

@Composable
private fun DownloadPixels(accent: Color) {
    val animation = androidx.compose.animation.core.rememberInfiniteTransition(label = "cloud")
    val phase by animation.animateFloat(
        initialValue = 0f, targetValue = 1f,
        animationSpec = androidx.compose.animation.core.infiniteRepeatable(tween(1200, easing = LinearEasing)),
        label = "packet"
    )
    Canvas(Modifier.size(44.dp, 14.dp)) {
        val pixel = 5.dp.toPx()
        repeat(5) { i ->
            val pulse = (1f + kotlin.math.cos((phase - i / 5f) * 2f * Math.PI.toFloat())) / 2f
            drawRect(accent, androidx.compose.ui.geometry.Offset(i * 9.dp.toPx(), (size.height - pixel) * (1f - pulse)),
                androidx.compose.ui.geometry.Size(pixel, pixel), alpha = 0.35f + 0.65f * pulse)
        }
    }
}

@Composable
private fun CoreSetup(
    game: LibraryGame,
    core: LibretroCore?,
    isTr: Boolean,
    failed: Boolean,
    failureMessage: String?,
    busyLabel: String?,
    onRetry: () -> Unit,
    onExit: () -> Unit
) {
    val console = ConsoleCatalog.get(game.consoleId)
    val preparingText = busyLabel ?: stringResource(R.string.player_core_preparing)

    Box(
        Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(Color(0xFF0C0B16), Color(0xFF050509))
                )
            ),
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier.widthIn(max = 420.dp).padding(28.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Box(
                Modifier
                    .size(92.dp)
                    .clip(RoundedCornerShape(30.dp))
                    .background(consoleGradient(consoleColor(console))),
                contentAlignment = Alignment.Center
            ) {
                ConsoleGlyph(console?.glyph, Modifier.size(44.dp))
            }
            Spacer(Modifier.height(20.dp))
            Text(
                game.title,
                style = MaterialTheme.typography.headlineSmall,
                color = Color.White,
                textAlign = TextAlign.Center,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                console?.localizedName(isTr) ?: game.consoleId,
                style = MaterialTheme.typography.labelMedium,
                color = Color.White.copy(alpha = 0.55f),
                modifier = Modifier.padding(top = 4.dp)
            )
            Spacer(Modifier.height(28.dp))

            if (failed) {
                Icon(
                    Icons.Rounded.ErrorOutline,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(28.dp)
                )
                Text(
                    failureMessage ?: stringResource(R.string.error_generic),
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White.copy(alpha = 0.8f),
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(top = 12.dp)
                )
                Spacer(Modifier.height(22.dp))
                if (core != null) {
                    PlayerAction(stringResource(R.string.retry), primary = true, onClick = onRetry)
                }
                Spacer(Modifier.height(10.dp))
                PlayerAction(stringResource(R.string.player_exit), onClick = onExit)
            } else {
                Text(
                    preparingText,
                    style = MaterialTheme.typography.bodyMedium,
                    color = Color.White.copy(alpha = 0.8f),
                    textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(18.dp))
                CircularProgressIndicator(
                    modifier = Modifier.size(30.dp),
                    strokeWidth = 3.dp,
                    color = MaterialTheme.colorScheme.secondary
                )
                Spacer(Modifier.height(20.dp))
                PlayerAction(stringResource(R.string.cancel), onClick = onExit)
            }
        }
    }
}

@Composable
private fun GlErrorOverlay(
    code: Int?,
    neoGeo: Boolean,
    onContinue: (() -> Unit)?,
    onRetry: () -> Unit,
    onExit: () -> Unit
) {
    val message = when (code) {
        GLRetroView.ERROR_LOAD_LIBRARY -> stringResource(R.string.player_error_core)
        null -> stringResource(if (onContinue != null) R.string.player_static_notice else R.string.player_no_frame_notice)
        7101 -> stringResource(R.string.player_mvs_required)
        7102 -> stringResource(R.string.player_neogeo_incomplete)
        GLRetroView.ERROR_LOAD_GAME -> stringResource(R.string.player_error_game)
        GLRetroView.ERROR_GL_NOT_COMPATIBLE -> stringResource(R.string.player_error_gl)
        else -> stringResource(R.string.error_generic)
    }
    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.82f)),
        contentAlignment = Alignment.Center
    ) {
        Column(
            Modifier.widthIn(max = 400.dp).padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Icon(
                Icons.Rounded.ErrorOutline,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.error,
                modifier = Modifier.size(34.dp)
            )
            Text(
                message,
                style = MaterialTheme.typography.bodyLarge,
                color = Color.White,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(top = 14.dp)
            )
            if (neoGeo && (code == 7101 || code == GLRetroView.ERROR_LOAD_GAME)) {
                Text(stringResource(R.string.player_neogeo_bios_hint), color = Color.White, textAlign = TextAlign.Center)
            }
            Spacer(Modifier.height(22.dp))
            val retryFocus = remember { FocusRequester() }
            LaunchedEffect(Unit) { runCatching { retryFocus.requestFocus() } }
            if (onContinue != null) {
                PlayerAction(stringResource(R.string.continue_playing), primary = true, onClick = onContinue, modifier = Modifier.focusRequester(retryFocus))
                Spacer(Modifier.height(8.dp))
            }
            PlayerAction(stringResource(R.string.retry), primary = onContinue == null, onClick = onRetry,
                modifier = if (onContinue == null) Modifier.focusRequester(retryFocus) else Modifier)
            Spacer(Modifier.height(10.dp))
            PlayerAction(stringResource(R.string.player_exit), onClick = onExit)
        }
    }
}

private val LocalMenuAccent = compositionLocalOf<Color?> { null }

private fun performanceLabelRes(mode: String): Int = when (mode) {
    GamePerformancePolicy.BALANCED -> R.string.player_performance_balanced
    GamePerformancePolicy.PERFORMANCE -> R.string.player_performance_performance
    else -> R.string.player_performance_auto
}

private fun shaderLabelRes(id: String): Int = when (id) {
    SettingsData.SHADER_AUTO -> R.string.player_shader_auto
    SettingsData.SHADER_CRT -> R.string.player_shader_crt
    SettingsData.SHADER_LCD -> R.string.player_shader_lcd
    SettingsData.SHADER_SHARP -> R.string.player_shader_sharp
    SettingsData.SHADER_APERTURE -> R.string.player_shader_aperture
    SettingsData.SHADER_SCANLINE -> R.string.player_shader_scanline
    SettingsData.SHADER_DOTMATRIX -> R.string.player_shader_dotmatrix
    SettingsData.SHADER_GHOST -> R.string.player_shader_ghost
    else -> R.string.player_shader_default
}

@Composable
private fun PlayerMenu(
    game: LibraryGame,
    hleInUse: Boolean,
    retro: Boolean,
    reducedMotion: Boolean,
    core: LibretroCore?,
    isTr: Boolean,
    isTv: Boolean,
    showPhonePad: Boolean,
    activeSlot: Int,
    slotLimit: Int,
    slotTimestamp: (Int) -> Long?,
    slotThumbnail: (Int) -> File?,
    slotVersion: Int,
    autoSaveStamp: Long?,
    currentShader: String,
    fastForwardSpeed: Int,
    onCycleSpeed: () -> Unit,
    onCycleNeoGeoBios: () -> Unit,
    ps1DigitalActive: Boolean,
    onTogglePs1Controller: () -> Unit,
    smoothSoundEnabled: Boolean,
    onToggleSmoothSound: () -> Unit,
    screenSizeValue: String,
    onCycleScreenSize: () -> Unit,
    ffAudioMode: Int,
    onCycleFfAudioMode: () -> Unit,
    availableDisks: Int,
    currentDisk: Int,
    onCycleDisk: () -> Unit,
    onUpdateCoreOption: (key: String, value: String, forThisGameOnly: Boolean) -> Unit,
    performanceMode: String,
    onCyclePerformanceMode: () -> Unit,
    supporterUnlocked: Boolean,
    onSelectShader: (String) -> Unit,
    touchEditor: @Composable (onClose: () -> Unit) -> Unit,
    onModalInputReset: () -> Unit,
    onPickerVisibility: (Boolean) -> Unit,
    gamepadPrefs: GamepadPrefs,
    romName: String,
    lastPad: () -> android.view.InputDevice?,
    onSaveGamepad: suspend (GamepadPrefs, Boolean) -> Unit,
    overlayVisible: Boolean,
    showControlsToggle: Boolean,
    cheats: CheatRepository.CheatPack?,
    cheatsLoaded: Boolean,
    cheatsSearched: Boolean,
    cheatsBusy: Boolean,
    cheatsError: String?,
    onFetchCheats: () -> Unit,
    onToggleCheat: (CheatRepository.CheatEntry) -> Unit,
    padCount: Int,
    onSwapPlayers: () -> Unit,
    onResume: () -> Unit,
    onTapSlot: (Int) -> Unit,
    onLockedSlot: (Int) -> Unit,
    onOverwriteSlot: (Int) -> Unit,
    onDeleteSlot: (Int) -> Unit,
    onLoadAutoState: () -> Unit,
    onReset: () -> Unit,
    onToggleControls: () -> Unit,
    onExit: () -> Unit,
    onDismiss: () -> Unit
) {
    val phonePadContext = LocalContext.current
    val storedSettings = LocalUiEffects.current
    com.retrobit.app.ui.screens.PhonePadPairingDialog()

    val console = ConsoleCatalog.get(game.consoleId)
    val accent = consoleStyle(console).accent
    val firstFocus = remember { FocusRequester() }
    val activeSlotFocus = remember { FocusRequester() }
    val coreOptionsMenuFocus = remember { FocusRequester() }
    val padUse = LocalPadUse.current
    var heldSlot by remember { mutableStateOf<Int?>(null) }
    var gamepadDraft by remember { mutableStateOf<GamepadPrefs?>(null) }
    var cheatsOpen by remember { mutableStateOf(false) }
    var coreOptionsOpen by remember { mutableStateOf(false) }
    var restoreCoreOptionsFocus by remember { mutableStateOf(false) }
    var shaderPickerOpen by remember { mutableStateOf(false) }
    var coreOptionsForThisGame by remember(game.id) { mutableStateOf(true) }
    var editingTouch by remember { mutableStateOf(false) }
    val pickerOpen = cheatsOpen || shaderPickerOpen || coreOptionsOpen
    val otherDialogOpen = editingTouch || heldSlot != null || gamepadDraft != null
    val subdialogOpen = pickerOpen || otherDialogOpen
    LaunchedEffect(otherDialogOpen) { onModalInputReset() }
    if (pickerOpen) {
        DisposableEffect(Unit) {
            onPickerVisibility(true)
            onDispose { onPickerVisibility(false) }
        }
    }
    BackHandler(enabled = subdialogOpen) {
        when {
            editingTouch -> editingTouch = false
            heldSlot != null -> heldSlot = null
            gamepadDraft != null -> gamepadDraft = null
            coreOptionsOpen -> coreOptionsOpen = false
            shaderPickerOpen -> shaderPickerOpen = false
            else -> cheatsOpen = false
        }
    }
    val appear = remember(reducedMotion) { Animatable(if (reducedMotion) 1f else 0f) }
    LaunchedEffect(reducedMotion) {
        if (reducedMotion) appear.snapTo(1f)
        else appear.animateTo(1f, tween(220, easing = FastOutSlowInEasing))
    }
    if (editingTouch) {
        touchEditor { editingTouch = false }
        return
    }
    if (!subdialogOpen) {
    Box(
        Modifier
            .fillMaxSize()
            .graphicsLayer { alpha = appear.value }
            .background(Color.Black.copy(alpha = if (retro) 0.62f else 0.55f))
            .pointerInput(Unit) { detectTapGestures { onDismiss() } }
    ) {
        BoxWithConstraints(
            Modifier.fillMaxSize().safeDrawingPadding().padding(16.dp),
            contentAlignment = Alignment.Center
        ) {
            // Use the window's actual safe space, including split-screen and TV insets.
            val twoColumns = maxWidth >= 600.dp && (isTv || maxWidth > maxHeight)
            val compact = twoColumns || maxHeight < 420.dp
            val shape = if (retro) CutCornerShape(topStart = 18.dp, bottomEnd = 18.dp)
            else RoundedCornerShape(24.dp)
            val autoTime = remember(autoSaveStamp) {
                autoSaveStamp?.takeIf { it > 0L }?.let {
                    java.text.SimpleDateFormat("dd MMM HH:mm", java.util.Locale.getDefault())
                        .format(java.util.Date(it))
                }
            }
            Surface(
                modifier = Modifier
                    .widthIn(max = if (twoColumns) 920.dp else 440.dp)
                    .fillMaxWidth()
                    .heightIn(max = maxHeight)
                    .graphicsLayer {
                        val s = 0.94f + 0.06f * appear.value
                        scaleX = s
                        scaleY = s
                    }
                    .then(if (retro && !LocalConstrained.current) Modifier.focusGlow({ appear.value }, accent, shape, 16.dp) else Modifier)
                    .pointerInput(Unit) { detectTapGestures { } },
                shape = shape,
                color = if (retro) Color(0xF20C0C14) else MaterialTheme.colorScheme.surface,
                contentColor = if (retro) Color.White else MaterialTheme.colorScheme.onSurface,
                border = if (retro) {
                    BorderStroke(2.dp, Brush.verticalGradient(listOf(accent, accent.copy(alpha = 0.2f))))
                } else {
                    BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                }
            ) {
                CompositionLocalProvider(LocalMenuAccent provides accent) {
                    Column(Modifier.focusGroup().padding(if (compact) 12.dp else 18.dp)) {
                        // Cartridge label strip: the paused state reads like a cart sticker.
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(topStart = 10.dp, topEnd = 10.dp))
                                .background(
                                    Brush.horizontalGradient(
                                        listOf(accent.copy(alpha = 0.92f), accent.copy(alpha = 0.45f))
                                    )
                                )
                                .padding(horizontal = 12.dp, vertical = if (compact) 5.dp else 7.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                stringResource(R.string.player_paused),
                                fontFamily = PixelFont,
                                fontSize = 11.sp,
                                color = onAccent(accent),
                                maxLines = 1
                            )
                            Spacer(Modifier.width(12.dp))
                            Text(
                                stringResource(R.string.player_menu_hint),
                                style = MaterialTheme.typography.labelSmall,
                                color = onAccent(accent).copy(alpha = 0.8f),
                                // In the single-column (portrait) cart the strip is narrow, so let the
                                // hint wrap instead of ellipsising to nothing.
                                maxLines = if (twoColumns) 1 else 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                console?.shortName ?: game.consoleId.uppercase(java.util.Locale.ROOT),
                                fontFamily = TechFont,
                                fontWeight = FontWeight.Bold,
                                fontSize = 11.sp,
                                color = onAccent(accent).copy(alpha = 0.9f),
                                maxLines = 1
                            )
                        }
                        Spacer(Modifier.height(if (compact) 6.dp else 10.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(
                                    game.title,
                                    style = if (compact) MaterialTheme.typography.titleMedium
                                    else MaterialTheme.typography.titleLarge,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    listOfNotNull(console?.localizedName(isTr), if (hleInUse) stringResource(R.string.ps1_bios_hle) else null, core?.displayName)
                                        .joinToString("  •  "),
                                    style = MaterialTheme.typography.labelSmall,
                                    lineHeight = 18.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(top = 2.dp)
                                )
                            }
                            if (retro) {
                                val badgeText = console?.shortName
                                    ?: game.consoleId.uppercase(java.util.Locale.ROOT)
                                Spacer(Modifier.width(12.dp))
                                ConsoleIcon(
                                    console?.id,
                                    com.retrobit.app.ui.components.consoleStyle(console).accent,
                                    Modifier.size(20.dp)
                                )
                                Spacer(Modifier.width(8.dp))
                                Box(Modifier.clearAndSetSemantics { contentDescription = badgeText }) {
                                    ConsoleWordmark(console, size = 16.sp, showStrip = false)
                                }
                            }
                        }
                        Spacer(Modifier.height(if (compact) 6.dp else 10.dp))
                        // Quick actions outside scroll: Resume | Restart | Exit.
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            MenuRow(
                                Icons.Rounded.PlayArrow,
                                stringResource(R.string.resume),
                                true,
                                onResume,
                                modifier = Modifier.weight(1f).focusRequester(firstFocus)
                                    .then(if (padUse) Modifier.focusProperties { down = activeSlotFocus } else Modifier),
                                compact = true
                            )
                            MenuRow(
                                Icons.Rounded.RestartAlt,
                                stringResource(R.string.player_reset),
                                true,
                                onReset,
                                modifier = Modifier.weight(1f),
                                compact = true
                            )
                            MenuRow(
                                Icons.Rounded.PowerSettingsNew,
                                stringResource(R.string.player_exit),
                                true,
                                onExit,
                                danger = true,
                                modifier = Modifier.weight(1f),
                                compact = true
                            )
                        }
                        Spacer(Modifier.height(6.dp))
                        val leftCol: @Composable () -> Unit = {
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                PlayerMenuHeading(R.string.player_menu_saves)
                                SaveSlotSelector(
                                    activeSlot = activeSlot,
                                    slotLimit = slotLimit,
                                    onTapSlot = onTapSlot,
                                    onLockedSlot = onLockedSlot,
                                    onHoldSlot = { slot -> heldSlot = slot },
                                    slotTimestamp = slotTimestamp,
                                    slotThumbnail = slotThumbnail,
                                    slotVersion = slotVersion,
                                    slotFocus = activeSlotFocus,
                                    resumeFocus = firstFocus
                                )
                                if (!supporterUnlocked) {
                                    Text(
                                        stringResource(R.string.player_slots_hint_upgrade),
                                        style = MaterialTheme.typography.labelSmall,
                                        lineHeight = 18.sp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.8f),
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Text(
                                    stringResource(R.string.player_slot_tap_hint),
                                    style = MaterialTheme.typography.labelSmall,
                                    lineHeight = 18.sp,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f),
                                    maxLines = if (twoColumns) 1 else 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                                MenuRow(
                                    Icons.Rounded.History,
                                    if (autoTime != null) stringResource(R.string.player_load_auto, autoTime)
                                    else stringResource(R.string.player_load_auto_empty),
                                    autoTime != null,
                                    onLoadAutoState,
                                    compact = true
                                )
                                val enabledCheats = cheats?.entries?.count { it.enabled } ?: 0
                                MenuRow(
                                    Icons.Rounded.Code,
                                    if (enabledCheats > 0) stringResource(R.string.player_cheats_active, enabledCheats)
                                    else stringResource(R.string.player_cheats),
                                    true, { cheatsOpen = true }, compact = true
                                )
                                MenuRow(
                                    Icons.Rounded.Speed,
                                    "${stringResource(R.string.player_speed_row, "${fastForwardSpeed}×")} (${stringResource(R.string.player_speed_hold)})",
                                    true, onCycleSpeed, compact = true
                                )
                                val ffAudioRes = when (ffAudioMode) {
                                    SettingsData.FF_AUDIO_KEEP_PITCH -> R.string.ff_audio_keep_pitch
                                    SettingsData.FF_AUDIO_MUTE -> R.string.ff_audio_mute
                                    else -> R.string.ff_audio_classic
                                }
                                MenuRow(
                                    Icons.Rounded.Tune,
                                    "${stringResource(R.string.player_ff_audio_title)}: ${stringResource(ffAudioRes)}",
                                    true, onCycleFfAudioMode, compact = true
                                )
                                if (availableDisks > 1) {
                                    MenuRow(
                                        Icons.Rounded.Tv,
                                        "${stringResource(R.string.player_change_disk)}: ${stringResource(R.string.player_disk_n, currentDisk + 1)}",
                                        true, onCycleDisk, compact = true
                                    )
                                }
                            }
                        }
                        val rightCol: @Composable () -> Unit = {
                            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                PlayerMenuHeading(R.string.player_menu_display_game)
                                MenuRow(
                                    Icons.Rounded.Tv,
                                    stringResource(R.string.player_shader, stringResource(shaderLabelRes(currentShader))),
                                    true, { shaderPickerOpen = true }, compact = true
                                )
                                MenuRow(
                                    Icons.Rounded.Tv,
                                    "${stringResource(R.string.settings_screen_size_title)}: ${stringResource(ScreenSize.labelRes(screenSizeValue))}",
                                    true, onCycleScreenSize, compact = true
                                )
                                if (game.consoleId == "gba" || game.consoleId == "gb") {
                                    MenuRow(
                                        Icons.Rounded.Tune,
                                        "${stringResource(R.string.settings_smooth_sound_title)}: ${if (smoothSoundEnabled) "✓" else "—"}",
                                        true, onToggleSmoothSound, compact = true
                                    )
                                }
                                val exposedOpts = remember(game.consoleId) {
                                    CoreManager.exposedOptionsFor(game.consoleId, com.retrobit.app.data.GpuLimits.maxTextureSize())
                                }
                                if (exposedOpts.isNotEmpty()) {
                                    MenuRow(
                                        Icons.Rounded.Tune,
                                        stringResource(R.string.player_core_options_title),
                                        true, {
                                            restoreCoreOptionsFocus = true
                                            coreOptionsOpen = true
                                        },
                                        modifier = Modifier.focusRequester(coreOptionsMenuFocus),
                                        compact = true
                                    )
                                }
                                if (game.consoleId == "neogeo") {
                                    val biosRes = when (storedSettings.neogeoBiosMode) {
                                        SettingsData.NEOGEO_BIOS_AES -> R.string.neogeo_bios_aes
                                        SettingsData.NEOGEO_BIOS_MVS -> R.string.neogeo_bios_mvs
                                        else -> R.string.neogeo_bios_auto
                                    }
                                    MenuRow(
                                        Icons.Rounded.Tv,
                                        stringResource(R.string.player_neogeo_bios_row, stringResource(biosRes)),
                                        true, onCycleNeoGeoBios, compact = true
                                    )
                                }
                                if (game.consoleId == "ps1") {
                                    MenuRow(
                                        Icons.Rounded.SportsEsports,
                                        "${stringResource(R.string.player_controller_type)}: ${stringResource(if (ps1DigitalActive) R.string.controller_ps1_digital else R.string.controller_ps1_dualshock)}",
                                        true, onTogglePs1Controller, compact = true
                                    )
                                }
                                if (game.consoleId == "psp") {
                                    MenuRow(
                                        Icons.Rounded.Speed,
                                        stringResource(R.string.player_performance_row, stringResource(performanceLabelRes(performanceMode))),
                                        true, onCyclePerformanceMode, compact = true
                                    )
                                }
                                PlayerMenuHeading(R.string.player_menu_controls)
                                if (!isTv) {
                                    MenuRow(Icons.Rounded.Smartphone, stringResource(R.string.pad_customize), true,
                                        { editingTouch = true }, compact = true)
                                }
                                MenuRow(Icons.Rounded.SportsEsports, stringResource(R.string.player_gamepad_edit), true,
                                    {
                                        val layout = GamepadProfiles.effectiveLayoutForDevice(lastPad(),
                                            storedSettings.gamepadDeviceLayouts, gamepadPrefs.layout)
                                        gamepadDraft = gamepadPrefs.copy(layout = layout, mapping = gamepadPrefs.mapping.toMap())
                                    }, compact = true)
                                if (showPhonePad) {
                                    PhonePadMenuRow { phonePadContext.openPhonepad(storedSettings.layoutMode) }
                                }
                                if (padCount >= 2) {
                                    MenuRow(Icons.Rounded.SportsEsports, stringResource(R.string.player_swap_players, padCount),
                                        true, onSwapPlayers, compact = true)
                                }
                                if (showControlsToggle) {
                                    MenuRow(
                                        if (overlayVisible) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                        stringResource(if (overlayVisible) R.string.player_hide_controls else R.string.player_show_controls),
                                        true, onToggleControls, compact = true
                                    )
                                }
                            }
                        }
                        if (twoColumns) {
                            MenuOverflowBody(Modifier.fillMaxWidth().weight(1f, fill = false)) {
                                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                                    Column(Modifier.weight(1f)) { leftCol() }
                                    Column(Modifier.weight(1f)) { rightCol() }
                                }
                            }
                        } else {
                            MenuOverflowBody(Modifier.fillMaxWidth().weight(1f, fill = false)) {
                                leftCol()
                                rightCol()
                            }
                        }
                    }
                }
            }
            // Request after placement rather than relying on a fixed delay; regain focus after
            // a slot dialog/window interruption too. Native/touch gameplay targets are excluded.
            LaunchedEffect(twoColumns, compact, subdialogOpen, padUse) {
                if (!subdialogOpen) {
                    withFrameNanos { }
                    val target = if (restoreCoreOptionsFocus) coreOptionsMenuFocus else firstFocus
                    runCatching { target.requestFocus() }
                    restoreCoreOptionsFocus = false
                }
            }
            if (!subdialogOpen) RequestFocusOnWindowFocus(firstFocus)
        }
    }
    }
    heldSlot?.let { slot ->
        val slotFocus = remember { FocusRequester() }
        PlayerModal(stringResource(R.string.player_slot_actions_title, slot)) {
            Text(stringResource(R.string.player_slot_actions_desc))
            MenuRow(
                Icons.Rounded.History, stringResource(R.string.player_slot_overwrite), true,
                { heldSlot = null; onOverwriteSlot(slot) },
                modifier = Modifier.focusRequester(slotFocus), compact = true
            )
            MenuRow(
                Icons.Rounded.Close, stringResource(R.string.player_slot_delete), true,
                { heldSlot = null; onDeleteSlot(slot) }, danger = true, compact = true
            )
            MenuRow(Icons.Rounded.Close, stringResource(R.string.cancel), true, { heldSlot = null }, compact = true)
        }
        LaunchedEffect(slot, padUse) { withFrameNanos { }; runCatching { slotFocus.requestFocus() } }
        RequestFocusOnWindowFocus(slotFocus)
    }
    gamepadDraft?.let { initial ->
        CompositionLocalProvider(LocalMenuAccent provides accent) {
            PlayerGamepadEditor(
                consoleId = game.consoleId,
                romName = romName,
                preset = storedSettings.effectiveConsolePreset(game.id, game.consoleId),
                deviceLayout = lastPad()?.descriptor?.let { storedSettings.gamepadDeviceLayouts[it] },
                initial = initial,
                defaultTurboRateHz = storedSettings.gamepadTurboRateHz,
                consoleName = console?.localizedName(isTr) ?: game.consoleId,
                onSave = onSaveGamepad,
                onDismiss = { gamepadDraft = null }
            )
        }
    }
    if (shaderPickerOpen) {
        CompositionLocalProvider(LocalMenuAccent provides accent) {
            val allShaders = if (lightweightGeolith(game.consoleId, LocalConstrained.current)) {
                listOf(SettingsData.SHADER_AUTO, SettingsData.SHADER_DEFAULT, SettingsData.SHADER_CRT)
            } else remember { SettingsData.FREE_SHADERS + SettingsData.SUPPORTER_SHADERS }
            val shaderFocus = remember { FocusRequester() }
            val backFocus = remember { FocusRequester() }
            PlayerModal(
                title = stringResource(R.string.supporter_shader_picker_title),
                onBack = { shaderPickerOpen = false },
                backModifier = Modifier.focusRequester(backFocus).focusProperties { down = shaderFocus },
                scrollBody = false
            ) {
                if (!supporterUnlocked) {
                    Text(
                        stringResource(R.string.supporter_shader_picker_pro_hint),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(bottom = 8.dp)
                    )
                }
                LazyColumn(
                    modifier = Modifier.fillMaxWidth().heightIn(max = 320.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(allShaders, key = { it }) { shaderId ->
                        val isPro = shaderId in SettingsData.SUPPORTER_SHADERS
                        val locked = isPro && !supporterUnlocked
                        val selected = shaderId == currentShader
                        val label = stringResource(shaderLabelRes(shaderId))
                        val rowText = buildString {
                            if (locked) append("🔒 ")
                            append(label)
                            if (selected) append("  ✓")
                        }
                        MenuRow(
                            icon = if (locked) Icons.Rounded.Lock else Icons.Rounded.Tv,
                            label = rowText,
                            enabled = true,
                            onClick = {
                                shaderPickerOpen = false
                                onSelectShader(shaderId)
                            },
                            modifier = if (shaderId == allShaders.first()) {
                                Modifier.focusRequester(shaderFocus).focusProperties { up = backFocus }
                            } else Modifier,
                            compact = true
                        )
                    }
                }
            }
            LaunchedEffect(Unit) {
                withFrameNanos { }
                shaderFocus.requestFocus()
            }
            RequestFocusOnWindowFocus(shaderFocus)
        }
    }
    if (cheatsOpen) {
        CompositionLocalProvider(LocalMenuAccent provides accent) {
            PlayerCheatsDialog(
                retro = retro,
                pack = cheats,
                loaded = cheatsLoaded,
                searched = cheatsSearched,
                busy = cheatsBusy,
                error = cheatsError,
                onFetch = onFetchCheats,
                onToggle = onToggleCheat,
                onDismiss = { cheatsOpen = false }
            )
        }
    }
    if (coreOptionsOpen) {
        CompositionLocalProvider(LocalMenuAccent provides accent) {
            val constrained = LocalConstrained.current
            val specs = remember(game.consoleId, constrained) {
                CoreManager.exposedOptionsFor(game.consoleId, com.retrobit.app.data.GpuLimits.maxTextureSize(), constrained)
            }
            val gameOpts = storedSettings.gameDisplayOverrides[game.id]?.coreOptions.orEmpty()
            val consoleOpts = storedSettings.consoleCoreOptions[game.consoleId].orEmpty()
            val backFocus = remember { FocusRequester() }
            val gameScopeFocus = remember { FocusRequester() }
            val consoleScopeFocus = remember { FocusRequester() }
            val closeFocus = remember { FocusRequester() }
            val rowFocus = remember(specs) { List(specs.size) { FocusRequester() } }
            val firstOption = rowFocus.firstOrNull() ?: closeFocus
            val initialFocus = rowFocus.firstOrNull() ?: gameScopeFocus
            PlayerModal(
                title = stringResource(R.string.player_core_options_title),
                onBack = { coreOptionsOpen = false },
                backModifier = Modifier.focusRequester(backFocus).focusProperties {
                    canFocus = true
                    down = gameScopeFocus
                }
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    PlayerAction(
                        stringResource(R.string.player_scope_this_game),
                        primary = coreOptionsForThisGame,
                        modifier = Modifier.weight(1f).focusRequester(gameScopeFocus).focusProperties {
                            canFocus = true
                            up = backFocus
                            down = firstOption
                            end = consoleScopeFocus
                        },
                        onClick = { coreOptionsForThisGame = true }
                    )
                    PlayerAction(
                        stringResource(R.string.player_scope_all_console),
                        primary = !coreOptionsForThisGame,
                        modifier = Modifier.weight(1f).focusRequester(consoleScopeFocus).focusProperties {
                            canFocus = true
                            up = backFocus
                            down = firstOption
                            start = gameScopeFocus
                        },
                        onClick = { coreOptionsForThisGame = false }
                    )
                }
                Spacer(Modifier.height(8.dp))
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    specs.forEachIndexed { index, spec ->
                        val activeVal = if (coreOptionsForThisGame) {
                            gameOpts[spec.key] ?: consoleOpts[spec.key] ?: spec.defaultValue
                        } else {
                            consoleOpts[spec.key] ?: spec.defaultValue
                        }
                        fun cycle(step: Int) {
                            if (spec.values.isEmpty()) return
                            val indexOfValue = spec.values.indexOf(activeVal)
                            val next = if (indexOfValue < 0) {
                                if (step > 0) 0 else spec.values.lastIndex
                            } else {
                                (indexOfValue + step + spec.values.size) % spec.values.size
                            }
                            onUpdateCoreOption(spec.key, spec.values[next], coreOptionsForThisGame)
                        }
                        val labelRes = coreOptionLabelRes(spec.key)
                        val title = if (labelRes != 0) stringResource(labelRes) else spec.key
                        MenuRow(
                            Icons.Rounded.Tune,
                            "$title: $activeVal",
                            true,
                            onClick = { cycle(1) },
                            modifier = Modifier
                                .focusRequester(rowFocus[index])
                                .focusProperties {
                                    canFocus = true
                                    up = rowFocus.getOrNull(index - 1) ?: gameScopeFocus
                                    down = rowFocus.getOrNull(index + 1) ?: closeFocus
                                }
                                .onPreviewKeyEvent { event ->
                                    val key = event.nativeKeyEvent
                                    val step = when (key.keyCode) {
                                        KeyEvent.KEYCODE_DPAD_LEFT -> -1
                                        KeyEvent.KEYCODE_DPAD_RIGHT -> 1
                                        else -> return@onPreviewKeyEvent false
                                    }
                                    if (key.action == KeyEvent.ACTION_DOWN && key.repeatCount == 0) cycle(step)
                                    true
                                },
                            compact = true
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))
                PlayerAction(
                    stringResource(R.string.close),
                    primary = true,
                    modifier = Modifier.fillMaxWidth().focusRequester(closeFocus).focusProperties {
                        canFocus = true
                        up = rowFocus.lastOrNull() ?: gameScopeFocus
                    },
                    onClick = { coreOptionsOpen = false }
                )
            }
            LaunchedEffect(initialFocus) {
                withFrameNanos { }
                initialFocus.requestFocus()
            }
            RequestFocusOnWindowFocus(initialFocus)
        }
    }
}

private fun desiredAudioFilter(consoleId: String, romName: String, smoothSound: Boolean): Int {
    if (!smoothSound) return GLRetroView.AUDIO_FILTER_NONE
    return when (consoleId) {
        "gb" -> if (romName.endsWith(".gbc", ignoreCase = true)) {
            GLRetroView.AUDIO_FILTER_GAME_BOY_COLOR
        } else {
            GLRetroView.AUDIO_FILTER_GAME_BOY
        }
        else -> GLRetroView.AUDIO_FILTER_NONE
    }
}

private fun coreOptionLabelRes(key: String): Int = when (key) {
    "gambatte_gb_internal_palette" -> R.string.core_opt_gb_palette
    "gambatte_mix_frames" -> R.string.core_opt_gb_mix_frames
    "gambatte_gbc_color_correction" -> R.string.core_opt_gbc_color_correction
    "mgba_solar_sensor_level" -> R.string.core_opt_gba_solar_sensor
    "mgba_interframe_blending" -> R.string.core_opt_gba_interframe
    "mgba_color_correction" -> R.string.core_opt_gba_color_correction
    "fceumm_overscan_h" -> R.string.core_opt_nes_overscan_h
    "fceumm_overscan_v" -> R.string.core_opt_nes_overscan_v
    "fceumm_nospritelimit" -> R.string.core_opt_nes_no_sprite_limit
    "mupen64plus-43screensize" -> R.string.core_opt_n64_res
    "mupen64plus-BilinearMode" -> R.string.core_opt_n64_bilinear
    "mupen64plus-pak1" -> R.string.core_opt_n64_pak1
    "ppsspp_internal_resolution" -> R.string.core_opt_psp_res
    "pcsx_rearmed_neon_enhancement_enable" -> R.string.core_opt_ps1_enhanced_res
    else -> 0
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun PlayerCheatsDialog(
    retro: Boolean,
    pack: CheatRepository.CheatPack?,
    loaded: Boolean,
    searched: Boolean,
    busy: Boolean,
    error: String?,
    onFetch: () -> Unit,
    onToggle: (CheatRepository.CheatEntry) -> Unit,
    onDismiss: () -> Unit
) {
    val accent = LocalMenuAccent.current ?: MaterialTheme.colorScheme.primary
    val firstFocus = remember { FocusRequester() }
    val firstEntryFocus = remember { FocusRequester() }
    val cancelFocus = remember { FocusRequester() }
    val backFocus = remember { FocusRequester() }
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val entries = pack?.entries.orEmpty()
    val searching = !loaded || busy || (entries.isEmpty() && !searched)
    val firstActionFocus = if (searching) cancelFocus else firstFocus
    val backModifier = Modifier.focusRequester(backFocus).focusProperties { down = firstActionFocus }
    // Wait for the saved pack before deciding whether to search online.
    LaunchedEffect(loaded) {
        if (loaded && entries.isEmpty() && !searched && !busy) onFetch()
    }
    val enterList = Modifier.onPreviewKeyEvent { event ->
        if (searching || entries.isEmpty() || event.nativeKeyEvent.keyCode != KeyEvent.KEYCODE_DPAD_DOWN) {
            false
        } else {
            if (event.nativeKeyEvent.action == KeyEvent.ACTION_DOWN && event.nativeKeyEvent.repeatCount == 0) {
                scope.launch {
                    listState.scrollToItem(0)
                    withFrameNanos { }
                    runCatching { firstEntryFocus.requestFocus() }
                }
            }
            true
        }
    }
    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.85f))
            .pointerInput(Unit) { detectTapGestures { } }
    ) {
        BoxWithConstraints(
            Modifier.fillMaxSize().safeDrawingPadding().padding(16.dp),
            contentAlignment = Alignment.Center
        ) {
            val shape = if (retro) CutCornerShape(topStart = 18.dp, bottomEnd = 18.dp)
            else RoundedCornerShape(20.dp)
            Surface(
                modifier = Modifier.widthIn(max = 760.dp).fillMaxWidth().heightIn(max = maxHeight),
                shape = shape,
                color = if (retro) Color(0xF20C0C14) else MaterialTheme.colorScheme.surface,
                border = if (retro) BorderStroke(2.dp, accent.copy(alpha = 0.75f)) else null
            ) {
                Column(Modifier.padding(16.dp).focusGroup()) {
                    val titleText = stringResource(R.string.player_cheats)
                    val countText = pack?.let { stringResource(R.string.player_cheats_count, it.entries.size) }
                    if (retro) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Row(
                                Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(topStart = 8.dp, bottomEnd = 8.dp))
                                    .background(
                                        Brush.horizontalGradient(
                                            listOf(accent.copy(alpha = 0.92f), accent.copy(alpha = 0.45f))
                                        )
                                    )
                                    .padding(horizontal = 10.dp, vertical = 6.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    titleText,
                                    fontFamily = PixelFont,
                                    fontSize = 12.sp,
                                    color = onAccent(accent),
                                    maxLines = 1,
                                    modifier = Modifier.weight(1f)
                                )
                                if (countText != null) {
                                    Text(
                                        countText,
                                        fontFamily = TechFont,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 11.sp,
                                        color = onAccent(accent).copy(alpha = 0.85f),
                                        maxLines = 1
                                    )
                                }
                            }
                            Spacer(Modifier.width(10.dp))
                            ModalBackButton(onDismiss, backModifier)
                        }
                    } else {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                titleText,
                                style = MaterialTheme.typography.titleLarge,
                                modifier = Modifier.weight(1f)
                            )
                            if (countText != null) {
                                Text(
                                    countText,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Spacer(Modifier.width(10.dp))
                            ModalBackButton(onDismiss, backModifier)
                        }
                    }
                    Text(
                        stringResource(R.string.player_cheats_source),
                        style = MaterialTheme.typography.labelSmall,
                        color = if (retro) accent.copy(alpha = 0.75f)
                        else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        MenuRow(
                            Icons.Rounded.Code,
                            stringResource(if (searched || pack != null) R.string.player_cheats_find_again else R.string.player_cheats_find),
                            !searching,
                            onFetch,
                            modifier = Modifier.weight(1f).focusRequester(firstFocus)
                                .focusProperties { up = backFocus }.then(enterList),
                            compact = true
                        )
                        MenuRow(
                            Icons.Rounded.Close,
                            stringResource(R.string.cancel),
                            true,
                            onDismiss,
                            modifier = Modifier.weight(1f).focusRequester(cancelFocus)
                                .focusProperties { up = backFocus }.then(enterList),
                            compact = true
                        )
                    }
                    error?.let {
                        Text(
                            it,
                            color = MaterialTheme.colorScheme.error,
                            style = MaterialTheme.typography.labelSmall,
                            modifier = Modifier.padding(top = 6.dp)
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                    if (searching) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            CircularProgressIndicator(Modifier.size(18.dp), color = accent, strokeWidth = 2.dp)
                            Text(
                                stringResource(R.string.player_cheats_busy),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    } else if (entries.isEmpty()) {
                        if (error == null) {
                            Text(
                                stringResource(R.string.player_cheats_not_found),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    } else {
                        LazyColumn(
                            Modifier.fillMaxWidth().weight(1f),
                            state = listState,
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            items(entries, key = { it.index }) { entry ->
                                CheatToggleRow(
                                    label = entry.desc,
                                    active = entry.enabled,
                                    onToggle = { onToggle(entry) },
                                    modifier = if (entry.index == entries.first().index) {
                                        Modifier.focusRequester(firstEntryFocus).focusProperties {
                                            up = firstFocus
                                        }
                                    } else Modifier
                                )
                            }
                        }
                        Spacer(Modifier.height(6.dp))
                        Text(
                            stringResource(R.string.player_cheats_hint),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f)
                        )
                    }
                }
            }
        }
    }
    val entryFocus = if (!searching && entries.isNotEmpty()) firstEntryFocus else firstActionFocus
    LaunchedEffect(entryFocus) {
        if (entryFocus == firstEntryFocus) listState.scrollToItem(0)
        withFrameNanos { }
        entryFocus.requestFocus()
    }
    RequestFocusOnWindowFocus(firstActionFocus)
}

private fun isPairSwapped(mapping: Map<Int, Int>, a: Int, b: Int): Boolean =
    mapping[a] == b && mapping[b] == a

private fun togglePairSwap(mapping: Map<Int, Int>, a: Int, b: Int): Map<Int, Int> {
    val next = mapping.toMutableMap()
    if (isPairSwapped(mapping, a, b)) {
        next.remove(a)
        next.remove(b)
    } else {
        next[a] = b
        next[b] = a
    }
    return next
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PlayerGamepadEditor(
    consoleId: String,
    romName: String,
    preset: String,
    deviceLayout: String?,
    initial: GamepadPrefs,
    defaultTurboRateHz: Int,
    consoleName: String,
    onSave: suspend (GamepadPrefs, Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    var draft by remember {
        mutableStateOf(
            initial.copy(
                layout = SettingsData.GAMEPAD_CUSTOM,
                mapping = GamepadInput.materializeCustomMapping(initial.layout, initial.mapping)
            )
        )
    }
    var failed by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val firstFocus = remember { FocusRequester() }
    val padUse = LocalPadUse.current
    fun persist(next: GamepadPrefs) {
        val customNext = next.copy(layout = SettingsData.GAMEPAD_CUSTOM)
        draft = customNext
        failed = false
        scope.launch {
            try {
                onSave(customNext, false)
            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                failed = true
            }
        }
    }
    fun saveToConsole() {
        failed = false
        scope.launch {
            try {
                onSave(draft.copy(layout = SettingsData.GAMEPAD_CUSTOM), true)
                onDismiss()
            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                failed = true
            }
        }
    }
    val abSwapped = isPairSwapped(draft.mapping, KeyEvent.KEYCODE_BUTTON_A, KeyEvent.KEYCODE_BUTTON_B)
    val xySwapped = isPairSwapped(draft.mapping, KeyEvent.KEYCODE_BUTTON_X, KeyEvent.KEYCODE_BUTTON_Y)
    val l1r1Swapped = isPairSwapped(draft.mapping, KeyEvent.KEYCODE_BUTTON_L1, KeyEvent.KEYCODE_BUTTON_R1)
    val l2r2Swapped = isPairSwapped(draft.mapping, KeyEvent.KEYCODE_BUTTON_L2, KeyEvent.KEYCODE_BUTTON_R2)
    val activeRateHz = (draft.turboRateHz ?: defaultTurboRateHz).coerceIn(5, 20)

    val options: @Composable () -> Unit = {
        Text(
            stringResource(R.string.player_gamepad_instant_save_hint),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            listOf(
                Triple(stringResource(R.string.player_gamepad_swap_ab), abSwapped) {
                    persist(draft.copy(mapping = togglePairSwap(draft.mapping, KeyEvent.KEYCODE_BUTTON_A, KeyEvent.KEYCODE_BUTTON_B)))
                },
                Triple(stringResource(R.string.player_gamepad_swap_xy), xySwapped) {
                    persist(draft.copy(mapping = togglePairSwap(draft.mapping, KeyEvent.KEYCODE_BUTTON_X, KeyEvent.KEYCODE_BUTTON_Y)))
                },
                Triple(stringResource(R.string.player_gamepad_swap_l1r1), l1r1Swapped) {
                    persist(draft.copy(mapping = togglePairSwap(draft.mapping, KeyEvent.KEYCODE_BUTTON_L1, KeyEvent.KEYCODE_BUTTON_R1)))
                },
                Triple(stringResource(R.string.player_gamepad_swap_l2r2), l2r2Swapped) {
                    persist(draft.copy(mapping = togglePairSwap(draft.mapping, KeyEvent.KEYCODE_BUTTON_L2, KeyEvent.KEYCODE_BUTTON_R2)))
                },
                Triple(stringResource(R.string.player_gamepad_swap_dpad_ranalog), draft.swapDpadRightAnalog) {
                    persist(draft.copy(swapDpadRightAnalog = !draft.swapDpadRightAnalog))
                }
            ).forEachIndexed { index, (label, checked, onToggle) ->
                FilterChip(
                    selected = checked,
                    onClick = onToggle,
                    modifier = Modifier
                        .then(if (index == 0) Modifier.focusRequester(firstFocus) else Modifier)
                        .tvFocus(RoundedCornerShape(8.dp))
                        .then(if (padUse) Modifier.focusProperties { canFocus = true } else Modifier),
                    label = { Text(label) }
                )
            }
        }
        Spacer(Modifier.height(4.dp))
        Text(
            stringResource(R.string.player_gamepad_turbo),
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.primary
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            listOf(
                KeyEvent.KEYCODE_BUTTON_A to "A",
                KeyEvent.KEYCODE_BUTTON_B to "B",
                KeyEvent.KEYCODE_BUTTON_X to "X",
                KeyEvent.KEYCODE_BUTTON_Y to "Y",
                KeyEvent.KEYCODE_BUTTON_L1 to "L1",
                KeyEvent.KEYCODE_BUTTON_R1 to "R1"
            ).forEach { (code, label) ->
                val active = code in draft.turboKeys
                FilterChip(
                    selected = active,
                    onClick = {
                        val nextKeys = if (active) draft.turboKeys - code else draft.turboKeys + code
                        persist(draft.copy(turboKeys = nextKeys, turboRateHz = activeRateHz))
                    },
                    modifier = Modifier
                        .tvFocus(RoundedCornerShape(8.dp))
                        .then(if (padUse) Modifier.focusProperties { canFocus = true } else Modifier),
                    label = { Text(label) }
                )
            }
        }
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            listOf(5, 10, 15, 20).forEach { hz ->
                FilterChip(
                    selected = activeRateHz == hz,
                    onClick = { persist(draft.copy(turboRateHz = hz)) },
                    modifier = Modifier
                        .tvFocus(RoundedCornerShape(8.dp))
                        .then(if (padUse) Modifier.focusProperties { canFocus = true } else Modifier),
                    label = { Text("${hz}Hz") }
                )
            }
        }
        MenuRow(
            Icons.Rounded.RestartAlt, stringResource(R.string.player_gamepad_reset_swaps), true,
            { persist(draft.copy(mapping = emptyMap(), swapDpadRightAnalog = false, turboKeys = emptySet(), turboRateHz = null)) },
            compact = true
        )
        if (failed) Text(stringResource(R.string.player_gamepad_save_failed), color = MaterialTheme.colorScheme.error)
        MenuRow(
            Icons.Rounded.DoneAll, stringResource(R.string.player_gamepad_apply_console, consoleName), true,
            { saveToConsole() }, compact = true
        )
        MenuRow(Icons.Rounded.Close, stringResource(R.string.close), true, onDismiss, compact = true)
    }
    PlayerModal(stringResource(R.string.player_gamepad_edit), onBack = onDismiss, maxWidth = 760.dp) {
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            if (maxWidth >= 580.dp) {
                Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    ControllerDiagram(consoleId, consoleName, romName, preset, draft, deviceLayout,
                        Modifier.weight(0.40f))
                    Column(Modifier.weight(0.60f)) { options() }
                }
            } else {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    ControllerDiagram(consoleId, consoleName, romName, preset, draft, deviceLayout,
                        Modifier.widthIn(max = 220.dp))
                    Column(Modifier.fillMaxWidth()) { options() }
                }
            }
        }
    }
    LaunchedEffect(padUse) { withFrameNanos { }; runCatching { firstFocus.requestFocus() } }
    RequestFocusOnWindowFocus(firstFocus)
}

/** Only create a scroll/focus node when the measured body exceeds its remaining safe viewport. */
@Composable
internal fun MenuOverflowBody(modifier: Modifier, content: @Composable () -> Unit) {
    var contentHeight by remember { mutableIntStateOf(0) }
    val scrollState = rememberScrollState()
    BoxWithConstraints(modifier.clipToBounds()) {
        val overflows = contentHeight > constraints.maxHeight
        Layout(
            modifier = Modifier
                .fillMaxWidth()
                .then(if (overflows) Modifier.verticalScroll(scrollState) else Modifier),
            content = {
                Column(Modifier.fillMaxWidth().onSizeChanged { contentHeight = it.height }) {
                    content()
                }
            }
        ) { measurables, viewport ->
            // Measure the same content once at its natural height, not a duplicate composition.
            val body = measurables.single().measure(
                viewport.copy(minHeight = 0, maxHeight = Constraints.Infinity)
            )
            layout(body.width, body.height.coerceIn(viewport.minHeight, viewport.maxHeight)) {
                body.placeRelative(0, 0)
            }
        }
    }
}

@Composable
private fun SaveSlotSelector(
    activeSlot: Int,
    slotLimit: Int,
    onTapSlot: (Int) -> Unit,
    onLockedSlot: (Int) -> Unit,
    onHoldSlot: (Int) -> Unit,
    slotTimestamp: (Int) -> Long?,
    slotThumbnail: (Int) -> File?,
    slotVersion: Int,
    slotFocus: FocusRequester,
    resumeFocus: FocusRequester
) {
    val padUse = LocalPadUse.current
    val focusSlot = if (activeSlot in 1..slotLimit) activeSlot else 1
    val activeTime = remember(activeSlot, slotVersion) { slotTimestamp(activeSlot) }
    val formattedTime = remember(activeTime) {
        if (activeTime != null && activeTime > 0L) {
            java.text.SimpleDateFormat("dd MMM HH:mm", java.util.Locale.getDefault()).format(java.util.Date(activeTime))
        } else null
    }

    val slotAccent = LocalMenuAccent.current?.takeIf { LocalRetroTheme.current } ?: MaterialTheme.colorScheme.primary
    Column(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                stringResource(R.string.player_save_slot_title).uppercase(LocalConfiguration.current.locales[0]),
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Text(
                formattedTime ?: stringResource(R.string.player_slot_empty),
                style = MaterialTheme.typography.labelSmall,
                color = if (formattedTime != null) slotAccent else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.End,
                modifier = Modifier.weight(1f)
            )
        }
        Spacer(Modifier.height(6.dp))
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            for (slot in 1..SettingsData.SUPPORTER_SLOTS) {
                val locked = slot > slotLimit
                val isSelected = slot == activeSlot
                val hasSave = !locked && slotTimestamp(slot) != null
                val thumbnail = if (!locked && hasSave) {
                    val file = remember(slot, slotVersion) { slotThumbnail(slot) }
                    rememberGameFramePreview(file, maxDimension = 256, refreshKey = slotVersion)
                } else null
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = when {
                        locked -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.22f)
                        thumbnail != null -> Color.Black
                        isSelected -> slotAccent.copy(alpha = 0.16f)
                        hasSave -> MaterialTheme.colorScheme.surfaceVariant
                        else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.45f)
                    },
                    border = BorderStroke(
                        if (isSelected) 2.dp else 1.dp,
                        if (isSelected) slotAccent
                        else MaterialTheme.colorScheme.outlineVariant
                    ),
                    modifier = Modifier
                        .weight(1f)
                        .height(56.dp)
                        .semantics { selected = isSelected }
                        .then(
                            if (locked) Modifier
                                .then(if (padUse) Modifier.focusProperties { up = resumeFocus } else Modifier)
                                .tvFocus(RoundedCornerShape(10.dp), Color(0xFF9B7BFF))
                                .gamepadClickable(
                                    onClick = { onLockedSlot(slot) },
                                    onLongClick = { onLockedSlot(slot) }
                                )
                            else Modifier
                                .then(if (padUse && slot == focusSlot) Modifier.focusRequester(slotFocus) else Modifier)
                                .then(if (padUse) Modifier.focusProperties { up = resumeFocus } else Modifier)
                                .tvFocus(RoundedCornerShape(10.dp), if (LocalRetroTheme.current) Color.White else slotAccent)
                                .gamepadClickable(
                                    onClick = { onTapSlot(slot) },
                                    onLongClick = { if (hasSave) onHoldSlot(slot) }
                                )
                        )
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        if (locked) {
                            Icon(
                                Icons.Rounded.Lock,
                                contentDescription = stringResource(R.string.supporter_feature),
                                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f),
                                modifier = Modifier.size(13.dp)
                            )
                        } else {
                            thumbnail?.let { image ->
                                Image(
                                    bitmap = image,
                                    contentDescription = null,
                                    contentScale = ContentScale.Fit,
                                    alignment = Alignment.Center,
                                    modifier = Modifier.fillMaxSize().clip(RoundedCornerShape(10.dp))
                                )
                                Box(
                                    Modifier
                                        .fillMaxSize()
                                        .background(
                                            Brush.verticalGradient(
                                                listOf(Color.Black.copy(alpha = 0.15f), Color.Black.copy(alpha = 0.72f))
                                            )
                                        )
                                )
                            }
                            if (isSelected) {
                                Icon(
                                    Icons.Rounded.CheckCircle,
                                    contentDescription = null,
                                    tint = slotAccent,
                                    modifier = Modifier.align(Alignment.TopStart).padding(4.dp)
                                        .size(16.dp).background(Color.White, CircleShape)
                                )
                            }
                            Row(
                                Modifier
                                    .align(Alignment.BottomEnd)
                                    .padding(horizontal = 5.dp, vertical = 3.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (hasSave) {
                                    Box(
                                        Modifier
                                            .size(5.dp)
                                            .clip(CircleShape)
                                            .background(Color(0xFF4CD964))
                                    )
                                    Spacer(Modifier.width(3.dp))
                                }
                                Text(
                                    "$slot",
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = when {
                                        isSelected -> slotAccent
                                        thumbnail != null -> Color.White
                                        else -> MaterialTheme.colorScheme.onSurface
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PhonePadMenuRow(onClick: () -> Unit) {
    val count = PhonePadLan.peerSeats.count { it.value }
    val title = stringResource(R.string.pad_title)
    val label = if (count > 0) {
        "$title · ${pluralStringResource(R.plurals.pad_lan_connected_count, count, count)}"
    } else title
    MenuRow(Icons.Rounded.Smartphone, label, true, onClick, compact = true)
}

@Composable
private fun MenuRow(
    icon: ImageVector,
    label: String,
    enabled: Boolean,
    onClick: () -> Unit,
    danger: Boolean = false,
    modifier: Modifier = Modifier,
    accent: Color? = LocalMenuAccent.current,
    compact: Boolean = false
) {
    val accentColor = accent
    val retro = LocalRetroTheme.current && accentColor != null
    val interaction = remember { MutableInteractionSource() }
    // Programmatic focus may arrive while Compose is still in touch input mode.
    var focused by remember { mutableStateOf(false) }
    val fill by animateColorAsState(
        if (retro && focused) (if (danger) Color(0xFFE5484D) else accentColor) else Color.Transparent,
        tween(150),
        label = "menuRowFill"
    )
    val tint = when {
        !enabled -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
        retro && focused -> onAccent(if (danger) Color(0xFFE5484D) else accentColor)
        danger -> MaterialTheme.colorScheme.error
        retro -> Color.White
        else -> MaterialTheme.colorScheme.onSurface
    }
    val shape = if (retro) RoundedCornerShape(8.dp) else RoundedCornerShape(14.dp)
    val halo = if (danger) MaterialTheme.colorScheme.error else accent ?: MaterialTheme.colorScheme.primary
    Row(
        modifier
            .fillMaxWidth()
            .heightIn(min = if (compact) 34.dp else 46.dp)
            .semantics(mergeDescendants = true) {
                contentDescription = label
                role = Role.Button
            }
            .onFocusChanged { focused = it.isFocused }
            .then(
                if (focused && enabled && LocalConstrained.current) Modifier.border(2.dp, halo, shape)
                else if (focused && enabled) Modifier
                    .focusGlow({ 1f }, halo, shape, 8.dp)
                    .border(7.dp, halo.copy(alpha = 0.22f), shape)
                    .border(2.dp, halo, shape)
                else Modifier
            )
            .clip(shape)
            .background(fill)
            .then(if (LocalPadUse.current) Modifier.focusProperties { canFocus = enabled } else Modifier)
            .clickable(interactionSource = interaction, indication = if (retro) null else LocalIndication.current, enabled = enabled, onClick = onClick)
            .padding(horizontal = 10.dp, vertical = if (compact) 5.dp else 11.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(if (compact) 18.dp else 20.dp))
        Spacer(Modifier.width(if (compact) 10.dp else 14.dp))
        Text(
            label,
            style = if (compact) MaterialTheme.typography.bodyMedium else MaterialTheme.typography.bodyLarge,
            color = tint,
            maxLines = if (compact) 2 else 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.alpha(if (enabled) 1f else 0.7f)
        )
    }
}

@Composable
private fun PlayerAction(
    label: String,
    primary: Boolean = false,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(50),
        color = if (primary) MaterialTheme.colorScheme.primary else Color.White.copy(alpha = 0.12f),
        modifier = modifier
            .tvFocus(RoundedCornerShape(50), color = if (primary) Color.White else MaterialTheme.colorScheme.primary)
            .then(if (LocalPadUse.current) Modifier.focusProperties { canFocus = true } else Modifier)
            .clickable(onClick = onClick)
    ) {
        Text(
            label,
            modifier = Modifier.padding(horizontal = 18.dp, vertical = 10.dp),
            style = MaterialTheme.typography.labelLarge,
            color = if (primary) MaterialTheme.colorScheme.onPrimary else Color.White
        )
    }
}

@Composable
private fun GlassHoldButton(
    icon: ImageVector,
    onStart: () -> Unit,
    onEnd: () -> Unit
) {
    Surface(
        shape = CircleShape,
        color = Color.Black.copy(alpha = 0.38f),
        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.16f)),
        modifier = Modifier
            .height(40.dp)
            .tvFocus(CircleShape)
            .pointerInput(Unit) {
                awaitEachGesture {
                    awaitFirstDown(requireUnconsumed = false).consume()
                    onStart()
                    try {
                        waitForUpOrCancellation()
                    } finally {
                        onEnd()
                    }
                }
            }
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(20.dp))
        }
    }
}

@Composable
private fun CheatToggleRow(
    label: String,
    active: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
    accent: Color? = LocalMenuAccent.current
) {
    val accentColor = accent
    val retro = LocalRetroTheme.current && accentColor != null
    val interaction = remember { MutableInteractionSource() }
    var focused by remember { mutableStateOf(false) }
    val fill by animateColorAsState(
        if (retro && focused) accentColor else Color.Transparent,
        tween(150),
        label = "cheatRowFill"
    )
    val tint = when {
        retro && focused -> onAccent(accentColor)
        retro -> Color.White
        else -> MaterialTheme.colorScheme.onSurface
    }
    val shape = if (retro) RoundedCornerShape(8.dp) else RoundedCornerShape(14.dp)
    val halo = accent ?: MaterialTheme.colorScheme.primary
    val badgeBg = when {
        active && retro && focused -> onAccent(accentColor).copy(alpha = 0.22f)
        active -> Color(0xFF22C55E)
        retro && focused -> onAccent(accentColor).copy(alpha = 0.14f)
        else -> MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.7f)
    }
    val badgeFg = when {
        active && retro && focused -> onAccent(accentColor)
        active -> Color.Black
        retro && focused -> onAccent(accentColor).copy(alpha = 0.85f)
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    Row(
        modifier
            .fillMaxWidth()
            .heightIn(min = 38.dp)
            .semantics(mergeDescendants = true) { contentDescription = label }
            .onFocusChanged { focused = it.isFocused }
            .then(
                if (focused) Modifier
                    .focusGlow({ 1f }, halo, shape, 8.dp)
                    .border(7.dp, halo.copy(alpha = 0.22f), shape)
                    .border(2.dp, halo, shape)
                else Modifier
            )
            .clip(shape)
            .background(fill)
            .toggleable(
                value = active,
                interactionSource = interaction,
                indication = if (retro) null else LocalIndication.current,
                role = Role.Checkbox,
                onValueChange = { onToggle() }
            )
            .padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            if (active) Icons.Rounded.CheckCircle else Icons.Rounded.RadioButtonUnchecked,
            contentDescription = null,
            tint = if (active && !(retro && focused)) Color(0xFF22C55E) else tint,
            modifier = Modifier.size(18.dp)
        )
        Spacer(Modifier.width(10.dp))
        Text(
            label,
            style = MaterialTheme.typography.bodyMedium,
            color = tint,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        Spacer(Modifier.width(10.dp))
        Surface(
            shape = RoundedCornerShape(8.dp),
            color = badgeBg,
            border = if (!active) BorderStroke(1.dp, tint.copy(alpha = 0.28f)) else null
        ) {
            Text(
                text = if (active) "ON" else "OFF",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = badgeFg,
                modifier = Modifier
                    .widthIn(min = 44.dp)
                    .padding(horizontal = 10.dp, vertical = 4.dp),
                textAlign = androidx.compose.ui.text.style.TextAlign.Center
            )
        }
    }
}

@Composable
private fun GlassButton(
    icon: ImageVector,
    active: Boolean = false,
    label: String? = null,
    contentDescription: String? = null,
    onClick: () -> Unit
) {
    Surface(
        shape = CircleShape,
        color = if (active) MaterialTheme.colorScheme.primary else Color.Black.copy(alpha = 0.38f),
        border = BorderStroke(
            1.dp,
            if (active) MaterialTheme.colorScheme.primary else Color.White.copy(alpha = 0.16f)
        ),
        modifier = Modifier
            .height(40.dp)
            .tvFocus(CircleShape)
            .semantics { if (contentDescription != null) this.contentDescription = contentDescription }
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = if (label != null) 12.dp else 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(
                icon,
                contentDescription = null,
                tint = if (active) MaterialTheme.colorScheme.onPrimary else Color.White,
                modifier = Modifier.size(20.dp)
            )
            if (label != null) {
                Spacer(Modifier.width(5.dp))
                Text(
                    label,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.Bold,
                    color = if (active) MaterialTheme.colorScheme.onPrimary else Color.White
                )
            }
        }
    }
}

/** Static, viewport-sized display list over the GL surface. No per-frame bitmap or path work. */
@Composable
private fun ShaderPackOverlay(packId: String, modifier: Modifier = Modifier) {
    val crtPitch = if (packId == SettingsData.SHADER_CRT) {
        with(LocalDensity.current) { 3.dp.roundToPx() }.coerceAtLeast(6)
    } else 0
    val image = remember(packId, crtPitch) { shaderPattern(packId, crtPitch)?.asImageBitmap() } ?: return
    val brush = remember(image) {
        ShaderBrush(ImageShader(image, TileMode.Repeated, TileMode.Repeated))
    }
    Box(modifier.drawWithCache {
        val crt = packId == SettingsData.SHADER_CRT
        if (!crt && packId != SettingsData.SHADER_APERTURE) {
            return@drawWithCache onDrawBehind { drawRect(brush) }
        }
        val w = size.width
        val h = size.height
        val vignette = Brush.radialGradient(
            0.58f to Color.Transparent, 0.84f to Color(0x120F0805),
            1f to Color(if (crt) 0x78080302 else 0x48000000),
            radius = (Offset(w, h).getDistance() * 0.5f).coerceAtLeast(1f)
        )
        if (!crt) return@drawWithCache onDrawBehind {
            drawRect(brush)
            drawRect(vignette)
        }
        val r = size.minDimension * 0.042f
        val lip = r * 0.24f
        val glass = Path().apply {
            moveTo(r, lip)
            quadraticTo(w / 2f, -lip, w - r, lip)
            quadraticTo(w - lip, lip, w - lip, r)
            quadraticTo(w + lip, h / 2f, w - lip, h - r)
            quadraticTo(w - lip, h - lip, w - r, h - lip)
            quadraticTo(w / 2f, h + lip, r, h - lip)
            quadraticTo(lip, h - lip, lip, h - r)
            quadraticTo(-lip, h / 2f, lip, r)
            quadraticTo(lip, lip, r, lip)
            close()
        }
        val rim = Path().apply {
            fillType = PathFillType.EvenOdd
            addRect(Rect(Offset.Zero, size))
            addPath(glass)
        }
        val sheen = Brush.verticalGradient(
            0f to Color(0x23FFE3B8), 0.18f to Color(0x0CFFDEAB), 1f to Color.Transparent,
            endY = (h * 0.12f).coerceAtLeast(1f)
        )
        val reflection = Stroke(width = (r * 0.07f).coerceAtLeast(1f))
        val topBand = Size(w, h * 0.12f)
        onDrawBehind {
            drawRect(brush)
            drawRect(vignette)
            drawRect(sheen, size = topBand)
            drawPath(rim, Color(0xFF080605))
            drawPath(glass, Color(0x33FFE5C5), style = reflection)
        }
    })
}

private fun shaderPattern(packId: String, crtPitch: Int): Bitmap? {
    val size = when (packId) {
        SettingsData.SHADER_CRT -> 12
        SettingsData.SHADER_SHARP -> 4
        SettingsData.SHADER_LCD, SettingsData.SHADER_APERTURE, SettingsData.SHADER_DOTMATRIX -> 6
        SettingsData.SHADER_SCANLINE, SettingsData.SHADER_GHOST -> 8
        else -> return null
    }
    val bitmap = Bitmap.createBitmap(size, if (crtPitch > 0) crtPitch else size, Bitmap.Config.ARGB_8888)
    val canvas = android.graphics.Canvas(bitmap)
    val paint = android.graphics.Paint()
    when (packId) {
        SettingsData.SHADER_CRT -> {
            // Give the dark gap and the phosphor band several physical rows each.
            val phosphors = intArrayOf(0xFF6444, 0x72FF83, 0x598CFF)
            val gap = crtPitch / 3
            for (y in 0 until crtPitch) for (x in 0 until size) {
                val rgb = phosphors[x % 3]
                val pixel = when {
                    y < gap -> if (x / 3 % 2 == 0) 0x78050100 else 0x65050100
                    y == gap -> 0x280A0300
                    y == crtPitch - 1 -> 0x27000000 or ((rgb ushr 2) and 0x3F3F3F)
                    else -> if (x / 3 % 2 == 0) 0x14FFF1D6 else 0x17000000 or rgb
                }
                bitmap.setPixel(x, y, pixel)
            }
        }
        SettingsData.SHADER_LCD -> {
            paint.color = 0x3A000000
            paint.strokeWidth = 1f
            canvas.drawLine(0f, 0f, size.toFloat(), 0f, paint)
            canvas.drawLine(0f, 0f, 0f, size.toFloat(), paint)
        }
        SettingsData.SHADER_SHARP -> {
            paint.color = 0x1A000000
            paint.strokeWidth = 0.8f
            canvas.drawLine(0f, size - 0.5f, size.toFloat(), size - 0.5f, paint)
        }
        SettingsData.SHADER_APERTURE -> {
            paint.strokeWidth = 1.2f
            intArrayOf(0x3EFF3B4E, 0x3E35FF6A, 0x3E3E8BFF).forEachIndexed { index, color ->
                paint.color = color.toInt()
                val x = index * 2f
                canvas.drawLine(x, 0f, x, size.toFloat(), paint)
            }
            paint.color = 0x2A000000
            canvas.drawLine(0f, 0f, size.toFloat(), 0f, paint)
        }
        SettingsData.SHADER_SCANLINE -> {
            paint.color = 0x48000000
            paint.strokeWidth = 1.4f
            for (i in 0..2) {
                val x = i * 4f
                canvas.drawLine(x, 0f, x + size, size.toFloat(), paint)
            }
        }
        SettingsData.SHADER_DOTMATRIX -> {
            paint.color = 0x44000000
            paint.isAntiAlias = true
            canvas.drawCircle(size / 2f, size / 2f, 1.3f, paint)
        }
        SettingsData.SHADER_GHOST -> {
            paint.color = 0x1EFFFFFF
            canvas.drawRect(0f, 0f, size.toFloat(), 2.2f, paint)
            paint.color = 0x12FFFFFF
            canvas.drawRect(0f, 2.8f, size.toFloat(), 4.5f, paint)
        }
    }
    return bitmap
}
