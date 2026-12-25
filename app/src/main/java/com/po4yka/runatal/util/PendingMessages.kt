package com.po4yka.runatal.util

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update

/** Keep the current action until the host reports a result, including across a cancelled presentation. */
internal class PendingMessages<T : Any> {
    private val queue = MutableStateFlow<List<T>>(emptyList())
    val current = queue.map { it.firstOrNull() }
        .distinctUntilChanged { previous, next -> previous === next }
        .filterNotNull()

    fun add(message: T) {
        queue.update { it + message }
    }

    /** A late callback from a previous host must not dismiss the next message. */
    fun acknowledge(message: T): Boolean {
        while (true) {
            val pending = queue.value
            if (pending.firstOrNull() !== message) return false
            if (queue.compareAndSet(pending, pending.drop(1))) return true
        }
    }
}
