package com.retrobit.app.ui.screens

/** Owned by the UDP worker. Compare with the last enqueued report to preserve press and release order. */
internal class PhonePadReportChanges {
    private var epoch: Any? = null
    private val lastQueued = arrayOfNulls<ByteArray>(4)

    fun shouldPost(deliveryEpoch: Any?, seat: Int, report: ByteArray): Boolean {
        if (deliveryEpoch == null) return false
        if (epoch !== deliveryEpoch) {
            lastQueued.fill(null)
            epoch = deliveryEpoch
        }
        if (lastQueued[seat]?.contentEquals(report) == true) return false
        lastQueued[seat] = report
        return true
    }
}

internal class PhonePadReportDelivery(
    private val currentEpoch: () -> Any?,
    private val isClosed: () -> Boolean,
    private val post: (() -> Unit) -> Unit,
    private val deliver: (Int, ByteArray, Long, Boolean) -> Unit
) {
    private val changes = PhonePadReportChanges()

    fun enqueue(seat: Int, report: ByteArray, receivedAt: Long, stale: Boolean = false): Boolean {
        if (isClosed()) return false
        val queuedEpoch = currentEpoch() ?: return false
        if (!changes.shouldPost(queuedEpoch, seat, report)) return false
        post {
            if (!isClosed() && currentEpoch() === queuedEpoch) {
                deliver(seat, report, receivedAt, stale)
            }
        }
        return true
    }
}

/** Owned by the UDP worker. Retain sequence high-water marks after releasing seats. */
internal class PhonePadPeers {
    enum class Connection { PAIRED, RECONNECTED, ACTIVE }
    data class Accepted(val seat: Int, val connection: Connection)
    data class Expired(val seat: Int, val released: Boolean, val freed: Boolean)

    private class Peer(var seat: Int, var sequence: Long, var seenAt: Long, var released: Boolean = false)
    private val peers = mutableMapOf<Long, Peer>()
    private val seats = arrayOfNulls<Peer>(4)

    fun seatStates(): Map<Int, Boolean> = buildMap {
        seats.forEachIndexed { seat, peer ->
            if (peer != null) put(seat, !peer.released)
        }
    }

    fun accept(id: Long, sequence: Long, now: Long): Accepted? {
        val previous = peers[id]
        if (sequence <= (previous?.sequence ?: 0L)) return null
        if (previous == null && peers.size >= MAX_IDENTITIES) {
            peers.entries
                .filter { it.value.seat < 0 }
                .minByOrNull { it.value.seenAt }
                ?.key
                ?.let(peers::remove)
            if (peers.size >= MAX_IDENTITIES) return null
        }
        val seat = previous?.seat?.takeIf { it >= 0 } ?: seats.indexOfFirst { it == null }
        if (seat < 0) return null
        val connection = when {
            previous == null -> Connection.PAIRED
            previous.released -> Connection.RECONNECTED
            else -> Connection.ACTIVE
        }
        val peer = previous ?: Peer(seat, sequence, now).also { peers[id] = it }
        peer.seat = seat
        peer.sequence = sequence
        peer.seenAt = now
        peer.released = false
        seats[seat] = peer
        return Accepted(seat, connection)
    }

    fun expire(now: Long, onExpire: (Expired) -> Unit) {
        seats.forEachIndexed { seat, peer ->
            peer ?: return@forEachIndexed
            val idle = now - peer.seenAt
            val release = !peer.released && idle >= STALE_MILLIS
            val free = idle >= LEASE_MILLIS
            if (release) peer.released = true
            if (free) {
                peer.seat = -1
                seats[seat] = null
            }
            if (release || free) onExpire(Expired(seat, release, free))
        }
    }

    private companion object {
        const val STALE_MILLIS = 600L
        const val LEASE_MILLIS = 2_000L
        // Retaining a bounded history prevents an old, valid datagram from reclaiming a seat.
        const val MAX_IDENTITIES = 256
    }
}
