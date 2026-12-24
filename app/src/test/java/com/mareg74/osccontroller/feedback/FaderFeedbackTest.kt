package com.mareg74.osccontroller.feedback

import com.mareg74.osccontroller.config.ArgKind
import com.mareg74.osccontroller.config.ControlMapping
import com.mareg74.osccontroller.mapping.MappingEngine
import com.mareg74.osccontroller.osc.OscMessage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class FaderFeedbackTest {
    private val store = FeedbackStore()
    private val sync = FaderFeedback(store, settleMs = 300)
    private val addr = "/composition/layers/1/video/opacity"
    private val mapping = ControlMapping(controlId = "w1", address = addr, argKind = ArgKind.FLOAT)

    private fun receive(value: Any) = store.apply(OscMessage(addr, listOf(value)))

    @Test fun appliesEachReceivedValueOnce() {
        assertNull(sync.poll("w1", mapping, 0))
        receive(0.6f)
        assertEquals(0.6f, sync.poll("w1", mapping, 0)!!, 1e-6f)
        assertNull(sync.poll("w1", mapping, 50))
        receive(0.6f)
        assertEquals(0.6f, sync.poll("w1", mapping, 100)!!, 1e-6f)
    }

    @Test fun ignoresEchoesWhileHeldThenAppliesTheLatest() {
        sync.onDragStart("w1")
        receive(0.2f)
        assertNull(sync.poll("w1", mapping, 1000))
        sync.onDragEnd("w1", 1000)
        receive(0.4f)
        assertNull(sync.poll("w1", mapping, 1299))
        assertEquals(0.4f, sync.poll("w1", mapping, 1300)!!, 1e-6f)
    }

    @Test fun onlyFloatMappingsFollow() {
        receive(1f)
        assertNull(sync.poll("w1", null, 0))
        assertNull(sync.poll("w1", mapping.copy(argKind = ArgKind.TOGGLE), 0))
    }

    @Test fun nonNumericValueIsIgnored() {
        receive("text")
        assertNull(sync.poll("w1", mapping, 0))
    }

    @Test fun levelIsTheInverseOfTheRemap() {
        for ((min, max) in listOf(-1f to 1f, 0.2f to 0.8f, 1f to 0f)) {
            val sent = MappingEngine.remapFloat(0.25f, false, min, max)
            assertEquals(0.25f, MappingEngine.levelFromFloat(sent, min, max)!!, 1e-5f)
        }
        assertEquals(1f, MappingEngine.levelFromFloat(7f, null, null)!!, 0f)
        assertNull(MappingEngine.levelFromFloat(0.5f, 0.5f, 0.5f))
        assertNull(MappingEngine.levelFromFloat(Float.NaN, null, null))
    }
}
