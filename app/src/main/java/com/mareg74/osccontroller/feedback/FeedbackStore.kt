package com.mareg74.osccontroller.feedback

import com.mareg74.osccontroller.osc.OscMessage
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicLong

/** Written by the OSC receive thread, read by the UI thread. */
class FeedbackStore {
    /** [seq] increases with every message, so a repeated value still counts as new. */
    data class Entry(val value: Any, val seq: Long)

    private val values = ConcurrentHashMap<String, Entry>()
    private val nextSeq = AtomicLong()
    @Volatile var dropCount: Int = 0
        private set

    fun apply(msg: OscMessage) {
        values[msg.address] = Entry(msg.args.firstOrNull() ?: Unit, nextSeq.incrementAndGet())
    }

    fun noteDrop() {
        dropCount++
    }

    fun get(address: String): Any? = values[address]?.value

    fun entry(address: String): Entry? = values[address]

    /**
     * Resolume often emits a sibling path for state feedback
     * (`…/connect` ↔ `…/connected`, `…/select` ↔ `…/selected`).
     * Prefer the exact mapped address, then the sibling.
     */
    fun getForMappedAddress(address: String): Any? {
        get(address)?.let { return it }
        for (alias in siblingAddresses(address)) {
            get(alias)?.let { return it }
        }
        return null
    }

    fun snapshot(): Map<String, Any> = values.mapValues { it.value.value }

    companion object {
        fun siblingAddresses(address: String): List<String> {
            val pairs = listOf("connect" to "connected", "select" to "selected")
            for ((a, b) in pairs) {
                if (address.endsWith("/$a")) return listOf(address.removeSuffix(a) + b)
                if (address.endsWith("/$b")) return listOf(address.removeSuffix(b) + a)
            }
            return emptyList()
        }
    }
}
