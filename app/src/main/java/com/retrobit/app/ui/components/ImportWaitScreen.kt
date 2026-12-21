package com.retrobit.app.ui.components

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.retrobit.app.R
import com.retrobit.app.data.ImportProgress
import kotlinx.coroutines.delay

@Composable
internal fun importStageLabel(progress: ImportProgress?): String = when {
    progress == null -> stringResource(R.string.import_stage_prepare)
    progress.archiveCount > 1 -> stringResource(R.string.import_zip_batch, progress.archiveIndex, progress.archiveCount)
    progress.scanning -> stringResource(R.string.import_stage_prepare)
    else -> stringResource(R.string.import_stage_games)
}

@Composable
fun ImportProgressDetails(progress: ImportProgress?, accent: Color, modifier: Modifier = Modifier) {
    val scanning = progress == null || progress.scanning
    val fraction = progress?.fraction
    Column(modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Text(
            importStageLabel(progress),
            style = MaterialTheme.typography.labelLarge,
            color = accent,
            modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
        )
        if (fraction == null) {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth(), color = accent)
        } else {
            LinearProgressIndicator(progress = { fraction }, modifier = Modifier.fillMaxWidth(), color = accent)
        }
        Text(
            if (scanning) stringResource(R.string.import_prepare_detail)
            else stringResource(R.string.import_progress, progress?.current ?: 0, progress?.total ?: 0),
            style = MaterialTheme.typography.bodySmall,
            color = retroOnSurface(0.78f),
            minLines = 1,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        val current = progress?.note?.let { stringResource(R.string.import_opening, it) }
            ?: progress?.fileName.orEmpty()
        Text(
            current.ifBlank { " " },
            style = MaterialTheme.typography.labelSmall,
            color = retroOnSurface(0.65f),
            minLines = 1,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun ImportWaitScreen(
    progress: ImportProgress?,
    onArcade: () -> Unit,
    onBack: () -> Unit,
    onCancel: (() -> Unit)? = null
) {
    val focus = remember { FocusRequester() }
    val accent = Color(0xFFF5C518)
    BackHandler(onBack = onBack)
    LaunchedEffect(Unit) {
        delay(80)
        focus.requestFocus()
    }
    RequestFocusOnWindowFocus(focus)
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        RetroBackdrop(null, scanlines = false, dim = 0.65f)
        Column(
            Modifier.padding(LocalSafeArea.current).widthIn(max = 540.dp).fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(stringResource(R.string.import_library_title), style = MaterialTheme.typography.headlineSmall,
                color = retroOnSurface(), modifier = Modifier.semantics { heading() })
            Text(stringResource(R.string.import_library_locked), style = MaterialTheme.typography.bodyMedium,
                color = retroOnSurface(0.78f))
            ImportProgressDetails(progress, accent, Modifier.fillMaxWidth())
            Spacer(Modifier.height(4.dp))
            RetroNavButton(Icons.Rounded.SportsEsports, stringResource(R.string.wait_play), accent, onArcade,
                modifier = Modifier.focusRequester(focus))
            if (onCancel != null) {
                RetroNavButton(Icons.Rounded.Close, stringResource(R.string.cancel), HintRed, onCancel)
            }
            RetroNavButton(Icons.AutoMirrored.Rounded.ArrowBack, stringResource(R.string.hint_back), accent, onBack)
        }
    }
}
