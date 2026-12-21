package com.retrobit.app.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.VideoLibrary
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.retrobit.app.AppViewModel
import com.retrobit.app.R
import com.retrobit.app.data.SettingsData
import com.retrobit.app.ui.components.LocalIsTv
import com.retrobit.app.ui.components.LocalPadUse
import com.retrobit.app.ui.components.deviceLayout
import com.retrobit.app.ui.components.LocalSafeArea
import com.retrobit.app.ui.components.RequestFocusOnWindowFocus
import com.retrobit.app.ui.components.RomZipImportCard
import com.retrobit.app.ui.components.rememberImportLauncher
import com.retrobit.app.ui.components.rememberRomZipLauncher
import com.retrobit.app.ui.components.tvFocus

@Composable
fun SetupScreen(vm: AppViewModel, onCustomCatalog: () -> Unit) {
    val isTv = LocalIsTv.current
    val importing by vm.importing.collectAsStateWithLifecycle()
    val pickZip = rememberRomZipLauncher(vm)
    val pickFiles = rememberImportLauncher(vm)
    val zipFocusRequester = remember { FocusRequester() }
    RequestFocusOnWindowFocus(zipFocusRequester)

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background,
        contentColor = MaterialTheme.colorScheme.onBackground
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(LocalSafeArea.current)
        ) {
            val landscape = maxWidth > maxHeight
            val compact = landscape &&
                (maxHeight < 600.dp || LocalDensity.current.fontScale > 1.15f)

            if (landscape) {
                val actionsScroll = rememberScrollState()
                Row(
                    modifier = Modifier.fillMaxSize(),
                    horizontalArrangement = Arrangement.spacedBy(if (isTv) 24.dp else 16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(
                        modifier = Modifier.weight(0.42f).fillMaxHeight().verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(
                            if (compact) 12.dp else 20.dp,
                            Alignment.CenterVertically
                        )
                    ) {
                        SetupIntroduction(landscape = true, compact = compact, isTv = isTv)
                        SetupPreferences(vm = vm, landscape = true)
                    }
                    SetupImportActions(
                        pickZip = pickZip,
                        pickFiles = pickFiles,
                        onCustomCatalog = onCustomCatalog,
                        onSkip = { vm.completeOnboarding() },
                        importing = importing,
                        zipFocusRequester = zipFocusRequester,
                        modifier = Modifier
                            .weight(0.58f)
                            .fillMaxHeight()
                            .verticalScroll(
                                state = actionsScroll,
                                enabled = actionsScroll.maxValue > 0
                            )
                    )
                }
            } else {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .verticalScroll(rememberScrollState()),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(20.dp)
                ) {
                    Column(
                        modifier = Modifier.widthIn(max = 440.dp).fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(20.dp)
                    ) {
                        SetupIntroduction(landscape = false, compact = false, isTv = isTv)
                        SetupImportActions(
                            pickZip = pickZip,
                            pickFiles = pickFiles,
                            onCustomCatalog = onCustomCatalog,
                            onSkip = { vm.completeOnboarding() },
                            importing = importing,
                            zipFocusRequester = zipFocusRequester
                        )
                        SetupPreferences(vm = vm, landscape = false)
                    }
                }
            }
        }
    }
}

@Composable
private fun SetupIntroduction(landscape: Boolean, compact: Boolean, isTv: Boolean) {
    val alignment = if (landscape) Alignment.Start else Alignment.CenterHorizontally
    val textAlign = if (landscape) TextAlign.Start else TextAlign.Center
    val logoSize = if (compact) 40.dp else if (isTv) 56.dp else 64.dp
    val brandStyle = if (landscape) MaterialTheme.typography.titleMedium
        else MaterialTheme.typography.headlineSmall

    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = alignment,
        verticalArrangement = Arrangement.spacedBy(if (compact) 8.dp else 12.dp)
    ) {
        if (landscape) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Image(
                    painter = painterResource(R.drawable.ic_launcher_foreground),
                    contentDescription = null,
                    modifier = Modifier.size(logoSize)
                )
                Text(
                    text = stringResource(R.string.app_name).uppercase(java.util.Locale.ROOT),
                    style = brandStyle,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 3.sp,
                    modifier = Modifier.weight(1f)
                )
            }
        } else {
            Image(
                painter = painterResource(R.drawable.ic_launcher_foreground),
                contentDescription = null,
                modifier = Modifier.size(logoSize)
            )
            Text(
                text = stringResource(R.string.app_name).uppercase(java.util.Locale.ROOT),
                style = brandStyle,
                fontWeight = FontWeight.Bold,
                letterSpacing = 3.sp,
                textAlign = textAlign
            )
        }
        Text(
            text = stringResource(R.string.setup_title),
            style = if (compact) MaterialTheme.typography.titleLarge
                else MaterialTheme.typography.headlineMedium,
            textAlign = textAlign,
            modifier = Modifier.semantics { heading() }
        )
        Text(
            text = stringResource(R.string.setup_saf_desc),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = textAlign
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SetupPreferences(vm: AppViewModel, landscape: Boolean) {
    val settings by vm.settings.collectAsStateWithLifecycle()
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = if (landscape) Alignment.Start else Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = Icons.Rounded.Lock,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(14.dp)
            )
            Text(
                text = stringResource(R.string.setup_privacy),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = if (landscape) TextAlign.Start else TextAlign.Center,
                modifier = Modifier.weight(1f)
            )
        }
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            listOf(
                SettingsData.LANGUAGE_SYSTEM to R.string.language_system,
                SettingsData.LANGUAGE_EN to R.string.language_en,
                SettingsData.LANGUAGE_TR to R.string.language_tr,
                SettingsData.LANGUAGE_ES to R.string.language_es
            ).forEach { (code, labelRes) ->
                val languageName = stringResource(labelRes)
                FilterChip(
                    selected = settings.language == code,
                    onClick = { vm.setLanguage(code) },
                    modifier = Modifier.setupControl(RoundedCornerShape(8.dp))
                        .semantics { contentDescription = languageName },
                    label = {
                        Text(
                            if (code == SettingsData.LANGUAGE_SYSTEM) "AUTO" else code.uppercase(java.util.Locale.ROOT),
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                )
            }
        }
        PhonePadPromo(settings.layoutMode)
    }
}

