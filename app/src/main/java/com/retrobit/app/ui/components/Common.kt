package com.retrobit.app.ui.components

import androidx.compose.ui.text.font.FontFamily
import com.retrobit.app.ui.theme.PixelFont
import com.retrobit.app.data.UiEffect
import android.Manifest
import android.app.UiModeManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.content.res.Resources
import android.graphics.Bitmap
import android.hardware.input.InputManager
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.Settings
import android.util.LruCache
import android.view.InputDevice
import android.view.ViewTreeObserver
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.focusGroup
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.ProvidableCompositionLocal
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.core.content.ContextCompat
import androidx.core.graphics.drawable.toBitmap
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImagePainter
import com.retrobit.app.AppViewModel
import com.retrobit.app.BuildConfig
import com.retrobit.app.R
import com.retrobit.app.data.ConsoleCatalog
import com.retrobit.app.data.ConsoleInfo
import com.retrobit.app.data.LibraryGame
import com.retrobit.app.data.SettingsData
import com.retrobit.app.data.StorageFolders
import com.retrobit.app.data.DeviceLayoutSignals
import com.retrobit.app.data.classifyDeviceLayout
import com.retrobit.app.ui.player.ControllerPorts
import com.retrobit.app.ui.player.PadCapabilities
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale
import kotlin.math.abs

fun consoleColor(console: ConsoleInfo?): Color = Color(console?.color ?: 0xFF5B4BDB)

fun consoleColor(consoleId: String): Color =
    Color(com.retrobit.app.data.ConsoleCatalog.get(consoleId)?.color ?: 0xFF5B4BDB)

/**
 * True on a device with no touchscreen in the loop, i.e. an Android TV box driven only by a
 * remote. Provided by [com.retrobit.app.ui.RetrobitApp]; screens and cards read it to drop
 * small touch-only overlays and leave exactly one large focus target per row or cell.
 */
val LocalIsTv: ProvidableCompositionLocal<Boolean> = compositionLocalOf { false }

/**
 * Touch phones hide the controller legend until a controller actually sends input. A virtual pad
 * that is only present on paper must not turn a touchscreen into a TV.
 */
object GamepadSession {
    internal data class ConnectedDevice(val id: Int, val descriptor: String, val capabilities: PadCapabilities)
    private data class Evidence(val descriptor: String, val source: Int)
    private val deviceCache = mutableMapOf<Int, ConnectedDevice>()
    private var pads by mutableStateOf<Map<Int, Evidence>>(emptyMap())
    val inputSeen: Boolean get() = pads.isNotEmpty()

    fun noteSource(source: Int, deviceId: Int) {
        if (deviceId < 0) return
        val device = InputDevice.getDevice(deviceId)
        if (device == null) {
            deviceCache.remove(deviceId)
            pads = pads - deviceId
            return
        }
        val cached = deviceCache[deviceId]
        val current = if (cached != null && cached.descriptor == device.descriptor &&
            cached.capabilities.sources == device.sources
        ) cached else snapshot(device)
        deviceCache[deviceId] = current
        noteConnectedDevice(source, current)
    }

    internal fun noteConnectedDevice(source: Int, device: ConnectedDevice) {
        if (device.id >= 0 && ControllerPorts.hasPadInputEvidence(source, device.capabilities)) {
            val evidence = Evidence(device.descriptor, source)
            if (pads[device.id] != evidence) pads = pads + (device.id to evidence)
        } else {
            val previous = pads[device.id]
            if (previous != null && (previous.descriptor != device.descriptor ||
                !ControllerPorts.hasPadInputEvidence(previous.source, device.capabilities))) {
                pads = pads - device.id
            }
        }
    }

    fun refresh(ids: IntArray) = refreshDevices(ids.toList().mapNotNull { InputDevice.getDevice(it)?.let(::snapshot) })

    internal fun refreshDevices(devices: List<ConnectedDevice>) {
        val connected = devices.associateBy { it.id }
        deviceCache.clear()
        deviceCache.putAll(connected)
        pads = pads.filter { (id, evidence) ->
            val device = connected[id]
            device != null && device.descriptor == evidence.descriptor &&
                ControllerPorts.hasPadInputEvidence(evidence.source, device.capabilities)
        }
    }

    internal fun snapshot(device: InputDevice): ConnectedDevice =
        ConnectedDevice(device.id, device.descriptor, ControllerPorts.capabilities(device))
}

