package com.retrobit.app.ui.components

import android.os.SystemClock
import java.util.concurrent.atomic.AtomicLong

/**
 * Holding confirm on a card navigates while the key is still down; the matching key-up would
 * then activate the first control of the new screen (for example the back arrow). Drop it.
 * The marker expires, so a launch that never delivers that key-up cannot eat a later press.
 */
object GamepadKeyGuard {
    private const val TTL_MS = 3_000L
    private val armedAt = AtomicLong(0L)

    fun armCenterUp(now: Long = SystemClock.uptimeMillis()) {
        armedAt.set(now)
    }

    fun consumeCenterUp(now: Long = SystemClock.uptimeMillis()): Boolean {
        val at = armedAt.get()
        if (at == 0L) return false
        if (!armedAt.compareAndSet(at, 0L)) return false
        return now - at <= TTL_MS
    }
}
