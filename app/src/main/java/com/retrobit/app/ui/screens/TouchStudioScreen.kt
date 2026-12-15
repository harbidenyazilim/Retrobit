package com.retrobit.app.ui.screens

import android.widget.Toast
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.material3.TextButton
import androidx.compose.ui.platform.LocalConfiguration
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.retrobit.app.AppViewModel
import com.retrobit.app.R
import com.retrobit.app.data.ConsoleCatalog
import com.retrobit.app.data.SettingsData
import com.retrobit.app.data.TouchElementIds
import com.retrobit.app.data.TouchElementPref
import com.retrobit.app.data.TouchLayoutFile
import com.retrobit.app.data.TouchLayoutProfiles
import com.retrobit.app.data.TouchLayoutStore
import com.retrobit.app.data.TouchOrientationLayout
import com.retrobit.app.ui.components.LocalIsTv
import com.retrobit.app.ui.components.RetroChip
import com.retrobit.app.ui.components.ScreenHeader
import com.retrobit.app.ui.player.TouchPadEdit
import com.retrobit.app.ui.player.TouchPadPreview
import com.retrobit.app.ui.player.touchPadGroups
import com.retrobit.app.ui.player.touchPadElementIds
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlin.math.roundToInt

private val studioJson = Json {
    ignoreUnknownKeys = true
    encodeDefaults = true
}