internal fun Context.deviceLayout(mode: String = SettingsData.LAYOUT_AUTO,
    configuration: Configuration = resources.configuration): String {
    if (mode == SettingsData.LAYOUT_TV || mode == SettingsData.LAYOUT_TABLET || mode == SettingsData.LAYOUT_PHONE) return mode
    val systemSmallest = applicationContext.resources.configuration.smallestScreenWidthDp.takeIf { it > 0 }
        ?: Resources.getSystem().configuration.smallestScreenWidthDp
    val bounds = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R &&
        systemSmallest <= 0 && configuration.smallestScreenWidthDp <= 0) {
        getSystemService(WindowManager::class.java)?.maximumWindowMetrics?.bounds
    } else null
    val metrics = resources.displayMetrics
    val density = metrics.density.takeIf { it > 0f } ?: 1f
    return classifyDeviceLayout(mode, DeviceLayoutSignals(
        deviceUiMode = getSystemService(UiModeManager::class.java)?.currentModeType,
        configurationUiMode = configuration.uiMode,
        hasTelevision = packageManager.hasSystemFeature(PackageManager.FEATURE_TELEVISION),
        hasLeanback = packageManager.hasSystemFeature(PackageManager.FEATURE_LEANBACK),
        hasTouchscreen = packageManager.hasSystemFeature(PackageManager.FEATURE_TOUCHSCREEN),
        smallestScreenWidthDp = configuration.smallestScreenWidthDp,
        deviceSmallestScreenWidthDp = systemSmallest,
        maximumWindowWidthDp = ((bounds?.width() ?: metrics.widthPixels) / density).toInt(),
        maximumWindowHeightDp = ((bounds?.height() ?: metrics.heightPixels) / density).toInt()
    ))
}

@Composable
fun rememberDeviceLayout(layoutMode: String = SettingsData.LAYOUT_AUTO): String {
    val context = LocalContext.current
    val config = androidx.compose.ui.platform.LocalConfiguration.current
    return remember(
        context,
        layoutMode,
        config.uiMode,
        config.smallestScreenWidthDp,
        config.screenWidthDp,
        config.screenHeightDp
    ) {
        context.deviceLayout(layoutMode, config)
    }
}

@Composable
fun rememberIsTv(layoutMode: String = SettingsData.LAYOUT_AUTO): Boolean =
    rememberDeviceLayout(layoutMode) == SettingsData.LAYOUT_TV

/**
 * True when a real gamepad is usable here, even on a touchscreen tablet. Screens use this instead
 * of [LocalIsTv] to enable D-pad focus without switching the whole UI to its TV look.
 */
val LocalPadUse: ProvidableCompositionLocal<Boolean> = compositionLocalOf { false }

@Composable
fun rememberGamepadPresent(): Boolean {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val view = LocalView.current
    val manager = remember(context) {
        context.getSystemService(Context.INPUT_SERVICE) as? InputManager
    }
    val scan = remember(manager) {
        {
            val ids = manager?.inputDeviceIds ?: InputDevice.getDeviceIds()
            val devices = ids.toList().mapNotNull { id ->
                (manager?.getInputDevice(id) ?: InputDevice.getDevice(id))?.let(GamepadSession::snapshot)
            }
            GamepadSession.refreshDevices(devices)
            devices.any { ControllerPorts.isPad(it.capabilities) }
        }
    }
    var present by remember(scan) { mutableStateOf(scan()) }
    DisposableEffect(manager, lifecycle, view, scan) {
        fun rescan() { present = scan() }
        val listener = object : InputManager.InputDeviceListener {
            override fun onInputDeviceAdded(deviceId: Int) = rescan()
            override fun onInputDeviceChanged(deviceId: Int) = rescan()
            override fun onInputDeviceRemoved(deviceId: Int) = rescan()
        }
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) rescan()
        }
        val focusListener = ViewTreeObserver.OnWindowFocusChangeListener { focused ->
            if (focused) rescan()
        }
        manager?.registerInputDeviceListener(listener, android.os.Handler(android.os.Looper.getMainLooper()))
        lifecycle.addObserver(observer)
        view.viewTreeObserver.addOnWindowFocusChangeListener(focusListener)
        rescan()
        onDispose {
            manager?.unregisterInputDeviceListener(listener)
            lifecycle.removeObserver(observer)
            if (view.viewTreeObserver.isAlive) view.viewTreeObserver.removeOnWindowFocusChangeListener(focusListener)
        }
    }
    return present || GamepadSession.inputSeen ||
        com.retrobit.app.ui.screens.PhonePadLan.peerSeats.containsValue(true)
}

@Composable
fun RequestFocusOnWindowFocus(focusRequester: FocusRequester) {
    val view = LocalView.current
    val target by rememberUpdatedState(focusRequester)
    DisposableEffect(view) {
        fun request() {
            runCatching { target.requestFocus() }
        }
        if (view.hasWindowFocus()) request()
        val listener = ViewTreeObserver.OnWindowFocusChangeListener { hasFocus ->
            if (hasFocus) request()
        }
        view.viewTreeObserver.addOnWindowFocusChangeListener(listener)
        onDispose { view.viewTreeObserver.removeOnWindowFocusChangeListener(listener) }
    }
}

/**
 * Focus ring for D-pad navigation. On a TV the ring has to be legible from three metres away, so
 * the focused item also grows a little instead of only changing its border colour.
 */
@Composable
fun Modifier.tvFocus(
    shape: Shape = RoundedCornerShape(16.dp),
    color: Color = MaterialTheme.colorScheme.primary,
    scaleOnFocus: Boolean = true
): Modifier {
    var focused by remember { mutableStateOf(false) }
    val constrained = LocalConstrained.current
    val lift = if (scaleOnFocus && !constrained) {
        val scale by animateFloatAsState(
            targetValue = if (focused) 1.03f else 1f,
            animationSpec = tween(durationMillis = if (LocalUiEffects.current.animates(UiEffect.FOCUS)) 140 else 0),
            label = "tvFocusScale"
        )
        Modifier.graphicsLayer {
            scaleX = scale
            scaleY = scale
        }
    } else Modifier
    return this.then(lift)
        .onFocusChanged { focused = it.isFocused }
        .then(
            if (focused && constrained) Modifier.border(2.dp, color, shape)
            else if (focused) {
                Modifier
                    .border(7.dp, color.copy(alpha = 0.22f), shape)
                    .border(2.dp, color, shape)
            } else {
                Modifier
            }
        )
}

