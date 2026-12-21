package com.retrobit.app.ui.screens

import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.retrobit.app.BuildConfig
import java.io.Closeable
import java.io.IOException
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.InetSocketAddress
import java.nio.ByteBuffer
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.ArrayDeque
import java.util.concurrent.TimeUnit
import java.util.concurrent.locks.ReentrantLock
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec
import kotlin.concurrent.withLock

internal interface PhonePadOutput {
    fun key(label: String, down: Boolean)
    fun axis(index: Int, x: Float, y: Float)
    fun neutral()
}

/** Whole reports supersede pending analog motion, but button and hat edges stay in order. */
internal class PhonePadSendQueue(neutral: ByteArray) {
    private data class Report(val bytes: ByteArray, val digital: Boolean)

    private val lock = ReentrantLock()
    private val available = lock.newCondition()
    private val pending = ArrayDeque<Report>()
    private var latest = neutral

    fun offer(report: ByteArray, digital: Boolean) = lock.withLock {
        if (pending.peekLast()?.digital == false) pending.removeLast()
        if (pending.size == MAX_PENDING) pending.removeFirst()
        pending.addLast(Report(report, digital))
        latest = report
        available.signal()
    }

    fun reset(neutral: ByteArray) = lock.withLock {
        pending.clear()
        pending.addLast(Report(neutral, digital = true))
        latest = neutral
        available.signal()
    }

    fun next(waitMillis: Long): ByteArray = lock.withLock {
        var remaining = TimeUnit.MILLISECONDS.toNanos(waitMillis)
        while (pending.isEmpty() && remaining > 0) {
            remaining = available.awaitNanos(remaining)
        }
        pending.pollFirst()?.bytes ?: latest
    }

    private companion object {
        const val MAX_PENDING = 32
    }
}

/** The code is a random session key, never sent on the wire. */
internal object PadDatagram {
    const val INPUT: Byte = 1
    const val ACK: Byte = 2
    const val SIZE = 60
    data class Frame(val kind: Byte, val controller: Long, val sequence: Long, val report: ByteArray)

    private val macCache = ThreadLocal<Pair<ByteArray, Mac>?>()

    private fun mac(key: ByteArray, body: ByteArray): ByteArray {
        val cached = macCache.get()
        val mac = if (cached != null && cached.first.contentEquals(key)) {
            cached.second
        } else {
            Mac.getInstance("HmacSHA256").apply {
                init(SecretKeySpec(key, "HmacSHA256"))
            }.also { macCache.set(key.copyOf() to it) }
        }
        return mac.doFinal(body)
    }

    fun encode(key: ByteArray, frame: Frame): ByteArray {
        require(frame.report.size == 7)
        val body = ByteBuffer.allocate(28).putInt(0x52425031).put(frame.kind)
            .putLong(frame.controller).putLong(frame.sequence).put(frame.report).array()
        return body + mac(key, body)
    }

    fun decode(key: ByteArray, packet: ByteArray): Frame? {
        if (packet.size != SIZE) return null
        val body = packet.copyOf(28)
        if (!MessageDigest.isEqual(mac(key, body), packet.copyOfRange(28, SIZE))) return null
        val input = ByteBuffer.wrap(body)
        if (input.int != 0x52425031) return null
        val kind = input.get()
        val controller = input.long
        val sequence = input.long
        if (sequence <= 0 || (kind != INPUT && kind != ACK)) return null
        return Frame(kind, controller, sequence, ByteArray(7).also { input.get(it) })
    }
}

internal data class PhonePadQuality(
    val rttMs: Int = 0,
    val lossPercent: Int = 0,
    val level: Level = Level.GOOD
) {
    enum class Level { EXCELLENT, GOOD, FAIR, POOR }

    companion object {
        fun from(rttMs: Int, lossPercent: Int): PhonePadQuality {
            val level = when {
                rttMs <= 25 && lossPercent <= 1 -> Level.EXCELLENT
                rttMs <= 55 && lossPercent <= 4 -> Level.GOOD
                rttMs <= 110 && lossPercent <= 12 -> Level.FAIR
                else -> Level.POOR
            }
            return PhonePadQuality(rttMs.coerceAtLeast(0), lossPercent.coerceIn(0, 100), level)
        }
    }
}

internal object PhonePadLan {
    internal const val PORT = 39376
    private const val EXPIRY = 1_500L
    private val random = SecureRandom()
    private val main = Handler(Looper.getMainLooper())
    private val neutral = PhonePadReport.encode(emptySet(), ByteArray(4))
    private val staleRelease = BooleanArray(4)

