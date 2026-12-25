package com.po4yka.runatal.ui.widget

import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.update

/**
 * Ephemeral widget interaction state used by widget callbacks.
 */
object WidgetInteractionState {
    private val randomRequested = ConcurrentHashMap<String, AtomicBoolean>()

    private val revisions = ConcurrentHashMap<String, MutableStateFlow<Long>>()

    /** Capture the revision before loading so a refresh during the initial read is not lost. */
    internal fun refreshes(widgetKey: String): Flow<Long> {
        val revision = revisions.getOrPut(widgetKey) { MutableStateFlow(0L) }
        val initial = revision.value
        return revision.filter { it != initial }
    }

    /** Notify open Glance sessions. Glance only calls provideGlance when it starts a session. */
    internal fun invalidate(widgetKey: String? = null) {
        if (widgetKey == null) {
            revisions.values.forEach { revision -> revision.update { it + 1 } }
        } else {
            revisions[widgetKey]?.update { it + 1 }
        }
    }

    /** Flags a random-quote request for the given widget. */
    fun requestRandomQuote(widgetKey: String) {
        randomRequested.getOrPut(widgetKey) { AtomicBoolean(false) }.set(true)
    }

    /** Atomically consumes and returns the pending random-quote request flag. */
    fun consumeRandomQuoteRequest(widgetKey: String): Boolean {
        return randomRequested[widgetKey]?.getAndSet(false) ?: false
    }

    /** Clears the interaction state for a single widget. */
    fun clear(widgetKey: String) {
        randomRequested.remove(widgetKey)
        revisions.remove(widgetKey)
    }

    /** Clears the interaction state for all widgets. */
    fun clear() {
        randomRequested.clear()
        revisions.clear()
    }
}
