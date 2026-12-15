package com.retrobit.app.ui

import com.retrobit.app.ui.screens.PadDatagram
import com.retrobit.app.ui.screens.PhonePadReport
import com.retrobit.app.ui.screens.PhonePadSendQueue
import java.util.concurrent.FutureTask
import java.util.concurrent.TimeUnit
import org.junit.Assert.*
import org.junit.Test

class PhonePadDatagramTest {
    private val key = ByteArray(16) { it.toByte() }
    private val state = PhonePadReport.encode(setOf("A", "↑", "→"), byteArrayOf(-50, 23, 99, -127))

    @Test fun authenticatedInputPreservesIdentitySequenceButtonsAndAxes() {
        val wire = PadDatagram.encode(key, PadDatagram.Frame(PadDatagram.INPUT, 123, 9, state))
        val frame = requireNotNull(PadDatagram.decode(key, wire))
        assertEquals(123L, frame.controller)
        assertEquals(9L, frame.sequence)
        assertArrayEquals(state, frame.report)
        assertEquals(setOf(19, 22, 96), PhonePadReport.decode(frame.report))
    }

    @Test fun invalidAuthenticationAndSizeAreRejected() {
        val wire = PadDatagram.encode(key, PadDatagram.Frame(PadDatagram.INPUT, 1, 2, state))
        assertNull(PadDatagram.decode(ByteArray(16), wire))
        assertNull(PadDatagram.decode(key, wire + byteArrayOf(0)))
        wire[26] = (wire[26].toInt() xor 1).toByte()
        assertNull(PadDatagram.decode(key, wire))
    }

    @Test fun queuedAnalogBurstDoesNotEraseAQuickButtonTap() {
        val neutral = PhonePadReport.encode(emptySet(), ByteArray(4))
        val pressed = PhonePadReport.encode(setOf("A"), ByteArray(4))
        val latestAxes = byteArrayOf(82, -35, 0, 0)
        val released = PhonePadReport.encode(emptySet(), latestAxes)
        val queue = PhonePadSendQueue(neutral)
        queue.offer(pressed, digital = true)
        repeat(512) { i ->
            queue.offer(PhonePadReport.encode(setOf("A"), byteArrayOf((i % 100).toByte(), -35, 0, 0)),
                digital = false)
        }
        queue.offer(released, digital = true)
        assertArrayEquals(pressed, queue.next(0))
        assertArrayEquals(released, queue.next(0))
        assertArrayEquals(released, queue.next(0))
    }

    @Test fun analogBurstDeliversTheNewestSampleAndNeutralResetDropsStaleEdges() {
        val neutral = PhonePadReport.encode(emptySet(), ByteArray(4))
        val queue = PhonePadSendQueue(neutral)
        val latest = PhonePadReport.encode(emptySet(), byteArrayOf(114, -100, 24, 67))
        queue.offer(PhonePadReport.encode(emptySet(), byteArrayOf(1, 2, 3, 4)), digital = false)
        queue.offer(latest, digital = false)
        assertArrayEquals(latest, queue.next(0))

        queue.offer(state, digital = true)
        queue.offer(latest, digital = false)
        queue.reset(neutral)
        assertArrayEquals(neutral, queue.next(0))
        assertArrayEquals(neutral, queue.next(0))
    }

    @Test fun anInputEdgeWakesTheWaitingSender() {
        val neutral = PhonePadReport.encode(emptySet(), ByteArray(4))
        val queue = PhonePadSendQueue(neutral)
        val pendingRead = FutureTask { queue.next(5_000) }
        val reader = Thread(pendingRead).apply { start() }
        try {
            queue.offer(state, digital = true)
            assertArrayEquals(state, pendingRead.get(2, TimeUnit.SECONDS))
        } finally {
            reader.interrupt()
            reader.join()
        }
    }
}