/**
 * A gamepad-friendly click: the confirm button starts the game right away, and keeping it held
 * opens the detail screen. Compose's clickable only reports short presses for key events, so the
 * hold is timed here; pointer long-press still comes from [combinedClickable].
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun Modifier.gamepadClickable(
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    onTap: (() -> Unit)? = null
): Modifier {
    val scope = rememberCoroutineScope()
    var holdJob by remember { mutableStateOf<Job?>(null) }
    var longFired by remember { mutableStateOf(false) }
    var pressed by remember { mutableStateOf(false) }
    val currentClick by rememberUpdatedState(onClick)
    val currentLongClick by rememberUpdatedState(onLongClick)
    val currentTap by rememberUpdatedState(onTap)
    val padUi = LocalPadUse.current
    return this
        .then(if (padUi) Modifier.focusProperties { canFocus = true } else Modifier)
        .onFocusChanged { focus ->
            if (!focus.isFocused) {
                holdJob?.cancel()
                holdJob = null
                pressed = false
                longFired = false
            }
        }
        .combinedClickable(
            onClick = { (currentTap ?: currentClick)() },
            onLongClick = currentLongClick
        )
        .onPreviewKeyEvent { event ->
            if (event.key != Key.DirectionCenter && event.key != Key.Enter) {
                return@onPreviewKeyEvent false
            }
            when (event.type) {
                KeyEventType.KeyDown -> {
                    if (event.nativeKeyEvent.repeatCount == 0) {
                        pressed = true
                        longFired = false
                    }
                    if (pressed && holdJob == null && !longFired) {
                        holdJob = scope.launch {
                            delay(550)
                            longFired = true
                            holdJob = null
                            GamepadKeyGuard.armCenterUp()
                            currentLongClick()
                        }
                    }
                    true
                }
                KeyEventType.KeyUp -> {
                    holdJob?.cancel()
                    holdJob = null
                    // A key-up without our key-down belongs to the press that opened this screen.
                    if (pressed && !longFired) currentClick()
                    pressed = false
                    longFired = false
                    true
                }
                else -> false
            }
        }
}

@Composable
fun ConsoleGlyph(glyph: String?, modifier: Modifier = Modifier, tint: Color = Color.White) {
    val res = when (glyph) {
        "cartridge" -> R.drawable.ic_glyph_cartridge
        "handheld" -> R.drawable.ic_glyph_handheld
        "dualscreen" -> R.drawable.ic_glyph_dualscreen
        "controller" -> R.drawable.ic_glyph_controller
        "disc" -> R.drawable.ic_glyph_disc
        "cabinet" -> R.drawable.ic_glyph_cabinet
        "joystick" -> R.drawable.ic_glyph_joystick
        "computer" -> R.drawable.ic_glyph_computer
        "card" -> R.drawable.ic_glyph_card
        else -> R.drawable.ic_glyph_controller
    }
    Icon(painterResource(res), contentDescription = null, modifier = modifier, tint = tint)
}

@Composable
fun rememberGameFramePreview(
    file: File?,
    maxDimension: Int = MAX_GAME_PREVIEW_DIMENSION,
    refreshKey: Any? = null
): ImageBitmap? {
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    var resumeTick by remember { mutableIntStateOf(0) }
    DisposableEffect(lifecycle) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) resumeTick++
        }
        lifecycle.addObserver(observer)
        onDispose { lifecycle.removeObserver(observer) }
    }
    val dimension = maxDimension.coerceIn(32, MAX_GAME_PREVIEW_DIMENSION)
    var image by remember(file, dimension, refreshKey, resumeTick) { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(file, dimension, refreshKey, resumeTick) {
        image = withContext(Dispatchers.IO) {
            file?.let { decodeGameFramePreview(it, dimension)?.asImageBitmap() }
        }
    }
    return image
}

/** Rasterised console backdrops, shared by every card so list scrolling never re-renders them. */
private val backdropBitmaps = LruCache<String, ImageBitmap>(8)

/**
 * Artwork slot for a game: the remote cover when there is one, and a console-tinted monogram
 * (glyph plus the first letters of the title) behind it while it loads or when it is missing.
 */
