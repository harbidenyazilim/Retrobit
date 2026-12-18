package com.retrobit.app.ui.screens

import android.content.Intent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.retrobit.app.AppViewModel
import com.retrobit.app.BuildConfig
import com.retrobit.app.R
import com.retrobit.app.data.ConsoleCatalog
import com.retrobit.app.data.CoreManager
import com.retrobit.app.ui.components.HintBlue
import com.retrobit.app.ui.components.HintGreen
import com.retrobit.app.ui.components.LocalPadUse
import com.retrobit.app.ui.components.RetroChip
import com.retrobit.app.ui.components.ScreenHeader
import com.retrobit.app.ui.components.retroOnSurface
import com.retrobit.app.ui.components.tvFocus
import com.retrobit.app.ui.theme.TechFont

private val RequiredBiosFiles = setOf("neogeo.zip", "aes.zip", "neocd.zip", "neocdz.zip")

/**
 * 100% offline native Compose Help Center inspired by Retrocean's bundled guide docs.
 * Adapts to every Retrobit theme and keeps every card D-pad focusable/scrollable on Android TV.
 */
@Composable
fun HelpCenterScreen(
    vm: AppViewModel,
    isTr: Boolean,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val padUse = LocalPadUse.current
    val checklist by vm.biosChecklist.collectAsStateWithLifecycle()
    val installedConsoles by vm.installedCores.collectAsStateWithLifecycle()
    var selectedTopic by rememberSaveable { mutableIntStateOf(0) }
    val firstChipFocus = remember { FocusRequester() }

    val topics = listOf(
        stringResource(R.string.help_topic_start),
        stringResource(R.string.help_topic_troubleshoot),
        stringResource(R.string.help_topic_cores),
        stringResource(R.string.help_topic_controls),
        stringResource(R.string.help_topic_phonepad),
        stringResource(R.string.help_topic_saves),
        stringResource(R.string.help_topic_troubleshoot_2),
        stringResource(R.string.help_topic_licenses)
    )

    /** Only the BIOS files Settings actually asks the user to place, never optional ones. */
    val guideBios = remember(checklist) {
        checklist.filter { it.consoleId == "ps1" || it.fileName.lowercase() in RequiredBiosFiles }
    }
    val missingBios = remember(guideBios) { guideBios.filterNot { it.installed } }

    val licenseSummary = remember(context) {
        val emulators = runCatching {
            context.assets.open("licenses/EMULATOR_COMPONENTS.txt").bufferedReader().use { it.readText() }
        }.getOrDefault("")
        val androidLibs = runCatching {
            context.assets.open("licenses/ANDROID_COMPONENTS.txt").bufferedReader().use { it.readText() }
        }.getOrDefault("")
        (emulators.trim() + "\n\n" + androidLibs.trim()).trim()
    }

    LaunchedEffect(Unit) {
        vm.refreshBiosFiles()
        runCatching { firstChipFocus.requestFocus() }
    }

    Column(Modifier.fillMaxSize().padding(horizontal = 24.dp, vertical = 16.dp)) {
        ScreenHeader(
            title = stringResource(R.string.help_center_title),
            subtitle = stringResource(R.string.help_center_subtitle),
            onBack = onBack
        )
        Spacer(Modifier.height(10.dp))
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            contentPadding = PaddingValues(vertical = 4.dp),
            modifier = Modifier.fillMaxWidth()
        ) {
            itemsIndexed(topics) { idx, label ->
                RetroChip(
                    label = label,
                    selected = selectedTopic == idx,
                    accent = HintBlue,
                    onClick = { selectedTopic = idx },
                    modifier = if (idx == 0) Modifier.focusRequester(firstChipFocus) else Modifier
                )
            }
        }
        Spacer(Modifier.height(12.dp))
        LazyColumn(
            verticalArrangement = Arrangement.spacedBy(10.dp),
            contentPadding = PaddingValues(bottom = 24.dp),
            modifier = Modifier.fillMaxSize()
        ) {
            when (selectedTopic) {
                0 -> {
                    item {
                        HelpCard(
                            title = stringResource(R.string.help_start_import_title),
                            body = stringResource(R.string.help_start_import_body),
                            padUse = padUse
                        )
                    }
                    item {
                        HelpCard(
                            title = stringResource(R.string.help_start_mame_title),
                            body = stringResource(R.string.help_start_mame_body),
                            padUse = padUse
                        )
                    }
                    item {
                        val extLines = ConsoleCatalog.consoles.joinToString("\n") { c ->
                            val name = c.localizedName(isTr)
                            val label = if (name.equals(c.shortName, ignoreCase = true)) name else "$name (${c.shortName})"
                            "• $label: ${c.extensions.joinToString(", ") { ".$it" }}"
                        }
                        HelpCard(
                            title = stringResource(R.string.help_start_formats_title),
                            body = extLines,
                            padUse = padUse
                        )
                    }
                }
                1 -> {
                    item {
                        val missingLines = missingBios.joinToString("\n") { "• ${it.fileName}" }
                        HelpCard(
                            title = stringResource(R.string.help_faq_black_title),
                            body = stringResource(R.string.help_faq_black_body) +
                                if (missingLines.isBlank()) "" else "\n\n" + missingLines,
                            padUse = padUse
                        )
                    }
                    item {
                        HelpCard(
                            title = stringResource(R.string.help_faq_covers_title),
                            body = stringResource(R.string.help_faq_covers_body),
                            padUse = padUse
                        )
                    }
                    item {
                        HelpCard(
                            title = stringResource(R.string.help_faq_tv_title),
                            body = stringResource(R.string.help_faq_tv_body),
                            padUse = padUse
                        )
                    }
                }
                2 -> {
                    item {
                        val runtime = stringResource(R.string.help_cores_runtime, CoreManager.RUNTIME_VERSION)
                        val coreLines = CoreManager.CORES.joinToString("\n") { core ->
                            val status = if (core.consoleId in installedConsoles) "✓" else "—"
                            val version = if (core.version.isBlank()) "" else " ${core.version}"
                            "$status ${core.displayName}$version (${core.consoleId.uppercase()}) — ${core.author}"
                        }
                        HelpCard(
                            title = stringResource(R.string.help_cores_title),
                            body = "$runtime\n\n$coreLines",
                            padUse = padUse
                        )
                    }
                    item {
                        val biosLines = guideBios.joinToString("\n") { bios ->
                            "${if (bios.installed) "✓" else "•"} ${bios.fileName}"
                        }
                        HelpCard(
                            title = stringResource(R.string.help_bios_title),
                            body = stringResource(R.string.help_bios_desc) + "\n\n" + biosLines,
                            padUse = padUse
                        )
                    }
                }
                3 -> {
                    item {
                        HelpCard(
                            title = stringResource(R.string.help_controls_shortcuts_title),
                            body = stringResource(R.string.help_controls_shortcuts_body),
                            padUse = padUse
                        )
                    }
                    item {
                        HelpCard(
                            title = stringResource(R.string.help_controls_gamepad_title),
                            body = stringResource(R.string.help_controls_gamepad_body),
                            padUse = padUse,
                            actionLabel = stringResource(R.string.gamepad_test),
                            onAction = {
                                context.startActivity(Intent(context, GamepadTestActivity::class.java))
                            }
                        )
                    }
                    item {
                        HelpCard(
                            title = stringResource(R.string.help_controls_keyboard_title),
                            body = stringResource(R.string.help_controls_keyboard_body),
                            padUse = padUse
                        )
                    }
                }
                4 -> {
                    item {
                        HelpCard(
                            title = stringResource(R.string.help_phonepad_wifi_title),
                            body = stringResource(R.string.help_phonepad_wifi_body),
                            padUse = padUse
                        )
                    }
                    item {
                        HelpCard(
                            title = stringResource(R.string.help_phonepad_bt_title),
                            body = stringResource(R.string.help_phonepad_bt_body),
                            padUse = padUse
                        )
                    }
                }
                5 -> {
                    item {
                        HelpCard(
                            title = stringResource(R.string.help_saves_title),
                            body = stringResource(R.string.help_saves_body),
                            padUse = padUse
                        )
                    }
                    item {
                        HelpCard(
                            title = stringResource(R.string.help_shaders_title),
                            body = stringResource(R.string.help_shaders_body),
                            padUse = padUse
                        )
                    }
                }
                6 -> {
                    item {
                        HelpCard(
                            title = stringResource(R.string.help_faq_audio_title),
                            body = stringResource(R.string.help_faq_audio_body),
                            padUse = padUse
                        )
                    }
                    item {
                        HelpCard(
                            title = stringResource(R.string.help_faq_controller_title),
                            body = stringResource(R.string.help_faq_controller_body),
                            padUse = padUse,
                            actionLabel = stringResource(R.string.gamepad_test),
                            onAction = {
                                context.startActivity(Intent(context, GamepadTestActivity::class.java))
                            }
                        )
                    }
                    item {
                        HelpCard(
                            title = stringResource(R.string.help_faq_phonepad_title),
                            body = stringResource(R.string.help_faq_phonepad_body),
                            padUse = padUse
                        )
                    }
                    item {
                        HelpCard(
                            title = stringResource(R.string.help_faq_storage_title),
                            body = stringResource(R.string.help_faq_storage_body),
                            padUse = padUse
                        )
                    }
                    item {
                        HelpCard(
                            title = stringResource(R.string.help_faq_catalog_title),
                            body = stringResource(R.string.help_faq_catalog_body),
                            padUse = padUse
                        )
                    }
                }
                else -> {
                    item {
                        HelpCard(
                            title = "Retrobit ${BuildConfig.VERSION_NAME}",
                            body = stringResource(R.string.about_body),
                            padUse = padUse
                        )
                    }
                    if (licenseSummary.isNotBlank()) {
                        item {
                            HelpCard(
                                title = stringResource(R.string.help_licenses_title),
                                body = licenseSummary.take(6000),
                                padUse = padUse
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HelpCard(
    title: String,
    body: String,
    padUse: Boolean,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null
) {
    val shape = RoundedCornerShape(14.dp)
    Surface(
        shape = shape,
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
        border = BorderStroke(1.dp, retroOnSurface(0.12f)),
        modifier = Modifier
            .fillMaxWidth()
            .then(if (padUse && onAction == null) Modifier.tvFocus(shape).focusable() else Modifier)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    title,
                    fontFamily = TechFont,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = HintGreen
                )
            }
            Text(
                body,
                style = MaterialTheme.typography.bodyMedium,
                color = retroOnSurface(0.88f)
            )
            if (actionLabel != null && onAction != null) {
                Button(onClick = onAction, modifier = Modifier.tvFocus()) {
                    Text(actionLabel)
                }
            }
        }
    }
}