    internal fun consumeStaleRelease(seat: Int): Boolean {
        val idx = seat.coerceIn(0, 3)
        val was = staleRelease[idx]
        staleRelease[idx] = false
        return was
    }

    // Each foreground screen owns its sink. Identity prevents an outgoing Activity from
    // clearing the incoming Activity's subscription during a lifecycle handoff.
    private var owner: Any? = null
    private val backgroundStop = Runnable { if (owner == null) PhonePadLobby.stop() }
    private var sink: ((Int, ByteArray, Long) -> Unit)? = null
    private var peerListener: ((Map<Int, Boolean>) -> Unit)? = null
    var peerSeats by mutableStateOf<Map<Int, Boolean>>(emptyMap())
        private set
    private val seatRumble = Array(4) { ByteArray(2) }

    fun deviceId(seat: Int): Int = -1000 - seat
    fun seatOf(id: Int): Int = (-1000 - id).coerceIn(0, 3)
    fun isRemoteDevice(id: Int): Boolean = id in -1003..-1000
    fun isActiveRemoteDevice(id: Int): Boolean = peerSeats[-1000 - id] == true

    fun setRumbleForPort(port: Int, weak: Float, strong: Float) {
        val seat = port.coerceIn(0, 3)
        seatRumble[seat][0] = (weak.coerceIn(0f, 1f) * 255f).toInt().toByte()
        seatRumble[seat][1] = (strong.coerceIn(0f, 1f) * 255f).toInt().toByte()
    }
    private var layout: (() -> String)? = null
    private val delivered = arrayOfNulls<ByteArray>(4)
    @Volatile private var deliveryEpoch: Any? = null

    private fun resetDelivery() {
        delivered.fill(null)
        staleRelease.fill(false)
        deliveryEpoch = if (sink != null) Any() else null
    }

    private fun deliver(
        seat: Int,
        report: ByteArray,
        receivedAt: Long = SystemClock.uptimeMillis(),
        stale: Boolean = false
    ) {
        val target = sink ?: return
        if (delivered[seat]?.contentEquals(report) == true) return
        delivered[seat] = report
        if (stale) staleRelease[seat] = true
        target(seat, report, receivedAt)
    }
    fun attach(
        owner: Any,
        layout: () -> String = { "" },
        onPeersChanged: ((Map<Int, Boolean>) -> Unit)? = null,
        sink: (Int, ByteArray, Long) -> Unit
    ) {
        main.removeCallbacks(backgroundStop)
        this.owner = owner
        this.sink = sink
        this.layout = layout
        peerListener = onPeersChanged
        resetDelivery()
        onPeersChanged?.invoke(peerSeats)
    }

    fun detach(owner: Any) {
        if (this.owner !== owner) return
        this.owner = null
        sink = null
        layout = null
        peerListener = null
        resetDelivery()
        // Handoffs between pairing, library and game can pause one Activity before the
        // next attaches. After the grace period even a phone sending heartbeats must stop.
        main.removeCallbacks(backgroundStop)
        if (!hostHasActivePeer && !PhonePadLobby.showCode) PhonePadLobby.stop()
        else main.postDelayed(backgroundStop, 5_000L)
    }

    private fun updatePeers(seats: Map<Int, Boolean>) {
        if (peerSeats == seats) return
        peerSeats = seats
        peerListener?.invoke(seats)
    }

    fun newCode(): String = ByteArray(16).also(random::nextBytes).joinToString("") { "%02x".format(it) }
        .chunked(4).joinToString("-")

    fun newShortCode(): String = PhonePadShortCode.generate(random)

    private fun key(code: String): ByteArray? {
        val normalized = code.trim().replace("-", "")
        val hex = if (normalized.matches(Regex("[0-9a-fA-F]{32}"))) normalized
            else PhonePadShortCode.expand(normalized) ?: return null
        return hex.chunked(2).map { it.toInt(16).toByte() }.toByteArray()
    }

    @Volatile private var hostHasActivePeer = false