@Composable
fun GameCover(
    url: String?,
    title: String,
    console: ConsoleInfo?,
    modifier: Modifier = Modifier,
    corner: Dp = 18.dp,
    showMonogram: Boolean = true,
    framed: Boolean = LocalRetroTheme.current,
    onUnavailable: (String) -> Unit = {}
) {
    val accent = consoleColor(console)
    val retro = LocalRetroTheme.current
    val shape = RoundedCornerShape(corner.coerceIn(0.dp, 4.dp))
    var imageReady by remember(url) { mutableStateOf(false) }
    // A game without artwork still gets a console-themed card, so the shelf never shows an
    // empty slot that reads as a loading failure. Some console backdrops are layer-list XML,
    // which painterResource cannot draw, so they are rasterised once and cached.
    val context = LocalContext.current
    val constrained = LocalConstrained.current
    val backdropKey = if (!constrained && showMonogram && retro && console != null)
        LocalUiEffects.current.backdropFor(console.id) else null
    val cacheKey = if (backdropKey != null && console != null) "${console.id}|$backdropKey" else null
    var backdrop by remember(cacheKey) { mutableStateOf<ImageBitmap?>(null) }
    if (cacheKey != null && backdropKey != null && console != null) {
        LaunchedEffect(cacheKey) {
            backdrop = backdropBitmaps.get(cacheKey) ?: withContext(Dispatchers.IO) {
                val customPath = backdropKey.takeIf { it.startsWith(com.retrobit.app.data.SettingsData.BACKDROP_CUSTOM_PREFIX) }
                    ?.removePrefix(com.retrobit.app.data.SettingsData.BACKDROP_CUSTOM_PREFIX)
                val decoded = if (customPath != null && java.io.File(customPath).isFile) {
                    val b = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
                    android.graphics.BitmapFactory.decodeFile(customPath, b)
                    val opts = android.graphics.BitmapFactory.Options().apply {
                        inSampleSize = (minOf(b.outWidth, b.outHeight) / 274).coerceAtLeast(1)
                    }
                    android.graphics.BitmapFactory.decodeFile(customPath, opts)?.asImageBitmap()
                } else {
                    consoleBackdropRes(console.id, backdropKey)?.let { res ->
                        runCatching {
                            ContextCompat.getDrawable(context, res)
                                ?.toBitmap(480, 274, Bitmap.Config.ARGB_8888)
                                ?.asImageBitmap()
                        }.getOrNull()
                    }
                }
                decoded?.also { backdropBitmaps.put(cacheKey, it) }
            }
        }
    }
    // A neutral matte only: no spine, artwork masks, corner badges or moving loading overlay.
    Box(
        modifier
            .background(
                if (retro) Color(0xFF17171C) else MaterialTheme.colorScheme.surfaceVariant,
                shape
            )
            .then(
                if (framed) Modifier.border(
                    1.dp,
                    if (retro) Color.White.copy(alpha = 0.16f)
                    else MaterialTheme.colorScheme.outlineVariant,
                    shape
                ) else Modifier
            )
            .padding(3.dp)
    ) {
        val backdropBmp = backdrop
        if (showMonogram && !imageReady) {
            ConsoleDefaultCover(
                console = console,
                title = title,
                accent = accent,
                backdrop = backdropBmp,
                modifier = Modifier.matchParentSize()
            )
        }
        if (!url.isNullOrBlank()) {
            val fade = !constrained && !LocalReducedMotion.current
            CoverImage(
                url = url,
                title = title,
                modifier = Modifier.fillMaxSize(),
                crossfade = fade,
                onUnavailable = onUnavailable,
                onState = { state -> imageReady = state is AsyncImagePainter.State.Success }
            )
        }
    }
}

/**
 * Authentic console-culture default boxart shown when a game has no downloaded cover image.
 * Mirrors each platform's iconic physical packaging (NES Black-Box, SNES 4-color ribbon,
 * SEGA Mega Drive grid, PS1 jewel-case spine, PSP UMD header, Neo Geo MVS/AES gold stripe, etc.).
 */