@Composable
private fun Modifier.setupControl(shape: Shape = RoundedCornerShape(12.dp)): Modifier {
    val padFocus = if (LocalPadUse.current) Modifier.focusProperties { canFocus = true } else Modifier
    return then(padFocus).tvFocus(shape)
}

@Composable
private fun PhonePadPromo(layoutMode: String) {
    val context = LocalContext.current
    val phone = context.deviceLayout(layoutMode) == SettingsData.LAYOUT_PHONE
    val shape = RoundedCornerShape(16.dp)
    val colors = MaterialTheme.colorScheme
    Surface(
        onClick = { context.openPhonepad(layoutMode) },
        shape = shape,
        color = colors.surface,
        contentColor = colors.onSurface,
        border = BorderStroke(1.dp, colors.primary.copy(alpha = 0.55f)),
        modifier = Modifier.fillMaxWidth().setupControl(shape)
    ) {
        Box(
            modifier = Modifier.background(
                Brush.horizontalGradient(
                    listOf(colors.primary.copy(alpha = 0.26f), colors.primary.copy(alpha = 0.10f), colors.surface)
                )
            )
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier.size(52.dp).background(colors.primary, RoundedCornerShape(14.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Image(
                        painter = painterResource(R.drawable.ic_phone_pad),
                        contentDescription = null,
                        modifier = Modifier.size(30.dp),
                        colorFilter = ColorFilter.tint(colors.onPrimary)
                    )
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(
                        text = stringResource(R.string.pad_title),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = stringResource(if (phone) R.string.pad_hub_desc_phone else R.string.pad_setup_desc_short),
                        style = MaterialTheme.typography.bodySmall,
                        color = colors.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun SetupImportActions(
    pickZip: () -> Unit,
    pickFiles: () -> Unit,
    onCustomCatalog: () -> Unit,
    onSkip: () -> Unit,
    importing: Boolean,
    zipFocusRequester: FocusRequester,
    modifier: Modifier = Modifier
) {
    val buttonShape = RoundedCornerShape(12.dp)
    val pickFilesFocus = remember { FocusRequester() }
    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterVertically)
    ) {
        RomZipImportCard(
            onPick = pickZip,
            importing = importing,
            buttonModifier = Modifier.focusRequester(zipFocusRequester),
            guideDownFocus = pickFilesFocus
        )
        OutlinedButton(
            onClick = pickFiles,
            enabled = !importing,
            shape = buttonShape,
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            modifier = Modifier.fillMaxWidth().focusRequester(pickFilesFocus).setupControl(buttonShape)
        ) {
            Icon(Icons.Rounded.VideoLibrary, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.size(9.dp))
            Text(
                text = stringResource(R.string.setup_pick_files),
                style = MaterialTheme.typography.labelLarge,
                textAlign = TextAlign.Center,
                modifier = Modifier.weight(1f)
            )
        }
        Text(
            text = stringResource(R.string.setup_pick_files_desc),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp)
        )
        OutlinedButton(
            onClick = onCustomCatalog,
            shape = buttonShape,
            modifier = Modifier.fillMaxWidth().setupControl(buttonShape)
        ) { Text(stringResource(R.string.catalog_source), textAlign = TextAlign.Center) }
        OutlinedButton(
            onClick = onSkip,
            enabled = !importing,
            shape = buttonShape,
            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
            modifier = Modifier.fillMaxWidth().setupControl(buttonShape)
        ) {
            Text(
                text = stringResource(R.string.setup_skip_roms),
                style = MaterialTheme.typography.labelLarge,
                textAlign = TextAlign.Center
            )
        }
    }
}
