package com.mareg74.osccontroller.net

import com.mareg74.osccontroller.feedback.FeedbackStore
import com.mareg74.osccontroller.osc.OscCodec
import com.mareg74.osccontroller.osc.OscMessage
import com.mareg74.osccontroller.ui.MonitorLog
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class OscUdpReceiverTest {
    private val feedback = FeedbackStore()
    private val log = MonitorLog()
    private val receiver = OscUdpReceiver(feedback, log)

    @After fun tearDown() = receiver.stop()

    private fun freePort(): Int = DatagramSocket(0).use { it.localPort }

    private fun rxThreads(): Int =
        Thread.getAllStackTraces().keys.count { it.name == "osc-udp-rx" && it.isAlive }

    private fun waitUntil(condition: () -> Boolean): Boolean {
        val deadline = System.nanoTime() + 2_000_000_000L
        while (System.nanoTime() < deadline) {
            if (condition()) return true
            Thread.sleep(5)
        }
        return condition()
    }

    @Test fun repeatedRestartsKeepListeningWithASingleThread() {
        val port = freePort()
        repeat(200) { assertTrue("restart $it: ${log.listenError}", receiver.start(port)) }
        assertNull(log.listenError)
        assertEquals(1, rxThreads())

        val bytes = OscCodec.encode(OscMessage("/after/restart", listOf(0.5f)))
        DatagramSocket().use {
            it.send(DatagramPacket(bytes, bytes.size, InetAddress.getLoopbackAddress(), port))
        }
        assertTrue(waitUntil { feedback.get("/after/restart") == 0.5f })
    }

    @Test fun bindsOnceABusyPortIsReleasedShortlyAfter() {
        val busy = DatagramSocket(0)
        val port = busy.localPort
        Thread { Thread.sleep(60); busy.close() }.start()
        assertTrue(receiver.start(port))
        assertNull(log.listenError)
    }

    @Test fun reportsAPortThatStaysBusy() {
        DatagramSocket(0).use { busy ->
            assertFalse(receiver.start(busy.localPort))
            assertTrue(log.listenError != null)
        }
    }

    @Test fun stopEndsTheThread() {
        receiver.start(freePort())
        receiver.stop()
        assertEquals(0, rxThreads())
    }
}