    class Host(code: String, shortCode: String? = null) : Closeable {
        private val key = requireNotNull(key(code))
        private val shortKey = shortCode?.let { requireNotNull(key(it)) }
        private val socket = DatagramSocket(PORT).apply { soTimeout = 50 }
        @Volatile private var closed = false
        @Volatile private var console = ByteArray(7)
        private val peers = PhonePadPeers()
        private val pendingReports = PhonePadReportDelivery(
            currentEpoch = { deliveryEpoch },
            isClosed = { closed },
            post = { main.post(it) },
            deliver = { seat, report, receivedAt, stale -> deliver(seat, report, receivedAt, stale) }
        )
        private var acceptedReports = 0L
        private var uiPosts = 0L
        private val worker = Thread(::receive, "Retrobit UDP host")
        private val updateLayout = object : Runnable {
            override fun run() {
                if (closed) return
                // The TV pairing dialog can close without detaching the foreground Activity.
                if (!hostHasActivePeer && !PhonePadLobby.showCode) {
                    PhonePadLobby.stop()
                    return
                }
                val current = layout?.invoke().orEmpty()
                val index = com.retrobit.app.data.ConsoleCatalog.consoles.indexOfFirst { it.id == current.substringBefore('/') }
                val variant = listOf("", "gbc", "sms", "gg").indexOf(current.substringAfter('/', "")).coerceAtLeast(0)
                if (console[0].toInt() != index + 1 || console[1].toInt() != variant) {
                    resetDelivery()
                    console = byteArrayOf((index + 1).toByte(), variant.toByte(), 0, 0, 0, 0, 0)
                }
                main.postDelayed(this, 100)
            }
        }

        val isAlive: Boolean
            get() = !closed && !socket.isClosed && worker.isAlive

        init {
            main.post(updateLayout)
            worker.start()
            Log.i("PhonePad", "transport=udp event=listening")
        }

        private fun receive() {
            val packet = DatagramPacket(ByteArray(PadDatagram.SIZE + 1), PadDatagram.SIZE + 1)
            while (!closed) {
                try {
                    packet.length = packet.data.size
                    socket.receive(packet)
                    val receivedAt = SystemClock.uptimeMillis()
                    val bytes = packet.data.copyOf(packet.length)
                    var matchedKey = key
                    var frame = PadDatagram.decode(key, bytes)
                    if (frame == null && shortKey != null) {
                        matchedKey = shortKey
                        frame = PadDatagram.decode(shortKey, bytes)
                    }
                    if (frame?.kind == PadDatagram.INPUT) {
                        val now = SystemClock.elapsedRealtime()
                        expirePeers(now)
                        val accepted = peers.accept(frame.controller, frame.sequence, now)
                        if (accepted != null) {
                            val seat = accepted.seat
                            if (accepted.connection != PhonePadPeers.Connection.ACTIVE) {
                                val event = accepted.connection.name.lowercase()
                                Log.i("PhonePad", "transport=udp event=$event seat=${seat + 1}")
                                publishSeats()
                            }
                            if (BuildConfig.DEBUG) acceptedReports++
                            enqueue(seat, frame.report, receivedAt)
                            val rumble = seatRumble[seat.coerceIn(0, 3)]
                            val ackPayload = console.copyOf()
                            ackPayload[2] = rumble[0]
                            ackPayload[3] = rumble[1]
                            val ack = PadDatagram.encode(matchedKey, frame.copy(kind = PadDatagram.ACK, report = ackPayload))
                            runCatching { socket.send(DatagramPacket(ack, ack.size, packet.socketAddress)) }
                        }
                    }
                } catch (_: java.net.SocketTimeoutException) {
                } catch (e: IOException) {
                    if (closed || socket.isClosed) break
                    Log.w("PhonePad", "transport=udp event=receive_transient_io", e)
                    try { Thread.sleep(100) } catch (_: InterruptedException) { break }
                }
                expirePeers(SystemClock.elapsedRealtime())
            }
            if (BuildConfig.DEBUG) {
                Log.i("PhonePad", "transport=udp event=dispatch_summary accepted=$acceptedReports ui_posts=$uiPosts")
            }
        }

        private fun enqueue(seat: Int, report: ByteArray, receivedAt: Long, stale: Boolean = false) {
            if (pendingReports.enqueue(seat, report, receivedAt, stale) && BuildConfig.DEBUG) uiPosts++
        }

        private fun expirePeers(now: Long) {
            var changed = false
            peers.expire(now) { expired ->
                changed = true
                if (expired.released) {
                    Log.i("PhonePad", "transport=udp event=stale seat=${expired.seat + 1}")
                    enqueue(expired.seat, neutral, SystemClock.uptimeMillis(), stale = true)
                }
                if (expired.freed) Log.i("PhonePad", "transport=udp event=seat_available seat=${expired.seat + 1}")
            }
            if (changed) publishSeats()
        }

        private fun publishSeats() {
            val seats = peers.seatStates()
            // A stale seat has already released input, but keep the host for its 2 s reconnect lease.
            // Serialize publication with close() so an old worker cannot mark a new host as paired.
            main.post {
                if (!closed) {
                    hostHasActivePeer = seats.isNotEmpty()
                    updatePeers(seats)
                    if (owner == null && !hostHasActivePeer && !PhonePadLobby.showCode) PhonePadLobby.stop()
                }
            }
        }

