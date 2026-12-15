package com.retrobit.app.ui.player

import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.content.Context
import android.os.Handler
import android.os.Looper
import com.retrobit.app.data.ConsoleCatalog
import java.io.Closeable
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.IOException
import java.util.UUID

/** Authenticated side channel to the active HID host. Only the console ID and layout variant travel. */
internal object PhoneConsoleLink {
    private val service = UUID.fromString("5a1f1882-5ff6-4422-85da-f9011c855b37")

    private class Session : Closeable {
        @Volatile var closed = false
            private set
        private var socket: Closeable? = null
        lateinit var thread: Thread

        @Synchronized fun attach(value: Closeable) {
            if (closed) { value.close(); throw IOException("Closed") }
            socket = value
        }
        @Synchronized override fun close() {
            closed = true
            runCatching { socket?.close() }
            thread.interrupt()
        }
    }

    private fun start(block: (Session) -> Unit): Closeable {
        val session = Session()
        session.thread = Thread({
            try { block(session) } catch (_: IOException) { }
            catch (_: InterruptedException) { }
            catch (_: SecurityException) { }
        }, "Retrobit console layout")
        session.thread.start()
        return session
    }

    internal fun layoutFor(console: String, fileName: String, playing: Boolean): String {
        if (!playing || ConsoleCatalog.get(console) == null) return "/"
        val variant = fileName.substringAfterLast('.', "").lowercase(java.util.Locale.ROOT)
            .takeIf { it in setOf("gg", "sms", "gbc") }.orEmpty()
        return "$console/$variant"
    }

    internal fun parseLayout(value: String): Pair<String, String> {
        val console = ConsoleCatalog.get(value.substringBefore('/'))?.id.orEmpty()
        val variant = if (console.isEmpty()) "" else value.substringAfter('/', "")
            .takeIf { it in setOf("gg", "sms", "gbc") }.orEmpty()
        return console to variant
    }

    internal fun phoneConsoleLayoutUpdate(value: String): Pair<String, String>? {
        if (value == "/") return "" to ""
        return parseLayout(value).takeIf { it.first.isNotEmpty() }
    }

    internal fun listenerRetryDelay(failures: Int): Long =
        (250L shl (failures - 1).coerceIn(0, 3)).coerceAtMost(2_000L)

    fun publish(context: Context, console: String, fileName: String, playing: () -> Boolean): Closeable = start { session ->
        val adapter = context.getSystemService(BluetoothManager::class.java)?.adapter ?: return@start
        if (!adapter.isEnabled) return@start
        val peers = linkedMapOf<String, android.bluetooth.BluetoothSocket>()
        var failures = 0
        try {
            while (!session.closed) {
                try {
                    adapter.listenUsingRfcommWithServiceRecord("Retrobit controller", service).use { server ->
                        session.attach(server)
                        while (!session.closed) {
                            val peer = server.accept()
                            failures = 0
                            try {
                                // One writer per paired controller. Keep the link open across menus and gameplay.
                                Thread({
                                    try {
                                        val out = DataOutputStream(peer.outputStream)
                                        var previous: String? = null
                                        while (!session.closed && peer.isConnected) {
                                            val layout = layoutFor(console, fileName, playing())
                                            if (previous != layout) {
                                                out.writeUTF(layout)
                                                previous = layout
                                            }
                                            Thread.sleep(100)
                                        }
                                    } catch (_: IOException) { }
                                    finally { runCatching { peer.close() } }
                                }, "Retrobit layout updates").start()
                                peers.put(peer.remoteDevice.address, peer)?.close()
                                if (peers.size > 4) peers.remove(peers.keys.first())?.close()
                            } catch (_: IOException) { peer.close() }
                        }
                    }
                } catch (_: IOException) {
                    if (session.closed || !adapter.isEnabled) return@start
                    failures++
                    Thread.sleep(listenerRetryDelay(failures))
                }
            }
        } catch (_: SecurityException) { }
        finally { peers.values.forEach { runCatching { it.close() } } }
    }

    fun follow(host: BluetoothDevice, update: (String, String) -> Unit): Closeable = start { session ->
        val main = Handler(Looper.getMainLooper())
        while (!session.closed) {
            try {
                host.createRfcommSocketToServiceRecord(service).use { socket ->
                    session.attach(socket)
                    socket.connect()
                    val input = DataInputStream(socket.inputStream)
                    while (!session.closed) {
                        val value = input.readUTF()
                        val layout = phoneConsoleLayoutUpdate(value) ?: continue
                        val (console, variant) = layout
                        main.post { if (!session.closed) update(console, variant) }
                    }
                }
            } catch (_: IOException) {
                // Transport loss must not clear the last host-published layout.
            }
            catch (_: SecurityException) { return@start }
            Thread.sleep(2500)
        }
    }
}
