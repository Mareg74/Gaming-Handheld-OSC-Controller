package com.mareg74.osccontroller.net

import android.util.Log
import com.mareg74.osccontroller.feedback.FeedbackStore
import com.mareg74.osccontroller.osc.OscCodec
import com.mareg74.osccontroller.ui.MonitorLog
import java.net.BindException
import java.net.DatagramPacket
import java.net.DatagramSocket
import kotlin.concurrent.thread

class OscUdpReceiver(
    private val feedback: FeedbackStore,
    private val log: MonitorLog
) {
    companion object {
        private const val TAG = "ThorOscRx"
        private const val STOP_JOIN_MS = 500L
        private const val BIND_ATTEMPTS = 6
        private const val BIND_RETRY_MS = 50L
    }
    private var socket: DatagramSocket? = null
    private var worker: Thread? = null

    @Synchronized
    fun start(listenPort: Int): Boolean {
        stop()
        if (!NetValidation.isValidPort(listenPort)) {
            log.listenError = "invalid listen port"
            return false
        }
        return try {
            val s = bind(listenPort)
            socket = s
            log.listenError = null
            worker = thread(name = "osc-udp-rx", isDaemon = true) {
                val buf = ByteArray(65535)
                // Tied to this socket, so a restart can never revive an old loop.
                while (!s.isClosed) {
                    try {
                        val packet = DatagramPacket(buf, buf.size)
                        s.receive(packet)
                        val bytes = packet.data.copyOf(packet.length)
                        val messages = OscCodec.decodeAll(bytes)
                        if (messages.isEmpty()) {
                            feedback.noteDrop()
                            log.appendError("rx drop malformed")
                            val head = bytes.take(16).joinToString(" ") { b -> "%02x".format(b) }
                            Log.i(TAG, "drop malformed from ${packet.address}:${packet.port} (${bytes.size}B) head=$head")
                        } else {
                            for (msg in messages) {
                                feedback.apply(msg)
                                log.appendIn(msg.address, msg.args)
                                Log.i(TAG, "rx ${msg.address} ${msg.args} from ${packet.address}:${packet.port}")
                            }
                        }
                    } catch (_: Exception) {
                        // Closed by stop(), or a transient receive error: the loop condition decides.
                    }
                }
            }
            true
        } catch (e: Exception) {
            log.listenError = e.message
            log.appendError("bind ${e.message}")
            false
        }
    }

    /** The kernel can hold the port briefly after a close (EADDRINUSE), so retry a few times. */
    private fun bind(port: Int): DatagramSocket {
        repeat(BIND_ATTEMPTS - 1) {
            try {
                return DatagramSocket(port)
            } catch (_: BindException) {
                Thread.sleep(BIND_RETRY_MS)
            }
        }
        return DatagramSocket(port)
    }

    /** Waits for the receive thread to end: the port is only released once it leaves receive(). */
    @Synchronized
    fun stop() {
        try { socket?.close() } catch (_: Exception) {}
        socket = null
        worker?.join(STOP_JOIN_MS)
        worker = null
    }
}