@Composable
private fun ConsoleDefaultCover(
    console: ConsoleInfo?,
    title: String,
    accent: Color,
    backdrop: ImageBitmap?,
    modifier: Modifier = Modifier
) {
    val cid = console?.id.orEmpty()
    val shortName = console?.shortName ?: cid.uppercase(Locale.ROOT).ifBlank { "RETRO" }
    val baseGradient = remember(cid, accent) {
        when (cid) {
            "nes" -> listOf(Color(0xFF1A1B20), Color(0xFF0E0F12))
            "snes" -> listOf(Color(0xFF23222B), Color(0xFF13131A))
            "n64" -> listOf(Color(0xFF161C2E), Color(0xFF0B0E18))
            "gb" -> listOf(Color(0xFF333640), Color(0xFF1E2027))
            "gba" -> listOf(Color(0xFF28214A), Color(0xFF15122B))
            "genesis" -> listOf(Color(0xFF16171C), Color(0xFF0B0C10))
            "ps1" -> listOf(Color(0xFF1E222E), Color(0xFF11131B))
            "psp" -> listOf(Color(0xFF121826), Color(0xFF090C14))
            "neogeo" -> listOf(Color(0xFF1D170E), Color(0xFF0F0C08))
            else -> listOf(Color(0xFF1E212B), Color(0xFF11131A))
        }
    }
    Box(
        modifier
            .background(Brush.verticalGradient(baseGradient))
            .drawBehind {
                val w = size.width
                val h = size.height
                when (cid) {
                    "nes" -> {
                        // Iconic 1985 NES Black-Box: subtle pixel grid + bold red left rail & bottom bar
                        val step = (w / 10f).coerceAtLeast(10f)
                        val gridColor = Color.White.copy(alpha = 0.045f)
                        var x = step
                        while (x < w) {
                            drawLine(gridColor, Offset(x, 0f), Offset(x, h), strokeWidth = 1f)
                            x += step
                        }
                        var y = step
                        while (y < h) {
                            drawLine(gridColor, Offset(0f, y), Offset(w, y), strokeWidth = 1f)
                            y += step
                        }
                        drawRect(Color(0xFFE52521), Offset(0f, 0f), Size(w * 0.07f, h))
                        drawRect(Color(0xFFE52521).copy(alpha = 0.9f), Offset(w * 0.12f, h * 0.84f), Size(w * 0.76f, h * 0.045f))
                    }
                    "snes" -> {
                        // Super Famicom / SNES 4-color diagonal ribbon
                        val colors = listOf(Color(0xFFE60012), Color(0xFFFFD100), Color(0xFF00A651), Color(0xFF0052CC))
                        val stripeW = w * 0.055f
                        colors.forEachIndexed { idx, c ->
                            val startX = w * 0.62f + idx * stripeW * 1.15f
                            val path = androidx.compose.ui.graphics.Path().apply {
                                moveTo(startX, 0f)
                                lineTo(startX + stripeW, 0f)
                                lineTo(startX - h * 0.30f + stripeW, h * 0.42f)
                                lineTo(startX - h * 0.30f, h * 0.42f)
                                close()
                            }
                            drawPath(path, c.copy(alpha = 0.85f))
                        }
                        drawRect(Color(0xFF6B5CE7).copy(alpha = 0.35f), Offset(0f, h * 0.86f), Size(w, h * 0.14f))
                    }
                    "n64" -> {
                        // N64 4-color prism corner stripes + classic gold bottom rule
                        val stripes = listOf(Color(0xFFE60012), Color(0xFF009E49), Color(0xFF0066CC), Color(0xFFFFC700))
                        val sw = w * 0.045f
                        stripes.forEachIndexed { i, c ->
                            drawRect(c.copy(alpha = 0.9f), Offset(i * sw, 0f), Size(sw, h * 0.14f))
                        }
                        drawRect(Color(0xFFFFC700).copy(alpha = 0.85f), Offset(0f, h * 0.89f), Size(w, h * 0.035f))
                    }
                    "gb" -> {
                        // Classic Game Boy cartridge top grip grooves + magenta accent
                        for (i in 0..3) {
                            val gy = h * (0.06f + i * 0.035f)
                            drawRect(Color.White.copy(alpha = 0.10f), Offset(w * 0.08f, gy), Size(w * 0.84f, h * 0.014f))
                        }
                        drawRect(Color(0xFF8B1D5E).copy(alpha = 0.85f), Offset(0f, h * 0.84f), Size(w, h * 0.06f))
                    }
                    "gba" -> {
                        // GBA metallic cartridge arch + vibrant indigo/cyan stripe
                        drawRect(Color(0xFF5B4BDB).copy(alpha = 0.9f), Offset(0f, 0f), Size(w, h * 0.11f))
                        drawRect(Color(0xFF38BDF8).copy(alpha = 0.85f), Offset(0f, h * 0.11f), Size(w, h * 0.025f))
                        drawRect(Color.White.copy(alpha = 0.07f), Offset(w * 0.08f, h * 0.18f), Size(w * 0.84f, h * 0.68f))
                    }
                    "genesis" -> {
                        // Iconic SEGA Mega Drive / Genesis black grid + bold crimson stripe
                        val step = (w / 9f).coerceAtLeast(10f)
                        val gridColor = Color.White.copy(alpha = 0.065f)
                        var x = step
                        while (x < w) {
                            drawLine(gridColor, Offset(x, 0f), Offset(x, h), strokeWidth = 1.1f)
                            x += step
                        }
                        var y = step
                        while (y < h) {
                            drawLine(gridColor, Offset(0f, y), Offset(w, y), strokeWidth = 1.1f)
                            y += step
                        }
                        drawRect(Color(0xFFD91E2A), Offset(0f, 0f), Size(w * 0.11f, h))
                        drawRect(Color.White.copy(alpha = 0.85f), Offset(w * 0.11f, 0f), Size(w * 0.015f, h))
                    }
                    "ps1" -> {
                        // Authentic PlayStation 1 jewel-case black left spine
                        val spineW = w * 0.15f
                        drawRect(Color(0xFF0A0A0D), Offset(0f, 0f), Size(spineW, h))
                        drawRect(Color(0xFF3B82F6).copy(alpha = 0.85f), Offset(spineW, 0f), Size(w * 0.018f, h))
                        drawCircle(
                            Brush.radialGradient(listOf(Color(0xFF60A5FA).copy(alpha = 0.16f), Color.Transparent)),
                            radius = w * 0.55f,
                            center = Offset(w * 0.58f, h * 0.45f)
                        )
                    }
                    "psp" -> {
                        // Glossy PSP UMD top header bar + XMB curved wave
                        drawRect(Color(0xFFF1F5F9).copy(alpha = 0.92f), Offset(0f, 0f), Size(w, h * 0.12f))
                        drawRect(Color(0xFF38BDF8).copy(alpha = 0.8f), Offset(0f, h * 0.12f), Size(w, h * 0.018f))
                        val wave = androidx.compose.ui.graphics.Path().apply {
                            moveTo(0f, h * 0.68f)
                            quadraticTo(w * 0.5f, h * 0.50f, w, h * 0.64f)
                            lineTo(w, h * 0.72f)
                            quadraticTo(w * 0.5f, h * 0.58f, 0f, h * 0.76f)
                            close()
                        }
                        drawPath(wave, Color(0xFF38BDF8).copy(alpha = 0.16f))
                    }
                    "neogeo" -> {
                        // SNK Neo Geo MVS/AES gold-and-black arcade stripes
                        drawRect(Color(0xFFEAB308).copy(alpha = 0.92f), Offset(0f, 0f), Size(w, h * 0.08f))
                        drawRect(Color(0xFFEAB308).copy(alpha = 0.92f), Offset(0f, h * 0.86f), Size(w, h * 0.055f))
                        drawRect(Color(0xFFCA8A04).copy(alpha = 0.35f), Offset(0f, h * 0.915f), Size(w, h * 0.085f))
                    }
                    else -> {
                        drawRect(accent.copy(alpha = 0.55f), Offset(0f, h * 0.88f), Size(w, h * 0.04f))
                    }
                }
            }
    ) {
        if (backdrop != null) {
            Image(
                bitmap = backdrop,
                contentDescription = null,
                modifier = Modifier.matchParentSize(),
                contentScale = ContentScale.Crop,
                alpha = 0.22f
            )
        }
        Column(
            Modifier
                .align(Alignment.Center)
                .padding(
                    start = if (cid == "ps1" || cid == "genesis") 18.dp else 10.dp,
                    end = 10.dp,
                    top = if (cid == "psp") 18.dp else 10.dp,
                    bottom = 12.dp
                ),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            ConsoleGlyph(console?.glyph, Modifier.size(28.dp), accent.copy(alpha = 0.9f))
            Text(
                title.ifBlank { shortName },
                color = Color.White.copy(alpha = 0.92f),
                fontWeight = FontWeight.Bold,
                style = MaterialTheme.typography.labelMedium,
                textAlign = TextAlign.Center,
                maxLines = 3,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                shortName,
                color = accent.copy(alpha = 0.85f),
                fontWeight = FontWeight.SemiBold,
                style = MaterialTheme.typography.labelSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
fun ScreenHeader(
    title: String,
    subtitle: String? = null,
    onBack: (() -> Unit)? = null,
    actions: @Composable RowScope.() -> Unit = {}
) {
    Row(
        Modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(
                start = if (onBack != null) 8.dp else 20.dp,
                top = 10.dp,
                end = 8.dp,
                bottom = 6.dp
            ),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (onBack != null) {
            IconButton(
                onClick = onBack,
                modifier = Modifier
                    .clip(RoundedCornerShape(12.dp))
                    .tvFocus(RoundedCornerShape(12.dp))
            ) {
                Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = stringResource(R.string.hint_back))
            }
        }
        Column(
            Modifier
                .weight(1f)
                .padding(horizontal = if (onBack != null) 4.dp else 0.dp)
        ) {
            Text(title, style = MaterialTheme.typography.headlineMedium)
            if (subtitle != null) {
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        actions()
    }
}

@Composable
fun EmptyState(
    icon: ImageVector,
    title: String,
    description: String,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null
) {
    val cs = MaterialTheme.colorScheme
    val sounds = LocalUiSounds.current
    Column(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 32.dp, vertical = 52.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            Modifier
                .size(96.dp)
                .background(cs.surfaceContainerHigh, OrionCookie9),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                icon,
                contentDescription = null,
                modifier = Modifier.size(40.dp),
                tint = cs.primary
            )
        }
        Spacer(Modifier.height(18.dp))
        Text(title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
        Spacer(Modifier.height(6.dp))
        Text(
            description,
            style = MaterialTheme.typography.bodyMedium,
            color = cs.onSurfaceVariant,
            textAlign = TextAlign.Center
        )
        if (actionLabel != null && onAction != null) {
            Spacer(Modifier.height(20.dp))
            Button(
                onClick = {
                    sounds.play(UiSound.Confirm)
                    onAction()
                },
                shape = CircleShape
            ) {
                Text(actionLabel)
            }
        }
    }
}

fun formatBytes(bytes: Long): String {
    if (bytes <= 0L) return "0 MiB"
    val kib = bytes / 1024.0
    val mib = kib / 1024.0
    val gib = mib / 1024.0
    return when {
        gib >= 1.0 -> String.format(Locale.US, "%.2f GiB", gib)
        mib >= 1.0 -> String.format(Locale.US, "%.1f MiB", mib)
        kib >= 1.0 -> String.format(Locale.US, "%.0f KiB", kib)
        else -> "$bytes B"
    }
}

fun toast(context: Context, @StringRes resId: Int) {
    Toast.makeText(context, context.getString(resId), Toast.LENGTH_LONG).show()
}

fun hasStorageAccess(context: Context): Boolean = StorageFolders.hasStorageAccess(context)

/**
 * Direct file paths are only usable with all-files access (sideload build) or on the
 * pre-scoped-storage Android versions. The store build has to go through SAF instead.
 */
fun directFileAccessAvailable(): Boolean = when {
    Build.VERSION.SDK_INT <= Build.VERSION_CODES.P -> true
    BuildConfig.ALL_FILES_ACCESS && Build.VERSION.SDK_INT >= Build.VERSION_CODES.R -> true
    else -> false
}

/**
 * Returns an action that makes sure the app can read storage before running [onGranted].
 * Android 11+ needs all-files access for direct folder scanning; older versions use the
 * READ_EXTERNAL_STORAGE runtime permission.
 */
@Composable
fun rememberStorageAccessRequester(onGranted: () -> Unit): () -> Unit {
    val context = LocalContext.current
    val currentGranted by rememberUpdatedState(onGranted)
    val accessLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) {
        if (hasStorageAccess(context)) {
            currentGranted()
        } else {
            toast(context, R.string.folder_permission_required)
        }
    }
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) currentGranted() else toast(context, R.string.folder_permission_required)
    }
    return remember(accessLauncher, permissionLauncher) {
        {
            when {
                hasStorageAccess(context) -> currentGranted()
                Build.VERSION.SDK_INT >= Build.VERSION_CODES.R -> {
                    val appIntent = Intent(
                        Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                        Uri.parse("package:${context.packageName}")
                    )
                    val appLaunched = runCatching {
                        accessLauncher.launch(appIntent)
                        true
                    }.getOrDefault(false)
                    val allLaunched = appLaunched || runCatching {
                        accessLauncher.launch(
                            Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION)
                        )
                        true
                    }.getOrDefault(false)
                    if (!allLaunched) toast(context, R.string.folder_permission_required)
                }
                else ->
                    permissionLauncher.launch(
                        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
                            Manifest.permission.WRITE_EXTERNAL_STORAGE
                        } else {
                            Manifest.permission.READ_EXTERNAL_STORAGE
                        }
                    )
            }
        }
    }
}

