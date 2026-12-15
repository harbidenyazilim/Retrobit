package com.retrobit.app.ui.screens

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.retrobit.app.R
import com.retrobit.app.data.PhonePadConnectionMethod
import com.retrobit.app.ui.components.tvFocus

@Composable
internal fun PhonePadMethodSelector(
    selected: PhonePadConnectionMethod,
    onSelected: (PhonePadConnectionMethod) -> Unit,
    tv: Boolean,
) {
    Row(
        Modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        PhonePadConnectionMethod.entries.forEach { method ->
            val label = when (method) {
                PhonePadConnectionMethod.WIFI -> R.string.pad_wifi_method
                PhonePadConnectionMethod.BLUETOOTH -> R.string.pad_bluetooth_method
            }
            FilterChip(
                selected = selected == method,
                onClick = { onSelected(method) },
                label = { Text(stringResource(label)) },
                modifier = if (tv) Modifier.tvFocus(RoundedCornerShape(8.dp), scaleOnFocus = false) else Modifier,
            )
        }
    }
}