/** Touch-only console gallery and editor with portrait and landscape previews. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TouchStudioScreen(
    vm: AppViewModel,
    isTr: Boolean,
    onBack: () -> Unit
) {
    if (LocalIsTv.current) {
        LaunchedEffect(Unit) { onBack() }
        return
    }
    val settings by vm.settings.collectAsStateWithLifecycle()
    val supporterPrice by vm.supporterPrice.collectAsStateWithLifecycle()
    val library by vm.library.collectAsStateWithLifecycle()
    val context = androidx.compose.ui.platform.LocalContext.current
    var previewSkin by rememberSaveable { mutableStateOf<String?>(null) }
    var showUpgradeDialog by remember { mutableStateOf(false) }
    LaunchedEffect(settings.supporterUnlocked) {
        if (settings.supporterUnlocked) previewSkin = null
    }
    val lastConsole = remember(library) {
        library.filter { it.lastPlayedAt > 0 }.maxByOrNull { it.lastPlayedAt }?.consoleId
    }
    var consoleId by rememberSaveable { mutableStateOf(lastConsole ?: "nes") }
    var portrait by rememberSaveable { mutableStateOf(false) }
    var editing by rememberSaveable { mutableStateOf(false) }
    val console = ConsoleCatalog.get(consoleId)
    val accent = Color(console?.color ?: 0xFF64748B)
    val preset = settings.touchPreset(consoleId)
    val romName = remember(library, consoleId) {
        library.filter { it.consoleId == consoleId }
            .maxByOrNull { it.lastPlayedAt }?.let { it.pendingEntry ?: it.fileName }
            ?: if (consoleId == "gb") "preview.gbc" else ""
    }
    val listState = rememberLazyListState()

    BackHandler(enabled = editing) { editing = false }

    Box(Modifier.fillMaxSize()) {
        if (!editing) {
            LazyColumn(state = listState, modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 30.dp)) {
                item { ScreenHeader(stringResource(R.string.touch_studio_title), onBack = onBack) }
                item {
                    ConsoleSection(consoleId, isTr, { consoleId = it },
                        Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
                }
                item {
                    Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(console?.localizedName(isTr) ?: consoleId, style = MaterialTheme.typography.titleLarge)
                        val skinOptions = listOf(
                            SettingsData.TOUCH_THEME_MINIMAL to R.string.touch_skin_minimal,
                            SettingsData.TOUCH_THEME_CONSOLE to R.string.touch_skin_console,
                            SettingsData.TOUCH_THEME_CONSOLE2 to R.string.touch_skin_console2,
                            SettingsData.TOUCH_THEME_ARCADE to R.string.touch_skin_arcade,
                            SettingsData.TOUCH_THEME_NEON to R.string.touch_skin_neon,
                            SettingsData.TOUCH_THEME_MATTE to R.string.touch_skin_matte
                        )
                        val activeTouchSkin = previewSkin ?: settings.touchThemeFor(consoleId)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            skinOptions.forEach { (theme, label) ->
                                val locked = theme != SettingsData.TOUCH_THEME_MINIMAL && !settings.supporterUnlocked
                                RetroChip((if (locked) "🔒 " else "") + stringResource(label), activeTouchSkin == theme, accent, {
                                    if (locked) {
                                        previewSkin = if (previewSkin == theme) null else theme
                                    } else {
                                        previewSkin = null
                                        vm.setConsoleTouchTheme(consoleId, theme)
                                    }
                                })
                            }
                        }
                        if (previewSkin != null && !settings.supporterUnlocked) {
                            val previewLabelRes = skinOptions.firstOrNull { it.first == previewSkin }?.second ?: R.string.touch_skin_console
                            val previewLabel = stringResource(previewLabelRes)
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = Color(0xFF9B7BFF).copy(alpha = 0.14f),
                                border = androidx.compose.foundation.BorderStroke(1.dp, Color(0xFF9B7BFF).copy(alpha = 0.45f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Text(
                                        stringResource(R.string.supporter_preview_skin_banner, previewLabel),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        modifier = Modifier.weight(1f)
                                    )
                                    androidx.compose.material3.Button(
                                        onClick = { showUpgradeDialog = true },
                                        shape = RoundedCornerShape(10.dp),
                                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
                                        modifier = Modifier.height(32.dp)
                                    ) {
                                        Text(
                                            supporterPrice?.let { "$it · ${stringResource(R.string.supporter_live_preview_unlock)}" }
                                                ?: stringResource(R.string.supporter_live_preview_unlock),
                                            style = MaterialTheme.typography.labelSmall
                                        )
                                    }
                                }
                            }
                        }
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.Bottom) {
                            listOf(true, false).forEach { upright ->
                                val custom = settings.touchLayout(consoleId, upright)
                                val label = stringResource(if (upright) R.string.touch_studio_portrait else R.string.touch_studio_landscape)
                                val shape = RoundedCornerShape(12.dp)
                                Column(Modifier.weight(if (upright) 0.85f else 1.55f)
                                    .clip(shape).background(Color(0xFF121621))
                                    .border(1.dp, if (portrait == upright) accent else Color.DarkGray, shape)
                                    .clickable { portrait = upright; editing = true }.padding(8.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally) {
                                    EditorPreview(consoleId, romName, preset, settings, upright, custom, null,
                                        Modifier.fillMaxWidth().height(156.dp), themeOverride = previewSkin)
                                    Text(if (custom.isEmpty) label else stringResource(R.string.pad_edited, label),
                                        style = MaterialTheme.typography.labelMedium, color = Color.White)
                                }
                            }
                        }
                        if (touchProfileOptions(consoleId, romName).isNotEmpty()) {
                            Text(stringResource(R.string.touch_studio_orientation), style = MaterialTheme.typography.titleSmall)
                            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                listOf(false, true).forEach { upright ->
                                    RetroChip(stringResource(if (upright) R.string.touch_studio_portrait else R.string.touch_studio_landscape),
                                        portrait == upright, accent, { portrait = upright })
                                }
                            }
                            ProfileSection(consoleId, romName, settings.touchLayout(consoleId, portrait).profile, accent) { profile ->
                                vm.setTouchLayout(consoleId, portrait, settings.touchLayout(consoleId, portrait).copy(profile = profile))
                            }
                        }
                        RetroChip(stringResource(R.string.pad_customize), true, accent, { editing = true })
                        PresetSection(preset, accent, { vm.setTouchPreset(consoleId, it) })
                    }
                }
            }
        } else {
            TouchLayoutEditor(
                consoleId = consoleId,
                consoleName = console?.localizedName(isTr) ?: consoleId,
                romName = romName,
                portrait = portrait,
                settings = settings,
                accent = accent,
                initial = settings.touchLayout(consoleId, portrait),
                onPortraitChange = { portrait = it },
                onSave = { elements ->
                    vm.setTouchLayout(consoleId, portrait, elements)
                },
                onClose = { editing = false }
            )
        }
        if (showUpgradeDialog) {
            val highlightRes = when (previewSkin) {
                SettingsData.TOUCH_THEME_CONSOLE -> R.string.touch_skin_console
                SettingsData.TOUCH_THEME_CONSOLE2 -> R.string.touch_skin_console2
                SettingsData.TOUCH_THEME_ARCADE -> R.string.touch_skin_arcade
                SettingsData.TOUCH_THEME_NEON -> R.string.touch_skin_neon
                SettingsData.TOUCH_THEME_MATTE -> R.string.touch_skin_matte
                else -> R.string.settings_touch_skin
            }
            com.retrobit.app.ui.components.SupporterUpgradeDialog(
                supporterPrice = supporterPrice,
                featureHighlight = stringResource(highlightRes),
                onBuy = { (context as? android.app.Activity)?.let { vm.purchaseSupporter(it) } },
                onDismiss = { showUpgradeDialog = false }
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun TouchLayoutEditor(
    consoleId: String,
    consoleName: String,
    romName: String,
    portrait: Boolean,
    settings: SettingsData,
    accent: Color,
    initial: TouchOrientationLayout,
    onPortraitChange: (Boolean) -> Unit,
    onSave: (TouchOrientationLayout) -> Unit,
    onClose: () -> Unit
) {
    if (LocalIsTv.current) {
        LaunchedEffect(Unit) { onClose() }
        return
    }
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var inspector by rememberSaveable { mutableStateOf(false) }
    var draft by remember(consoleId, portrait) { mutableStateOf(initial) }
    val elementIds = remember(consoleId, romName, draft.enabledButtons, draft.profile) {
        val present = touchPadElementIds(consoleId, romName, draft.enabledButtons, draft.profile)
        val ordered = listOf(
            TouchElementIds.SCREEN, TouchElementIds.QUICK_SAVE, TouchElementIds.QUICK_LOAD,
            TouchElementIds.DPAD,
            TouchElementIds.STICK,
            TouchElementIds.LEFT,
            TouchElementIds.RIGHT,
            TouchElementIds.CENTER,
            TouchElementIds.FACE,
            TouchElementIds.RIGHT_STICK, TouchElementIds.MENU, TouchElementIds.EXIT
        ).filter { it in present }
        ordered + present.filter { it.startsWith("face.") || it.startsWith("key.") }.sorted()
    }
    var selected by remember(consoleId, portrait) { mutableStateOf(elementIds.firstOrNull()) }

    fun persist() { onSave(draft.sanitized()) }

    fun updatePref(id: String, block: (TouchElementPref) -> TouchElementPref) {
        val updated = block(draft.pref(id)).sanitized()
        draft = draft.copy(elements = if (updated.isDefault) draft.elements - id else draft.elements + (id to updated))
    }

    fun close() {
        persist()
        onClose()
    }

    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            val payload = studioJson.encodeToString(
                TouchLayoutFile.serializer(),
                TouchLayoutFile(
                    consoleId = consoleId,
                    portrait = portrait,
                    buttonScale = draft.buttonScale, opacity = draft.opacity, deckFraction = draft.deckFraction,
                    elements = draft.elements, enabledButtons = draft.enabledButtons, profile = draft.profile
                )
            )
            scope.launch {
                val ok = withContext(Dispatchers.IO) {
                    runCatching {
                        context.contentResolver.openOutputStream(uri)?.use {
                            it.write(payload.toByteArray())
                        } != null
                    }.getOrDefault(false)
                }
                Toast.makeText(
                    context,
                    if (ok) R.string.touch_editor_export_ok else R.string.touch_editor_export_fail,
                    Toast.LENGTH_SHORT
                ).show()
            }
        }
    }

    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val file = withContext(Dispatchers.IO) {
                    runCatching {
                        val text = context.contentResolver.openInputStream(uri)
                            ?.use { input ->
                                val bytes = ByteArray(256 * 1024 + 1)
                                var count = 0
                                while (count < bytes.size) {
                                    val read = input.read(bytes, count, bytes.size - count)
                                    if (read < 0) break
                                    count += read
                                }
                                check(count < bytes.size)
                                bytes.decodeToString(0, count)
                            }
                        if (text == null) null
                        else studioJson.decodeFromString(TouchLayoutFile.serializer(), text)
                    }.getOrNull()
                }
                val valid = file?.takeIf {
                    it.version == TouchLayoutStore.CURRENT_VERSION && it.consoleId == consoleId && it.portrait == portrait
                }
                if (valid == null) {
                    Toast.makeText(context, R.string.touch_editor_import_fail, Toast.LENGTH_SHORT).show()
                } else {
                    val imported = TouchOrientationLayout(
                        valid.elements, valid.buttonScale, valid.opacity, valid.deckFraction, valid.enabledButtons, valid.profile
                    ).sanitized()
                    draft = imported
                    selected = TouchElementIds.SCREEN
                    onSave(imported)
                    Toast.makeText(context, R.string.touch_editor_import_ok, Toast.LENGTH_SHORT).show()
                }
            }
        }
    }

    val padGroups = remember(consoleId, romName, draft.profile) { touchPadGroups(consoleId, romName, draft.profile) }
    var dragging by remember { mutableStateOf<String?>(null) }
    val edit = TouchPadEdit(
        selected = selected,
        accent = accent,
        onSelect = { selected = it },
        onDragStart = { id ->
            dragging = selected?.takeIf { padGroups[id] == it } ?: id
            selected = dragging
        },
        onDrag = { id, dx, dy ->
            updatePref(dragging ?: id) { it.copy(dx = it.dx + dx, dy = it.dy + dy) }
        },
        onDragEnd = { dragging = null; persist() }
    )
    val pref = selected?.let { draft.pref(it) } ?: TouchElementPref()
    BackHandler { if (inspector) inspector = false else close() }
    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background,
        contentColor = MaterialTheme.colorScheme.onBackground) {
        Column(Modifier.fillMaxSize()) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween) {
                TextButton(onClick = { persist(); onPortraitChange(!portrait) }) {
                    Text(stringResource(if (portrait) R.string.touch_studio_portrait else R.string.touch_studio_landscape))
                }
                TextButton(onClick = { inspector = !inspector }) {
                    Text(stringResource(if (inspector) R.string.touch_studio_preview else R.string.pad_options))
                }
                TextButton(onClick = { close() }) { Text(stringResource(R.string.touch_editor_done)) }
            }
            BoxWithConstraints(Modifier.fillMaxWidth().weight(1f)) {
                EditorPreview(consoleId, romName, settings.touchPreset(consoleId), settings, portrait, draft, edit,
                    Modifier.fillMaxSize().padding(4.dp))
                if (!inspector && selected != null) {
                    Surface(Modifier.align(Alignment.BottomCenter).widthIn(max = 440.dp).padding(8.dp),
                        shape = RoundedCornerShape(18.dp), color = MaterialTheme.colorScheme.surface.copy(alpha = 0.96f)) {
                        Row(Modifier.padding(horizontal = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Text(elementLabel(selected!!), style = MaterialTheme.typography.labelSmall)
                            Slider(value = pref.scale.coerceAtMost(if (selected == TouchElementIds.SCREEN) 1f else 1.5f), onValueChange = { v ->
                                selected?.let { id -> updatePref(id) { it.copy(scale = v) } }
                            }, valueRange = 0.7f..(if (selected == TouchElementIds.SCREEN) 1f else 1.5f), onValueChangeFinished = { persist() },
                                modifier = Modifier.weight(1f).padding(horizontal = 8.dp))
                            TextButton(onClick = {
                                selected?.let { draft = draft.copy(elements = draft.elements - it); persist() }
                            }) { Text(stringResource(R.string.touch_editor_reset_element)) }
                        }
                    }
                }
                if (inspector) Surface(Modifier.align(Alignment.TopCenter).widthIn(max = 480.dp)
                    .heightIn(max = maxHeight * 0.86f).padding(8.dp),
                    shape = RoundedCornerShape(22.dp), color = MaterialTheme.colorScheme.surface.copy(alpha = 0.97f)) {
                Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp)) {
                    Text(consoleName, style = MaterialTheme.typography.titleLarge)
                    ProfileSection(consoleId, romName, draft.profile, accent) { profile ->
                        draft = draft.copy(profile = profile)
                        selected = TouchElementIds.SCREEN
                        dragging = null
                        persist()
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        TouchElementIds.OPTIONAL.filter { it != TouchElementIds.FAST_FORWARD }.forEach { id ->
                            RetroChip(label = elementLabel(id), selected = id in draft.enabledButtons, accent = accent,
                                onClick = {
                                    val enabled = id !in draft.enabledButtons
                                    draft = draft.copy(enabledButtons = if (enabled) draft.enabledButtons + id else draft.enabledButtons - id,
                                        elements = if (enabled) draft.elements else draft.elements - id)
                                    selected = if (enabled) id else TouchElementIds.SCREEN
                                    persist()
                                })
                        }
                    }
                    SliderRow(stringResource(R.string.settings_touch_size), draft.buttonScale, 0.7f..1.3f, true,
                        { draft = draft.copy(buttonScale = it) }, { persist() })
                    SliderRow(stringResource(R.string.settings_touch_opacity), draft.opacity, 0.3f..1f, true,
                        { draft = draft.copy(opacity = it) }, { persist() })
                    if (portrait) SliderRow(stringResource(R.string.pad_deck_height), draft.deckFraction,
                        0.30f..0.58f, true, { draft = draft.copy(deckFraction = it) }, { persist() })
                    EditorControls(portrait, accent, elementIds, selected, pref, { selected = it; inspector = false },
                        { persist(); onPortraitChange(it) },
                        { v -> selected?.let { id -> updatePref(id) { it.copy(scale = v) } } }, { persist() },
                        { v -> selected?.let { id -> updatePref(id) { it.copy(alpha = v) } } }, { persist() },
                        onResetElement = { selected?.let { draft = draft.copy(elements = draft.elements - it); persist() } },
                        onResetAll = { draft = TouchOrientationLayout(); selected = TouchElementIds.SCREEN; dragging = null; persist() },
                        onImport = { importLauncher.launch(arrayOf("application/json", "text/plain")) },
                        onExport = {
                            persist()
                            val direction = if (portrait) "portrait" else "landscape"
                            exportLauncher.launch("retrobit-touch-$consoleId-$direction.json")
                        }, onDone = { close() })
                }
                }
            }
        }
    }
}

@Composable
private fun EditorPreview(
    consoleId: String,
    romName: String,
    preset: String,
    settings: SettingsData,
    portrait: Boolean,
    custom: TouchOrientationLayout,
    edit: TouchPadEdit?,
    modifier: Modifier = Modifier,
    themeOverride: String? = null
) {
    BoxWithConstraints(modifier, contentAlignment = Alignment.Center) {
        val window = LocalConfiguration.current
        val ratioShort = minOf(window.screenWidthDp, window.screenHeightDp).coerceAtLeast(1).toFloat() /
            maxOf(window.screenWidthDp, window.screenHeightDp).coerceAtLeast(1)
        val ratio = if (portrait) ratioShort else 1f / ratioShort
        val width = minOf(maxWidth, maxHeight * ratio)
        Box(
            Modifier
                .width(width)
                .aspectRatio(ratio)
                .clip(RoundedCornerShape(14.dp))
                .background(Color(0xFF11151C))
        ) {
            TouchPadPreview(
                consoleId = consoleId,
                romName = romName,
                preset = preset,
                sizeSetting = settings.touchSize,
                opacitySetting = settings.touchOpacity,
                themeSetting = themeOverride ?: settings.touchThemeFor(consoleId),
                portrait = portrait,
                custom = custom,
                sensitivity = settings.touchSensitivity,
                edit = edit,
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}

private fun touchProfileOptions(consoleId: String, romName: String): List<Pair<String, Int>> = when {
    consoleId == "ps1" -> listOf(
        TouchLayoutProfiles.DIGITAL to R.string.pad_profile_digital,
        "" to R.string.pad_profile_dual_analog
    )
    consoleId == "genesis" && !romName.endsWith(".sms", true) && !romName.endsWith(".gg", true) -> listOf(
        TouchLayoutProfiles.THREE_BUTTON to R.string.pad_profile_three_buttons,
        "" to R.string.pad_profile_six_buttons
    )
    else -> emptyList()
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ProfileSection(
    consoleId: String, romName: String, profile: String, accent: Color, onSelect: (String) -> Unit
) {
    val options = touchProfileOptions(consoleId, romName)
    if (options.isEmpty()) return
    val active = profile.takeIf { value -> options.any { it.first == value } } ?: ""
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        options.forEach { (id, label) ->
            RetroChip(stringResource(label), active == id, accent, { onSelect(id) })
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EditorControls(
    portrait: Boolean,
    accent: Color,
    elementIds: List<String>,
    selected: String?,
    pref: TouchElementPref,
    onSelect: (String) -> Unit,
    onPortraitChange: (Boolean) -> Unit,
    onScale: (Float) -> Unit,
    onScaleFinished: () -> Unit,
    onAlpha: (Float) -> Unit,
    onAlphaFinished: () -> Unit,
    onResetElement: () -> Unit,
    onResetAll: () -> Unit,
    onImport: () -> Unit,
    onExport: () -> Unit,
    onDone: () -> Unit
) {
    Column(Modifier.fillMaxWidth()) {
        Text(
            stringResource(R.string.touch_studio_orientation),
            style = MaterialTheme.typography.titleSmall
        )
        FlowRow(
            modifier = Modifier.padding(top = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            RetroChip(
                label = stringResource(R.string.touch_studio_landscape),
                selected = !portrait,
                accent = accent,
                onClick = { onPortraitChange(false) }
            )
            RetroChip(
                label = stringResource(R.string.touch_studio_portrait),
                selected = portrait,
                accent = accent,
                onClick = { onPortraitChange(true) }
            )
        }

        Text(
            stringResource(R.string.touch_editor_element),
            style = MaterialTheme.typography.titleSmall,
            modifier = Modifier.padding(top = 14.dp)
        )
        FlowRow(
            modifier = Modifier.padding(top = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            elementIds.forEach { id ->
                RetroChip(
                    label = elementLabel(id),
                    selected = selected == id,
                    accent = accent,
                    onClick = { onSelect(id) }
                )
            }
        }

        SliderRow(
            label = stringResource(R.string.touch_editor_size),
            value = pref.scale.coerceAtMost(if (selected == TouchElementIds.SCREEN) 1f else 1.5f),
            range = 0.7f..(if (selected == TouchElementIds.SCREEN) 1f else 1.5f),
            enabled = selected != null,
            onChange = onScale,
            onFinished = onScaleFinished
        )
        SliderRow(
            label = stringResource(R.string.touch_editor_opacity),
            value = pref.alpha,
            range = 0.2f..1f,
            enabled = selected != null && selected != TouchElementIds.SCREEN,
            onChange = onAlpha,
            onFinished = onAlphaFinished
        )

        FlowRow(
            modifier = Modifier.padding(top = 10.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            RetroChip(
                label = stringResource(R.string.touch_editor_reset_element),
                selected = false,
                accent = accent,
                onClick = onResetElement
            )
            RetroChip(
                label = stringResource(R.string.touch_editor_reset_all),
                selected = false,
                accent = accent,
                onClick = onResetAll
            )
        }
        FlowRow(
            modifier = Modifier.padding(top = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            RetroChip(
                label = stringResource(R.string.touch_editor_import),
                selected = false,
                accent = accent,
                onClick = onImport
            )
            RetroChip(
                label = stringResource(R.string.touch_editor_export),
                selected = false,
                accent = accent,
                onClick = onExport
            )
            RetroChip(
                label = stringResource(R.string.touch_editor_done),
                selected = true,
                accent = accent,
                onClick = onDone
            )
        }
    }
}

@Composable
private fun SliderRow(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    enabled: Boolean,
    onChange: (Float) -> Unit,
    onFinished: () -> Unit
) {
    Column(Modifier.padding(top = 10.dp)) {
        Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
            Text(label, style = MaterialTheme.typography.labelMedium)
            Text(
                "${(value * 100).roundToInt()}%",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Slider(
            value = value,
            onValueChange = onChange,
            onValueChangeFinished = onFinished,
            valueRange = range,
            enabled = enabled,
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
private fun elementLabel(id: String): String {
    if (id.startsWith("key.")) return id.removePrefix("key.")
    if (id.startsWith("face.")) return when (val label = id.removePrefix("face.")) {
        "ps_triangle" -> "△"
        "ps_circle" -> "○"
        "ps_cross" -> "×"
        "ps_square" -> "□"
        else -> label
    }
    val res = when (id) {
        TouchElementIds.SCREEN -> R.string.pad_screen
        TouchElementIds.QUICK_SAVE -> R.string.pad_quick_save
        TouchElementIds.QUICK_LOAD -> R.string.pad_quick_load
        TouchElementIds.DPAD -> R.string.touch_editor_part_dpad
        TouchElementIds.MENU -> R.string.hint_menu
        TouchElementIds.EXIT -> R.string.player_exit
        TouchElementIds.RIGHT_STICK -> R.string.pad_right_stick
        TouchElementIds.STICK -> R.string.touch_editor_part_stick
        TouchElementIds.LEFT -> R.string.touch_editor_part_left
        TouchElementIds.RIGHT -> R.string.touch_editor_part_right
        TouchElementIds.FACE -> R.string.touch_editor_part_face
        TouchElementIds.CENTER -> R.string.touch_editor_part_center
        else -> 0
    }
    return if (res == 0) id else stringResource(res)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ConsoleSection(
    consoleId: String,
    isTr: Boolean,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier.fillMaxWidth()) {
        Text(
            stringResource(R.string.touch_studio_console),
            style = MaterialTheme.typography.titleSmall
        )
        FlowRow(
            modifier = Modifier.padding(top = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            ConsoleCatalog.consoles.forEach { info ->
                RetroChip(
                    label = info.localizedName(isTr),
                    selected = info.id == consoleId,
                    accent = Color(info.color),
                    onClick = { onSelect(info.id) }
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PresetSection(
    preset: String,
    accent: Color,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier.fillMaxWidth()) {
        Text(
            stringResource(R.string.touch_studio_preset),
            style = MaterialTheme.typography.titleSmall
        )
        FlowRow(
            modifier = Modifier.padding(top = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            listOf(
                SettingsData.TOUCH_PRESET_CLASSIC to R.string.touch_studio_preset_classic,
                SettingsData.TOUCH_PRESET_MIRROR to R.string.touch_studio_preset_mirror,
                SettingsData.TOUCH_PRESET_INSET to R.string.touch_studio_preset_inset
            ).forEach { (id, label) ->
                RetroChip(
                    label = stringResource(label),
                    selected = preset == id,
                    accent = accent,
                    onClick = { onSelect(id) }
                )
            }
        }
        Text(
            stringResource(
                when (preset) {
                    SettingsData.TOUCH_PRESET_MIRROR -> R.string.touch_studio_preset_mirror_desc
                    SettingsData.TOUCH_PRESET_INSET -> R.string.touch_studio_preset_inset_desc
                    else -> R.string.touch_studio_preset_classic_desc
                }
            ),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 8.dp)
        )
    }
}
