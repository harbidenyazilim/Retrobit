package com.retrobit.app.ui.player

import androidx.annotation.StringRes
import com.retrobit.app.R
import com.retrobit.app.data.SettingsData

object ScreenSize {
    val ALL_VALUES: List<String> = listOf(
        SettingsData.SCREEN_SIZE_ORIGINAL,
        SettingsData.SCREEN_SIZE_STRETCH,
        SettingsData.SCREEN_SIZE_4_3,
        SettingsData.SCREEN_SIZE_16_9,
        SettingsData.SCREEN_SIZE_3_2,
        SettingsData.SCREEN_SIZE_1_1
    )

    fun ratioOf(value: String): Float = when (value) {
        SettingsData.SCREEN_SIZE_STRETCH -> 0f
        SettingsData.SCREEN_SIZE_4_3 -> 4f / 3f
        SettingsData.SCREEN_SIZE_16_9 -> 16f / 9f
        SettingsData.SCREEN_SIZE_3_2 -> 3f / 2f
        SettingsData.SCREEN_SIZE_1_1 -> 1f
        else -> -1f
    }

    @StringRes
    fun labelRes(value: String): Int = when (value) {
        SettingsData.SCREEN_SIZE_STRETCH -> R.string.screen_size_stretch
        SettingsData.SCREEN_SIZE_4_3 -> R.string.screen_size_4_3
        SettingsData.SCREEN_SIZE_16_9 -> R.string.screen_size_16_9
        SettingsData.SCREEN_SIZE_3_2 -> R.string.screen_size_3_2
        SettingsData.SCREEN_SIZE_1_1 -> R.string.screen_size_1_1
        else -> R.string.screen_size_original
    }
}
