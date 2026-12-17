package com.retrobit.app.data

import kotlinx.serialization.Serializable

@Serializable
data class GamePerformancePrefs(
    val mode: String = GamePerformancePolicy.AUTO,
    val averageFps: Float? = null,
    val sampledAt: Long = 0L
)

object GamePerformancePolicy {
    const val AUTO = "auto"
    const val BALANCED = "balanced"
    const val PERFORMANCE = "performance"

    private val modes = setOf(AUTO, BALANCED, PERFORMANCE)

    fun normalizeMode(mode: String?): String = mode?.takeIf { it in modes } ?: AUTO

    fun resolvedMode(prefs: GamePerformancePrefs?): String = when (normalizeMode(prefs?.mode)) {
        AUTO -> if ((prefs?.averageFps?.takeIf { it.isFinite() } ?: 60f) < 50f) PERFORMANCE else BALANCED
        else -> normalizeMode(prefs?.mode)
    }

    fun variables(mode: String, constrained: Boolean): Map<String, String> = buildMap {
        put("ppsspp_cpu_core", "JIT")
        put("ppsspp_fast_memory", "enabled")
        put("ppsspp_io_timing_method", "Fast")
        put("ppsspp_frame_duplication", "enabled")
        if (constrained) {
            // The pinned core exposes these instead of the old rendering-mode switch.
            // Skipping buffer effects or readbacks can hide menus and whole scenes.
            put("ppsspp_software_rendering", "disabled")
            put("ppsspp_skip_buffer_effects", "disabled")
            put("ppsspp_internal_resolution", "480x272")
            put("ppsspp_mulitsample_level", "Disabled")
            put("ppsspp_inflight_frames", "No buffer")
            put("ppsspp_texture_scaling_level", "disabled")
            put("ppsspp_texture_anisotropic_filtering", "disabled")
            put("ppsspp_depth_raster", "low")
        }
        if (normalizeMode(mode) == PERFORMANCE) {
            put("ppsspp_frameskip", "1")
            put("ppsspp_auto_frameskip", "enabled")
            put("ppsspp_depth_raster", "off")
        }
    }

    fun runtimeVariables(mode: String, constrained: Boolean): Map<String, String> {
        val performance = normalizeMode(mode) == PERFORMANCE
        return mapOf(
            "ppsspp_frameskip" to if (performance) "1" else "disabled",
            "ppsspp_auto_frameskip" to if (performance) "enabled" else "disabled",
            "ppsspp_depth_raster" to if (performance) "off" else if (constrained) "low" else "default"
        )
    }

    // Only persist a sample when it changes what Auto will choose on the next launch.
    // Discard readings in the hysteresis band that would undo the current profile.
    fun shouldPersistSample(lastMode: String?, activeMode: String, averageFps: Float): Boolean =
        averageFps.isFinite() && lastMode != activeMode &&
            (if (averageFps < 50f) PERFORMANCE else BALANCED) == activeMode

    fun nextMode(current: String?): String = when (normalizeMode(current)) {
        AUTO -> BALANCED
        BALANCED -> PERFORMANCE
        else -> AUTO
    }

    fun automaticMode(current: String, averageFps: Float): String = when {
        current == PERFORMANCE && averageFps >= 56f -> BALANCED
        current != PERFORMANCE && averageFps < 50f -> PERFORMANCE
        else -> current
    }
}

class FrameRateSampler {
    private var firstFrameMs = 0L
    private var lastFrameMs = 0L
    private var frames = 0

    fun reset() {
        firstFrameMs = 0L
        lastFrameMs = 0L
        frames = 0
    }

    fun onFrame(nowMs: Long) {
        if (nowMs <= lastFrameMs) return
        if (lastFrameMs != 0L && nowMs - lastFrameMs > 250L) reset()
        if (firstFrameMs == 0L) firstFrameMs = nowMs
        lastFrameMs = nowMs
        frames++
    }

    fun sample(nowMs: Long, minimumFrames: Int = 90, minimumDurationMs: Long = 5_000L): Float? {
        if (frames < minimumFrames || firstFrameMs == 0L || nowMs <= firstFrameMs ||
            lastFrameMs - firstFrameMs < minimumDurationMs
        ) return null
        val fps = (frames - 1) * 1000f / (lastFrameMs - firstFrameMs).toFloat()
        reset()
        return fps
    }
}
