package com.retrobit.app.data

import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

class GamePerformancePolicyTest {
    @Test
    fun autoPersistsOnlySamplesThatChangeTheNextLaunchProfile() {
        val balanced = GamePerformancePolicy.BALANCED
        val performance = GamePerformancePolicy.PERFORMANCE
        assertEquals(true, GamePerformancePolicy.shouldPersistSample(null, balanced, 60f))
        assertFalse(GamePerformancePolicy.shouldPersistSample(balanced, balanced, 52f))
        assertFalse(GamePerformancePolicy.shouldPersistSample(performance, performance, 53f))
        assertFalse(GamePerformancePolicy.shouldPersistSample(balanced, balanced, 42f))
        assertEquals(true, GamePerformancePolicy.shouldPersistSample(balanced, performance, 42f))
        assertEquals(true, GamePerformancePolicy.shouldPersistSample(performance, balanced, 56f))
        assertFalse(GamePerformancePolicy.shouldPersistSample(null, balanced, Float.NaN))
    }

    @Test
    fun automaticProfileUsesMeasuredPerformanceWithHysteresis() {
        val slow = GamePerformancePolicy.automaticMode(GamePerformancePolicy.BALANCED, 42f)
        assertEquals(GamePerformancePolicy.PERFORMANCE, slow)
        assertEquals(GamePerformancePolicy.PERFORMANCE,
            GamePerformancePolicy.automaticMode(slow, 53f))
        assertEquals(GamePerformancePolicy.BALANCED,
            GamePerformancePolicy.automaticMode(slow, 58f))
    }

    @Test
    fun constrainedDefaultsRemoveGpuHeavyWorkWithoutSkippingReadbacks() {
        val balanced = GamePerformancePolicy.variables(GamePerformancePolicy.BALANCED, true)
        assertEquals("Fast", balanced["ppsspp_io_timing_method"])
        assertEquals("disabled", balanced["ppsspp_software_rendering"])
        assertEquals("disabled", balanced["ppsspp_skip_buffer_effects"])
        assertEquals("enabled", balanced["ppsspp_fast_memory"])
        assertEquals("enabled", balanced["ppsspp_frame_duplication"])
        assertEquals("480x272", balanced["ppsspp_internal_resolution"])
        assertEquals("Disabled", balanced["ppsspp_mulitsample_level"])
        assertEquals("No buffer", balanced["ppsspp_inflight_frames"])
        assertEquals("disabled", balanced["ppsspp_texture_scaling_level"])
        assertEquals("disabled", balanced["ppsspp_texture_anisotropic_filtering"])
        assertFalse(balanced.containsKey("ppsspp_skip_gpu_readbacks"))
        assertFalse(balanced.containsKey("ppsspp_frameskip"))
    }

    @Test
    fun performanceProfileAddsSkippingButKeepsCorrectnessSensitiveReadbacks() {
        val variables = GamePerformancePolicy.variables(GamePerformancePolicy.PERFORMANCE, true)
        assertEquals("1", variables["ppsspp_frameskip"])
        assertEquals("enabled", variables["ppsspp_auto_frameskip"])
        assertEquals("off", variables["ppsspp_depth_raster"])
        assertFalse(variables.containsKey("ppsspp_skip_gpu_readbacks"))
    }

    @Test
    fun changingToBalancedExplicitlyRemovesPerformanceOnlyCoreOptions() {
        val constrained = GamePerformancePolicy.runtimeVariables(GamePerformancePolicy.BALANCED, true)
        assertEquals("disabled", constrained["ppsspp_frameskip"])
        assertEquals("disabled", constrained["ppsspp_auto_frameskip"])
        assertEquals("low", constrained["ppsspp_depth_raster"])
        assertEquals("default", GamePerformancePolicy.runtimeVariables(
            GamePerformancePolicy.BALANCED, false)["ppsspp_depth_raster"])
    }

    @Test
    fun unconstrainedBalancedProfileDoesNotForceResolutionOrBuffering() {
        val variables = GamePerformancePolicy.variables(GamePerformancePolicy.BALANCED, false)
        assertFalse(variables.containsKey("ppsspp_internal_resolution"))
        assertFalse(variables.containsKey("ppsspp_inflight_frames"))
        assertEquals("JIT", variables["ppsspp_cpu_core"])
    }

    @Test
    fun storedAutomaticModeResolvesFromLastMeasurement() {
        assertEquals(GamePerformancePolicy.PERFORMANCE,
            GamePerformancePolicy.resolvedMode(GamePerformancePrefs(averageFps = 35f)))
        assertEquals(GamePerformancePolicy.BALANCED,
            GamePerformancePolicy.resolvedMode(GamePerformancePrefs(averageFps = 60f)))
        assertEquals(GamePerformancePolicy.PERFORMANCE,
            GamePerformancePolicy.resolvedMode(GamePerformancePrefs(
                mode = GamePerformancePolicy.PERFORMANCE, averageFps = 60f)))
    }

    @Test
    fun samplerNeedsEnoughFramesAndIgnoresPauseGaps() {
        val sampler = FrameRateSampler()
        var now = 0L
        repeat(89) {
            sampler.onFrame(now)
            now += 16L
        }
        assertNull(sampler.sample(now))
        sampler.onFrame(now)
        assertNull(sampler.sample(now))
        repeat(300) {
            sampler.onFrame(now)
            now += 16L
        }
        assertEquals(62.5f, sampler.sample(now)!!, 0.1f)
        sampler.onFrame(now + 5_000L)
        sampler.onFrame(now + 5_016L)
        assertNull(sampler.sample(now + 5_016L, minimumFrames = 1))
    }

    @Test
    fun performanceDataSurvivesShaderUpdatesAndLegacyJson() {
        val json = Json { ignoreUnknownKeys = true }
        val stored = GameDisplayPrefs(
            shader = "lcd",
            performance = GamePerformancePrefs(
                mode = GamePerformancePolicy.AUTO,
                averageFps = 47.5f,
                sampledAt = 123L
            )
        )
        val decoded = json.decodeFromString(GameDisplayPrefs.serializer(),
            json.encodeToString(GameDisplayPrefs.serializer(), stored))
        assertEquals(stored, decoded)
        assertEquals("sharp", decoded.copy(shader = "sharp").shader)
        assertEquals(stored.performance, decoded.copy(shader = "sharp").performance)
        val legacy = json.decodeFromString(GameDisplayPrefs.serializer(), """{"shader":"lcd"}""")
        assertEquals("lcd", legacy.shader)
        assertNull(legacy.performance)
    }

    @Test
    fun manualControlCyclesThroughAllModes() {
        assertEquals(GamePerformancePolicy.BALANCED,
            GamePerformancePolicy.nextMode(GamePerformancePolicy.AUTO))
        assertEquals(GamePerformancePolicy.PERFORMANCE,
            GamePerformancePolicy.nextMode(GamePerformancePolicy.BALANCED))
        assertEquals(GamePerformancePolicy.AUTO,
            GamePerformancePolicy.nextMode(GamePerformancePolicy.PERFORMANCE))
    }

    @Test
    fun unknownModesFallBackToAutomatic() {
        assertEquals(GamePerformancePolicy.AUTO, GamePerformancePolicy.normalizeMode("invalid"))
        assertEquals(GamePerformancePolicy.BALANCED,
            GamePerformancePolicy.normalizeMode(GamePerformancePolicy.BALANCED))
        assertEquals(GamePerformancePolicy.PERFORMANCE,
            GamePerformancePolicy.normalizeMode(GamePerformancePolicy.PERFORMANCE))
    }
}
