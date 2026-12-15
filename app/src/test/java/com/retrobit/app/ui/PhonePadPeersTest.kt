package com.retrobit.app.ui

import com.retrobit.app.ui.screens.PhonePadPeers
import com.retrobit.app.ui.screens.PhonePadReport
import com.retrobit.app.ui.screens.PhonePadReportChanges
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
