package com.retrobit.app.ui.screens
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.focusable
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.FlowRowScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import com.retrobit.app.ui.components.deviceLayout
import android.app.Activity
import android.hardware.input.InputManager
import android.view.InputDevice
import android.view.KeyEvent
import android.widget.Toast
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Collections
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.KeyboardArrowUp
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Smartphone
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material.icons.rounded.Star
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton as MaterialTextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.retrobit.app.AppViewModel
import com.retrobit.app.BuildConfig
import com.retrobit.app.R
import com.retrobit.app.data.ConsoleCatalog
import com.retrobit.app.data.ConsoleInfo
import com.retrobit.app.data.CorruptSettingsBackup
import com.retrobit.app.data.DeviceClass
import com.retrobit.app.data.SaveBackup
import com.retrobit.app.data.SettingsData
import com.retrobit.app.ui.player.ScreenSize
import com.retrobit.app.ui.screens.openPhonepad
import com.retrobit.app.ui.components.BackdropImage
import com.retrobit.app.ui.components.ConsoleGlyph
import com.retrobit.app.ui.components.ConsoleIcon
import com.retrobit.app.ui.components.ConsoleWordmark
import com.retrobit.app.ui.components.consoleBackdropName
import com.retrobit.app.ui.components.consoleBackdropOptions
import com.retrobit.app.ui.components.sectionSwipe
import com.retrobit.app.ui.components.LocalIsTv
import com.retrobit.app.data.UiEffect
import com.retrobit.app.ui.components.LocalConstrained
import com.retrobit.app.ui.components.LocalReducedMotion
import com.retrobit.app.ui.components.LocalRetroTheme
import com.retrobit.app.ui.components.LocalThemeReveal
import com.retrobit.app.ui.components.LocalUiSounds
import com.retrobit.app.ui.components.OrionCookie9
import com.retrobit.app.ui.components.OrionMorphBadge
import com.retrobit.app.ui.components.OrionPill
import com.retrobit.app.ui.components.RetroInk
import com.retrobit.app.ui.components.UiSound
import com.retrobit.app.ui.components.trackCenter
import com.retrobit.app.ui.theme.ORION_PALETTES
import com.retrobit.app.ui.theme.OrionPalette
import com.retrobit.app.ui.theme.isLightSurface
import com.retrobit.app.ui.components.consoleStyle
import com.retrobit.app.ui.components.crtOverlay
import com.retrobit.app.ui.components.lcdOverlay
import com.retrobit.app.ui.components.onAccent
import com.retrobit.app.ui.components.pixelFontSafe
import com.retrobit.app.ui.theme.TechFont
import java.text.NumberFormat
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import com.retrobit.app.ui.components.RomZipImportCard
import com.retrobit.app.ui.components.ScreenHeader
import com.retrobit.app.ui.components.consoleColor
import com.retrobit.app.ui.components.idleMotionAllowed
import com.retrobit.app.ui.components.directFileAccessAvailable
import com.retrobit.app.ui.components.formatBytes
import com.retrobit.app.ui.components.rememberImportLauncher
import com.retrobit.app.ui.components.rememberRomZipLauncher
import com.retrobit.app.ui.components.rememberStorageAccessRequester
import com.retrobit.app.ui.components.toast
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.graphics.Shape
import com.retrobit.app.ui.components.LocalPadUse
import com.retrobit.app.ui.components.GamepadInput
import com.retrobit.app.ui.components.GamepadKeyGuard
import androidx.compose.ui.input.key.onPreviewKeyEvent

// Section headers take the colour of the system the player was last in, so Settings feels
// like part of that console's world instead of a generic Material sheet.
private val LocalSectionAccent = compositionLocalOf<Color?> { null }
private val ffAudioOptions = listOf(
    SettingsData.FF_AUDIO_KEEP_PITCH to R.string.ff_audio_keep_pitch,
    SettingsData.FF_AUDIO_CLASSIC to R.string.ff_audio_classic,
    SettingsData.FF_AUDIO_MUTE to R.string.ff_audio_mute
)

private data class SettingsTab(val icon: ImageVector, @StringRes val labelRes: Int)

/** A pad can focus settings in touch input mode, without changing the phone/tablet layout. */
@Composable
private fun Modifier.settingsFocus(
    shape: Shape = RoundedCornerShape(12.dp),
    color: Color = MaterialTheme.colorScheme.primary,
    enabled: Boolean = true
): Modifier {
    val padUse = LocalPadUse.current
    var focused by remember { mutableStateOf(false) }
    return this
        .then(if (padUse) Modifier.focusProperties { canFocus = enabled } else Modifier)
        .onFocusChanged { focused = it.isFocused }
        .then(if (focused) Modifier.border(2.dp, color, shape) else Modifier)
}

/** Keep even the small dialog/link buttons in the pad focus chain. */
@Composable
private fun TextButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    contentPadding: PaddingValues = ButtonDefaults.TextButtonContentPadding,
    content: @Composable RowScope.() -> Unit
) {
    MaterialTextButton(
        onClick = onClick,
        modifier = modifier.settingsFocus(enabled = enabled),
        enabled = enabled,
        contentPadding = contentPadding,
        content = content
    )
}

// A lazy item may not be attached yet when Settings regains focus.
private suspend fun focusWhenReady(requester: () -> FocusRequester?, hasFocus: () -> Boolean): Boolean {
    repeat(90) {
        if (hasFocus()) return true
        withFrameNanos { }
        requester()?.let { runCatching { it.requestFocus() } }
    }
    return hasFocus()
}

/** A settings tab pill: Orion expressive pill with soothing tonal surface and tactile audio. */
@Composable
private fun SettingsTabChip(
    icon: ImageVector,
    label: String,
    selected: Boolean,
    accent: Color?,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val cs = MaterialTheme.colorScheme
    val sounds = LocalUiSounds.current
    val tint = accent ?: cs.primary
    val shape = OrionPill
    val activeBg = if (accent != null) tint else cs.primaryContainer
    val activeInk = if (accent != null) onAccent(tint) else cs.onPrimaryContainer
    val ink = if (selected) activeInk else cs.onSurfaceVariant
    val isSelected = selected
    Row(
        modifier
            .settingsFocus(shape, if (selected) Color.White else tint)
            .clip(shape)
            .background(if (selected) activeBg else cs.surfaceContainerHigh)
            .border(
                1.dp,
                if (selected) tint.copy(alpha = 0.7f) else cs.outlineVariant.copy(alpha = 0.55f),
                shape
            )
            // Without merging, the label stays its own clickable=false node in the a11y tree.
            .semantics(mergeDescendants = true) {
                role = Role.Tab
                this.selected = isSelected
            }
            .selectable(selected = selected, role = Role.Tab) {
                sounds.play(UiSound.TabSwitch)
                onClick()
            }
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(icon, contentDescription = null, tint = ink, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(7.dp))
        Text(
            label,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = if (selected) activeInk else cs.onSurface,
            maxLines = 1
        )
    }
}

@Composable
private fun corruptSettingLabel(id: String): String = stringResource(
    when (id) {
        "gamepad_games" -> R.string.corrupt_setting_gamepad_games
        "gamepad_consoles" -> R.string.corrupt_setting_gamepad_consoles
        "game_display" -> R.string.corrupt_setting_game_display
        "custom_covers" -> R.string.corrupt_setting_custom_covers
        "console_order" -> R.string.corrupt_setting_console_order
        "touch_presets" -> R.string.corrupt_setting_touch_presets
        else -> R.string.corrupt_settings_title
    }
)

