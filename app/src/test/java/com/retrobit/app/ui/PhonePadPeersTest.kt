package com.retrobit.app.ui

import com.retrobit.app.ui.screens.PhonePadPeers
import com.retrobit.app.ui.screens.PhonePadReport
import com.retrobit.app.ui.screens.PhonePadReportChanges
import com.retrobit.app.ui.screens.PhonePadReportDelivery
import java.util.ArrayDeque
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PhonePadPeersTest {
    @Test fun rosterDistinguishesActivePhonesFromReservedSeats() {
        val peers = PhonePadPeers()
        peers.accept(10, 1, 0)
        peers.accept(20, 1, 300)
        assertEquals(mapOf(0 to true, 1 to true), peers.seatStates())
        peers.expire(650) { }
        assertEquals(mapOf(0 to false, 1 to true), peers.seatStates())
        peers.accept(10, 2, 700)
        assertEquals(mapOf(0 to true, 1 to true), peers.seatStates())
        peers.accept(20, 2, 2_850)
        peers.expire(2_900) { }
        assertEquals(mapOf(1 to true), peers.seatStates())
    }

    @Test fun unchangedReportsDoNotWakeTheUiButEveryEdgeDoes() {
        val changes = PhonePadReportChanges()
        val epoch = Any()
        val right = PhonePadReport.encode(setOf("→"), ByteArray(4))
        val neutral = PhonePadReport.encode(emptySet(), ByteArray(4))
        assertTrue(changes.shouldPost(epoch, 0, right))
        assertFalse(changes.shouldPost(epoch, 0, right.copyOf()))
        assertTrue(changes.shouldPost(epoch, 1, right))
        assertTrue(changes.shouldPost(epoch, 0, neutral))
        assertFalse(changes.shouldPost(epoch, 0, neutral.copyOf()))
        assertTrue(changes.shouldPost(epoch, 0, right))
        assertFalse(changes.shouldPost(epoch, 1, right))
    }

    @Test fun aNewSinkOrLayoutReceivesTheFirstCompleteReportAgain() {
        val changes = PhonePadReportChanges()
        val held = PhonePadReport.encode(setOf("A"), ByteArray(4))
        val first = Any()
        val second = Any()
        assertFalse(changes.shouldPost(null, 0, held))
        assertTrue(changes.shouldPost(first, 0, held))
        assertTrue(changes.shouldPost(first, 1, held))
        assertFalse(changes.shouldPost(null, 0, held))
        assertTrue(changes.shouldPost(second, 0, held))
        assertFalse(changes.shouldPost(second, 0, held))
        assertTrue(changes.shouldPost(second, 1, held))
    }

    @Test fun queuedReportsCannotCrossAnOwnerHandoffAndFirstNewPressIsNotLost() {
        val queue = DeliveryQueue()
        val held = PhonePadReport.encode(setOf("A"), ByteArray(4))
        assertTrue(queue.delivery.enqueue(0, held, 10))
        queue.epoch = Any()
        assertTrue(queue.delivery.enqueue(0, held.copyOf(), 20))

        queue.pending.removeFirst().invoke()
        assertTrue(queue.received.isEmpty())
        queue.drain()
        assertEquals(1, queue.received.size)
        assertArrayEquals(held, queue.received.single().report)
        assertEquals(20L, queue.received.single().receivedAt)
        assertFalse(queue.delivery.enqueue(0, held, 30))
        assertTrue(queue.pending.isEmpty())
    }

    @Test fun detachedSinkDropsQueuedEdgesAndReattachmentReceivesHeldReport() {
        val queue = DeliveryQueue()
        val held = PhonePadReport.encode(setOf("→"), ByteArray(4))
        val neutral = PhonePadReport.encode(emptySet(), ByteArray(4))
        assertTrue(queue.delivery.enqueue(0, held, 10))
        assertTrue(queue.delivery.enqueue(0, neutral, 11))
        queue.epoch = null
        queue.drain()
        assertTrue(queue.received.isEmpty())
        assertFalse(queue.delivery.enqueue(0, held, 12))
        assertTrue(queue.pending.isEmpty())

        queue.epoch = Any()
        assertTrue(queue.delivery.enqueue(0, held, 20))
        queue.drain()
        assertArrayEquals(held, queue.received.single().report)
        assertEquals(20L, queue.received.single().receivedAt)
    }

    @Test fun layoutResetDropsOldPressAndStaleReleaseWithoutSuppressingFreshEdges() {
        val queue = DeliveryQueue()
        val held = PhonePadReport.encode(setOf("A"), ByteArray(4))
        val neutral = PhonePadReport.encode(emptySet(), ByteArray(4))
        assertTrue(queue.delivery.enqueue(0, held, 10))
        assertTrue(queue.delivery.enqueue(0, neutral, 11, stale = true))
        queue.epoch = Any()
        assertTrue(queue.delivery.enqueue(0, held, 20))
        assertTrue(queue.delivery.enqueue(0, neutral, 21))

        repeat(2) { queue.pending.removeFirst().invoke() }
        assertTrue(queue.received.isEmpty())
        queue.drain()
        assertEquals(listOf(20L, 21L), queue.received.map { it.receivedAt })
        assertArrayEquals(held, queue.received[0].report)
        assertArrayEquals(neutral, queue.received[1].report)
        assertTrue(queue.received.none { it.stale })
    }

    @Test fun closedHostDropsAllQueuedReportsAndDoesNotPostAgain() {
        val queue = DeliveryQueue()
        val held = PhonePadReport.encode(setOf("A"), ByteArray(4))
        val neutral = PhonePadReport.encode(emptySet(), ByteArray(4))
        assertTrue(queue.delivery.enqueue(0, held, 10))
        assertTrue(queue.delivery.enqueue(0, neutral, 11, stale = true))
        queue.closed = true
        queue.drain()
        assertTrue(queue.received.isEmpty())
        assertFalse(queue.delivery.enqueue(0, held, 12))
        assertTrue(queue.pending.isEmpty())
    }

    @Test fun staleDisconnectReleasesBeforeReconnectAndPreservesDigitalEdges() {
        val peers = PhonePadPeers()
        val queue = DeliveryQueue()
        val held = PhonePadReport.encode(setOf("A"), ByteArray(4))
        val neutral = PhonePadReport.encode(emptySet(), ByteArray(4))
        assertEquals(0, peers.accept(10, 1, 0)?.seat)
        assertTrue(queue.delivery.enqueue(0, held, 0))
        peers.expire(600) { expired ->
            assertTrue(expired.released)
            assertFalse(expired.freed)
            assertTrue(queue.delivery.enqueue(expired.seat, neutral, 600, stale = true))
        }
        assertEquals(PhonePadPeers.Accepted(0, PhonePadPeers.Connection.RECONNECTED), peers.accept(10, 2, 650))
        assertTrue(queue.delivery.enqueue(0, held, 650))
        assertTrue(queue.delivery.enqueue(0, neutral, 651))
        queue.drain()

        assertEquals(listOf(0L, 600L, 650L, 651L), queue.received.map { it.receivedAt })
        assertEquals(listOf(false, true, false, false), queue.received.map { it.stale })
        assertArrayEquals(held, queue.received[0].report)
        assertArrayEquals(neutral, queue.received[1].report)
        assertArrayEquals(held, queue.received[2].report)
        assertArrayEquals(neutral, queue.received[3].report)
    }

    @Test fun eachSeatReceivesItsFirstReportWithoutDuplicateUiPosts() {
        val queue = DeliveryQueue()
        val held = PhonePadReport.encode(setOf("→"), ByteArray(4))
        val neutral = PhonePadReport.encode(emptySet(), ByteArray(4))
        assertTrue(queue.delivery.enqueue(0, held, 10))
        assertTrue(queue.delivery.enqueue(1, held, 11))
        repeat(100) {
            assertFalse(queue.delivery.enqueue(0, held.copyOf(), 12))
            assertFalse(queue.delivery.enqueue(1, held.copyOf(), 12))
        }
        assertEquals(2, queue.pending.size)
        assertTrue(queue.delivery.enqueue(0, neutral, 13))
        assertTrue(queue.delivery.enqueue(0, held, 14))
        queue.drain()
        assertEquals(listOf(0, 1, 0, 0), queue.received.map { it.seat })
        assertEquals(listOf(10L, 11L, 13L, 14L), queue.received.map { it.receivedAt })
    }

    private class DeliveryQueue {
        var epoch: Any? = Any()
        var closed = false
        val pending = ArrayDeque<() -> Unit>()
        val received = mutableListOf<Received>()
        val delivery = PhonePadReportDelivery(
            currentEpoch = { epoch },
            isClosed = { closed },
            post = { pending.addLast(it) },
            deliver = { seat, report, receivedAt, stale -> received.add(Received(seat, report, receivedAt, stale)) }
        )

        fun drain() {
            while (pending.isNotEmpty()) pending.removeFirst().invoke()
        }

        data class Received(val seat: Int, val report: ByteArray, val receivedAt: Long, val stale: Boolean)
    }

    @Test fun stalePadReleasesInputBeforeItsSeatBecomesAvailable() {
        val peers = PhonePadPeers()
        repeat(4) { assertEquals(it, peers.accept(it.toLong(), 1, 100)?.seat) }
        assertNull(peers.accept(4, 1, 120))
        val expired = mutableListOf<PhonePadPeers.Expired>()
        peers.expire(750, expired::add)
        assertEquals((0..3).map { PhonePadPeers.Expired(it, released = true, freed = false) }, expired)
        assertNull(peers.accept(4, 1, 751))

        expired.clear()
        peers.expire(2100, expired::add)
        assertEquals((0..3).map { PhonePadPeers.Expired(it, released = false, freed = true) }, expired)
        assertNull(peers.accept(0, 1, 2100))
        assertEquals(0, peers.accept(4, 1, 2100)?.seat)
        assertEquals(1, peers.accept(0, 2, 2100)?.seat)
    }

    @Test fun reconnectWithinLeaseKeepsSeatAndARepeatedPacketDoesNotRenewIt() {
        val peers = PhonePadPeers()
        assertEquals(0, peers.accept(10, 1, 0)?.seat)
        assertNull(peers.accept(10, 1, 200))
        val expired = mutableListOf<PhonePadPeers.Expired>()
        peers.expire(650, expired::add)
        assertEquals(listOf(PhonePadPeers.Expired(0, released = true, freed = false)), expired)
        assertEquals(PhonePadPeers.Accepted(0, PhonePadPeers.Connection.RECONNECTED), peers.accept(10, 2, 700))
        expired.clear()
        peers.expire(1_200, expired::add)
        assertEquals(emptyList<PhonePadPeers.Expired>(), expired)
    }

    @Test fun evictsExpiredIdentitiesBeyond256WithoutRejectingNewClients() {
        val peers = PhonePadPeers()
        for (i in 0 until 260) {
            val accepted = peers.accept(i.toLong(), 1, i * 10L)
            assertEquals(i % 4, accepted?.seat)
            // After 4 seats fill, advance time enough to expire and free them for subsequent IDs.
            if (i % 4 == 3) {
                val baseTime = i * 10L
                peers.expire(baseTime + 2000L) {}
            }
        }
        val extra = peers.accept(9999L, 1, 5000L)
        assertEquals(0, extra?.seat)
    }
}