@Composable
fun rememberImportLauncher(vm: AppViewModel): () -> Unit {
    val context = LocalContext.current
    val launcher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        vm.handleImportFiles(uris, mimeType = null)
    }
    return remember(launcher) {
        {
            runCatching { launcher.launch(arrayOf("*/*")) }
                .onFailure { toast(context, R.string.file_picker_missing) }
        }
    }
}

/**
 * Opens the system/File Manager Plus document picker filtered to archives. Sharing the same
 * ACTION_OPEN_DOCUMENT contract is what makes File Manager Plus appear on TV boxes where the
 * bundled DocumentsUI is missing.
 */
private class OpenPersistableDocuments : ActivityResultContracts.OpenMultipleDocuments() {
    override fun createIntent(context: Context, input: Array<String>): Intent =
        super.createIntent(context, input).apply {
            addFlags(
                Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION
            )
            // Start inside ExternalStorage's Download directory instead of the virtual Downloads
            // (msf:) root, which refuses persistable URI grants on Android 12+ and breaks save-space.
            putExtra("android.content.extra.SHOW_ADVANCED", true)
            if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
                putExtra(
                    android.provider.DocumentsContract.EXTRA_INITIAL_URI,
                    android.provider.DocumentsContract.buildDocumentUri(
                        "com.android.externalstorage.documents",
                        "primary:Download"
                    )
                )
            }
        }
}