@Composable
fun SettingsScreen(
    vm: AppViewModel,
    isTr: Boolean,
    onBack: () -> Unit,
    onStats: () -> Unit,
    onSupporters: () -> Unit,
    onShowcase: () -> Unit,
    onCoverManager: () -> Unit,
    onCustomCatalog: () -> Unit,
    onTouchStudio: () -> Unit,
    onSelectRomFolder: (() -> Unit)?,
    onHelp: () -> Unit = {}
) {
    val library by vm.library.collectAsStateWithLifecycle()
    val lastConsole = remember(library) {
        library.filter { it.lastPlayedAt > 0 }.maxByOrNull { it.lastPlayedAt }?.consoleId
    }
    val accent = if (LocalRetroTheme.current) consoleStyle(ConsoleCatalog.get(lastConsole)).accent else null
    CompositionLocalProvider(LocalSectionAccent provides accent) {
        SettingsContent(vm, isTr, onBack, onStats, onSupporters, onShowcase, onCoverManager,
            onCustomCatalog, onTouchStudio, onSelectRomFolder, onHelp)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ConnectedControllerSettings(settings: SettingsData, vm: AppViewModel, onRemapDefaults: () -> Unit) {
    val context = LocalContext.current
    val manager = remember(context) { context.getSystemService(InputManager::class.java) }
    var devices by remember { mutableStateOf<List<InputDevice>>(emptyList()) }
    DisposableEffect(manager) {
        fun refresh() {
            devices = manager.inputDeviceIds.toList().mapNotNull(manager::getInputDevice)
                .filter(com.retrobit.app.ui.player.ControllerPorts::isPad)
                .sortedWith(compareBy({ if (it.controllerNumber > 0) it.controllerNumber else Int.MAX_VALUE }, { it.id }))
        }
        val listener = object : InputManager.InputDeviceListener {
            override fun onInputDeviceAdded(deviceId: Int) = refresh()
            override fun onInputDeviceChanged(deviceId: Int) = refresh()
            override fun onInputDeviceRemoved(deviceId: Int) = refresh()
        }
        refresh()
        manager.registerInputDeviceListener(listener, null)
        onDispose { manager.unregisterInputDeviceListener(listener) }
    }
    val seats = remember(devices, settings.gamepadDevicePlayers) {
        val ports = com.retrobit.app.ui.player.ControllerPorts()
        ports.seed(devices, settings.gamepadDevicePlayers.mapValues { it.value - 1 })
        devices.associate { it.id to (ports.seatFor(it.id) ?: 0) }
    }
    var selectedDeviceId by rememberSaveable { mutableStateOf<Int?>(null) }
    val selectedDevice = devices.firstOrNull { it.id == selectedDeviceId }
        ?: devices.firstOrNull { seats[it.id] == 0 }
        ?: devices.firstOrNull()
    LaunchedEffect(selectedDevice?.id) {
        selectedDeviceId = selectedDevice?.id
    }
    SettingLabel(stringResource(R.string.settings_connected_controllers))
    val wifiSeats = PhonePadLan.peerSeats.filterValues { it }.keys.sorted()
    wifiSeats.forEach { seat ->
        Text(
            stringResource(R.string.pad_lan_connected_seat, seat + 1),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
    if (selectedDevice == null) {
        if (wifiSeats.isEmpty()) {
            Text(
                stringResource(R.string.settings_no_controllers),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    } else {
        ChipFlowRow(Modifier.fillMaxWidth()) {
            devices.forEach { device ->
                ChoiceChip(
                    label = stringResource(R.string.settings_controller_player, (seats[device.id] ?: 0) + 1, device.name),
                    selected = device.id == selectedDevice.id,
                    onClick = { selectedDeviceId = device.id }
                )
            }
        }
        val device = selectedDevice
        val fixedSeat = settings.gamepadDevicePlayers[device.descriptor]
        Spacer(Modifier.height(10.dp))
        SettingLabel(stringResource(R.string.settings_controller_assignment))
        ChipFlowRow(Modifier.fillMaxWidth()) {
            ChoiceChip(
                label = stringResource(R.string.settings_controller_assignment_automatic),
                selected = fixedSeat == null,
                onClick = { vm.setGamepadDevicePlayer(device.descriptor, null) }
            )
            for (seat in 1..4) {
                ChoiceChip(
                    label = stringResource(R.string.settings_controller_player_seat, seat),
                    selected = fixedSeat == seat,
                    onClick = { vm.setGamepadDevicePlayer(device.descriptor, seat) }
                )
            }
        }
    }
    Spacer(Modifier.height(14.dp))
    SettingLabel(stringResource(R.string.settings_gamepad_remap))
    Text(
        stringResource(R.string.settings_gamepad_remap_desc),
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = 4.dp)
    )
    Spacer(Modifier.height(8.dp))
    Button(
        onClick = onRemapDefaults,
        modifier = Modifier.settingsFocus(RoundedCornerShape(12.dp)),
        shape = RoundedCornerShape(12.dp),
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 9.dp)
    ) {
        Icon(Icons.Rounded.SportsEsports, null, Modifier.size(16.dp))
        Spacer(Modifier.width(6.dp))
        Text(stringResource(R.string.settings_gamepad_remap), style = MaterialTheme.typography.labelMedium)
    }
    Spacer(Modifier.height(14.dp))
    SettingLabel(stringResource(R.string.settings_gamepad_deadzone))
    ChipFlowRow {
        listOf(0.0f to "0%", 0.08f to "8%", 0.12f to "12%", 0.18f to "18%", 0.25f to "25%").forEach { (dz, lbl) ->
            ChoiceChip(
                label = lbl,
                selected = kotlin.math.abs(settings.gamepadDeadzone - dz) < 0.015f,
                onClick = { vm.setGamepadDeadzone(dz) }
            )
        }
    }
    Spacer(Modifier.height(10.dp))
    SettingLabel(stringResource(R.string.settings_gamepad_curve))
    ChipFlowRow {
        listOf(
            com.retrobit.app.ui.components.AnalogTuning.CURVE_LINEAR to R.string.gamepad_curve_linear,
            com.retrobit.app.ui.components.AnalogTuning.CURVE_SMOOTH to R.string.gamepad_curve_smooth,
            com.retrobit.app.ui.components.AnalogTuning.CURVE_SHARP to R.string.gamepad_curve_sharp
        ).forEach { (id, lbl) ->
            ChoiceChip(
                label = stringResource(lbl),
                selected = settings.gamepadAnalogCurve == id,
                onClick = { vm.setGamepadAnalogCurve(id) }
            )
        }
    }
    Spacer(Modifier.height(10.dp))
    SettingSwitchRow(
        title = stringResource(R.string.settings_gamepad_rumble),
        description = stringResource(R.string.settings_gamepad_rumble_desc),
        checked = settings.gamepadRumbleEnabled,
        onCheckedChange = { vm.setGamepadRumble(it, settings.gamepadRumbleStrength) }
    )
    if (settings.gamepadRumbleEnabled) {
        Spacer(Modifier.height(6.dp))
        ChipFlowRow {
            listOf(0.5f to "50%", 0.75f to "75%", 1.0f to "100%").forEach { (st, lbl) ->
                ChoiceChip(
                    label = lbl,
                    selected = kotlin.math.abs(settings.gamepadRumbleStrength - st) < 0.05f,
                    onClick = { vm.setGamepadRumble(true, st) }
                )
            }
        }
    }
    Spacer(Modifier.height(10.dp))
    SettingLabel(stringResource(R.string.settings_gamepad_turbo))
    ChipFlowRow {
        listOf(
            android.view.KeyEvent.KEYCODE_BUTTON_A to "A",
            android.view.KeyEvent.KEYCODE_BUTTON_B to "B",
            android.view.KeyEvent.KEYCODE_BUTTON_X to "X",
            android.view.KeyEvent.KEYCODE_BUTTON_Y to "Y"
        ).forEach { (code, lbl) ->
            val enabled = code in settings.gamepadTurboKeys
            ChoiceChip(
                label = "⚡ $lbl",
                selected = enabled,
                onClick = {
                    val next = if (enabled) settings.gamepadTurboKeys - code else settings.gamepadTurboKeys + code
                    vm.setGamepadTurbo(settings.gamepadTurboRateHz, next)
                }
            )
        }
        listOf(5, 10, 15, 20).forEach { hz ->
            ChoiceChip(
                label = "${hz}Hz",
                selected = settings.gamepadTurboRateHz == hz,
                onClick = { vm.setGamepadTurbo(hz, settings.gamepadTurboKeys) }
            )
        }
    }
    Spacer(Modifier.height(10.dp))
    SettingSwitchRow(
        title = stringResource(R.string.settings_gamepad_invert_y),
        description = "",
        checked = settings.gamepadInvertRightY,
        onCheckedChange = {
            vm.setGamepadAxisInvert(settings.gamepadInvertLeftX, settings.gamepadInvertLeftY, settings.gamepadInvertRightX, it)
        }
    )
    Spacer(Modifier.height(8.dp))
    SettingSwitchRow(
        title = stringResource(R.string.settings_gamepad_pause_disconnect),
        description = "",
        checked = settings.gamepadPauseOnDisconnect,
        onCheckedChange = vm::setGamepadPauseOnDisconnect
    )
    Spacer(Modifier.height(8.dp))
    SettingSwitchRow(
        title = stringResource(R.string.settings_keyboard_player),
        description = stringResource(R.string.settings_keyboard_player_desc),
        checked = settings.keyboardPlayerEnabled,
        onCheckedChange = vm::setKeyboardPlayerEnabled
    )
    Spacer(Modifier.height(10.dp))
    SettingLabel(stringResource(R.string.settings_gamepad_console_presets))
    ChipFlowRow {
        val ps1Preset = settings.gamepadConsolePresets["ps1"] ?: com.retrobit.app.ui.components.GamepadProfiles.PRESET_PS1_DIGITAL
        ChoiceChip(
            label = "PS1: " + if (ps1Preset == com.retrobit.app.ui.components.GamepadProfiles.PRESET_PS1_DIGITAL) "Digital" else "DualShock",
            selected = true,
            onClick = {
                val next = if (ps1Preset == com.retrobit.app.ui.components.GamepadProfiles.PRESET_PS1_DIGITAL)
                    com.retrobit.app.ui.components.GamepadProfiles.PRESET_PS1_DUALSHOCK
                else com.retrobit.app.ui.components.GamepadProfiles.PRESET_PS1_DIGITAL
                vm.setGamepadConsolePreset("ps1", next)
            }
        )
        val pspPreset = settings.gamepadConsolePresets["psp"] ?: com.retrobit.app.ui.components.GamepadProfiles.PRESET_DEFAULT
        val pspLabel = when (pspPreset) {
            com.retrobit.app.ui.components.GamepadProfiles.PRESET_PSP_RSTICK_DPAD -> "PSP R→D-Pad"
            com.retrobit.app.ui.components.GamepadProfiles.PRESET_PSP_RSTICK_FACE -> "PSP R→Face"
            else -> "PSP: Normal"
        }
        ChoiceChip(
            label = pspLabel,
            selected = pspPreset != com.retrobit.app.ui.components.GamepadProfiles.PRESET_DEFAULT,
            onClick = {
                val next = when (pspPreset) {
                    com.retrobit.app.ui.components.GamepadProfiles.PRESET_DEFAULT -> com.retrobit.app.ui.components.GamepadProfiles.PRESET_PSP_RSTICK_DPAD
                    com.retrobit.app.ui.components.GamepadProfiles.PRESET_PSP_RSTICK_DPAD -> com.retrobit.app.ui.components.GamepadProfiles.PRESET_PSP_RSTICK_FACE
                    else -> com.retrobit.app.ui.components.GamepadProfiles.PRESET_DEFAULT
                }
                vm.setGamepadConsolePreset("psp", next)
            }
        )
    }
}

@Composable
private fun PhonepadSettingsSection(context: android.content.Context, settings: SettingsData) {
    SettingsSection(title = stringResource(R.string.pad_title)) {
        SettingsActionRow(
            icon = Icons.Rounded.Smartphone,
            label = stringResource(R.string.pad_title),
            description = stringResource(R.string.settings_phonepad_summary),
            locked = false,
            onClick = { context.openPhonepad(settings.layoutMode) }
        )
    }
}

@Composable
private fun GamepadSettingsSection(
    context: android.content.Context,
    settings: SettingsData,
    vm: AppViewModel,
    onRemapDefaults: () -> Unit
) {
    SettingsSection(title = stringResource(R.string.settings_gamepad)) {
        // Tester & calibration sits right at the top of the Gamepad section.
        SettingsActionRow(
            icon = Icons.Rounded.SportsEsports,
            label = stringResource(R.string.settings_controller_calibration),
            description = stringResource(R.string.settings_controller_calibration_desc),
            locked = false,
            onClick = { context.startActivity(android.content.Intent(context, GamepadTestActivity::class.java)) }
        )
        Spacer(Modifier.height(14.dp))
        ConnectedControllerSettings(settings, vm, onRemapDefaults = onRemapDefaults)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun TouchControlsSettingsSection(
    settings: SettingsData,
    vm: AppViewModel,
    studioFocus: FocusRequester,
    onStudioFocused: (Boolean) -> Unit,
    onTouchStudio: () -> Unit,
    onLockedClick: () -> Unit
) {
    val unlocked = settings.supporterUnlocked
    SettingsSection(title = stringResource(R.string.settings_touch_controls)) {
        // Studio first: it is the entry point to this whole section, and on TV it must be the
        // first stop of the focus search instead of a row below every size slider.
        val studioShape = RoundedCornerShape(14.dp)
        val studioInk = MaterialTheme.colorScheme.onPrimaryContainer
        Row(
            Modifier
                .fillMaxWidth()
                .clip(studioShape)
                .background(
                    Brush.linearGradient(
                        listOf(
                            MaterialTheme.colorScheme.primaryContainer,
                            MaterialTheme.colorScheme.secondaryContainer
                        )
                    )
                )
                .border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.32f), studioShape)
                .settingsFocus(studioShape)
                .semantics(mergeDescendants = true) { role = Role.Button }
                .clickable(onClick = onTouchStudio)
                .focusRequester(studioFocus)
                .onFocusChanged { onStudioFocused(it.isFocused) }
                .padding(horizontal = 13.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                Modifier
                    .size(38.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.Rounded.Palette,
                    null,
                    Modifier.size(21.dp),
                    tint = if (unlocked) studioInk else studioInk.copy(alpha = 0.6f)
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    stringResource(R.string.touch_studio_title),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = studioInk
                )
                Text(
                    stringResource(R.string.touch_studio_desc),
                    style = MaterialTheme.typography.labelSmall,
                    color = studioInk.copy(alpha = 0.78f)
                )
            }
            Icon(
                Icons.Rounded.ChevronRight,
                null,
                Modifier.size(22.dp),
                tint = studioInk.copy(alpha = 0.7f)
            )
        }
        Spacer(Modifier.height(14.dp))
        SettingLabel(stringResource(R.string.settings_touch_size))
        ChipFlowRow {
            listOf(
                SettingsData.TOUCH_SIZE_SMALL to R.string.touch_size_small,
                SettingsData.TOUCH_SIZE_MEDIUM to R.string.touch_size_medium,
                SettingsData.TOUCH_SIZE_LARGE to R.string.touch_size_large,
                SettingsData.TOUCH_SIZE_XLARGE to R.string.touch_size_xlarge
            ).forEach { (id, label) ->
                ChoiceChip(
                    label = stringResource(label),
                    selected = settings.touchSize == id,
                    onClick = { vm.setTouchSize(id) }
                )
            }
        }
        Spacer(Modifier.height(14.dp))
        SettingLabel(stringResource(R.string.settings_touch_opacity))
        ChipFlowRow {
            listOf(
                SettingsData.TOUCH_OPACITY_LOW to R.string.touch_opacity_low,
                SettingsData.TOUCH_OPACITY_MEDIUM to R.string.touch_opacity_medium,
                SettingsData.TOUCH_OPACITY_HIGH to R.string.touch_opacity_high
            ).forEach { (id, label) ->
                ChoiceChip(
                    label = stringResource(label),
                    selected = settings.touchOpacity == id,
                    onClick = { vm.setTouchOpacity(id) }
                )
            }
        }
        Spacer(Modifier.height(14.dp))
        SettingLabel(stringResource(R.string.settings_touch_sensitivity))
        ChipFlowRow {
            listOf(
                SettingsData.TOUCH_SENS_NORMAL to R.string.touch_sens_normal,
                SettingsData.TOUCH_SENS_HIGH to R.string.touch_sens_high,
                SettingsData.TOUCH_SENS_MAX to R.string.touch_sens_max
            ).forEach { (id, label) ->
                ChoiceChip(
                    label = stringResource(label),
                    selected = settings.touchSensitivity == id,
                    onClick = { vm.setTouchSensitivity(id) }
                )
            }
        }
        Text(
            stringResource(R.string.settings_touch_sensitivity_desc),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 6.dp)
        )
        Spacer(Modifier.height(14.dp))
        SettingLabel(stringResource(R.string.settings_portrait_fill))
        Text(
            stringResource(R.string.settings_portrait_fill_desc),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(bottom = 7.dp)
        )
        ChipFlowRow {
            listOf(
                SettingsData.FILL_GRADIENT to R.string.settings_portrait_fill_gradient,
                SettingsData.FILL_BLUR to R.string.settings_portrait_fill_blur,
                SettingsData.FILL_BLACK to R.string.settings_portrait_fill_black
            ).forEach { (id, label) ->
                ChoiceChip(
                    label = stringResource(label),
                    selected = settings.portraitFill == id,
                    onClick = { vm.setPortraitFill(id) }
                )
            }
        }
        Spacer(Modifier.height(14.dp))
        SettingSwitchRow(
            title = stringResource(R.string.settings_touch_haptics),
            description = "",
            checked = settings.touchHaptics,
            onCheckedChange = vm::setTouchHaptics
        )
        if (settings.touchHaptics) {
            Spacer(Modifier.height(10.dp))
            SettingSwitchRow(
                title = stringResource(R.string.settings_touch_haptics_release),
                description = stringResource(R.string.settings_touch_haptics_release_desc),
                checked = settings.touchHapticsRelease,
                onCheckedChange = vm::setTouchHapticsRelease
            )
        }
        Spacer(Modifier.height(10.dp))
        SettingLabel(stringResource(R.string.settings_touch_skin))
        ChipFlowRow {
            val activeSkin = if (unlocked) settings.touchTheme else SettingsData.TOUCH_THEME_MINIMAL
            listOf(
                SettingsData.TOUCH_THEME_MINIMAL to R.string.touch_skin_minimal,
                SettingsData.TOUCH_THEME_CONSOLE to R.string.touch_skin_console,
                SettingsData.TOUCH_THEME_CONSOLE2 to R.string.touch_skin_console2,
                SettingsData.TOUCH_THEME_ARCADE to R.string.touch_skin_arcade,
                SettingsData.TOUCH_THEME_NEON to R.string.touch_skin_neon,
                SettingsData.TOUCH_THEME_MATTE to R.string.touch_skin_matte
            ).forEach { (skinId, labelRes) ->
                val locked = skinId != SettingsData.TOUCH_THEME_MINIMAL && !unlocked
                ChoiceChip(
                    label = stringResource(labelRes),
                    selected = activeSkin == skinId,
                    enabled = !locked,
                    locked = locked,
                    onLockedClick = onLockedClick,
                    onClick = { vm.setTouchTheme(skinId) }
                )
            }
        }
        Spacer(Modifier.height(10.dp))
        SettingSwitchRow(
            title = stringResource(R.string.settings_touch_floating_dpad),
            description = stringResource(R.string.settings_touch_floating_dpad_desc),
            checked = settings.touchFloatingDpad,
            onCheckedChange = vm::setTouchFloatingDpad
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SettingsContent(
    vm: AppViewModel,
    isTr: Boolean,
    onBack: () -> Unit,
    onStats: () -> Unit,
    onSupporters: () -> Unit,
    onShowcase: () -> Unit,
    onCoverManager: () -> Unit,
    onCustomCatalog: () -> Unit,
    onTouchStudio: () -> Unit,
    onSelectRomFolder: (() -> Unit)?,
    onHelp: () -> Unit
) {
    val settings by vm.settings.collectAsStateWithLifecycle()
    val supporterPrice by vm.supporterPrice.collectAsStateWithLifecycle()
    val supporterPending by vm.supporterPending.collectAsStateWithLifecycle()
    val storageUsage by vm.storageUsage.collectAsStateWithLifecycle()
    val corruptSettings by vm.corruptSettings.collectAsStateWithLifecycle()
    val migrationWarning by vm.migrationWarning.collectAsStateWithLifecycle()
    val emulators by vm.emulators.collectAsStateWithLifecycle()
    val library by vm.library.collectAsStateWithLifecycle()
    val covers by vm.coverUrls.collectAsStateWithLifecycle()
    val consoleCounts = remember(library) { library.groupingBy { it.consoleId }.eachCount() }
    val sortableConsoles = remember(library, settings.consoleSort, settings.consoleCustomOrder, isTr) {
        val visible = ConsoleCatalog.consoles
        ConsoleCatalog.sortSystems(
            visible,
            settings.consoleSort,
            settings.consoleCustomOrder,
            consoleCounts,
            isTr
        )
    }
    fun moveConsole(id: String, delta: Int) {
        val ids = sortableConsoles.map { it.id }.toMutableList()
        val from = ids.indexOf(id)
        val to = from + delta
        if (from < 0 || to !in ids.indices) return
        ids[from] = ids[to].also { ids[to] = ids[from] }
        vm.setConsoleSort(SettingsData.CONSOLE_SORT_CUSTOM)
        vm.setConsoleCustomOrder(ids)
    }
    val installedCores by vm.installedCores.collectAsStateWithLifecycle()
    val legacyCoresBytes by vm.legacyCoresBytes.collectAsStateWithLifecycle()
    val checklist by vm.biosChecklist.collectAsStateWithLifecycle()
    val biosFiles by vm.biosFiles.collectAsStateWithLifecycle()
    val firmware by vm.neoFirmware.collectAsStateWithLifecycle()
    LaunchedEffect(Unit) {
        vm.refreshBiosFiles()
        vm.refreshEmulators()
    }
    val importing by vm.importing.collectAsStateWithLifecycle()
    val compacting by vm.compactingStorage.collectAsStateWithLifecycle()
    val uriHandler = LocalUriHandler.current
    val context = LocalContext.current
    val isTv = LocalIsTv.current
    val padNavigation = isTv || LocalPadUse.current
    val focusManager = LocalFocusManager.current
    val buyFocus = remember { FocusRequester() }
    var showPremiumPreview by remember { mutableStateOf(false) }
    var previewHighlight by remember { mutableStateOf<String?>(null) }
    fun showLockedHint() {
        previewHighlight = null
        showPremiumPreview = true
    }
    /** A firmware choice whose archive is missing explains itself instead of swallowing the tap. */
    fun showBiosImportToast() {
        Toast.makeText(context, R.string.bios_import_required_toast, Toast.LENGTH_SHORT).show()
    }
    val pickFiles = rememberImportLauncher(vm)
    val pickZip = rememberRomZipLauncher(vm)
    var confirmClear by remember { mutableStateOf(false) }
    var cleanupSelection by remember { mutableStateOf<String?>(null) }
    val catalogSyncing by vm.syncingCatalog.collectAsStateWithLifecycle()
    val savingCloudId by vm.savingCloudGameId.collectAsStateWithLifecycle()
    val cleanupReady = !importing && !catalogSyncing && savingCloudId == null
    var confirmClearCovers by remember { mutableStateOf(false) }
    var confirmCleanUnusedRoms by remember { mutableStateOf(false) }
    var viewingCorrupt by remember { mutableStateOf<CorruptSettingsBackup?>(null) }
    var confirmDeleteCorrupt by remember { mutableStateOf<CorruptSettingsBackup?>(null) }
    var confirmRemoveCores by remember { mutableStateOf(false) }
    var showRestoreDialog by remember { mutableStateOf(false) }
    var pendingRestore by remember { mutableStateOf<SaveBackup?>(null) }
    var showGamepadRemapDialog by remember { mutableStateOf(false) }
    var showNameDialog by remember { mutableStateOf(false) }
    val directAccess = directFileAccessAvailable()
    val backupWithAccess = rememberStorageAccessRequester { vm.backupSaves() }
    val backupAction: () -> Unit = if (directAccess) backupWithAccess else ({ vm.backupSaves() })
    val pickBackupFile = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        uri?.let {
            showRestoreDialog = false
            pendingRestore = vm.saveBackupManager.backupFromUri(it)
        }
    }
    val openBackupPicker: () -> Unit = {
        runCatching {
            pickBackupFile.launch(
                arrayOf(
                    "application/zip",
                    "application/x-zip-compressed",
                    "application/octet-stream"
                )
            )
        }.onFailure { toast(context, R.string.file_picker_missing) }
    }
    val pickBiosFiles = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNotEmpty()) vm.importBiosFiles(uris)
    }
    val openBiosPicker: () -> Unit = {
        runCatching { pickBiosFiles.launch(arrayOf("*/*")) }
            .onFailure { toast(context, R.string.file_picker_missing) }
    }
    val tabs = remember {
        listOf(
            SettingsTab(Icons.Rounded.Favorite, R.string.settings_tab_supporter),
            SettingsTab(Icons.Rounded.VideoLibrary, R.string.library),
            SettingsTab(Icons.Rounded.Palette, R.string.settings_appearance),
            SettingsTab(Icons.Rounded.PlayArrow, R.string.player),
            SettingsTab(Icons.Rounded.SportsEsports, R.string.settings_tab_gamepad),
            SettingsTab(Icons.Rounded.Save, R.string.settings_tab_storage),
            SettingsTab(Icons.Rounded.Info, R.string.about)
        )
    }
    var selectedTab by rememberSaveable { mutableIntStateOf(vm.lastSettingsTab) }
    var focusedTab by remember { mutableIntStateOf(-1) }
    val tabFocus = remember { androidx.compose.runtime.mutableStateMapOf<Int, FocusRequester>() }
    val tabListState = rememberLazyListState(initialFirstVisibleItemIndex = selectedTab)
    val listState = rememberLazyListState()
    var restoreStudioFocus by rememberSaveable { mutableStateOf(false) }
    val studioFocus = remember { FocusRequester() }
    var studioFocused by remember { mutableStateOf(false) }
    val lifecycleState by LocalLifecycleOwner.current.lifecycle.currentStateFlow
        .collectAsStateWithLifecycle(minActiveState = Lifecycle.State.CREATED)
    LaunchedEffect(selectedTab) {
        vm.lastSettingsTab = selectedTab
        if (focusedTab >= 0 && focusedTab != selectedTab) {
            focusManager.clearFocus(force = true)
        }
        tabListState.scrollToItem(selectedTab)
        if (!restoreStudioFocus) listState.scrollToItem(0)
        if (tabs[selectedTab].labelRes == R.string.settings_tab_storage) {
            vm.refreshStorage()
            vm.refreshCorruptSettings()
        }
    }
    val animateTabChange = !LocalConstrained.current && settings.animates(UiEffect.NAVIGATION)
    val tabMotion = remember { Animatable(1f) }
    LaunchedEffect(selectedTab, animateTabChange) {
        if (animateTabChange) {
            tabMotion.snapTo(0f)
            tabMotion.animateTo(1f, tween(180, easing = FastOutSlowInEasing))
        }
    }
    var entryFocusRequested by remember(padNavigation) { mutableStateOf(false) }
    val windowFocused = LocalWindowInfo.current.isWindowFocused
    LaunchedEffect(padNavigation, windowFocused, lifecycleState) {
        if (!padNavigation || !windowFocused || lifecycleState != Lifecycle.State.RESUMED) return@LaunchedEffect
        if (restoreStudioFocus) {
            val restored = focusWhenReady({ studioFocus }) { studioFocused }
            restoreStudioFocus = false
            entryFocusRequested = restored
        }
        if (entryFocusRequested) return@LaunchedEffect
        val target = selectedTab
        listState.scrollToItem(0)
        tabListState.scrollToItem(target)
        entryFocusRequested = focusWhenReady({ tabFocus[target].takeIf { selectedTab == target } }) {
            focusedTab == target
        }
    }
    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize().sectionSwipe(!isTv, selectedTab) { step ->
            selectedTab = (selectedTab + step).coerceIn(tabs.indices)
        }.then(
            if (animateTabChange) Modifier.graphicsLayer {
                alpha = 0.78f + 0.22f * tabMotion.value
            } else Modifier
        ),
        contentPadding = PaddingValues(bottom = 36.dp)
    ) {
        item {
            // The header's only focusable is Back: right/down must land on the tab row, not in content.
            Box(
                Modifier.onPreviewKeyEvent { event ->
                    val native = event.nativeKeyEvent
                    val toTabs = padNavigation && native.action == KeyEvent.ACTION_DOWN &&
                        native.keyCode in setOf(KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.KEYCODE_DPAD_DOWN)
                    if (!toTabs) return@onPreviewKeyEvent false
                    val target = tabFocus[selectedTab] ?: return@onPreviewKeyEvent false
                    runCatching { tabListState.requestScrollToItem(selectedTab); target.requestFocus() }
                    true
                }
            ) {
                ScreenHeader(
                    title = stringResource(R.string.settings),
                    onBack = onBack
                )
            }
        }
        item {
            LazyRow(
                state = tabListState,
                modifier = Modifier.fillMaxWidth(),
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(tabs.size, key = { tabs[it].labelRes }, contentType = { "settingsTab" }) { index ->
                    val requester = remember(index) { FocusRequester() }
                    DisposableEffect(index) {
                        tabFocus[index] = requester
                        onDispose { tabFocus.remove(index) }
                    }
                    SettingsTabChip(
                        icon = tabs[index].icon,
                        label = stringResource(tabs[index].labelRes),
                        selected = index == selectedTab,
                        accent = if (index == 0) SupporterRose else LocalSectionAccent.current,
                        modifier = Modifier
                            .focusRequester(requester)
                            .onFocusChanged { st ->
                                if (st.isFocused) {
                                    selectedTab = index
                                    focusedTab = index
                                } else if (focusedTab == index) {
                                    focusedTab = -1
                                }
                            },
                        onClick = { selectedTab = index }
                    )
                }
            }
        }
        if (selectedTab == 0) {
            item {
                SupporterPitchSection(
                    vm = vm,
                    settings = settings,
                    supporterPrice = supporterPrice,
                    supporterPending = supporterPending,
                    buyFocus = buyFocus,
                    onPreview = { showPremiumPreview = true },
                )
            }
            item {
                SupporterInterfaceSection(
                    vm = vm,
                    settings = settings,
                    onPreview = { showPremiumPreview = true },
                    onLockedClick = ::showLockedHint
                )
            }
            item {
                SupporterLooksSection(
                    vm = vm,
                    settings = settings,
                    onLockedClick = ::showLockedHint
                )
            }
            item {
                SupporterBackdropsSection(
                    vm = vm,
                    settings = settings,
                    onLockedClick = ::showLockedHint
                )
            }
            item {
                SupporterEffectsSection(
                    vm = vm,
                    settings = settings,
                    onLockedClick = ::showLockedHint
                )
            }
            item {
                SupporterMoreSection(
                    settings = settings,
                    onLockedClick = ::showLockedHint,
                    onStats = onStats,
                    onShowcase = onShowcase,
                    onSupporters = onSupporters,
                    onName = { showNameDialog = true }
                )
            }
        }
        if (selectedTab == 1) item {
            LaunchedEffect(library.size) { vm.hydrateKnownCovers() }
            val missingCoversCount = remember(library, settings, covers) {
                library.count { vm.isMissingCover(it, settings, covers) }
            }
            SettingsSection(title = stringResource(R.string.library)) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f))
                        .settingsFocus(RoundedCornerShape(12.dp))
                        .clickable(onClick = onCustomCatalog)
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Rounded.Public, null, Modifier.size(20.dp))
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            stringResource(R.string.catalog_sources),
                            style = MaterialTheme.typography.titleSmall
                        )
                        Text(
                            stringResource(R.string.catalog_sources_desc),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    Icon(
                        Icons.Rounded.OpenInNew,
                        null,
                        Modifier.size(16.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Spacer(Modifier.height(8.dp))
                Row(
                    Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.4f))
                        .settingsFocus(RoundedCornerShape(12.dp))
                        .clickable(onClick = onCoverManager)
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Rounded.Collections, null, Modifier.size(20.dp))
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            stringResource(R.string.cover_manager_title),
                            style = MaterialTheme.typography.titleSmall
                        )
                        Text(
                            listOfNotNull(stringResource(R.string.cover_manager_desc), coverScanLabel(vm)).joinToString(" · "),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (missingCoversCount > 0) {
                        Spacer(Modifier.width(8.dp))
                        Surface(
                            shape = RoundedCornerShape(50),
                            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.16f),
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.45f))
                        ) {
                            Text(
                                stringResource(R.string.cover_manager_missing_count, missingCoversCount),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp)
                            )
                        }
                    }
                }
                Spacer(Modifier.height(12.dp))
                RomZipImportCard(onPick = pickZip, importing = importing)
                Spacer(Modifier.height(10.dp))
                OutlinedButton(
                    onClick = pickFiles,
                    enabled = !importing,
                    modifier = Modifier.fillMaxWidth().settingsFocus(RoundedCornerShape(12.dp), enabled = !importing),
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 9.dp)
                ) {
                    Icon(Icons.Rounded.FileDownload, null, Modifier.size(15.dp))
                    Spacer(Modifier.width(5.dp))
                    Text(stringResource(R.string.import_files), style = MaterialTheme.typography.labelMedium)
                }
                if (!isTv && onSelectRomFolder != null) {
                    Spacer(Modifier.height(8.dp))
                    OutlinedButton(
                        onClick = onSelectRomFolder,
                        enabled = !importing,
                        modifier = Modifier.fillMaxWidth().settingsFocus(RoundedCornerShape(12.dp), enabled = !importing),
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 9.dp)
                    ) {
                        Text(stringResource(R.string.import_rom_folder), style = MaterialTheme.typography.labelMedium)
                    }
                }
                if (migrationWarning) {
                    Spacer(Modifier.height(12.dp))
                    Text(
                        stringResource(R.string.library_migration_title),
                        style = MaterialTheme.typography.titleSmall
                    )
                    Text(
                        stringResource(R.string.library_migration_desc),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                    TextButton(
                        onClick = vm::retryMigration,
                        contentPadding = PaddingValues(horizontal = 0.dp)
                    ) {
                        Icon(Icons.Rounded.Refresh, null, Modifier.size(16.dp))
                        Spacer(Modifier.width(5.dp))
                        Text(stringResource(R.string.library_migration_retry))
                    }
                }
            }
        }
        if (selectedTab == 2) item {
            SettingsSection(title = stringResource(R.string.console_sort_title)) {
                ChipFlowRow {
                    ChoiceChip(
                        label = stringResource(R.string.console_sort_count),
                        selected = settings.consoleSort == SettingsData.CONSOLE_SORT_COUNT,
                        onClick = { vm.setConsoleSort(SettingsData.CONSOLE_SORT_COUNT) }
                    )
                    ChoiceChip(
                        label = stringResource(R.string.console_sort_year),
                        selected = settings.consoleSort == SettingsData.CONSOLE_SORT_YEAR,
                        onClick = { vm.setConsoleSort(SettingsData.CONSOLE_SORT_YEAR) }
                    )
                    ChoiceChip(
                        label = stringResource(R.string.console_sort_name),
                        selected = settings.consoleSort == SettingsData.CONSOLE_SORT_NAME,
                        onClick = { vm.setConsoleSort(SettingsData.CONSOLE_SORT_NAME) }
                    )
                    ChoiceChip(
                        label = stringResource(R.string.console_sort_custom),
                        selected = settings.consoleSort == SettingsData.CONSOLE_SORT_CUSTOM,
                        onClick = { vm.setConsoleSort(SettingsData.CONSOLE_SORT_CUSTOM) }
                    )
                }
                if (settings.consoleSort == SettingsData.CONSOLE_SORT_CUSTOM) {
                    Spacer(Modifier.height(10.dp))
                    sortableConsoles.forEachIndexed { i, console ->
                        Row(
                            Modifier.fillMaxWidth().padding(vertical = 1.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                console.localizedName(isTr),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                (consoleCounts[console.id] ?: 0).toString(),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(end = 8.dp)
                            )
                            IconButton(
                                onClick = { moveConsole(console.id, -1) },
                                enabled = i > 0,
                                modifier = Modifier.settingsFocus(CircleShape, enabled = i > 0)
                            ) {
                                Icon(
                                    Icons.Rounded.KeyboardArrowUp,
                                    contentDescription = stringResource(R.string.console_move_up),
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                            IconButton(
                                onClick = { moveConsole(console.id, 1) },
                                enabled = i < sortableConsoles.lastIndex,
                                modifier = Modifier.settingsFocus(CircleShape, enabled = i < sortableConsoles.lastIndex)
                            ) {
                                Icon(
                                    Icons.Rounded.KeyboardArrowDown,
                                    contentDescription = stringResource(R.string.console_move_down),
                                    modifier = Modifier.size(20.dp)
                                )
                            }
                        }
                    }
                    TextButton(onClick = { vm.setConsoleCustomOrder(emptyList()) }) {
                        Text(stringResource(R.string.console_order_reset))
                    }
                }
                Spacer(Modifier.height(14.dp))
                SettingSwitchRow(
                    title = stringResource(R.string.hide_empty_consoles),
                    description = "",
                    checked = settings.hideEmptyConsoles,
                    onCheckedChange = { vm.setHideEmptyConsoles(it) }
                )
                Spacer(Modifier.height(10.dp))
                SettingSwitchRow(
                    title = stringResource(R.string.show_game_corner),
                    description = "",
                    checked = settings.showGameCorner,
                    onCheckedChange = { vm.setShowGameCorner(it) }
                )
            }
        }
        if (selectedTab == 2) item {
            SettingsSection(title = stringResource(R.string.settings_appearance)) {
                SettingSwitchRow(
                    title = stringResource(R.string.ui_sounds_title),
                    description = "",
                    checked = settings.uiSounds,
                    onCheckedChange = { vm.setUiSounds(it) }
                )
                Spacer(Modifier.height(14.dp))
                SettingLabel(stringResource(R.string.language))
                ChipFlowRow {
                    ChoiceChip(
                        label = stringResource(R.string.language_system),
                        selected = settings.language == SettingsData.LANGUAGE_SYSTEM,
                        onClick = { vm.setLanguage(SettingsData.LANGUAGE_SYSTEM) }
                    )
                    ChoiceChip(
                        label = stringResource(R.string.language_en),
                        selected = settings.language == SettingsData.LANGUAGE_EN,
                        onClick = { vm.setLanguage(SettingsData.LANGUAGE_EN) }
                    )
                    ChoiceChip(
                        label = stringResource(R.string.language_tr),
                        selected = settings.language == SettingsData.LANGUAGE_TR,
                        onClick = { vm.setLanguage(SettingsData.LANGUAGE_TR) }
                    )
                    ChoiceChip(
                        label = stringResource(R.string.language_es),
                        selected = settings.language == SettingsData.LANGUAGE_ES,
                        onClick = { vm.setLanguage(SettingsData.LANGUAGE_ES) }
                    )
                    ChoiceChip(
                        label = stringResource(R.string.language_pt_br),
                        selected = settings.language == SettingsData.LANGUAGE_PT_BR,
                        onClick = { vm.setLanguage(SettingsData.LANGUAGE_PT_BR) }
                    )
                    ChoiceChip(
                        label = stringResource(R.string.language_de),
                        selected = settings.language == SettingsData.LANGUAGE_DE,
                        onClick = { vm.setLanguage(SettingsData.LANGUAGE_DE) }
                    )
                    ChoiceChip(
                        label = stringResource(R.string.language_fr),
                        selected = settings.language == SettingsData.LANGUAGE_FR,
                        onClick = { vm.setLanguage(SettingsData.LANGUAGE_FR) }
                    )
                    ChoiceChip(
                        label = stringResource(R.string.language_ja),
                        selected = settings.language == SettingsData.LANGUAGE_JA,
                        onClick = { vm.setLanguage(SettingsData.LANGUAGE_JA) }
                    )
                    ChoiceChip(
                        label = stringResource(R.string.language_it),
                        selected = settings.language == SettingsData.LANGUAGE_IT,
                        onClick = { vm.setLanguage(SettingsData.LANGUAGE_IT) }
                    )
                }
                Spacer(Modifier.height(12.dp))
                SettingLabel(stringResource(R.string.theme))
                val themeReveal = LocalThemeReveal.current
                val sounds = LocalUiSounds.current
                ChipFlowRow {
                    listOf(
                        SettingsData.THEME_SYSTEM to R.string.theme_system,
                        SettingsData.THEME_DUSK to R.string.theme_dusk,
                        SettingsData.THEME_DARK to R.string.theme_dark,
                        SettingsData.THEME_LIGHT to R.string.theme_light
                    ).forEach { (id, labelRes) ->
                        val center = remember { mutableStateOf(androidx.compose.ui.geometry.Offset.Zero) }
                        ChoiceChip(
                            label = stringResource(labelRes),
                            selected = settings.effectiveTheme == id,
                            modifier = Modifier.trackCenter(center),
                            onClick = {
                                sounds.play(UiSound.ThemeSwitch)
                                if (themeReveal != null) {
                                    themeReveal.run(center.value) { vm.setTheme(id) }
                                } else {
                                    vm.setTheme(id)
                                }
                            }
                        )
                    }
                }
                Spacer(Modifier.height(12.dp))
                SettingLabel(stringResource(R.string.layout_mode))
                ChipFlowRow {
                    val autoLayout = com.retrobit.app.ui.components.rememberDeviceLayout()
                    ChoiceChip(
                        label = stringResource(R.string.layout_auto) + " · " + stringResource(when (autoLayout) {
                            SettingsData.LAYOUT_TV -> R.string.layout_tv
                            SettingsData.LAYOUT_TABLET -> R.string.layout_tablet
                            else -> R.string.layout_phone
                        }),
                        selected = settings.layoutMode == SettingsData.LAYOUT_AUTO,
                        onClick = { vm.setLayoutMode(SettingsData.LAYOUT_AUTO) }
                    )
                    ChoiceChip(
                        label = stringResource(R.string.layout_phone),
                        selected = settings.layoutMode == SettingsData.LAYOUT_PHONE,
                        onClick = { vm.setLayoutMode(SettingsData.LAYOUT_PHONE) }
                    )
                    ChoiceChip(
                        label = stringResource(R.string.layout_tablet),
                        selected = settings.layoutMode == SettingsData.LAYOUT_TABLET,
                        onClick = { vm.setLayoutMode(SettingsData.LAYOUT_TABLET) }
                    )
                    ChoiceChip(
                        label = stringResource(R.string.layout_tv),
                        selected = settings.layoutMode == SettingsData.LAYOUT_TV,
                        onClick = { vm.setLayoutMode(SettingsData.LAYOUT_TV) }
                    )
                }
                Text(
                    stringResource(R.string.layout_mode_desc),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 8.dp)
                )
            }
        }

        if (selectedTab == 3) item {
            SettingsSection(title = stringResource(R.string.player)) {
                ChipFlowRow {
                    ChoiceChip(
                        label = stringResource(R.string.player_mode_internal),
                        selected = settings.playerMode == SettingsData.PLAYER_INTERNAL,
                        onClick = { vm.setPlayerMode(SettingsData.PLAYER_INTERNAL) }
                    )
                    ChoiceChip(
                        label = stringResource(R.string.player_mode_external),
                        selected = settings.playerMode == SettingsData.PLAYER_EXTERNAL,
                        onClick = { vm.setPlayerMode(SettingsData.PLAYER_EXTERNAL) }
                    )
                }
                Text(
                    stringResource(R.string.player_mode_desc),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 6.dp)
                )
                if (settings.playerMode == SettingsData.PLAYER_INTERNAL) {
                    Spacer(Modifier.height(14.dp))
                    SettingLabel(stringResource(R.string.settings_startup_title))
                    ChipFlowRow {
                        ChoiceChip(
                            label = stringResource(R.string.settings_startup_resume),
                            selected = settings.startupBehavior == SettingsData.STARTUP_RESUME,
                            onClick = { vm.setStartupBehavior(SettingsData.STARTUP_RESUME) }
                        )
                        ChoiceChip(
                            label = stringResource(R.string.settings_startup_fresh),
                            selected = settings.startupBehavior == SettingsData.STARTUP_FRESH,
                            onClick = { vm.setStartupBehavior(SettingsData.STARTUP_FRESH) }
                        )
                        ChoiceChip(
                            label = stringResource(R.string.settings_startup_ask),
                            selected = settings.startupBehavior == SettingsData.STARTUP_ASK,
                            onClick = { vm.setStartupBehavior(SettingsData.STARTUP_ASK) }
                        )
                    }
                    Text(
                        stringResource(R.string.settings_startup_desc),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 6.dp)
                    )
                    Spacer(Modifier.height(14.dp))
                    SettingSwitchRow(
                        title = stringResource(R.string.settings_auto_save_title),
                        description = stringResource(R.string.settings_auto_save_desc),
                        checked = settings.autoSaveState,
                        onCheckedChange = { vm.setAutoSaveState(it) }
                    )
                    Spacer(Modifier.height(14.dp))
                    SettingLabel(stringResource(R.string.settings_shader))
                    ChipFlowRow {
                        listOf(
                            SettingsData.SHADER_AUTO to R.string.player_shader_auto,
                            SettingsData.SHADER_DEFAULT to R.string.player_shader_default,
                            SettingsData.SHADER_CRT to R.string.player_shader_crt,
                            SettingsData.SHADER_LCD to R.string.player_shader_lcd,
                            SettingsData.SHADER_SHARP to R.string.player_shader_sharp
                        ).forEach { (shader, label) ->
                            ChoiceChip(
                                label = stringResource(label),
                                selected = settings.defaultShader == shader,
                                onClick = { vm.setDefaultShader(shader) }
                            )
                        }
                    }
                    Spacer(Modifier.height(14.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            stringResource(R.string.builtin_cores),
                            style = MaterialTheme.typography.titleSmall,
                            modifier = Modifier.weight(1f)
                        )
                        if (legacyCoresBytes > 0L) {
                            TextButton(
                                onClick = { confirmRemoveCores = true },
                                contentPadding = PaddingValues(horizontal = 6.dp)
                            ) {
                                Icon(Icons.Rounded.Delete, null, Modifier.size(15.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(
                                    stringResource(R.string.remove_cores) + " (" + formatBytes(legacyCoresBytes) + ")",
                                    style = MaterialTheme.typography.labelSmall
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(7.dp))
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        vm.builtinCores.forEach { core ->
                            val ready = installedCores.contains(core.consoleId)
                            val console = ConsoleCatalog.get(core.consoleId)
                            Surface(
                                shape = RoundedCornerShape(50),
                                color = MaterialTheme.colorScheme.surface,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
                            ) {
                                Row(
                                    Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(
                                        Modifier
                                            .size(6.dp)
                                            .clip(CircleShape)
                                            .background(
                                                if (ready) consoleColor(console)
                                                else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                                            )
                                    )
                                    Text(
                                        "  ${console?.shortName ?: core.consoleId} · ${core.displayName}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = if (ready) MaterialTheme.colorScheme.onSurface
                                        else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                    Spacer(Modifier.height(14.dp))
                    val biosTitle = stringResource(R.string.settings_neogeo_bios_mode)
                    val lockedBiosHint = stringResource(R.string.bios_lock_hint)
                    /** Firmware archive directory keyed by the stored preference value. */
                    val firmwareMode = mapOf(
                        SettingsData.NEOGEO_BIOS_AES to "aes",
                        SettingsData.NEOGEO_BIOS_MVS to "mvs"
                    )
                    // A stored mode whose archive went missing cannot run, so Auto is what is in effect.
                    val storedNeoGeoReady =
                        firmwareMode[settings.neogeoBiosMode]?.let { it in firmware.ready } ?: true
                    val effectiveNeoGeoMode =
                        if (storedNeoGeoReady) settings.neogeoBiosMode else SettingsData.NEOGEO_BIOS_AUTO
                    SettingLabel(biosTitle)
                    ChipFlowRow {
                        listOf(
                            SettingsData.NEOGEO_BIOS_AUTO to R.string.neogeo_bios_auto,
                            SettingsData.NEOGEO_BIOS_AES to R.string.neogeo_bios_aes,
                            SettingsData.NEOGEO_BIOS_MVS to R.string.neogeo_bios_mvs,
                        ).forEach { (mode, label) ->
                            val modeName = stringResource(label)
                            // A mode without its BIOS archive would only fail at boot, so it stays visible
                            // but locked, and confirming it says what is missing instead of doing nothing.
                            val ready = firmwareMode[mode]?.let { it in firmware.ready } ?: true
                            ChoiceChip(
                                label = modeName,
                                selected = effectiveNeoGeoMode == mode,
                                locked = !ready,
                                lockedHint = lockedBiosHint,
                                onLockedClick = ::showBiosImportToast,
                                modifier = Modifier.semantics {
                                    contentDescription = if (ready) "$biosTitle · $modeName"
                                    else "$biosTitle · $modeName · $lockedBiosHint"
                                },
                                onClick = { vm.setNeoGeoBiosMode(mode) }
                            )
                        }
                    }
                    Text(
                        stringResource(R.string.settings_neogeo_bios_mode_desc) +
                            if (firmware.ready.size == 2) "" else " $lockedBiosHint",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 6.dp)
                    )
                    Spacer(Modifier.height(14.dp))
                    val ps1Title = stringResource(R.string.settings_ps1_bios_mode)
                    val ps1BiosInstalled = checklist.any { it.consoleId == "ps1" && it.installed }
                    // Without a real BIOS, PCSX-ReARMed runs HLE anyway, so HLE is what is in effect and
                    // stays selectable; the real-BIOS choice reads as locked rather than silently dead.
                    val effectivePs1Mode =
                        if (ps1BiosInstalled) settings.ps1BiosMode else SettingsData.PS1_BIOS_HLE
                    SettingLabel(ps1Title)
                    ChipFlowRow {
                        listOf(
                            SettingsData.PS1_BIOS_AUTO to R.string.neogeo_bios_auto,
                            SettingsData.PS1_BIOS_HLE to R.string.ps1_bios_hle
                        ).forEach { (mode, label) ->
                            val modeName = stringResource(label)
                            val ready = mode != SettingsData.PS1_BIOS_AUTO || ps1BiosInstalled
                            ChoiceChip(
                                label = modeName,
                                selected = effectivePs1Mode == mode,
                                locked = !ready,
                                lockedHint = lockedBiosHint,
                                onLockedClick = ::showBiosImportToast,
                                modifier = Modifier.semantics {
                                    contentDescription = if (ready) "$ps1Title · $modeName"
                                    else "$ps1Title · $modeName · $lockedBiosHint"
                                },
                                onClick = { vm.setPs1BiosMode(mode) }
                            )
                        }
                    }
                    Text(
                        stringResource(R.string.settings_ps1_bios_mode_desc) +
                            if (ps1BiosInstalled) "" else " $lockedBiosHint",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 6.dp)
                    )
                    Spacer(Modifier.height(14.dp))
                    SettingSwitchRow(
                        title = stringResource(R.string.settings_confirm_exit_title),
                        description = stringResource(R.string.settings_confirm_exit_desc),
                        checked = settings.confirmExit,
                        onCheckedChange = { vm.setConfirmExit(it) }
                    )
                    Spacer(Modifier.height(10.dp))
                    SettingSwitchRow(
                        title = stringResource(R.string.settings_smooth_sound_title),
                        description = stringResource(R.string.settings_smooth_sound_desc),
                        checked = settings.smoothSound,
                        onCheckedChange = { vm.setSmoothSound(it) }
                    )
                    Spacer(Modifier.height(12.dp))
                    SettingLabel(stringResource(R.string.settings_viewport_align_title))
                    ChipFlowRow {
                        listOf(
                            SettingsData.VIEWPORT_TOP to R.string.viewport_align_top,
                            SettingsData.VIEWPORT_CENTER to R.string.viewport_align_center,
                            SettingsData.VIEWPORT_BOTTOM to R.string.viewport_align_bottom
                        ).forEach { (align, labelRes) ->
                            ChoiceChip(
                                label = stringResource(labelRes),
                                selected = settings.viewportAlignment == align,
                                onClick = { vm.setViewportAlignment(align) }
                            )
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    SettingLabel(stringResource(R.string.settings_screen_size_title))
                    ChipFlowRow {
                        ScreenSize.ALL_VALUES.forEach { size ->
                            ChoiceChip(
                                label = stringResource(ScreenSize.labelRes(size)),
                                selected = settings.screenSize == size,
                                onClick = { vm.setScreenSize(size) }
                            )
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    SettingLabel(stringResource(R.string.player_ff_audio_title))
                    ChipFlowRow {
                        ffAudioOptions.forEach { (mode, labelRes) ->
                            ChoiceChip(
                                label = stringResource(labelRes),
                                selected = settings.ffAudioMode == mode,
                                onClick = { vm.setFfAudioMode(mode) }
                            )
                        }
                    }
                    Spacer(Modifier.height(14.dp))
                    SettingLabel(stringResource(R.string.bios_files_title))
                    Spacer(Modifier.height(4.dp))
                    Text(
                        stringResource(R.string.bios_copied_note),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(6.dp))
                    OutlinedButton(
                        onClick = openBiosPicker,
                        modifier = Modifier.settingsFocus(RoundedCornerShape(12.dp)),
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 9.dp)
                    ) {
                        Icon(Icons.Rounded.FileDownload, null, Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.bios_import_button), style = MaterialTheme.typography.labelMedium)
                    }
                    Spacer(Modifier.height(8.dp))
                    if (biosFiles.isEmpty()) {
                        Text(
                            stringResource(R.string.bios_files_none),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    } else {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterVertically)
                        ) {
                            biosFiles.forEach { fileName ->
                                ChoiceChip(
                                    label = "$fileName ×",
                                    selected = true,
                                    onClick = { vm.deleteBiosFile(fileName) }
                                )
                            }
                        }
                    }
                    val archiveCards = firmware.modes.map { mode ->
                        val archive = if (mode == "aes") firmware.aes else firmware.mvs
                        val missing = firmware.missing(mode)
                        BiosCard(
                            system = mode.uppercase(java.util.Locale.ROOT),
                            file = if (mode == "aes") "aes.zip" else "neogeo.zip",
                            installed = missing.isEmpty(),
                            entries = archive.entries.size,
                            bytes = archive.bytes,
                            missing = missing
                        )
                    }
                    val fileCards = checklist.mapNotNull { bios ->
                        val system = when {
                            bios.fileName == "neocd.zip" -> "Neo Geo CD"
                            bios.fileName == "neocdz.zip" -> "Neo Geo CDZ"
                            bios.consoleId == "ps1" -> "PS1"
                            else -> null
                        }
                        system?.let {
                            BiosCard(it, bios.fileName, bios.installed, 0, 0L, emptyList())
                        }
                    }
                    Spacer(Modifier.height(12.dp))
                    Text(
                        stringResource(R.string.bios_status_list_title),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(bottom = 6.dp)
                    )
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(archiveCards + fileCards) { card ->
                            BiosStatusCard(card)
                        }
                    }
                } else {
                    Spacer(Modifier.height(14.dp))
                    SettingLabel(stringResource(R.string.default_emulator))
                    EmulatorRow(
                        label = stringResource(R.string.auto_detect),
                        detail = stringResource(R.string.emulator_chooser_hint),
                        selected = settings.defaultEmulator.isBlank(),
                        onClick = { vm.setDefaultEmulator("") }
                    )
                    emulators.forEach { emulator ->
                        EmulatorRow(
                            label = emulator.label,
                            detail = emulator.packageName,
                            selected = settings.defaultEmulator == emulator.packageName,
                            onClick = { vm.setDefaultEmulator(emulator.packageName) }
                        )
                    }
                    if (emulators.isEmpty()) {
                        Text(
                            stringResource(R.string.no_emulator_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 6.dp)
                        )
                    }
                    TextButton(
                        onClick = {
                            if (emulators.isEmpty()) {
                                runCatching {
                                    uriHandler.openUri(
                                        "https://play.google.com/store/apps/details?id=com.retroarch"
                                    )
                                }.onFailure { toast(context, R.string.file_picker_missing) }
                            } else {
                                vm.refreshEmulators()
                            }
                        },
                        contentPadding = PaddingValues(horizontal = 0.dp)
                    ) {
                        if (emulators.isEmpty()) {
                            Icon(Icons.Rounded.OpenInNew, null, Modifier.size(16.dp))
                            Spacer(Modifier.width(5.dp))
                            Text(stringResource(R.string.install_retroarch))
                        } else {
                            Text(stringResource(R.string.refresh))
                        }
                    }
                    if (DeviceClass.isConstrained(context)) {
                        Spacer(Modifier.height(14.dp))
                        SettingLabel(stringResource(R.string.low_end_emulators_title))
                        Text(
                            stringResource(R.string.low_end_emulators_desc),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 4.dp)
                        )
                        if (emulators.none { it.packageName.startsWith("org.ppsspp.ppsspp") }) {
                            TextButton(
                                onClick = {
                                    runCatching {
                                        uriHandler.openUri("https://play.google.com/store/apps/details?id=org.ppsspp.ppsspp")
                                    }.onFailure { toast(context, R.string.file_picker_missing) }
                                },
                                contentPadding = PaddingValues(horizontal = 0.dp)
                            ) {
                                Icon(Icons.Rounded.OpenInNew, null, Modifier.size(16.dp))
                                Spacer(Modifier.width(5.dp))
                                Text(stringResource(R.string.get_ppsspp))
                            }
                        }
                    }
                }
            }
        }

        if (selectedTab == 4) {
            val phoneFirst = context.deviceLayout(settings.layoutMode) == SettingsData.LAYOUT_PHONE
            if (phoneFirst) {
                item {
                    TouchControlsSettingsSection(
                        settings = settings,
                        vm = vm,
                        studioFocus = studioFocus,
                        onStudioFocused = { studioFocused = it },
                        onTouchStudio = {
                            restoreStudioFocus = padNavigation
                            onTouchStudio()
                        },
                        onLockedClick = ::showLockedHint
                    )
                }
            }
            if (!importing) {
                item { PhonepadSettingsSection(context = context, settings = settings) }
            }
            item {
                GamepadSettingsSection(
                    context = context,
                    settings = settings,
                    vm = vm,
                    onRemapDefaults = { showGamepadRemapDialog = true }
                )
            }
            if (!phoneFirst) {
                item {
                    TouchControlsSettingsSection(
                        settings = settings,
                        vm = vm,
                        studioFocus = studioFocus,
                        onStudioFocused = { studioFocused = it },
                        onTouchStudio = {
                            restoreStudioFocus = padNavigation
                            onTouchStudio()
                        },
                        onLockedClick = ::showLockedHint
                    )
                }
            }
        }

        if (selectedTab == 5) item {
            SettingsSection(title = stringResource(R.string.settings_storage_backup)) {
                Text(
                    stringResource(R.string.storage_total, formatBytes(storageUsage.totalBytes)),
                    style = MaterialTheme.typography.bodyMedium
                )
                Spacer(Modifier.height(8.dp))
                Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    StorageLine(stringResource(R.string.storage_cores), storageUsage.coresBytes)
                    StorageLine(stringResource(R.string.storage_saves), storageUsage.savesBytes)
                    StorageLine(stringResource(R.string.storage_covers), storageUsage.coversBytes)
                    StorageLine(stringResource(R.string.storage_roms), storageUsage.romsBytes)
                }
                Text(
                    "${library.size} ${stringResource(R.string.stats_games)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 8.dp)
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    TextButton(
                        onClick = { confirmClearCovers = true },
                        enabled = storageUsage.coversBytes > 0L,
                        contentPadding = PaddingValues(horizontal = 0.dp)
                    ) {
                        Icon(Icons.Rounded.Image, null, Modifier.size(16.dp))
                        Spacer(Modifier.width(5.dp))
                        Text(stringResource(R.string.storage_clear_covers))
                    }
                    TextButton(
                        onClick = { confirmClear = true },
                        contentPadding = PaddingValues(horizontal = 14.dp)
                    ) {
                        Icon(Icons.Rounded.Delete, null, Modifier.size(16.dp))
                        Spacer(Modifier.width(5.dp))
                        Text(stringResource(R.string.clear_library))
                    }
                    TextButton(
                        onClick = { cleanupSelection = "" },
                        enabled = cleanupReady && (settings.customCatalogSources.isNotEmpty() || library.any { it.isCloudRom })
                    ) { Text(stringResource(R.string.storage_remove_online_catalog)) }
                    TextButton(
                        onClick = { cleanupSelection = "*" },
                        enabled = cleanupReady && library.isNotEmpty()
                    ) { Text(stringResource(R.string.storage_remove_by_console)) }
                    TextButton(
                        onClick = { confirmCleanUnusedRoms = true },
                        enabled = storageUsage.romsBytes > 0L,
                        contentPadding = PaddingValues(horizontal = 14.dp)
                    ) {
                        Icon(Icons.Rounded.Delete, null, Modifier.size(16.dp))
                        Spacer(Modifier.width(5.dp))
                        Text(stringResource(R.string.storage_clean_unused_roms))
                    }
                }
                Box(
                    Modifier
                        .fillMaxWidth()
                        .padding(vertical = 12.dp)
                        .height(1.dp)
                        .background(MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                )
                val compactBusy = compacting || importing
                Text(
                    stringResource(R.string.storage_compact_title),
                    style = MaterialTheme.typography.titleSmall
                )
                Text(
                    stringResource(R.string.storage_compact_desc),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp)
                )
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = { vm.compactLibraryStorage() },
                        enabled = !compactBusy,
                        modifier = Modifier.settingsFocus(RoundedCornerShape(12.dp), enabled = !compactBusy),
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 9.dp)
                    ) {
                        if (compacting) {
                            CircularProgressIndicator(
                                Modifier.size(14.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onPrimary
                            )
                        } else {
                            Icon(Icons.Rounded.Save, null, Modifier.size(16.dp))
                        }
                        Spacer(Modifier.width(6.dp))
                        Text(
                            stringResource(
                                if (compacting) R.string.storage_compact_running
                                else R.string.storage_compact_action
                            ),
                            style = MaterialTheme.typography.labelMedium
                        )
                    }
                    OutlinedButton(
                        onClick = { vm.clearRomCache() },
                        enabled = !compactBusy,
                        modifier = Modifier.settingsFocus(RoundedCornerShape(12.dp), enabled = !compactBusy),
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 9.dp)
                    ) {
                        Icon(Icons.Rounded.Delete, null, Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(
                            stringResource(R.string.storage_clear_rom_cache),
                            style = MaterialTheme.typography.labelMedium
                        )
                    }
                }
                Box(
                    Modifier
                        .fillMaxWidth()
                        .padding(vertical = 12.dp)
                        .height(1.dp)
                        .background(MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                )
                Text(
                    stringResource(R.string.backup_saves_desc),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(bottom = 12.dp)
                )
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = backupAction,
                        modifier = Modifier.settingsFocus(RoundedCornerShape(12.dp)),
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 9.dp)
                    ) {
                        Icon(Icons.Rounded.Save, null, Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.backup_saves), style = MaterialTheme.typography.labelMedium)
                    }
                    OutlinedButton(
                        onClick = {
                            vm.refreshSaveBackups()
                            showRestoreDialog = true
                        },
                        modifier = Modifier.settingsFocus(RoundedCornerShape(12.dp)),
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 9.dp)
                    ) {
                        Icon(Icons.Rounded.Download, null, Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(R.string.restore_saves), style = MaterialTheme.typography.labelMedium)
                    }
                }
                if (corruptSettings.isNotEmpty()) {
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .padding(vertical = 12.dp)
                            .height(1.dp)
                            .background(MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                    )
                    Text(
                        stringResource(R.string.corrupt_settings_title),
                        style = MaterialTheme.typography.titleSmall
                    )
                    Text(
                        stringResource(R.string.corrupt_settings_desc),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                    corruptSettings.forEach { backup ->
                        Column(Modifier.padding(top = 8.dp)) {
                            Text(
                                corruptSettingLabel(backup.id),
                                style = MaterialTheme.typography.bodyMedium
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                TextButton(
                                    onClick = { viewingCorrupt = backup },
                                    contentPadding = PaddingValues(horizontal = 0.dp)
                                ) {
                                    Text(stringResource(R.string.corrupt_setting_view))
                                }
                                TextButton(
                                    onClick = { vm.restoreCorruptSetting(backup.id) },
                                    contentPadding = PaddingValues(horizontal = 10.dp)
                                ) {
                                    Text(stringResource(R.string.corrupt_setting_restore))
                                }
                                TextButton(
                                    onClick = { confirmDeleteCorrupt = backup },
                                    contentPadding = PaddingValues(horizontal = 10.dp)
                                ) {
                                    Text(
                                        stringResource(R.string.corrupt_setting_delete),
                                        color = MaterialTheme.colorScheme.error
                                    )
                                }
                            }
                        }
                    }
                }
                Text(
                    stringResource(R.string.data_sources_desc),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 14.dp)
                )
            }
        }
        if (selectedTab == 6) item {
            SettingsSection(
                title = stringResource(R.string.about),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    androidx.compose.foundation.Image(
                        painter = androidx.compose.ui.res.painterResource(R.drawable.ic_launcher_foreground),
                        contentDescription = null,
                        modifier = Modifier.size(64.dp)
                    )
                    Column(Modifier.padding(start = 12.dp)) {
                        Text(
                            stringResource(R.string.app_name).uppercase(java.util.Locale.ROOT),
                            style = MaterialTheme.typography.titleLarge,
                            letterSpacing = 3.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            stringResource(R.string.app_slogan),
                            fontFamily = TechFont,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 10.sp,
                            letterSpacing = 1.8.sp,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            "${stringResource(R.string.version)} ${BuildConfig.VERSION_NAME}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 2.dp)
                        )
                    }
                }
                Text(
                    stringResource(R.string.about_body),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 10.dp)
                )
                Spacer(Modifier.height(10.dp))
                SettingsActionRow(
                    icon = Icons.Rounded.Info,
                    label = stringResource(R.string.help_center_title),
                    description = stringResource(R.string.help_center_subtitle),
                    locked = false,
                    onClick = onHelp
                )
                TextButton(
                    onClick = { vm.replayIntroNow() },
                    modifier = Modifier.padding(top = 2.dp)
                ) {
                    Icon(
                        Icons.Rounded.PlayArrow,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(
                        stringResource(R.string.about_replay_intro),
                        style = MaterialTheme.typography.labelLarge
                    )
                }
                Text(
                    stringResource(R.string.made_with),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.padding(top = 8.dp)
                )
                if (settings.supporterUnlocked) {
                    Text(
                        stringResource(R.string.about_supporter_thanks),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                }
                Spacer(Modifier.height(10.dp))
                Text(stringResource(R.string.legal), style = MaterialTheme.typography.titleMedium)
                Text(
                    stringResource(R.string.legal_text),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 5.dp)
                )
                Text(
                    stringResource(R.string.privacy_network_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 8.dp)
                )
                Text(
                    stringResource(R.string.catalog_privacy_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 8.dp)
                )
                TextButton(onClick = {
                    runCatching {
                        context.startActivity(android.content.Intent.createChooser(
                            android.content.Intent(
                                android.content.Intent.ACTION_VIEW,
                                android.net.Uri.parse("https://harbidenyazilim.github.io/Retrobit/")
                            ), null
                        ))
                    }.onFailure { toast(context, R.string.file_picker_missing) }
                }) { Text(stringResource(R.string.privacy_policy)) }
                Text(
                    stringResource(R.string.source_license_note),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 8.dp)
                )
            }
        }
    }
    if (showPremiumPreview) {
        PremiumPreviewDialog(
            vm = vm,
            supporterPrice = supporterPrice,
            featureHighlight = previewHighlight,
            onDismiss = {
                showPremiumPreview = false
                previewHighlight = null
            }
        )
    }
    if (confirmRemoveCores) {
        AlertDialog(
            onDismissRequest = { confirmRemoveCores = false },
            title = {
                BindPhonePadDialog { confirmRemoveCores = false }
                Text(stringResource(R.string.remove_cores))
            },
            text = {
                Text(
                    stringResource(
                        R.string.remove_cores_confirm,
                        formatBytes(legacyCoresBytes)
                    )
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmRemoveCores = false
                        vm.removeLegacyCores()
                    }
                ) {
                    Text(
                        stringResource(R.string.remove),
                        color = MaterialTheme.colorScheme.error
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmRemoveCores = false }) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }
    if (confirmClearCovers) {
        AlertDialog(
            onDismissRequest = { confirmClearCovers = false },
            title = {
                BindPhonePadDialog { confirmClearCovers = false }
                Text(stringResource(R.string.storage_clear_covers))
            },
            text = { Text(stringResource(R.string.storage_clear_covers_confirm)) },
            confirmButton = {
                TextButton(onClick = {
                    confirmClearCovers = false
                    vm.clearCoverCache()
                }) { Text(stringResource(R.string.storage_clear_covers)) }
            },
            dismissButton = {
                TextButton(onClick = { confirmClearCovers = false }) { Text(stringResource(R.string.cancel)) }
            }
        )
    }
    viewingCorrupt?.let { backup ->
        AlertDialog(
            onDismissRequest = { viewingCorrupt = null },
            title = {
                BindPhonePadDialog { viewingCorrupt = null }
                Text(corruptSettingLabel(backup.id))
            },
            text = {
                Text(
                    backup.raw,
                    style = MaterialTheme.typography.labelSmall,
                    modifier = Modifier
                        .heightIn(max = 280.dp)
                        .verticalScroll(rememberScrollState())
                )
            },
            confirmButton = {
                TextButton(onClick = { viewingCorrupt = null }) {
                    Text(stringResource(R.string.close))
                }
            }
        )
    }
    confirmDeleteCorrupt?.let { backup ->
        AlertDialog(
            onDismissRequest = { confirmDeleteCorrupt = null },
            title = {
                BindPhonePadDialog { confirmDeleteCorrupt = null }
                Text(stringResource(R.string.corrupt_setting_delete))
            },
            text = { Text(stringResource(R.string.corrupt_setting_delete_confirm)) },
            confirmButton = {
                TextButton(onClick = {
                    confirmDeleteCorrupt = null
                    vm.deleteCorruptSetting(backup.id)
                }) {
                    Text(
                        stringResource(R.string.corrupt_setting_delete),
                        color = MaterialTheme.colorScheme.error
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { confirmDeleteCorrupt = null }) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }
    cleanupSelection?.let { selection ->
        val chooseConsole = selection == "*"
        val removeCatalog = selection.isEmpty()
        val consoleName = ConsoleCatalog.get(selection)?.localizedName(isTr) ?: selection
        AlertDialog(
            onDismissRequest = { cleanupSelection = null },
            title = {
                Text(when {
                    chooseConsole -> stringResource(R.string.storage_remove_by_console)
                    removeCatalog -> stringResource(R.string.storage_remove_online_catalog)
                    else -> consoleName
                })
            },
            text = {
                if (chooseConsole) {
                    val configuration = LocalConfiguration.current
                    val columns = if (isTv || configuration.screenWidthDp >= 600) 2 else 1
                    val locale = configuration.locales[0]
                    val formatCount = remember(locale) { NumberFormat.getIntegerInstance(locale) }
                    val consoles = ConsoleCatalog.consoles.filter { it.id in consoleCounts }
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(stringResource(R.string.storage_remove_console_help))
                        Column(
                            Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState())
                        ) {
                            consoles.chunked(columns).forEach { row ->
                                Row(
                                    Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    row.forEach { console ->
                                        val count = formatCount.format(consoleCounts.getValue(console.id))
                                        TextButton(
                                            onClick = { cleanupSelection = console.id },
                                            modifier = Modifier.weight(1f),
                                            contentPadding = PaddingValues(horizontal = 6.dp, vertical = 4.dp)
                                        ) {
                                            Text("${console.localizedName(isTr)} · $count")
                                        }
                                    }
                                    if (row.size < columns) Spacer(Modifier.weight(1f))
                                }
                            }
                        }
                    }
                } else {
                    Text(stringResource(if (removeCatalog) R.string.storage_remove_catalog_confirm
                        else R.string.storage_remove_console_confirm))
                }
            },
            confirmButton = {
                if (!chooseConsole) TextButton(enabled = cleanupReady, onClick = {
                    vm.removeLibrarySelection(selection.ifEmpty { null })
                    cleanupSelection = null
                }) { Text(stringResource(R.string.storage_remove_action)) }
            },
            dismissButton = {
                TextButton(onClick = { cleanupSelection = null }) { Text(stringResource(R.string.cancel)) }
            }
        )
    }
    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            title = {
                BindPhonePadDialog { confirmClear = false }
                Text(stringResource(R.string.clear_library_title))
            },
            text = { Text(stringResource(R.string.clear_library_confirm)) },
            confirmButton = {
                TextButton(onClick = {
                    vm.clearLibrary()
                    confirmClear = false
                }) { Text(stringResource(R.string.clear_library)) }
            },
            dismissButton = {
                TextButton(onClick = { confirmClear = false }) { Text(stringResource(R.string.cancel)) }
            }
        )
    }
    if (confirmCleanUnusedRoms) {
        AlertDialog(
            onDismissRequest = { confirmCleanUnusedRoms = false },
            title = {
                BindPhonePadDialog { confirmCleanUnusedRoms = false }
                Text(stringResource(R.string.storage_clean_unused_roms))
            },
            text = { Text(stringResource(R.string.storage_clean_unused_roms_confirm)) },
            confirmButton = {
                TextButton(onClick = {
                    confirmCleanUnusedRoms = false
                    vm.cleanUnusedRoms()
                }) { Text(stringResource(R.string.storage_clean_unused_roms)) }
            },
            dismissButton = {
                TextButton(onClick = { confirmCleanUnusedRoms = false }) { Text(stringResource(R.string.cancel)) }
            }
        )
    }
    if (showRestoreDialog) {
        val backups by vm.saveBackups.collectAsStateWithLifecycle()
        AlertDialog(
            onDismissRequest = { showRestoreDialog = false },
            title = {
                BindPhonePadDialog { showRestoreDialog = false }
                Text(stringResource(R.string.restore_pick_backup))
            },
            text = {
                if (backups.isEmpty()) {
                    Text(
                        stringResource(R.string.restore_no_backups),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                } else {
                    LazyColumn(
                        modifier = Modifier.fillMaxWidth().heightIn(max = 300.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        items(backups.size) { index ->
                            val backup = backups[index]
                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(10.dp))
                                    .settingsFocus(RoundedCornerShape(10.dp))
                                    .clickable {
                                        showRestoreDialog = false
                                        pendingRestore = backup
                                    },
                                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f),
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        Icons.Rounded.Save,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Spacer(Modifier.width(10.dp))
                                    Column(Modifier.weight(1f)) {
                                        Text(
                                            backup.name,
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.Medium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            formatBytes(backup.sizeBytes),
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = openBackupPicker) {
                    Text(stringResource(R.string.restore_pick_file))
                }
            },
            dismissButton = {
                TextButton(onClick = { showRestoreDialog = false }) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }

    pendingRestore?.let { backup ->
        AlertDialog(
            onDismissRequest = { pendingRestore = null },
            title = {
                BindPhonePadDialog { pendingRestore = null }
                Text(stringResource(R.string.restore_confirm_title))
            },
            text = { Text(stringResource(R.string.restore_confirm_body, backup.name)) },
            confirmButton = {
                TextButton(onClick = {
                    pendingRestore = null
                    vm.restoreSaves(backup)
                }) {
                    Text(stringResource(R.string.restore_saves))
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingRestore = null }) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }

    if (showGamepadRemapDialog) {
        var selectedConsoleId by remember { mutableStateOf<String?>(null) }
        var draft by remember(selectedConsoleId) {
            mutableStateOf(
                if (selectedConsoleId == null) {
                    GamepadInput.materializeCustomMapping(settings.gamepadLayout, settings.gamepadCustomMapping)
                } else {
                    settings.gamepadConsoleOverrides[selectedConsoleId]?.mapping.orEmpty()
                }
            )
        }
        var pendingFirst by remember(selectedConsoleId) { mutableStateOf<Int?>(null) }
        val firstFocus = remember { FocusRequester() }
        val save: () -> Unit = {
            val targetConsole = selectedConsoleId
            if (targetConsole == null) {
                vm.setGamepadLayout(SettingsData.GAMEPAD_CUSTOM)
                vm.setGamepadCustomMapping(draft)
            } else {
                vm.setConsoleGamepadMapping(targetConsole, draft)
            }
            showGamepadRemapDialog = false
        }
        val dismiss: () -> Unit = { showGamepadRemapDialog = false }
        AlertDialog(
            onDismissRequest = dismiss,
            modifier = Modifier.onPreviewKeyEvent { event ->
                val native = event.nativeKeyEvent
                if (native.keyCode == KeyEvent.KEYCODE_BUTTON_B || native.keyCode == KeyEvent.KEYCODE_BUTTON_2) {
                    if (native.action == KeyEvent.ACTION_UP && !native.isCanceled) dismiss()
                    true
                } else false
            },
            title = {
                BindPhonePadDialog(onDismiss = dismiss)
                Text(stringResource(R.string.settings_per_console_gamepad))
            },
            text = {
                Column(
                    Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        ChoiceChip(
                            label = stringResource(R.string.all_consoles),
                            selected = selectedConsoleId == null,
                            onClick = { selectedConsoleId = null }
                        )
                        ConsoleCatalog.consoles.forEach { c ->
                            ChoiceChip(
                                label = c.shortName,
                                selected = selectedConsoleId == c.id,
                                onClick = { selectedConsoleId = c.id }
                            )
                        }
                    }
                    val activeButtons = remember(selectedConsoleId) {
                        val cid = selectedConsoleId
                        if (cid == null) {
                            GamepadInput.remappableButtons
                        } else {
                            com.retrobit.app.ui.player.buttonsForConsole(cid).map { it.retroKeyCode to it.label }
                                .ifEmpty { GamepadInput.remappableButtons }
                        }
                    }
                    val labelByCode = remember(activeButtons) { activeButtons.toMap() }
                    val activeFirst = pendingFirst
                    Text(
                        if (activeFirst == null) stringResource(R.string.settings_gamepad_swap_pick_first)
                        else stringResource(
                            R.string.settings_gamepad_swap_pick_second,
                            labelByCode[activeFirst] ?: GamepadInput.buttonLabel(activeFirst)
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = if (activeFirst != null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        activeButtons.forEachIndexed { index, (code, label) ->
                            val mapped = draft[code] ?: code
                            val mappedLabel = labelByCode[mapped] ?: GamepadInput.buttonLabel(mapped)
                            val isSelected = pendingFirst == code
                            val isModified = mapped != code
                            val onTap: () -> Unit = {
                                val first = pendingFirst
                                if (first == null) {
                                    pendingFirst = code
                                } else if (first == code) {
                                    pendingFirst = null
                                } else {
                                    draft = GamepadInput.swapButtons(draft, first, code)
                                    pendingFirst = null
                                }
                            }
                            ChoiceChip(
                                label = if (isModified) "$label → $mappedLabel" else label,
                                selected = isSelected || isModified,
                                onClick = onTap,
                                modifier = Modifier
                                    .then(if (index == 0) Modifier.focusRequester(firstFocus) else Modifier)
                                    .remapDialogConfirm(true, onTap)
                            )
                        }
                    }
                    Spacer(Modifier.height(2.dp))
                    val reset: () -> Unit = {
                        draft = emptyMap()
                        pendingFirst = null
                    }
                    TextButton(onClick = reset, modifier = Modifier.remapDialogConfirm(true, reset)) {
                        Text(stringResource(R.string.player_gamepad_reset_swaps))
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = save, modifier = Modifier.remapDialogConfirm(true, save)) {
                    Text(stringResource(R.string.player_gamepad_save))
                }
            },
            dismissButton = {
                TextButton(onClick = dismiss, modifier = Modifier.remapDialogConfirm(true, dismiss)) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
        LaunchedEffect(padNavigation) {
            if (!padNavigation) return@LaunchedEffect
            withFrameNanos { }
            runCatching { firstFocus.requestFocus() }
        }
    }

    if (showNameDialog) {
        var nameDraft by remember { mutableStateOf(settings.supporterName) }
        var listedDraft by remember { mutableStateOf(settings.supporterListed) }
        AlertDialog(
            onDismissRequest = { showNameDialog = false },
            title = {
                BindPhonePadDialog { showNameDialog = false }
                Text(stringResource(R.string.supporter_name_title))
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        stringResource(R.string.supporter_name_desc),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = nameDraft,
                        onValueChange = { nameDraft = it.take(24) },
                        singleLine = true,
                        label = { Text(stringResource(R.string.supporter_name_hint)) }
                    )
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .settingsFocus(RoundedCornerShape(10.dp))
                            .clickable { listedDraft = !listedDraft }
                            .padding(vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(
                            checked = listedDraft,
                            onCheckedChange = { listedDraft = it }
                        )
                        Text(
                            stringResource(R.string.supporter_listed),
                            style = MaterialTheme.typography.bodySmall,
                            modifier = Modifier.padding(start = 4.dp)
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        vm.setSupporterName(nameDraft.trim(), listedDraft)
                        showNameDialog = false
                    }
                ) {
                    Text(stringResource(R.string.saved))
                }
            },
            dismissButton = {
                TextButton(onClick = { showNameDialog = false }) {
                    Text(stringResource(R.string.cancel))
                }
            }
        )
    }
}
/** Dialog windows do not pass gamepad A/B through the activity's menu remapper. */
@Composable
private fun Modifier.remapDialogConfirm(enabled: Boolean, action: () -> Unit): Modifier {
    var pressed by remember { mutableStateOf(false) }
    return onFocusChanged { if (!it.isFocused) pressed = false }.onPreviewKeyEvent { event ->
        val native = event.nativeKeyEvent
        if (native.keyCode !in setOf(KeyEvent.KEYCODE_BUTTON_A, KeyEvent.KEYCODE_BUTTON_1,
                KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.KEYCODE_ENTER)) return@onPreviewKeyEvent false
        when (native.action) {
            KeyEvent.ACTION_DOWN -> if (native.repeatCount == 0) pressed = true
            KeyEvent.ACTION_UP -> {
                if (!GamepadKeyGuard.consumeCenterUp() && pressed && enabled && !native.isCanceled) action()
                pressed = false
            }
        }
        true
    }
}

@Composable
private fun SettingsActionRow(
    icon: ImageVector,
    label: String,
    locked: Boolean,
    modifier: Modifier = Modifier,
    description: String? = null,
    onLockedClick: () -> Unit = {},
    onClick: () -> Unit
) {
    // Locked rows stay focusable so a D-pad user can still land on them and learn how to unlock.
    Row(
        modifier
            .fillMaxWidth()
            .settingsFocus(RoundedCornerShape(10.dp))
            .clip(RoundedCornerShape(10.dp))
            .semantics(mergeDescendants = true) { }
            .clickable(onClick = if (locked) onLockedClick else onClick)
            .padding(horizontal = 2.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            icon,
            contentDescription = null,
            tint = if (locked) MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
            else MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(18.dp)
        )
        Column(Modifier.weight(1f).padding(horizontal = 10.dp)) {
            Text(label, style = MaterialTheme.typography.titleSmall,
                color = if (locked) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface)
            description?.let {
                Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        if (locked) {
            Icon(
                Icons.Rounded.Lock,
                contentDescription = stringResource(R.string.supporter_feature),
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                modifier = Modifier.size(14.dp)
            )
        }
    }
}
@Composable
private fun SettingSwitchRow(
    title: String,
    description: String,
    checked: Boolean,
    enabled: Boolean = true,
    locked: Boolean = false,
    onLockedClick: () -> Unit = {},
    onCheckedChange: (Boolean) -> Unit
) {
    val lockedDescription = stringResource(R.string.supporter_feature)
    val sounds = LocalUiSounds.current
    // The whole row is the toggle target: a right-aligned Switch alone falls outside the
    // D-pad focus beam from the chips above/below and can never be reached on a TV.
    // Locked rows remain reachable, but confirming only explains the lock; it never toggles.
    Row(
        Modifier
            .fillMaxWidth()
            .settingsFocus(RoundedCornerShape(16.dp), enabled = enabled || locked)
            .clip(RoundedCornerShape(16.dp))
            .semantics(mergeDescendants = true) {
                selected = checked
                if (locked) stateDescription = lockedDescription
            }
            .toggleable(
                value = checked,
                enabled = enabled || locked,
                role = Role.Switch,
                onValueChange = {
                    if (locked) {
                        sounds.play(UiSound.Blocked)
                        onLockedClick()
                    } else if (enabled) {
                        sounds.play(UiSound.Confirm)
                        onCheckedChange(it)
                    }
                }
            )
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleSmall)
            if (description.isNotEmpty()) Text(
                description,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        if (locked) {
            Icon(
                Icons.Rounded.Lock,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                modifier = Modifier.padding(horizontal = 8.dp).size(14.dp)
            )
        }
        Switch(checked = checked, onCheckedChange = null, enabled = enabled && !locked)
    }
}
@Composable
private fun SettingsSection(
    title: String,
    modifier: Modifier = Modifier,
    headerColor: Color? = null,
    headerTrailing: (@Composable () -> Unit)? = null,
    content: @Composable () -> Unit
) {
    val sectionAccent = LocalSectionAccent.current
    val tint = headerColor ?: sectionAccent
    val reducedMotion = LocalReducedMotion.current
    val sectionModifier = if (reducedMotion) modifier else {
        val entrance = remember { Animatable(0f) }
        LaunchedEffect(Unit) {
            entrance.animateTo(1f, tween(220, easing = FastOutSlowInEasing))
        }
        modifier.graphicsLayer {
            alpha = entrance.value
            translationY = (1f - entrance.value) * 8.dp.toPx()
        }
    }
    Column(sectionModifier) {
        if (sectionAccent != null) {
            val headerTint = headerColor ?: sectionAccent
            // Retro header: three fading pixel blocks and a pixel-font caption in the console colour.
            Row(
                Modifier.padding(start = 20.dp, top = 22.dp, bottom = 9.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                repeat(3) { i ->
                    Box(Modifier.size(6.dp).background(headerTint.copy(alpha = 1f - i * 0.32f)))
                    Spacer(Modifier.width(2.dp))
                }
                Spacer(Modifier.width(8.dp))
                val upperTitle = title.uppercase(androidx.compose.ui.platform.LocalConfiguration.current.locales[0])
                val headerFont = pixelFontSafe(upperTitle)
                Text(
                    upperTitle,
                    fontFamily = headerFont,
                    fontWeight = if (headerFont == FontFamily.Default) FontWeight.Bold else FontWeight.Normal,
                    fontSize = 11.sp,
                    letterSpacing = 1.sp,
                    color = headerTint
                )
                if (headerTrailing != null) {
                    Spacer(Modifier.width(8.dp))
                    headerTrailing()
                }
            }
        } else {
            Row(
                Modifier.padding(start = 20.dp, top = 20.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                val upperTitle = title.uppercase(LocalConfiguration.current.locales[0])
                val headerFont = pixelFontSafe(upperTitle)
                Text(
                    upperTitle,
                    fontFamily = headerFont,
                    fontWeight = if (headerFont == FontFamily.Default) FontWeight.Bold else FontWeight.Normal,
                    fontSize = 11.sp,
                    letterSpacing = 1.sp,
                    color = headerColor ?: MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (headerTrailing != null) {
                    Spacer(Modifier.width(8.dp))
                    headerTrailing()
                }
            }
        }
        Surface(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            shape = RoundedCornerShape(24.dp),
            color = MaterialTheme.colorScheme.surfaceContainer,
            border = BorderStroke(
                1.dp,
                tint?.copy(alpha = 0.28f) ?: MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)
            )
        ) {
            Column(Modifier.padding(18.dp)) { content() }
        }
    }
}
private val SupporterGold = Color(0xFFFFC24B)
private val SupporterRose = Color(0xFFFF5C7A)
private val SupporterViolet = Color(0xFF8B5CF6)

/** A steady heartbeat that sells the pack; it follows the cool-animations switch like every other motion. */
@Composable
private fun GlowingHeart(boxSize: androidx.compose.ui.unit.Dp = 26.dp, iconSize: androidx.compose.ui.unit.Dp = 15.dp) {
    if (LocalConstrained.current) {
        Box(Modifier.size(boxSize), contentAlignment = Alignment.Center) {
            Icon(Icons.Rounded.Favorite, null, Modifier.size(iconSize), tint = SupporterRose)
        }
        return
    }
    val transition = if (idleMotionAllowed()) {
        rememberInfiniteTransition(label = "supporterHeart")
    } else {
        null
    }
    val glow = transition?.animateFloat(
        initialValue = 0.35f,
        targetValue = 0.7f,
        animationSpec = infiniteRepeatable(
            tween(1200, easing = FastOutSlowInEasing),
            RepeatMode.Reverse
        ),
        label = "supporterHeartGlow"
    )?.value ?: 0.5f
    val scale = transition?.animateFloat(
        initialValue = 1f,
        targetValue = 1.14f,
        animationSpec = infiniteRepeatable(
            tween(1200, easing = FastOutSlowInEasing),
            RepeatMode.Reverse
        ),
        label = "supporterHeartScale"
    )?.value ?: 1f
    Box(
        Modifier
            .size(boxSize)
            .background(
                Brush.radialGradient(
                    colors = listOf(SupporterRose.copy(alpha = glow), Color.Transparent)
                ),
                CircleShape
            ),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            Icons.Rounded.Favorite,
            contentDescription = null,
            tint = SupporterRose,
            modifier = Modifier.size(iconSize).graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
        )
    }
}

/** The pitch card: status, purchase and a doorway into the exclusive-interface preview. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SupporterPitchSection(
    vm: AppViewModel,
    settings: SettingsData,
    supporterPrice: String?,
    supporterPending: Boolean,
    buyFocus: FocusRequester,
    onPreview: () -> Unit,
) {
    val context = LocalContext.current
    val unlocked = settings.supporterUnlocked
    SettingsSection(
        title = stringResource(R.string.supporter_settings_title),
        headerColor = SupporterRose,
        headerTrailing = { GlowingHeart() }
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .size(42.dp)
                    .clip(RoundedCornerShape(13.dp))
                    .background(SupporterRose.copy(alpha = 0.14f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    Icons.Rounded.Star,
                    contentDescription = null,
                    tint = SupporterRose,
                    modifier = Modifier.size(22.dp)
                )
            }
            Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                Text(
                    stringResource(
                        when {
                            settings.supporterViaCloudPass -> R.string.arcade_supporter_via_cloud
                            unlocked -> R.string.supporter_active
                            else -> R.string.supporter_section
                        }
                    ),
                    style = MaterialTheme.typography.titleMedium
                )
                Text(
                    stringResource(
                        if (unlocked && !settings.supporterViaCloudPass) R.string.supporter_thanks
                        else R.string.supporter_intro
                    ),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            if (unlocked) {
                Surface(shape = CircleShape, color = SupporterRose) {
                    Text(
                        stringResource(R.string.supporter_badge),
                        style = MaterialTheme.typography.labelSmall,
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 9.dp, vertical = 3.dp)
                    )
                }
            }
        }
        if (!unlocked || settings.supporterViaCloudPass) {
            Spacer(Modifier.height(10.dp))
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = Color(0xFFFBBF24).copy(alpha = 0.16f),
                border = BorderStroke(1.dp, Color(0xFFFBBF24).copy(alpha = 0.65f))
            ) {
                Text(
                    stringResource(R.string.arcade_badge_campaign),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.ExtraBold,
                    color = Color(0xFFFBBF24),
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                )
            }
            Spacer(Modifier.height(10.dp))
            if (BuildConfig.PLAY_BILLING) {
                FlowRow(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = { (context as? Activity)?.let { vm.purchaseSupporter(it) } },
                        modifier = Modifier.focusRequester(buyFocus).settingsFocus(RoundedCornerShape(12.dp)),
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 9.dp)
                    ) {
                        Text(
                            supporterPrice?.let {
                                stringResource(R.string.supporter_buy_price, it)
                            } ?: stringResource(R.string.supporter_buy),
                            style = MaterialTheme.typography.labelMedium
                        )
                    }
                    if (settings.customCatalogSources.isNotEmpty()) {
                        OutlinedButton(
                            onClick = vm::openArcadeShop,
                            modifier = Modifier.settingsFocus(RoundedCornerShape(12.dp)),
                            shape = RoundedCornerShape(12.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 9.dp)
                        ) {
                            Text(
                                stringResource(R.string.arcade_shop_title),
                                style = MaterialTheme.typography.labelMedium
                            )
                        }
                    }
                    OutlinedButton(
                        onClick = { vm.restoreSupporter() },
                        modifier = Modifier.settingsFocus(RoundedCornerShape(12.dp)),
                        shape = RoundedCornerShape(12.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 9.dp)
                    ) {
                        Text(
                            stringResource(R.string.supporter_restore),
                            style = MaterialTheme.typography.labelMedium
                        )
                    }
                }
                if (supporterPending) {
                    Spacer(Modifier.height(6.dp))
                    Text(
                        stringResource(R.string.supporter_purchase_pending),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            } else {
                Text(
                    stringResource(R.string.supporter_store_unavailable),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(Modifier.height(8.dp))
            OutlinedButton(
                onClick = onPreview,
                modifier = Modifier.fillMaxWidth().settingsFocus(RoundedCornerShape(12.dp)),
                shape = RoundedCornerShape(12.dp),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 9.dp)
            ) {
                Icon(Icons.Rounded.AutoAwesome, null, Modifier.size(16.dp), tint = SupporterGold)
                Spacer(Modifier.width(6.dp))
                Text(stringResource(R.string.premium_preview_open), style = MaterialTheme.typography.labelMedium)
            }
        }
        if (BuildConfig.SUPPORTER_TEST_UNLOCK) {
            Spacer(Modifier.height(8.dp))
            OutlinedButton(
                onClick = { vm.setTestSupporterUnlocked(!unlocked) },
                modifier = Modifier.fillMaxWidth().settingsFocus(RoundedCornerShape(12.dp)),
                shape = RoundedCornerShape(12.dp),
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 9.dp)
            ) {
                Text(
                    stringResource(
                        if (unlocked) R.string.supporter_test_lock
                        else R.string.supporter_test_unlock
                    ),
                    style = MaterialTheme.typography.labelMedium
                )
            }
        }
    }
}

/** Interface style first, then the library look that belongs to the same exclusive frontend. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SupporterInterfaceSection(
    vm: AppViewModel,
    settings: SettingsData,
    onPreview: () -> Unit,
    onLockedClick: () -> Unit
) {
    val unlocked = settings.supporterUnlocked
    SettingsSection(
        title = stringResource(R.string.interface_style),
        headerColor = SupporterRose
    ) {
        ChipFlowRow {
            SpecialStyleChip(
                label = stringResource(R.string.theme_premium),
                selected = settings.retroTheme,
                locked = !unlocked,
                onClick = { if (unlocked) vm.setRetroThemeTest(true) else onPreview() }
            )
            ChoiceChip(
                label = stringResource(R.string.theme_standard),
                selected = !settings.retroTheme,
                onClick = { if (unlocked) vm.setRetroThemeTest(false) }
            )
        }
        Text(
            stringResource(R.string.interface_style_desc),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 8.dp)
        )
        Box(
            Modifier
                .fillMaxWidth()
                .padding(vertical = 14.dp)
                .height(1.dp)
                .background(MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                stringResource(R.string.library_personalize),
                style = MaterialTheme.typography.titleSmall,
                modifier = Modifier.weight(1f)
            )
            if (!unlocked) {
                Icon(
                    Icons.Rounded.Lock,
                    contentDescription = stringResource(R.string.supporter_feature),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                    modifier = Modifier.size(14.dp)
                )
            }
        }
        Spacer(Modifier.height(6.dp))
        SettingLabel(stringResource(R.string.library_layout))
        ChipFlowRow {
            ChoiceChip(
                label = stringResource(R.string.library_layout_grid),
                selected = !settings.effectiveLibraryShelf,
                onClick = { vm.setLibraryShelf(false) },
                enabled = unlocked,
                locked = !unlocked,
                onLockedClick = onLockedClick
            )
            ChoiceChip(
                label = stringResource(R.string.library_layout_shelf),
                selected = settings.effectiveLibraryShelf,
                onClick = { vm.setLibraryShelf(true) },
                enabled = unlocked,
                locked = !unlocked,
                onLockedClick = onLockedClick
            )
        }
        Spacer(Modifier.height(10.dp))
        SettingLabel(stringResource(R.string.cover_size))
        ChipFlowRow {
            ChoiceChip(
                label = stringResource(R.string.cover_small),
                selected = settings.effectiveCoverSize == SettingsData.COVER_SMALL,
                onClick = { vm.setCoverSize(SettingsData.COVER_SMALL) },
                enabled = unlocked,
                locked = !unlocked,
                onLockedClick = onLockedClick
            )
            ChoiceChip(
                label = stringResource(R.string.cover_medium),
                selected = settings.effectiveCoverSize == SettingsData.COVER_MEDIUM,
                onClick = { vm.setCoverSize(SettingsData.COVER_MEDIUM) },
                enabled = unlocked,
                locked = !unlocked,
                onLockedClick = onLockedClick
            )
            ChoiceChip(
                label = stringResource(R.string.cover_large),
                selected = settings.effectiveCoverSize == SettingsData.COVER_LARGE,
                onClick = { vm.setCoverSize(SettingsData.COVER_LARGE) },
                enabled = unlocked,
                locked = !unlocked,
                onLockedClick = onLockedClick
            )
        }
        Spacer(Modifier.height(12.dp))
        SettingSwitchRow(
            title = stringResource(R.string.attract_mode),
            description = stringResource(R.string.attract_mode_desc),
            checked = settings.attractMode,
            enabled = unlocked,
            locked = !unlocked,
            onLockedClick = onLockedClick,
            onCheckedChange = { vm.setAttractMode(it) }
        )
        Spacer(Modifier.height(12.dp))
        SettingLabel(stringResource(R.string.settings_touch_skin))
        ChipFlowRow {
            val activeSkin = if (unlocked) settings.touchTheme else SettingsData.TOUCH_THEME_MINIMAL
            listOf(
                SettingsData.TOUCH_THEME_MINIMAL to R.string.touch_skin_minimal,
                SettingsData.TOUCH_THEME_CONSOLE to R.string.touch_skin_console,
                SettingsData.TOUCH_THEME_CONSOLE2 to R.string.touch_skin_console2,
                SettingsData.TOUCH_THEME_ARCADE to R.string.touch_skin_arcade,
                SettingsData.TOUCH_THEME_NEON to R.string.touch_skin_neon,
                SettingsData.TOUCH_THEME_MATTE to R.string.touch_skin_matte
            ).forEach { (id, label) ->
                val locked = id != SettingsData.TOUCH_THEME_MINIMAL && !unlocked
                ChoiceChip(
                    label = stringResource(label),
                    selected = activeSkin == id,
                    enabled = !locked,
                    locked = locked,
                    onLockedClick = onLockedClick,
                    onClick = { vm.setTouchTheme(id) }
                )
            }
        }
    }
}

/** Colour themes and shader packs: the visual flavour of the exclusive interface. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SupporterLooksSection(
    vm: AppViewModel,
    settings: SettingsData,
    onLockedClick: () -> Unit
) {
    val unlocked = settings.supporterUnlocked
    val sounds = LocalUiSounds.current
    val themeReveal = LocalThemeReveal.current
    SettingsSection(
        title = stringResource(R.string.theme_extra),
        headerColor = SupporterViolet
    ) {
        ChipFlowRow {
            SupporterThemeChip(settings, SettingsData.THEME_OLED, R.string.theme_oled, vm, onLockedClick)
            SupporterThemeChip(settings, SettingsData.THEME_AMBER, R.string.theme_amber, vm, onLockedClick)
            SupporterThemeChip(settings, SettingsData.THEME_GREEN, R.string.theme_green, vm, onLockedClick)
            SupporterThemeChip(settings, SettingsData.THEME_NINTENDO, R.string.theme_nintendo, vm, onLockedClick)
            SupporterThemeChip(settings, SettingsData.THEME_SEGA, R.string.theme_sega, vm, onLockedClick)
            SupporterThemeChip(settings, SettingsData.THEME_PSX, R.string.theme_psx, vm, onLockedClick)
        }
        Box(
            Modifier
                .fillMaxWidth()
                .padding(vertical = 14.dp)
                .height(1.dp)
                .background(MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                stringResource(R.string.material_palette),
                style = MaterialTheme.typography.titleSmall,
                modifier = Modifier.weight(1f)
            )
            if (!unlocked) {
                Icon(
                    Icons.Rounded.Lock,
                    contentDescription = stringResource(R.string.supporter_feature),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                    modifier = Modifier.size(14.dp)
                )
            }
        }
        Text(
            stringResource(R.string.material_palette_desc),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 2.dp, bottom = 8.dp)
        )
        OrionPalettePickerRow(
            selectedId = settings.effectiveMaterialPalette,
            locked = !unlocked,
            onLockedClick = onLockedClick,
            onLockedPreview = { paletteId, label, origin ->
                sounds.play(UiSound.ThemeSwitch)
                if (themeReveal != null) {
                    themeReveal.run(origin) { vm.startLivePalettePreview(paletteId, label) }
                } else {
                    vm.startLivePalettePreview(paletteId, label)
                }
            },
            onPick = { paletteId, origin ->
                sounds.play(UiSound.ThemeSwitch)
                if (themeReveal != null) {
                    themeReveal.run(origin) { vm.setMaterialPalette(paletteId) }
                } else {
                    vm.setMaterialPalette(paletteId)
                }
            }
        )
        Box(
            Modifier
                .fillMaxWidth()
                .padding(vertical = 14.dp)
                .height(1.dp)
                .background(MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
        )
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                stringResource(R.string.settings_shader_packs),
                style = MaterialTheme.typography.titleSmall,
                modifier = Modifier.weight(1f)
            )
            if (!unlocked) {
                Icon(
                    Icons.Rounded.Lock,
                    contentDescription = stringResource(R.string.supporter_feature),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f),
                    modifier = Modifier.size(14.dp)
                )
            }
        }
        Spacer(Modifier.height(7.dp))
        ChipFlowRow {
            ShaderPackChip(settings, SettingsData.SHADER_APERTURE, R.string.player_shader_aperture, vm, onLockedClick)
            ShaderPackChip(settings, SettingsData.SHADER_SCANLINE, R.string.player_shader_scanline, vm, onLockedClick)
            ShaderPackChip(settings, SettingsData.SHADER_DOTMATRIX, R.string.player_shader_dotmatrix, vm, onLockedClick)
            ShaderPackChip(settings, SettingsData.SHADER_GHOST, R.string.player_shader_ghost, vm, onLockedClick)
        }
        Text(
            stringResource(R.string.settings_shader_packs_desc),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 8.dp)
        )
    }
}

/** Per-console background customizer: pick 5 curated retro worlds or upload your own image. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SupporterBackdropsSection(
    vm: AppViewModel,
    settings: SettingsData,
    onLockedClick: () -> Unit
) {
    val unlocked = settings.supporterUnlocked
    val context = LocalContext.current
    val consoles = remember { ConsoleCatalog.consoles }
    var selectedConsoleId by rememberSaveable { mutableStateOf(consoles.first().id) }
    val selectedConsole = remember(selectedConsoleId) {
        ConsoleCatalog.get(selectedConsoleId) ?: consoles.first()
    }
    var pendingUploadConsoleId by rememberSaveable { mutableStateOf(selectedConsole.id) }
    val pickBackdrop = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        uri?.let { vm.importCustomConsoleBackdrop(pendingUploadConsoleId, it) }
    }
    val activeVariant = if (unlocked) settings.backdropFor(selectedConsole.id) else SettingsData.BACKDROP_DEFAULT
    val isCustom = activeVariant.startsWith(SettingsData.BACKDROP_CUSTOM_PREFIX)
    val accent = consoleStyle(selectedConsole).accent
    val localeLang = LocalConfiguration.current.locales.get(0)?.language ?: "en"

    SettingsSection(
        title = stringResource(R.string.supporter_backdrops_title),
        headerColor = SupporterGold
    ) {
        SettingSwitchRow(
            title = stringResource(R.string.supporter_backdrops_random),
            description = stringResource(R.string.supporter_backdrops_random_desc),
            checked = unlocked && settings.randomBackdropOnLaunch,
            enabled = unlocked,
            locked = !unlocked,
            onLockedClick = onLockedClick,
            onCheckedChange = { vm.setRandomBackdropOnLaunch(it) }
        )
        Spacer(Modifier.height(10.dp))
        Text(
            stringResource(R.string.supporter_backdrops_desc),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(10.dp))
        ChipFlowRow {
            consoles.forEach { console ->
                val isSelected = console.id == selectedConsole.id
                val chipAccent = consoleStyle(console).accent
                ChoiceChip(
                    label = console.shortName,
                    selected = isSelected,
                    onClick = { selectedConsoleId = console.id },
                    glyph = {
                        ConsoleIcon(
                            id = console.id,
                            tint = if (isSelected) chipAccent else MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                )
            }
        }
        Spacer(Modifier.height(12.dp))
        val presets = remember(selectedConsole.id) { consoleBackdropOptions(selectedConsole.id) }
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            presets.forEach { (variant, _) ->
                val isSelected = activeVariant == variant
                val shape = RoundedCornerShape(10.dp)
                val labelText = consoleBackdropName(selectedConsole.id, variant, localeLang)
                Box(
                    Modifier
                        .size(width = 128.dp, height = 74.dp)
                        .clip(shape)
                        .background(RetroInk)
                        .border(
                            width = if (isSelected) 2.2.dp else 1.dp,
                            color = if (isSelected) accent else MaterialTheme.colorScheme.outlineVariant,
                            shape = shape
                        )
                        .settingsFocus(shape, accent)
                        .clickable {
                            if (unlocked) vm.setConsoleBackdropPreset(selectedConsole.id, variant)
                            else onLockedClick()
                        }
                ) {
                    BackdropImage(
                        consoleId = selectedConsole.id,
                        modifier = Modifier.fillMaxSize(),
                        widthPx = 384,
                        variantOverride = variant
                    )
                    Box(
                        Modifier
                            .fillMaxSize()
                            .background(
                                Brush.verticalGradient(
                                    0.45f to Color.Transparent,
                                    1f to Color.Black.copy(alpha = 0.78f)
                                )
                            )
                    )
                    Row(
                        Modifier
                            .align(Alignment.BottomStart)
                            .fillMaxWidth()
                            .padding(horizontal = 7.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            labelText,
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        if (!unlocked) {
                            Icon(
                                Icons.Rounded.Lock,
                                contentDescription = stringResource(R.string.supporter_feature),
                                tint = Color.White.copy(alpha = 0.85f),
                                modifier = Modifier.size(13.dp)
                            )
                        } else if (isSelected) {
                            Icon(
                                Icons.Rounded.Check,
                                contentDescription = null,
                                tint = accent,
                                modifier = Modifier.size(14.dp)
                            )
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedButton(
                onClick = {
                    if (!unlocked) {
                        onLockedClick()
                    } else {
                        pendingUploadConsoleId = selectedConsole.id
                        runCatching { pickBackdrop.launch(arrayOf("image/*")) }
                            .onFailure { toast(context, R.string.file_picker_missing) }
                    }
                },
                modifier = Modifier.settingsFocus(RoundedCornerShape(12.dp)),
                shape = RoundedCornerShape(12.dp),
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
            ) {
                Icon(
                    if (unlocked) Icons.Rounded.Image else Icons.Rounded.Lock,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    stringResource(R.string.supporter_backdrops_upload),
                    style = MaterialTheme.typography.labelMedium
                )
            }
            if (isCustom && unlocked) {
                OutlinedButton(
                    onClick = { vm.clearCustomConsoleBackdrop(selectedConsole.id) },
                    modifier = Modifier.settingsFocus(RoundedCornerShape(12.dp)),
                    shape = RoundedCornerShape(12.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp)
                ) {
                    Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        stringResource(R.string.supporter_backdrops_reset),
                        style = MaterialTheme.typography.labelMedium
                    )
                }
            }
        }
        if (isCustom && unlocked) {
            Spacer(Modifier.height(8.dp))
            Text(
                stringResource(R.string.supporter_backdrops_custom_active),
                style = MaterialTheme.typography.labelSmall,
                color = accent,
                fontWeight = FontWeight.Medium
            )
        }
    }
}

/** Supporter visual effects, ambient particles, scanlines, and motion controls unified in Tab 0. */
@Composable
private fun SupporterEffectsSection(
    vm: AppViewModel,
    settings: SettingsData,
    onLockedClick: () -> Unit
) {
    val unlocked = settings.supporterUnlocked
    SettingsSection(
        title = stringResource(R.string.ui_effects_title),
        headerColor = SupporterRose
    ) {
        SettingSwitchRow(
            title = stringResource(R.string.cool_animations),
            description = stringResource(R.string.cool_animations_desc),
            checked = settings.coolAnimations,
            enabled = unlocked,
            locked = !unlocked,
            onLockedClick = onLockedClick,
            onCheckedChange = vm::setCoolAnimations,
        )
        SettingSwitchRow(
            title = stringResource(R.string.supporter_ambient_fx),
            description = stringResource(R.string.supporter_ambient_fx_desc),
            checked = settings.supporterAmbientFx,
            enabled = unlocked && settings.coolAnimations,
            locked = !unlocked,
            onLockedClick = onLockedClick,
            onCheckedChange = vm::setSupporterAmbientFx,
        )
        SettingSwitchRow(
            title = stringResource(R.string.ui_scanlines),
            description = stringResource(R.string.ui_scanlines_desc),
            checked = settings.uiScanlines,
            enabled = unlocked,
            locked = !unlocked,
            onLockedClick = onLockedClick,
            onCheckedChange = vm::setUiScanlines,
        )
        UiEffect.entries.forEach { effect ->
            val title = when (effect) {
                UiEffect.NAVIGATION -> R.string.ui_effect_navigation
                UiEffect.CONSOLE_DETAILS -> R.string.ui_effect_console
                UiEffect.CAROUSEL -> R.string.ui_effect_carousel
                UiEffect.BACKDROP_TRANSITION -> R.string.ui_effect_backdrop
                UiEffect.BACKDROP_MOTION -> R.string.ui_effect_idle
                UiEffect.FOCUS -> R.string.ui_effect_focus
                UiEffect.PLAYER -> R.string.ui_effect_player
                UiEffect.MINI_GAMES -> R.string.ui_effect_minigames
            }
            SettingSwitchRow(
                title = stringResource(title),
                description = "",
                checked = settings.isEffectEnabled(effect),
                enabled = unlocked && settings.coolAnimations,
                locked = !unlocked,
                onLockedClick = onLockedClick,
                onCheckedChange = { vm.setUiEffect(effect, it) },
            )
        }
    }
}

/** Supporter identity and the social corners: name, stats, showcase and the wall. */
@Composable
private fun SupporterMoreSection(
    settings: SettingsData,
    onLockedClick: () -> Unit,
    onStats: () -> Unit,
    onShowcase: () -> Unit,
    onSupporters: () -> Unit,
    onName: () -> Unit
) {
    val unlocked = settings.supporterUnlocked
    SettingsSection(
        title = stringResource(R.string.supporter_more),
        headerColor = SupporterViolet
    ) {
        if (unlocked) {
            SettingsActionRow(
                icon = Icons.Rounded.Star,
                label = settings.supporterName.ifBlank {
                    stringResource(R.string.supporter_name_title)
                },
                locked = false,
                onClick = onName
            )
        }
        SettingsActionRow(
            icon = Icons.Rounded.BarChart,
            label = stringResource(R.string.stats),
            locked = !unlocked,
            onLockedClick = onLockedClick,
            onClick = onStats
        )
        SettingsActionRow(
            icon = Icons.Rounded.Collections,
            label = stringResource(R.string.showcase),
            locked = !unlocked,
            onLockedClick = onLockedClick,
            onClick = onShowcase
        )
        SettingsActionRow(
            icon = Icons.Rounded.Favorite,
            label = stringResource(R.string.supporter_wall),
            locked = !unlocked,
            onLockedClick = onLockedClick,
            onClick = onSupporters
        )
    }
}

/** The one warm-coloured control in Settings; locked taps open the interface preview instead of toggling. */
@Composable
private fun SpecialStyleChip(
    label: String,
    selected: Boolean,
    locked: Boolean,
    onClick: () -> Unit
) {
    val transition = if (idleMotionAllowed()) {
        rememberInfiniteTransition(label = "specialStyle")
    } else {
        null
    }
    val glow = transition?.animateFloat(
        initialValue = 0.55f,
        targetValue = 0.85f,
        animationSpec = infiniteRepeatable(
            tween(1600, easing = FastOutSlowInEasing),
            RepeatMode.Reverse
        ),
        label = "specialStyleGlow"
    )?.value ?: 0.7f
    val shape = RoundedCornerShape(50)
    val lockedDescription = stringResource(R.string.supporter_feature)
    val isSelected = selected
    val selectedBrush = Brush.linearGradient(listOf(SupporterGold, SupporterRose, SupporterViolet))
    val idleBrush = Brush.linearGradient(
        listOf(SupporterRose.copy(alpha = 0.16f), SupporterViolet.copy(alpha = 0.16f))
    )
    Row(
        Modifier
            .heightIn(min = 36.dp)
            .clip(shape)
            .background(if (isSelected) selectedBrush else idleBrush)
            .border(
                1.4.dp,
                if (isSelected) Color.White.copy(alpha = glow) else SupporterRose.copy(alpha = glow),
                shape
            )
            // Unqualified `selected` here would resolve to the semantics property, not the argument.
            .semantics(mergeDescendants = true) {
                role = Role.Tab
                this.selected = isSelected
                if (locked) stateDescription = lockedDescription
            }
            .settingsFocus(shape, SupporterGold)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            if (locked) Icons.Rounded.Lock else Icons.Rounded.AutoAwesome,
            contentDescription = null,
            tint = if (selected) Color.White else SupporterGold,
            modifier = Modifier.size(15.dp)
        )
        Spacer(Modifier.width(6.dp))
        Text(
            label,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
            color = if (selected) Color.White else MaterialTheme.colorScheme.onSurface
        )
    }
}

@Composable
private fun PremiumPreviewDialog(
    vm: AppViewModel,
    supporterPrice: String?,
    featureHighlight: String? = null,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    com.retrobit.app.ui.components.SupporterUpgradeDialog(
        supporterPrice = supporterPrice,
        featureHighlight = featureHighlight,
        onBuy = { (context as? Activity)?.let { vm.purchaseSupporter(it) } },
        onDismiss = onDismiss,
        heroContent = { PremiumPreviewMock() }
    )
}

/** A vivid interactive showcase of the exclusive frontend: live console worlds, wordmarks, glow and selector. */
@Composable
private fun PremiumPreviewMock() {
    val consoles = remember {
        listOf("snes", "n64", "ps1", "genesis", "neogeo", "gba").mapNotNull { ConsoleCatalog.get(it) }
    }
    var index by remember { mutableIntStateOf(0) }
    val reducedMotion = LocalReducedMotion.current
    val config = LocalConfiguration.current
    val localeLang = config.locales[0].language
    // A short landscape phone or a 1080p TV dialog has far less vertical room than a portrait phone.
    val shortDialog = config.screenHeightDp < 520
    // The showcase is a display, not a control: it keeps cycling on its own, even with reduced motion,
    // so nothing inside the preview can hold D-pad focus away from the dialog's purchase button.
    LaunchedEffect(consoles.size) {
        while (consoles.size > 1) {
            delay(1300)
            index = (index + 1) % consoles.size
        }
    }
    val current = consoles[index]
    val currentStyle = consoleStyle(current)
    val kenBurns = if (reducedMotion) null else rememberInfiniteTransition(label = "previewZoom")
    val zoom = kenBurns?.animateFloat(
        initialValue = 1.0f,
        targetValue = 1.08f,
        animationSpec = infiniteRepeatable(
            animation = tween(5500, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "previewScale"
    )
    val glowPulse = kenBurns?.animateFloat(
        initialValue = 0.35f,
        targetValue = 0.78f,
        animationSpec = infiniteRepeatable(
            animation = tween(1800, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "previewGlow"
    )?.value ?: 0.55f
    val worldTitle = remember(current.id, localeLang) {
        consoleBackdropName(current.id, SettingsData.BACKDROP_DEFAULT, localeLang)
    }

    CompositionLocalProvider(LocalRetroTheme provides true) {
        Box(
            Modifier
                .fillMaxWidth()
                .height(if (shortDialog) 248.dp else 336.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(RetroInk)
                .border(
                    1.5.dp,
                    Brush.linearGradient(
                        listOf(
                            currentStyle.accent.copy(alpha = glowPulse),
                            Color.White.copy(alpha = 0.2f),
                            SupporterGold.copy(alpha = 0.55f)
                        )
                    ),
                    RoundedCornerShape(18.dp)
                )
        ) {
            AnimatedContent(
                targetState = index,
                transitionSpec = {
                    val ms = if (reducedMotion) 120 else 260
                    fadeIn(tween(ms)) togetherWith fadeOut(tween(ms))
                },
                label = "previewWorld",
                modifier = Modifier.fillMaxSize()
            ) { i ->
                BackdropImage(
                    consoles[i].id,
                    Modifier
                        .fillMaxSize()
                        .graphicsLayer { scaleX = zoom?.value ?: 1f; scaleY = scaleX },
                    widthPx = 1280
                )
            }
            // Dramatic cinematic vignette + console-tinted horizon glow
            Box(
                Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            0f to Color.Black.copy(alpha = 0.42f),
                            0.38f to Color.Transparent,
                            0.72f to Color.Black.copy(alpha = 0.58f),
                            1f to Color.Black.copy(alpha = 0.92f)
                        )
                    )
            )
            if (!LocalConstrained.current) Box(
                Modifier
                    .fillMaxSize()
                    .background(
                        Brush.radialGradient(
                            colors = listOf(
                                currentStyle.accent.copy(alpha = 0.24f * glowPulse),
                                Color.Transparent
                            ),
                            radius = 650f
                        )
                    )
            )
            // Top bar: Retrobit mark + era year pill
            Row(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "RETROBIT",
                    fontFamily = TechFont,
                    fontWeight = FontWeight.Black,
                    fontSize = 12.sp,
                    letterSpacing = 2.6.sp,
                    color = Color.White
                )
                Spacer(Modifier.weight(1f))
                Surface(
                    shape = RoundedCornerShape(50),
                    color = Color.Black.copy(alpha = 0.55f),
                    border = BorderStroke(1.dp, currentStyle.accent.copy(alpha = 0.65f))
                ) {
                    Row(
                        Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Box(
                            Modifier
                                .size(6.dp)
                                .clip(CircleShape)
                                .background(currentStyle.accent)
                        )
                        Text(
                            "${current.year} · ${current.maker.uppercase(java.util.Locale.ROOT)}",
                            fontFamily = TechFont,
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 1.sp,
                            color = Color.White
                        )
                    }
                }
            }
            // Hero center-left wordmark + curated world badge
            Column(
                Modifier
                    .align(Alignment.CenterStart)
                    .padding(start = 16.dp, end = 16.dp, bottom = 26.dp)
            ) {
                AnimatedContent(
                    targetState = index,
                    transitionSpec = {
                        val ms = if (reducedMotion) 0 else 200
                        fadeIn(tween(ms)) togetherWith fadeOut(tween(ms))
                    },
                    label = "previewHeroMark"
                ) { i ->
                    ConsoleWordmark(consoles[i], size = 24.sp, showStrip = true, alignEnd = false)
                }
                Spacer(Modifier.height(6.dp))
                Surface(
                    shape = RoundedCornerShape(50),
                    color = currentStyle.accent.copy(alpha = 0.22f),
                    border = BorderStroke(1.dp, currentStyle.accent.copy(alpha = 0.55f))
                ) {
                    Row(
                        Modifier.padding(horizontal = 9.dp, vertical = 3.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp)
                    ) {
                        Icon(
                            Icons.Rounded.AutoAwesome,
                            contentDescription = null,
                            tint = currentStyle.accent,
                            modifier = Modifier.size(11.dp)
                        )
                        Text(
                            worldTitle,
                            style = MaterialTheme.typography.labelSmall,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = Color.White,
                            maxLines = 1
                        )
                    }
                }
            }
            // Passive progress strip: it marks which world is showing but takes no input at all,
            // so the dialog's purchase button keeps the only focusable slot in this dialog.
            Row(
                Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .focusProperties { canFocus = false }
                    .padding(horizontal = 10.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                consoles.forEachIndexed { i, console ->
                    MiniConsoleCard(
                        console = console,
                        selected = i == index,
                        modifier = Modifier.weight(1f)
                    )
                }
            }
            val handheld = ConsoleCatalog.isHandheld(current.id)
            if (!LocalConstrained.current) Box(
                Modifier
                    .fillMaxSize()
                    .then(if (handheld) Modifier.lcdOverlay() else Modifier.crtOverlay(true))
            )
        }
    }
}

/** One slot of the preview's progress strip, echoing the home system cards. */
@Composable
private fun MiniConsoleCard(
    console: ConsoleInfo,
    selected: Boolean,
    modifier: Modifier = Modifier
) {
    val style = consoleStyle(console)
    val reducedMotion = LocalReducedMotion.current
    val scale = animateFloatAsState(
        if (selected) 1.07f else 0.94f,
        tween(if (reducedMotion) 0 else 240),
        label = "miniCardScale"
    )
    val shape = RoundedCornerShape(10.dp)
    Box(
        modifier
            .height(60.dp)
            .focusProperties { canFocus = false }
            .graphicsLayer { scaleX = scale.value; scaleY = scale.value }
            .clip(shape)
            .background(Color.Black)
            .border(
                if (selected) 2.dp else 1.dp,
                if (selected) style.accent else Color.White.copy(alpha = 0.16f),
                shape
            )
    ) {
        BackdropImage(console.id, Modifier.fillMaxSize(), widthPx = 320)
        Box(
            Modifier.fillMaxSize().background(
                Brush.verticalGradient(0f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.88f))
            )
        )
        if (selected) {
            Box(Modifier.fillMaxHeight().width(3.dp).background(style.accent))
        }
        Column(Modifier.align(Alignment.BottomStart).padding(start = 6.dp, bottom = 5.dp, end = 4.dp)) {
            ConsoleIcon(console.id, style.accent, Modifier.size(16.dp))
            Spacer(Modifier.height(2.dp))
            Text(
                console.shortName,
                fontSize = 8.5.sp,
                fontWeight = FontWeight.Bold,
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun SettingLabel(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.titleSmall,
        modifier = Modifier.padding(bottom = 7.dp)
    )
}
@Composable
private fun StorageLine(label: String, bytes: Long) {
    Row(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            formatBytes(bytes),
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Bold
        )
    }
}
/**
 * Stock Material3 chips report their state through `toggleable`, which UIAutomator sees as
 * checkable/checked with selected always false, and they keep the label as a separate
 * clickable=false node. This pill merges its descendants and publishes the real state instead.
 */
@Composable
private fun ChoiceChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    locked: Boolean = false,
    onLockedClick: () -> Unit = {},
    lockedHint: String? = null,
    glyph: @Composable (() -> Unit)? = null
) {
    val lockedDescription = stringResource(R.string.supporter_feature)
    val sounds = LocalUiSounds.current
    val scheme = MaterialTheme.colorScheme
    val isSelected = selected
    val interactive = enabled || locked
    val shape = OrionPill
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        modifier = modifier
            .heightIn(min = 36.dp)
            // The stock chip only tints when focused, which is invisible on an already selected chip.
            .settingsFocus(shape, enabled = interactive)
            .semantics(mergeDescendants = true) {
                role = Role.Tab
                this.selected = isSelected
                if (locked) stateDescription = lockedHint ?: lockedDescription
            }
            .clip(shape)
            .background(
                when {
                    isSelected && !locked -> scheme.secondaryContainer
                    else -> scheme.surfaceVariant.copy(alpha = 0.55f)
                }
            )
            .border(
                width = 1.dp,
                color = if (isSelected && !locked) scheme.onSecondaryContainer.copy(alpha = 0.35f)
                else scheme.outlineVariant.copy(alpha = 0.5f),
                shape = shape
            )
            // Locked choices stay in the D-pad focus chain without invoking the setting callback.
            .clickable(enabled = interactive) {
                if (locked) {
                    sounds.play(UiSound.Blocked)
                    onLockedClick()
                } else if (enabled) {
                    sounds.play(UiSound.Confirm)
                    onClick()
                }
            }
            .padding(horizontal = 14.dp, vertical = 9.dp)
    ) {
        if (glyph != null) {
            glyph()
        } else if (locked) {
            Icon(
                Icons.Rounded.Lock,
                null,
                Modifier.size(13.dp),
                tint = scheme.onSurfaceVariant.copy(alpha = 0.5f)
            )
        } else if (isSelected) {
            Icon(Icons.Rounded.Check, null, Modifier.size(15.dp), tint = scheme.onSecondaryContainer)
        }
        Text(
            label,
            style = MaterialTheme.typography.labelLarge,
            color = when {
                locked -> scheme.onSurfaceVariant.copy(alpha = 0.5f)
                isSelected -> scheme.onSecondaryContainer
                else -> scheme.onSurface
            }
        )
    }
}

@Composable
private fun OrionPalettePickerRow(
    selectedId: String,
    locked: Boolean = false,
    onLockedClick: () -> Unit = {},
    onLockedPreview: ((String, String, androidx.compose.ui.geometry.Offset) -> Unit)? = null,
    onPick: (String, androidx.compose.ui.geometry.Offset) -> Unit
) {
    val light = MaterialTheme.colorScheme.isLightSurface
    val sounds = LocalUiSounds.current
    val lockedDesc = stringResource(R.string.supporter_feature)
    LazyRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        contentPadding = PaddingValues(vertical = 4.dp)
    ) {
        items(ORION_PALETTES, key = { it.id }) { palette: OrionPalette ->
            val isSelected = palette.id == selectedId
            val itemLocked = locked && palette.id != SettingsData.PALETTE_ORION
            val center = remember { mutableStateOf(androidx.compose.ui.geometry.Offset.Zero) }
            val preview = if (light) palette.light else palette.dusk
            Column(
                modifier = Modifier
                    .trackCenter(center)
                    .settingsFocus(RoundedCornerShape(18.dp), preview.primary)
                    .clip(RoundedCornerShape(18.dp))
                    .background(
                        if (isSelected) MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.72f)
                        else MaterialTheme.colorScheme.surfaceContainerHigh.copy(alpha = if (itemLocked) 0.42f else 0.65f)
                    )
                    .border(
                        if (isSelected) 2.dp else 1.dp,
                        if (isSelected) preview.primary else MaterialTheme.colorScheme.outlineVariant.copy(alpha = if (itemLocked) 0.3f else 0.45f),
                        RoundedCornerShape(18.dp)
                    )
                    .semantics(mergeDescendants = true) {
                        contentDescription = palette.label
                        selected = isSelected
                        if (itemLocked) stateDescription = lockedDesc
                    }
                    .selectable(selected = isSelected, role = Role.RadioButton) {
                        if (locked) {
                            if (itemLocked && onLockedPreview != null) {
                                onLockedPreview(palette.id, palette.label, center.value)
                            } else {
                                sounds.play(UiSound.Blocked)
                                onLockedClick()
                            }
                        } else {
                            onPick(palette.id, center.value)
                        }
                    }
                    .padding(horizontal = 10.dp, vertical = 9.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                OrionMorphBadge(
                    step = if (isSelected) 2 else 0,
                    size = 44.dp,
                    containerColor = preview.surfaceContainerHighest,
                    shape = CircleShape
                ) {
                    Row(
                        Modifier
                            .size(26.dp)
                            .clip(CircleShape)
                            .graphicsLayer { alpha = if (itemLocked) 0.52f else 1f }
                    ) {
                        Box(Modifier.weight(1f).fillMaxHeight().background(palette.seedPrimary))
                        Box(Modifier.weight(1f).fillMaxHeight().background(palette.seedTertiary))
                    }
                    if (itemLocked) {
                        Box(
                            Modifier
                                .size(18.dp)
                                .clip(CircleShape)
                                .background(Color.Black.copy(alpha = 0.7f)),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                Icons.Rounded.Lock,
                                contentDescription = lockedDesc,
                                tint = Color.White.copy(alpha = 0.9f),
                                modifier = Modifier.size(11.dp)
                            )
                        }
                    } else if (isSelected) {
                        Box(
                            Modifier
                                .size(18.dp)
                                .clip(CircleShape)
                                .background(preview.primary),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                Icons.Rounded.Check,
                                contentDescription = null,
                                tint = preview.onPrimary,
                                modifier = Modifier.size(12.dp)
                            )
                        }
                    }
                }
                Spacer(Modifier.height(5.dp))
                Text(
                    palette.label,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                    color = when {
                        itemLocked -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.55f)
                        isSelected -> MaterialTheme.colorScheme.onSecondaryContainer
                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    maxLines = 1
                )
            }
        }
    }
}

/** Wrap on narrow screens; keep each choice group together in the D-pad focus search. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ChipFlowRow(modifier: Modifier = Modifier, content: @Composable FlowRowScope.() -> Unit) {
    // No focusGroup: inside a group, Down from a chip has no candidate but its right neighbour,
    // so the row below was skipped. As plain children the full-width row wins the search.
    FlowRow(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        // Mixed chip heights otherwise sit on different baselines within one wrapped lane.
        verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically),
        content = content
    )
}

/** One detected BIOS archive or file, shown as a compact card in the horizontal BIOS status row. */
private data class BiosCard(
    val system: String,
    val file: String,
    val installed: Boolean,
    val entries: Int,
    val bytes: Long,
    val missing: List<String>
)

@Composable
private fun BiosStatusCard(card: BiosCard) {
    val scheme = MaterialTheme.colorScheme
    val state = stringResource(
        if (card.installed) R.string.bios_status_installed else R.string.bios_status_missing
    )
    val shape = RoundedCornerShape(12.dp)
    val tone = if (card.installed) scheme.primary else scheme.error
    Surface(
        shape = shape,
        color = scheme.surfaceVariant.copy(alpha = 0.45f),
        border = BorderStroke(1.dp, tone.copy(alpha = 0.4f)),
        modifier = Modifier
            .widthIn(min = 168.dp, max = 230.dp)
            .settingsFocus(shape, tone)
    ) {
        Column(Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
            Text(
                "${card.system} · ${card.file}",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold,
                color = scheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                state,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = tone
            )
            if (card.entries > 0) {
                Text(
                    "${card.entries} · ${formatBytes(card.bytes)}",
                    style = MaterialTheme.typography.labelSmall,
                    color = scheme.onSurfaceVariant
                )
            }
            if (card.missing.isNotEmpty()) {
                Text(
                    card.missing.joinToString(", "),
                    style = MaterialTheme.typography.labelSmall,
                    color = scheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun SupporterThemeChip(
    settings: SettingsData,
    themeId: String,
    @StringRes labelRes: Int,
    vm: AppViewModel,
    onLockedClick: () -> Unit
) {
    val themeReveal = LocalThemeReveal.current
    val sounds = LocalUiSounds.current
    val center = remember { mutableStateOf(androidx.compose.ui.geometry.Offset.Zero) }
    val labelText = stringResource(labelRes)
    val isSelected = settings.effectiveTheme == themeId
    ChoiceChip(
        label = labelText,
        selected = isSelected,
        modifier = Modifier
            .trackCenter(center)
            .semantics {
                contentDescription = labelText
                selected = isSelected
            },
        onClick = {
            sounds.play(UiSound.ThemeSwitch)
            if (themeReveal != null) {
                themeReveal.run(center.value) { vm.setTheme(themeId) }
            } else {
                vm.setTheme(themeId)
            }
        },
        enabled = settings.supporterUnlocked,
        locked = !settings.supporterUnlocked,
        onLockedClick = {
            sounds.play(UiSound.ThemeSwitch)
            if (themeReveal != null) {
                themeReveal.run(center.value) { vm.startLiveThemePreview(themeId, labelText) }
            } else {
                vm.startLiveThemePreview(themeId, labelText)
            }
        }
    )
}

@Composable
private fun ShaderPackChip(
    settings: SettingsData,
    shaderId: String,
    @StringRes labelRes: Int,
    vm: AppViewModel,
    onLockedClick: () -> Unit
) {
    ChoiceChip(
        label = stringResource(labelRes),
        selected = settings.defaultShader == shaderId,
        onClick = { vm.setDefaultShader(shaderId) },
        enabled = settings.supporterUnlocked,
        locked = !settings.supporterUnlocked,
        onLockedClick = onLockedClick
    )
}
@Composable
private fun EmulatorRow(
    label: String,
    detail: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .settingsFocus(RoundedCornerShape(12.dp))
            .semantics(mergeDescendants = true) { role = Role.RadioButton }
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        RadioButton(selected = selected, onClick = null)
        Column(Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.bodyMedium)
            Text(
                detail,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1
            )
        }
    }
}
