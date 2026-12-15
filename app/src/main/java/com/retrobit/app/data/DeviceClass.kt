package com.retrobit.app.data

import android.app.ActivityManager
import android.content.Context
import android.content.pm.PackageManager
import android.content.res.Configuration

internal data class DeviceLayoutSignals(
    val deviceUiMode: Int? = null,
    val configurationUiMode: Int = Configuration.UI_MODE_TYPE_UNDEFINED,
    val hasTelevision: Boolean = false,
    val hasLeanback: Boolean = false,
    val hasTouchscreen: Boolean = true,
    val smallestScreenWidthDp: Int = 0,
    val deviceSmallestScreenWidthDp: Int = 0,
    val maximumWindowWidthDp: Int = 0,
    val maximumWindowHeightDp: Int = 0
)

internal fun classifyDeviceLayout(mode: String, signals: DeviceLayoutSignals): String {
    if (mode == SettingsData.LAYOUT_TV || mode == SettingsData.LAYOUT_TABLET ||
        mode == SettingsData.LAYOUT_PHONE) return mode
    val actualMode = signals.deviceUiMode?.takeUnless { it == Configuration.UI_MODE_TYPE_UNDEFINED }
    val tv = actualMode == Configuration.UI_MODE_TYPE_TELEVISION ||
        (actualMode == null && signals.configurationUiMode and Configuration.UI_MODE_TYPE_MASK ==
            Configuration.UI_MODE_TYPE_TELEVISION) ||
        (!signals.hasTouchscreen && (signals.hasTelevision || signals.hasLeanback))
    val smallest = signals.deviceSmallestScreenWidthDp.takeIf { it > 0 }
        ?: signals.smallestScreenWidthDp.takeIf { it > 0 }
        ?: minOf(signals.maximumWindowWidthDp, signals.maximumWindowHeightDp)
    return when {
        tv -> SettingsData.LAYOUT_TV
        smallest >= 600 -> SettingsData.LAYOUT_TABLET
        else -> SettingsData.LAYOUT_PHONE
    }
}

/** TV boxes and small-RAM devices get lighter defaults; the user can still opt back in. */
object DeviceClass {
    @Volatile
    private var cached: Boolean? = null

    fun isConstrained(context: Context): Boolean = cached ?: run {
        val app = context.applicationContext
        val manager = app.getSystemService(ActivityManager::class.java)
        val memory = ActivityManager.MemoryInfo().also { manager?.getMemoryInfo(it) }
        val constrained = app.packageManager.hasSystemFeature(PackageManager.FEATURE_LEANBACK) ||
            manager?.isLowRamDevice == true ||
            (memory.totalMem in 1 until 3L * 1024 * 1024 * 1024)
        cached = constrained
        constrained
    }
}