@Composable
fun rememberRomZipLauncher(vm: AppViewModel): () -> Unit {
    val context = LocalContext.current
    var chooseMode by remember { mutableStateOf(false) }
    var lowStorage by rememberSaveable { mutableStateOf(false) }
    val launcher = rememberLauncherForActivityResult(
        OpenPersistableDocuments()
    ) { uris ->
        if (uris.isNotEmpty()) vm.importRomZips(uris, lowStorage)
    }
    fun pick(low: Boolean) {
        lowStorage = low
        chooseMode = false
        runCatching {
            launcher.launch(
                arrayOf(
                    "application/zip",
                    "application/x-zip-compressed",
                    "application/x-7z-compressed",
                    "application/octet-stream"
                )
            )
        }.onFailure { toast(context, R.string.file_picker_missing) }
    }
    if (chooseMode) {
        val saveFocus = remember { FocusRequester() }
        val padUse = LocalPadUse.current
        val freeLabel = remember(chooseMode) {
            val bytes = runCatching { android.os.StatFs(context.filesDir.path).availableBytes }.getOrDefault(0L)
            android.text.format.Formatter.formatShortFileSize(context, bytes)
        }
        AlertDialog(
            onDismissRequest = { chooseMode = false },
            title = {
                com.retrobit.app.ui.screens.BindPhonePadDialog { chooseMode = false }
                if (padUse) RequestFocusOnWindowFocus(saveFocus)
                Text(stringResource(R.string.archive_mode_title))
            },
            text = { Text(stringResource(R.string.archive_mode_description)) },
            confirmButton = {
                TextButton(
                    onClick = { pick(true) },
                    modifier = Modifier
                        .focusRequester(saveFocus)
                        .then(if (padUse) Modifier.focusProperties { canFocus = true } else Modifier)
                        .tvFocus(RoundedCornerShape(10.dp))
                ) { Text(stringResource(R.string.archive_mode_recommended, freeLabel)) }
            },
            dismissButton = {
                TextButton(
                    onClick = { pick(false) },
                    modifier = Modifier
                        .then(if (padUse) Modifier.focusProperties { canFocus = true } else Modifier)
                        .tvFocus(RoundedCornerShape(10.dp))
                ) { Text(stringResource(R.string.archive_mode_import)) }
            }
        )
    }
    return { chooseMode = true }
}

