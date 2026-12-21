package com.retrobit.app.ui.components

import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import kotlin.math.abs

internal fun Modifier.sectionSwipe(enabled: Boolean, current: Int, onStep: (Int) -> Unit): Modifier =
    if (!enabled) this else pointerInput(current) {
        var movement = 0f
        detectHorizontalDragGestures(
            onDragStart = { movement = 0f },
            onDragEnd = {
                if (abs(movement) >= 48.dp.toPx()) onStep(if (movement < 0f) 1 else -1)
            }
        ) { _, amount -> movement += amount }
    }