        override fun close() {
            closed = true
            socket.close()
            hostHasActivePeer = false
            main.removeCallbacks(updateLayout)
            repeat(4) { deliver(it, neutral, stale = true) }
            updatePeers(emptyMap())
            Log.i("PhonePad", "transport=udp event=closed")
        }
    }

    private fun discoveryTargets(): List<InetSocketAddress> {
        val addresses = runCatching {
            java.net.NetworkInterface.getNetworkInterfaces().toList()
                .filter { it.isUp && !it.isLoopback }
                .flatMap { network -> network.interfaceAddresses.mapNotNull { it.broadcast } }
                .filterIsInstance<java.net.Inet4Address>()
        }.getOrDefault(emptyList())
        return (addresses + InetAddress.getByName("255.255.255.255"))
            .distinct()
            .map { InetSocketAddress(it, PORT) }
    }

    class Client(
        code: String,
        private val address: String,
        private val discoveryFallback: Boolean = false,
        private val onError: () -> Unit = {},
        private val onQuality: (PhonePadQuality) -> Unit = {},
        private val onRumble: (weak: Int, strong: Int) -> Unit = { _, _ -> },
        private val onUnicastLocked: (String) -> Unit = {},
        private val status: (Boolean, String) -> Unit
    ) : Closeable, PhonePadOutput {
        private val key = requireNotNull(key(code))
        private val socket = DatagramSocket().apply { broadcast = true; soTimeout = 25 }
        private val id = random.nextLong()
        private val stateLock = Any()
        private val buttons = mutableSetOf<String>()
        private val axes = ByteArray(4)
        private val reports = PhonePadSendQueue(neutral)
        private val sentAtRing = LongArray(64)
        private val sentSeqRing = LongArray(64)
        @Volatile private var closed = false
        @Volatile private var endpoint: InetSocketAddress? = null
        @Volatile private var lastAck = 0L
        @Volatile private var sequence = 0L
        @Volatile private var unicastNotified = false
        private val worker = Thread(::sendReports, "Retrobit UDP input")
        private val acknowledgements = Thread(::receiveAcks, "Retrobit UDP acknowledgements")

        val isAlive: Boolean
            get() = !closed && !socket.isClosed && worker.isAlive && acknowledgements.isAlive

        init {
            worker.start()
            acknowledgements.start()
        }

        private fun sendReports() {
            val target = try {
                InetSocketAddress(InetAddress.getByName(address.ifBlank { "255.255.255.255" }), PORT)
            } catch (_: IOException) {
                closed = true
                runCatching { socket.close() }
                main.post { onError() }
                return
            }
            var broadcasts = emptyList<InetSocketAddress>()
            var broadcastRefresh = 0L
            var searchAttempts = 0
            while (!closed) {
                try {
                    val connected = SystemClock.elapsedRealtime() - lastAck <= EXPIRY && endpoint != null
                    val idle = synchronized(stateLock) { buttons.isEmpty() && axes.all { it == 0.toByte() } }
                    // Adaptive heartbeat: 32ms during active play, 110ms when idle to save phone battery & Wi-Fi airtime.
                    val wait = when {
                        !connected -> 160L
                        idle -> 110L
                        else -> 32L
                    }
                    val report = reports.next(wait)
                    val seq = ++sequence
                    val slot = (seq and 63L).toInt()
                    sentSeqRing[slot] = seq
                    sentAtRing[slot] = SystemClock.elapsedRealtime()
                    val frame = PadDatagram.encode(key, PadDatagram.Frame(PadDatagram.INPUT, id, seq, report))
                    val useBroadcast = !connected && discoveryFallback &&
                        (address.isBlank() || ++searchAttempts % 3 == 0)
                    if (useBroadcast) {
                        val now = SystemClock.elapsedRealtime()
                        if (now >= broadcastRefresh) {
                            broadcasts = discoveryTargets()
                            broadcastRefresh = now + 3_000
                        }
                        broadcasts.forEach { destination ->
                            try { socket.send(DatagramPacket(frame, frame.size, destination)) }
                            catch (_: IOException) { }
                        }
                    } else {
                        if (connected) searchAttempts = 0
                        val destination = if (connected || discoveryFallback) endpoint ?: target else target
                        socket.send(DatagramPacket(frame, frame.size, destination))
                    }
                } catch (_: IOException) {
                    if (closed) return
                    try { Thread.sleep(50) } catch (_: InterruptedException) { return }
                } catch (_: InterruptedException) { return }
            }
        }

        private fun receiveAcks() {
            var received = 0L
            var ackCount = 0L
            var missedCount = 0L
            var ewmaRtt = 0f
            var lastQualityPost = 0L
            var prior: Pair<Boolean, String>? = null
            val incoming = DatagramPacket(ByteArray(PadDatagram.SIZE + 1), PadDatagram.SIZE + 1)
            fun update(state: Pair<Boolean, String>) {
                if (prior == state) return
                prior = state
                main.post { if (!closed) status(state.first, state.second) }
            }
            while (!closed) {
                try {
                    incoming.length = incoming.data.size
                    socket.receive(incoming)
                    val ack = PadDatagram.decode(key, incoming.data.copyOf(incoming.length))
                    if (ack?.kind == PadDatagram.ACK && ack.controller == id && ack.sequence in (received + 1)..sequence) {
                        val now = SystemClock.elapsedRealtime()
                        if (received > 0L && ack.sequence > received + 1) {
                            missedCount += (ack.sequence - received - 1).coerceAtMost(10)
                        }
                        ackCount++
                        received = ack.sequence
                        lastAck = now
                        val resolved = incoming.socketAddress as InetSocketAddress
                        endpoint = resolved
                        if (!unicastNotified) {
                            unicastNotified = true
                            val hostIp = resolved.address?.hostAddress.orEmpty()
                            if (hostIp.isNotEmpty()) main.post { if (!closed) onUnicastLocked(hostIp) }
                        }
                        val slot = (ack.sequence and 63L).toInt()
                        if (sentSeqRing[slot] == ack.sequence) {
                            val rtt = (now - sentAtRing[slot]).coerceIn(1L, 999L).toFloat()
                            ewmaRtt = if (ewmaRtt <= 0f) rtt else ewmaRtt * 0.78f + rtt * 0.22f
                        }
                        if (now - lastQualityPost >= 500L) {
                            lastQualityPost = now
                            val total = (ackCount + missedCount).coerceAtLeast(1L)
                            val lossPct = ((missedCount * 100L) / total).toInt().coerceIn(0, 100)
                            val q = PhonePadQuality.from(ewmaRtt.toInt(), lossPct)
                            main.post { if (!closed) onQuality(q) }
                        }
                        val weak = ack.report[2].toInt() and 0xFF
                        val strong = ack.report[3].toInt() and 0xFF
                        if (weak > 0 || strong > 0) {
                            main.post { if (!closed) onRumble(weak, strong) }
                        }
                        val console = com.retrobit.app.data.ConsoleCatalog.consoles
                            .getOrNull(ack.report[0].toInt() - 1)?.id.orEmpty()
                        val ext = listOf("", "gbc", "sms", "gg").getOrNull(ack.report[1].toInt()).orEmpty()
                        update(true to if (console.isEmpty()) "" else "$console/$ext")
                    }
                } catch (_: java.net.SocketTimeoutException) {
                } catch (e: IOException) {
                    if (closed || socket.isClosed) return
                    Log.w("PhonePad", "transport=udp event=ack_transient_io", e)
                    try { Thread.sleep(80) } catch (_: InterruptedException) { return }
                }
                if (SystemClock.elapsedRealtime() - lastAck > EXPIRY) update(false to "")
            }
        }

        override fun key(label: String, down: Boolean) {
            val report = synchronized(stateLock) {
                val changed = if (down) buttons.add(label) else buttons.remove(label)
                if (changed) PhonePadReport.encode(buttons, axes) else null
            }
            if (report != null) reports.offer(report, digital = true)
        }
        override fun axis(index: Int, x: Float, y: Float) {
            val horizontal = (x.coerceIn(-1f, 1f) * 127).toInt().toByte()
            val vertical = (y.coerceIn(-1f, 1f) * 127).toInt().toByte()
            val report = synchronized(stateLock) {
                if (axes[index * 2] == horizontal && axes[index * 2 + 1] == vertical) null
                else {
                    axes[index * 2] = horizontal
                    axes[index * 2 + 1] = vertical
                    PhonePadReport.encode(buttons, axes)
                }
            }
            if (report != null) reports.offer(report, digital = false)
        }
        override fun neutral() {
            synchronized(stateLock) {
                buttons.clear()
                axes.fill(0)
            }
            reports.reset(neutral)
        }
        /** Nudges the UDP loop immediately after screen unlock or Activity resume. */
        fun wake() {
            neutral()
        }
        override fun close() {
            closed = true
            socket.close()
            worker.interrupt()
            acknowledgements.interrupt()
        }
    }
}