@Composable
fun RomZipImportCard(
    onPick: () -> Unit,
    importing: Boolean = false,
    modifier: Modifier = Modifier,
    buttonModifier: Modifier = Modifier,
    guideDownFocus: FocusRequester? = null
) {
    var guideOpen by remember { mutableStateOf(false) }
    val padUse = LocalPadUse.current
    val pickInteraction = remember { MutableInteractionSource() }
    val pickFocused by pickInteraction.collectIsFocusedAsState()
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.32f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    ) {
        Column(Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    Icons.Rounded.FileDownload,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(Modifier.size(8.dp))
                Text(
                    stringResource(R.string.zip_guide_title),
                    style = MaterialTheme.typography.titleSmall
                )
            }
            Spacer(Modifier.height(6.dp))
            Text(
                stringResource(R.string.zip_guide_summary),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(10.dp))
            OutlinedButton(
                onClick = onPick,
                enabled = !importing,
                interactionSource = pickInteraction,
                border = BorderStroke(
                    if (pickFocused) 2.dp else 1.dp,
                    if (pickFocused) MaterialTheme.colorScheme.secondary
                    else MaterialTheme.colorScheme.outline
                ),
                modifier = buttonModifier
                    .fillMaxWidth()
                    .height(46.dp)
                    .then(if (padUse) Modifier.focusProperties { canFocus = true } else Modifier)
                    .tvFocus(RoundedCornerShape(12.dp)),
                shape = RoundedCornerShape(12.dp)
            ) {
                Icon(Icons.Rounded.FileDownload, null, Modifier.size(17.dp))
                Spacer(Modifier.size(7.dp))
                Text(stringResource(R.string.zip_import_button))
            }
            Spacer(Modifier.height(4.dp))
            TextButton(
                onClick = { guideOpen = true },
                modifier = Modifier
                    .fillMaxWidth()
                    .then(if (padUse) Modifier.focusProperties {
                        canFocus = true
                        if (guideDownFocus != null) down = guideDownFocus
                    } else Modifier)
                    .tvFocus(RoundedCornerShape(10.dp)),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp)
            ) {
                Text(
                    stringResource(R.string.zip_guide_open),
                    style = MaterialTheme.typography.labelMedium,
                    modifier = Modifier.weight(1f)
                )
                Icon(Icons.Rounded.ChevronRight, null, Modifier.size(18.dp))
            }
        }
    }
    if (guideOpen) {
        val closeFocus = remember { FocusRequester() }
        AlertDialog(
            onDismissRequest = { guideOpen = false },
            title = {
                com.retrobit.app.ui.screens.BindPhonePadDialog { guideOpen = false }
                if (padUse) RequestFocusOnWindowFocus(closeFocus)
                Text(stringResource(R.string.zip_guide_title))
            },
            text = {
                Box(Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState())) {
                    Column {
                        RomZipSteps()
                        Spacer(Modifier.height(14.dp))
                        Text(
                            stringResource(R.string.zip_guide_formats_title),
                            style = MaterialTheme.typography.titleSmall
                        )
                        Spacer(Modifier.height(6.dp))
                        RomZipFormats()
                        Spacer(Modifier.height(10.dp))
                        Text(
                            stringResource(R.string.zip_guide_limits),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(Modifier.height(8.dp))
                        Text(
                            stringResource(R.string.zip_guide_note),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = { guideOpen = false },
                    modifier = Modifier
                        .focusRequester(closeFocus)
                        .then(if (padUse) Modifier.focusProperties { canFocus = true } else Modifier)
                        .tvFocus(RoundedCornerShape(10.dp))
                ) {
                    Text(stringResource(R.string.zip_guide_close))
                }
            }
        )
    }
}

@Composable
private fun RomZipSteps() {
    Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
        listOf(
            R.string.zip_guide_step1,
            R.string.zip_guide_step2,
            R.string.zip_guide_step3,
            R.string.zip_guide_step4,
            R.string.zip_guide_step5
        ).forEach { step ->
            Text(
                stringResource(step),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

/** Formats are read from the console catalog so the guide can never drift from import support. */
@Composable
private fun RomZipFormats() {
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        ConsoleCatalog.consoles.chunked(2).forEach { pair ->
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                pair.forEach { console ->
                    Row(Modifier.weight(1f)) {
                        Text(
                            console.shortName,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            modifier = Modifier.width(52.dp)
                        )
                        Text(
                            console.extensions.joinToString(" ") { ".$it" },
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                if (pair.size == 1) Spacer(Modifier.weight(1f))
            }
        }
    }
}

private val TURKISH_DIACRITICS = setOf('İ', 'ı', 'Ş', 'ş', 'Ğ', 'ğ', 'Ö', 'ö', 'Ü', 'ü', 'Ç', 'ç')

internal fun hasTurkishDiacritics(text: String): Boolean = text.any { it in TURKISH_DIACRITICS }

/** Press Start 2P mangles Turkish dotted/dotless letters; fall back to system sans when present. */
fun pixelFontSafe(text: String, fallback: FontFamily = FontFamily.Default): FontFamily =
    if (hasTurkishDiacritics(text)) fallback else PixelFont
