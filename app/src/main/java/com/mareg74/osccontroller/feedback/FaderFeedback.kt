package com.mareg74.osccontroller.feedback

import com.mareg74.osccontroller.config.ArgKind
import com.mareg74.osccontroller.config.ControlMapping
import com.mareg74.osccontroller.mapping.MappingEngine

/**
 * Decides when a tactile fader should follow a value received over OSC.
 * Shared by both displays and used from the UI thread only.
 *
 * While a finger holds a fader, and for [settleMs] after release, received values are ignored:
 * they are mostly late echoes of what the fader just sent. The latest one is applied afterwards.
 */
class FaderFeedback(
    private val store: FeedbackStore,
    private val settleMs: Long = 300L,
) {
    private val held = mutableSetOf<String>()
    private val releasedAt = mutableMapOf<String, Long>()
    private val appliedSeq = mutableMapOf<String, Long>()

    fun onDragStart(widgetId: String) {
        held += widgetId
    }

    fun onDragEnd(widgetId: String, nowMs: Long) {
        if (held.remove(widgetId)) releasedAt[widgetId] = nowMs
    }

    /** New fader level (0..1), or null when there is nothing new to apply. */
    fun poll(widgetId: String, mapping: ControlMapping?, nowMs: Long): Float? {
        if (mapping == null || mapping.argKind != ArgKind.FLOAT || widgetId in held) return null
        releasedAt[widgetId]?.let {
            if (nowMs - it < settleMs) return null
            releasedAt.remove(widgetId)
        }
        val address = mapping.allAddresses().firstOrNull() ?: return null
        val entry = store.entry(address) ?: return null
        if (appliedSeq[widgetId] == entry.seq) return null
        appliedSeq[widgetId] = entry.seq
        val value = (entry.value as? Number)?.toFloat() ?: return null
        return MappingEngine.levelFromFloat(value, mapping.floatMin, mapping.floatMax)
    }
}
